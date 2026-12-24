package dev.kwabena.focus.rules

/** The stricter of the two, setting by setting. */
fun strictest(now: Config, wanted: Config): Config = now.copy(
    groups = join(now.groups, wanted.groups, { it.id }) { a, b -> b.copy(apps = a.apps + b.apps) },
    limits = join(now.limits, wanted.limits, { it.id }) { a, b ->
        a.copy(allow = minOf(a.allow, b.allow), back = strictest(a.back, b.back))
    },
    gate = strictest(now.gate, wanted.gate),
    passes = Passes(
        perWeek = minOf(now.passes.perWeek, wanted.passes.perWeek),
        length = minOf(now.passes.length, wanted.passes.length),
    ),
    focusCloses = now.focusCloses + wanted.focusCloses,
).tidy()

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

private fun <T> join(a: List<T>, b: List<T>, id: (T) -> String, both: (T, T) -> T): List<T> =
    a.map { x -> b.firstOrNull { id(it) == id(x) }?.let { both(x, it) } ?: x } +
        b.filter { y -> a.none { id(it) == id(y) } }

/** Settings that apply from a moment on. */
data class Dated(val from: Long, val config: Config)

fun List<Dated>.at(now: Long): Config = (filter { it.from <= now }.maxByOrNull { it.from } ?: minBy { it.from }).config

/** What the user last asked for, whether or not it applies yet. */
fun List<Dated>.wanted(): Config = maxBy { it.from }.config

/** Stricter changes apply [now]. Looser ones wait until [later], the start of the next day. */
fun List<Dated>.change(wanted: Config, now: Long, later: Long): List<Dated> {
    val strict = strictest(at(now), wanted)
    val past = filter { it.from < now }
    return past + Dated(now, strict) + if (strict == wanted) emptyList() else listOf(Dated(later, wanted))
}
