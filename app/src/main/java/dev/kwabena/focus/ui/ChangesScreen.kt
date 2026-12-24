package dev.kwabena.focus.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Something done to the rules: what, and what may have led to it. */
data class Change(val time: String, val lines: List<String>, val note: String)

/** Every change by day, the latest first. */
@Composable
fun ChangesScreen(days: List<Pair<String, List<Change>>>, onBack: () -> Unit) = Page {
    IconButton(Glyph.Back, "Back", onBack, Modifier.offset(x = (-12).dp), Ink.Muted)
    Headline("Changes", 36.sp, Modifier.padding(top = 8.dp, bottom = 8.dp), 1.1f)
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        if (days.isEmpty()) Note("Every change to your groups and limits is kept here, with what came just before it.", Modifier.padding(top = 8.dp))
        for ((date, changes) in days) {
            Muted(date, Modifier.padding(top = 20.dp, bottom = 8.dp))
            for (change in changes) {
                Rule()
                Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), Arrangement.spacedBy(14.dp)) {
                    Muted(change.time, Modifier.width(44.dp).padding(top = 1.dp))
                    Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                        change.lines.forEach { Plain(it) }
                        if (change.note.isNotEmpty()) Muted(change.note)
                    }
                }
            }
        }
    }
}
