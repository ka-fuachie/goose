package dev.kwabena.focus.watch

import android.accessibilityservice.AccessibilityService
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.ComposeView
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import dev.kwabena.focus.ui.Headline
import dev.kwabena.focus.ui.Ink
import dev.kwabena.focus.ui.Muted
import dev.kwabena.focus.ui.WideButton
import dev.kwabena.focus.ui.card

@Composable
fun WarningCard(onClose: () -> Unit, onKeep: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(14.dp).clip(RoundedCornerShape(24.dp)).card(24.dp).padding(20.dp)) {
        Headline("One minute left", 27.sp, line = 1.15f)
        Muted("Finish up, then it closes.", Modifier.padding(top = 4.dp), 16.sp)
        Row(Modifier.padding(top = 16.dp), Arrangement.spacedBy(10.dp)) {
            WideButton("Close now", onClose, Modifier.weight(1f), height = 48.dp, size = 16.sp)
            WideButton("Keep going", onKeep, Modifier.weight(1f), Ink.Raised, Ink.Text, 48.dp, 16.sp)
        }
    }
}

/** The card above, drawn over whatever app is open. It takes touches only where it is. */
class Warning(private val service: AccessibilityService) {
    private val windows = service.getSystemService(WindowManager::class.java)
    private var view: ComposeView? = null
    private var owner: Owner? = null

    fun show(onClose: () -> Unit) {
        hide()
        val owner = Owner().also { this.owner = it }
        val view = ComposeView(service).also { this.view = it }
        view.setViewTreeLifecycleOwner(owner)
        view.setViewTreeSavedStateRegistryOwner(owner)
        view.setContent { WarningCard(onClose = { hide(); onClose() }, onKeep = ::hide) }
        windows.addView(view, WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.BOTTOM })
        owner.start()
    }

    fun hide() {
        view?.let(windows::removeView)
        owner?.stop()
        view = null
        owner = null
    }

    /** Compose needs to know when a screen starts and ends. A window drawn by a service has to say so itself. */
    private class Owner : LifecycleOwner, SavedStateRegistryOwner {
        private val registry = LifecycleRegistry(this)
        private val saved = SavedStateRegistryController.create(this).apply { performRestore(null) }
        override val lifecycle: Lifecycle get() = registry
        override val savedStateRegistry: SavedStateRegistry get() = saved.savedStateRegistry
        fun start() { registry.currentState = Lifecycle.State.RESUMED }
        fun stop() { registry.currentState = Lifecycle.State.DESTROYED }
    }
}
