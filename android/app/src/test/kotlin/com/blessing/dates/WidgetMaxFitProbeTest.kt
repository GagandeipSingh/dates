package com.blessing.dates

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** WIDGET_STEP_PROBE=<dir>: the shared text step each real cell takes, per room fraction and font. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetMaxFitProbeTest {
    @Test
    fun probe() {
        val dir = System.getenv("WIDGET_STEP_PROBE") ?: return
        val out = StringBuilder()
        val cells = listOf(
            Triple(185f, 100f, true), Triple(185f, 216f, true), Triple(319f, 100f, true), Triple(319f, 216f, true),
            Triple(126f, 62f, false), Triple(330f, 62f, false), Triple(156f, 160f, false), Triple(330f, 160f, false),
            Triple(196f, 97f, false), Triple(330f, 97f, false), Triple(196f, 205f, false), Triple(330f, 205f, false),
            Triple(179f, 94f, true), Triple(373f, 94f, true), Triple(179f, 200f, true), Triple(373f, 200f, true),
        )
        run {
            val room = "card"
            for (font in listOf(1.0f, 1.3f)) {
                RuntimeEnvironment.setQualifiers("xxhdpi")
                RuntimeEnvironment.setFontScale(font)
                val c = ApplicationProvider.getApplicationContext<Context>()
                val f = HomeWidgets.today(c)
                val app = AppLook.read(c)
                val row = cells.joinToString("  ") { (w, h, b) -> "${w.toInt()}x${h.toInt()}${if (b) "" else "f"}=${HomeWidgets.sharedStep(c, w, h, f, app, 100, 12, b)}" }
                out.append("room $room font $font  $row\n")
            }
        }
        java.io.File(dir).also { it.mkdirs() }.resolve("shared.txt").writeText(out.toString())
    }
}
