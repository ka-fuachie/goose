package dev.kwabena.focus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.kwabena.focus.rules.Answer

/** Asks over an app whether it should count. Beside the sheet is the app itself, and touching that closes the question. */
@Composable
fun AskScreen(question: Question, onAnswer: (Answer) -> Unit, onClose: () -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Color(0xB30B0A09)).pointerInput(onClose) { detectTapGestures { onClose() } }
            .windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 10.dp, vertical = 12.dp),
        Alignment.BottomCenter,
    ) {
        val shape = RoundedCornerShape(30.dp)
        Column(
            Modifier.fillMaxWidth().pointerInput(Unit) { detectTapGestures {} }.background(Brush.verticalGradient(listOf(Color(0xFF26231F), Color(0xFF181613))), shape)
                .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.05f))), shape)
                .verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 26.dp, bottom = 12.dp),
        ) {
            Column(Modifier.padding(horizontal = 8.dp)) {
                AppIcon(question.app, 58.dp)
                Headline(question.title, 38.sp, Modifier.padding(top = 20.dp))
                Note(question.why, Modifier.padding(top = 12.dp, bottom = 24.dp), 16.sp)
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Choice(Glyph.Clock, "Let it count", question.count) { onAnswer(Answer.Count) }
                Choice(Glyph.Unlock, "Leave it out", question.leave) { onAnswer(Answer.Leave) }
            }
            TextButton("It is essential, never close it", { onAnswer(Answer.Essential) }, Modifier.fillMaxWidth().padding(top = 6.dp), Ink.Muted, Alignment.Center)
        }
    }
}

@Composable
private fun Choice(glyph: Glyph, name: String, line: String, onTap: () -> Unit) {
    Row(
        Modifier.tap(onTap = onTap).fillMaxWidth().background(Ink.Raised, RoundedCornerShape(18.dp)).heightIn(min = 72.dp).padding(horizontal = 16.dp, vertical = 14.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        Box(Modifier.size(42.dp).background(Color.White.copy(alpha = 0.07f), CircleShape), Alignment.Center) { Icon(glyph, 19.dp) }
        Column(Modifier.weight(1f)) {
            Strong(name, size = 17.sp)
            Muted(line, size = 15.sp)
        }
        Icon(Glyph.Right, 16.dp, Ink.Muted)
    }
}
