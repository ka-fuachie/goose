package dev.kwabena.focus.desk

import dev.kwabena.focus.rules.Answer
import dev.kwabena.focus.rules.Config
import dev.kwabena.focus.rules.MINUTE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SortingListTest {
    private var time = at(10, 0)
    private val desk = Desk(Paper(), Pretend { time })
    private val face = Face(desk).apply {
        names = mapOf("mac:finder" to "Finder", "mac:chess" to "Chess", "mac:mail" to "Mail", "mac:notes" to "Notes", "mac:discord" to "Discord")
        fixed = setOf("mac:finder")
    }

    /** Everything but Chess, a quarter of an hour at a time. */
    private fun counting() = face.draft(null, "all").run {
        name("Everything")
        become(1)
        pick(setOf("mac:chess"), emptySet())
        save()
    }

    private fun phone(vararg apps: Pair<String, String>, device: String = "there") = desk.answer(apps.joinToString(",", """{"now":1,"seq":1,"refused":[],"more":false,"rows":[""", "]}") { (app, name) ->
        """{"kind":"app","id":"$device:$app","at":1,"body":{"name":"$name","icon":null}}"""
    })

    private fun use(app: String, minutes: Int) {
        val key = desk.startUse(app, desk.now())
        time += minutes * MINUTE
        desk.endUse(key, desk.now())
    }

    private fun List<Pick>.keys() = map { it.key }

    @Test fun `there is nothing to sort without a group that has everything`() {
        assertNull(face.toSort())
        counting()
        assertEquals("3 left", face.toSort())
    }

    @Test fun `this Mac comes first with what was used most, and then the phone`() {
        desk.join("https://goose.example", "here", "t")
        phone("com.discord" to "Discord", "com.bank" to "Bank", "com.maps" to "Maps")
        counting()
        use("mac:notes", 4)
        use("com.discord", 6)
        use("com.maps", 1)
        val sorting = Sorting(desk, face)
        // Time on the phone is time in the same app here.
        assertEquals(listOf("mac:discord", "mac:notes", "mac:mail"), sorting.here.keys())
        assertEquals(listOf("com.maps", "com.bank"), sorting.there.keys())
        assertEquals("Only on your phone", sorting.thereTitle)
        assertEquals("5 apps left to sort", sorting.title)
        assertEquals("5 left", face.toSort())
        // They do not move under the pointer.
        use("mac:mail", 5)
        assertEquals(listOf("mac:discord", "mac:notes", "mac:mail"), sorting.here.keys())
        phone("mac:xcode" to "Xcode", device = "other")
        assertEquals("Only on your other devices", sorting.thereTitle)
    }

    @Test fun `several are answered for at once, and that can be undone`() {
        counting()
        val before = desk.wanted
        for (answer in Answer.entries) {
            val sorting = Sorting(desk, face)
            sorting.answer(answer)
            assertNull(sorting.said)
            sorting.toggle("mac:mail")
            sorting.toggle("mac:notes")
            sorting.toggle("mac:discord")
            sorting.toggle("mac:discord")
            assertTrue(sorting.ready)
            assertEquals(setOf("mac:mail", "mac:notes"), sorting.here.filter { it.on }.keys().toSet())
            sorting.answer(answer)
            assertFalse(sorting.ready)
            assertEquals("1 app left to sort", sorting.title)
            assertEquals(when (answer) { Answer.Count -> "2 apps count now"; Answer.Leave -> "2 apps are left out"; Answer.Essential -> "2 apps are essential" }, sorting.said)
            time += MINUTE
            sorting.undo()
            assertNull(sorting.said)
            assertEquals(before, desk.wanted)
            assertEquals(before, desk.config)
            time += MINUTE
        }
    }

    @Test fun `an answer is about the same app on the phone too`() {
        desk.join("https://goose.example", "here", "t")
        phone("com.discord" to "Discord")
        counting()
        Sorting(desk, face).run {
            toggle("mac:discord")
            answer(Answer.Leave)
            assertEquals("Discord is left out", said)
        }
        assertTrue(desk.config.apps("all").containsAll(setOf("mac:discord", "com.discord")))
    }

    @Test fun `it applies at once, also when that opens something`() {
        counting()
        use("mac:mail", 15)
        assertTrue(face.wall("mac:mail").closed)
        val sorting = Sorting(desk, face)
        sorting.toggle("mac:mail")
        sorting.answer(Answer.Leave)
        assertFalse(face.wall("mac:mail").closed)
        sorting.undo()
        assertTrue(face.wall("mac:mail").closed)
    }

    @Test fun `undo is about the list and not about a question that was answered since`() {
        counting()
        val sorting = Sorting(desk, face)
        sorting.toggle("mac:mail")
        sorting.answer(Answer.Leave)
        face.answer("mac:notes", Answer.Essential)
        sorting.undo()
        assertTrue("mac:notes" in desk.config.apps(Config.ESSENTIALS))
        assertEquals("2 apps left to sort", sorting.title)
    }

    @Test fun `it ends, and leaves out what the phone answered for`() {
        counting()
        val sorting = Sorting(desk, face)
        sorting.toggle("mac:mail")
        sorting.toggle("mac:notes")
        desk.answer(setOf("mac:notes"), Answer.Count)
        sorting.answer(Answer.Count)
        assertEquals("Mail counts now", sorting.said)
        sorting.toggle("mac:discord")
        sorting.answer(Answer.Count)
        assertEquals("That was all of them", sorting.title)
        assertNull(face.toSort())
        assertTrue(sorting.here.isEmpty() && sorting.there.isEmpty())
    }
}
