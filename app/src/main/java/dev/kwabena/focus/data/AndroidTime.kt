package dev.kwabena.focus.data

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import java.time.ZoneId

class AndroidTime(private val context: Context) : SystemTime {
    override val wall get() = System.currentTimeMillis()
    override val elapsed get() = SystemClock.elapsedRealtime()
    override val boot get() = global(Settings.Global.BOOT_COUNT)
    override val automatic get() = global(Settings.Global.AUTO_TIME) == 1
    override val zoneName: String get() = ZoneId.systemDefault().id

    private fun global(name: String) = Settings.Global.getInt(context.contentResolver, name, 0)
}

val Clock.zone: ZoneId get() = ZoneId.of(zoneName)
