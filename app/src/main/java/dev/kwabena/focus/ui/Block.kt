package dev.kwabena.focus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.kwabena.focus.data.Task
import dev.kwabena.focus.rules.HOUR
import dev.kwabena.focus.rules.MINUTE
import dev.kwabena.focus.rules.Reason

/** Everything the block screen shows. */
data class Blocked(
    val app: String,
    val group: String,
    /** The apps closed along with it. */
    val apps: List<String>,
    val reason: Reason?,
    val now: Long,
    /** 10:41, when the reason has an end. */
    val opensAt: String?,
    val dayAllow: Long?,
    val dayLeft: Long?,
    val visit: Long?,
    /** How much each window allows, and how long it is. */
    val window: Pair<Long, Long>? = null,
    /** Focus time so far, while it is running, and what it is for. */
    val focused: Long?,
    val focusTask: Task?,
    /** There is a timer, but it is paused. */
    val paused: Boolean = false,
    val focusLength: Long,
    /** Focus the gate asks for. */
    val gateFocus: Long,
    val tasks: List<Task>,
    val passesLeft: Int,
)

class BlockActions(
    val leave: () -> Unit,
    /** Starts a task, or ten minutes of anything. */
    val start: (Task?) -> Unit,
    val backToFocus: () -> Unit,
    val pass: () -> Unit,
    val open: () -> Unit,
)

const val ANYTHING = "Ten minutes of anything"

@Composable
fun BlockScreen(state: Blocked, actions: BlockActions) = Page {
    if (state.reason is Reason.Gate) Gate(state, state.reason, actions) else Closed(state, actions)
}

@Composable
private fun ColumnScope.Closed(state: Blocked, actions: BlockActions) {
    val name = LocalApps.current.name(state.app)
    val reason = state.reason
    Column(Modifier.weight(1f), Arrangement.Center) {
        AppIcon(state.app, 76.dp, closed = reason != null, marks = true)
        Spacer(Modifier.height(26.dp))
        val (quiet, loud) = state.headline(name)
        Headline(quiet, loud, 46.sp)
        val running = when {
            state.focused != null -> state.focused.let { if (it < state.focusLength) countdown(state.focusLength - it) else countUp(it) }
            reason is Reason.Break || reason is Reason.Window -> countdown(reason.until!! - state.now)
            else -> null
        }
        if (running != null) Dots(running, 64.dp, Modifier.padding(top = 34.dp))
        Note(state.explain(), Modifier.padding(top = 34.dp))
    }

    val task = state.tasks.firstOrNull()
    if (!Going(state, actions)) NextUp("Meanwhile", task?.title ?: ANYTHING, task?.next.orEmpty(), { actions.start(task) })
    Links(state, actions)
}

/** Leads back to the timer there already is, rather than starting another. False when there is none. */
@Composable
private fun Going(state: Blocked, actions: BlockActions): Boolean {
    if (state.focused == null && !state.paused) return false
    NextUp(
        if (state.paused) "You paused" else "You are on", state.focusTask?.title ?: ANYTHING, state.focusTask?.next.orEmpty(), actions.backToFocus,
        glyph = if (state.paused) Glyph.Play else Glyph.Right,
    )
    return true
}

/** The quiet first line and the loud second one. */
fun Blocked.headline(name: String): Pair<String, String> = when (reason) {
    null -> if (visit == null) "$name is" to "open" else "$name is open" to "for ${minutes(minutesUp(visit))}"
    is Reason.Day -> "$name is closed" to "until tomorrow"
    Reason.Focus -> "$name is closed" to "until you stop"
    is Reason.Gate -> "$name opens after" to minutes(minutesUp(reason.left)) + if (reason.left < gateFocus) " more" else ""
    else -> "$name is closed" to "until $opensAt"
}

/** Why, with the parts that matter between stars. */
fun Blocked.explain(): String {
    val left = minutesUp(dayLeft ?: 0)
    val had = minutesUp(dayAllow ?: 0) - left
    val today = if (dayAllow == null) "" else "There ${if (left == 1L) "is" else "are"} *$left left* today"
    return when (reason) {
        is Reason.Day -> "You have had your *${minutes(had)}* of $group today."
        Reason.Focus -> "$group opens again when you stop or pause."
        is Reason.Gate ->
            if (focused != null) "The timer is running. Go back to it and these open by themselves."
            else if (paused) "Pick up where you left off and these open by themselves."
            else "Anything on your list counts. You only have to start."
        is Reason.Window -> {
            val (allow, length) = window ?: return ""
            val every = if (length == HOUR) "for this hour" else "for these ${minutes(length / MINUTE)}"
            "You have had your *${minutes(minutesUp(allow))}* of $group $every." + if (today.isEmpty()) "" else "\n$today."
        }
        else -> when {
            dayAllow == null -> if (visit == null) "" else "$group opens for *${minutes(minutesUp(visit))}* at a time, with a break after."
            visit == null || reason == null -> "You have had *${minutes(had)}* of $group today.\n$today."
            else -> "You have had *${minutes(had)}* of $group today.\n" +
                "There ${if (left == 1L) "is" else "are"} *$left left*, in ${minutesUp(visit)} minute visits."
        }
    }
}

@Composable
private fun ColumnScope.Gate(state: Blocked, reason: Reason.Gate, actions: BlockActions) {
    val started = reason.left < state.gateFocus
    Muted("Good morning")
    Column(Modifier.weight(1f), Arrangement.Center) {
        AppStack(state.apps, 50.dp, closed = true)
        val left = minutes(minutesUp(reason.left))
        Headline(if (state.apps.size > 1) "These open after" else "${LocalApps.current.name(state.app)} opens after", if (started) "$left more" else left, 46.sp, Modifier.padding(top = 26.dp))
        Note(state.explain(), Modifier.padding(top = 16.dp))
        Spacer(Modifier.height(30.dp))
        if (!Going(state, actions)) {
            state.tasks.take(3).forEach { TaskStart(it.title, it.next, it.minutes) { actions.start(it) } }
            if (state.tasks.isEmpty()) TaskStart(ANYTHING, "You can name it later", 10) { actions.start(null) }
        }
    }
    Links(state, actions)
}

@Composable
private fun TaskStart(title: String, next: String, minutes: Int, onStart: () -> Unit) {
    Column {
        Rule()
        Row(Modifier.fillMaxWidth().heightIn(min = 70.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Strong(title, lines = 1)
                if (next.isNotEmpty()) Muted(next)
            }
            Muted("$minutes")
            RoundButton(Glyph.Play, "Start $title", 42.dp, onStart)
        }
    }
}

@Composable
fun Rule(modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().height(1.dp).background(Ink.Line))

@Composable
private fun Links(state: Blocked, actions: BlockActions) {
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.SpaceBetween) {
        TextButton("Never mind", actions.leave)
        when {
            state.reason == null -> TextButton("Open ${LocalApps.current.name(state.app)}", actions.open, color = Ink.Muted)
            state.focused != null -> Unit
            state.passesLeft > 0 -> TextButton("Use a pass, ${state.passesLeft} left", actions.pass, color = Ink.Muted)
        }
    }
}
