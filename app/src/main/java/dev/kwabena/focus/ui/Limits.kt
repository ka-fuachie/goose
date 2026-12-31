package dev.kwabena.focus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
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
import dev.kwabena.focus.desk.whenItStarts
import dev.kwabena.focus.rules.Back
import dev.kwabena.focus.rules.Config
import dev.kwabena.focus.rules.Group.Kind
import dev.kwabena.focus.rules.MINUTE
import dev.kwabena.focus.rules.Night
import dev.kwabena.focus.rules.strictest
import dev.kwabena.focus.watch.SITE

private fun Config.names(groups: Set<String>) = this.groups.filter { it.id in groups }.map { it.name }

data class LimitsState(
    val standings: List<Standing>,
    val config: Config,
    /** Looser changes are waiting for the next day. */
    val waiting: Boolean,
    val passesLeft: Int,
    /** "3 in the last week" */
    val changes: String = "",
    /** Why nothing is being blocked, if so. */
    val off: String? = null,
    /** Names of the other devices that share these limits, or null when nothing is shared, and whether they are up to date. */
    val devices: List<String>? = null,
    val live: Boolean = true,
    /** The server answers and still did not take something. */
    val stuck: Boolean = false,
    /** Apps a group with everything in it has, and nobody said anything about. */
    val unsorted: Int = 0,
)

class LimitsActions(
    val today: () -> Unit,
    val usage: () -> Unit,
    val group: (String) -> Unit,
    val add: () -> Unit,
    val mornings: () -> Unit,
    val setup: () -> Unit,
    val changes: () -> Unit,
    val devices: () -> Unit,
    val sort: () -> Unit = {},
    val close: () -> Unit = {},
)

@Composable
fun LimitsScreen(state: LimitsState, actions: LimitsActions) = Page {
    val config = state.config
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Headline("Limits", 36.sp, line = 1.1f)
            IconButton(Glyph.Plus, "Add a group", actions.add, Modifier.offset(x = 11.dp))
        }
        val (quiet, limited) = state.standings.partition { it.quiet }
        val (closed, open) = limited.partition { it.closed }
        // There is always one list with it, for as long as there is something to close.
        val closable = config.groups.any { it.kind != Kind.Open && !it.empty }
        if (closed.isNotEmpty()) {
            Part("Closed now", actions.close.takeIf { closable && open.isEmpty() })
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { closed.forEach { GroupCard(it) { actions.group(it.id) } } }
        }
        if (open.isNotEmpty()) {
            Part("Open", actions.close.takeIf { closable })
            // One group has room for a card. More are easier to compare as a list.
            if (limited.size == 1) GroupCard(open[0]) { actions.group(open[0].id) } else open.forEach { GroupRow(it) { actions.group(it.id) } }
        }
        if (quiet.isNotEmpty()) {
            Part("Without limits", actions.close.takeIf { closable && limited.isEmpty() })
            quiet.forEach { GroupRow(it) { actions.group(it.id) } }
        }
        Muted("Around it", Modifier.padding(top = 26.dp, bottom = 2.dp))
        if (state.unsorted > 0) Setting("Sort your apps", "Say which of them count", "${state.unsorted} left", actions.sort)
        val gate = config.gate
        val waiting = config.names(gate.closes)
        Setting(
            "Morning gate",
            when {
                !gate.on -> "Off"
                waiting.isEmpty() -> "No group waits for it"
                limited.size == 1 -> "Closed until you have done some focus"
                else -> "${waiting.together()}, until you have done some focus"
            },
            if (gate.on) "${gate.focus / MINUTE} min" else "", actions.mornings,
        )
        val night = config.evening
        val ending = config.names(night.closes)
        Setting(
            "Wind-down", if (!night.on) "Off" else if (ending.isEmpty()) "No group closes for it" else "${ending.together()}, until morning",
            if (night.on) clockOf(night.from) else "", actions.mornings,
        )
        Setting("Focus timer", "Then a break of ${minutes(config.restLength / MINUTE)}", "${config.focusLength / MINUTE} min", actions.mornings)
        val passes = config.passes
        Setting("Passes", "${minutes(passes.length / MINUTE)} each, back on Monday", "${state.passesLeft} of ${passes.perWeek} left", actions.mornings)
        Setting("Blocking", state.off ?: "Watching for closed apps and sites", if (state.off == null) "on" else "off", actions.setup)
        Setting(
            "Devices", when {
                state.devices == null -> "Share these limits with a Mac"
                state.devices.isEmpty() -> "No other device yet"
                else -> "Shared with ${state.devices.together()}"
            },
            if (state.devices == null) "" else if (state.stuck) "not in step" else if (state.live) "on" else "offline", actions.devices,
        )
        Setting("Changes", "What you changed here, and when", state.changes, actions.changes)
        if (state.waiting) Note("Your looser change starts at 04:00.", Modifier.padding(top = 20.dp), 15.sp)
    }
    Nav(Tab.Limits, actions.today, {}, actions.usage)
}

/** The name of a list of groups, with a way to close some of them next to it. */
@Composable
private fun Part(name: String, onClose: (() -> Unit)?) {
    if (onClose == null) return Muted(name, Modifier.padding(top = 22.dp, bottom = 10.dp))
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Muted(name)
        Box(Modifier.tap(onTap = onClose).heightIn(min = 44.dp), Alignment.Center) { Muted("Close now") }
    }
}

@Composable
private fun GroupCard(standing: Standing, onTap: () -> Unit) {
    Column(Modifier.tap(onTap = onTap).fillMaxWidth().card().padding(18.dp), Arrangement.spacedBy(18.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                Strong(standing.name, size = 21.sp)
                Muted(standing.about)
            }
            standing.countdown?.let { Dots(it, 30.dp) }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            if (standing.apps.isEmpty()) Muted("No apps picked yet", size = 15.sp) else Members(standing.apps, standing.closed)
            Left(standing)
        }
    }
}

@Composable
private fun GroupRow(standing: Standing, onTap: () -> Unit) {
    Row(Modifier.tap(onTap = onTap).fillMaxWidth().heightIn(min = 64.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        if (standing.apps.isNotEmpty()) AppStack(standing.apps, 30.dp)
        Column(Modifier.weight(1f)) {
            Strong(standing.name, lines = 1)
            Muted(if (standing.apps.isEmpty()) "No apps picked yet" else standing.about)
        }
        standing.left?.let { Muted("${minutesUp(it)} min left", size = 15.sp) }
    }
}

@Composable
private fun Members(apps: List<String>, closed: Boolean) {
    if (apps.size > 3 || !closed) return AppStack(apps, 42.dp, ring = Ink.CardEnd, closed = closed)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        apps.forEach {
            Box {
                AppIcon(it, 42.dp, closed = true, marks = it.startsWith(SITE))
                Box(Modifier.align(Alignment.BottomEnd).offset(4.dp, 4.dp).size(19.dp).background(Color(0xFF3A352F), CircleShape), Alignment.Center) { Icon(Glyph.Lock, 12.dp) }
            }
        }
    }
}

@Composable
private fun Setting(name: String, line: String, value: String, onTap: () -> Unit) {
    Row(Modifier.tap(onTap = onTap).fillMaxWidth().heightIn(min = 64.dp).padding(vertical = 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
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
private fun WhenItStarts(now: Config, draft: Config, today: Config = strictest(now, draft)) {
    Note(whenItStarts(now, draft, today) ?: return, Modifier.padding(top = 16.dp), 15.sp)
}

private fun step(value: Long, by: Int, small: Int = 1): Long = when {
    by > 0 -> if (value < 10) value + small else value - value % 5 + 5
    else -> if (value <= 10) value - small else (value - 1) - (value - 1) % 5
}

@Composable
private fun Remove(what: String, onTap: () -> Unit) = IconButton(Glyph.Cross, "Remove $what", onTap, Modifier.offset(x = (-6).dp), Ink.Muted, 13.dp)

@Composable
private fun Add(what: String, onTap: () -> Unit) =
    Box(Modifier.tap(onTap = onTap).heightIn(min = 44.dp).padding(end = 12.dp), Alignment.CenterStart) { Muted("+ $what", size = 15.sp) }

/**
 * A group and its limits, as a sentence. [now] is what applies, [draft] what it would become, and [today] what of that starts at once.
 * [closing] is when it would open again, if saving closes it right away. Nothing is kept until [onSave]. [onDelete] is null when it has to stay.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GroupEditor(
    id: String, now: Config, draft: Config, today: Config, closing: String?,
    onChange: (Config) -> Unit, onBack: () -> Unit, onPick: () -> Unit, onSave: () -> Unit, onDelete: (() -> Unit)?,
) = Page(Modifier.imePadding()) {
    var chosen by rememberSaveable { mutableStateOf("") }
    val names = LocalApps.current
    val group = draft.find(id)!!
    val kind = group.kind
    val visit = draft.visit(id)?.let { whole(it.allow) to whole((it.back as Back.Break).away) }
    val window = draft.window(id)?.let { whole(it.allow) to whole((it.back as Back.Window).length) }
    val day = draft.day(id)?.let { whole(it.allow) }
    fun millis(pair: Pair<Long, Long>?) = pair?.let { it.first * MINUTE to it.second * MINUTE }
    fun set(newVisit: Pair<Long, Long>? = visit, newWindow: Pair<Long, Long>? = window, newDay: Long? = day) =
        onChange(draft.limited(group, millis(newVisit), millis(newWindow), newDay?.let { it * MINUTE }))
    fun become(to: Kind) {
        if (to == kind) return
        chosen = ""
        // What was picked means the opposite for everything, so start over, or from what it was.
        val was = now.find(id)?.takeIf { it.kind == to }
        val keeps = to != Kind.Everything && kind != Kind.Everything
        val changed = group.copy(kind = to, apps = if (keeps) group.apps else was?.apps.orEmpty(), groups = if (keeps) group.groups else was?.groups.orEmpty())
        if (to != Kind.Open) return onChange(draft.change(id) { changed })
        val free = draft.limited(changed, null, null, null)
        onChange(free.unclosed(id))
    }

    EditorTop(onBack, onSave)
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        Entry(
            group.name, { name -> onChange(draft.change(id) { it.copy(name = name) }) },
            "Name it", Modifier.padding(top = 8.dp, bottom = 20.dp), Type.headline(36.sp, line = 1.1f),
        )
        val holders = draft.groups.filter { id in it.groups }.map { it.name }
        if (id != Config.ESSENTIALS && holders.isEmpty()) {
            FlowRow(Modifier.padding(bottom = 22.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
                Option("Only some", kind == Kind.Picked) { become(Kind.Picked) }
                Option("Everything", kind == Kind.Everything) { become(Kind.Everything) }
                Option("Never close", kind == Kind.Open) { become(Kind.Open) }
            }
        } else if (holders.isNotEmpty()) Muted("Part of ${holders.together()}", Modifier.padding(bottom = 20.dp), 15.sp)

        val picked = draft.apps(id).sorted()
        val own = group.name.trim().ifEmpty { "these" }
        @Composable
        fun picks(text: String) = Chip(
            text, false, onPick, if (picked.isEmpty()) null else ({ AppStack(picked, 24.dp, ring = Color(0xFF2B2824)) }),
        )
        @Composable
        fun members() = when {
            kind == Kind.Everything -> Chip("everything", false, onPick, { Icon(Glyph.Everything, 18.dp, Ink.Muted) })
            else -> picks(if (picked.isEmpty()) "Pick apps" else own)
        }
        if (kind == Kind.Open) {
            Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
                Line { Word("Never close"); members() }
            }
            Note(
                if (id == Config.ESSENTIALS) "These stay open whatever another group says. Phone, clock and Settings are always here."
                else "These stay open whatever another group says.",
                Modifier.padding(top = 20.dp), 15.sp,
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
                if (visit != null) {
                    Line { Word("Allow"); Chip("${visit.first} min", chosen == "visit", { chosen = "visit" }); Word("of") }
                    Line { members(); Word("then") }
                    Line {
                        Word("close it for"); Chip("${visit.second} min", chosen == "away", { chosen = "away" })
                        Remove("the breaks") { set(newVisit = null) }
                    }
                } else {
                    Line { Word("Keep"); members(); Word(if (window == null && day == null) "without a limit" else "to") }
                }
                if (window != null) Line {
                    if (visit != null) Word("No more than")
                    Chip("${window.first} min", chosen == "window", { chosen = "window" })
                    Word("every")
                    Chip(every(window.second), chosen == "length", { chosen = "length" })
                    Remove("the window") { set(newWindow = null) }
                }
                if (day != null) Line {
                    if (window != null) Word("and") else if (visit != null) Word("No more than")
                    Chip("$day min", chosen == "day", { chosen = "day" })
                    Word("a day")
                    Remove("the daily total") { set(newDay = null) }
                }
                if (kind == Kind.Everything) Line { Word("except"); picks(if (picked.isEmpty()) "nothing" else if (picked.size == 1) names.name(picked[0]) else "${picked.size} apps") }
            }
            FlowRow(Modifier.padding(top = 8.dp)) {
                if (visit == null) Add("breaks") { set(newVisit = 5L to 5L); chosen = "visit" }
                if (window == null) Add("every hour") { set(newWindow = 15L to 60L); chosen = "window" }
                if (day == null) Add("daily total") { set(newDay = 45L); chosen = "day" }
            }
            Box(Modifier.padding(vertical = 8.dp)) {
                when {
                    chosen == "visit" && visit != null -> Stepper("Each visit", "${visit.first} min", { if (visit.first > 1) set(step(visit.first, -1) to visit.second) }, { if (visit.first < 60) set(step(visit.first, 1) to visit.second) })
                    chosen == "away" && visit != null -> Stepper("Each break", "${visit.second} min", { if (visit.second > 1) set(visit.first to step(visit.second, -1)) }, { if (visit.second < 240) set(visit.first to step(visit.second, 1)) })
                    chosen == "window" && window != null -> Stepper("Each time", "${window.first} min", { if (window.first > 1) set(newWindow = step(window.first, -1) to window.second) }, { if (window.first < window.second - 5) set(newWindow = step(window.first, 1) to window.second) })
                    chosen == "length" && window != null -> Stepper("Starting when you open it", "${window.second} min", { if (window.second - 15 > window.first) set(newWindow = window.first to window.second - 15) }, { if (window.second < 360) set(newWindow = window.first to window.second + 15) })
                    chosen == "day" && day != null -> Stepper("Each day", "$day min", { if (day > 5) set(newDay = step(day, -1)) }, { if (day < 480) set(newDay = step(day, 1)) })
                }
            }
            val open = draft.groups.filter { it.kind == Kind.Open }
            val clash = if (kind == Kind.Picked) picked.mapNotNull { app -> draft.opener(app)?.let { app to it.name } } else emptyList()
            if (kind == Kind.Everything && open.isNotEmpty()) Note("What is in *${open.map { it.name }.together()}* stays open too, and apps you install later count.", Modifier.padding(top = 8.dp), 15.sp)
            if (clash.isNotEmpty()) Note(
                "*${clash.map { names.name(it.first) }.together()}* ${if (clash.size == 1) "stays" else "stay"} open, because of ${clash.map { it.second }.distinct().together()}.",
                Modifier.padding(top = 8.dp), 15.sp,
            )
        }
        WhenItStarts(now, draft, today)
        if (closing != null) Note("You have used that up already, so it closes right away, until *$closing*.", Modifier.padding(top = 16.dp), 15.sp)
        if (kind != Kind.Open) Column(Modifier.padding(top = 20.dp)) {
            Choice("Closed while you focus", id in draft.focusCloses) { onChange(draft.copy(focusCloses = if (it) draft.focusCloses + id else draft.focusCloses - id)) }
            if (draft.gate.on) Choice("Closed until your morning focus", id in draft.gate.closes) {
                onChange(draft.copy(gate = draft.gate.copy(closes = if (it) draft.gate.closes + id else draft.gate.closes - id)))
            }
        }
        if (visit != null) {
            Strong("How it plays out", Modifier.padding(top = 24.dp, bottom = 10.dp))
            PlaysOut(visit.first, visit.second)
            if (day != null) {
                val visits = (day + visit.first - 1) / visit.first
                Muted("After ${if (visits == 1L) "one visit" else "$visits visits"} it stays closed until morning.", Modifier.padding(top = 14.dp), 15.sp)
            }
        }
        if (onDelete != null) TextButton("Delete this group", onDelete, Modifier.padding(top = 20.dp), Ink.Muted)
    }
}

@Composable
private fun Choice(name: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Rule()
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Plain(name, Modifier.weight(1f))
        Switch(on, name, onChange)
    }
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
    var focus by rememberSaveable { mutableStateOf(wanted.gate.focus / MINUTE) }
    var passes by rememberSaveable { mutableStateOf(wanted.passes.perWeek) }
    var length by rememberSaveable { mutableStateOf(wanted.passes.length / MINUTE) }
    var timer by rememberSaveable { mutableStateOf(wanted.focusLength / MINUTE) }
    var rest by rememberSaveable { mutableStateOf(wanted.restLength / MINUTE) }
    var winds by rememberSaveable { mutableStateOf(wanted.evening.on) }
    var from by rememberSaveable { mutableStateOf(wanted.evening.from) }
    var closes by rememberSaveable { mutableStateOf(wanted.evening.closes.toList()) }
    var chosen by rememberSaveable { mutableStateOf("") }
    val draft = wanted.copy(
        gate = wanted.gate.copy(on = on, focus = focus * MINUTE),
        passes = wanted.passes.copy(perWeek = passes, length = length * MINUTE),
        // Putting it back as it was is not a change.
        night = Night(winds, closes.toSet(), from).let { if (it == wanted.evening) wanted.night else it },
        focusLength = timer * MINUTE,
        rest = wanted.rests(rest * MINUTE).rest,
    )

    EditorTop(onBack) { onSave(draft) }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 24.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Headline("Mornings", 36.sp, line = 1.1f)
            Switch(on, "Morning gate") { on = it }
        }
        val names = wanted.names(wanted.gate.closes)
        if (on) {
            Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
                Line { Word("Keep ${names.together().ifEmpty { "nothing" }} closed") }
                Line { Word("until I do"); Chip("$focus min", chosen == "focus", { chosen = "focus" }) }
                Line { Word("of anything on my list") }
            }
        } else {
            Note("${names.together().ifEmpty { "Everything" }} ${if (names.size > 1) "open" else "opens"} as soon as the day does.")
        }
        if (chosen == "focus") Stepper("Before it opens", "$focus min", { if (focus > 5) focus -= 5 }, { if (focus < 120) focus += 5 }, Modifier.padding(top = 16.dp))
        Headline("Focus", 26.sp, Modifier.padding(top = 40.dp, bottom = 16.dp), 1.1f)
        Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
            Line { Word("Focus for"); Chip("$timer min", chosen == "timer", { chosen = "timer" }) }
            Line { Word("then a break of"); Chip("$rest min", chosen == "rest", { chosen = "rest" }) }
        }
        when (chosen) {
            "timer" -> Stepper("Until it rings", "$timer min", { if (timer > 1) timer = step(timer, -1) }, { if (timer < 120) timer = step(timer, 1) }, Modifier.padding(top = 16.dp))
            "rest" -> Stepper("Each break", "$rest min", { if (rest > 1) rest = step(rest, -1) }, { if (rest < 60) rest = step(rest, 1) }, Modifier.padding(top = 16.dp))
        }
        Headline("Passes", 26.sp, Modifier.padding(top = 40.dp, bottom = 16.dp), 1.1f)
        Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
            Line { Word("I get"); Chip("$passes", chosen == "passes", { chosen = "passes" }); Word("a week") }
            Line { Word("of"); Chip("$length min", chosen == "length", { chosen = "length" }); Word("each") }
        }
        when (chosen) {
            "passes" -> Stepper("Each week", "$passes", { if (passes > 0) passes-- }, { if (passes < 7) passes++ }, Modifier.padding(top = 16.dp))
            "length" -> Stepper("Each pass", "$length min", { if (length > 1) length = step(length, -1) }, { if (length < 30) length = step(length, 1) }, Modifier.padding(top = 16.dp))
        }
        Row(Modifier.fillMaxWidth().padding(top = 40.dp, bottom = 16.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Headline("Evenings", 26.sp, line = 1.1f)
            Switch(winds, "Wind-down") { winds = it }
        }
        val ending = wanted.names(closes.toSet())
        if (winds) {
            Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
                Line { Word("Close"); Chip(ending.together().ifEmpty { "nothing" }, chosen == "closes", { chosen = "closes" }) }
                Line { Word("at"); Chip(clockOf(from), chosen == "from", { chosen = "from" }); Word("until morning") }
            }
            if (chosen == "from") Stepper("Each evening", clockOf(from), { from = (from - Night.STEP).coerceIn(Night.TIMES) }, { from = (from + Night.STEP).coerceIn(Night.TIMES) }, Modifier.padding(top = 16.dp))
            if (chosen == "closes") Column(Modifier.padding(top = 16.dp)) {
                for (group in wanted.groups) if (group.kind != Kind.Open) Choice(group.name, group.id in closes) { closes = if (it) closes + group.id else closes - group.id }
            }
        } else {
            Note("Nothing closes for the night.")
        }
        WhenItStarts(now, draft)
        Spacer(Modifier.height(22.dp))
    }
}
