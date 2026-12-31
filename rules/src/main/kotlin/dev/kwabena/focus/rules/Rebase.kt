package dev.kwabena.focus.rules

/**
 * Two devices changed the same settings at the same time. [mine] and [theirs] were both made from [base], and this is what
 * both of them wanted together. Where they changed the very same thing, [mine] counts.
 *
 * It says nothing about when that applies. Pass it to [change], so that what is looser still waits.
 */
fun rebase(base: Config, mine: Config, theirs: Config): Config {
    val groups = (theirs.groups + mine.groups).map { it.id }.distinct().mapNotNull { rebase(base.find(it), mine.find(it), theirs.find(it)) }
    val ids = groups.map { it.id }.toSet()
    return Config(
        groups = groups.map { it.copy(groups = it.groups intersect ids - it.id) },
        limits = (theirs.limits + mine.limits).map { it.id }.distinct()
            .mapNotNull { id -> pick(base.limits.with(id), mine.limits.with(id), theirs.limits.with(id)) }
            .filter { it.closes in ids && it.counts in ids },
        gate = Gate(
            on = pick(base.gate.on, mine.gate.on, theirs.gate.on),
            closes = pick(base.gate.closes, mine.gate.closes, theirs.gate.closes) intersect ids,
            focus = pick(base.gate.focus, mine.gate.focus, theirs.gate.focus),
            early = pick(base.gate.early, mine.gate.early, theirs.gate.early),
        ),
        passes = Passes(
            perWeek = pick(base.passes.perWeek, mine.passes.perWeek, theirs.passes.perWeek),
            length = pick(base.passes.length, mine.passes.length, theirs.passes.length),
        ),
        focusCloses = pick(base.focusCloses, mine.focusCloses, theirs.focusCloses) intersect ids,
        focusLength = pick(base.focusLength, mine.focusLength, theirs.focusLength),
        dayStartHour = pick(base.dayStartHour, mine.dayStartHour, theirs.dayStartHour),
        sorted = pick(base.sorted, mine.sorted, theirs.sorted),
        night = if (mine.night == null || theirs.night == null) mine.night ?: theirs.night else Night(
            on = pick(base.evening.on, mine.night.on, theirs.night.on),
            closes = pick(base.evening.closes, mine.night.closes, theirs.night.closes) intersect ids,
            from = pick(base.evening.from, mine.night.from, theirs.night.from),
        ),
        rest = if (mine.rest == null || theirs.rest == null) mine.rest ?: theirs.rest else pick(base.restLength, mine.rest, theirs.rest),
    ).tidy()
}

/**
 * Settings from another device, with the evening and the length of a break as they are in [mine] where they say nothing about them.
 * Once those were set, only an app from before them leaves them out, and without the evening that would open what is closed.
 */
fun List<Dated>.keepNew(mine: List<Dated>): List<Dated> = map { (from, config) ->
    val known = mine.at(from)
    Dated(from, config.copy(
        night = config.night ?: known.night?.let { night -> night.copy(closes = night.closes.filter { config.find(it) != null }.toSet()) },
        rest = config.rest ?: known.rest,
    ))
}

private fun rebase(base: Group?, mine: Group?, theirs: Group?): Group? = when {
    base == null -> if (mine == null || theirs == null) mine ?: theirs else rebase(theirs.copy(apps = emptySet(), groups = emptySet()), mine, theirs)
    mine == null -> null
    theirs == null -> mine.takeIf { it != base }
    // The picks mean something else in another kind of group, so they cannot be put together.
    mine.kind != base.kind -> mine
    theirs.kind != base.kind -> theirs
    else -> mine.copy(
        name = pick(base.name, mine.name, theirs.name),
        apps = pick(base.apps, mine.apps, theirs.apps),
        groups = pick(base.groups, mine.groups, theirs.groups),
    )
}

private fun List<Limit>.with(id: String) = firstOrNull { it.id == id }

private fun <T> pick(base: T, mine: T, theirs: T): T = if (mine == base) theirs else mine

/** What either of them added is in, and what either of them took out is not. */
private fun pick(base: Set<String>, mine: Set<String>, theirs: Set<String>): Set<String> = theirs + (mine - base) - (base - mine)

/**
 * Settings from another device, with a group that somebody closed as it was then in [mine], where they do not know it any more. It
 * can have been deleted there before that device heard that it is closed, and its apps have to stay closed all the same.
 */
fun List<Dated>.keepShut(mine: List<Dated>, shuts: List<Shut>): List<Dated> = shuts.fold(this) { list, shut ->
    val was = mine.at(shut.start)
    val given = list.at(shut.start)
    if (given.find(shut.group) != null || was.find(shut.group) == null) list
    // Only for that moment. Right after it, it is what they say.
    else list.filter { it.from != shut.start } + Dated(shut.start, was) + (if (list.any { it.from == shut.start + 1 }) emptyList() else listOf(Dated(shut.start + 1, given)))
}.sortedBy { it.from }

/**
 * What the rules can still look at: how today and yesterday began, what applies now and what is yet to come, and what applied when
 * something in [shuts] was closed. This is what devices send each other. What was only tried on the way is left out, or a day with
 * many changes would be too much to send.
 */
fun List<Dated>.recent(now: Long, days: Days, shuts: List<Shut> = emptyList()): List<Dated> {
    val all = sortedBy { it.from }
    val today = days.start(now)
    val seen = (listOf(days.start(today - 1), today, now) + shuts.map { it.start }).map { time -> all.indexOfLast { it.from <= time }.coerceAtLeast(0) }
    return all.filterIndexed { index, one -> one.from > now || index in seen }
}
