package dev.kwabena.focus.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.kwabena.focus.R

/** What there is to say about updating on Today: a new version, or that this one is too old for the server. */
data class UpdateNote(val title: String, val line: String, val old: Boolean = false)

data class UpdateState(
    /** Null when none was found, which can be while this one is too old. */
    val version: String?,
    val mine: String,
    val news: List<String> = emptyList(),
    /** How much of it is here, in megabytes, and how much there is. */
    val got: Pair<Int, Int>? = null,
    val here: Boolean = false,
    val busy: Boolean = false,
    /** Android wants a switch turned on before it lets Goose install anything. */
    val first: Boolean = false,
    val problem: String? = null,
)

class UpdateActions(val back: () -> Unit, val get: () -> Unit, val stop: () -> Unit, val install: () -> Unit, val look: () -> Unit)

@Composable
fun UpdateCard(note: UpdateNote, onMore: () -> Unit, onUpdate: () -> Unit, modifier: Modifier = Modifier) {
    @Composable
    fun badge() = Box(Modifier.size(40.dp).background(Ink.Raised, CircleShape), Alignment.Center) { Icon(Glyph.Down, 18.dp) }
    if (note.old) {
        Column(modifier.fillMaxWidth().card().padding(16.dp), Arrangement.spacedBy(14.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                badge()
                Column(Modifier.weight(1f)) {
                    Strong(note.title)
                    Muted(note.line, Modifier.padding(top = 2.dp), 15.sp)
                }
            }
            WideButton("Update", onUpdate, Modifier.fillMaxWidth(), height = 46.dp, size = 16.sp)
        }
    } else {
        Row(modifier.fillMaxWidth().card().padding(start = 16.dp, end = 14.dp, top = 14.dp, bottom = 14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Row(Modifier.weight(1f).tap("What is new", onTap = onMore), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                badge()
                Column {
                    Strong(note.title, lines = 1)
                    Muted(note.line)
                }
            }
            WideButton("Update", onUpdate, height = 44.dp, size = 15.sp)
        }
    }
}

/** What is new, and the way to get it. */
@Composable
fun UpdateScreen(state: UpdateState, actions: UpdateActions) = Page {
    IconButton(Glyph.Back, "Back", actions.back, Modifier.offset(x = (-12).dp), Ink.Muted)
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.Center) {
        // The icon is drawn with room around it, which launchers cut off.
        Box(Modifier.size(76.dp).clip(RoundedCornerShape(19.dp)).background(Ink.Raised), Alignment.Center) {
            Image(painterResource(R.drawable.ic_goose), null, Modifier.requiredSize(114.dp))
        }
        if (state.version == null) {
            Headline("No newer version", "yet", 44.sp, Modifier.padding(top = 26.dp))
            Note("This one is too old for your server. The new one can take a few minutes to show up here.", Modifier.padding(top = 18.dp))
        } else {
            BasicText(
                buildAnnotatedString {
                    append(state.version)
                    withStyle(SpanStyle(color = Ink.Muted)) { append(" is ready") }
                },
                Modifier.padding(top = 26.dp), Type.headline(48.sp),
            )
            Column(Modifier.padding(top = 24.dp), Arrangement.spacedBy(8.dp)) {
                for (line in state.news) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.padding(top = 9.dp).size(5.dp).background(Ink.Muted, CircleShape))
                    Plain(line, line = 1.5f)
                }
            }
        }
        Muted("You have ${state.mine}. Your history and limits stay.", Modifier.padding(top = 24.dp, bottom = 24.dp), 15.sp)
    }
    if (state.problem != null) Plain(state.problem, Modifier.padding(bottom = 14.dp), 15.sp)
    when {
        state.version == null -> WideButton(if (state.busy) "Looking" else "Look again", { if (!state.busy) actions.look() }, Modifier.fillMaxWidth())
        state.got != null -> {
            val (done, all) = state.got
            Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(Ink.Raised).semantics { contentDescription = "$done of $all MB" }) {
                Box(Modifier.fillMaxWidth(if (all == 0) 0f else (done.toFloat() / all).coerceIn(0f, 1f)).fillMaxHeight().background(Ink.Text, CircleShape))
            }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.SpaceBetween) {
                Muted("Getting it")
                if (all > 0) Muted("$done of $all MB")
            }
            TextButton("Stop", actions.stop, Modifier.fillMaxWidth().padding(top = 6.dp), Ink.Muted, Alignment.Center)
        }
        state.here || state.busy -> {
            WideButton(if (state.busy) "One moment" else "Install", { if (!state.busy) actions.install() }, Modifier.fillMaxWidth())
            val line = if (state.busy) "Goose closes for a moment to do it" else if (state.first) "Android first wants you to allow this app to install" else "Android may ask once more"
            Muted(line, Modifier.align(Alignment.CenterHorizontally).padding(top = 16.dp, bottom = 14.dp), 15.sp)
        }
        else -> {
            WideButton("Update", actions.get, Modifier.fillMaxWidth())
            TextButton("Not now", actions.back, Modifier.fillMaxWidth().padding(top = 6.dp), Ink.Muted, Alignment.Center)
        }
    }
}
