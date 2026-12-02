package com.blessing.dates

import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.io.File

/**
 * Profile builds only (src/profile): sets cache/wall.jpg as the home and
 * lock wallpaper, to judge the widgets on a real photo. Nothing opens.
 *
 * adb shell am broadcast -n com.blessing.dates/.WallpaperSet
 */
class WallpaperSet : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        Thread {
            try {
                val file = File(context.cacheDir, "wall.jpg")
                if (file.exists()) file.inputStream().use { WallpaperManager.getInstance(context).setStream(it) }
            } finally {
                pending.finish()
            }
        }.start()
    }
}
