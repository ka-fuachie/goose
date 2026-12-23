package dev.kwabena.focus.data

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import java.time.ZoneId

class AndroidTime(private val context: Context) : PhoneTime {
    override val wall get() = System.currentTimeMillis()
    override val elapsed get() = SystemClock.elapsedRealtime()
    override val boot get() = global(Settings.Global.BOOT_COUNT)
    override val automatic get() = global(Settings.Global.AUTO_TIME) == 1
    override val zone: ZoneId get() = ZoneId.systemDefault()

    private fun global(name: String) = Settings.Global.getInt(context.contentResolver, name, 0)
}
