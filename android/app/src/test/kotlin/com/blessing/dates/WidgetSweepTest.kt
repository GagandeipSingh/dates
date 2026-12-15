package com.blessing.dates

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.SizeF
import android.view.View
import android.widget.FrameLayout
import androidx.test.core.app.ApplicationProvider
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A contact sheet per widget: every cell size the test phones give
 * (Galaxy A35 and Oppo, 5 x 5 and 5 x 6 grids, each column and row count),
 * each drawn with the layout the launcher would pick for it. Run with
 * WIDGET_SWEEP_OUT=<dir>; skipped without it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetSweepTest {
    private val widths = listOf(110, 130, 160, 185, 196, 215, 240, 257, 267, 290, 319, 338, 365, 406)
    private val heights = listOf(62, 81, 93, 100, 125, 140, 154, 175, 200, 211, 225, 252)

    @Test
    fun sweep() {
        val outDir = System.getenv("WIDGET_SWEEP_OUT") ?: return
        val out = java.io.File(outDir).also { it.mkdirs() }
        RuntimeEnvironment.setQualifiers("night-xhdpi")
        val c = ApplicationProvider.getApplicationContext<Context>()
        val d = c.resources.displayMetrics.density
        val f = HomeWidgets.today(c)
        val app = AppLook.read(c)
        val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 11f * d }
        val pad = (6 * d).toInt()
        val head = (16 * d).toInt()
        for (kind in listOf(WidgetKind.TODAY, WidgetKind.DATE, WidgetKind.UPCOMING, WidgetKind.TIME)) {
            val style = WidgetStyle.default(kind)
            val colW = ((widths.max() * d).toInt() + pad)
            val rowH = ((heights.max() * d).toInt() + head + pad)
            val sheet = Bitmap.createBitmap(colW * widths.size + pad, rowH * heights.size + pad, Bitmap.Config.ARGB_8888)
            val cv = Canvas(sheet)
            cv.drawColor(0xFF6E7B86.toInt())
            val entries = HomeWidgets.entries(kind, true)
            val table = StringBuilder("h\\w " + widths.joinToString(" ") { it.toString().padStart(14) } + "\n")
            for ((yi, h) in heights.withIndex()) for ((xi, w) in widths.withIndex()) {
                // The launcher's rule: the largest entry by area that fits, else the smallest.
                val area = compareBy<HomeWidgets.Entry>({ it.key.width * it.key.height }, { it.key.height })
                val e = entries.filter { w >= it.key.width && h >= it.key.height }.maxWithOrNull(area) ?: entries.minWith(area)
                val cell = SizeF(w.toFloat(), h.toFloat())
                if (xi == 0) table.append(h.toString().padStart(4))
                table.append(" " + e.shape.name.lowercase().padStart(14))
                if (xi == widths.size - 1) table.append("\n")
                val x = pad + xi * colW
                val y = pad + yi * rowH
                cv.drawText("${w}x$h ${e.shape.name.lowercase()}", x.toFloat(), y + 12f * d, label)
                try {
                    val rv = HomeWidgets.build(c, kind, e.shape, f, app, style, 10, e.band, cell = cell)
                    val root = rv.apply(c, FrameLayout(c))
                    val pw = (w * d).toInt(); val ph = (h * d).toInt()
                    root.measure(View.MeasureSpec.makeMeasureSpec(pw, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(ph, View.MeasureSpec.EXACTLY))
                    root.layout(0, 0, pw, ph)
                    val bmp = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888)
                    root.draw(Canvas(bmp))
                    cv.drawBitmap(bmp, x.toFloat(), (y + head).toFloat(), null)
                } catch (ex: Exception) {
                    cv.drawText("ERR ${ex.javaClass.simpleName}", x.toFloat(), (y + head + 14 * d), label)
                }
            }
            java.io.File(out, "sweep_${kind.name.lowercase()}.txt").writeText(table.toString())
            java.io.File(out, "sweep_${kind.name.lowercase()}.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
