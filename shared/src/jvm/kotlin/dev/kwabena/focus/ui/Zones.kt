package dev.kwabena.focus.ui

import dev.kwabena.focus.rules.zone
import java.time.ZoneId

fun clockTime(time: Long, zone: ZoneId) = clockTime(time, zone.zone())
fun fullDate(time: Long, zone: ZoneId) = fullDate(time, zone.zone())
fun since(time: Long, now: Long, zone: ZoneId) = since(time, now, zone.zone())
