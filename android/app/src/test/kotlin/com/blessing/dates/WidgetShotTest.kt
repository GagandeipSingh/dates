package com.blessing.dates

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import android.widget.FrameLayout
import androidx.test.core.app.ApplicationProvider
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Renders chosen widget sizes to PNGs (WIDGET_SHOTS=kind:w:h,...), for looking at. Skipped without it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetShotTest {
    @Test
    fun shots() {
        val spec = System.getenv("WIDGET_SHOTS") ?: return
        val out = java.io.File(System.getenv("WIDGET_SHOTS_DIR") ?: System.getProperty("java.io.tmpdir"))
        out.mkdirs()
        RuntimeEnvironment.setQualifiers("xxhdpi")
        System.getenv("WIDGET_SHOTS_FONT")?.toFloatOrNull()?.let { RuntimeEnvironment.setFontScale(it) }
        val c = ApplicationProvider.getApplicationContext<Context>()
        val d = c.resources.displayMetrics.density
        val f = HomeWidgets.today(c)
        val app = AppLook.read(c)
        for (item in spec.split(',')) {
            val (k, ws, hs) = item.split(':')
            val kind = WidgetKind.valueOf(k)
            val w = ws.toInt(); val h = hs.toInt()
            val style = WidgetStyle.default(kind)
            val rv = if (kind == WidgetKind.PAIR) HomeWidgets.pairOf(c, f, app, style, 12, 0f, false, android.util.SizeF(w.toFloat(), h.toFloat()))
                else HomeWidgets.build(c, kind, HomeWidgets.shapeFor(kind, w.toFloat(), h.toFloat()), f, app, style, 12)
            val root = rv.apply(c, FrameLayout(c)).also { fillClocks(it) }
            val pw = (w * d).toInt(); val ph = (h * d).toInt()
            root.measure(View.MeasureSpec.makeMeasureSpec(pw, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(ph, View.MeasureSpec.EXACTLY))
            root.layout(0, 0, pw, ph)
            val bmp = Bitmap.createBitmap(pw + 40, ph + 40, Bitmap.Config.ARGB_8888)
            val cv = Canvas(bmp); cv.drawColor(Color.rgb(90, 110, 140)); cv.translate(20f, 20f)
            root.draw(cv)
            java.io.File(out, "${k}_${w}x${h}.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    /** WIDGET_A55=1: the Pair as a Galaxy A55 (density 420, 5 x 6) asks for it, through views(). */
    @Test
    fun a55Pair() {
        System.getenv("WIDGET_A55") ?: return
        val out = java.io.File(System.getenv("WIDGET_SHOTS_DIR") ?: System.getProperty("java.io.tmpdir"))
        out.mkdirs()
        RuntimeEnvironment.setQualifiers("xxhdpi")
        val c = ApplicationProvider.getApplicationContext<Context>()
        val d = c.resources.displayMetrics.density
        val o = android.os.Bundle().apply {
            putFloat("hsResizeRatio", 0.8333333f)
            putString("hsMode", "OneUI_DIY")
            putInt("semAppWidgetColumnSpan", 4)
            putParcelableArrayList(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_SIZES, arrayListOf(android.util.SizeF(429.7143f, 101.942856f)))
        }
        val rv = HomeWidgets.views(c, WidgetKind.PAIR, o, WidgetStyle.default(WidgetKind.PAIR), 21)
        val root = rv.apply(c, FrameLayout(c)).also { fillClocks(it) }
        val pw = (429.7f * d).toInt(); val ph = (101.94f * d).toInt()
        root.measure(View.MeasureSpec.makeMeasureSpec(pw, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(ph, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, pw, ph)
        val bmp = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp); cv.drawColor(Color.rgb(90, 110, 140))
        root.draw(cv)
        java.io.File(out, "A55_PAIR.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** A TextClock shows nothing until attached to a window: give it the widest time it can show. */
    private fun fillClocks(v: View) {
        if (v is android.widget.TextClock) v.text = if (v.id == R.id.ampm) "PM" else "12:59"
        if (v is android.view.ViewGroup) for (i in 0 until v.childCount) fillClocks(v.getChildAt(i))
    }

    /** WIDGET_PROBE=KIND:SHAPE,...: for each, the sizes its text fits at 100%. */
    @Test
    fun probe() {
        val spec = System.getenv("WIDGET_PROBE") ?: return
        RuntimeEnvironment.setQualifiers("xxhdpi")
        val c = ApplicationProvider.getApplicationContext<Context>()
        val f = HomeWidgets.today(c)
        val app = AppLook.read(c)
        val out = StringBuilder()
        for (item in spec.split(',')) {
            val (k, sh) = item.split(':')
            val kind = WidgetKind.valueOf(k)
            val shape = HomeWidgets.Shape.valueOf(sh)
            out.append("$item\n")
            for (h in listOf(110, 120, 125, 130, 140, 150, 160, 175, 183, 200, 216, 250)) {
                val row = listOf(100, 110, 115, 118, 126, 140, 156, 170, 179, 200, 230, 256, 265, 272, 300, 330, 373).joinToString(" ") { w ->
                    val v = HomeWidgets.buildAt(c, kind, shape, f, app, WidgetStyle.default(kind), 12, 0f, 100)
                    if (WidgetFit.fits(c, v, w.toFloat(), h.toFloat())) "$w" else "-".padStart(w.toString().length)
                }
                out.append("  h$h: $row\n")
            }
        }
        java.io.File(System.getenv("WIDGET_SHOTS_DIR") ?: System.getProperty("java.io.tmpdir")).also { it.mkdirs() }.resolve("probe.txt").writeText(out.toString())
    }
}
