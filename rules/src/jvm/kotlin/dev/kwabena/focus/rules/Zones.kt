package dev.kwabena.focus.rules

import java.time.Instant
import java.time.ZoneId

fun ZoneId.zone() = Zone { rules.getOffset(Instant.ofEpochMilli(it)).totalSeconds * SECOND }

fun Rules(zone: ZoneId) = Rules(zone.zone())
fun Days(zone: ZoneId, startHour: Int) = Days(zone.zone(), startHour)
