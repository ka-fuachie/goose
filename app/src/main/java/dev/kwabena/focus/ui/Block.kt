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
    /** Focus time so far, while it is running, and what it is for. */
    val focused: Long?,
    val focusTask: Task?,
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
        AppIcon(state.app, 76.dp, closed = reason != null)
        Spacer(Modifier.height(26.dp))
        when (reason) {
            null -> Headline("$name is open", "for ${minutes(minutesUp(state.visit ?: 0))}", 46.sp)
            is Reason.Day -> Headline("$name is closed", "until tomorrow", 46.sp)
            Reason.Focus -> Headline("$name is closed", "until you stop", 46.sp)
            else -> Headline("$name is closed", "until ${state.opensAt}", 46.sp)
        }
        val running = when (reason) {
            is Reason.Break -> countdown(reason.until - state.now)
            Reason.Focus -> state.focused?.let { if (it < state.focusLength) countdown(state.focusLength - it) else countUp(it) }
            else -> null
        }
        if (running != null) Dots(running, 84.dp, Modifier.padding(top = 34.dp))
        Note(explain(state), Modifier.padding(top = 34.dp))
    }

    val task = state.tasks.firstOrNull()
    if (reason == Reason.Focus) NextUp("You were on", state.focusTask?.title ?: ANYTHING, state.focusTask?.next.orEmpty(), actions.backToFocus)
    else NextUp("Meanwhile", task?.title ?: ANYTHING, task?.next.orEmpty(), { actions.start(task) })
    Links(state, actions)
}

private fun explain(state: Blocked): String {
    val left = minutesUp(state.dayLeft ?: 0)
    val had = minutesUp(state.dayAllow ?: 0) - left
    return when (state.reason) {
        is Reason.Day -> "You have had your *${minutes(had)}* of ${state.group} today."
        Reason.Focus -> "${state.group} opens again when you stop or pause."
        else -> "You have had *${minutes(had)}* of ${state.group} today.\n" +
            "There ${if (left == 1L) "is" else "are"} *$left left*, in ${minutesUp(state.visit ?: 0)} minute visits."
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
        Note(
            if (state.focused != null) "The timer is running. Go back to it and these open by themselves."
            else "Anything on your list counts. You only have to start.",
            Modifier.padding(top = 16.dp),
        )
        Spacer(Modifier.height(30.dp))
        if (state.focused != null) {
            NextUp("You were on", state.focusTask?.title ?: ANYTHING, state.focusTask?.next.orEmpty(), actions.backToFocus)
        } else {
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
