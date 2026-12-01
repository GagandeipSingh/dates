package com.blessing.dates

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.roundToInt

/**
 * Profile builds only (src/profile): every widget at every common launcher
 * cell size, drawn by the same HomeWidgets.build the home screen gets, so
 * a layout can be checked at all sizes in a few screenshots.
 *
 * adb shell am start -n com.blessing.dates/.WidgetGallery
 *     [--es kind TODAY|DATE|UPCOMING] [--es bg DAILY|WALLPAPER|LIGHT|DARK|COLOUR]
 *     [--es corners DEFAULT|ROUND|SOFT|SQUARE] [--ei colour 0..9]
 */
class WidgetGallery : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val d = resources.displayMetrics.density
        fun px(v: Float) = (v * d).roundToInt()
        val only = intent.getStringExtra("kind")
        val bg = intent.getStringExtra("bg")
        val corners = intent.getStringExtra("corners")
        val colour = intent.getIntExtra("colour", 0)
        // The Daily sky at a given hour (-1: now).
        val hour = intent.getIntExtra("hour", -1).takeIf { it in 0..23 }
            ?: java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)

        // Pixel launcher cells (4 x 5, 420 dpi), then Samsung One UI's
        // narrower 4 x 5 and 5 x 6 grids.
        val sizes = listOf(
            "1x1" to (86f to 94f), "2x1" to (179f to 94f), "3x1" to (272f to 94f),
            "4x1" to (373f to 94f), "2x2" to (179f to 200f), "3x2" to (272f to 200f),
            "4x2" to (373f to 200f), "2x3" to (179f to 305f), "4x3" to (373f to 305f),
            "S 1x1" to (70f to 74f), "S 2x2" to (156f to 160f), "S 4x2" to (330f to 160f),
            "S5 2x2" to (126f to 130f), "S5 4x1" to (265f to 62f),
        )

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(12f), px(36f), px(12f), px(24f))
            setBackgroundColor(0xFF2B3442.toInt())
        }
        val facts = HomeWidgets.today(this)
        val app = AppLook.read(this)
        for (kind in WidgetKind.entries) {
            if (only != null && kind.name != only) continue
            var style = WidgetStyle.default(kind)
            if (bg != null) style = style.copy(background = Background.valueOf(bg), colour = colour)
            if (corners != null) style = style.copy(corners = Corners.valueOf(corners), cornersChosen = true)
            for ((label, size) in sizes) {
                val (w, h) = size
                // Only the sizes a widget can take: two rows at most for all
                // (maxResizeHeight 150: two rows), and Coming up four columns wide (280).
                if (h > 210f) continue
                if (kind == WidgetKind.UPCOMING && (w < 280f || h < 110f)) continue
                val shape = HomeWidgets.shapeFor(kind, w, h)
                column.addView(
                    TextView(this).apply {
                        text = "$kind  $label  ${w.toInt()}x${h.toInt()}dp  $shape"
                        setTextColor(Color.WHITE)
                        textSize = 11f
                    },
                )
                val frame = FrameLayout(this)
                column.addView(
                    frame,
                    LinearLayout.LayoutParams(px(w), px(h)).apply { bottomMargin = px(12f) },
                )
                val views = HomeWidgets.build(this, kind, shape, facts, app, style, hour)
                frame.addView(
                    views.apply(this, frame),
                    FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
                )
            }
        }
        setContentView(ScrollView(this).apply { addView(column) })
    }
}
