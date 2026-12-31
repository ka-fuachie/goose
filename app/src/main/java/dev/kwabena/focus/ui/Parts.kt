package dev.kwabena.focus.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import dev.kwabena.focus.watch.SITE
import dev.kwabena.focus.watch.hasSite

// Page

@Composable
fun Page(modifier: Modifier = Modifier, dark: () -> Float = { 0f }, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxSize().glow(dark).windowInsetsPadding(WindowInsets.safeDrawing).padding(start = 24.dp, end = 24.dp, top = 22.dp, bottom = 14.dp),
        content = content,
    )
}

// Text

@Composable
fun Plain(text: String, modifier: Modifier = Modifier, size: TextUnit = 16.sp, color: Color = Ink.Text, line: Float = 1.4f) =
    BasicText(text, modifier, Type.plain(size, color, line = line))

@Composable
fun Muted(text: String, modifier: Modifier = Modifier, size: TextUnit = 14.sp) = Plain(text, modifier, size, Ink.Muted)

@Composable
fun Strong(text: String, modifier: Modifier = Modifier, size: TextUnit = 16.sp, color: Color = Ink.Text, lines: Int = Int.MAX_VALUE) =
    BasicText(text, modifier, Type.plain(size, color, FontWeight.Medium), maxLines = lines, overflow = TextOverflow.Ellipsis)

@Composable
fun Headline(text: String, size: TextUnit, modifier: Modifier = Modifier, line: Float = 1.07f) = BasicText(text, modifier, Type.headline(size, line = line))

/** The first line quiet, the second one not. */
@Composable
fun Headline(quiet: String, loud: String, size: TextUnit, modifier: Modifier = Modifier) = BasicText(
    buildAnnotatedString {
        pushStyle(TextStyle(color = Ink.Muted).toSpanStyle())
        append(quiet)
        pop()
        append("\n" + loud)
    },
    modifier, Type.headline(size),
)

/** Muted text where the parts between stars stand out. */
@Composable
fun Note(text: String, modifier: Modifier = Modifier, size: TextUnit = 17.sp) = BasicText(
    buildAnnotatedString {
        text.split('*').forEachIndexed { index, part ->
            if (index % 2 == 1) pushStyle(TextStyle(color = Ink.Text).toSpanStyle())
            append(part)
            if (index % 2 == 1) pop()
        }
    },
    modifier, Type.plain(size, Ink.Muted, line = 1.5f),
)

/**
 * Running time on a dot matrix display: every dot is there, and the digits light some of them.
 * Keeps its size whatever the text size setting.
 */
@Composable
fun Dots(text: String, height: Dp, modifier: Modifier = Modifier) {
    val dots = remember(text) { DotFont.dots(text) }
    val step = height / DotFont.ROWS
    Canvas(modifier.semantics { contentDescription = text }.size(step * DotFont.width(text), height)) {
        val cell = step.toPx()
        val dot = Size(cell * DotFont.FILL, cell * DotFont.FILL)
        dots.forEach {
            drawRoundRect(Ink.Text, Offset(it.column * cell, it.row * cell), dot, CornerRadius(cell * 0.1f), alpha = if (it.lit) 1f else 0.12f)
        }
    }
}

// Buttons

@Composable
fun Modifier.tap(label: String? = null, role: Role = Role.Button, enabled: Boolean = true, onHold: (() -> Unit)? = null, onTap: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val size by animateFloatAsState(if (pressed) 0.94f else 1f, label = "press")
    return if (onHold == null) scale(size).clickable(source, indication = null, enabled = enabled, onClickLabel = label, role = role, onClick = onTap)
    else scale(size).combinedClickable(source, indication = null, enabled = enabled, onClickLabel = label, role = role, onLongClick = onHold, onClick = onTap)
}

@Composable
fun RoundButton(glyph: Glyph, label: String, size: Dp, onTap: () -> Unit, modifier: Modifier = Modifier, fill: Color = Ink.Raised, ink: Color = Ink.Text) {
    Box(
        modifier.tap(onTap = onTap).semantics { contentDescription = label }.size(size).background(fill, CircleShape),
        contentAlignment = Alignment.Center,
    ) { Icon(glyph, size * 0.42f, ink) }
}

@Composable
fun IconButton(glyph: Glyph, label: String, onTap: () -> Unit, modifier: Modifier = Modifier, color: Color = Ink.Text, size: Dp = 22.dp) {
    Box(modifier.tap(onTap = onTap).semantics { contentDescription = label }.size(44.dp), contentAlignment = Alignment.Center) { Icon(glyph, size, color) }
}

@Composable
fun WideButton(text: String, onTap: () -> Unit, modifier: Modifier = Modifier, fill: Color = Ink.Text, ink: Color = Ink.Page, height: Dp = 54.dp, size: TextUnit = 17.sp) {
    Box(
        modifier.tap(onTap = onTap).heightIn(min = height).background(fill, RoundedCornerShape(16.dp)).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) { Strong(text, size = size, color = ink) }
}

@Composable
fun TextButton(text: String, onTap: () -> Unit, modifier: Modifier = Modifier, color: Color = Ink.Text, align: Alignment = Alignment.CenterStart) {
    Box(modifier.tap(onTap = onTap).sizeIn(minHeight = 48.dp, minWidth = 48.dp), contentAlignment = align) { Strong(text, color = color) }
}

@Composable
fun Switch(on: Boolean, label: String, onChange: (Boolean) -> Unit) {
    val place by animateFloatAsState(if (on) 1f else 0f, label = "switch")
    Box(
        Modifier.clickable(remember { MutableInteractionSource() }, null, role = Role.Switch) { onChange(!on) }
            .semantics { contentDescription = if (on) "$label, on" else "$label, off" }.size(50.dp, 44.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(50.dp, 30.dp).background(if (on) Ink.Text else Color(0xFF3A352F), CircleShape).padding(4.dp)) {
            Box(Modifier.offset(x = 20.dp * place).size(22.dp).background(if (on) Ink.Page else Ink.Muted, CircleShape))
        }
    }
}

// Apps

private val dim = ColorFilter.colorMatrix(ColorMatrix().apply {
    setToSaturation(0.55f)
    timesAssign(ColorMatrix().apply { setToScale(0.75f, 0.75f, 0.75f, 1f) })
})

/** With [marks] it shows which close in the browser: a site is a small browser window, and an app that brings its site has a globe. */
@Composable
fun AppIcon(app: String, size: Dp, modifier: Modifier = Modifier, closed: Boolean = false, marks: Boolean = false) {
    val site = app.startsWith(SITE)
    when {
        marks && site -> SiteWindow(app, size, modifier)
        marks && hasSite(app) -> Box(modifier) {
            PlainIcon(app, size, closed = closed)
            Box(
                Modifier.align(Alignment.BottomEnd).offset(size * 0.1f, size * 0.1f).size(size * 0.4f).background(Ink.Page, CircleShape).padding(size * 0.045f).background(Ink.Text, CircleShape),
                Alignment.Center,
            ) { Icon(Glyph.Site, size * 0.25f, Ink.Page, 1.6f) }
        }
        else -> PlainIcon(app, size, modifier, closed)
    }
}

@Composable
private fun PlainIcon(app: String, size: Dp, modifier: Modifier = Modifier, closed: Boolean = false, corner: Float = 0.25f) {
    val apps = LocalApps.current
    val icon = remember(app, apps.version) { apps.icon(app) }
    val shape = RoundedCornerShape(size * corner)
    if (icon != null) {
        Image(icon, apps.name(app), modifier.size(size).clip(shape), colorFilter = if (closed) dim else null)
    } else {
        Box(modifier.size(size).background(Ink.Raised, shape), contentAlignment = Alignment.Center) {
            if (app == EVERYTHING) Icon(Glyph.Everything, size * 0.5f, Ink.Muted)
            else Strong(apps.name(app).take(1).uppercase(), size = with(LocalDensity.current) { (size * 0.42f).toSp() }, color = Ink.Muted)
        }
    }
}

private val frame = Color(0xFF6B645A)

@Composable
private fun SiteWindow(app: String, size: Dp, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(size * 0.19f)
    val line = size * 0.024f
    Column(modifier.size(size).clip(shape).background(Ink.CardTop).border(line, frame, shape)) {
        Row(Modifier.fillMaxWidth().height(size * 0.21f).padding(start = size * 0.1f), Arrangement.spacedBy(size * 0.045f), Alignment.CenterVertically) {
            repeat(3) { Box(Modifier.size(size * 0.062f).background(Ink.Muted, CircleShape)) }
        }
        Box(Modifier.fillMaxWidth().height(line).background(frame))
        Box(Modifier.fillMaxSize(), Alignment.Center) { PlainIcon(app, size * 0.5f, corner = 0.2f) }
    }
}

/** An app that is on two devices is one app to look at. */
@Composable
private fun own(apps: List<String>): List<String> = LocalApps.current.let { known -> apps.map(known::alike).distinct() }

/** A group as one tile, with a few of its apps in it. */
@Composable
fun GroupIcon(apps: List<String>, size: Dp) {
    Column(Modifier.size(size).background(Ink.Raised, RoundedCornerShape(size * 0.25f)).padding(size * 0.14f), Arrangement.spacedBy(size * 0.08f)) {
        own(apps).take(4).chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(size * 0.08f)) { row.forEach { AppIcon(it, size * 0.32f) } }
        }
    }
}

/** The first few icons of a group, tucked under each other, and how many more there are. */
@Composable
fun AppStack(all: List<String>, size: Dp, modifier: Modifier = Modifier, ring: Color = Ink.Page, show: Int = 3, closed: Boolean = false) {
    val apps = own(all)
    val more = apps.size - show
    val shape = RoundedCornerShape(size * 0.25f)
    fun Modifier.ringed() = drawBehind {
        val edge = 2.5.dp.toPx()
        drawRoundRect(ring, Offset(-edge, -edge), Size(this.size.width + 2 * edge, this.size.height + 2 * edge), CornerRadius(size.toPx() * 0.25f + edge))
    }
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(size * -0.22f)) {
        apps.take(show).forEachIndexed { index, app -> AppIcon(app, size, Modifier.zIndex(show - index.toFloat()).ringed(), closed) }
        if (more > 0) {
            Box(
                Modifier.ringed().sizeIn(minWidth = size).height(size).background(Color(0xFF3A352F), shape).padding(start = size * 0.3f, end = size * 0.16f),
                contentAlignment = Alignment.Center,
            ) { Strong("+$more", size = 13.sp) }
        }
    }
}

// Focus

/** How far the timer is. Only ever used for focus. */
@Composable
fun Ruler(done: Float, modifier: Modifier = Modifier, color: Color = Ink.Coral) {
    Canvas(modifier.fillMaxWidth().height(22.dp)) {
        val line = 2.dp.toPx()
        for (tick in 0..50) {
            val x = line / 2 + tick * (size.width - line) / 50
            val from = if (tick % 5 == 0) line / 2 else size.height / 2
            drawLine(if (tick <= done * 50) color else Ink.Tick, Offset(x, from), Offset(x, size.height - line / 2), line, StrokeCap.Round)
        }
    }
}

/** What to do now, with a button that starts it. */
@Composable
fun NextUp(label: String, task: String, next: String, onStart: () -> Unit, modifier: Modifier = Modifier, button: Dp = 48.dp, glyph: Glyph = Glyph.Play) {
    Row(
        modifier.fillMaxWidth().card().padding(start = 18.dp, top = 14.dp, end = 14.dp, bottom = 14.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Muted(label)
            Strong(task, lines = 2)
            if (next.isNotEmpty()) Muted(next)
        }
        RoundButton(glyph, if (glyph == Glyph.Play) "Start $task" else "Back to $task", button, onStart, fill = Ink.Text, ink = Ink.Page)
    }
}

// Choosing

@Composable
fun Option(name: String, on: Boolean, onTap: () -> Unit) {
    val shape = RoundedCornerShape(13.dp)
    Box(
        Modifier.tap(onTap = onTap).semantics { selected = on }.heightIn(min = 44.dp).background(if (on) Ink.Raised else Color.Transparent, shape)
            .border(1.dp, if (on) Color.Transparent else Ink.Line, shape).padding(horizontal = 14.dp),
        Alignment.Center,
    ) { Strong(name, size = 15.sp, color = if (on) Ink.Text else Ink.Muted) }
}

// Typing

@Composable
fun Entry(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier, style: TextStyle = Type.plain(), lines: Int = 1, onDone: () -> Unit = {}) {
    BasicTextField(
        value, onChange, modifier.fillMaxWidth(), textStyle = style, singleLine = lines == 1, maxLines = lines, cursorBrush = SolidColor(Ink.Coral),
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions { onDone() },
    ) { field ->
        Box {
            if (value.isEmpty()) BasicText(hint, style = style.copy(color = Ink.Muted), maxLines = lines)
            field()
        }
    }
}

/** A one line box that adds something. With [typing] the keyboard is up from the start. */
@Composable
fun AddBox(hint: String, onAdd: (String) -> Unit, modifier: Modifier = Modifier, typing: Boolean = false) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (typing) focus.requestFocus() }
    var text by rememberSaveable { mutableStateOf("") }
    fun add() {
        if (text.isBlank()) return
        onAdd(text.trim())
        text = ""
    }
    Row(modifier.fillMaxWidth().card(14.dp).padding(start = 16.dp, end = 4.dp).heightIn(min = 50.dp), verticalAlignment = Alignment.CenterVertically) {
        Entry(text, { text = it }, hint, Modifier.weight(1f).focusRequester(focus), onDone = ::add)
        IconButton(Glyph.Plus, "Add", ::add, color = if (text.isBlank()) Ink.Muted else Ink.Text, size = 20.dp)
    }
}
