package dev.kwabena.focus.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.Encoder
import dev.kwabena.focus.share.Invite
import kotlinx.coroutines.delay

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
    /** A link for another device with a code in it, while adding one. Empty until the server has made it. */
    val link: String? = null,
    val code: String = "",
    val codeLeft: String = "",
)

class DevicesActions(
    val back: () -> Unit,
    /** A code and a server were typed. */
    val typed: (String, String) -> Unit,
    val join: () -> Unit,
    val cancel: () -> Unit,
    val add: () -> Unit,
    val copy: (String) -> Unit,
    val remove: (String) -> Unit,
    val keep: (String) -> Unit,
)

/** Where devices are put together, so they share their limits. */
@Composable
fun DevicesScreen(state: DevicesState, actions: DevicesActions) = Page(Modifier.imePadding()) {
    IconButton(Glyph.Back, "Back", actions.back, Modifier.offset(x = (-12).dp), Ink.Muted)
    when {
        state.link != null -> Adding(state, state.link, actions)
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
private fun ColumnScope.Alone(state: DevicesState, actions: DevicesActions) {
    var code by rememberSaveable { mutableStateOf("") }
    var server by rememberSaveable { mutableStateOf("") }
    fun join() { if (!state.busy && code.isNotBlank()) actions.typed(code, server) }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        Headline("One limit,\nevery device", 42.sp, Modifier.padding(top = 4.dp))
        Note("What you use on one counts on all of them, and focus closes apps on all of them.", Modifier.padding(top = 14.dp))
        Row(Modifier.padding(top = 26.dp).fillMaxWidth().card().padding(16.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).background(Ink.Raised, CircleShape), Alignment.Center) { Icon(Glyph.Scan) }
            Column {
                Strong("Scan the code", size = 17.sp)
                Muted("With the camera of this phone", size = 15.sp)
            }
        }
        Muted("or type it", Modifier.align(Alignment.CenterHorizontally).padding(vertical = 14.dp), 15.sp)
        Column(Modifier.fillMaxWidth().card()) {
            Field("Code, or paste a link", code, "K7M4 QX2P", ::join) { typed ->
                val invite = Invite.from(typed, secure = false)
                code = if (invite?.how == "code") Invite.spaced(invite.secret) else typed
                if (invite?.how == "code") server = invite.server.removePrefix("https://")
            }
            Rule()
            Field("Server", server, "goose-share.you.workers.dev", ::join) { server = it }
        }
        Note("Both are on your other device, in *Devices*, then *Add a device*. A new server shows them once it is set up.", Modifier.padding(top = 16.dp, bottom = 16.dp), 15.sp)
    }
    if (state.problem != null) Plain(state.problem, Modifier.padding(bottom = 14.dp), 15.sp)
    else Muted("No server yet? The readme says how to make one.", Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp, bottom = 14.dp))
    WideButton(if (state.busy) "One moment" else "Join", ::join, Modifier.fillMaxWidth())
}

@Composable
private fun Field(name: String, value: String, hint: String, onDone: () -> Unit, onChange: (String) -> Unit) {
    Column(Modifier.padding(horizontal = 18.dp, vertical = 13.dp)) {
        Muted(name)
        Entry(value, onChange, hint, Modifier.padding(top = 2.dp).semantics { contentDescription = name }, Type.plain(20.sp, weight = FontWeight.Medium), onDone = onDone)
    }
}

/** Another device can scan this, or somebody types it there. */
@Composable
private fun ColumnScope.Adding(state: DevicesState, link: String, actions: DevicesActions) {
    Headline("Add a device", 40.sp, Modifier.padding(top = 4.dp))
    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), Arrangement.Center, Alignment.CenterHorizontally) {
        if (link.isEmpty()) {
            Muted(state.problem ?: "One moment", size = 16.sp)
        } else {
            Qr(link, Modifier.padding(top = 16.dp).background(Color.White, RoundedCornerShape(22.dp)).padding(18.dp).size(204.dp))
            Strong(state.code.chunked(4).joinToString("  "), Modifier.padding(top = 24.dp).semantics { contentDescription = state.code.toList().joinToString(" ") }, 32.sp)
            Muted(state.host, Modifier.padding(top = 4.dp), 16.sp)
            Row(Modifier.padding(top = 16.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Muted("Works once, for", size = 15.sp)
                Dots(state.codeLeft, 26.dp)
            }
        }
    }
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        delay(2_000)
        copied = false
    }
    if (link.isNotEmpty()) {
        Row(
            Modifier.tap { actions.copy(link); copied = true }.fillMaxWidth().heightIn(min = 54.dp).background(Ink.Raised, RoundedCornerShape(16.dp)),
            Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
        ) {
            Icon(if (copied) Glyph.Check else Glyph.Copy, 17.dp, if (copied) Ink.Mint else Ink.Text)
            Strong(if (copied) "Copied" else "Copy link", size = 17.sp)
        }
    }
    Note("Only for your own devices. Whoever uses it shares your limits and sees your history and tasks.", Modifier.padding(top = 14.dp, bottom = 6.dp), 15.sp)
}

/** [text] as a picture to scan. */
@Composable
private fun Qr(text: String, modifier: Modifier) {
    val code = remember(text) { Encoder.encode(text, ErrorCorrectionLevel.M).matrix }
    Canvas(modifier.semantics { contentDescription = "Code to scan" }) {
        val side = size.width / code.width
        val path = Path()
        for (y in 0 until code.height) for (x in 0 until code.width) {
            if (code.get(x, y).toInt() == 1) path.addRect(Rect(Offset(x * side, y * side), Size(side, side)))
        }
        // All at once, so there are no lines between them.
        drawPath(path, Ink.Page)
    }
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
        WideButton("Add a device", actions.add, Modifier.padding(top = 24.dp).fillMaxWidth(), Ink.Raised, Ink.Text)
        Problem(state)
    }
}
