package dev.kwabena.focus.share

import android.os.SystemClock
import android.util.Log
import dev.kwabena.focus.Core
import dev.kwabena.focus.data.toBody
import dev.kwabena.focus.rules.SECOND
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Keeps this phone and the other devices in step, for as long as it is part of a [Home]. Runs on the main thread, and only
 * keeps a connection while the screen is on.
 */
class Link(private val core: Core, private val wire: Wire, private val shelf: Shelf?, private val scope: CoroutineScope) {
    enum class Status { Connecting, Live, Offline }

    private val store = core.store
    private val awake = MutableStateFlow(true)
    private val current = MutableStateFlow(Status.Connecting)
    val status: StateFlow<Status> = current.asStateFlow()

    private val held = MutableStateFlow<String?>(null)
    /** Why this phone is not in step with the others although the server answers, or null. */
    val stuck: StateFlow<String?> = held.asStateFlow()

    /** Something to send. */
    private val news = Channel<Unit>(Channel.CONFLATED)
    private var later: Job? = null

    fun start() {
        store.onChange = { soon -> if (soon) news.trySend(Unit) else sendLater() }
        scope.launch {
            combine(store.data.map { it.home?.token }.distinctUntilChanged(), awake) { token, on -> token to on }.collectLatest { (token, on) ->
                if (token == null) return@collectLatest
                if (on) stay() else {
                    // The last use ends as the screen goes off, so that still has to go out.
                    delay(SECOND)
                    try { withTimeoutOrNull(20 * SECOND) { exchange() } } catch (_: IOException) {}
                }
            }
        }
    }

    fun awake(on: Boolean) { awake.value = on }

    private fun sendLater() {
        if (later?.isActive == true) return
        later = scope.launch {
            delay(GROWING)
            news.trySend(Unit)
        }
    }

    /** Connects, and connects again whenever that breaks. */
    private suspend fun stay() {
        var wait = SECOND
        current.value = Status.Connecting
        while (true) {
            try {
                wire.listen(home() ?: return).use { listening ->
                    while (true) {
                        // Looks anyway after a while, in case a word got lost.
                        withTimeoutOrNull(5 * 60 * SECOND) {
                            select {
                                listening.words.onReceive {}
                                news.onReceive {}
                            }
                        }
                        // More often comes at once, like the end of a use and what closed it.
                        delay(SETTLE)
                        exchange()
                        if (current.value != Status.Live) {
                            current.value = Status.Live
                            store.changeHome { it.copy(old = null) }
                            wait = SECOND
                            settleIn()
                        }
                        // Theirs can come at any time, like when a Mac has just joined.
                        home()?.let { shelf?.fetch(it, wire) }
                    }
                }
            } catch (_: Gone) {
                Log.i(TAG, "taken out")
                store.leave()
                return
            } catch (_: TooOld) {
                Log.i(TAG, "too old")
                store.changeHome { it.copy(old = it.old ?: core.clock.now()) }
                // Only an update helps, so there is no hurry.
                wait = OLD
            } catch (problem: IOException) {
                Log.i(TAG, "offline: $problem")
            }
            current.value = Status.Offline
            // Trying something here is a good moment to try again.
            withTimeoutOrNull(wait) { news.receive() }
            wait = if (home()?.old != null) SECOND else minOf(wait * 2, 30 * SECOND)
        }
    }

    private fun home(): Home? = store.data.value.home

    /** Sends what is new here and takes what is new elsewhere, until both sides have it all. */
    private suspend fun exchange() {
        leave()
        repeat(MOST_ROUNDS) {
            val home = home() ?: return
            val unsent = store.onDisk { unsent(PAGE) }
            val mine = core.unshared()
            val body = mine?.list?.toBody()?.takeIf { it.toString().length < Server.LARGEST_SETTINGS }
            val asked = SystemClock.elapsedRealtime()
            val answer = wire.sync(home, store.since, unsent, body?.let { mine.seq to it }, core.clock.now())
            if (home()?.token != home.token) return
            if (SystemClock.elapsedRealtime() - asked < 3 * SECOND) core.clock.agree(answer.now)
            store.take(unsent, answer)
            answer.refused.filter { it.why != "changed" }.forEach { Log.w(TAG, "refused: $it") }
            core.settle()
            val clock = answer.refused.any { it.why == "clock" }
            val settings = mine != null && body == null || answer.refused.any { it.kind == CONFIG && it.why != "changed" }
            held.value = Server.stuck(settings, clock, "phone")
            if (!answer.more && (unsent.size < PAGE || clock) && (settings || core.unshared() == null)) return
        }
    }

    /** Takes out the devices whose time has come. */
    private suspend fun leave() {
        val home = home() ?: return
        val now = core.clock.now()
        for (device in home.leaving.filterValues { it <= now }.keys.sortedBy { it == home.device }) {
            wire.remove(home, device)
            if (device == home.device) return store.leave()
            store.changeHome { it.copy(leaving = it.leaving - device, devices = it.devices.filter { other -> other.id != device }) }
        }
    }

    /** What does not have to be there at once: names of the devices, and the apps on each of them. */
    private suspend fun settleIn() {
        look()
        val home = home() ?: return
        shelf?.offer(home, wire)
        exchange()
    }

    /** Asks which devices there are. */
    suspend fun look() {
        val home = home() ?: return
        val devices = wire.devices(home)
        store.changeHome { it.copy(devices = devices, leaving = it.leaving.filterKeys { id -> devices.any { device -> device.id == id } }) }
    }

    // What the devices screen does.

    /** Returns what went wrong, or null. */
    suspend fun join(invite: Invite, name: String): String? = try {
        val (device, token) = wire.join(invite, name)
        val now = core.clock.now()
        store.join(Home(invite.server, device, token, now, listOf(Device(device, name, "phone", now))), now)
        null
    } catch (_: Refused) {
        if (invite.how == "code") "That code does not work any more. Ask for a new one." else "The server does not know that link."
    } catch (_: TooOld) {
        Server.JOIN_TOO_OLD
    } catch (problem: IOException) {
        Log.i(TAG, "could not join: $problem")
        "${invite.host} did not answer."
    }

    /** Asks which devices there are, if that gets through. */
    suspend fun lookAgain() { attempt { look() } }

    suspend fun code(): Pair<String, Long>? = attempt { wire.code(it) }

    private suspend fun <T> attempt(work: suspend (Home) -> T): T? = try {
        home()?.let { work(it) }
    } catch (problem: CancellationException) {
        throw problem
    } catch (problem: IOException) {
        Log.i(TAG, "did not get through: $problem")
        null
    }

    /** Taking a device out lets it have limits of its own, so it waits for the next day. One that joined today can go at once. */
    fun remove(device: String) {
        val home = home() ?: return
        val now = core.clock.now()
        val days = core.rules.days(core.config)
        val at = if (home.joined >= days.start(now)) now else days.next(now)
        store.changeHome { it.copy(leaving = it.leaving + (device to at)) }
        news.trySend(Unit)
    }

    fun keep(device: String) = store.changeHome { it.copy(leaving = it.leaving - device) }

    private companion object {
        const val TAG = "Link"
        const val PAGE = 400
        const val MOST_ROUNDS = 200
        const val SETTLE = 150L
        /** How often use that is still going is sent. */
        const val GROWING = 10 * SECOND
        const val OLD = 5 * 60 * SECOND
    }
}
