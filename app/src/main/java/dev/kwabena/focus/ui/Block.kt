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

class BlockActions(
    val leave: () -> Unit,
    /** Starts a task, or ten minutes of anything. */
    val start: (Task?) -> Unit,
    val backToFocus: () -> Unit,
    val pass: () -> Unit,
    val open: () -> Unit,
)

@Composable
fun BlockScreen(state: Blocked, actions: BlockActions) = Page {
    val reason = state.reason
    if (reason is Reason.Gate) Gate(state, reason, actions) else Closed(state, actions)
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
        val focused = state.focused
        val running = when {
            reason is Reason.Night -> null
            focused != null -> if (focused < state.focusLength) countdown(state.focusLength - focused) else countUp(focused)
            reason is Reason.Break || reason is Reason.Window -> countdown(reason.until!! - state.now)
            else -> null
        }
        if (running != null) Dots(running, 64.dp, Modifier.padding(top = 34.dp))
        Note(state.explain(), Modifier.padding(top = 34.dp))
    }

    val task = state.tasks.firstOrNull()
    if (state.forTomorrow) Tomorrow(task)
    else if (!Going(state, actions)) NextUp("Meanwhile", task?.title ?: ANYTHING, task?.next.orEmpty(), { actions.start(task) })
    Links(state, actions)
}

/** What comes first in the morning. There is nothing to press, because nobody has to start it now. */
@Composable
private fun Tomorrow(task: Task?) = Row(
    Modifier.fillMaxWidth().card().padding(horizontal = 18.dp, vertical = 14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
        Muted("First thing tomorrow")
        Strong(task?.title ?: ANYTHING, lines = 2)
        if (!task?.next.isNullOrEmpty()) Muted(task!!.next)
    }
    if (task != null) Muted("${task.minutes} min", size = 15.sp)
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
