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
 *  - Time (TimeWidget): the time as large as fits, the date beside it.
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
        // A launcher (ColorOS seen) draws a just-placed widget before it
        // knows the widget's size, so it picks the wrong layout until a
        // resize. Draw again once it has laid the widget out.
        val pending = goAsync()
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        for (delay in longArrayOf(400L, 1500L)) {
            handler.postDelayed({
                for (id in ids) HomeWidgets.draw(context, manager, id, kind)
                if (delay == 1500L) pending.finish()
            }, delay)
        }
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

/** "Next two weeks": the nearest date over the next fourteen days. */

/** "Time": One UI's clock widget, in the app's colours. */
class TimeWidget : DatesWidget(WidgetKind.TIME)

/** "Date & time": Today's row and Time's row in one widget, each its own card. */
class PairWidget : DatesWidget(WidgetKind.PAIR)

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
    const val GRID_MIN_W = 115f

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

    /** From this height a one-column widget also shows the month (a launcher's forced size). */
    const val TINY_TALL_MIN_H = 150f

    /** From this height (three rows, a launcher's forced size) a wide widget takes its large design. */
    const val BIG_MIN_H = 230f


    /** From this height "Coming up" has room for its header over the cards. */
    const val UPCOMING_HEADER_H = 150f

    /**
     * From this height (a 4-column grid's taller cells, or a resize) "Coming
     * up" takes its roomy twin, so the month grows instead of floating in space.
     */
    const val UPCOMING_TALL_H = 250f

    /** From this width (three columns) the small Date takes roomier sides. */
    const val WEEK_ROOMY_MIN_W = 170f

    /** From this height (two rows of a 5 x 5 grid) "Coming up" takes a size-up month. */
    const val UPCOMING_MID_H = 205f

    fun providerClass(kind: WidgetKind): Class<out DatesWidget> = when (kind) {
        WidgetKind.TODAY -> TodayWidget::class.java
        WidgetKind.DATE -> DateWidget::class.java
        WidgetKind.UPCOMING -> UpcomingWidget::class.java
        WidgetKind.TIME -> TimeWidget::class.java
        WidgetKind.PAIR -> PairWidget::class.java
    }

    fun kindOf(className: String): WidgetKind? =
        WidgetKind.entries.firstOrNull { providerClass(it).name == className }

    /** The layouts a widget can take, and the size (dp) each needs. */
    enum class Shape(val width: Float, val height: Float, val layout: Int) {
        TINY(0f, 0f, R.layout.widget_tiny),
        /** One column stretched tall (a size a launcher can force): the month under the date too. */
        TINY_TALL(0f, TINY_TALL_MIN_H, R.layout.widget_tiny),
        ROW(ROW_MIN_W, 0f, R.layout.widget_row),
        ROW_WIDE(WIDE_MIN_W, 0f, R.layout.widget_row),
        TODAY_S(ROW_MIN_W, TALL_MIN_H, R.layout.widget_today),
        TODAY(ROW_MIN_W, SQUARE_MIN_H, R.layout.widget_today),
        TODAY_WIDE(DATE_WIDE_MIN_W, WIDE_MIN_H, R.layout.widget_today_wide),
        /** Three rows and more (a size a launcher can force): the date on top, the two cards under it. */
        TODAY_BIG(DATE_WIDE_MIN_W, BIG_MIN_H, R.layout.widget_today_big),
        /** A square too narrow for the month: a calendar page, the weekday over the date. */
        PAGE(0f, TALL_MIN_H, R.layout.widget_tiny),
        /** The date over this week: the month would crowd a cell this size. */
        WEEK(GRID_MIN_W, TALL_MIN_H, R.layout.widget_week),
        /** Three columns and wider: the wide layout, the date beside the month so nothing floats. */
        WEEK_ROOMY(WEEK_ROOMY_MIN_W, TALL_MIN_H, R.layout.widget_week_wide),
        WEEK_WIDE(DATE_WIDE_MIN_W, WEEK_WIDE_MIN_H, R.layout.widget_week_wide),
        DATE(GRID_MIN_W, MONTH_MIN_H, R.layout.widget_date),
        DATE_WIDE(DATE_WIDE_MIN_W, MONTH_WIDE_MIN_H, R.layout.widget_date_wide),
        /** Too narrow for the list (a size a launcher can force): the nearest day alone. */
        UPCOMING_ONE(0f, 0f, R.layout.widget_upcoming_one),
        UPCOMING_S(UPCOMING_MIN_W, 0f, R.layout.widget_upcoming_strip),
        UPCOMING(UPCOMING_MIN_W, UPCOMING_HEADER_H, R.layout.widget_upcoming),
        /** Two rows of a 5 x 5 grid: a size up from the compact month. */
        UPCOMING_MID(UPCOMING_MIN_W, UPCOMING_MID_H, R.layout.widget_upcoming_mid),
        /** Tall cells: the same month and list, roomier. */
        UPCOMING_TALL(UPCOMING_MIN_W, UPCOMING_TALL_H, R.layout.widget_upcoming_tall),
        /** The time one row high; with the width, the nearest coming-up day beside it. */
        /** One column (a size a launcher can force): the time alone, as large as fits. */
        TIME_TINY(0f, 0f, R.layout.widget_time_tiny),
        /** Today's row twin: the part of the day over the time, in Today's sizes. */
        TIME_ROW(ROW_MIN_W, 0f, R.layout.widget_time_row),
        TIME_ROW_WIDE(WIDE_MIN_W, 0f, R.layout.widget_time_row),
        /** Today's square twin: the time as large as the cell allows, AM/PM, the next alarm in a card. */
        TIME_S(ROW_MIN_W, TALL_MIN_H, R.layout.widget_time),
        TIME(ROW_MIN_W, SQUARE_MIN_H, R.layout.widget_time),
        TIME_WIDE(DATE_WIDE_MIN_W, WIDE_MIN_H, R.layout.widget_time),
    }

    /** The shapes each widget moves through as it is resized, smallest first. */
    fun shapes(kind: WidgetKind): List<Shape> = when (kind) {
        // Each list also covers the sizes a launcher can force past the
        // widget's own limits (one column, three rows and more), so a forced
        // size gets a layout designed for it rather than a stretched one.
        WidgetKind.TODAY -> listOf(Shape.TINY, Shape.TINY_TALL, Shape.ROW, Shape.ROW_WIDE, Shape.TODAY_S, Shape.TODAY, Shape.TODAY_WIDE, Shape.TODAY_BIG)
        WidgetKind.DATE -> listOf(Shape.TINY, Shape.TINY_TALL, Shape.ROW, Shape.ROW_WIDE, Shape.PAGE, Shape.WEEK, Shape.WEEK_ROOMY, Shape.WEEK_WIDE, Shape.DATE, Shape.DATE_WIDE)
        WidgetKind.UPCOMING -> listOf(Shape.UPCOMING_ONE, Shape.UPCOMING_S, Shape.UPCOMING, Shape.UPCOMING_MID, Shape.UPCOMING_TALL)
        WidgetKind.PAIR -> listOf(Shape.ROW)
        WidgetKind.TIME -> listOf(Shape.TIME_TINY, Shape.TIME_ROW, Shape.TIME_ROW_WIDE, Shape.TIME_S, Shape.TIME, Shape.TIME_WIDE)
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
        IconWidget.refreshAll(context)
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
                val now = System.currentTimeMillis()
                val zone = java.util.TimeZone.getDefault()
                // The sky's turns, and the Time widget's part of the day.
                // And on the hour, for the Time row's "hours left".
                val hour = java.util.Calendar.getInstance(zone).apply {
                    timeInMillis = now
                    add(java.util.Calendar.HOUR_OF_DAY, 1)
                    set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
                }.timeInMillis
                val at = minOf(Sky.nextChange(now, zone), DayPart.nextChange(now, zone), hour)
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
        manager != null && (WidgetKind.entries.any {
            manager.getAppWidgetIds(ComponentName(context, providerClass(it))).isNotEmpty()
        } || IconWidget.placed(context))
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
    ): RemoteViews {
        val facts = today(context)
        val app = AppLook.read(context)
        if (kind == WidgetKind.PAIR) return pair(context, facts, app, style, hour)
        fun made(shape: Shape, band: Float = 0f) = build(context, kind, shape, facts, app, style, hour, band)
        val shapes = shapes(kind)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && shapes.size > 1) {
            val map = LinkedHashMap<SizeF, RemoteViews>()
            fun key(w: Float, h: Float) = SizeF(w.coerceAtLeast(40f), h.coerceAtLeast(40f))
            for (shape in shapes) {
                // A layout made for a 5 x 5 grid's height (two rows) is only
                // ever used there: it carries that grid's band itself.
                val own = TALL_CELLS.firstOrNull { (tall, _) -> shape.height >= tall && shape.height < tall + 20f }
                map[key(shape.width, shape.height)] = made(shape, own?.second ?: 0f)
            }
            // A 5 x 5 grid's tall cells get the banded card as its own size, so
            // the launcher picks it by the size it really has: the size it
            // reports to the app goes stale when the grid changes. The launcher
            // takes the largest fitting size by AREA, so a banded entry is left
            // out where it would outrank a layout made for a taller cell (a
            // one-row layout beating the week at four columns by two rows).
            for ((tall, band) in TALL_CELLS) for (shape in shapes) {
                if (shape.height >= tall || shapeFor(kind, shape.width, tall) != shape) continue
                val area = shape.width.coerceAtLeast(40f) * tall
                val outranks = shapes.any { other ->
                    // Not a one-column fallback (width 0): a real layout for a taller cell.
                    other.width >= 100f && other.height > shape.height &&
                        other.width * other.height.coerceAtLeast(40f) < area
                }
                if (!outranks) map.putIfAbsent(key(shape.width, tall), made(shape, band))
            }
            return RemoteViews(map)
        }
        val (w, h) = reportedSize(context, kind, options)
        return made(shapeFor(kind, w, h))
    }

    /**
     * Cell heights (dp) only a 5 x 5 grid reaches (one row about 100, two
     * about 216; a 5 x 6 grid's are about 83 and 180), each with the
     * see-through band above and below the card there.
     */
    private val TALL_CELLS = listOf(96f to 10f, 205f to 24f)

    /**
     * "Date & time": Today's one-row widget and Time's, each drawn exactly as
     * it is alone, side by side with a transparent gap, so one widget across
     * the row reads as two (half a 5-column row each). Each half keeps its
     * own corners and its own tap (the app, the clock).
     */
    private fun pair(context: Context, f: TodayFacts, app: AppLook, style: WidgetStyle, hour: Int): RemoteViews {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return RemoteViews(mapOf(
                SizeF(ROW_MIN_W, 40f) to pairOf(context, f, app, style, hour, 0f),
                SizeF(ROW_MIN_W, TALL_CELLS[0].first) to pairOf(context, f, app, style, hour, TALL_CELLS[0].second),
            ))
        }
        return pairOf(context, f, app, style, hour, 0f)
    }

    /** The pair drawn once, Today's row beside Time's (the settings preview draws this too). */
    fun pairOf(context: Context, f: TodayFacts, app: AppLook, style: WidgetStyle, hour: Int, band: Float): RemoteViews {
        val rv = RemoteViews(context.packageName, R.layout.widget_pair)
        rv.removeAllViews(R.id.pair_start)
        rv.removeAllViews(R.id.pair_end)
        // No fine edge on the halves: a single widget is clipped by the home
        // screen to its corner, which trims the edge to a whisper, but the
        // halves are not, so it drew a full light ring round each (owner,
        // 2026-12-13: "border visible").
        fun half(kind: WidgetKind, shape: Shape) = build(context, kind, shape, f, app, style, hour, band)
            .apply { setViewVisibility(R.id.edge, View.GONE) }
        rv.addView(R.id.pair_start, half(WidgetKind.TODAY, Shape.ROW))
        rv.addView(R.id.pair_end, half(WidgetKind.TIME, Shape.TIME_ROW))
        return rv
    }

    /**
     * The widget's size in dp on Android 11 and older, as the launcher
     * reports it (portrait: the narrower width, the taller height). Older
     * Samsung launchers report nothing, or one half only; the largest shape
     * was drawn then, and in a 2 x 1 cell its big date or time was squeezed
     * out. A missing number takes the other bound, then the size the widget
     * is added at (its provider's), so the fallback is the small layout.
     * A number wider or taller than the screen is pixels, not dp.
     */
    private fun reportedSize(context: Context, kind: WidgetKind, options: Bundle?): Pair<Float, Float> {
        fun opt(key: String) = options?.getInt(key, 0) ?: 0
        val m = context.resources.displayMetrics
        val screenW = m.widthPixels / m.density
        val screenH = m.heightPixels / m.density
        val info = try {
            AppWidgetManager.getInstance(context).installedProviders
                .firstOrNull { it.provider.className == providerClass(kind).name }
        } catch (e: Exception) {
            null
        }
        val addW = (info?.minWidth ?: 0) / m.density
        val addH = (info?.minHeight ?: 0) / m.density
        fun dp(v: Int, screen: Float): Float =
            if (v > screen + 1 && v / m.density <= screen + 1) v / m.density else v.toFloat()
        val w = opt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it > 0 }
            ?: opt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH)
        val h = opt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 }
            ?: opt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
        val wd = if (w > 0) dp(w, screenW) else addW
        val hd = if (h > 0) dp(h, screenH) else addH
        return wd to hd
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

    private val WIDE_SHAPES = setOf(Shape.ROW_WIDE, Shape.TODAY_WIDE, Shape.WEEK_WIDE, Shape.DATE_WIDE, Shape.UPCOMING_S, Shape.UPCOMING, Shape.TIME_ROW_WIDE, Shape.TIME_WIDE, Shape.TODAY_BIG, Shape.UPCOMING_MID, Shape.UPCOMING_TALL)

    fun build(
        context: Context,
        kind: WidgetKind,
        shape: Shape,
        f: TodayFacts,
        app: AppLook,
        saved: WidgetStyle,
        hour: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
        bandDp: Float = 0f,
    ): RemoteViews {
        val style = saved.drawnAt(isWide(shape))
        // A card made shorter by the band (a 5 x 5 grid) takes its text a step
        // smaller, so it reads as a 5 x 6 grid's does.
        val steps = listOf(90, 100, 110, 120, 130)
        val scale = if (bandDp >= 4f) steps.getOrElse(steps.indexOf(style.textScale) - 1) { 90 } else style.textScale
        val layout = (if (scale == 100) null else WidgetIds.TEXT[scale]?.get(shape.layout)) ?: shape.layout
        val rv = RemoteViews(context.packageName, layout)
        val bandPx = (bandDp * context.resources.displayMetrics.density).toInt()
        rv.setViewPadding(R.id.inset, 0, bandPx, 0, bandPx)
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
        rv.setInt(android.R.id.background, "setBackgroundResource", Look.outlineDrawable(style.step))

        /** A progress bar: its track, its fill to [fraction], and the percentage beside the title. */
        fun ring(track: Int, fill: Int, label: Int, fraction: Double, percent: Int) {
            paint(track, look.track, image = true)
            rv.setImageViewBitmap(fill, barFill(fraction.toFloat()))
            paint(fill, look.accent, image = true)
            text(label, "$percent%", look.sub)
        }

        fun yearRing() = ring(R.id.ring_track, R.id.ring_fill, R.id.ring_text, f.yearProgress, f.yearPercent)

        fun card(view: Int) = paint(view, look.card, image = true)

        // The one-row widgets' quiet label: the Daily sky's softer white (its
        // weekday or part of the day reads under the value); a colour keeps
        // its accent.
        val rowLabel = if (style.background == Background.DAILY) look.sub else look.accentText

        /**
         * The one-row widgets' steps (option C, 2026-12-02): [n] short bars in
         * the ink, the current one a wider pill; past ones half, future ones
         * faint. A layout holds as many slots as it needs (7 or 4), each with
         * a short bar and a wide one.
         */
        fun steps(n: Int, cur: Int) {
            for (k in 0 until n) {
                val short = STEP_IDS[k]
                val wide = STEP_WIDE_IDS[k]
                val on = if (k == cur) wide else short
                rv.setViewVisibility(short, if (k == cur) View.GONE else View.VISIBLE)
                rv.setViewVisibility(wide, if (k == cur) View.VISIBLE else View.GONE)
                paint(on, look.ink, image = true)
                rv.setInt(on, "setImageAlpha", if (k == cur) 235 else if (k < cur) 120 else 55)
            }
        }

        /** The fine light edge, over the white-text looks (the Daily skies and the solids). */
        fun edge() {
            // Off on every widget (owner, 2026-12-13: "make the border the
            // same colour as inside, not white"): the card's own colour runs
            // to its edge. Kept as a switch so it is one line to restore.
            val shown = EDGE_ON && (style.background == Background.DAILY ||
                (style.background == Background.COLOUR && WidgetPalette.isSolid(style.colour)))
            rv.setViewVisibility(R.id.edge, if (shown) View.VISIBLE else View.GONE)
            if (shown) {
                rv.setImageViewResource(R.id.edge, Look.cornered(R.drawable.widget_edge_default, style.step))
                // The same faint step of lightness on every colour: a fixed
                // white read as a bright ring on the dark skies and was barely
                // there on the light ones.
                val base = if (style.background == Background.DAILY) {
                    val cal = Calendar.getInstance()
                    val minute = if (cal.get(Calendar.HOUR_OF_DAY) == hour) cal.get(Calendar.MINUTE) else 0
                    Sky.centre(Sky.phase(hour, minute), style.daily)
                } else {
                    WidgetPalette.SWATCHES[style.colour]
                }
                rv.setInt(R.id.edge, "setImageAlpha", edgeAlpha(base))
            }
        }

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

        // A day's mark (today's circle, a date's dot) as pixels in an image IN
        // FRONT of its number: ColorOS's dark mode darkens whatever sits behind
        // text in a dark widget (the orange today circle drew brown). top/bottom
        // place it (the image's padding); label is today's number, drawn in the
        // circle, while the cell's own text is cleared and kept for TalkBack.
        fun resolve(c: Paint) = when (c) {
            is Paint.Fixed -> if (nowDark) c.dark else c.light
            is Paint.Res -> context.getColor(c.res)
        }

        fun markAt(markId: Int, sizeDp: Int, colour: Paint, top: Int = 0, bottom: Int = 0,
                   cell: Int = 0, label: String? = null, labelSp: Float = 0f, ink: Paint? = null) {
            val dm = context.resources.displayMetrics
            rv.setViewVisibility(markId, View.VISIBLE)
            rv.setImageViewBitmap(markId, dotBitmap((sizeDp * dm.density).toInt(), resolve(colour), label, labelSp * dm.scaledDensity, ink?.let(::resolve) ?: 0))
            rv.setViewPadding(markId, 0, (top * dm.density).toInt(), 0, (bottom * dm.density).toInt())
            if (label != null && cell != 0) {
                rv.setTextViewText(cell, "")
                rv.setContentDescription(cell, label)
            }
        }

        fun unmark(markId: Int) = rv.setViewVisibility(markId, View.GONE)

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
                rv.setContentDescription(cell, null)
                paint(cell, look.ink, image = false)
                rv.setInt(cell, "setBackgroundResource", 0)
                if (today) markAt(WidgetIds.MARKS[i], 21, look.accent, cell = cell, label = "$d", labelSp = 12f, ink = look.onAccent)
                else unmark(WidgetIds.MARKS[i])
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
                rv.setContentDescription(cell, null)
                paint(cell, if (d in 1..days) look.ink else look.sub, image = false)
                rv.setInt(cell, "setBackgroundResource", 0)
                val snug = shape == Shape.WEEK
                if (today) markAt(WidgetIds.WEEK_MARKS[i], if (snug) 17 else 21, look.accent, cell = cell, label = "$shown",
                    labelSp = if (snug) 9.5f else 12.5f, ink = look.onAccent)
                else unmark(WidgetIds.WEEK_MARKS[i])
            }
        }

        // A date's own colour: a mark is only a mark if it differs.
        fun colourOf(row: TodayFacts.Upcoming): Paint =
            Paint.Fixed(if (row.colour != 0) row.colour else Look.ICON_COLOURS[0])

        fun far(days: Int) = when (days) {
            0 -> "Today"
            1 -> "Tomorrow"
            else -> "In ${TodayFacts.n(days)} days"
        }

        // The next fourteen days, as the month draws them: today circled (in
        // today's date colour when it has one), a marked day dotted in its colour.
        fun fortnight(rows: List<TodayFacts.Upcoming>, count: Int) {
            val marks = rows.associateBy { it.days }
            val c = Calendar.getInstance().apply { clear(); set(f.year, f.month - 1, f.day) }
            val white = Paint.Fixed(0xFFFFFFFF.toInt())
            val letters = "SMTWTFS"
            for (i in 0 until count) {
                text(WidgetIds.STRIP_HEADS[i], letters[c.get(Calendar.DAY_OF_WEEK) - 1].toString(), look.sub)
                val cell = WidgetIds.STRIP_DAYS[i]
                rv.setTextViewText(cell, "${c.get(Calendar.DAY_OF_MONTH)}")
                val mark = marks[i]
                rv.setContentDescription(cell, null)
                paint(cell, look.ink, image = false)
                rv.setInt(cell, "setBackgroundResource", 0)
                val markId = WidgetIds.STRIP_MARKS[i]
                when {
                    i == 0 -> markAt(markId, 24, if (mark != null) colourOf(mark) else look.accent, cell = cell,
                        label = "${c.get(Calendar.DAY_OF_MONTH)}", labelSp = 12f, ink = if (mark != null) white else look.onAccent)
                    // A dot 1dp off the bottom of the 30dp row.
                    mark != null -> markAt(markId, 5, colourOf(mark), top = 24, bottom = 1)
                    else -> unmark(markId)
                }
                c.add(Calendar.DAY_OF_YEAR, 1)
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
                rv.setInt(R.id.art, "setColorFilter", look.artTint)
                rv.setInt(R.id.art, "setImageAlpha", ART_ALPHA)
            } else {
                rv.setViewVisibility(R.id.art, View.GONE)
            }
        }

        val week = "Week ${f.week}"
        val monthDays = TodayFacts.daysInMonth(f.year, f.month)
        fun left(n: Int) = if (n == 1) "1 day left" else "${TodayFacts.n(n)} days left"
        when (shape) {
            Shape.TINY, Shape.TINY_TALL, Shape.PAGE -> {
                text(R.id.weekday, f.weekdayShort.uppercase(), look.accentText)
                text(R.id.day, "${f.day}", look.ink)
                rv.setViewVisibility(R.id.month, if (shape == Shape.TINY_TALL) View.VISIBLE else View.GONE)
                text(R.id.month, f.monthShort.uppercase(), look.accentText)
            }
            Shape.ROW, Shape.ROW_WIDE -> {
                // The weekday in caps over "2 Dec": the month short, so the date
                // runs about as wide as the Time row's "12:59 PM" beside it.
                text(R.id.weekday, f.weekdayName.uppercase(), rowLabel)
                text(R.id.day, "${f.day} ${f.monthShort}", look.ink)
                // The week under the date, today the pill.
                steps(7, if (app.mondayFirst) f.weekday - 1 else f.weekday % 7)
                edge()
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
            Shape.TODAY_WIDE, Shape.TODAY_BIG -> {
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
            Shape.WEEK, Shape.WEEK_ROOMY, Shape.WEEK_WIDE -> {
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
            Shape.TIME_TINY, Shape.TIME_ROW, Shape.TIME_ROW_WIDE, Shape.TIME_S, Shape.TIME, Shape.TIME_WIDE -> {
                // Today's twin, the time alone: the part of the day where Today
                // has the weekday, the time where it has the date. The time is
                // a TextClock and keeps itself current in the phone's 12- or
                // 24-hour format; a change of that setting comes as TIME_SET,
                // which redraws every widget, and the part of the day is
                // redrawn at its own turns (DayPart, with the sky's alarm).
                val part = DayPart.of(hour)
                val row = shape == Shape.TIME_ROW || shape == Shape.TIME_ROW_WIDE
                when {
                    shape == Shape.TIME_TINY -> text(R.id.weekday, part.take(3), look.accentText)
                    row -> text(R.id.weekday, part, rowLabel)
                    else -> text(R.id.weekday, part, look.accentText)
                }
                paint(R.id.time, look.ink, image = false)
                // AM/PM under the time where Today has the month; none on 24 hours.
                val h24 = android.text.format.DateFormat.is24HourFormat(context)
                // In the ink, not the softer line: a grey AM/PM left the time reading
                // narrower than "12 Dec" beside it (the digits alone are shorter).
                paint(R.id.ampm, look.ink, image = false)
                if (row) {
                    // The day's four parts under the time, this one the pill.
                    steps(4, DayPart.ORDER.indexOf(part).coerceAtLeast(0))
                    edge()
                    // With the width, the card Today's row fills with the year:
                    // the next alarm, else when the next part of the day starts.
                    // Both stay true until a redraw (the alarm change and the
                    // part's turn each redraw), so nothing here goes stale.
                    val wide = shape == Shape.TIME_ROW_WIDE
                    rv.setViewVisibility(R.id.side_box, if (wide) View.VISIBLE else View.GONE)
                    if (wide) {
                        // Today as the year card below it: how much of the day
                        // has gone, and the hours left. Whole hours only: the
                        // widgets redraw on the hour (bookSky), not by the minute.
                        card(R.id.card0)
                        rv.setViewVisibility(R.id.ring_box, View.VISIBLE)
                        rv.setViewVisibility(R.id.ring_text, View.VISIBLE)
                        val c = Calendar.getInstance()
                        val gone = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
                        val pct = gone * 100 / (24 * 60)
                        ring(R.id.ring_track, R.id.ring_fill, R.id.ring_text, gone / (24.0 * 60), pct)
                        val hoursLeft = 24 - c.get(Calendar.HOUR_OF_DAY)
                        text(R.id.week, "Today", look.ink)
                        text(R.id.info, if (hoursLeft <= 1) "Last hour" else "$hoursLeft hours left", look.sub)
                    }
                }
                // A Samsung-sized cell drops the AM/PM line, as Today drops its month.
                rv.setViewVisibility(R.id.ampm, if (h24 || shape == Shape.TIME_S) View.GONE else View.VISIBLE)
                if (shape == Shape.TIME_S || shape == Shape.TIME || shape == Shape.TIME_WIDE) {
                    // The next alarm, in the card where Today has the year: the
                    // same card, its bar kept but invisible, so the two match.
                    card(R.id.card0)
                    rv.setViewVisibility(R.id.ring_box, View.INVISIBLE)
                    rv.setViewVisibility(R.id.ring_text, View.GONE)
                    val (title, sub) = nextAlarm(context, f)
                    text(R.id.ring_title, title, look.ink)
                    text(R.id.ring_sub, sub, look.sub)
                }
            }
            Shape.UPCOMING_S, Shape.UPCOMING, Shape.UPCOMING_MID, Shape.UPCOMING_TALL -> {
                // Soonest first.
                val rows = MyDates.comingUp(context, f).sortedBy { it.days }
                if (shape != Shape.UPCOMING_S) {
                    // This month, your dates in their colours, today circled;
                    // the next four beside it.
                    text(R.id.month, f.monthName.uppercase(), look.accentText)
                    month()
                    val first = TodayFacts.weekdayOf(TodayFacts.epochDay(f.year, f.month, 1))
                    val offset = if (app.mondayFirst) first - 1 else first % 7
                    val left = TodayFacts.daysInMonth(f.year, f.month) - f.day
                    // Every number here sits lifted, a dot's room under it: today's
                    // circle centres on the number (smaller in the compact rows).
                    // The circle and the dots are IMAGES behind the numbers, never
                    // the cell's background: ColorOS darkens a dark widget's view
                    // backgrounds (the orange circle drew brown), not an image's
                    // colour filter.
                    // top/bottom: the image's padding, which places the mark (the
                    // circle centred on the lifted number, the dot under it).
                    val todayAt = offset + f.day - 1
                    rv.setInt(WidgetIds.CELLS[todayAt], "setBackgroundResource", 0)
                    // Today's circle takes today's date colour when it has one;
                    // a marked day gets a small dot in its colour under the number.
                    val todayRow = rows.firstOrNull { it.days == 0 }
                    markAt(
                        WidgetIds.MARKS[todayAt],
                        if (shape == Shape.UPCOMING) 17 else 21,
                        if (todayRow != null) colourOf(todayRow) else look.accent,
                        bottom = 4,
                        cell = WidgetIds.CELLS[todayAt],
                        label = "${f.day}",
                        labelSp = 0.88f * when (shape) { Shape.UPCOMING -> 11f; Shape.UPCOMING_MID -> 12f; else -> 14f },
                        ink = if (todayRow != null) Paint.Fixed(0xFFFFFFFF.toInt()) else look.onAccent,
                    )
                    for (row in rows) {
                        if (row.days !in 1..left) continue
                        // The number sits lifted; a small dot in the room under it.
                        markAt(WidgetIds.MARKS[offset + f.day - 1 + row.days], 4, colourOf(row), top = 14)
                    }
                    // Three beside the month: room to read each, nothing crammed.
                    val bars = intArrayOf(R.id.up0_tile, R.id.up1_tile, R.id.up2_tile)
                    val labels = intArrayOf(R.id.up0_label, R.id.up1_label, R.id.up2_label)
                    val counts = intArrayOf(R.id.up0_count, R.id.up1_count, R.id.up2_count)
                    for (slot in 0 until 3) {
                        val row = rows.getOrNull(slot)
                        val v = if (row == null) View.INVISIBLE else View.VISIBLE
                        for (id in intArrayOf(bars[slot], labels[slot], counts[slot])) rv.setViewVisibility(id, v)
                        if (row == null) continue
                        paint(bars[slot], colourOf(row), image = true)
                        text(labels[slot], row.label, look.ink)
                        text(counts[slot], far(row.days), look.sub)
                    }
                } else {
                    // Short: the nearest on one line, then the next two weeks.
                    rows.firstOrNull()?.let {
                        text(R.id.up0_label, it.label, look.ink)
                        text(R.id.up0_count, far(it.days), if (it.days <= 1) look.accentText else look.sub)
                        // Its own icon beside the name, in its own colour.
                        rv.setImageViewResource(R.id.up0_icon, if (it.icon != 0) it.icon else Look.ICONS[0])
                        paint(R.id.up0_icon, colourOf(it), image = true)
                    }
                    // One row: ten days, no weekday letters, so each date has room for its circle and dot.
                    fortnight(rows, WidgetIds.STRIP_DAYS.size)
                }
            }
            Shape.UPCOMING_ONE -> {
                // The nearest date large, the other three as a list, soonest
                // first (ties keep the Today tab's order).
                // Too narrow for the list: the nearest alone, its name on its own line.
                val one = shape == Shape.UPCOMING_ONE
                if (!one) {
                    text(R.id.title, "COMING UP", look.accentText)
                    card(R.id.card1)
                    card(R.id.card2)
                    card(R.id.card3)
                }
                val rows = MyDates.comingUp(context, f)
                // Something on today goes in the header line ("Today · Mom
                // birthday", its own icon), so the big figure counts down to
                // what is next instead of saying a bare "Today".
                val todays = rows.filter { it.days == 0 }
                val later = rows.filter { it.days > 0 }
                val headerShown = false
                val todayInHeader = headerShown && todays.isNotEmpty() && later.isNotEmpty()
                val shown = (if (todayInHeader) later else rows).let { if (one) it.take(1) else it.take(4) }
                val tiles = intArrayOf(R.id.up0_tile, R.id.up1_tile, R.id.up2_tile, R.id.up3_tile)
                val icons = intArrayOf(R.id.up0_icon, R.id.up1_icon, R.id.up2_icon, R.id.up3_icon)
                val counts = intArrayOf(R.id.up0_count, R.id.up1_count, R.id.up2_count, R.id.up3_count)
                val labels = intArrayOf(R.id.up0_label, R.id.up1_label, R.id.up2_label, R.id.up3_label)
                fun icon(slot: Int, row: TodayFacts.Upcoming) {
                    val own = if (row.colour != 0) row.colour else Look.ICON_COLOURS[0]
                    rv.setImageViewResource(icons[slot], if (row.icon != 0) row.icon else Look.ICONS[0])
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
                }
                if (todayInHeader) {
                    val more = if (todays.size > 1) " +${todays.size - 1}" else ""
                    text(R.id.title, "Today · ${todays[0].label}$more", look.accentText)
                }
                // A row with nothing to count stays blank, never placeholder text.
                if (!one) {
                    for (slot in shown.size until 4) {
                        for (id in intArrayOf(tiles[slot], icons[slot], labels[slot], counts[slot])) {
                            rv.setViewVisibility(id, View.INVISIBLE)
                        }
                    }
                }
                for ((slot, row) in shown.withIndex()) {
                    // Slot 0's icon is the header's: today's thing when it is there.
                    icon(slot, if (slot == 0 && todayInHeader) todays[0] else row)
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
                        if (one) text(labels[0], row.label.uppercase(), look.accentText)
                        else text(labels[0], "${row.label} · ${dateIn(row.days)}", look.sub)
                    } else {
                        text(labels[slot], row.label, look.ink)
                        text(counts[slot], row.count, if (row.days == 0) look.accentText else look.sub)
                    }
                }
            }
        }

        // The time is read from its own views, so it is never a stale minute.
        if (kind != WidgetKind.TIME) rv.setContentDescription(android.R.id.background, spoken(context, kind, f))
        // The Time widget opens the phone's clock, as One UI's own clock
        // widget does; the others open this app.
        rv.setOnClickPendingIntent(android.R.id.background, if (kind == WidgetKind.TIME) openClock(context) else openApp(context))
        return rv
    }

    /**
     * The phone's next alarm (any clock app's), as the Time widget's card
     * shows it: "7:00 AM" over "Alarm · Tomorrow". The alarm's change comes
     * as NEXT_ALARM_CLOCK_CHANGED, which redraws every widget; "Today" and
     * "Tomorrow" turn with the midnight redraw.
     */
    fun nextAlarm(context: Context, f: TodayFacts): Pair<String, String> {
        val at = try {
            context.getSystemService(android.app.AlarmManager::class.java)?.nextAlarmClock?.triggerTime
        } catch (e: Exception) {
            null
        } ?: return "No alarm" to "Nothing set"
        val c = Calendar.getInstance().apply { timeInMillis = at }
        val days = (TodayFacts.epochDay(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH)) -
            TodayFacts.epochDay(f.year, f.month, f.day)).toInt()
        val day = when (days) {
            0 -> "Today"
            1 -> "Tomorrow"
            in 2..6 -> java.text.SimpleDateFormat("EEEE", java.util.Locale.US).format(c.time)
            else -> java.text.SimpleDateFormat("EEE, d MMM", java.util.Locale.US).format(c.time)
        }
        return android.text.format.DateFormat.getTimeFormat(context).format(c.time) to "Alarm · $day"
    }

    /** The steps' slots, in order (a layout holds the first 7 or 4). */
    private val STEP_IDS = intArrayOf(R.id.step0, R.id.step1, R.id.step2, R.id.step3, R.id.step4, R.id.step5, R.id.step6)
    private val STEP_WIDE_IDS = intArrayOf(R.id.stepw0, R.id.stepw1, R.id.stepw2, R.id.stepw3, R.id.stepw4, R.id.stepw5, R.id.stepw6)

    /** Whether the fine light edge is drawn at all (off, owner 2026-12-13). */
    private const val EDGE_ON = false

    /** How much lighter the fine edge reads than its card (CIE L*, 0..100). */
    private const val EDGE_LIFT = 5.0

    /**
     * The white's alpha (0..255) that lifts [colour] by [EDGE_LIFT] in
     * perceived lightness: low on the dark colours, where white shows
     * most, higher on the light ones. Capped so it stays a hairline.
     */
    internal fun edgeAlpha(colour: Int): Int {
        fun lstar(c: Int): Double {
            fun lin(v: Int): Double {
                val x = v / 255.0
                return if (x <= 0.04045) x / 12.92 else Math.pow((x + 0.055) / 1.055, 2.4)
            }
            val y = 0.2126 * lin(c shr 16 and 0xFF) + 0.7152 * lin(c shr 8 and 0xFF) + 0.0722 * lin(c and 0xFF)
            return if (y > 216.0 / 24389) 116 * Math.cbrt(y) - 16 else y * 24389 / 27
        }
        fun over(c: Int, a: Int): Int {
            fun ch(v: Int) = v + ((255 - v) * a + 127) / 255
            return (ch(c shr 16 and 0xFF) shl 16) or (ch(c shr 8 and 0xFF) shl 8) or ch(c and 0xFF)
        }
        val start = lstar(colour)
        for (a in 4..EDGE_MAX_ALPHA) if (lstar(over(colour, a)) - start >= EDGE_LIFT) return a
        return EDGE_MAX_ALPHA
    }

    private const val EDGE_MAX_ALPHA = 70

    /** How faint the Daily colour's corner glyph is (0..255). */
    private const val ART_ALPHA = 46

    /** What TalkBack reads for a whole widget. */
    fun spoken(context: Context, kind: WidgetKind, f: TodayFacts): String = when (kind) {
        WidgetKind.UPCOMING -> f.spoken + " " +
            MyDates.comingUp(context, f).joinToString(". ") { "${it.label}: ${it.count}" } + "."
        else -> f.spoken
    }

    /**
     * The phone's own clock app. The maker's clock first, opened as its icon
     * opens it: SHOW_ALARMS alone missed older Samsung clocks, and where an
     * alarm app is also installed it can land there or on a chooser. Then
     * any clock that answers SHOW_ALARMS; then this app, so a tap never does
     * nothing. Each package is listed in the manifest's <queries>.
     */
    private fun openClock(context: Context): PendingIntent {
        val pm = context.packageManager
        val native = CLOCK_PACKAGES.firstNotNullOfOrNull { pkg ->
            try {
                pm.getLaunchIntentForPackage(pkg)
            } catch (e: Exception) {
                null
            }
        }
        val clock = (native ?: Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val found = native != null || try {
            clock.resolveActivity(pm) != null
        } catch (e: Exception) {
            false
        }
        if (!found) return openApp(context)
        return PendingIntent.getActivity(context, 1, clock, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    /** The makers' own clock apps, most specific first (Google's last: it is on many phones as an extra). */
    private val CLOCK_PACKAGES = listOf(
        "com.sec.android.app.clockpackage", // Samsung
        "com.coloros.alarmclock", // Oppo, realme, OnePlus (ColorOS)
        "com.oplus.alarmclock", // Oppo, realme, OnePlus (newer)
        "com.oneplus.deskclock", // OnePlus (OxygenOS)
        "com.android.BBKClock", // vivo, iQOO
        "com.vivo.alarmclock", // vivo (some)
        "com.android.deskclock", // Xiaomi, Redmi, POCO, Huawei, AOSP
        "com.huawei.deskclock", // Huawei (some)
        "com.hihonor.deskclock", // Honor
        "com.transsion.deskclock", // Tecno, Infinix, itel
        "com.asus.deskclock", // Asus
        "com.lenovo.deskclock", // Lenovo
        "com.sonymobile.alarmclock", // Sony
        "com.htc.android.worldclock", // HTC
        "com.lge.clock", // LG
        "com.nothing.clock", // Nothing
        "com.google.android.deskclock", // Pixel, Motorola, Nokia, Android One
    )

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
        // Every preview takes the phone's own corners, edge to edge, as the
        // launcher draws its list: a card inset with corners of its own was
        // cut on some launchers. Light stays white in dark mode too; on the
        // home screen it follows the phone and wide widgets turn Soft.
        views(
            context, kind, null,
            WidgetStyle.default(kind).copy(corners = Corners.DEFAULT, cornersChosen = true, matchDarkMode = false),
            hour = PREVIEW_HOUR,
        )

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

/**
 * A filled circle as pixels, with an optional number centred in it. Drawn in
 * front of the month's numbers: ColorOS's dark mode darkens what sits behind
 * text in a dark widget (an orange today circle drew brown).
 */
internal fun dotBitmap(size: Int, colour: Int, label: String? = null, textPx: Float = 0f, ink: Int = 0): android.graphics.Bitmap {
    val px = size.coerceAtLeast(1)
    val bmp = android.graphics.Bitmap.createBitmap(px, px, android.graphics.Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bmp)
    val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = colour }
    canvas.drawCircle(px / 2f, px / 2f, px / 2f, p)
    if (label != null && textPx > 0f) {
        val t = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = ink
            textSize = textPx
            textAlign = android.graphics.Paint.Align.CENTER
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
        }
        val y = px / 2f - (t.ascent() + t.descent()) / 2f
        canvas.drawText(label, px / 2f, y, t)
    }
    return bmp
}
