package dev.kwabena.focus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.kwabena.focus.R

object Ink {
    val Text = Color(0xFFEDE8DE)
    val Muted = Color(0xFFA59D91)
    val Page = Color(0xFF11100E)
    val Raised = Color(0xFF2A2723)
    val Line = Color(0x1AEDE8DE)
    /** Only for what is running now. */
    val Coral = Color(0xFFEC8A73)
    val Mint = Color(0xFF8FCAB8)
    val Tick = Color(0xFF403B35)
    val CardTop = Color(0xFF24211D)
    val CardEnd = Color(0xFF1A1815)
}

private val Geist = FontFamily(
    Font(R.font.geist_regular, FontWeight.Normal),
    Font(R.font.geist_medium, FontWeight.Medium),
    Font(R.font.geist_semibold, FontWeight.SemiBold),
)
private val Newsreader = FontFamily(Font(R.font.newsreader))
private val Doto = FontFamily(Font(R.font.doto, FontWeight.Black))

object Type {
    private val centred = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

    fun plain(size: TextUnit = 16.sp, color: Color = Ink.Text, weight: FontWeight = FontWeight.Normal, line: Float = 1.4f) = TextStyle(
        fontFamily = Geist, fontSize = size, color = color, fontWeight = weight, lineHeight = line.em,
        fontFeatureSettings = "tnum", lineHeightStyle = centred,
    )

    /** One of these on each screen. */
    fun headline(size: TextUnit, color: Color = Ink.Text, line: Float = 1.07f) = TextStyle(
        fontFamily = Newsreader, fontSize = size, color = color, letterSpacing = (-0.022).em, lineHeight = line.em, lineHeightStyle = centred,
    )

    /** Only for time that is running. */
    fun dots(size: TextUnit, color: Color = Ink.Text) = TextStyle(
        fontFamily = Doto, fontSize = size, color = color, fontWeight = FontWeight.Black, letterSpacing = (-0.04).em, lineHeight = 1.em,
        lineHeightStyle = centred,
    )
}

fun Modifier.card(corner: Dp = 20.dp): Modifier {
    val shape = RoundedCornerShape(corner)
    return background(Brush.verticalGradient(listOf(Ink.CardTop, Ink.CardEnd)), shape)
        .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.04f))), shape)
}

/** A little warm light at the top of the page. */
fun Modifier.glow(): Modifier = background(Ink.Page).drawBehind {
    val radius = 340.dp.toPx()
    val middle = Offset(size.width / 2, -60.dp.toPx())
    scale(size.width * 1.2f / radius, 1f, middle) {
        drawCircle(Brush.radialGradient(listOf(Color(0xFF2B2621), Color(0x0011100E)), middle, radius), radius, middle)
    }
}
