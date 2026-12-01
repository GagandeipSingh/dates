package com.blessing.dates

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import java.util.Calendar
import kotlin.math.roundToInt

/**
 * The app's three home-screen widgets, each a One UI design of its own, as
 * Samsung's apps offer several (Weather: Dynamic, plain, Forecast):
 *
 *  - Today (TodayWidget): the Daily colour, the date large and light.
 *  - Date (DateWidget): plain and centred, ring beside the date.
 *  - Coming up (UpcomingWidget): today, then four countdowns in a row.
 *
 * Each widget's look (background, corners, transparency, dark mode) is One
 * UI's per-widget options, set in TodayWidgetSettings; the app's colour and
 * week rule are re-read on every draw, so a change in the app reaches the
 * widgets at once (DatesActivity listens for it).
 *
 * Kept current by the app's midnight alarm (DateIcon), which also runs on a
 * reboot, an app update and a clock or time-zone change: DateIconReceiver
 * redraws every widget first. Drawing reads only preferences and does
 * whole-date arithmetic, so it is safe on a broadcast's main thread.
 *
 * Nothing here needs a permission or the network.
 */
abstract class DatesWidget(private val kind: WidgetKind) : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) HomeWidgets.draw(context, manager, id, kind)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        manager: AppWidgetManager,
        id: Int,
        newOptions: Bundle,
    ) {
        // Resized: Android 11 and older pick the layout from the size here.
        HomeWidgets.draw(context, manager, id, kind)
    }

    /** The first widget placed: make sure the midnight alarm is booked. */
    override fun onEnabled(context: Context) {
        DateIcon.update(context, switchIcon = false)
    }

    /** The last widget of this kind removed: the alarm may stop if nothing needs it. */
    override fun onDisabled(context: Context) {
        DateIcon.update(context, switchIcon = false)
    }

    override fun onDeleted(context: Context, ids: IntArray) {
        WidgetStyle.delete(context, ids)
    }

    /** Restored from a backup on a new phone: the ids change, the look moves. */
    override fun onRestored(context: Context, oldIds: IntArray, newIds: IntArray) {
        WidgetStyle.move(context, oldIds, newIds, kind)
    }
}

/** "Today": One UI's dynamic widget. */
class TodayWidget : DatesWidget(WidgetKind.TODAY)

/** "Date": One UI's plain widget. */
class DateWidget : DatesWidget(WidgetKind.DATE)

/** "Coming up": One UI's forecast widget. */
class UpcomingWidget : DatesWidget(WidgetKind.UPCOMING)

object HomeWidgets {
    private const val TAG = "HomeWidgets"
    private const val PREVIEW_PREFS = "today_widget_preview"

    /** Below this width (dp) only the 1 x 1 layout fits. */
    const val ROW_MIN_W = 110f

    /** From this width the week and the ring fit beside a row, and a two-row widget lays out side by side. */
    const val WIDE_MIN_W = 230f

    /** From this height a widget is two rows (Samsung's smaller 2 x 2 cells and up). */
    const val TALL_MIN_H = 110f

    /**
     * From this width a two-row widget lays out side by side (Today's date
     * beside its cards, Date's beside the week or month). A 3 x 2 cell is
     * narrower: it takes the square layout, which it fits with room.
     */
    const val DATE_WIDE_MIN_W = 300f

    /** From this width the month grid's numbers stand apart. */
    const val GRID_MIN_W = 140f

    /** From this height a square widget also has room for the week. */
    const val SQUARE_MIN_H = 175f

    /** From this height a wide Date fits the big date over this week. */
    const val WEEK_WIDE_MIN_H = 140f

    /** From this height a square Date fits the whole month with room to read; below it, the week. */
    const val MONTH_MIN_H = 280f

    /** From this height a wide Date fits the big date beside the whole month. */
    const val MONTH_WIDE_MIN_H = 180f

    /** From this height a wide widget fits its ring above the week. */
    const val WIDE_MIN_H = 120f

    /** "Coming up" is never narrower than this (upcoming_widget.xml), so only its height picks the compact layout. */
    const val UPCOMING_MIN_W = 230f

    /** From this height "Coming up" has room for its header over the cards. */
    const val UPCOMING_HEADER_H = 150f

    fun providerClass(kind: WidgetKind): Class<out DatesWidget> = when (kind) {
        WidgetKind.TODAY -> TodayWidget::class.java
        WidgetKind.DATE -> DateWidget::class.java
        WidgetKind.UPCOMING -> UpcomingWidget::class.java
    }

    fun kindOf(className: String): WidgetKind? =
        WidgetKind.entries.firstOrNull { providerClass(it).name == className }

    /** The layouts a widget can take, and the size (dp) each needs. */
    enum class Shape(val width: Float, val height: Float, val layout: Int) {
        TINY(0f, 0f, R.layout.widget_tiny),
        ROW(ROW_MIN_W, 0f, R.layout.widget_row),
        ROW_WIDE(WIDE_MIN_W, 0f, R.layout.widget_row),
        TODAY_S(ROW_MIN_W, TALL_MIN_H, R.layout.widget_today),
        TODAY(ROW_MIN_W, SQUARE_MIN_H, R.layout.widget_today),
        TODAY_WIDE(DATE_WIDE_MIN_W, WIDE_MIN_H, R.layout.widget_today_wide),
        /** A square too narrow for the month: a calendar page, the weekday over the date. */
        PAGE(0f, TALL_MIN_H, R.layout.widget_tiny),
        /** The date over this week: the month would crowd a cell this size. */
        WEEK(GRID_MIN_W, TALL_MIN_H, R.layout.widget_week),
        WEEK_WIDE(DATE_WIDE_MIN_W, WEEK_WIDE_MIN_H, R.layout.widget_week_wide),
        DATE(GRID_MIN_W, MONTH_MIN_H, R.layout.widget_date),
        DATE_WIDE(DATE_WIDE_MIN_W, MONTH_WIDE_MIN_H, R.layout.widget_date_wide),
        UPCOMING_S(0f, 0f, R.layout.widget_upcoming),
        UPCOMING(UPCOMING_MIN_W, UPCOMING_HEADER_H, R.layout.widget_upcoming),
    }

    /** The shapes each widget moves through as it is resized, smallest first. */
    fun shapes(kind: WidgetKind): List<Shape> = when (kind) {
        WidgetKind.TODAY -> listOf(Shape.TINY, Shape.ROW, Shape.ROW_WIDE, Shape.TODAY_S, Shape.TODAY, Shape.TODAY_WIDE)
        WidgetKind.DATE -> listOf(Shape.TINY, Shape.ROW, Shape.ROW_WIDE, Shape.PAGE, Shape.WEEK, Shape.WEEK_WIDE, Shape.DATE, Shape.DATE_WIDE)
        // Its own minimum size (upcoming_widget.xml) keeps it two rows.
        WidgetKind.UPCOMING -> listOf(Shape.UPCOMING_S, Shape.UPCOMING)
    }

    /**
     * The layout for a widget of [w] x [h] dp, chosen as Android 12+ chooses
     * from the size map (RemoteViews' best fit): of the layouts that fit, the
     * one whose size is nearest; the smallest when none fits. Done by hand
     * for Android 11 and older, and by the settings preview.
     */
    fun shapeFor(kind: WidgetKind, w: Float, h: Float): Shape {
        val all = shapes(kind)
        return all.filter { w >= it.width && h >= it.height }
            .minByOrNull { (w - it.width) * (w - it.width) + (h - it.height) * (h - it.height) }
            ?: all.first()
    }

    /** Redraws every widget of every kind. Never throws. */
    fun refreshAll(context: Context) {
        val manager = try {
            AppWidgetManager.getInstance(context)
        } catch (e: Exception) {
            null
        } ?: return
        for (kind in WidgetKind.entries) {
            try {
                for (id in manager.getAppWidgetIds(ComponentName(context, providerClass(kind)))) {
                    draw(context, manager, id, kind)
                }
            } catch (e: Exception) {
                // A widget is never worth a crash; the next refresh retries.
                Log.w(TAG, "widget refresh failed", e)
            }
        }
        bookSky(context)
    }

    /** The sky alarm's action: redraw the widgets as the Daily colour's sky changes. */
    const val ACTION_SKY = "com.blessing.dates.SKY"

    /**
     * Books a redraw at the sky's next change while any widget is placed
     * (inexact: no grant asked, and a few minutes late is fine); cancels it
     * when none is. Every redraw re-books, so the chain carries itself.
     */
    private fun bookSky(context: Context) {
        try {
            val am = context.getSystemService(android.app.AlarmManager::class.java) ?: return
            val pi = android.app.PendingIntent.getBroadcast(
                context,
                SKY_CODE,
                android.content.Intent(context, DateIconReceiver::class.java).setAction(ACTION_SKY),
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE,
            )
            if (placed(context)) {
                val at = Sky.nextChange(System.currentTimeMillis(), java.util.TimeZone.getDefault())
                am.setAndAllowWhileIdle(android.app.AlarmManager.RTC, at, pi)
            } else {
                am.cancel(pi)
            }
        } catch (e: Exception) {
            Log.w(TAG, "sky alarm failed", e)
        }
    }

    private const val SKY_CODE = 7

    /** Whether any of the app's widgets is on a home screen. */
    fun placed(context: Context): Boolean = try {
        val manager = AppWidgetManager.getInstance(context)
        manager != null && WidgetKind.entries.any {
            manager.getAppWidgetIds(ComponentName(context, providerClass(it))).isNotEmpty()
        }
    } catch (e: Exception) {
        false
    }

    fun draw(context: Context, manager: AppWidgetManager, id: Int, kind: WidgetKind) {
        try {
            manager.updateAppWidget(id, views(context, kind, manager.getAppWidgetOptions(id), WidgetStyle.load(context, id, kind)))
        } catch (e: Exception) {
            Log.w(TAG, "widget $id draw failed", e)
        }
    }

    /**
     * The widget's views. Android 12+ gets every layout at once and shows
     * the largest that fits, so a resize needs no redraw and the launcher
     * never shows a stretched one; 11 and older get the one that fits the
     * size the launcher reported.
     */
    fun views(
        context: Context,
        kind: WidgetKind,
        options: Bundle?,
        style: WidgetStyle,
        hour: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
        insetPx: Int = 0,
    ): RemoteViews {
        val facts = today(context)
        val app = AppLook.read(context)
        fun made(shape: Shape) = build(context, kind, shape, facts, app, style, hour).also {
            if (insetPx > 0) it.setViewPadding(android.R.id.background, insetPx, insetPx, insetPx, insetPx)
        }
        val shapes = shapes(kind)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && shapes.size > 1) {
            return RemoteViews(
                shapes.associate { shape ->
                    SizeF(shape.width.coerceAtLeast(40f), shape.height.coerceAtLeast(40f)) to made(shape)
                },
            )
        }
        val w = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0) ?: 0
        val h = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0) ?: 0
        // No size reported yet (some launchers on the first draw): the size
        // the widget is added at, its largest shape.
        val shape = if (w <= 0 || h <= 0) shapes.last() else shapeFor(kind, w.toFloat(), h.toFloat())
        return made(shape)
    }

    /** Today, by the phone's clock and zone, with the app's week rule. */
    fun today(context: Context): TodayFacts {
        val c = Calendar.getInstance()
        return TodayFacts(
            c.get(Calendar.YEAR),
            c.get(Calendar.MONTH) + 1,
            c.get(Calendar.DAY_OF_MONTH),
            AppLook.read(context).mondayFirst,
        )
    }

    /** The bar's fill bitmap in pixels: a 6dp pill about 150dp long at ~2.7x. */
    private const val BAR_W = 400
    private const val BAR_H = 16

    private val barCache = object : LinkedHashMap<Int, Bitmap>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, Bitmap>?) = size > 4
    }

    /**
     * A progress bar's fill: a white pill from the left to [fraction] of the
     * width, never shorter than its own height (so 1% is still a dot). The
     * view stretches it to the bar (fitXY) and its tint colours it, so the
     * wallpaper palette and dark mode still apply.
     *
     * Drawn rather than a level-driven drawable: a level does not survive
     * every RemoteViews path (on Android 17 a ring driven by setImageLevel
     * drew full on the home screen and empty in the picker). The last few
     * fills are kept and shared, so the size map's layouts carry each once.
     */
    @Synchronized
    fun barFill(fraction: Float): Bitmap {
        val key = (fraction.coerceIn(0f, 1f) * 1000).roundToInt()
        barCache[key]?.let { return it }
        val bmp = Bitmap.createBitmap(BAR_W, BAR_H, Bitmap.Config.ARGB_8888)
        if (key > 0) {
            val end = (BAR_W * key / 1000f).coerceAtLeast(BAR_H.toFloat())
            val pen = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
            Canvas(bmp).drawRoundRect(0f, 0f, end, BAR_H.toFloat(), BAR_H / 2f, BAR_H / 2f, pen)
        }
        barCache[key] = bmp
        return bmp
    }

    private fun phoneDark(context: Context): Boolean =
        (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

    /** The wide layouts, which take Soft corners unless the user chose others. */
    fun isWide(shape: Shape): Boolean = shape in WIDE_SHAPES

    private val WIDE_SHAPES = setOf(Shape.ROW_WIDE, Shape.TODAY_WIDE, Shape.WEEK_WIDE, Shape.DATE_WIDE, Shape.UPCOMING_S, Shape.UPCOMING)

    fun build(
        context: Context,
        kind: WidgetKind,
        shape: Shape,
        f: TodayFacts,
        app: AppLook,
        saved: WidgetStyle,
        hour: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
    ): RemoteViews {
        val style = saved.copy(corners = saved.cornersFor(isWide(shape)))
        val rv = RemoteViews(context.packageName, shape.layout)
        val look = Look.of(style, app, f, hour)
        val nowDark = style.dark(phoneDark(context))
        val s = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

        // A colour that follows the phone's dark mode is resolved by the
        // launcher as it draws (Android 12+), so the widget turns with the
        // phone even when this app is not running; the wallpaper palette is
        // resolved there too. Android 11 and older take today's mode, and
        // every redraw (midnight, the app opened, a setting changed) brings
        // it back in step.
        fun clearTint(view: Int) {
            // A transparent SRC_ATOP filter draws nothing; a null tint list is none.
            rv.setInt(view, "setColorFilter", 0)
            rv.setInt(view, "setImageAlpha", 255)
            if (s) rv.setColorStateList(view, "setImageTintList", null as ColorStateList?)
        }

        fun paint(view: Int, paint: Paint, image: Boolean) {
            // A saved change is applied by the launcher onto the views it
            // already holds, not onto fresh ones: a tint, filter or alpha a
            // past style left on an image would stay. Every image starts clean.
            if (image) clearTint(view)
            when (paint) {
                is Paint.Fixed -> {
                    val both = look.follows && s && paint.light != paint.dark
                    if (image) {
                        // setColorFilter is SRC_ATOP: it keeps the shape's own
                        // alpha and drops the colour's, so a faint colour drew
                        // solid. The colour goes in opaque and its alpha onto
                        // the image (by night mode too: setColorInt passes any
                        // int to the method).
                        fun opaque(c: Int) = c or 0xFF000000.toInt()
                        val (la, da) = paint.light ushr 24 to (paint.dark ushr 24)
                        if (both) {
                            rv.setColorInt(view, "setColorFilter", opaque(paint.light), opaque(paint.dark))
                            if (la != 255 || da != 255) rv.setColorInt(view, "setImageAlpha", la, da)
                        } else {
                            val c = if (nowDark) paint.dark else paint.light
                            rv.setInt(view, "setColorFilter", opaque(c))
                            if (c ushr 24 != 255) rv.setInt(view, "setImageAlpha", c ushr 24)
                        }
                    } else if (both) {
                        rv.setColorInt(view, "setTextColor", paint.light, paint.dark)
                    } else {
                        rv.setInt(view, "setTextColor", if (nowDark) paint.dark else paint.light)
                    }
                }
                is Paint.Res -> if (s) {
                    rv.setColorStateList(view, if (image) "setImageTintList" else "setTextColor", paint.res)
                }
            }
        }

        fun text(view: Int, value: String, p: Paint) {
            rv.setTextViewText(view, value)
            paint(view, p, image = false)
        }

        // The background: a shape in the style's colour, or the Daily
        // gradient as drawn. The root's outline follows the corner, so
        // Android 12+ clips and animates to the same shape.
        rv.setImageViewResource(R.id.bg, look.bgDrawable)
        // The Daily gradient is drawn as is: no tint from a past colour.
        look.bg?.let { paint(R.id.bg, it, image = true) } ?: clearTint(R.id.bg)
        rv.setInt(R.id.bg, "setImageAlpha", style.backgroundAlpha)
        rv.setInt(android.R.id.background, "setBackgroundResource", Look.outlineDrawable(style.corners))

        /** A progress bar: its track, its fill to [fraction], and the percentage beside the title. */
        fun ring(track: Int, fill: Int, label: Int, fraction: Double, percent: Int) {
            paint(track, look.track, image = true)
            rv.setImageViewBitmap(fill, barFill(fraction.toFloat()))
            paint(fill, look.accent, image = true)
            text(label, "$percent%", look.sub)
        }

        fun yearRing() = ring(R.id.ring_track, R.id.ring_fill, R.id.ring_text, f.yearProgress, f.yearPercent)

        fun card(view: Int) = paint(view, look.card, image = true)

        // A view's background tinted (Android 12+; older ones keep the
        // drawable's own accent).
        fun tintBackground(view: Int, p: Paint) {
            if (!s) return
            when (p) {
                is Paint.Fixed ->
                    if (look.follows && p.light != p.dark) {
                        rv.setColorStateList(
                            view, "setBackgroundTintList",
                            ColorStateList.valueOf(p.light), ColorStateList.valueOf(p.dark),
                        )
                    } else {
                        rv.setColorStateList(
                            view, "setBackgroundTintList",
                            ColorStateList.valueOf(if (nowDark) p.dark else p.light),
                        )
                    }
                is Paint.Res -> rv.setColorStateList(view, "setBackgroundTintList", p.res)
            }
        }

        // The month, as a calendar widget draws it: the weekday initials, then
        // the weeks (five or six), today circled in the accent.
        fun month() {
            val first = TodayFacts.weekdayOf(TodayFacts.epochDay(f.year, f.month, 1))
            val offset = if (app.mondayFirst) first - 1 else first % 7
            val days = TodayFacts.daysInMonth(f.year, f.month)
            val heads = if (app.mondayFirst) "MTWTFSS" else "SMTWTFS"
            for (i in 0 until 7) text(WidgetIds.HEADS[i], heads[i].toString(), look.sub)
            val weeks = (offset + days + 6) / 7
            for (r in 0 until 6) {
                rv.setViewVisibility(WidgetIds.ROWS[r], if (r < weeks) View.VISIBLE else View.GONE)
            }
            for (i in 0 until 42) {
                val cell = WidgetIds.CELLS[i]
                val d = i - offset + 1
                val today = d == f.day
                rv.setTextViewText(cell, if (d in 1..days) "$d" else "")
                paint(cell, if (today) look.onAccent else look.ink, image = false)
                rv.setInt(cell, "setBackgroundResource", if (today) R.drawable.cal_today else 0)
                if (today) tintBackground(cell, look.accent)
            }
        }

        // This week, as One UI's calendar draws it under a small date: the
        // initials, the seven days (the next or last month's dimmed), today
        // circled in the accent.
        fun weekStrip() {
            val wd = TodayFacts.weekdayOf(TodayFacts.epochDay(f.year, f.month, f.day))
            val idx = if (app.mondayFirst) wd - 1 else wd % 7
            val heads = if (app.mondayFirst) "MTWTFSS" else "SMTWTFS"
            val days = TodayFacts.daysInMonth(f.year, f.month)
            val before = if (f.month == 1) TodayFacts.daysInMonth(f.year - 1, 12) else TodayFacts.daysInMonth(f.year, f.month - 1)
            for (i in 0 until 7) {
                text(WidgetIds.WEEK_HEADS[i], heads[i].toString(), look.sub)
                val d = f.day - idx + i
                val shown = when {
                    d < 1 -> d + before
                    d > days -> d - days
                    else -> d
                }
                val cell = WidgetIds.WEEK_DAYS[i]
                val today = i == idx
                rv.setTextViewText(cell, "$shown")
                paint(cell, if (today) look.onAccent else if (d in 1..days) look.ink else look.sub, image = false)
                rv.setInt(cell, "setBackgroundResource", if (today) R.drawable.cal_today else 0)
                if (today) tintBackground(cell, look.accent)
            }
        }

        /** "Sat, 5 Dec": today plus [days]. */
        fun dateIn(days: Int): String {
            val c = Calendar.getInstance()
            c.clear()
            c.set(f.year, f.month - 1, f.day)
            c.add(Calendar.DAY_OF_YEAR, days)
            return java.text.SimpleDateFormat("EEE, d MMM", java.util.Locale.US).format(c.time)
        }

        fun art() {
            if (look.art != 0) {
                rv.setViewVisibility(R.id.art, View.VISIBLE)
                rv.setImageViewResource(R.id.art, look.art)
                rv.setInt(R.id.art, "setColorFilter", 0xFFFFFFFF.toInt())
                rv.setInt(R.id.art, "setImageAlpha", ART_ALPHA)
            } else {
                rv.setViewVisibility(R.id.art, View.GONE)
            }
        }

        val week = "Week ${f.week}"
        val monthDays = TodayFacts.daysInMonth(f.year, f.month)
        fun left(n: Int) = if (n == 1) "1 day left" else "${TodayFacts.n(n)} days left"
        when (shape) {
            Shape.TINY, Shape.PAGE -> {
                text(R.id.weekday, f.weekdayShort.uppercase(), look.accentText)
                text(R.id.day, "${f.day}", look.ink)
            }
            Shape.ROW, Shape.ROW_WIDE -> {
                text(R.id.weekday, f.weekdayName.uppercase(), look.accentText)
                text(R.id.day, f.dayMonth, look.ink)
                val wide = shape == Shape.ROW_WIDE
                rv.setViewVisibility(R.id.side_box, if (wide) View.VISIBLE else View.GONE)
                if (wide) {
                    card(R.id.card0)
                    // Today shows the year ring; Date stays plain, its week.
                    val withRing = kind == WidgetKind.TODAY
                    rv.setViewVisibility(R.id.ring_box, if (withRing) View.VISIBLE else View.GONE)
                    rv.setViewVisibility(R.id.ring_text, if (withRing) View.VISIBLE else View.GONE)
                    if (withRing) {
                        yearRing()
                        text(R.id.week, "${f.year}", look.ink)
                        text(R.id.info, left(f.daysLeftInYear), look.sub)
                    } else {
                        text(R.id.week, week, look.ink)
                        text(R.id.info, "Day ${f.dayOfYear}", look.sub)
                    }
                }
            }
            Shape.TODAY_S, Shape.TODAY -> {
                // A Samsung-sized cell folds the month into the top line.
                val compact = shape == Shape.TODAY_S
                text(
                    R.id.weekday,
                    (if (compact) "${f.weekdayShort} · ${f.monthShort}" else f.weekdayName).uppercase(),
                    look.accentText,
                )
                text(R.id.day, "${f.day}", look.ink)
                rv.setViewVisibility(R.id.month, if (compact) View.GONE else View.VISIBLE)
                text(R.id.month, f.monthName, look.ink)
                card(R.id.card0)
                yearRing()
                text(R.id.ring_title, "${f.year}", look.ink)
                text(R.id.ring_sub, left(f.daysLeftInYear), look.sub)
                art()
            }
            Shape.TODAY_WIDE -> {
                text(R.id.weekday, f.weekdayName.uppercase(), look.accentText)
                text(R.id.day, "${f.day}", look.ink)
                text(R.id.month, "${f.monthName} ${f.year}", look.ink)
                card(R.id.card0)
                card(R.id.card1)
                yearRing()
                text(R.id.ring_title, "${f.year}", look.ink)
                text(R.id.ring_sub, left(f.daysLeftInYear), look.sub)
                ring(
                    R.id.ring2_track, R.id.ring2_fill, R.id.ring2_text,
                    f.day.toDouble() / monthDays, Math.round(f.day * 100.0 / monthDays).toInt(),
                )
                text(R.id.ring2_title, f.monthName, look.ink)
                text(R.id.ring2_sub, left(monthDays - f.day), look.sub)
                art()
            }
            Shape.WEEK, Shape.WEEK_WIDE -> {
                text(R.id.weekday, f.weekdayName.uppercase(), look.accentText)
                text(R.id.day, "${f.day}", look.ink)
                if (shape == Shape.WEEK) {
                    text(R.id.info, f.monthName, look.ink)
                } else {
                    text(R.id.info, "${f.monthName} ${f.year}", look.ink)
                    text(R.id.week, "$week · Day ${f.dayOfYear}", look.sub)
                }
                weekStrip()
            }
            Shape.DATE -> {
                text(R.id.month, f.monthName.uppercase(), look.accentText)
                month()
            }
            Shape.DATE_WIDE -> {
                text(R.id.weekday, f.weekdayName.uppercase(), look.accentText)
                text(R.id.day, "${f.day}", look.ink)
                text(R.id.info, "${f.monthName} ${f.year}", look.ink)
                text(R.id.week, "$week  ·  Day ${f.dayOfYear}", look.sub)
                month()
            }
            Shape.UPCOMING_S, Shape.UPCOMING -> {
                // The nearest date large, the other three as a list, soonest
                // first (ties keep the Today tab's order).
                rv.setViewVisibility(R.id.header, if (shape == Shape.UPCOMING) View.VISIBLE else View.GONE)
                text(R.id.title, "COMING UP", look.accentText)
                card(R.id.card0)
                val rows = f.comingUp
                val order = rows.indices.sortedBy { rows[it].days }
                val tiles = intArrayOf(R.id.up0_tile, R.id.up1_tile, R.id.up2_tile, R.id.up3_tile)
                val icons = intArrayOf(R.id.up0_icon, R.id.up1_icon, R.id.up2_icon, R.id.up3_icon)
                val counts = intArrayOf(R.id.up0_count, R.id.up1_count, R.id.up2_count, R.id.up3_count)
                val labels = intArrayOf(R.id.up0_label, R.id.up1_label, R.id.up2_label, R.id.up3_label)
                for ((slot, item) in order.withIndex()) {
                    val row = rows[item]
                    val own = Look.ICON_COLOURS[item]
                    rv.setImageViewResource(icons[slot], Look.ICONS[item])
                    // The icon in its own colour on a faint tile of it, as the
                    // Today tab draws it; on the Daily colour, white on white.
                    paint(icons[slot], look.icons ?: Paint.Fixed(own), image = true)
                    paint(
                        tiles[slot],
                        if (look.icons != null) {
                            Paint.Fixed(0x33FFFFFF)
                        } else {
                            Paint.Fixed(WidgetPalette.withAlpha(own, 0.15), WidgetPalette.withAlpha(own, 0.24))
                        },
                        image = true,
                    )
                    if (slot == 0) {
                        // "4 days": the number large, its unit a third of it, on one line.
                        val big = if (row.days == 0) "Today" else TodayFacts.n(row.days)
                        val unit = when (row.days) {
                            0 -> ""
                            1 -> " day"
                            else -> " days"
                        }
                        val count = android.text.SpannableString(big + unit)
                        if (unit.isNotEmpty()) {
                            count.setSpan(
                                android.text.style.RelativeSizeSpan(0.36f),
                                big.length, count.length,
                                android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE,
                            )
                        }
                        rv.setTextViewText(counts[0], count)
                        paint(counts[0], look.ink, image = false)
                        text(labels[0], "${row.label} · ${dateIn(row.days)}", look.sub)
                    } else {
                        text(labels[slot], row.label, look.ink)
                        text(counts[slot], row.count, if (row.days == 0) look.accentText else look.sub)
                    }
                }
            }
        }

        rv.setContentDescription(android.R.id.background, spoken(kind, f))
        rv.setOnClickPendingIntent(android.R.id.background, openApp(context))
        return rv
    }

    /** How faint the Daily colour's corner glyph is (0..255). */
    private const val ART_ALPHA = 46

    /** What TalkBack reads for a whole widget. */
    fun spoken(kind: WidgetKind, f: TodayFacts): String = when (kind) {
        WidgetKind.UPCOMING -> f.spoken + " " +
            f.comingUp.joinToString(". ") { "${it.label}: ${it.count}" } + "."
        else -> f.spoken
    }

    /**
     * A tap opens the app the way its icon does: through DateEntryActivity,
     * which keeps the app's task (and its place in Recents) whatever the
     * daily icon is doing, and only brings an open app forward.
     */
    private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        0,
        Intent(context, DateEntryActivity::class.java)
            .setAction(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /**
     * A widget as a new one looks (its default look, its main size): what
     * the picker and the "add to home screen" sheet show.
     */
    fun samplePreview(context: Context, kind: WidgetKind): RemoteViews =
        // Every layout, as the home screen gets them: the picker draws the
        // one for its preview's size, the one that lands when placed.
        // The Daily colour at night (graphite), so the list always shows the
        // same calm set whatever the hour; on the home screen it follows the sky.
        // A widget whose own corners differ from the phone's is drawn a little
        // inside the preview: Pixel's list cuts every preview to its own
        // rounding at the edge, and the inset keeps that cut off the card, so
        // Coming up's Soft corners show in the list as on the home screen.
        views(
            context, kind, null, WidgetStyle.default(kind), hour = PREVIEW_HOUR,
            insetPx = if (kind.defaultCorners != Corners.DEFAULT) (PREVIEW_INSET_DP * context.resources.displayMetrics.density).toInt() else 0,
        )

    /** How far inside the list's preview a widget with its own corners is drawn (dp). */
    const val PREVIEW_INSET_DP = 7f

    /** The hour the widget list's previews are drawn at: night, graphite. */
    const val PREVIEW_HOUR = 22

    /**
     * Android 15's widget picker shows a live preview an app sets: today's
     * real date in each widget's default look, rather than a layout's
     * sample text. Android limits how often an app may set it, so it is set
     * at most once a day (the date is all that changes), and a refusal
     * changes nothing: the picker keeps the layout's own preview.
     */
    fun publishPreview(context: Context) {
        if (Build.VERSION.SDK_INT < 35) return
        try {
            val f = today(context)
            // Also keyed to the install: an update changes how the widgets
            // look, and a preview published earlier the same day by the old
            // build would otherwise stay in the picker until midnight.
            val installed = context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
            val stamp = "${f.year}-${f.month}-${f.day}/$installed"
            val prefs = context.getSharedPreferences(PREVIEW_PREFS, Context.MODE_PRIVATE)
            if (prefs.getString("day", null) == stamp) return
            val manager = AppWidgetManager.getInstance(context) ?: return
            var all = true
            for (kind in WidgetKind.entries) {
                val set = manager.setWidgetPreview(
                    ComponentName(context, providerClass(kind)),
                    AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN,
                    samplePreview(context, kind),
                )
                if (!set) all = false
            }
            if (all) prefs.edit().putString("day", stamp).apply()
        } catch (e: Exception) {
            Log.w(TAG, "widget preview not set", e)
        }
    }
}
