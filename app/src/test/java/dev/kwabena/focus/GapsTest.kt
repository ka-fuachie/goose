package dev.kwabena.focus

import dev.kwabena.focus.rules.Span
import dev.kwabena.focus.rules.Use
import dev.kwabena.focus.watch.Moment
import dev.kwabena.focus.watch.Moment.Kind.Hidden
import dev.kwabena.focus.watch.Moment.Kind.ScreenOff
import dev.kwabena.focus.watch.Moment.Kind.Shown
import dev.kwabena.focus.watch.usesFrom
import org.junit.Assert.assertEquals
import org.junit.Test

class GapsTest {
    @Test fun `moving between screens of one app is one use`() {
        val moments = listOf(
            Moment(LOOPS, "feed", 10, Shown), Moment(LOOPS, "video", 20, Shown),
            Moment(LOOPS, "feed", 21, Hidden), Moment(LOOPS, "video", 50, Hidden),
        )
        assertEquals(listOf(Use(LOOPS, Span(10, 50))), usesFrom(moments, 100))
    }

    @Test fun `the next app ends the last one`() {
        val moments = listOf(Moment(LOOPS, "feed", 10, Shown), Moment(MAPS, "map", 30, Shown), Moment(LOOPS, "feed", 31, Hidden))
        assertEquals(listOf(Use(LOOPS, Span(10, 30)), Use(MAPS, Span(30, 100))), usesFrom(moments, 100))
    }

    @Test fun `the screen going off ends everything`() {
        val moments = listOf(Moment(LOOPS, "feed", 10, Shown), Moment("", "", 40, ScreenOff))
        assertEquals(listOf(Use(LOOPS, Span(10, 40))), usesFrom(moments, 100))
    }
}
