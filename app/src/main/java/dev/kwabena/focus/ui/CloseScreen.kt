package dev.kwabena.focus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Closes groups for a while. [onClose] gets the groups, and the number of one of [CLOSE_FOR]. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CloseScreen(groups: List<Closable>, passesLeft: Int, onClose: (List<String>, Int) -> Unit, onBack: () -> Unit) = Page {
    // With only one there is nothing to choose.
    var picked by rememberSaveable { mutableStateOf(groups.singleOrNull()?.let { listOf(it.id) }.orEmpty()) }
    var length by rememberSaveable { mutableIntStateOf(0) }
    val chosen = groups.filter { it.id in picked }
    IconButton(Glyph.Back, "Back", onBack, Modifier.offset(x = (-12).dp), Ink.Muted)
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        Headline("Close something\nfor a while", 38.sp, Modifier.padding(top = 2.dp))
        Column(Modifier.padding(top = 28.dp), Arrangement.spacedBy(10.dp)) {
            for (group in groups) {
                val on = group.id in picked
                Row(
                    Modifier.tap { picked = if (on) picked - group.id else picked + group.id }.semantics { contentDescription = group.name + if (on) ", chosen" else ""; selected = on }
                        .fillMaxWidth().card().border(2.dp, if (on) Ink.Text else Color.Transparent, RoundedCornerShape(20.dp)).padding(horizontal = 16.dp, vertical = 15.dp),
                    Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
                ) {
                    Box(Modifier.width(98.dp)) { AppStack(group.apps, 28.dp, ring = Ink.CardEnd) }
                    Column(Modifier.weight(1f)) {
                        Strong(group.name, lines = 1)
                        Muted(group.about)
                    }
                }
            }
        }
        // The last one has a line for itself, because it is longer.
        FlowRow(Modifier.padding(top = 28.dp, bottom = 20.dp).fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp), maxItemsInEachRow = 3) {
            CLOSE_FOR.forEachIndexed { index, name ->
                val on = index == length
                Box(
                    Modifier.weight(1f).tap { length = index }.semantics { selected = on }.heightIn(min = 48.dp).background(if (on) Ink.Text else Ink.Raised, RoundedCornerShape(13.dp)).padding(horizontal = 14.dp),
                    Alignment.Center,
                ) { Strong(name, color = if (on) Ink.Page else Ink.Text, lines = 1) }
            }
        }
    }
    Muted(closeWarning(passesLeft), Modifier.fillMaxWidth().wrapContentWidth(Alignment.CenterHorizontally).padding(vertical = 14.dp), 15.sp)
    WideButton(closeWords(chosen.map { it.name }, length), { if (chosen.isNotEmpty()) onClose(chosen.map { it.id }, length) }, Modifier.fillMaxWidth().alpha(if (chosen.isEmpty()) 0.4f else 1f))
}
