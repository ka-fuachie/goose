package dev.kwabena.focus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.kwabena.focus.rules.Answer
import dev.kwabena.focus.share.MAC

/** Apps nobody sorted yet, the ones used most first. */
data class Unsorted(
    val here: List<String> = emptyList(),
    /** Only on other devices. */
    val there: List<String> = emptyList(),
) {
    val size get() = here.size + there.size
}

/** Goes through them, several at a time. [said] is the last answer, for as long as it can be undone. */
@Composable
fun SortScreen(state: Unsorted, said: String?, onAnswer: (List<String>, Answer) -> Unit, onUndo: () -> Unit, onBack: () -> Unit) = Page {
    val apps = LocalApps.current
    var picked by rememberSaveable { mutableStateOf(emptyList<String>()) }
    // One can be gone by now, because it was answered for on another device.
    val chosen = picked.filter { it in state.here || it in state.there }
    IconButton(Glyph.Back, "Back", onBack, Modifier.offset(x = (-12).dp), Ink.Muted)
    val (first, second) = leftToSort(state.size)
    Headline("$first\n$second", 38.sp, Modifier.padding(top = 2.dp))
    if (state.size == 0) Spacer(Modifier.weight(1f)) else {
        Note("Pick the ones that belong together.", Modifier.padding(top = 10.dp, bottom = 12.dp), 16.sp)
        LazyVerticalGrid(GridCells.Fixed(4), Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(18.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            fun entries(keys: List<String>) = items(keys, key = { it }) { key ->
                val on = key in chosen
                Column(
                    Modifier.tap { picked = if (on) chosen - key else chosen + key }.semantics { contentDescription = apps.name(key) + if (on) ", chosen" else "" }.padding(top = 7.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box {
                        Box(Modifier.border(2.dp, if (on) Ink.Text else Ink.Page.copy(alpha = 0f), RoundedCornerShape(19.dp)).padding(5.dp)) { AppIcon(key, 58.dp) }
                        if (on) Box(Modifier.align(Alignment.TopEnd).offset(4.dp, (-4).dp).size(23.dp).background(Ink.Text, CircleShape), Alignment.Center) { Icon(Glyph.Check, 14.dp, Ink.Page, 2.2f) }
                    }
                    BasicText(apps.name(key), Modifier.padding(top = 4.dp), Type.plain(14.sp).copy(textAlign = TextAlign.Center), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            entries(state.here)
            if (state.there.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) { Muted(if (state.there.all { it.startsWith(MAC) }) "Only on your Mac" else "Only on your other devices", Modifier.padding(top = 8.dp)) }
                entries(state.there)
            }
        }
    }
    if (said != null) Row(
        Modifier.padding(top = 10.dp).fillMaxWidth().background(Color(0xFF2F2B26), RoundedCornerShape(16.dp)).heightIn(min = 48.dp).padding(start = 16.dp, end = 12.dp),
        Arrangement.SpaceBetween, Alignment.CenterVertically,
    ) {
        Plain(said, Modifier.weight(1f), 15.sp)
        TextButton("Undo", onUndo, align = Alignment.CenterEnd)
    }
    if (state.size > 0) Row(Modifier.padding(top = 10.dp).fillMaxWidth().alpha(if (chosen.isEmpty()) 0.4f else 1f), Arrangement.spacedBy(8.dp)) {
        for ((glyph, name, answer) in listOf(Triple(Glyph.Clock, "Count", Answer.Count), Triple(Glyph.Out, "Leave out", Answer.Leave), Triple(Glyph.Heart, "Essential", Answer.Essential))) {
            Column(
                Modifier.weight(1f).tap(enabled = chosen.isNotEmpty()) { onAnswer(chosen, answer); picked = emptyList() }.background(Ink.Raised, RoundedCornerShape(16.dp)).heightIn(min = 66.dp).padding(horizontal = 4.dp, vertical = 8.dp),
                Arrangement.spacedBy(5.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
            ) {
                Icon(glyph, 20.dp)
                Strong(name, size = 14.sp)
            }
        }
    }
}
