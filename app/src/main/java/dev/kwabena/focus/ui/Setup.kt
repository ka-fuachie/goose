package dev.kwabena.focus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.kwabena.focus.rules.Group
import dev.kwabena.focus.rules.Group.Kind
import dev.kwabena.focus.share.MAC
import dev.kwabena.focus.watch.SITE
import dev.kwabena.focus.watch.hasSite
import dev.kwabena.focus.watch.typedSite
import kotlinx.coroutines.launch

/** What the picker is about. */
data class Picks(
    val kind: Kind,
    val apps: Set<String>,
    val groups: Set<String> = emptySet(),
    /** Closed today whatever is picked, because letting go of them waits. */
    val held: Set<String> = emptySet(),
    /** Groups that can go inside, with what is in them. */
    val others: List<Pair<Group, List<String>>> = emptyList(),
    /** Apps another group keeps open, and its name. */
    val open: Map<String, String> = emptyMap(),
)

private const val GROUP = "group:"

/** Picks the apps, sites and groups in a group. */
@Composable
fun PickerScreen(state: Picks, onDone: (apps: Set<String>, groups: Set<String>) -> Unit) = Page {
    val apps = LocalApps.current
    val fixed = remember { if (state.kind == Kind.Open) apps.fixed() else emptyList() }
    val all = remember { fixed + apps.all().filter { state.kind != Kind.Everything || it !in state.open } }
    val far = remember { apps.elsewhere().filter { state.kind != Kind.Everything || it !in state.open } }
    // An app that is on both is one to pick, until it is held to pick just one of them.
    val twins = remember { far.filter { apps.alike(it) in all }.groupBy(apps::alike) }
    var split by rememberSaveable {
        mutableStateOf(twins.filter { (app, others) -> app !in fixed && (others + app).any { it in state.apps } && !(others + app).all { it in state.apps } }.keys.toList())
    }
    fun both(key: String) = if (key in split) listOf(key) else listOf(key) + twins[key].orEmpty()
    val others = state.others.associateBy { GROUP + it.first.id }
    var chosen by rememberSaveable { mutableStateOf((state.apps + state.groups.map { GROUP + it }).toList()) }
    var search by rememberSaveable { mutableStateOf("") }
    fun name(key: String) = others[key]?.first?.name ?: apps.name(key)
    fun done(picks: Set<String>) = onDone(picks.filter { !it.startsWith(GROUP) }.toSet(), picks.filter { it.startsWith(GROUP) }.map { it.removePrefix(GROUP) }.toSet())
    // Chosen ones first when the screen opens, and they stay put after that.
    val order = remember { others.keys.toList() + state.apps.filter { it.startsWith(SITE) }.sorted() + all.sortedBy { it !in state.apps } }
    val typed = typedSite(search, all)
    val shown = (listOfNotNull(typed) + chosen.filter { it.startsWith(SITE) } + order).distinct()
        .filter { it == typed || name(it).contains(search.trim(), ignoreCase = true) }
    val away = far.filter { app -> twins.none { (here, others) -> app in others && here !in split } && name(app).contains(search.trim(), ignoreCase = true) }

    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Headline(when (state.kind) { Kind.Picked -> "What counts"; Kind.Everything -> "What to leave out"; Kind.Open -> "What stays open" }, 32.sp, line = 1.1f)
        // A whole address in the box is meant, even when it was not tapped.
        TextButton("Done", { done(chosen.toSet() + setOfNotNull(typed)) }, align = Alignment.CenterEnd)
    }
    Row(Modifier.padding(top = 16.dp, bottom = 20.dp).fillMaxWidth().card(14.dp).heightIn(min = 50.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Entry(search, { search = it }, "Search, or type a site", onDone = {
            if (typed != null) {
                chosen = (chosen + typed).distinct()
                search = ""
            }
        })
    }
    val grid = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val theirs = if (away.all { it.startsWith(MAC) }) "Only on your Mac" else "Only on your other devices"
    if (away.isNotEmpty() && shown.isNotEmpty()) {
        // There can be a hundred apps before the first of theirs.
        val below by remember(shown.size) { derivedStateOf { grid.canScrollBackward && (grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) > shown.size } }
        Row(Modifier.padding(bottom = 16.dp), Arrangement.spacedBy(8.dp)) {
            Option("On this phone", !below) { scope.launch { grid.animateScrollToItem(0) } }
            Option(theirs, below) { scope.launch { grid.animateScrollToItem(shown.size) } }
        }
    }
    LazyVerticalGrid(GridCells.Fixed(4), Modifier.weight(1f), grid, verticalArrangement = Arrangement.spacedBy(22.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        fun entries(keys: List<String>) = items(keys, key = { it }) { key ->
            val always = key in fixed
            val on = always || key in chosen
            val group = others[key]
            Column(
                Modifier.tap(enabled = !always, onHold = if (key in twins && key !in split && !always) ({ split = split + key }) else null) {
                    chosen = if (on) chosen - both(key).toSet() else (chosen + both(key)).distinct()
                    if (key == typed) search = ""
                }
                    .semantics { contentDescription = name(key) + if (always) ", always" else if (on) ", chosen" else "" }.padding(top = 7.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box {
                    Box(Modifier.border(2.dp, if (on) Ink.Text else Ink.Page.copy(alpha = 0f), RoundedCornerShape(19.dp)).padding(5.dp)) {
                        if (group != null) GroupIcon(group.second, 58.dp) else AppIcon(key, 58.dp, marks = true)
                    }
                    if (on) Box(Modifier.align(Alignment.TopEnd).offset(4.dp, (-4).dp).size(23.dp).background(Ink.Text, CircleShape), Alignment.Center) {
                        Icon(if (always) Glyph.Lock else Glyph.Check, 14.dp, Ink.Page, if (always) 1.6f else 2.2f)
                    }
                }
                BasicText(name(key), Modifier.padding(top = 4.dp), Type.plain(14.sp).copy(textAlign = TextAlign.Center), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        entries(shown)
        if (away.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) { Muted(theirs, Modifier.padding(top = 8.dp)) }
            entries(away)
        }
    }
    val picked = (chosen.filter { !it.startsWith(GROUP) } + chosen.flatMap { others[it]?.second.orEmpty() }).distinct()
    val leaving = state.held - picked.toSet()
    val clash = if (state.kind == Kind.Picked) picked.filter { it in state.open } else emptyList()
    Row(Modifier.padding(top = 12.dp).fillMaxWidth().card(16.dp).heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        val stack = (fixed + picked).distinct()
        if (stack.isNotEmpty()) AppStack(stack, 30.dp, ring = Ink.CardEnd)
        Column(Modifier.weight(1f)) {
            val count = (fixed + chosen).map { app -> twins.keys.firstOrNull { it !in split && app in twins.getValue(it) } ?: app }.distinct().size
            Strong(
                when (state.kind) {
                    Kind.Picked -> if (count == 0) "Pick what drains you" else "$count chosen"
                    Kind.Everything -> if (count == 0) "Nothing left out" else "$count left out"
                    Kind.Open -> "$count never close"
                },
                size = 15.sp,
            )
            when {
                leaving.size == 1 -> Muted("${apps.name(leaving.first())} opens up at 04:00")
                leaving.isNotEmpty() -> Muted("${leaving.size} open up at 04:00")
                clash.size == 1 -> Muted("${apps.name(clash[0])} stays open, it is in ${state.open[clash[0]]}")
                clash.isNotEmpty() -> Muted("${clash.size} stay open, they are in ${clash.mapNotNull { state.open[it] }.distinct().together()}")
                chosen.any { it in twins && it !in split } -> Muted("Also on your other device. Hold an app to pick just one")
                state.kind == Kind.Picked && picked.any { !it.startsWith(SITE) && hasSite(it) } -> Muted("A globe means its website counts too")
            }
        }
    }
}

data class SetupState(
    val usage: Boolean,
    val watching: Boolean,
    /** Listed as on, but not running. */
    val stuck: Boolean = false,
    val battery: Boolean,
    /** Android 13 and later can grey out the switch for apps from outside a store. */
    val canBeGreyedOut: Boolean,
    /** Samsung has a second battery list of its own. */
    val samsung: Boolean,
    val hasApps: Boolean,
    /** History goes to other devices. */
    val shared: Boolean = false,
) {
    val left get() = listOf(usage, watching, battery).count { !it }
}

class SetupActions(val usage: () -> Unit, val watching: () -> Unit, val battery: () -> Unit, val appInfo: () -> Unit, val next: () -> Unit)

@Composable
fun SetupScreen(state: SetupState, actions: SetupActions) = Page {
    var help by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        Headline("Let it do\nits job", 50.sp, Modifier.padding(top = 24.dp))
        Note(
            when (state.left) {
                0 -> "That is everything."
                1 -> "Android asks for each of these separately. One to go."
                2 -> "Android asks for each of these separately. Two to go."
                else -> "Android asks for each of these separately."
            },
            Modifier.padding(top = 16.dp, bottom = 32.dp),
        )
        Permission("Usage access", "To fill in what it missed while off", state.usage, actions.usage)
        Permission("Accessibility", if (state.stuck) "It stopped. Turn it off and on again" else "To see which app is open and close it", state.watching && !state.stuck, actions.watching)
        if (!state.watching && state.canBeGreyedOut) {
            if (!help) TextButton("Is the switch greyed out?", { help = true }, color = Ink.Muted)
            else Column(Modifier.fillMaxWidth().padding(bottom = 14.dp).card(16.dp).padding(16.dp), Arrangement.spacedBy(12.dp)) {
                Note("Android does this for apps from outside a store. Tap the greyed out switch once, then open the app info page, tap the three dots at the top and choose *Allow restricted settings*.", size = 15.sp)
                WideButton("Open app info", actions.appInfo, fill = Ink.Raised, ink = Ink.Text, height = 44.dp, size = 15.sp)
            }
        }
        Permission("Unrestricted battery", "So Android does not close it", state.battery, actions.battery)
        if (state.samsung) Note("Samsung has its own list too. In Settings, open Battery, then Background usage limits, and add this app to *Never sleeping apps*.", Modifier.padding(top = 14.dp), 15.sp)
    }
    Note(if (state.shared) "Your history goes to your own server and your other devices, and nowhere else." else "Everything stays on this phone.", Modifier.padding(vertical = 14.dp), 15.sp)
    val ready = state.watching
    WideButton(if (state.hasApps) "Done" else "Pick your apps", actions.next, Modifier.fillMaxWidth(), if (ready) Ink.Text else Ink.Raised, if (ready) Ink.Page else Ink.Text)
}

@Composable
private fun Permission(name: String, why: String, on: Boolean, onAllow: () -> Unit) = Column {
    Rule()
    Row(Modifier.fillMaxWidth().heightIn(min = 66.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Strong(name)
            Muted(why)
        }
        if (on) Icon(Glyph.Check, 18.dp, Ink.Mint, modifier = Modifier.semantics { contentDescription = "Allowed" })
        else WideButton("Allow", onAllow, height = 44.dp, size = 15.sp)
    }
}
