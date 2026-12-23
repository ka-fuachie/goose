package dev.kwabena.focus.rules

import kotlin.random.Random
import org.junit.Assert.assertTrue
import org.junit.Test

/** Someone who opens Social at every chance, for a day, with the app closing it on time. */
class GamingTest {
    @Test fun `no pattern of use gets past the limits`() {
        repeat(200) { seed ->
            val random = Random(seed)
            val uses = mutableListOf<Use>()
            var now = at(9, 0)
            while (now < at(3, 0, day = 23)) {
                val status = social(now, History(uses, listOf(gateDone)))
                val stay = random.nextLong(1, 400) * SECOND
                if (status.closed == null) {
                    val end = now + minOf(stay, status.left!!)
                    uses += Use(if (random.nextBoolean()) LOOPS else CHIRP, Span(now, end))
                    now = end
                }
                now += random.nextLong(0, if (random.nextInt(4) == 0) 900 else 90) * SECOND
            }

            val spans = uses.map { it.span }.merged()
            assertTrue("day, seed $seed", spans.total() <= 45.min())
            // The most that fits in any ten minutes is one visit that ends as the next begins.
            for (from in spans.map { it.start }) {
                val used = spans.within(from, from + 5.min()).total()
                assertTrue("visit, seed $seed", used <= 5.min())
                assertTrue("ten minutes, seed $seed", spans.within(from, from + 10.min()).total() <= 9.min())
            }
        }
    }
}
