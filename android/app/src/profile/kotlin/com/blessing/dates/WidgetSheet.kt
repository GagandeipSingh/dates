package com.blessing.dates

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.view.View
import android.widget.FrameLayout
import java.io.File
import kotlin.math.roundToInt

/**
 * Profile builds only (src/profile): every widget, at every size it can
 * take, in every Daily colour and every gradient, drawn off screen into one
 * picture (cache/sheet.png). Nothing opens on the screen.
 *
 * adb shell am broadcast -n com.blessing.dates/.WidgetSheet
 */
class WidgetSheet : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        Thread {
            try {
                draw(context)
            } finally {
                pending.finish()
            }
        }.start()
    }

    private class Cell(val label: String, val kind: WidgetKind, val w: Float, val h: Float, val style: WidgetStyle, val hour: Int)

    private fun draw(context: Context) {
        val d = context.resources.displayMetrics.density
        fun px(v: Float) = (v * d).roundToInt()
        val facts = HomeWidgets.today(context)
        val app = AppLook.read(context)

        val phases = listOf("Dawn" to 6, "Day" to 12, "Golden" to 17, "Dusk" to 19, "Night" to 22)
        val daily = WidgetStyle(Background.DAILY)
        val rows = mutableListOf<Pair<String, List<Cell>>>()
        // Today in each Daily colour, at every size it takes.
        for ((name, hour) in phases) {
            rows += "Today, Daily: $name" to listOf(
                Cell("2x1", WidgetKind.TODAY, 179f, 94f, daily, hour),
                Cell("2x2", WidgetKind.TODAY, 179f, 200f, daily, hour),
                Cell("4x1", WidgetKind.TODAY, 373f, 94f, daily, hour),
                Cell("4x2", WidgetKind.TODAY, 373f, 200f, daily, hour),
            )
        }
        // Coming up in each Daily colour.
        rows += "Coming up, Daily: dawn, day, golden" to phases.take(3).map { (n, h) ->
            Cell(n, WidgetKind.UPCOMING, 373f, 200f, daily.copy(corners = Corners.SOFT), h)
        }
        rows += "Coming up, Daily: dusk, night" to phases.drop(3).map { (n, h) ->
            Cell(n, WidgetKind.UPCOMING, 373f, 200f, daily.copy(corners = Corners.SOFT), h)
        }
        // The defaults, as a new user gets them.
        rows += "Defaults: Date (Light) and Coming up (Slate)" to listOf(
            Cell("Date 2x2", WidgetKind.DATE, 179f, 200f, WidgetStyle.default(WidgetKind.DATE), 22),
            Cell("Date 4x2", WidgetKind.DATE, 373f, 200f, WidgetStyle.default(WidgetKind.DATE), 22),
            Cell("Coming up 4x2", WidgetKind.UPCOMING, 373f, 200f, WidgetStyle.default(WidgetKind.UPCOMING), 22),
        )
        // Date on the other backgrounds.
        rows += "Date: Dark and Daily" to listOf(
            Cell("Dark 2x2", WidgetKind.DATE, 179f, 200f, WidgetStyle(Background.DARK), 22),
            Cell("Dark 4x2", WidgetKind.DATE, 373f, 200f, WidgetStyle(Background.DARK), 22),
            Cell("Daily 2x2", WidgetKind.DATE, 179f, 200f, daily, 12),
        )
        // Every gradient, on Today 2x2.
        val solids = (WidgetPalette.SOLID_START until WidgetPalette.SWATCHES.size).toList()
        for (chunk in solids.chunked(5)) {
            rows += "Gradients" to chunk.map { i ->
                Cell(WidgetPalette.SWATCH_NAMES[i], WidgetKind.TODAY, 179f, 200f, WidgetStyle(Background.COLOUR, colour = i), 12)
            }
        }
        // Every soft colour, on Today 2x2.
        for (chunk in (0 until WidgetPalette.SOLID_START).toList().chunked(5)) {
            rows += "Soft colours" to chunk.map { i ->
                Cell(WidgetPalette.SWATCH_NAMES[i], WidgetKind.TODAY, 179f, 200f, WidgetStyle(Background.COLOUR, colour = i), 12)
            }
        }

        val gap = 14f
        val pad = 24f
        val titleH = 30f
        val labelH = 20f
        val width = pad * 2 + rows.maxOf { (_, cells) -> cells.sumOf { it.w.toDouble() }.toFloat() + gap * (cells.size - 1) }
        val height = pad * 2 + rows.sumOf { (_, cells) -> (titleH + labelH + cells.maxOf { it.h } + gap).toDouble() }.toFloat()
        val bitmap = Bitmap.createBitmap(px(width), px(height), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(0xFF15171B.toInt())
        val title = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textSize = 15f * d; typeface = Typeface.DEFAULT_BOLD
        }
        val small = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFB8BCC4.toInt(); textSize = 12f * d }

        var y = pad
        for ((name, cells) in rows) {
            canvas.drawText(name, px(pad).toFloat(), px(y + 20f).toFloat(), title)
            y += titleH
            var x = pad
            for (c in cells) {
                canvas.drawText(c.label, px(x).toFloat(), px(y + 14f).toFloat(), small)
                val shape = HomeWidgets.shapeFor(c.kind, c.w, c.h)
                val rv = HomeWidgets.build(context, c.kind, shape, facts, app, c.style, c.hour)
                val parent = FrameLayout(context)
                val v = rv.apply(context, parent)
                val ws = View.MeasureSpec.makeMeasureSpec(px(c.w), View.MeasureSpec.EXACTLY)
                val hs = View.MeasureSpec.makeMeasureSpec(px(c.h), View.MeasureSpec.EXACTLY)
                v.measure(ws, hs)
                v.layout(0, 0, px(c.w), px(c.h))
                canvas.save()
                canvas.translate(px(x).toFloat(), px(y + labelH).toFloat())
                v.draw(canvas)
                canvas.restore()
                x += c.w + gap
            }
            y += labelH + cells.maxOf { it.h } + gap
        }
        File(context.cacheDir, "sheet.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
