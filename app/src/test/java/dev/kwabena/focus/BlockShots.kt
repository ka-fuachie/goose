package dev.kwabena.focus

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import dev.kwabena.focus.data.Task
import dev.kwabena.focus.rules.MINUTE
import dev.kwabena.focus.rules.Reason
import dev.kwabena.focus.rules.SECOND
import dev.kwabena.focus.ui.AskScreen
import dev.kwabena.focus.ui.BlockActions
import dev.kwabena.focus.ui.BlockScreen
import dev.kwabena.focus.ui.Blocked
import dev.kwabena.focus.ui.Question
import dev.kwabena.focus.watch.WarningCard
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w412dp-h915dp-xhdpi")
class BlockShots {
    private val now = at(10, 37, 12)
    private val tasks = listOf(
        Task("a", "LeetCode, one easy problem", "Try problem 167 without hints", 10),
        Task("b", "System design, rate limiters", "Redraw the diagram", 25),
        Task("c", "Clear the kitchen", "Start with the sink", 15),
    )
    private val blocked = Blocked(
        app = "Loops", group = "Social", apps = listOf("Loops", "Chirp", "Pics"), reason = Reason.Break(at(10, 41)), now = now, opensAt = "10:41",
        dayAllow = 45 * MINUTE, dayLeft = 20 * MINUTE, visit = 5 * MINUTE, focused = null, focusTask = null, focusLength = 10 * MINUTE,
        gateFocus = 10 * MINUTE, tasks = tasks, passesLeft = 2,
    )
    private val actions = BlockActions({}, {}, {}, {}, {})

    private fun take(name: String, state: Blocked) = shot(name) { BlockScreen(state, actions) }

    @Test fun limit() = take("block-limit", blocked)
    @Test fun window() = take("block-window", blocked.copy(app = "Tube", group = "Video", reason = Reason.Window(at(11, 14)), opensAt = "11:14", visit = null, window = 15 * MINUTE to 60 * MINUTE))
    @Test fun day() = take("block-day", blocked.copy(reason = Reason.Day(at(4, 0, day = 23)), dayLeft = 0, passesLeft = 0))
    @Test fun night() = take("block-night", blocked.copy(reason = Reason.Night(at(4, 0, day = 23)), opensAt = "04:00"))
    @Test fun shut() = take("block-shut", blocked.copy(reason = Reason.Shut(at(11, 37)), opensAt = "11:37"))
    @Test fun shutMorning() = take("block-shut-morning", blocked.copy(reason = Reason.Shut(at(4, 0, day = 23)), opensAt = "morning"))
    @Test fun focus() = take("block-focus", blocked.copy(reason = Reason.Focus, focused = 3 * MINUTE + 18 * SECOND, focusTask = tasks[0]))
    @Test fun open() = take("block-open", blocked.copy(reason = null, opensAt = null))
    @Test fun gate() = take("block-gate", blocked.copy(reason = Reason.Gate(10 * MINUTE), dayLeft = 45 * MINUTE, opensAt = null))
    @Test fun gateRunning() = take("block-gate-running", blocked.copy(reason = Reason.Gate(6 * MINUTE + 42 * SECOND), focused = 3 * MINUTE + 18 * SECOND, focusTask = tasks[0], opensAt = null))
    @Test fun gatePaused() = take("block-gate-paused", blocked.copy(reason = Reason.Gate(6 * MINUTE + 42 * SECOND), paused = true, focusTask = tasks[0], opensAt = null))
    @Test fun gateStarted() = take("block-gate-started", blocked.copy(reason = Reason.Gate(6 * MINUTE), tasks = emptyList(), opensAt = null))

    // As dark as it gets, when nobody touches it.
    @Test fun dark() = shot("block-dark") { BlockScreen(blocked, actions, { 1f }) }
    @Test fun darkHalf() = shot("block-dark-half") { BlockScreen(blocked, actions, { 0.5f }) }
    @Test fun gateDark() = shot("block-gate-dark") { BlockScreen(blocked.copy(reason = Reason.Gate(10 * MINUTE), opensAt = null), actions, { 1f }) }

    @Test fun warning() = shot("warning") { Box(Modifier.background(Color(0xFF574A68))) { WarningCard({}, {}) } }

    private val open = Question("Docs", "Should Docs count?", "It is in *Everything*, because you never left it out.", "", "In Everything, 15 min an hour", "Its time does not count", closed = false)
    private fun ask(name: String, question: Question) = shot(name) { Box(Modifier.background(Color(0xFF574A68))) { AskScreen(question, {}, {}) } }
    @Test fun ask() = ask("ask", open)
    @Test fun askClosed() = ask("ask-closed", open.copy(title = "Docs was never sorted", why = "*Everything* is closed until 10:41, and Docs with it.", count = "Closed until 10:41", leave = "Opens now", closed = true))
}
