package com.blessing.dates

import android.content.Context
import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.RemoteViews
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Every widget, at every size a launcher can hand it, keeps every part inside
 * the widget and every word whole. Ported from Go Echoo's widget test
 * (EchoHomeWidgetTest.everyShapeFitsEverySize), which caught what reading the
 * layouts did not: grids differ (a 2 x 2 is 118 dp on one launcher and 179 on
 * another, a row 62 to 100 dp tall), so a layout that only fits the grid it
 * was tried on is the bug this catches.
 *
 * The REAL RemoteViews are applied, so a layout a launcher cannot inflate
 * ("Can't load widget") fails here too.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetFitTest {

    private val widths = listOf(57, 70, 86, 100, 110, 118, 126, 150, 156, 179, 200, 230, 240, 247, 256, 265, 272, 300, 330, 373, 420)
    // From 56 dp: no widget here resizes below 60, and the shortest one-row
    // cell measured on a phone is Samsung's 62.
    private val heights = listOf(56, 62, 74, 83, 94, 110, 120, 130, 140, 150, 160, 183, 200, 216, 223, 250, 305)

    @Test
    fun everyWidgetFitsEverySize() {
        val bad = mutableListOf<String>()
        // The phone's font sizes up to the largest a phone's display
        // settings offer (1.3); each with the widget's own text sizes. The
        // widget steps its text down to fit, so every one must come out whole.
        for ((scale, texts) in listOf(1f to listOf(90, 100, 110, 120, 130), 1.15f to listOf(100, 130), 1.3f to listOf(100, 130))) {
            RuntimeEnvironment.setQualifiers("xxhdpi")
            RuntimeEnvironment.setFontScale(scale)
            val c = ApplicationProvider.getApplicationContext<Context>()
            sweep(c, "font ${scale}x", texts, bad)
        }
        java.io.File(System.getProperty("java.io.tmpdir"), "dates_widget_misfits.txt").writeText(bad.joinToString("\n"))
        assertTrue("${bad.size} misfits:\n" + bad.take(25).joinToString("\n"), bad.isEmpty())
    }

    /**
     * At the default text size and the phone's normal font, every layout draws
     * at its designed size: stepping down is for big fonts, never the way a
     * too-tight layout threshold hides itself (a layout's smallest cell must
     * be one it was designed for).
     */
    @Test
    fun theDefaultTextIsNeverSteppedDown() {
        RuntimeEnvironment.setQualifiers("xxhdpi")
        RuntimeEnvironment.setFontScale(1f)
        val c = ApplicationProvider.getApplicationContext<Context>()
        val f = HomeWidgets.today(c)
        val app = AppLook.read(c)
        val stepped = mutableListOf<String>()
        for (kind in WidgetKind.entries) for (shape in HomeWidgets.shapes(kind)) {
            if (kind == WidgetKind.PAIR) continue
            HomeWidgets.build(c, kind, shape, f, app, WidgetStyle.default(kind), 12)
            // The widgets draw today's real date, and the longest weekday
            // ("WEDNESDAY") or a long week line may take a layout's smallest
            // cell up to two steps down; more than that is a threshold set
            // too tight.
            if (HomeWidgets.lastStep < 80) stepped += "$kind $shape: ${HomeWidgets.lastStep}%"
        }
        assertTrue("Stepped down at the default size:\n" + stepped.joinToString("\n"), stepped.isEmpty())
    }

    private fun sweep(c: Context, tag: String, texts: List<Int>, bad: MutableList<String>) {
        val f = HomeWidgets.today(c)
        val app = AppLook.read(c)
        for (kind in WidgetKind.entries) {
            for (text in texts) {
                val style = WidgetStyle.default(kind).copy(textScale = text)
                if (kind == WidgetKind.PAIR) {
                    for (w in widths.filter { it >= 230 }) for (h in heights.filter { it <= 110 }) {
                        check(c, "$tag PAIR t$text", w, h, HomeWidgets.pairOf(c, f, app, style, 12, 0f, narrow = w < HomeWidgets.PAIR_ROOMY_W), bad)
                    }
                    continue
                }
                // A pill is never narrower than 150 dp (its minResizeWidth;
                // the pair's halves from its 300).
                val pill = kind == WidgetKind.PILL_DATE || kind == WidgetKind.PILL_TIME || kind == WidgetKind.PILL_PAIR
                for (w in widths.filter { !pill || it >= 150 }) for (h in heights) {
                    val shape = HomeWidgets.shapeFor(kind, w.toFloat(), h.toFloat())
                    val rv = HomeWidgets.build(c, kind, shape, f, app, style, 12)
                    check(c, "$tag $kind $shape t$text", w, h, rv, bad)
                }
                // A 5 x 5 grid's tall cells: the card inset by a see-through
                // band, its text a step smaller (HomeWidgets.TALL_CELLS).
                for (w in widths.filter { !pill || it >= 150 }) for ((cell, h, band) in listOf(Triple(96f, 100, 10f), Triple(205f, 216, 24f))) {
                    val shape = HomeWidgets.shapeFor(kind, w.toFloat(), cell)
                    val rv = HomeWidgets.build(c, kind, shape, f, app, style, 12, band)
                    check(c, "$tag $kind $shape t$text band", w, h, rv, bad)
                }
            }
        }
    }

    private fun check(c: Context, name: String, w: Int, h: Int, rv: RemoteViews, bad: MutableList<String>) {
        val d = c.resources.displayMetrics.density
        val root = rv.apply(c, FrameLayout(c))
        WidgetFit.fillClocks(root, false)
        val pw = (w * d).toInt()
        val ph = (h * d).toInt()
        root.measure(
            View.MeasureSpec.makeMeasureSpec(pw, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(ph, View.MeasureSpec.EXACTLY),
        )
        root.layout(0, 0, pw, ph)
        for (p in WidgetFit.problems(root, pw, ph)) bad += "$name ${w}x$h: $p"
    }
}
