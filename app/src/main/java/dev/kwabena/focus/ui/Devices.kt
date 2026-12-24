package dev.kwabena.focus.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** One device in the list. [leaving] says when it goes, if it does. */
data class DeviceLine(val id: String, val name: String, val mac: Boolean, val line: String, val leaving: String? = null)

data class DevicesState(
    /** Empty while this phone is on its own. */
    val devices: List<DeviceLine> = emptyList(),
    val host: String = "",
    /** Why it is not up to date, if so. */
    val behind: String? = null,
    /** The server a link asks to share with. */
    val invited: String? = null,
    val busy: Boolean = false,
    val problem: String? = null,
    /** For another device, and how long it still works. */
    val code: String? = null,
    val codeLeft: String = "",
)

class DevicesActions(
    val back: () -> Unit,
    /** Something was pasted. */
    val link: (String) -> Unit,
    val join: () -> Unit,
    val cancel: () -> Unit,
    val code: () -> Unit,
    val remove: (String) -> Unit,
    val keep: (String) -> Unit,
)

/** Where devices are put together, so they share their limits. */
@Composable
fun DevicesScreen(state: DevicesState, actions: DevicesActions) = Page {
    IconButton(Glyph.Back, "Back", actions.back, Modifier.offset(x = (-12).dp), Ink.Muted)
    when {
        state.devices.isNotEmpty() -> Together(state, actions)
        state.invited != null -> Asked(state, state.invited, actions)
        else -> Alone(state, actions)
    }
}

@Composable
private fun Problem(state: DevicesState) {
    if (state.problem != null) Plain(state.problem, Modifier.padding(top = 14.dp), 15.sp)
}

@Composable
private fun Alone(state: DevicesState, actions: DevicesActions) {
    Headline("One limit,\nevery device", 40.sp, Modifier.padding(top = 8.dp))
    Note("What you use on one device counts on all of them, and focus closes apps on all of them.", Modifier.padding(top = 16.dp))
    Note("It goes through a server of *your own*. Scan the code it shows with the camera, or paste its link here.", Modifier.padding(top = 12.dp, bottom = 24.dp))
    AddBox("Paste the link", actions.link)
    Problem(state)
}

@Composable
private fun ColumnScope.Asked(state: DevicesState, host: String, actions: DevicesActions) {
    Headline("Share with", "your server?", 40.sp, Modifier.padding(top = 8.dp))
    Strong(host, Modifier.padding(top = 20.dp), 17.sp)
    Note("Everything this phone has recorded goes there, and from there to your other devices: which apps and sites you used and when, your groups and your tasks.", Modifier.padding(top = 12.dp))
    Note("Only go on if this is a server you set up yourself.", Modifier.padding(top = 12.dp))
    Problem(state)
    Column(Modifier.weight(1f)) {}
    WideButton(if (state.busy) "One moment" else "Share", { if (!state.busy) actions.join() }, Modifier.fillMaxWidth())
    TextButton("Not now", actions.cancel, Modifier.fillMaxWidth().padding(top = 6.dp), Ink.Muted, Alignment.Center)
}

@Composable
private fun ColumnScope.Together(state: DevicesState, actions: DevicesActions) {
    Headline("Devices", 36.sp, Modifier.padding(top = 8.dp), 1.1f)
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        Muted(state.behind ?: "They share their limits", Modifier.padding(top = 6.dp, bottom = 20.dp), 15.sp)
        for (device in state.devices) {
            Rule()
            Row(Modifier.fillMaxWidth().heightIn(min = 72.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                Icon(if (device.mac) Glyph.Mac else Glyph.Phone, 24.dp, Ink.Muted)
                Column(Modifier.weight(1f)) {
                    Strong(device.name, lines = 1)
                    Muted(device.leaving ?: device.line)
                }
                if (device.leaving != null) TextButton("Keep", { actions.keep(device.id) }, Modifier.semantics { contentDescription = "Keep ${device.name}" })
                else IconButton(Glyph.Cross, "Take out ${device.name}", { actions.remove(device.id) }, Modifier.offset(x = 14.dp), Ink.Muted, 14.dp)
            }
        }
        Rule()
        if (state.code == null) {
            WideButton(if (state.busy) "One moment" else "Add a device", { if (!state.busy) actions.code() }, Modifier.padding(top = 24.dp).fillMaxWidth(), Ink.Raised, Ink.Text)
            Problem(state)
        } else {
            Column(Modifier.padding(top = 24.dp).fillMaxWidth().card().padding(20.dp)) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Muted("Works once, for")
                    Dots(state.codeLeft, 20.dp)
                }
                Strong(state.code.chunked(4).joinToString("  "), Modifier.padding(top = 14.dp).semantics { contentDescription = state.code.toList().joinToString(" ") }, 38.sp)
                Note("Open Goose on the other device and type this code, and *${state.host}* as the server.", Modifier.padding(top = 14.dp), 15.sp)
            }
        }
    }
}
