package com.blessing.dates

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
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
 * Draws the widget list's still previews (res/drawable-nodpi/widget_preview_*.png).
 *
 * Some launchers (ColorOS on Android 12, every launcher before 12) ignore
 * previewLayout and show previewImage, which was the app icon for every
 * widget, so "Time" looked like the date icon in the list. These are the
 * real widgets in their default look with the phone's corners,
 * drawn by the same code the home screen uses. Run with
 * WIDGET_PREVIEWS_RES=<res> to rewrite them (light and night); skipped without it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetPreviewImageTest {
    @Test
    fun previews() {
        val res = System.getenv("WIDGET_PREVIEWS_RES") ?: return
        // Light and dark, each the widget's default look as it lands: the
        // list follows the phone's theme the way the placed widget does.
        draw(res, "drawable-nodpi", "xxhdpi")
        draw(res, "drawable-night-nodpi", "night-xxhdpi")
    }

    private fun draw(res: String, folder: String, qualifiers: String) {
        val out = java.io.File(res, folder).also { it.mkdirs() }
        RuntimeEnvironment.setQualifiers(qualifiers)
        val c = ApplicationProvider.getApplicationContext<Context>()
        val d = c.resources.displayMetrics.density
        // One fixed moment for every still: the clock, its part of the day
        // and how much of today is left all agree, whenever it was drawn.
        val hour = 10
        val clock = "10:30"
        val ampm = "AM"
        // Each at the cell it lands in on a Galaxy A35 (One UI 5 x 6), with
        // the options that launcher really sends, drawn through the same
        // views() a placed widget takes: so the list shows exactly what
        // lands, band and step included. One UI lays a widget out at the
        // reported size and shrinks it by hsResizeRatio, so the still is
        // shrunk the same way.
        // The cells as One UI reports them on a 5 x 5 grid (no shrink there):
        // a 5 x 6 grid reports 235 dp and shrinks by 0.83 to the same 196 on
        // screen, and the 3 x 1 Today drew its wide layout from that 235.
        val ratio = 1f
        val one = 97.066666f; val two = 211.2f
        val c3 = 196.26666f; val c4 = 267.37778f; val c5 = 338.4889f
        val sizes = mapOf(
            WidgetKind.TODAY to (c3 to one),
            WidgetKind.TIME to (c3 to one),
            WidgetKind.DATE to (c3 to two),
            WidgetKind.UPCOMING to (c4 to two),
            WidgetKind.PAIR to (c5 to one),
            WidgetKind.PILL_DATE to (c3 to one),
            WidgetKind.PILL_TIME to (c3 to one),
            WidgetKind.PILL_PAIR to (c5 to one),
        )
        for ((kind, wh) in sizes) {
            val (w, h) = wh
            val pill = kind == WidgetKind.PILL_DATE || kind == WidgetKind.PILL_TIME || kind == WidgetKind.PILL_PAIR
            val style = if (pill) WidgetStyle.default(kind)
                else WidgetStyle.default(kind).copy(corners = Corners.ROUND, roundness = WidgetRadii.DP.indexOf(20) * 10, cornersChosen = true)
            val opts = android.os.Bundle().apply {
                putString("hsMode", "OneUI")
                putFloat("hsResizeRatio", ratio)
                putParcelableArrayList(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_SIZES, arrayListOf(android.util.SizeF(w, h)))
            }
            val rv = HomeWidgets.views(c, kind, opts, style, hour)
            // A size map applies the entry for the cell, as the launcher does
            // (the plain apply() takes the smallest one).
            val apply = android.widget.RemoteViews::class.java.getMethod(
                "apply", Context::class.java, android.view.ViewGroup::class.java,
                Class.forName("android.widget.RemoteViews\$InteractionHandler"), android.util.SizeF::class.java,
            )
            val root = (apply.invoke(rv, c, FrameLayout(c), null, android.util.SizeF(w, h)) as View).also { fillClocks(it, clock, ampm) }
            val pw = (w * d).toInt(); val ph = (h * d).toInt()
            root.measure(View.MeasureSpec.makeMeasureSpec(pw, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(ph, View.MeasureSpec.EXACTLY))
            root.layout(0, 0, pw, ph)
            val full = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888)
            root.draw(Canvas(full))
            val bmp = Bitmap.createScaledBitmap(full, (pw * ratio).toInt(), (ph * ratio).toInt(), true)
            val name = "widget_preview_${kind.name.lowercase()}.png"
            java.io.File(out, name).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    /** The launcher's corner, so the still reads like the placed widget. */
    private fun round(src: Bitmap, r: Float): Bitmap {
        val dst = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val cv = Canvas(dst)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        cv.drawRoundRect(RectF(0f, 0f, src.width.toFloat(), src.height.toFloat()), r, r, p)
        p.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        cv.drawBitmap(src, 0f, 0f, p)
        return dst
    }

    /** A TextClock is empty until attached: give it the moment the rest was drawn at. */
    private fun fillClocks(v: View, clock: String, ampm: String) {
        if (v is android.widget.TextClock) v.text = if (v.id == R.id.ampm) ampm else clock
        if (v is android.view.ViewGroup) for (i in 0 until v.childCount) fillClocks(v.getChildAt(i), clock, ampm)
    }
}
