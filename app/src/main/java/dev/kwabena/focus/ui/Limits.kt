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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.kwabena.focus.rules.Back
import dev.kwabena.focus.rules.Config
import dev.kwabena.focus.rules.Limit
import dev.kwabena.focus.rules.MINUTE
import dev.kwabena.focus.rules.strictest

private fun Config.limit(id: String): Limit = limits.first { it.id == id }
private fun Config.with(id: String, change: (Limit) -> Limit) = copy(limits = limits.map { if (it.id == id) change(it) else it })

private val Config.visit get() = minutesUp(limit(Config.VISIT).allow).coerceAtLeast(1)
private val Config.away get() = minutesUp((limit(Config.VISIT).back as Back.Break).away).coerceAtLeast(1)
private val Config.day get() = minutesUp(limit(Config.DAY).allow).coerceAtLeast(1)
private val Config.gateFocus get() = gate.focus / MINUTE

data class LimitsState(
    val standing: Standing,
    val config: Config,
    /** Looser changes are waiting for the next day. */
    val waiting: Boolean,
    val passesLeft: Int,
)

class LimitsActions(val today: () -> Unit, val social: () -> Unit, val mornings: () -> Unit, val setup: () -> Unit)

@Composable
fun LimitsScreen(state: LimitsState, actions: LimitsActions) = Page {
    val config = state.config
    val standing = state.standing
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        Headline("Limits", 36.sp, line = 1.1f)
        Muted(if (standing.closed) "Closed now" else "Open", Modifier.padding(top = 22.dp, bottom = 10.dp))
        Column(Modifier.tap(onTap = actions.social).fillMaxWidth().card().padding(18.dp), Arrangement.spacedBy(18.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                    Strong(standing.name, size = 21.sp)
                    Muted("${config.visit} min on, ${config.away} off, ${config.day} a day")
                }
                if (standing.countdown != null) Dots(standing.countdown, 40.dp)
            }
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                if (standing.apps.isEmpty()) Muted("No apps picked yet", size = 15.sp) else Members(standing.apps, standing.closed)
                Column(horizontalAlignment = Alignment.End) {
                    Strong("${minutesUp(standing.dayLeft)} min")
                    Muted("left today")
                }
            }
        }
        Muted("Around it", Modifier.padding(top = 26.dp, bottom = 2.dp))
        Setting("Morning gate", if (config.gate.on) "Closed until you have done some focus" else "Off", if (config.gate.on) "${config.gateFocus} min" else "", actions.mornings)
        val passes = config.passes
        Setting("Passes", "${minutes(passes.length / MINUTE)} each, back on Monday", "${state.passesLeft} of ${passes.perWeek} left", actions.mornings)
        Setting("Blocking", standing.off ?: "Watching for closed apps", if (standing.off == null) "on" else "off", actions.setup)
        if (state.waiting) Note("Your looser change starts at 04:00.", Modifier.padding(top = 20.dp), 15.sp)
    }
    Nav(today = false, onToday = actions.today, onLimits = {})
}

@Composable
private fun Members(apps: List<String>, closed: Boolean) {
    if (apps.size > 3 || !closed) return AppStack(apps, 42.dp, ring = Ink.CardEnd, show = 4, closed = closed)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        apps.forEach {
            Box {
                AppIcon(it, 42.dp, closed = true)
                Box(Modifier.align(Alignment.BottomEnd).offset(4.dp, 4.dp).size(19.dp).background(Color(0xFF3A352F), CircleShape), Alignment.Center) { Icon(Glyph.Lock, 12.dp) }
            }
        }
    }
}

@Composable
private fun Setting(name: String, line: String, value: String, onTap: () -> Unit) {
    Row(Modifier.tap(onTap = onTap).fillMaxWidth().heightIn(min = 64.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Strong(name)
            Muted(line)
        }
        Muted(value, size = 15.sp)
    }
}

// Editors

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Line(content: @Composable () -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) { content() }

@Composable
private fun Word(text: String) = Plain(text, size = 22.sp, color = Ink.Muted)

@Composable
private fun Chip(text: String, on: Boolean, onTap: () -> Unit, before: (@Composable () -> Unit)? = null) {
    val shape = RoundedCornerShape(13.dp)
    Row(
        Modifier.tap(onTap = onTap).height(46.dp).background(Brush.verticalGradient(listOf(Color(0xFF322E29), Color(0xFF272420))), shape)
            .border(1.5.dp, if (on) Ink.Text else Color.White.copy(alpha = 0.06f), shape).padding(horizontal = 13.dp),
        Arrangement.spacedBy(9.dp), Alignment.CenterVertically,
    ) {
        before?.invoke()
        Strong(text, size = 21.sp)
    }
}

@Composable
private fun EditorTop(onBack: () -> Unit, onSave: () -> Unit) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        IconButton(Glyph.Back, "Back", onBack, Modifier.offset(x = (-12).dp), Ink.Muted)
        TextButton("Save", onSave, align = Alignment.CenterEnd)
    }
}

/** Says when a change would start, so waiting is never a surprise. */
@Composable
private fun WhenItStarts(now: Config, draft: Config) {
    if (draft == now) return
    val strict = strictest(now, draft)
    Note(
        when (strict) {
            draft -> "This is stricter, so it starts *now*."
            now -> "This is looser, so it starts at *04:00*."
            else -> "The stricter part starts *now*, the looser part at *04:00*."
        },
        Modifier.padding(top = 16.dp), 15.sp,
    )
}

private fun step(value: Long, by: Int, small: Int = 1): Long = when {
    by > 0 -> if (value < 10) value + small else value - value % 5 + 5
    else -> if (value <= 10) value - small else (value - 1) - (value - 1) % 5
}

/** The two limits on Social, as a sentence. [now] is what applies, [wanted] what was last asked for. */
@Composable
fun SocialEditor(now: Config, wanted: Config, onBack: () -> Unit, onPick: () -> Unit, onSave: (Config) -> Unit) = Page {
    var visit by rememberSaveable { mutableStateOf(wanted.visit) }
    var away by rememberSaveable { mutableStateOf(wanted.away) }
    var day by rememberSaveable { mutableStateOf(wanted.day) }
    var chosen by rememberSaveable { mutableStateOf("") }
    val draft = wanted
        .with(Config.VISIT) { it.copy(allow = visit * MINUTE, back = Back.Break(away * MINUTE)) }
        .with(Config.DAY) { it.copy(allow = day * MINUTE) }
    val apps = wanted.apps(Config.SOCIAL).sorted()

    EditorTop(onBack) { onSave(draft) }
    Headline("Social", 36.sp, Modifier.padding(top = 8.dp, bottom = 28.dp), 1.1f)
    Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
        Line { Word("Allow"); Chip("$visit min", chosen == "visit", { chosen = "visit" }); Word("of") }
        Line {
            Chip(if (apps.isEmpty()) "Pick apps" else "Social", false, onPick, if (apps.isEmpty()) null else ({ AppStack(apps, 24.dp, ring = Color(0xFF2B2824)) }))
            Word("then")
        }
        Line { Word("close it for"); Chip("$away min", chosen == "away", { chosen = "away" }) }
        Line { Word("No more than"); Chip("$day min", chosen == "day", { chosen = "day" }); Word("a day") }
    }
    WhenItStarts(now, draft)
    Box(Modifier.weight(1f).padding(top = 22.dp)) {
        when (chosen) {
            "visit" -> Stepper("Each visit", "$visit min", { if (visit > 1) visit = step(visit, -1) }, { if (visit < 60) visit = step(visit, 1) })
            "away" -> Stepper("Each break", "$away min", { if (away > 1) away = step(away, -1) }, { if (away < 240) away = step(away, 1) })
            "day" -> Stepper("Each day", "$day min", { if (day > 5) day = step(day, -1) }, { if (day < 480) day = step(day, 1) })
        }
    }
    Strong("How it plays out", Modifier.padding(bottom = 10.dp))
    PlaysOut(visit, away)
    val visits = (day + visit - 1) / visit
    Muted("After ${if (visits == 1L) "one visit" else "$visits visits"} it stays closed until morning.", Modifier.padding(top = 14.dp, bottom = 12.dp), 15.sp)
}

/** Two visits and two breaks, starting at ten. */
@Composable
private fun PlaysOut(visit: Long, away: Long) {
    val share = visit.toFloat() / (visit + away)
    val open = share.coerceIn(0.3f, 0.7f)
    Row(Modifier.fillMaxWidth().card(14.dp).padding(4.dp)) {
        repeat(4) { part ->
            val on = part % 2 == 0
            Box(Modifier.weight(if (on) open else 1 - open).height(46.dp).background(if (on) Ink.Text else Color.Transparent, RoundedCornerShape(10.dp)), Alignment.Center) {
                Strong(if (on) "open" else "closed", size = 14.sp, color = if (on) Ink.Page else Ink.Muted)
            }
        }
    }
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 10.dp)) {
        val starts = listOf(0L, visit, visit + away, 2 * visit + away)
        starts.forEachIndexed { part, minute ->
            Muted("%02d:%02d".format(10 + minute / 60, minute % 60), Modifier.weight(if (part % 2 == 0) open else 1 - open).padding(start = 6.dp))
        }
    }
}

@Composable
fun MorningsEditor(now: Config, wanted: Config, onBack: () -> Unit, onSave: (Config) -> Unit) = Page {
    var on by rememberSaveable { mutableStateOf(wanted.gate.on) }
    var focus by rememberSaveable { mutableStateOf(wanted.gateFocus) }
    var passes by rememberSaveable { mutableStateOf(wanted.passes.perWeek) }
    var length by rememberSaveable { mutableStateOf(wanted.passes.length / MINUTE) }
    var chosen by rememberSaveable { mutableStateOf("") }
    val draft = wanted.copy(
        gate = wanted.gate.copy(on = on, focus = focus * MINUTE),
        passes = wanted.passes.copy(perWeek = passes, length = length * MINUTE),
    )

    EditorTop(onBack) { onSave(draft) }
    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 24.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Headline("Mornings", 36.sp, line = 1.1f)
        Switch(on, "Morning gate") { on = it }
    }
    if (on) {
        Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
            Line { Word("Keep Social closed") }
            Line { Word("until I do"); Chip("$focus min", chosen == "focus", { chosen = "focus" }) }
            Line { Word("of anything on my list") }
        }
    } else {
        Note("Social opens as soon as the day does.")
    }
    Headline("Passes", 26.sp, Modifier.padding(top = 40.dp, bottom = 16.dp), 1.1f)
    Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
        Line { Word("I get"); Chip("$passes", chosen == "passes", { chosen = "passes" }); Word("a week") }
        Line { Word("of"); Chip("$length min", chosen == "length", { chosen = "length" }); Word("each") }
    }
    WhenItStarts(now, draft)
    Box(Modifier.weight(1f).padding(top = 22.dp)) {
        when (chosen) {
            "focus" -> Stepper("Before it opens", "$focus min", { if (focus > 5) focus -= 5 }, { if (focus < 120) focus += 5 })
            "passes" -> Stepper("Each week", "$passes", { if (passes > 0) passes-- }, { if (passes < 7) passes++ })
            "length" -> Stepper("Each pass", "$length min", { if (length > 1) length = step(length, -1) }, { if (length < 30) length = step(length, 1) })
        }
    }
}
