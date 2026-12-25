package dev.kwabena.focus.share

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.core.content.IntentCompat
import dev.kwabena.focus.BuildConfig
import dev.kwabena.focus.rules.SECOND
import dev.kwabena.focus.updates
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/** Looks whether there is a newer version, and gets it when asked. Android only takes one that is signed with the same key. */
class Updates(private val context: Context, private val scope: CoroutineScope) {
    sealed interface Step {
        data object None : Step
        /** In bytes. [all] is 0 as long as that is not known. */
        data class Getting(val done: Long, val all: Long) : Step
        /** It is here, and Android can ask about it. */
        data object Here : Step
        data object Installing : Step
    }

    data class State(val newer: Newer? = null, val step: Step = Step.None, val problem: String? = null, val looking: Boolean = false)

    private val http by lazy { OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).build() }
    private val kept = context.getSharedPreferences("news", Context.MODE_PRIVATE)
    private val current = MutableStateFlow(State(newer(kept.getString("text", null))))
    val state: StateFlow<State> = current.asStateFlow()

    private val file = File(context.cacheDir, "goose.apk")
    private var looked = -News.OFTEN
    private var getting: Job? = null

    /** Somewhere else in tests. */
    var place = News.PLACE

    private fun newer(text: String?) = text?.let { News.newer(it, "phone", BuildConfig.VERSION_NAME) }

    /** Asks GitHub, unless that was done in the last hour. */
    fun look(again: Boolean = false) {
        val now = SystemClock.elapsedRealtime()
        if (current.value.looking || (!again && now - looked < News.OFTEN)) return
        looked = now
        current.value = current.value.copy(looking = true)
        scope.launch {
            val text = try {
                withContext(Dispatchers.IO) { http.newCall(Request.Builder().url("$place/goose.json").build()).execute().use { if (it.isSuccessful) it.body!!.string() else null } }
            } catch (problem: IOException) {
                Log.i(TAG, "did not get through: $problem")
                // Once there is a connection again, it should not take an hour.
                looked = now - News.OFTEN + 60 * SECOND
                null
            }
            if (text != null) kept.edit().putString("text", text).apply()
            val found = if (text != null) newer(text) else current.value.newer
            // What was got before is not the newest any more.
            val same = found?.version == current.value.newer?.version
            current.value = current.value.copy(newer = found, looking = false, step = if (same) current.value.step else Step.None)
        }
    }

    fun get() {
        if (getting?.isActive == true) return
        current.value = current.value.copy(step = Step.Getting(0, 0), problem = null)
        getting = scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    http.newCall(Request.Builder().url("$place/goose.apk").build()).execute().use { answer ->
                        if (!answer.isSuccessful) throw IOException("said ${answer.code}")
                        val all = maxOf(0, answer.body!!.contentLength())
                        var done = 0L
                        file.outputStream().use { out ->
                            answer.body!!.byteStream().use { from ->
                                val part = ByteArray(64 * 1024)
                                while (true) {
                                    val size = from.read(part)
                                    if (size < 0) break
                                    ensureActive()
                                    out.write(part, 0, size)
                                    done += size
                                    current.value = current.value.copy(step = Step.Getting(done, all))
                                }
                            }
                        }
                    }
                }
                current.value = current.value.copy(step = Step.Here)
                install()
            } catch (problem: IOException) {
                Log.w(TAG, "could not get it: $problem")
                current.value = current.value.copy(step = Step.None, problem = "It did not arrive. Check the connection and try again.")
            }
        }
    }

    fun stop() {
        getting?.cancel()
        file.delete()
        current.value = current.value.copy(step = Step.None, problem = null)
    }

    /** Hands it to Android, which asks. Once Goose has put itself on the phone, it may not have to ask the next time. */
    fun install() {
        if (current.value.step != Step.Here) return
        current.value = current.value.copy(step = Step.Installing, problem = null)
        kept.edit().putString("from", BuildConfig.VERSION_NAME).putLong("at", System.currentTimeMillis()).apply()
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val installer = context.packageManager.packageInstaller
                    val about = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                        setAppPackageName(context.packageName)
                        setSize(file.length())
                        if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                    }
                    installer.mySessions.forEach { installer.abandonSession(it.sessionId) }
                    val id = installer.createSession(about)
                    installer.openSession(id).use { session ->
                        session.openWrite("goose", 0, file.length()).use { out ->
                            file.inputStream().use { it.copyTo(out) }
                            session.fsync(out)
                        }
                        // Android fills in how it went, so it has to be able to change this.
                        val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
                        session.commit(PendingIntent.getBroadcast(context, 0, Intent(context, Installed::class.java), flags).intentSender)
                    }
                }
            } catch (problem: Exception) {
                Log.w(TAG, "could not install it", problem)
                answered("Android did not take it. Try again.")
            }
        }
    }

    /** Android closes the app to put in the new version. Whether that just happened, so it can open again where somebody was looking at it. */
    fun justHappened(): Boolean {
        val from = kept.getString("from", null)
        val ago = System.currentTimeMillis() - kept.getLong("at", 0)
        if (from == null || from == BuildConfig.VERSION_NAME) return false
        kept.edit().remove("from").apply()
        return ago in 0..3 * 60_000
    }

    /** It was not installed. [problem] is null when somebody only said no. */
    fun answered(problem: String?) { current.value = current.value.copy(step = if (file.exists()) Step.Here else Step.None, problem = problem) }

    private companion object { const val TAG = "Updates" }
}

/** Hears from Android how installing goes. There is nothing to hear when it worked, because then this app is stopped. */
class Installed : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION ->
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            PackageInstaller.STATUS_SUCCESS -> {}
            PackageInstaller.STATUS_FAILURE_ABORTED -> context.updates.answered(null)
            else -> {
                Log.w("Updates", "status $status: ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}")
                context.updates.answered(
                    if (status == PackageInstaller.STATUS_FAILURE_STORAGE) "There is not enough room on this phone." else "Android did not take it. Try again.",
                )
            }
        }
    }
}
