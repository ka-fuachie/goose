package dev.kwabena.focus.rules

import java.time.LocalDateTime
import java.time.ZoneOffset

const val LOOPS = "loops"
const val CHIRP = "chirp"
const val MAPS = "maps"

/** Tuesday 22 December 2026 unless another day is given. */
fun at(hour: Int, minute: Int, second: Int = 0, day: Int = 22): Long =
    LocalDateTime.of(2026, 12, day, hour, minute, second).toInstant(ZoneOffset.UTC).toEpochMilli()

fun Int.min() = this * MINUTE

fun use(app: String, from: Long, minutes: Int) = Use(app, Span(from, from + minutes.min()))

fun focus(from: Long, minutes: Int) =
    Session("s$from", null, listOf(Session.Run(from, from + minutes.min())), from + minutes.min())

val config = Config.first(setOf(LOOPS, CHIRP))

/** This morning's gate, out of the way. */
val gateDone = focus(at(8, 0), 10)

val rules = Rules(ZoneOffset.UTC)

fun social(now: Long, history: History, config: Config = dev.kwabena.focus.rules.config) =
    rules.group(Config.SOCIAL, config, history, now)
