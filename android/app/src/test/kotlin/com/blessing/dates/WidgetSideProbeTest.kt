package com.blessing.dates

import android.content.Context
import android.util.SizeF
import androidx.test.core.app.ApplicationProvider
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** WIDGET_STEP_PROBE=<dir>: the step a wide row (with its side card) takes at narrower real cells. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetSideProbeTest {
    @Test
    fun probe() {
        val dir = System.getenv("WIDGET_STEP_PROBE") ?: return
        val out = StringBuilder()
        for (font in listOf(1.0f, 1.3f)) {
            RuntimeEnvironment.setQualifiers("xxhdpi")
            RuntimeEnvironment.setFontScale(font)
            val c = ApplicationProvider.getApplicationContext<Context>()
            val f = HomeWidgets.today(c)
            val app = AppLook.read(c)
            for ((w, h, band) in listOf(Triple(185f, 100f, 10f), Triple(196f, 97f, 8f), Triple(179f, 94f, 0f), Triple(162f, 97f, 8f))) {
                val row = listOf(
                    WidgetKind.TODAY to HomeWidgets.Shape.ROW, WidgetKind.TODAY to HomeWidgets.Shape.ROW_WIDE,
                    WidgetKind.TIME to HomeWidgets.Shape.TIME_ROW, WidgetKind.TIME to HomeWidgets.Shape.TIME_ROW_WIDE,
                ).joinToString("  ") { (k, s) ->
                    val rv = HomeWidgets.build(c, k, s, f, app, WidgetStyle.default(k), 12, band, HomeWidgets.MAX_STEP, SizeF(w, h))
                    "$s=${HomeWidgets.lastStep}${if (WidgetFit.fits(c, rv, w, h)) "" else "!CUT"}"
                }
                out.append("font $font ${w.toInt()}x${h.toInt()} band $band  $row\n")
            }
        }
        java.io.File(dir).also { it.mkdirs() }.resolve("side.txt").writeText(out.toString())
    }
}
