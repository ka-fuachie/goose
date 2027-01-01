package dev.kwabena.focus.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.kwabena.focus.rules.MINUTE

data class Focusing(
    val task: String,
    val next: String,
    val done: Long,
    val length: Long,
    val startedAt: String,
    /** When the first stretch ends, or ended. */
    val lengthAt: String,
    val closed: List<String>,
) {
    /** Whether the first stretch is done. */
    val past: Boolean get() = done >= length
}

/** Counts down the first stretch, then counts up for as long as you like. When it is [dark], from 0 to 1, only the timer is left. */
@Composable
fun FocusScreen(state: Focusing, onStop: () -> Unit, onPause: () -> Unit, onBreak: () -> Unit, dark: () -> Float = { 0f }) = Page(dark = dark) {
    val past = state.past
    val length = state.length / MINUTE
    Headline(state.task, 28.sp, Modifier.gone(dark), line = 1.15f)
    if (state.next.isNotEmpty()) Muted(state.next, Modifier.padding(top = 6.dp).gone(dark), 16.sp)
    Column(Modifier.weight(1f), Arrangement.spacedBy(22.dp, Alignment.CenterVertically)) {
        val time = if (past) countUp(state.done) else countdown(state.length - state.done)
        BoxWithConstraints(Modifier.fillMaxWidth()) { Dots(time, maxWidth * DotFont.ROWS / DotFont.width(time), Modifier.faint(dark)) }
        Ruler(if (past) 1f else state.done.toFloat() / state.length, Modifier.gone(dark))
        Row(Modifier.fillMaxWidth().gone(dark), Arrangement.SpaceBetween) {
            Muted("started ${state.startedAt}")
            Muted(if (past) "$length min done at ${state.lengthAt}" else "$length min at ${state.lengthAt}")
        }
    }
    if (past) {
        val did = if (length == 10L) "You did your ten." else "You did your $length minutes."
        BasicText("$did\nStop or keep going, both count.", Modifier.fillMaxWidth().padding(bottom = 26.dp).gone(dark), Type.headline(23.sp, line = 1.25f).copy(textAlign = TextAlign.Center))
    }
    Row(Modifier.fillMaxWidth().gone(dark), Arrangement.spacedBy(26.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
        RoundButton(Glyph.Stop, "Stop", 54.dp, onStop)
        RoundButton(Glyph.Pause, "Pause, something came up", 82.dp, onPause, fill = Ink.Coral, ink = Ink.Page)
        RoundButton(Glyph.Skip, "Take a break", 54.dp, onBreak)
    }
    Row(Modifier.fillMaxWidth().padding(top = 38.dp, bottom = 24.dp).heightIn(min = 24.dp).gone(dark), Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
        if (state.closed.isNotEmpty()) {
            AppStack(state.closed, 24.dp, Modifier.alpha(0.55f))
            Muted("closed until you stop")
        }
    }
}

/** Counts down like focus does, and then stays until somebody starts focus or stops. [dark] is the same as there. */
@Composable
fun BreakScreen(state: Resting, onStop: () -> Unit, onStart: () -> Unit, dark: () -> Float = { 0f }) = Page(dark = dark) {
    Headline(state.title, 28.sp, Modifier.gone(dark), line = 1.15f)
    Muted(state.next, Modifier.padding(top = 6.dp).gone(dark), 16.sp)
    Column(Modifier.weight(1f), Arrangement.spacedBy(22.dp, Alignment.CenterVertically)) {
        BoxWithConstraints(Modifier.fillMaxWidth()) { Dots(state.clock, maxWidth * DotFont.ROWS / DotFont.width(state.clock), Modifier.faint(dark)) }
        Ruler(state.part, Modifier.gone(dark), Ink.Mint)
        Row(Modifier.fillMaxWidth().gone(dark), Arrangement.SpaceBetween) {
            Muted(state.lasts)
            Muted(state.ends)
        }
    }
    Row(Modifier.fillMaxWidth().gone(dark), Arrangement.spacedBy(26.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
        RoundButton(Glyph.Stop, "Stop", 54.dp, onStop)
        RoundButton(Glyph.Play, "Start focus", 82.dp, onStart, fill = Ink.Mint, ink = Ink.Page)
        // Keeps the button in the middle, where Pause is during focus.
        Spacer(Modifier.size(54.dp))
    }
    Row(Modifier.fillMaxWidth().padding(top = 38.dp, bottom = 24.dp).heightIn(min = 24.dp).gone(dark), Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
        if (state.apps.isNotEmpty()) AppStack(state.apps, 24.dp)
        Muted(state.opens)
    }
}

@Composable
fun PausedScreen(task: String, next: String, pausedAt: String, essentials: List<String>, onBack: () -> Unit, onStop: () -> Unit) = Page {
    Muted("Paused at $pausedAt")
    Column(Modifier.weight(1f), Arrangement.Center) {
        Headline("Go deal\nwith it.", 56.sp)
        Note("Your place is saved, and nothing counts against you. Distractions stay under their limits.", Modifier.padding(top = 20.dp))
        if (essentials.isNotEmpty()) {
            Row(Modifier.padding(top = 32.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                essentials.forEach { AppIcon(it, 40.dp) }
                Muted("always open", Modifier.padding(start = 4.dp), 15.sp)
            }
        }
    }
    NextUp("When you are back", task, next, onBack, button = 56.dp)
    TextButton("Stop here", onStop, Modifier.padding(top = 6.dp), Ink.Muted)
}

@Composable
fun StoppedScreen(minutes: Long, next: String, onSave: (String) -> Unit, onSkip: () -> Unit, onDone: () -> Unit) = Page {
    var text by rememberSaveable { mutableStateOf(next) }
    Muted(if (minutes == 0L) "A start is a start" else "${minutes(minutes)} done")
    Column(Modifier.weight(1f), Arrangement.Center) {
        Headline("Where did\nyou stop?", 50.sp)
        Note("One small next step. You will see it when you start again, and whenever a block stops you.", Modifier.padding(top = 18.dp))
        Column(Modifier.padding(top = 30.dp).fillMaxWidth().card().heightIn(min = 92.dp).padding(horizontal = 18.dp, vertical = 16.dp)) {
            Entry(text, { text = it }, "Write the loop, then test an empty list", style = Type.plain(18.sp, line = 1.45f), lines = 4) { onSave(text.trim()) }
        }
    }
    WideButton("Save", { onSave(text.trim()) }, Modifier.fillMaxWidth())
    Row(Modifier.fillMaxWidth().padding(top = 4.dp).height(48.dp), Arrangement.SpaceBetween) {
        TextButton("Skip", onSkip, color = Ink.Muted)
        TextButton("It is finished", onDone, color = Ink.Muted)
    }
}
