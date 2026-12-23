package dev.kwabena.focus.rules

import org.junit.Assert.assertEquals
import org.junit.Test

class ChangesTest {
    private val now = at(10, 0)
    private val later = at(4, 0, day = 23)
    private val start = listOf(Dated(at(4, 0), config))

    private fun Config.limit(id: String, change: (Limit) -> Limit) =
        copy(limits = limits.map { if (it.id == id) change(it) else it })

    private fun Config.day(minutes: Int) = limit(Config.DAY) { it.copy(allow = minutes.min()) }
    private fun Config.dayAllow() = limits.first { it.id == Config.DAY }.allow

    @Test fun `raising the daily total waits`() {
        val changed = start.change(config.day(60), now, later)
        assertEquals(45.min(), changed.at(now).dayAllow())
        assertEquals(45.min(), changed.at(later - 1).dayAllow())
        assertEquals(60.min(), changed.at(later).dayAllow())
        assertEquals(60.min(), changed.wanted().dayAllow())
    }

    @Test fun `lowering it applies at once`() {
        val changed = start.change(config.day(30), now, later)
        assertEquals(30.min(), changed.at(now).dayAllow())
        assertEquals(1, changed.count { it.from >= now })
    }

    @Test fun `going back up waits too`() {
        val changed = start.change(config.day(30), now, later).change(config.day(45), now + 1, later)
        assertEquals(30.min(), changed.at(now + 1).dayAllow())
        assertEquals(45.min(), changed.at(later).dayAllow())
    }

    @Test fun `a waiting change can be taken back`() {
        val changed = start.change(config.day(60), now, later).change(config, now + 1, later)
        assertEquals(45.min(), changed.at(later).dayAllow())
    }

    @Test fun `one edit can do both`() {
        val wanted = config.day(60).limit(Config.VISIT) { it.copy(allow = 3.min(), back = Back.Break(10.min())) }
        val changed = start.change(wanted, now, later)
        val visit = changed.at(now).limits.first { it.id == Config.VISIT }
        assertEquals(3.min(), visit.allow)
        assertEquals(Back.Break(10.min()), visit.back)
        assertEquals(45.min(), changed.at(now).dayAllow())
        assertEquals(wanted, changed.at(later))
    }

    @Test fun `adding an app is stricter and removing one is looser`() {
        fun with(vararg apps: String) = config.copy(groups = listOf(Group(Config.SOCIAL, "Social", apps.toSet())))
        val changed = start.change(with(LOOPS, "pics"), now, later)
        assertEquals(setOf(LOOPS, CHIRP, "pics"), changed.at(now).apps(Config.SOCIAL))
        assertEquals(setOf(LOOPS, "pics"), changed.at(later).apps(Config.SOCIAL))
    }

    @Test fun `turning the gate off and more passes both wait`() {
        val wanted = config.copy(gate = config.gate.copy(on = false), passes = config.passes.copy(perWeek = 5))
        val changed = start.change(wanted, now, later)
        assertEquals(config, changed.at(now))
        assertEquals(wanted, changed.at(later))
    }

    @Test fun `removing a limit waits and adding one does not`() {
        val none = config.copy(limits = emptyList())
        assertEquals(config, start.change(none, now, later).at(now))
        assertEquals(config, listOf(Dated(at(4, 0), none)).change(config, now, later).at(now))
    }
}
