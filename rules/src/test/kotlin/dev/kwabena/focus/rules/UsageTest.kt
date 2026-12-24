package dev.kwabena.focus.rules

import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UsageTest {
    private val days = Days(ZoneOffset.UTC, 4)
    private fun look(uses: List<Use>, now: Long, apps: Set<String>? = null, stops: List<Stop> = emptyList()) =
        usage(History(uses), stops, days, now) { apps == null || it in apps }

    @Test fun `adds up today, most used first`() {
        val usage = look(listOf(use(MAPS, at(3, 0), 50), use(LOOPS, at(9, 0), 5), use(CHIRP, at(9, 5), 20), use(LOOPS, at(12, 0), 5)), at(13, 0))
        assertEquals(30.min(), usage.total)
        assertEquals(listOf(CHIRP to 20.min(), LOOPS to 10.min()), usage.apps.map { it.app to it.time })
    }

    @Test fun `apps side by side count once in the total`() {
        assertEquals(10.min(), look(listOf(use(LOOPS, at(9, 0), 10), use(MAPS, at(9, 0), 10)), at(10, 0)).total)
    }

    @Test fun `a week in parts of two hours, from four`() {
        val usage = look(listOf(use(LOOPS, at(5, 50), 20), use(LOOPS, at(2, 0, day = 22), 30)), at(13, 0))
        assertEquals(7, usage.days.size)
        assertEquals(listOf(10.min(), 10.min()), usage.days.last().parts.take(2))
        assertEquals(30.min(), usage.days[5].parts[11])
    }

    @Test fun `what is usual needs three days`() {
        fun day(day: Int, minutes: Int) = use(LOOPS, at(9, 0, day = day), minutes)
        val now = at(13, 0)
        assertNull(look(listOf(day(20, 30), day(21, 30), day(22, 5)), now).apps.single().usual)
        val late = use(LOOPS, at(20, 0, day = 21), 60)
        val four = listOf(day(18, 1), day(19, 30), day(20, 30), day(21, 30), late, day(22, 5))
        assertEquals(30.min(), look(four, now).apps.single().usual)
    }

    @Test fun `says when most of it was`() {
        assertEquals(at(8, 0), look(listOf(use(LOOPS, at(9, 0), 30), use(LOOPS, at(10, 30), 30), use(LOOPS, at(15, 0), 10)), at(18, 0)).busiest)
        assertNull(look(listOf(use(LOOPS, at(9, 0), 5)), at(18, 0)).busiest)
        assertNull(look(emptyList(), at(18, 0)).busiest)
    }

    @Test fun `can look at one group`() {
        val usage = look(
            listOf(use(LOOPS, at(9, 0), 10), use(MAPS, at(10, 0), 20)), at(18, 0), setOf(LOOPS),
            listOf(Stop(LOOPS, at(9, 10)), Stop(MAPS, at(9, 10)), Stop(LOOPS, at(3, 0))),
        )
        assertEquals(10.min(), usage.total)
        assertEquals(1, usage.stops)
    }
}
