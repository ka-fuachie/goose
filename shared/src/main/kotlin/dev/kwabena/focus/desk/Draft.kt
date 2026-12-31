package dev.kwabena.focus.desk

import dev.kwabena.focus.rules.Back
import dev.kwabena.focus.rules.Config
import dev.kwabena.focus.rules.Group
import dev.kwabena.focus.rules.Group.Kind
import dev.kwabena.focus.rules.MINUTE
import dev.kwabena.focus.rules.Night
import dev.kwabena.focus.rules.strictest
import dev.kwabena.focus.ui.clockOf
import dev.kwabena.focus.ui.clockTime
import dev.kwabena.focus.ui.every
import dev.kwabena.focus.ui.together
import dev.kwabena.focus.ui.whole

/** One number up or down: by ones while it is small, and by fives after that. */
fun step(value: Long, up: Boolean): Long = when {
    up -> if (value < 10) value + 1 else value - value % 5 + 5
    else -> if (value <= 10) value - 1 else (value - 1) - (value - 1) % 5
}

/** When a change starts, with what matters between stars. Null when nothing changes. */
fun whenItStarts(now: Config, draft: Config, today: Config): String? = when {
    draft == now -> null
    draft.closesLike(now) -> "This starts *now*."
    today == draft -> if (strictest(now, draft) == draft) "This is stricter, so it starts *now*." else "This starts *now*."
    today == now -> "This is looser, so it starts at *04:00*."
    else -> "The stricter part starts *now*, the looser part at *04:00*."
}

/** A piece of the sentence that says what a group does. */
data class Piece(
    val kind: Kind,
    val text: String,
    /** The limit it is about. */
    val part: String = "",
    val apps: List<String> = emptyList(),
) {
    enum class Kind {
        Word,
        /** Can be changed. */
        Number,
        /** Leads to picking. */
        Picks,
        /** The same, and stands for every app there is. */
        All,
        /** Takes a limit out. */
        Remove,
    }
    val isWord get() = kind == Kind.Word
    val isNumber get() = kind == Kind.Number
    val isRemove get() = kind == Kind.Remove
    val isAll get() = kind == Kind.All

    companion object {
        fun word(text: String) = Piece(Kind.Word, text)
        fun number(part: String, text: String) = Piece(Kind.Number, text, part)
        fun remove(part: String, text: String) = Piece(Kind.Remove, text, part)
    }
}

/** A number being changed. */
data class Stepped(val label: String, val value: String)

/** A group while it is being edited. Nothing applies until [save]. */
class Draft(private val desk: Desk, private val face: Face, val id: String) {
    private val start: Config = desk.config
    var config: Config = desk.wanted.let { if (it.find(id) != null) it else it.with(id, start) }
        private set

    init {
        if (config.find(id) == null) {
            config = config.limited(Group(id, "", emptySet()), null, 15 * MINUTE to 60 * MINUTE, null).let { it.copy(focusCloses = it.focusCloses + id) }
        }
    }

    val group: Group get() = config.find(id)!!
    val fresh: Boolean = desk.wanted.find(id) == null && start.find(id) == null
    val essentials: Boolean get() = id == Config.ESSENTIALS
    val changed: Boolean get() = config != desk.wanted

    /** 0 for only some, 1 for everything, 2 for never close. */
    val kind: Int get() = group.kind.ordinal
    /** Groups this one is in, or null. Its kind cannot change then. */
    val partOf: String? get() = config.groups.filter { id in it.groups }.map { it.name }.takeIf { it.isNotEmpty() }?.let { "Part of ${it.together()}" }
    val picked: List<String> get() = config.apps(id).sorted()
    /** The same, with an app that is on two devices only once. */
    private val own get() = picked.map(face::alike).distinct()

    private val visit get() = config.visit(id)?.let { whole(it.allow) to whole((it.back as Back.Break).away) }
    private val window get() = config.window(id)?.let { whole(it.allow) to whole((it.back as Back.Window).length) }
    private val day get() = config.day(id)?.let { whole(it.allow) }

    private fun set(visit: Pair<Long, Long>? = this.visit, window: Pair<Long, Long>? = this.window, day: Long? = this.day) {
        fun millis(pair: Pair<Long, Long>?) = pair?.let { it.first * MINUTE to it.second * MINUTE }
        config = config.limited(group, millis(visit), millis(window), day?.let { it * MINUTE })
    }

    fun name(text: String) { config = config.change(id) { it.copy(name = text) } }

    fun become(kind: Int) {
        val to = Kind.entries[kind]
        val from = group.kind
        if (to == from) return
        // What was picked means the opposite for everything, so start over, or from what it was.
        val was = start.find(id)?.takeIf { it.kind == to }
        val keeps = to != Kind.Everything && from != Kind.Everything
        val changed = group.copy(kind = to, apps = if (keeps) group.apps else was?.apps.orEmpty(), groups = if (keeps) group.groups else was?.groups.orEmpty())
        config = if (to != Kind.Open) config.change(id) { changed } else config.limited(changed, null, null, null).unclosed(id)
    }

    fun pick(apps: Set<String>, groups: Set<String>) { config = config.change(id) { it.copy(apps = apps, groups = groups) } }

    /** What it does, line by line. */
    val lines: List<List<Piece>> get() {
        val visit = visit
        val window = window
        val day = day
        val kind = group.kind
        fun picks(text: String) = Piece(Piece.Kind.Picks, text, apps = own)
        val members = if (kind == Kind.Everything) Piece(Piece.Kind.All, "everything")
        else picks(if (picked.isEmpty()) "Pick apps" else group.name.trim().ifEmpty { "these" })
        if (kind == Kind.Open) return listOf(listOf(Piece.word("Never close"), members))
        return buildList {
            if (visit != null) {
                add(listOf(Piece.word("Allow"), Piece.number("visit", "${visit.first} min"), Piece.word("of"), members, Piece.word("then")))
                add(listOf(Piece.word("close it for"), Piece.number("away", "${visit.second} min"), Piece.remove("visit", "the breaks")))
            } else add(listOf(Piece.word("Keep"), members, Piece.word(if (window == null && day == null) "without a limit" else "to")))
            if (window != null) add(listOfNotNull(
                Piece.word("No more than").takeIf { visit != null }, Piece.number("window", "${window.first} min"), Piece.word("every"),
                Piece.number("length", every(window.second)), Piece.remove("window", "the window"),
            ))
            if (day != null) add(listOfNotNull(
                if (window != null) Piece.word("and") else Piece.word("No more than").takeIf { visit != null },
                Piece.number("day", "$day min"), Piece.word("a day"), Piece.remove("day", "the daily total"),
            ))
            if (kind == Kind.Everything) add(listOf(Piece.word("except"), picks(own.let { when (it.size) { 0 -> "nothing"; 1 -> face.name(it[0]); else -> "${it.size} apps" } })))
        }
    }

    /** Limits it does not have yet: "visit", "window" and "day". */
    val missing: List<String> get() = if (group.kind == Kind.Open) emptyList()
    else listOfNotNull("visit".takeIf { visit == null }, "window".takeIf { window == null }, "day".takeIf { day == null })

    fun add(part: String) = when (part) {
        "visit" -> set(visit = 5L to 5L)
        "window" -> set(window = 15L to 60L)
        else -> set(day = 45L)
    }

    fun remove(part: String) = when (part) {
        "visit" -> set(visit = null)
        "window" -> set(window = null)
        else -> set(day = null)
    }

    /** What to say while [part] is being changed. Null when it is not there any more. */
    fun step(part: String): Stepped? = when (part) {
        "visit" -> visit?.let { Stepped("Each visit", "${it.first} min") }
        "away" -> visit?.let { Stepped("Each break", "${it.second} min") }
        "window" -> window?.let { Stepped("Each time", "${it.first} min") }
        "length" -> window?.let { Stepped("Starting when you open it", "${it.second} min") }
        "day" -> day?.let { Stepped("Each day", "$it min") }
        else -> null
    }

    fun change(part: String, up: Boolean) {
        val visit = visit
        val window = window
        val day = day
        when (part) {
            "visit" -> if (visit != null) set(visit = step(visit.first, up).coerceIn(1, 60) to visit.second)
            "away" -> if (visit != null) set(visit = visit.first to step(visit.second, up).coerceIn(1, 240))
            "window" -> if (window != null) set(window = step(window.first, up).coerceIn(1, maxOf(1, window.second - 5)) to window.second)
            "length" -> if (window != null) (window.second + if (up) 15 else -15).let { if (it > window.first && it <= 360) set(window = window.first to it) }
            "day" -> if (day != null) set(day = step(day, up).coerceIn(5, 480))
        }
    }

    var inFocus: Boolean
        get() = id in config.focusCloses
        set(on) { config = config.copy(focusCloses = if (on) config.focusCloses + id else config.focusCloses - id) }
    var inMorning: Boolean
        get() = id in config.gate.closes
        set(on) { config = config.copy(gate = config.gate.copy(closes = if (on) config.gate.closes + id else config.gate.closes - id)) }
    val hasMorning: Boolean get() = config.gate.on

    /** What there is to know about it before saving. */
    val notes: List<String> get() = buildList {
        val open = config.groups.filter { it.kind == Kind.Open }
        val clash = if (group.kind == Kind.Picked) picked.mapNotNull { app -> config.opener(app)?.let { app to it.name } } else emptyList()
        when {
            group.kind == Kind.Open -> add("These stay open whatever another group says." + if (essentials) " Settings and Finder are always here." else "")
            group.kind == Kind.Everything && open.isNotEmpty() -> add("What is in *${open.map { it.name }.together()}* stays open too, and apps you install later count.")
            clash.isNotEmpty() -> add("*${clash.map { face.name(it.first) }.together()}* ${if (clash.size == 1) "stays" else "stay"} open, because of ${clash.map { it.second }.distinct().together()}.")
        }
        whenItStarts(start, config, desk.today(config))?.let(::add)
        desk.closing(id, config)?.let { add("You have used that up already, so it closes right away, until *${clockTime(it, desk.zone)}*.") }
    }

    /** Minutes open and closed, for the drawing of how it plays out. Empty without breaks. */
    val plays: List<Long> get() = visit?.let { listOf(it.first, it.second) }.orEmpty()
    val playsNote: String? get() {
        val visit = visit ?: return null
        val visits = ((day ?: return null) + visit.first - 1) / visit.first
        return "After ${if (visits == 1L) "one visit" else "$visits visits"} it stays closed until morning."
    }

    fun save() = desk.change(config.copy(groups = config.groups.map { it.copy(name = it.name.trim().ifEmpty { "Group" }) }))
    val removable: Boolean get() = !essentials && desk.wanted.find(id) != null
    fun delete() = desk.change(desk.wanted.without(id))
}

/** A group, and whether it was chosen. */
data class Chosen(val id: String, val name: String, val on: Boolean)

/** The morning gate, the evening and the passes while they are being edited. */
class Mornings(private val desk: Desk) {
    var config: Config = desk.wanted
        private set
    var on: Boolean
        get() = config.gate.on
        set(value) { config = config.copy(gate = config.gate.copy(on = value)) }
    val focus: Long get() = config.gate.focus / MINUTE
    val passes: Int get() = config.passes.perWeek
    val length: Long get() = config.passes.length / MINUTE
    /** The groups that wait for it. */
    val closes: String get() = config.groups.filter { it.id in config.gate.closes }.map { it.name }.together().ifEmpty { "nothing" }
    /** What the focus timer counts down from, and how long a break after it is. */
    val timer: Long get() = config.focusLength / MINUTE
    val rest: Long get() = config.restLength / MINUTE
    /** The evening. */
    var winds: Boolean
        get() = config.evening.on
        set(value) { night { it.copy(on = value) } }
    /** 22:30 */
    val from: String get() = clockOf(config.evening.from)
    val evenings: String get() = config.groups.filter { it.id in config.evening.closes }.map { it.name }.together().ifEmpty { "nothing" }
    /** Every group that can close then, and whether it does. */
    val choices: List<Chosen> get() = config.groups.filter { it.kind != Kind.Open }.map { Chosen(it.id, it.name, it.id in config.evening.closes) }
    fun choose(group: String, on: Boolean) = night { it.copy(closes = if (on) it.closes + group else it.closes - group) }
    /** Putting it back as it was is not a change. */
    private fun night(change: (Night) -> Night) { config = config.copy(night = change(config.evening).let { if (it == desk.wanted.evening) desk.wanted.night else it }) }

    val note: String? get() = whenItStarts(desk.config, config, desk.today(config))
    val changed: Boolean get() = config != desk.wanted

    fun change(part: String, up: Boolean) {
        if (part == "from") return night { it.copy(from = (it.from + if (up) Night.STEP else -Night.STEP).coerceIn(Night.TIMES)) }
        config = when (part) {
            "focus" -> config.copy(gate = config.gate.copy(focus = step(focus, up).coerceIn(1, 120) * MINUTE))
            "timer" -> config.copy(focusLength = step(timer, up).coerceIn(1, 120) * MINUTE)
            "rest" -> desk.wanted.rests(step(rest, up).coerceIn(1, 60) * MINUTE).let { config.copy(rest = it.rest) }
            "passes" -> config.copy(passes = config.passes.copy(perWeek = (passes + if (up) 1 else -1).coerceIn(0, 14)))
            else -> config.copy(passes = config.passes.copy(length = step(length, up).coerceIn(1, 60) * MINUTE))
        }
    }

    fun save() = desk.change(config)
}
