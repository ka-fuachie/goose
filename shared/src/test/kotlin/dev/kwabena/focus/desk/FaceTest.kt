package dev.kwabena.focus.desk

import dev.kwabena.focus.rules.Answer
import dev.kwabena.focus.rules.Config
import dev.kwabena.focus.rules.MINUTE
import dev.kwabena.focus.watch.Seen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val EDGE = "mac:com.microsoft.edgemac"
private const val INSTA = "com.instagram.android"

class FaceTest {
    private var time = at(10, 0)
    private val desk = Desk(Paper(), Pretend { time })
    private val face = Face(desk).apply {
        names = mapOf("mac:finder" to "Finder", EDGE to "Microsoft Edge", "mac:discord" to "Discord", "mac:chess" to "Chess")
        fixed = setOf("mac:finder")
    }

    private fun use(app: String, minutes: Int) {
        val key = desk.startUse(app, desk.now())
        time += minutes * MINUTE
        desk.endUse(key, desk.now())
    }

    private fun Piece.said() = if (isWord) text else if (isNumber) "[$text]" else if (isRemove) "x" else "<$text>"
    private val Draft.says get() = lines.map { line -> line.joinToString(" ") { it.said() } }

    /** Social has [apps] and there is no morning gate. */
    private fun social(vararg apps: String) = face.draft(Config.SOCIAL, "").run {
        pick(apps.toSet(), emptySet())
        config.let { desk.change(it.copy(gate = it.gate.copy(on = false))) }
    }

    @Test fun `a group reads as a sentence`() {
        val draft = face.draft(Config.SOCIAL, "")
        assertEquals(listOf("Allow [5 min] of <Pick apps> then", "close it for [5 min] x", "No more than [45 min] a day x"), draft.says)
        draft.pick(setOf("mac:discord"), emptySet())
        draft.change("visit", up = true)
        draft.change("day", up = false)
        draft.remove("day")
        draft.add("window")
        assertEquals(listOf("Allow [6 min] of <Social> then", "close it for [5 min] x", "No more than [15 min] every [hour] x"), draft.says)
        assertEquals(listOf("day"), draft.missing)
        assertNull(draft.step("day"))
        assertEquals(Stepped("Each visit", "6 min"), draft.step("visit"))
        repeat(20) { draft.change("window", up = true) }
        assertEquals("55 min", draft.step("window")!!.value)
        repeat(9) { draft.change("length", up = false) }
        assertEquals("60 min", draft.step("length")!!.value)
        assertTrue(draft.changed)
        assertFalse(desk.wanted == draft.config)
        draft.save()
        assertEquals(draft.config, desk.wanted)
    }

    @Test fun `a new group starts out sensible and can be thrown away`() {
        val draft = face.draft(null, "new")
        assertTrue(draft.fresh)
        assertFalse(draft.removable)
        assertEquals(listOf("Keep <Pick apps> to", "[15 min] every [hour] x"), draft.says)
        draft.become(1)
        assertEquals(listOf("Keep <everything> to", "[15 min] every [hour] x", "except <nothing>"), draft.says)
        draft.become(2)
        assertEquals(listOf("Never close <Pick apps>"), draft.says)
        assertFalse(draft.inFocus)
        draft.become(0)
        assertNull(desk.wanted.find("new"))
        draft.save()
        assertEquals("Group", desk.wanted.find("new")!!.name)
        assertTrue(face.draft("new", "").removable)
    }

    @Test fun `it says when a change starts`() {
        social("mac:discord")
        time = at(10, 0, day = 23)
        val draft = face.draft(Config.SOCIAL, "")
        draft.change("day", up = true)
        assertTrue(draft.notes.any { "*04:00*" in it })
        draft.change("day", up = false); draft.change("day", up = false)
        assertTrue(draft.notes.toString(), draft.notes.any { "stricter" in it })
        val mornings = Mornings(desk)
        assertNull(mornings.note)
        mornings.on = true
        assertEquals("This is stricter, so it starts *now*.", mornings.note)
        assertEquals("Social", mornings.closes)
    }

    @Test fun `apps, websites and groups can be picked`() {
        social()
        val draft = face.draft(Config.SOCIAL, "")
        val picking = Picking(draft, face)
        // Finder is never closed, so it is not there.
        assertEquals(listOf("Chess", "Discord", "Microsoft Edge"), picking.shown("").map { it.name })
        picking.toggle("mac:discord")
        // A website that has an app is called what the phone calls it.
        assertEquals(INSTA, picking.shown("instagram.com").first().key)
        assertEquals("Instagram", picking.shown("instagram.com").first().name)
        assertTrue(picking.take("instagram.com"))
        assertFalse(picking.take("nonsense"))
        assertEquals("2 chosen", picking.count)
        picking.done("news.example.com")
        assertEquals(setOf("mac:discord", INSTA, "site:news.example.com"), draft.group.apps)
        assertEquals("instagram.com", face.siteFor(INSTA))
        draft.save()
        // Essentials has Finder, whatever is picked.
        val kept = Picking(face.draft(Config.ESSENTIALS, ""), face)
        kept.toggle("mac:finder")
        assertTrue(kept.shown("finder").single().let { it.on && it.always })
        // Another group can hold Social.
        val outer = face.draft(null, "outer")
        Picking(outer, face).apply { assertTrue(shown("").first().group); toggle("group:social"); done("") }
        assertEquals(setOf(Config.SOCIAL), outer.group.groups)
    }

    @Test fun `a list of groups shows what the picker does`() {
        desk.join("https://goose.example", "here", "t")
        desk.answer("""{"now":1,"seq":1,"refused":[],"more":false,"rows":[{"kind":"app","id":"there:com.discord","at":1,"body":{"name":"Discord","icon":null}}]}""")
        assertEquals("mac:discord", face.alike("com.discord"))
        social("com.discord", "mac:discord", "mac:chess")
        fun social() = face.now().standings.first { it.id == Config.SOCIAL }
        // On two devices, and one app.
        assertEquals(setOf("mac:discord", "mac:chess"), social().apps.toSet())
        assertEquals("2 chosen", Picking(face.draft(Config.SOCIAL, ""), face).count)
        assertFalse(social().waits)
        // Letting go of one waits, and the list shows it like the picker.
        time = at(10, 0, day = 23)
        val draft = face.draft(Config.SOCIAL, "")
        Picking(draft, face).apply { toggle("mac:chess"); done("") }
        draft.save()
        assertEquals("1 chosen", Picking(face.draft(Config.SOCIAL, ""), face).count)
        assertEquals(listOf("mac:discord"), social().apps)
        assertTrue(social().about, social().waits && social().about.endsWith("Changes at 04:00"))
        assertFalse(face.now().standings.first { it.id == Config.ESSENTIALS }.waits)
        time = at(4, 0, day = 24)
        assertFalse(social().waits)
        // A group inside is one to pick, and shows as what is in it.
        val outer = face.draft(null, "outer")
        Picking(outer, face).apply { toggle("group:social"); toggle("mac:chess"); assertEquals("2 chosen", count); done("") }
        outer.save()
        assertEquals(2, face.now().standings.first { it.id == "outer" }.apps.size)
    }

    @Test fun `a website is the browser, itself or both`() {
        social(INSTA)
        assertTrue(face.looksAtSites)
        assertEquals(listOf(Seen(EDGE)), face.seen(EDGE, "https://example.com/a"))
        assertEquals(listOf(Seen(EDGE)), face.seen(EDGE, null))
        assertEquals(listOf(Seen(INSTA, browser = EDGE)), face.seen(EDGE, "https://www.instagram.com/reels?x=1"))
        assertTrue(face.ruled(INSTA))
        assertFalse(face.ruled(EDGE))
    }

    @Test fun `the wall says why, and what else there is to do`() {
        social("mac:discord")
        desk.addTask("LeetCode")
        use("mac:discord", 5)
        val wall = face.wall("mac:discord")
        assertEquals("Discord is closed" to "until 10:10", wall.quiet to wall.loud)
        assertEquals("05:00", wall.clock)
        assertEquals("LeetCode", wall.title)
        assertEquals("Use a pass, 2 left", wall.pass)
        face.go()
        assertTrue(face.wall("mac:discord").running)
        assertNull(face.wall("mac:discord").pass)
        time += 4 * MINUTE
        val now = face.now()
        assertEquals("06:00", now.timer.clock)
        assertEquals(0.4, now.timer.part, 0.001)
        assertEquals(listOf("Social"), now.closed.map { it.name })
        desk.pauseFocus()
        assertTrue(face.now().timer.paused)
        assertEquals("You paused", face.wall("mac:discord").label)
        time += MINUTE
        face.go()
        assertTrue(face.now().timer.running)
        assertTrue("<title>Discord is closed until you stop</title>" in face.page("mac:discord", "discord.com"))
    }

    @Test fun `usage and the log use names`() {
        social("mac:discord")
        use("mac:discord", 5); use("mac:chess", 20)
        val week = face.week(null)
        assertEquals(25L, week.minutes)
        assertEquals(listOf("Chess" to "20 min", "Discord" to "5 min"), week.apps.map { it.name to it.time })
        assertEquals(listOf("Discord"), face.week(Config.SOCIAL).apps.map { it.name })
        assertEquals(7, week.rows.size)
        assertEquals("T", week.rows.last().day)
        assertEquals(listOf("04", "10", "16", "22"), week.hoursAlong)
        val log = face.log()
        assertEquals("Tuesday 22 December", log.single().day)
        assertTrue(log.single().entries.single().lines.contains("Social: added Discord"))
        assertNotNull(face.now().date)
    }

    /** Everything but Chess, a quarter of an hour at a time. */
    private fun counting() {
        social("mac:discord")
        face.draft(null, "all").run {
            name("Counting")
            become(1)
            pick(setOf("mac:chess"), emptySet())
            save()
        }
    }

    @Test fun `an app nobody sorted is asked about`() {
        social("mac:discord")
        assertNull(face.question(EDGE))
        counting()
        assertNull(face.question("mac:chess"))
        assertNull(face.question("mac:discord"))
        assertNull(face.question("mac:finder"))
        val open = face.question(EDGE)!!
        assertEquals("Should Microsoft Edge count?", open.title)
        assertEquals("It is in *Counting*, because you never left it out.", open.why)
        assertEquals("In Counting, 15 min an hour" to "Its time does not count", open.count to open.leave)
        use(EDGE, 15)
        val closed = face.question(EDGE)!!
        assertEquals("Microsoft Edge was never sorted", closed.title)
        assertEquals("*Counting* is closed until 11:00, and Microsoft Edge with it.", closed.why)
        assertEquals("Closed until 11:00" to "Opens now", closed.count to closed.leave)
        assertTrue(face.wall(EDGE).closed)
        face.answer(EDGE, Answer.Leave)
        assertNull(face.question(EDGE))
        assertFalse(face.wall(EDGE).closed)
        assertTrue(face.log().first().entries.any { "Counting: left out Microsoft Edge" in it.lines })
    }

    /** The name of a group can be a word of the sentence. "Everything does not close it" sounds like some things still do. */
    @Test fun `the question reads well whatever the group is called`() {
        counting()
        face.draft("all", "").run {
            name("Everything")
            save()
        }
        val open = face.question(EDGE)!!
        assertEquals("It is in *Everything*, because you never left it out.", open.why)
        assertEquals("It is in Everything, because you never left it out", open.brief)
        assertEquals("In Everything, 15 min an hour" to "Its time does not count", open.count to open.leave)
        use(EDGE, 15)
        assertEquals("*Everything* is closed until 11:00, and Microsoft Edge with it.", face.question(EDGE)!!.why)
    }

    @Test fun `the question says why it is closed`() {
        counting()
        desk.change(desk.wanted.run { copy(focusCloses = focusCloses + "all", gate = gate.copy(on = true, closes = setOf("all"))) })
        assertEquals("Closed until your morning focus", face.question(EDGE)!!.count)
        desk.startFocus(null)
        time += 10 * MINUTE
        assertEquals("*Counting* is closed until you stop, and Microsoft Edge with it.", face.question(EDGE)!!.why)
        face.answer(EDGE, Answer.Count)
        assertNull(face.question(EDGE))
        assertTrue(face.wall(EDGE).closed)
    }

    @Test fun `closing the question is not an answer`() {
        counting()
        assertTrue(desk.asks(EDGE, desk.now()))
        desk.letBe(EDGE)
        assertFalse(desk.asks(EDGE, desk.now()))
        assertNotNull(face.question(EDGE))
        time += MINUTE
        assertTrue(desk.asks(EDGE, desk.now()))
        face.answer(EDGE, Answer.Essential)
        assertFalse(desk.asks(EDGE, desk.now()))
        assertEquals("Essentials", desk.config.opener(EDGE)!!.name)
    }

    /** What an open page looks at to know that it has to show something else. */
    @Test fun `the page of a website is different when something happens and not when time passes`() {
        val site = "site:example.com"
        social(site)
        fun mark() = Regex("<main data-mark=(\\w+)>").find(face.page(site, "example.com"))!!.groupValues[1]
        fun same(what: String) {
            val before = mark()
            time += 3_000
            assertEquals(what, before, mark())
        }
        val marks = mutableListOf(mark())
        fun next(what: String) {
            assertFalse(what, mark() in marks)
            marks += mark()
            same(what)
        }
        desk.startFocus(null)
        next("focus runs")
        assertTrue(face.page(site, "example.com").contains("until you stop"))
        time += desk.config.focusLength
        next("it rang and goes on")
        desk.pauseFocus()
        next("it is paused")
        assertTrue(face.page(site, "example.com").contains("Go to example.com"))
        time += MINUTE
        desk.resumeFocus()
        next("it goes on after that")
        desk.stopFocus()
        assertEquals("it stopped", marks[0], mark())
        use(site, 5)
        next("the group closed")
        assertTrue(desk.usePass())
        next("a pass is used")
    }
}
