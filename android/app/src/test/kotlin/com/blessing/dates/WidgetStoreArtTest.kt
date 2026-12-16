package com.blessing.dates

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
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
 * Renders the real widgets, alone on a transparent ground, for the Play Store
 * art (tool/store_widgets.py frames them; owner, 2026-12-16: "showcase the
 * widgets, no wallpaper, no phone"). Run with STORE_WIDGETS_DIR=<dir>;
 * skipped without it. Drawn through views(), as a placed widget is, at the
 * cells a Galaxy A35 gives, at 4x for a sharp store image.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetStoreArtTest {
    private val one = 97.066666f
    private val two = 211.2f
    private val c3 = 196.26666f
    private val c4 = 267.37778f
    private val c5 = 338.4889f

    @Test
    fun widgets() {
        val dir = System.getenv("STORE_WIDGETS_DIR") ?: return
        val out = java.io.File(dir).also { it.mkdirs() }
        RuntimeEnvironment.setQualifiers("xxxhdpi")
        val c = ApplicationProvider.getApplicationContext<Context>()
        // The Daily sky through the day: (name, hour, clock, am/pm).
        val day = listOf(
            Triple("dawn", 6, "6:10" to "AM"),
            Triple("morning", 8, "8:30" to "AM"),
            Triple("day", 12, "12:15" to "PM"),
            Triple("evening", 17, "5:10" to "PM"),
            Triple("dusk", 19, "7:05" to "PM"),
            Triple("night", 22, "10:30" to "PM"),
        )
        for ((name, hour, t) in day) {
            shot(c, out, "time_$name", WidgetKind.TIME, c3, one, daily(WidgetKind.TIME), hour, t.first, t.second)
            shot(c, out, "today_$name", WidgetKind.TODAY, c3, one, daily(WidgetKind.TODAY), hour, t.first, t.second)
        }
        val night = 22
        shot(c, out, "date_night", WidgetKind.DATE, c3, two, daily(WidgetKind.DATE), night, "10:30", "PM")
        shot(c, out, "upcoming_night", WidgetKind.UPCOMING, c4, two, daily(WidgetKind.UPCOMING), night, "10:30", "PM")
        shot(c, out, "pair_night", WidgetKind.PAIR, c5, one, daily(WidgetKind.PAIR), night, "10:30", "PM")
        shot(c, out, "date_morning", WidgetKind.DATE, c3, two, daily(WidgetKind.DATE), 8, "8:30", "AM")
        shot(c, out, "upcoming_day", WidgetKind.UPCOMING, c4, two, daily(WidgetKind.UPCOMING), 12, "12:15", "PM")
        for (bg in listOf(Background.DARK, Background.LIGHT)) {
            val tag = bg.name.lowercase()
            for (kind in listOf(WidgetKind.PILL_DATE, WidgetKind.PILL_TIME)) {
                shot(c, out, "${kind.name.lowercase()}_$tag", kind, c3, one, WidgetStyle.default(kind).copy(background = bg, transparency = 0), night, "10:30", "PM")
            }
            shot(c, out, "upcoming_$tag", WidgetKind.UPCOMING, c4, two, WidgetStyle.default(WidgetKind.UPCOMING).copy(background = bg, transparency = 0, matchDarkMode = false), night, "10:30", "PM")
            shot(c, out, "date_$tag", WidgetKind.DATE, c3, two, rounded(WidgetKind.DATE).copy(background = bg, matchDarkMode = false), night, "10:30", "PM")
        }
    }

    private fun rounded(kind: WidgetKind) = WidgetStyle.default(kind).copy(
        corners = Corners.ROUND, roundness = WidgetRadii.DP.indexOf(20) * 10, cornersChosen = true, transparency = 0,
    )

    private fun daily(kind: WidgetKind) = rounded(kind).copy(background = Background.DAILY)

    private fun shot(c: Context, out: java.io.File, name: String, kind: WidgetKind, w: Float, h: Float, style: WidgetStyle, hour: Int, clock: String, ampm: String) {
        val d = c.resources.displayMetrics.density
        val opts = android.os.Bundle().apply {
            putString("hsMode", "OneUI")
            putFloat("hsResizeRatio", 1f)
            putParcelableArrayList(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_SIZES, arrayListOf(android.util.SizeF(w, h)))
        }
        val rv = HomeWidgets.views(c, kind, opts, style, hour)
        val apply = android.widget.RemoteViews::class.java.getMethod(
            "apply", Context::class.java, android.view.ViewGroup::class.java,
            Class.forName("android.widget.RemoteViews\$InteractionHandler"), android.util.SizeF::class.java,
        )
        val root = (apply.invoke(rv, c, FrameLayout(c), null, android.util.SizeF(w, h)) as View).also { fillClocks(it, clock, ampm) }
        val pw = (w * d).toInt(); val ph = (h * d).toInt()
        root.measure(View.MeasureSpec.makeMeasureSpec(pw, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(ph, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, pw, ph)
        val bmp = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bmp))
        java.io.File(out, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun fillClocks(v: View, clock: String, ampm: String) {
        if (v is android.widget.TextClock) v.text = if (v.id == R.id.ampm) ampm else clock
        if (v is android.view.ViewGroup) for (i in 0 until v.childCount) fillClocks(v.getChildAt(i), clock, ampm)
    }
}
