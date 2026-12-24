package dev.kwabena.focus.desk

import dev.kwabena.focus.rules.Zone
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.UUID

const val LOOPS = "loops"

/** Tuesday 22 December 2026 unless another day is given. */
fun at(hour: Int, minute: Int, day: Int = 22) = LocalDateTime.of(2026, 12, day, hour, minute).toInstant(ZoneOffset.UTC).toEpochMilli()

class Paper : Disk {
    val kept = LinkedHashMap<String, Pair<Long, String>>()
    override fun read(from: Long) = kept.filterValues { it.first == 0L || it.first >= from }.mapValues { it.value.second }
    override fun one(key: String) = kept[key]?.second
    override fun write(key: String, at: Long, value: String?) { if (value == null) kept -= key else kept[key] = at to value }
}

class Pretend(override val fixed: Set<String> = setOf("mac:finder"), private val time: () -> Long) : Computer {
    override fun now() = time()
    override val local = Zone { 0 }
    override fun newId() = UUID.randomUUID().toString()
}
