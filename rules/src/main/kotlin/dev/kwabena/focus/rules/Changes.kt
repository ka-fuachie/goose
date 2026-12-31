package dev.kwabena.focus.rules

import dev.kwabena.focus.rules.Group.Kind

/**
 * What may loosen without waiting.
 *
 * [before] is how the day started. A group made since then can be changed freely, and an app that nothing closed then
 * can be kept open: neither ends up looser than the day began. [fresh] are apps that are new on the phone.
 *
 * [answered] are apps that somebody was just asked about. The answer counts at once for those that were never sorted, and only
 * for those. [undone] are apps whose answer is taken back right after it was given.
 */
data class Slack(val before: Config? = null, val fresh: Set<String> = emptySet(), val answered: Set<String> = emptySet(), val undone: Set<String> = emptySet()) {
    /** Groups made today, or that had nothing in them this morning. */
    fun made(group: String) = before != null && before.find(group)?.takeIf { !it.empty } == null
    fun mayOpen(app: String) = app in fresh || (before != null && before.opener(app) == null && before.groupsWith(app).none { before.closes(it) })
}

/** Whether anything ever closes [group]. */
fun Config.closes(group: String): Boolean =
    limits.any { it.closes == group } || group in focusCloses || (gate.on && group in gate.closes) || (night?.on == true && group in night.closes)

/** The stricter of the two, setting by setting. */
fun strictest(now: Config, wanted: Config, slack: Slack = Slack()): Config {
    if (slack.answered.isNotEmpty()) return strictest(now, wanted, slack.copy(fresh = slack.fresh + now.unsorted(slack.answered), answered = emptySet()))
    val made = (now.groups + wanted.groups).filter { it.kind != Kind.Open && slack.made(it.id) }.map { it.id }.toSet()
    val ids = (now.groups + wanted.groups).map { it.id }.distinct()
    val limits = join(now.limits.filter { it.closes !in made }, wanted.limits.filter { it.closes !in made }, { it.id }) { a, b ->
        a.copy(allow = minOf(a.allow, b.allow), back = strictest(a.back, b.back))
    }
    fun closed(a: Set<String>, b: Set<String>) = (a - made) + b
    val strict = now.copy(
        groups = ids.mapNotNull { id ->
            val a = now.find(id)
            val b = wanted.find(id)
            when {
                a == null -> b
                b == null -> a.takeIf { id !in made && it.kind != Kind.Open }
                id in made && b.kind != Kind.Open -> b
                a.kind == Kind.Open -> b
                b.kind == Kind.Open -> a.copy(name = b.name)
                a.kind == Kind.Everything || b.kind == Kind.Everything -> b.copy(kind = Kind.Everything)
                else -> b.copy(apps = a.apps + b.apps, groups = a.groups + b.groups)
            }
        },
        limits = limits + wanted.limits.filter { it.closes in made },
        gate = strictest(now.gate.copy(closes = now.gate.closes - made), wanted.gate).let {
            if (now.gate.on && wanted.gate.on) it.copy(closes = closed(now.gate.closes, wanted.gate.closes)) else it
        },
        passes = Passes(
            perWeek = minOf(now.passes.perWeek, wanted.passes.perWeek),
            length = minOf(now.passes.length, wanted.passes.length),
        ),
        focusCloses = closed(now.focusCloses, wanted.focusCloses),
        // Neither of these closes or opens anything, so there is nothing to wait for.
        focusLength = wanted.focusLength,
        rest = wanted.rest,
        sorted = now.sorted - slack.undone + wanted.sorted,
        night = strictest(now.night?.let { it.copy(closes = it.closes - made) }, wanted.night),
    )
    return strict.letOut(now, wanted, made, slack).tidy()
}

/**
 * What a group leaves out or keeps open is the other way round: the fewer the stricter. These are worked out app by app,
 * because a group inside them may just have grown, and that would let more out.
 */
private fun Config.letOut(now: Config, wanted: Config, made: Set<String>, slack: Slack): Config {
    var config = this
    for (group in groups) {
        if (group.kind == Kind.Picked || group.id in made) continue
        val a = now.find(group.id)
        val b = wanted.find(group.id) ?: continue
        if (b.kind == Kind.Picked && group.kind == Kind.Open) continue
        val before = now.apps(group.id)
        val after = wanted.apps(group.id)
        val out = when {
            group.kind == Kind.Open -> after.filter { it in before && a?.kind == Kind.Open || slack.mayOpen(it) }
            a?.kind != Kind.Everything -> after - before
            b.kind != Kind.Everything -> before - after
            else -> after.filter { it in before || it in slack.fresh }
        }.toSet()
        // Keep how it was put together when that comes to the same.
        val same = listOfNotNull(b, a).map { config.change(group.id) { old -> old.copy(apps = it.apps, groups = it.groups) } }
            .firstOrNull { it.apps(group.id) == out }
        config = same ?: config.change(group.id) { it.copy(apps = out, groups = emptySet()) }
    }
    // One that is new and may not open anything yet has nothing to say until tomorrow.
    val idle = config.groups.filter { it.kind == Kind.Open && now.find(it.id) == null && it.empty && wanted.find(it.id)?.empty == false }.map { it.id }
    return config.copy(groups = config.groups.filter { it.id !in idle })
}

private fun strictest(a: Back, b: Back): Back = when {
    a is Back.Morning || b is Back.Morning -> Back.Morning
    a is Back.Break && b is Back.Break -> Back.Break(maxOf(a.away, b.away))
    a is Back.Window && b is Back.Window -> Back.Window(maxOf(a.length, b.length))
    else -> a
}

private fun strictest(a: Gate, b: Gate): Gate = when {
    a.on && b.on -> a.copy(closes = a.closes + b.closes, focus = maxOf(a.focus, b.focus), early = minOf(a.early, b.early))
    a.on -> a
    else -> b
}

private fun strictest(a: Night?, b: Night?): Night? = when {
    a == null || b == null -> a ?: b
    a.on && b.on -> Night(true, a.closes + b.closes, minOf(a.from, b.from))
    a.on -> a
    else -> b
}

private fun <T> join(a: List<T>, b: List<T>, id: (T) -> String, both: (T, T) -> T): List<T> =
    a.map { x -> b.firstOrNull { id(it) == id(x) }?.let { both(x, it) } ?: x } +
        b.filter { y -> a.none { id(it) == id(y) } }

/** Settings that apply from a moment on. */
data class Dated(val from: Long, val config: Config)

fun List<Dated>.at(now: Long): Config = (filter { it.from <= now }.maxByOrNull { it.from } ?: minBy { it.from }).config

/** What the user last asked for, whether or not it applies yet. */
fun List<Dated>.wanted(): Config = maxBy { it.from }.config

/** Stricter changes apply [now]. Looser ones wait until [later], the start of the next day. */
fun List<Dated>.change(wanted: Config, now: Long, later: Long, slack: Slack = Slack()): List<Dated> {
    val strict = strictest(at(now), wanted, slack)
    val past = filter { it.from < now }
    return past + Dated(now, strict) + if (strict == wanted) emptyList() else listOf(Dated(later, wanted))
}
