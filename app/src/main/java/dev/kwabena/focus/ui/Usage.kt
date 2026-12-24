package dev.kwabena.focus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.kwabena.focus.rules.AppUse
import dev.kwabena.focus.rules.DayUse
import dev.kwabena.focus.rules.HOUR
import dev.kwabena.focus.rules.MINUTE
import dev.kwabena.focus.rules.Usage
import dev.kwabena.focus.watch.SITE
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs

data class UsageState(
    val usage: Usage,
    /** Ids and names. */
    val groups: List<Pair<String, String>>,
    /** The group it is about, or null for the whole phone. */
    val chosen: String?,
    val dayStartHour: Int,
    val zone: ZoneId,
    /** Used on other devices too. */
    val everywhere: Boolean = false,
)

class UsageActions(val choose: (String?) -> Unit, val today: () -> Unit, val limits: () -> Unit)

@Composable
fun UsageScreen(state: UsageState, actions: UsageActions) = Page {
    val usage = state.usage
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        Muted(if (state.everywhere) "Today, on all devices" else "Today")
        Total(usage.total)
        Headline(whenMostly(usage, state.zone), 22.sp, Modifier.padding(top = 8.dp), 1.25f)
        if (usage.stops > 0) Muted("You ran into a limit ${if (usage.stops == 1) "once" else "${usage.stops} times"}", Modifier.padding(top = 4.dp), 15.sp)
        if (state.groups.isNotEmpty()) {
            Row(Modifier.padding(top = 24.dp).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                Option("Everything", state.chosen == null) { actions.choose(null) }
                state.groups.forEach { (id, name) -> Option(name, state.chosen == id) { actions.choose(id) } }
            }
        }
        Week(usage.days, state.dayStartHour)
        val known = LocalApps.current
        // Time in the same app on two devices is one line.
        val apps = usage.apps.groupBy { known.alike(it.app) }.map { (app, uses) -> AppUse(app, uses.sumOf { it.time }, uses.mapNotNull { it.usual }.takeIf { it.isNotEmpty() }?.sum()) }
        Column(Modifier.padding(top = 20.dp)) { apps.sortedByDescending { it.time }.forEach { Used(it) } }
    }
    Nav(Tab.Usage, actions.today, actions.limits, {})
}

/** 1 h 12 min, with the numbers large. */
@Composable
private fun Total(time: Long) {
    val all = time / MINUTE
    BasicText(
        buildAnnotatedString {
            fun unit(text: String) = withStyle(SpanStyle(color = Ink.Muted, fontSize = 28.sp, letterSpacing = (-0.02).em)) { append(text) }
            if (all >= 60) {
                append("${all / 60}")
                unit(" h  ")
            }
            if (all < 60 || all % 60 > 0) {
                append("${all % 60}")
                unit(" min")
            }
        },
        Modifier.padding(top = 4.dp),
        Type.plain(76.sp, weight = FontWeight.Medium, line = 1.05f).copy(letterSpacing = (-0.055).em),
    )
}

private fun whenMostly(usage: Usage, zone: ZoneId): String {
    val from = usage.busiest
    return when {
        usage.total < MINUTE -> "Nothing yet"
        from != null -> "Mostly between ${clockTime(from, zone)} and ${clockTime(from + 2 * Usage.PART, zone)}"
        usage.total < 10 * MINUTE -> "Hardly anything yet"
        else -> "Spread through the day"
    }
}

private val heat = listOf(Color(0xFF1B1916), Color(0xFF332D28), Color(0xFF6D4B41), Color(0xFFC0745F))

private fun warmth(time: Long) = heat[when {
    time < MINUTE -> 0
    time < 15 * MINUTE -> 1
    time < 45 * MINUTE -> 2
    else -> 3
}]

/** Seven days down, the hours across, warmer where more time went. */
@Composable
private fun Week(days: List<DayUse>, dayStartHour: Int) {
    val total = days.sumOf { it.parts.sum() }
    Column(Modifier.padding(top = 24.dp).clearAndSetSemantics { contentDescription = "${spoken(total)} in the last seven days" }, Arrangement.spacedBy(5.dp)) {
        days.forEach { day ->
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                Muted(LocalDate.ofEpochDay(day.day).dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.ENGLISH), Modifier.width(19.dp), 13.sp)
                day.parts.forEach { Box(Modifier.weight(1f).height(18.dp).background(warmth(it), RoundedCornerShape(4.5.dp))) }
            }
        }
        Row(Modifier.padding(top = 3.dp), Arrangement.spacedBy(5.dp)) {
            Box(Modifier.width(19.dp))
            val hours = (Usage.PART / HOUR).toInt()
            repeat(4) { Muted("%02d".format(Locale.ROOT, (dayStartHour + it * 3 * hours) % 24), Modifier.weight(1f), 13.sp) }
        }
    }
}

private fun spoken(time: Long): String {
    val hours = time / HOUR
    val minutes = time % HOUR / MINUTE
    return listOfNotNull("$hours h".takeIf { hours > 0 }, "$minutes min".takeIf { minutes > 0 || hours == 0L }).joinToString(" ")
}

private fun compared(use: AppUse): String {
    val usual = use.usual ?: return ""
    return when {
        abs(use.time - usual) < maxOf(5 * MINUTE, usual / 5) -> "usual"
        use.time < usual -> "less"
        else -> "more"
    }
}

@Composable
private fun Used(use: AppUse) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        AppIcon(use.app, 38.dp, marks = use.app.startsWith(SITE))
        Strong(LocalApps.current.name(use.app), Modifier.weight(1f), lines = 1)
        Muted(compared(use))
        Plain(spoken(use.time))
    }
}
