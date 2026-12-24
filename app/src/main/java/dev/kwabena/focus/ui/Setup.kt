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
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.kwabena.focus.watch.SITE
import dev.kwabena.focus.watch.hasSite
import dev.kwabena.focus.watch.typedSite

/** Picks the apps and sites in a group. [now] are the ones closed today, which may still include some that were taken out. */
@Composable
fun PickerScreen(now: Set<String>, wanted: Set<String>, onDone: (Set<String>) -> Unit) = Page {
    val apps = LocalApps.current
    val all = remember { apps.all() }
    var chosen by rememberSaveable { mutableStateOf(wanted.toList()) }
    var search by rememberSaveable { mutableStateOf("") }
    // Chosen ones first when the screen opens, and they stay put after that.
    val order = remember { wanted.filter { it.startsWith(SITE) }.sorted() + all.sortedBy { it !in wanted } }
    val typed = typedSite(search, all)
    val shown = (listOfNotNull(typed) + chosen.filter { it.startsWith(SITE) } + order).distinct()
        .filter { it == typed || apps.name(it).contains(search.trim(), ignoreCase = true) }

    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Headline("What counts", 32.sp, line = 1.1f)
        // A whole address in the box is meant, even when it was not tapped.
        TextButton("Done", { onDone(chosen.toSet() + setOfNotNull(typed)) }, align = Alignment.CenterEnd)
    }
    Row(Modifier.padding(top = 16.dp, bottom = 20.dp).fillMaxWidth().card(14.dp).heightIn(min = 50.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Entry(search, { search = it }, "Search, or type a site", onDone = {
            if (typed != null) {
                chosen = (chosen + typed).distinct()
                search = ""
            }
        })
    }
    LazyVerticalGrid(GridCells.Fixed(4), Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(22.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(shown, key = { it }) { app ->
            val on = app in chosen
            Column(
                Modifier.tap {
                    chosen = if (on) chosen - app else chosen + app
                    if (app == typed) search = ""
                }
                    .semantics { contentDescription = apps.name(app) + if (on) ", chosen" else "" }.padding(top = 7.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box {
                    Box(Modifier.border(2.dp, if (on) Ink.Text else Ink.Page.copy(alpha = 0f), RoundedCornerShape(19.dp)).padding(5.dp)) { AppIcon(app, 58.dp) }
                    if (on) Box(Modifier.align(Alignment.TopEnd).offset(4.dp, (-4).dp).size(23.dp).background(Ink.Text, CircleShape), Alignment.Center) { Icon(Glyph.Check, 14.dp, Ink.Page, 2.2f) }
                }
                BasicText(apps.name(app), Modifier.padding(top = 4.dp), Type.plain(14.sp).copy(textAlign = TextAlign.Center), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
    val leaving = now - chosen.toSet()
    Row(Modifier.padding(top = 12.dp).fillMaxWidth().card(16.dp).heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        AppStack(chosen, 30.dp, ring = Ink.CardEnd)
        Column(Modifier.weight(1f)) {
            Strong(if (chosen.isEmpty()) "Pick what drains you" else "${chosen.size} chosen", size = 15.sp)
            when {
                leaving.size == 1 -> Muted("${apps.name(leaving.first())} opens up at 04:00")
                leaving.isNotEmpty() -> Muted("${leaving.size} open up at 04:00")
                chosen.any { !it.startsWith(SITE) && hasSite(it) } -> Muted("Their websites count too")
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
    Note("Everything stays on this phone.", Modifier.padding(vertical = 14.dp), 15.sp)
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
