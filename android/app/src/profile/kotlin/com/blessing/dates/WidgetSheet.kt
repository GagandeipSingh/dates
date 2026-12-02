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
 * adb shell am broadcast -n com.blessing.dates/.WidgetSheet [--ez forced true]
 * (forced: every widget at the sizes a launcher can force past its limits)
 */
class WidgetSheet : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        Thread {
            try {
                draw(context, intent.getBooleanExtra("forced", false))
            } finally {
                pending.finish()
            }
        }.start()
    }

    private class Cell(val label: String, val kind: WidgetKind, val w: Float, val h: Float, val style: WidgetStyle, val hour: Int)

    private fun draw(context: Context, forced: Boolean) {
        val d = context.resources.displayMetrics.density
        fun px(v: Float) = (v * d).roundToInt()
        val facts = HomeWidgets.today(context)
        val app = AppLook.read(context)

        val phases = listOf("Dawn" to 6, "Morning" to 8, "Day" to 12, "Afternoon" to 15, "Evening" to 17, "Sundown" to 18, "Dusk" to 19, "Night" to 22)
        val daily = WidgetStyle(Background.DAILY)
        val rows = mutableListOf<Pair<String, List<Cell>>>()
        if (forced) {
            // Sizes a launcher can force past the widget's own limits (Pixel
            // cells ~86 x 94dp each; Samsung's 1 x 1 ~70 x 74).
            val sizes = listOf(
                "1x1" to (70f to 74f), "1x2" to (70f to 200f), "1x3" to (70f to 305f),
                "3x1" to (272f to 94f), "2x3" to (179f to 305f), "3x3" to (272f to 305f),
                "4x3" to (373f to 305f), "4x4" to (373f to 410f), "5x2" to (460f to 200f),
            )
            for (kind in WidgetKind.entries) {
                val style = WidgetStyle.default(kind).let { if (kind == WidgetKind.TODAY || kind == WidgetKind.TIME) it.copy(background = Background.DAILY) else it }
                for (chunk in sizes.chunked(5)) {
                    rows += "$kind, forced" to chunk.map { (n, s) -> Cell(n, kind, s.first, s.second, style, 12) }
                }
            }
        } else {
        // The pair: Today and Time side by side, as a home screen holds them.
        for ((name, hour) in phases) {
            rows += "Pair, $name: Today and Time" to listOf(
                Cell("Today 2x1", WidgetKind.TODAY, 179f, 94f, daily, hour),
                Cell("Time 2x1", WidgetKind.TIME, 179f, 94f, daily, hour),
                Cell("Today 2x2", WidgetKind.TODAY, 179f, 200f, daily, hour),
                Cell("Time 2x2", WidgetKind.TIME, 179f, 200f, daily, hour),
            )
        }
        // Today in each Daily colour, at every size it takes.
        for ((name, hour) in phases) {
            rows += "Today, Daily: $name" to listOf(
                Cell("2x1", WidgetKind.TODAY, 179f, 94f, daily, hour),
                Cell("2x2", WidgetKind.TODAY, 179f, 200f, daily, hour),
                Cell("4x1", WidgetKind.TODAY, 373f, 94f, daily, hour),
                Cell("4x2", WidgetKind.TODAY, 373f, 200f, daily, hour),
            )
        }
        // Time at every size, by day and by night.
        for ((name, hour) in listOf("Day" to 12, "Night" to 22)) {
            rows += "Time, Daily: $name" to listOf(
                Cell("2x1", WidgetKind.TIME, 179f, 94f, daily, hour),
                Cell("2x2", WidgetKind.TIME, 179f, 200f, daily, hour),
                Cell("4x1", WidgetKind.TIME, 373f, 94f, daily, hour),
                Cell("4x2", WidgetKind.TIME, 373f, 200f, daily, hour),
            )
        }
        // Samsung-sized 2x2 cells (the compact layouts).
        rows += "Samsung 2x2: Today, Time, Date" to listOf(
            Cell("Today", WidgetKind.TODAY, 150f, 140f, daily, 12),
            Cell("Time", WidgetKind.TIME, 150f, 140f, daily, 12),
            Cell("Date", WidgetKind.DATE, 150f, 140f, WidgetStyle.default(WidgetKind.DATE), 12),
        )
        // Text size: Large and Larger.
        for (t in listOf(90, 120, 130)) {
            val s = daily.copy(textScale = t)
            rows += "Text size: $t%" to listOf(
                Cell("Today 2x1", WidgetKind.TODAY, 179f, 94f, s, 12),
                Cell("Time 2x2", WidgetKind.TIME, 179f, 200f, s, 12),
                Cell("Date 2x2", WidgetKind.DATE, 179f, 200f, WidgetStyle.default(WidgetKind.DATE).copy(textScale = t), 12),
                Cell("Coming up 4x2", WidgetKind.UPCOMING, 373f, 200f, WidgetStyle.default(WidgetKind.UPCOMING).copy(textScale = t), 12),
            )
        }
        // Roundness, square to fully round.
        for (wide in listOf(false, true)) {
            rows += "Roundness 0%, 30%, 60%, 100%" to listOf(0, 30, 60, 100).map { r ->
                val st = daily.copy(corners = Corners.ROUND, roundness = r, cornersChosen = true)
                if (wide) Cell("$r%", WidgetKind.TIME, 179f, 94f, st, 12) else Cell("$r%", WidgetKind.TODAY, 179f, 200f, st, 12)
            }
        }
        // Coming up in each Daily colour.
        rows += "Coming up, Daily: dawn, morning, day" to phases.take(3).map { (n, h) ->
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
                // A TextClock fills itself only once on a window: write the time in.
                fun clocks(x: View) {
                    if (x is android.widget.TextClock) {
                        val f = if (android.text.format.DateFormat.is24HourFormat(context)) x.format24Hour else x.format12Hour
                        x.text = android.text.format.DateFormat.format(f ?: "h:mm", java.util.Calendar.getInstance().apply { set(java.util.Calendar.HOUR_OF_DAY, 21); set(java.util.Calendar.MINUTE, 41) })
                    }
                    if (x is android.view.ViewGroup) for (i in 0 until x.childCount) clocks(x.getChildAt(i))
                }
                clocks(v)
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
