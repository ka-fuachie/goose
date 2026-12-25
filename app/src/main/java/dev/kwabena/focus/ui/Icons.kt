package dev.kwabena.focus.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Drawn on a 16 by 16 grid. */
enum class Glyph(private val data: String, val solid: Boolean = false) {
    Play("M4.5 2.5v11l9-5.5z", solid = true),
    Pause("M4.500 2.500h1a1 1 0 0 1 1 1v9a1 1 0 0 1-1 1h-1a1 1 0 0 1-1-1v-9a1 1 0 0 1 1-1zM10.500 2.500h1a1 1 0 0 1 1 1v9a1 1 0 0 1-1 1h-1a1 1 0 0 1-1-1v-9a1 1 0 0 1 1-1z", solid = true),
    Stop("M5.400 4h5.200a1.400 1.400 0 0 1 1.400 1.400v5.200a1.400 1.400 0 0 1-1.400 1.400H5.400A1.400 1.400 0 0 1 4 10.600V5.400A1.400 1.400 0 0 1 5.400 4z", solid = true),
    Lock("M4.900 7h6.200a1.400 1.400 0 0 1 1.400 1.400v3.700a1.400 1.400 0 0 1-1.400 1.400H4.900a1.400 1.400 0 0 1-1.400-1.400V8.400A1.400 1.400 0 0 1 4.900 7zM5.500 7V5.200a2.500 2.500 0 0 1 5 0V7"),
    Today("M2.200 8a5.800 5.800 0 1 0 11.600 0a5.800 5.800 0 1 0-11.600 0zM5.600 8.200l1.700 1.700 3.200-3.600"),
    Usage("M3.500 13V9M8 13V3M12.500 13V6.500"),
    Site("M2.200 8a5.800 5.800 0 1 0 11.600 0a5.800 5.800 0 1 0-11.600 0zM2.400 8h11.200M8 2.200c3 3.400 3 8.200 0 11.600c-3-3.400-3-8.200 0-11.600z"),
    Everything("M3 3h3.500v3.500H3zM9.500 3H13v3.500H9.500zM3 9.500h3.500V13H3zM9.500 9.500H13V13H9.500z"),
    Phone("M5.700 1.800h4.600a1.300 1.300 0 0 1 1.300 1.300v9.800a1.300 1.300 0 0 1-1.300 1.300H5.700a1.300 1.300 0 0 1-1.300-1.300V3.100A1.300 1.300 0 0 1 5.700 1.800zM7.200 12h1.600"),
    Mac("M4.300 3.200h7.400a1.200 1.200 0 0 1 1.200 1.200v5.800H3.100V4.400A1.200 1.200 0 0 1 4.300 3.200zM1.600 12.600h12.800"),
    Plus("M8 3v10M3 8h10"),
    Minus("M3 8h10"),
    Right("M6 4l4 4-4 4"),
    Back("M10 3L5 8l5 5"),
    Up("M8 13V3.500M4 7.500l4-4 4 4"),
    Down("M8 3v9.500M4 8.500l4 4 4-4"),
    Scan("M2.500 5.500v-3h3M10.500 2.500h3v3M13.500 10.500v3h-3M5.500 13.500h-3v-3M5.500 8h5"),
    Copy("M6.500 5.500h6a1 1 0 0 1 1 1v6a1 1 0 0 1-1 1h-6a1 1 0 0 1-1-1v-6a1 1 0 0 1 1-1zM3.500 10.500h-1v-8h8v1"),
    Check("M3.500 8.500l3 3 6-7"),
    Cross("M4 4l8 8M12 4l-8 8");

    val path: Path by lazy { PathParser().parsePathString(data).toPath() }
}

@Composable
fun Icon(glyph: Glyph, size: Dp = 20.dp, color: Color = Ink.Text, line: Float = 1.4f, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        scale(this.size.width / 16f, androidx.compose.ui.geometry.Offset.Zero) {
            if (glyph.solid) drawPath(glyph.path, color)
            else drawPath(glyph.path, color, style = Stroke(line, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}
