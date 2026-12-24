package dev.kwabena.focus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.kwabena.focus.data.Task

/** Where a group stands, for the cards on Today and on Limits. */
data class Standing(
    val id: String,
    val name: String,
    val apps: List<String>,
    val closed: Boolean,
    /** "opens at 10:41" */
    val line: String,
    /** Time until it opens, while it is counting down. */
    val countdown: String?,
    /** "5 min on, 5 off, 45 a day" */
    val limits: String,
    /** Null when nothing runs out. */
    val left: Long?,
    /** "left today" */
    val leftOf: String,
    /** Nothing closes it, so it is only there for other groups or to stay open. */
    val quiet: Boolean = false,
)

data class TodayState(
    val date: String,
    val time: String,
    val tasks: List<Task>,
    val length: Long,
    val standings: List<Standing>,
    /** Set when nothing is being blocked: why, in a few words. */
    val off: String? = null,
)

class TodayActions(
    val start: (Task) -> Unit,
    val add: (String) -> Unit,
    val tasks: () -> Unit,
    /** Opens the list, ready to type another. */
    val another: () -> Unit,
    val limits: () -> Unit,
    val usage: () -> Unit,
    val setup: () -> Unit,
    val pick: () -> Unit,
)

@Composable
fun TodayScreen(state: TodayState, actions: TodayActions) = Page {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        Muted(state.date)
        Muted(state.time)
    }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        val first = state.tasks.firstOrNull()
        if (first == null) Empty(actions.add) else First(first, state.length, actions.start)
        val later = state.tasks.drop(1)
        if (first != null) {
            Row(Modifier.fillMaxWidth().padding(top = 22.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Muted(if (later.isEmpty()) "Nothing after this" else "Later")
                val room = state.tasks.size < MOST_TASKS
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.tap(onTap = actions.tasks).heightIn(min = 44.dp).padding(start = 20.dp, end = if (room) 12.dp else 0.dp), Alignment.Center) { Muted("Edit") }
                    if (room) IconButton(Glyph.Plus, "Add a task", actions.another, Modifier.offset(x = 12.dp), size = 20.dp)
                }
            }
        }
        later.take(3).forEach { task ->
            Row(Modifier.fillMaxWidth().heightIn(min = 62.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Strong(task.title, lines = 1)
                    if (task.next.isNotEmpty()) Muted(task.next)
                }
                Muted("${task.minutes} min", size = 15.sp)
            }
        }
    }
    val used = state.standings.filter { it.apps.isNotEmpty() && !it.quiet }
    when {
        state.off != null -> Prompt("Blocking is off", state.off, "Turn on", actions.setup)
        used.isEmpty() -> Prompt("Nothing is limited yet", "Pick the apps that drain you", "Pick", actions.pick)
        else -> StandingCard(used.sortedByDescending { it.closed }.take(3), actions.limits)
    }
    Nav(Tab.Today, {}, actions.limits, actions.usage)
}

@Composable
private fun First(task: Task, length: Long, onStart: (Task) -> Unit) {
    Headline(task.title, 42.sp, Modifier.padding(top = 46.dp), 1.06f)
    if (task.next.isNotEmpty()) Muted(task.next, Modifier.padding(top = 10.dp), 16.sp)
    Row(Modifier.fillMaxWidth().padding(top = 26.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Box(Modifier.background(Ink.Raised, RoundedCornerShape(10.dp)).padding(horizontal = 13.dp, vertical = 10.dp)) {
            Strong("${minutesUp(length)} min, then open", size = 14.sp)
        }
        RoundButton(Glyph.Play, "Start ${task.title}", 68.dp, { onStart(task) }, fill = Ink.Text, ink = Ink.Page)
    }
}

@Composable
private fun Empty(onAdd: (String) -> Unit) {
    Headline("What is one\nsmall thing?", 42.sp, Modifier.padding(top = 46.dp), 1.06f)
    Muted("Something you could start in the next minute.", Modifier.padding(top = 10.dp, bottom = 26.dp), 16.sp)
    AddBox("LeetCode, one easy problem", onAdd)
}

@Composable
private fun StandingCard(standings: List<Standing>, onTap: () -> Unit) {
    Column(Modifier.tap(onTap = onTap).fillMaxWidth().card().padding(horizontal = 16.dp, vertical = 3.dp)) {
        standings.forEachIndexed { index, standing ->
            if (index > 0) Rule()
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                AppStack(standing.apps, 32.dp, ring = Ink.CardEnd)
                Column(Modifier.weight(1f)) {
                    Strong(standing.name, lines = 1)
                    Muted(standing.line)
                }
                Left(standing)
            }
        }
    }
}

@Composable
fun Left(standing: Standing) {
    if (standing.left != null) Column(horizontalAlignment = Alignment.End) {
        Strong("${minutesUp(standing.left)} min")
        Muted(standing.leftOf)
    }
}

@Composable
private fun Prompt(title: String, line: String, button: String, onTap: () -> Unit) {
    Row(Modifier.fillMaxWidth().card().padding(start = 18.dp, end = 12.dp, top = 12.dp, bottom = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Strong(title)
            Muted(line)
        }
        WideButton(button, onTap, height = 44.dp, size = 15.sp)
    }
}

enum class Tab { Today, Limits, Usage }

@Composable
fun Nav(on: Tab, onToday: () -> Unit, onLimits: () -> Unit, onUsage: () -> Unit) {
    @Composable
    fun one(tab: Tab, glyph: Glyph, onTap: () -> Unit) = IconButton(glyph, tab.name, onTap, color = if (tab == on) Ink.Text else Ink.Muted)
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.SpaceEvenly) {
        one(Tab.Today, Glyph.Today, onToday)
        one(Tab.Limits, Glyph.Lock, onLimits)
        one(Tab.Usage, Glyph.Usage, onUsage)
    }
}

// Task list

class TaskActions(
    val back: () -> Unit,
    val add: (String) -> Unit,
    val done: (Task) -> Unit,
    val first: (Task) -> Unit,
    val change: (Task) -> Unit,
    val remove: (Task) -> Unit,
)

const val MOST_TASKS = 3

@Composable
fun TasksScreen(tasks: List<Task>, actions: TaskActions, typing: Boolean = false) = Page(Modifier.imePadding()) {
    val open = tasks.filter { it.doneAt == null }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    IconButton(Glyph.Back, "Back", actions.back, Modifier.offset(x = (-12).dp), Ink.Muted)
    Headline("Today", 40.sp, Modifier.padding(top = 4.dp))
    Muted(if (open.isEmpty()) "Nothing planned" else "${minutes(open.sumOf { it.minutes }.toLong())} planned", Modifier.padding(top = 8.dp, bottom = 26.dp), 16.sp)
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        tasks.forEach { task ->
            TaskRow(task, first = task == open.firstOrNull(), actions) { editing = if (editing == task.id) null else task.id }
            if (editing == task.id) TaskEdit(task, actions) { editing = null }
        }
        if (tasks.isNotEmpty()) Rule()
        if (open.size >= MOST_TASKS) Note("Three is plenty. Finish one to add another.", Modifier.padding(top = 18.dp))
    }
    if (open.size < MOST_TASKS) AddBox("Add a task", actions.add, Modifier.padding(top = 12.dp), typing)
}

@Composable
private fun TaskRow(task: Task, first: Boolean, actions: TaskActions, onEdit: () -> Unit) = Column {
    val done = task.doneAt != null
    Rule()
    Row(Modifier.fillMaxWidth().heightIn(min = 74.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Box(
            Modifier.offset(x = (-8).dp).tap { actions.done(task) }.semantics { contentDescription = (if (done) "Not done, " else "Done, ") + task.title }.size(44.dp),
            Alignment.Center,
        ) {
            Box(
                Modifier.size(27.dp).border(1.5.dp, if (done) Ink.Text else Ink.Muted.copy(alpha = 0.6f), CircleShape)
                    .background(if (done) Ink.Text else Ink.Page.copy(alpha = 0f), CircleShape),
                Alignment.Center,
            ) { if (done) Icon(Glyph.Check, 15.dp, Ink.Page, 2f) }
        }
        Column(Modifier.weight(1f).tap(label = "Change", onTap = onEdit).alpha(if (done) 0.45f else 1f).padding(vertical = 8.dp)) {
            Strong(task.title, lines = 2)
            if (task.next.isNotEmpty()) Muted(task.next)
        }
        Muted("${task.minutes}", size = 15.sp)
        if (first || done) Spacer(Modifier.size(38.dp))
        else RoundButton(Glyph.Up, "Do ${task.title} first", 38.dp, { actions.first(task) })
    }
}

@Composable
private fun ColumnScope.TaskEdit(task: Task, actions: TaskActions, onClose: () -> Unit) {
    var title by remember { mutableStateOf(task.title) }
    var next by remember { mutableStateOf(task.next) }
    var minutes by remember { mutableStateOf(task.minutes) }
    fun save() {
        if (title.isNotBlank()) actions.change(task.copy(title = title.trim(), next = next.trim(), minutes = minutes))
        onClose()
    }
    Column(Modifier.fillMaxWidth().padding(bottom = 14.dp).card(16.dp).padding(16.dp), Arrangement.spacedBy(14.dp)) {
        Column { Muted("Task"); Entry(title, { title = it }, "Name", onDone = ::save) }
        Column { Muted("Next step"); Entry(next, { next = it }, "One small thing to start with", onDone = ::save) }
        Stepper("Minutes", "$minutes", { if (minutes > 5) minutes -= 5 }, { if (minutes < 180) minutes += 5 })
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            TextButton("Remove", { actions.remove(task); onClose() }, color = Ink.Muted)
            WideButton("Save", ::save, height = 44.dp, size = 15.sp)
        }
    }
}

/** A value with a button either side. */
@Composable
fun Stepper(label: String, value: String, onLess: () -> Unit, onMore: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        Muted(label, Modifier.weight(1f), 15.sp)
        RoundButton(Glyph.Minus, "Less", 44.dp, onLess)
        BasicText(value, Modifier.padding(horizontal = 10.dp), Type.plain(17.sp))
        RoundButton(Glyph.Plus, "More", 44.dp, onMore)
    }
}
