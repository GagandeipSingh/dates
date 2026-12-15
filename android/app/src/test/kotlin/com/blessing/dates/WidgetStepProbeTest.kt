package com.blessing.dates

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** WIDGET_STEP_PROBE=<dir>: the text step each kind takes at each real cell size, per font scale. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetStepProbeTest {
    @Test
    fun probe() {
        val dir = System.getenv("WIDGET_STEP_PROBE") ?: return
        val out = StringBuilder()
        val cells = listOf(
            185f to 100f, 185f to 216f, 319f to 100f, 319f to 216f, // Oppo 5x5
            126f to 62f, 330f to 62f, 156f to 160f, 330f to 160f, 250f to 62f, // Samsung
            179f to 94f, 373f to 94f, 179f to 200f, 373f to 200f, 268f to 94f, // Pixel
        )
        for (font in listOf(1.0f, 1.15f, 1.3f)) {
            RuntimeEnvironment.setQualifiers("xxhdpi")
            RuntimeEnvironment.setFontScale(font)
            val c = ApplicationProvider.getApplicationContext<Context>()
            val f = HomeWidgets.today(c)
            val app = AppLook.read(c)
            for ((w, h, banded) in cells.map { Triple(it.first, it.second, true) } + listOf(Triple(196f, 97f, false), Triple(196f, 97f, true), Triple(330f, 97f, false))) {
                val row = WidgetKind.entries.filter { it != WidgetKind.PAIR }.joinToString("  ") { kind ->
                    val e = HomeWidgets.entryFor(kind, w, h, banded)
                    HomeWidgets.build(c, kind, e.shape, f, app, WidgetStyle.default(kind), 12, e.band)
                    "$kind:${e.shape}=${HomeWidgets.lastStep}"
                }
                out.append("font $font  ${w.toInt()}x${h.toInt()}${if (banded) "" else " oneui"}  $row\n")
            }
        }
        java.io.File(dir).also { it.mkdirs() }.resolve("steps.txt").writeText(out.toString())
    }
}
