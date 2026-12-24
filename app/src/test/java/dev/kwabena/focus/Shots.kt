package dev.kwabena.focus

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.github.takahirom.roborazzi.captureRoboImage
import dev.kwabena.focus.ui.Apps
import dev.kwabena.focus.ui.LocalApps

/** Made up apps in the colours of the design. */
object FakeApps : Apps {
    private val colors = mapOf(
        "Loops" to ("#ff6f91" to "#c22f63"), "Chirp" to ("#66b7f2" to "#2a6fc4"), "Pics" to ("#b98af0" to "#6f3fc0"),
        "Tube" to ("#f26a5c" to "#b32a22"), "News" to ("#b9b09c" to "#8d8472"), "Bazaar" to ("#f3b75c" to "#c97a1e"),
        "Arcade" to ("#5a63d8" to "#2f3590"), "Mail" to ("#8d97a6" to "#525c6b"), "Messages" to ("#6fd08a" to "#2c8f4c"),
        "Maps" to ("#7fd1c4" to "#238a83"), "Code" to ("#4a5160" to "#23272f"), "Docs" to ("#7ea6f0" to "#3a62bd"),
    )

    override fun name(app: String) = app.removePrefix("site:")
    override fun all() = colors.keys.sorted()
    override fun fixed() = listOf("Phone", "Clock", "Settings")
    override fun essentials() = listOf("Messages", "Maps", "Mail")
    override fun icon(app: String): ImageBitmap? {
        val (top, end) = colors[app] ?: return null
        val bitmap = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply {
            drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, 0f, 128f, Color.parseColor(top), Color.parseColor(end), Shader.TileMode.CLAMP) })
            drawText(app.take(1), 64f, 90f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 72f
                textAlign = Paint.Align.CENTER
                typeface = Typeface.DEFAULT_BOLD
            })
        }
        return bitmap.asImageBitmap()
    }
}

/** Saves [content] as a picture in build/screens. */
fun shot(name: String, content: @Composable () -> Unit) = captureRoboImage("build/screens/$name.png") {
    CompositionLocalProvider(LocalApps provides FakeApps, content = content)
}
