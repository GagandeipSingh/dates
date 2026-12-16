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
        // Fresh sizes: note the grid they were measured on (ColorOS keeps
        // them after a grid change, see HomeWidgets.gridFixed).
        HomeWidgets.noteGrid(context, id, newOptions)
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
        HomeWidgets.forgetGrid(context, ids)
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

/** "Date pill", "Time pill" and both side by side: One UI's round pill. */
class PillDateWidget : DatesWidget(WidgetKind.PILL_DATE)
class PillTimeWidget : DatesWidget(WidgetKind.PILL_TIME)
class PillPairWidget : DatesWidget(WidgetKind.PILL_PAIR)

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

    /**
     * From this width Today takes its two cards: a 5 x 6 ColorOS grid's
     * 2-row cell (about 254 x 160 dp) drew the one-row card floating in it
     * (owner, 2026-12-15).
     */
    const val TODAY_WIDE_MIN_W = 240f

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
    const val WIDE_MIN_H = 140f

    /**
     * From this height a one-row widget has room for its card's third line
     * (the days left) and "Coming up" for the weekday letters over its strip.
     * Samsung's one-row cell (about 62 dp) is shorter: those lines go, as a
     * Samsung-sized square drops its month, rather than being cut.
     */
    const val ROW_ROOMY_H = 70f

    /**
     * From this height a wide Today fits the days left under both its cards.
     * Samsung's 4 x 2 (about 160 dp) is shorter: the cards keep their name,
     * percentage and bar, and the days-left lines go.
     */
    const val WIDE_ROOMY_H = 175f

    /**
     * From this height a small square (Samsung's 2 x 2, about 130 dp) keeps
     * its big date or time whole beside the card. Shorter (a landscape cell)
     * takes the one-row layout instead of squeezing the date out.
     */
    const val SQUARE_S_MIN_H = 125f

    /**
     * From this width the Time row fits "12:59 PM" (ColorOS's 2 columns,
     * about 118 dp). Narrower, the AM/PM goes, as the small square drops it.
     */
    const val TIME_ROW_MIN_W = 118f

    /** From this width the Time row fits "AFTERNOON" and "12:59 PM" beside its card. */
    const val TIME_ROW_WIDE_MIN_W = 250f

    /** From this height the wide Time fits the large time over its card. */
    const val TIME_WIDE_MIN_H = 160f

    /** From this height the small Date fits the date over this week at full size (Samsung's 2 x 2 is 130). */
    const val WEEK_MIN_H = 130f

    /** From this width "Date & time" gives each half the room of a Time row. */
    const val PAIR_ROOMY_W = 250f

    /** "Coming up" is never narrower than this (upcoming_widget.xml), so only its height picks the compact layout. */
    const val UPCOMING_MIN_W = 265f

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

    /**
     * From this width a tall "Coming up" sets the list beside the month;
     * narrower (four of five columns), the month runs across the card and the
     * list under it, so nothing is squeezed (owner, 2026-12-15).
     */
    const val UPCOMING_WIDE_W = 350f

    /** The narrowest stacked "Coming up": three columns of a 4-column grid. */
    const val UPCOMING_STRIP_W = 230f
    /** The short "Coming up" from three columns of any grid (One UI 3 x 2: 196 dp). */
    const val UPCOMING_NARROW_W = 180f
    /** Below this the short "Coming up" shows two dates (Oppo 4 x 2: 252 dp); a Samsung's 267 shows three. */
    const val UPCOMING_THREE_W = 260f
    /** The whole month needs three rows; two rows take the short design (owner, 2026-12-15). */
    const val UPCOMING_NARROW_H = 260f
    const val UPCOMING_STACK_S_H = 140f
    /** A two-row cell on any phone (One UI 4 x 2: 267 x 210 dp; ColorOS reports 252 x 217). */
    const val UPCOMING_STACK_M_H = 175f
    /** One UI's clear room above and below a two-row "Coming up" or Date week card (owner, 2026-12-15: both read too tall). */
    const val ONE_UI_TWO_ROW_BAND = 22f
    /** ColorOS's clear room above and below a two-row short "Coming up" in a 5 x 5 grid's cell. */
    const val COLOROS_TWO_ROW_BAND = 18f

    /** From this height a wide Today takes its two cards (a 5 x 6 grid's two rows are about 125). */
    // 140, not 120: under it the year ring is cut (WidgetFitTest); a
    // shorter wide cell takes the row.
    const val TODAY_WIDE_S_H = 140f

    /** From this width two rows of "Coming up" set the list beside the month. */
    const val UPCOMING_MID_W = 300f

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
        WidgetKind.PILL_DATE -> PillDateWidget::class.java
        WidgetKind.PILL_TIME -> PillTimeWidget::class.java
        WidgetKind.PILL_PAIR -> PillPairWidget::class.java
    }

    /** The widgets that are a pair of halves (each half its own card). */
    fun isPair(kind: WidgetKind) = kind == WidgetKind.PAIR || kind == WidgetKind.PILL_PAIR

    /**
     * Whether the widget is sized from the cells it really has (the text,
     * the One UI band, the row's clear end): every kind that moves through
     * shapes, and the pills, whose one shape still sits in cells that differ.
     */
    fun sized(kind: WidgetKind) = shapes(kind).size > 1 || kind == WidgetKind.PILL_DATE || kind == WidgetKind.PILL_TIME

    fun kindOf(className: String): WidgetKind? =
        WidgetKind.entries.firstOrNull { providerClass(it).name == className }

    /** The layouts a widget can take, and the size (dp) each needs. */
    enum class Shape(val width: Float, val height: Float, val layout: Int) {
        TINY(0f, 0f, R.layout.widget_tiny),
        /** One column stretched tall (a size a launcher can force): the month under the date too. */
        TINY_TALL(0f, TINY_TALL_MIN_H, R.layout.widget_tiny),
        ROW(ROW_MIN_W, 0f, R.layout.widget_row),
        /** Wide and short (Samsung's one row): the card without its days-left line. */
        ROW_WIDE_S(WIDE_MIN_W, 0f, R.layout.widget_row),
        ROW_WIDE(WIDE_MIN_W, ROW_ROOMY_H, R.layout.widget_row),
        TODAY_S(ROW_MIN_W, SQUARE_S_MIN_H, R.layout.widget_today),
        TODAY(ROW_MIN_W, SQUARE_MIN_H, R.layout.widget_today),
        /** Samsung's 4 x 2: the two cards without their days-left lines. */
        TODAY_WIDE_S(TODAY_WIDE_MIN_W, TODAY_WIDE_S_H, R.layout.widget_today_wide),
        TODAY_WIDE(TODAY_WIDE_MIN_W, WIDE_ROOMY_H, R.layout.widget_today_wide),
        /** Three rows and more (a size a launcher can force): the date on top, the two cards under it. */
        TODAY_BIG(DATE_WIDE_MIN_W, BIG_MIN_H, R.layout.widget_today_big),
        /** A square too narrow for the month: a calendar page, the weekday over the date. */
        PAGE(0f, TALL_MIN_H, R.layout.widget_tiny),
        /** The date over this week: the month would crowd a cell this size. */
        WEEK(GRID_MIN_W, WEEK_MIN_H, R.layout.widget_week),
        /** Three columns and wider: the wide layout, the date beside the month so nothing floats. */
        WEEK_ROOMY(WEEK_ROOMY_MIN_W, SQUARE_S_MIN_H, R.layout.widget_week_wide),
        /** Three or four columns by two tall rows: the wide layout, never the two-column square. */
        WEEK_ROOMY_T(WEEK_ROOMY_MIN_W, UPCOMING_MID_H, R.layout.widget_week_tall),
        WEEK_WIDE(DATE_WIDE_MIN_W, WEEK_WIDE_MIN_H, R.layout.widget_week_wide),
        DATE(GRID_MIN_W, MONTH_MIN_H, R.layout.widget_date),
        DATE_WIDE(DATE_WIDE_MIN_W, MONTH_WIDE_MIN_H, R.layout.widget_date_wide),
        /** Too narrow for the list (a size a launcher can force): the nearest day alone. */
        UPCOMING_ONE(0f, 0f, R.layout.widget_upcoming_one),
        /** The strip in Samsung's one row: no weekday letters over the numbers. */
        UPCOMING_SS(UPCOMING_STRIP_W, 0f, R.layout.widget_upcoming_strip),
        UPCOMING_S(UPCOMING_STRIP_W, ROW_ROOMY_H, R.layout.widget_upcoming_strip),
        UPCOMING(UPCOMING_MIN_W, UPCOMING_HEADER_H, R.layout.widget_upcoming),
        /** Two rows of a 5 x 5 grid: a size up from the compact month. */
        // Under 300 dp wide (One UI's 4 of 5 columns, 267 dp; ColorOS's 3 of
        // 4) the list beside the month is squeezed: the stacked design
        // takes those (owner, 2026-12-15).
        UPCOMING_MID(UPCOMING_MID_W, UPCOMING_MID_H, R.layout.widget_upcoming_mid),
        /** Tall cells: the same month and list, roomier. */
        UPCOMING_STACK(UPCOMING_MIN_W, UPCOMING_TALL_H, R.layout.widget_upcoming_stack),
        // Three of a 4-column grid's columns (ColorOS: about 240 x 225 dp):
        // the same stacked design, so it narrows as One UI's does (owner, 2026-12-15).
        UPCOMING_STACK_N(UPCOMING_STRIP_W, UPCOMING_NARROW_H, R.layout.widget_upcoming_stack),
        /** A short two-row "Coming up" (ColorOS draws about 257 x 174 dp): this week large, the next three under it. */
        UPCOMING_STACK_S(UPCOMING_NARROW_W, UPCOMING_STACK_S_H, R.layout.widget_upcoming_week),
        /** The same short design in a full two-row cell: it outranks the wide one-row layout there. */
        UPCOMING_STACK_M(UPCOMING_STRIP_W, UPCOMING_STACK_M_H, R.layout.widget_upcoming_week),
        /**
         * The same, three columns wide (One UI 3 x 2: 196 dp). Its own entry:
         * a 180-wide key on UPCOMING_STACK_M had less area than the one-row
         * UPCOMING (265 x 150), so a Samsung 4 x 2 fell back to the month
         * beside a list (2026-12-15).
         */
        UPCOMING_STACK_MN(UPCOMING_NARROW_W, UPCOMING_STACK_M_H, R.layout.widget_upcoming_week),
        UPCOMING_TALL(UPCOMING_WIDE_W, UPCOMING_TALL_H, R.layout.widget_upcoming_tall),
        /** The time one row high; with the width, the nearest coming-up day beside it. */
        /** One column (a size a launcher can force): the time alone, as large as fits. */
        TIME_TINY(0f, 0f, R.layout.widget_time_tiny),
        /** Today's row twin: the part of the day over the time, in Today's sizes. */
        /** A narrow Time row (or half of a narrow "Date & time"): the time without AM/PM. */
        TIME_ROW_N(ROW_MIN_W, 0f, R.layout.widget_time_row),
        TIME_ROW(TIME_ROW_MIN_W, 0f, R.layout.widget_time_row),
        TIME_ROW_WIDE_S(TIME_ROW_WIDE_MIN_W, 0f, R.layout.widget_time_row),
        TIME_ROW_WIDE(TIME_ROW_WIDE_MIN_W, ROW_ROOMY_H, R.layout.widget_time_row),
        /** Today's square twin: the time as large as the cell allows, AM/PM, the next alarm in a card. */
        TIME_S(ROW_MIN_W, SQUARE_S_MIN_H, R.layout.widget_time),
        /** Wide and a short two rows (a 5 x 6 grid): the large time, not a row card floating in it. */
        // From 140 dp: at 130 the largest font cuts the time (WidgetFitTest).
        TIME_SW(TIME_ROW_WIDE_MIN_W, 140f, R.layout.widget_time),
        TIME(ROW_MIN_W, SQUARE_MIN_H, R.layout.widget_time),
        TIME_WIDE(DATE_WIDE_MIN_W, TIME_WIDE_MIN_H, R.layout.widget_time),
        /** The pills: one row, a circle at the start (owner, 2026-12-15). */
        // A pill is never narrower than its minResizeWidth (150 dp).
        PILL_DATE(150f, 0f, R.layout.widget_pill_date),
        PILL_TIME(150f, 0f, R.layout.widget_pill_time),
    }

    /** The shapes each widget moves through as it is resized, smallest first. */
    fun shapes(kind: WidgetKind): List<Shape> = when (kind) {
        // Each list also covers the sizes a launcher can force past the
        // widget's own limits (one column, three rows and more), so a forced
        // size gets a layout designed for it rather than a stretched one.
        WidgetKind.TODAY -> listOf(Shape.TINY, Shape.TINY_TALL, Shape.ROW, Shape.ROW_WIDE_S, Shape.ROW_WIDE, Shape.TODAY_S, Shape.TODAY, Shape.TODAY_WIDE_S, Shape.TODAY_WIDE, Shape.TODAY_BIG)
        WidgetKind.DATE -> listOf(Shape.TINY, Shape.TINY_TALL, Shape.ROW, Shape.ROW_WIDE_S, Shape.ROW_WIDE, Shape.PAGE, Shape.WEEK, Shape.WEEK_ROOMY, Shape.WEEK_ROOMY_T, Shape.WEEK_WIDE, Shape.DATE, Shape.DATE_WIDE)
        // No UPCOMING_MID: a wide two-row cell takes the short design too, this
        // week large and three dates in a row (owner, 2026-12-15: the month
        // beside a list read crammed on a Samsung's 5 x 2).
        WidgetKind.UPCOMING -> listOf(Shape.UPCOMING_ONE, Shape.UPCOMING_SS, Shape.UPCOMING_S, Shape.UPCOMING, Shape.UPCOMING_STACK_S, Shape.UPCOMING_STACK_MN, Shape.UPCOMING_STACK_M, Shape.UPCOMING_STACK_N, Shape.UPCOMING_STACK, Shape.UPCOMING_TALL)
        WidgetKind.PAIR -> listOf(Shape.ROW)
        WidgetKind.PILL_DATE -> listOf(Shape.PILL_DATE)
        WidgetKind.PILL_TIME -> listOf(Shape.PILL_TIME)
        WidgetKind.PILL_PAIR -> listOf(Shape.PILL_DATE)
        WidgetKind.TIME -> listOf(Shape.TIME_TINY, Shape.TIME_ROW_N, Shape.TIME_ROW, Shape.TIME_ROW_WIDE_S, Shape.TIME_ROW_WIDE, Shape.TIME_S, Shape.TIME_SW, Shape.TIME, Shape.TIME_WIDE)
    }

    /**
     * The layout for a widget of [w] x [h] dp, chosen as Android 12+ chooses
     * from the size map (RemoteViews' best fit): of the layouts whose size
     * fits, the LARGEST by area, sizes counted as the map keys them (40 dp at
     * least); the smallest when none fits. Done by hand for Android 11 and
     * older, and by the settings preview, so both show what the home screen
     * draws. (Nearest-size, used before, could pick a one-row layout for a
     * 3 x 2 cell the launcher fills with the square.)
     */
    fun shapeFor(kind: WidgetKind, w: Float, h: Float): Shape {
        val all = shapes(kind)
        fun side(v: Float) = v.coerceAtLeast(40f)
        return all.filter { w >= it.width && h >= it.height }
            .maxWithOrNull(compareBy<Shape>({ side(it.width) * side(it.height) }, { it.height }))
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
        GridWatchJob.ensure(context)
        try {
            manager.updateAppWidget(id, views(context, kind, gridFixed(context, id, manager.getAppWidgetOptions(id)), WidgetStyle.load(context, id, kind)))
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
    /**
     * ColorOS keeps a widget's sizes after the home-screen grid changes
     * (Oppo CPH2119, ColorOS 12.1, 2026-12-15: 5 x 5 to 5 x 6, a 4 x 2 widget
     * still reported 252 x 216 dp while it had 257 x 183), and its launcher
     * picks the size map's layout from those old sizes. It does publish the
     * live grid (Settings.System layout_cellcount_x / _y), so each widget's
     * sizes are stamped with the grid they came with, and a grid change
     * scales them by old / new cells. The host is then handed one layout
     * built for the real size ([GRID_SCALED]), not a map it would misread.
     */
    private const val GRID_PREFS = "widget_grid"
    const val GRID_SCALED = "datesGridScaled"

    /** The grid ColorOS reports widget sizes for, whatever grid is live. */
    private val COLOROS_REPORT_GRID = 5 to 5

    private fun grid(context: Context): Pair<Int, Int>? = try {
        val cr = context.contentResolver
        val x = android.provider.Settings.System.getString(cr, "layout_cellcount_x")?.toIntOrNull()
        val y = android.provider.Settings.System.getString(cr, "layout_cellcount_y")?.toIntOrNull()
        if (x != null && y != null && x in 2..12 && y in 2..14) x to y else null
    } catch (e: Exception) {
        null
    }

    /**
     * Stamps a widget's sizes with the grid they were measured on. ColorOS
     * re-sends a widget's OLD sizes as a resize right after a grid change
     * (Oppo CPH2119, 2026-12-15: 185 x 216 dp, the 5 x 5 cell, reported on
     * 5 x 6), so a stamp moves only when the sizes really changed: the same
     * sizes on a new grid are the stale ones, still from the old grid.
     */
    fun noteGrid(context: Context, id: Int, options: Bundle?) {
        val g = grid(context) ?: return
        val prefs = context.getSharedPreferences(GRID_PREFS, Context.MODE_PRIVATE)
        val sig = sizeSig(options)
        val was = prefs.getString("$id", null)?.split(",")
        if (was != null && was.size >= 3 && was.drop(2).joinToString(",") == sig &&
            (was[0] != "${g.first}" || was[1] != "${g.second}")) {
            return
        }
        prefs.edit().putString("$id", "${g.first},${g.second},$sig").apply()
    }

    private fun sizeSig(options: Bundle?): String {
        @Suppress("DEPRECATION")
        val sizes = options?.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES).orEmpty()
        return sizes.joinToString(";") { "${it.width.roundToInt()}x${it.height.roundToInt()}" }
    }

    fun forgetGrid(context: Context, ids: IntArray) {
        val e = context.getSharedPreferences(GRID_PREFS, Context.MODE_PRIVATE).edit()
        for (id in ids) e.remove("$id")
        e.apply()
    }

    fun gridFixed(context: Context, id: Int, options: Bundle?): Bundle? {
        if (options == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return options
        val now = grid(context) ?: return options
        // ColorOS also misreads the size map itself: on a 5 x 5 grid a
        // 257 x 223 dp cell drew the 230 x 140 layout with empty room under
        // it (Oppo CPH2119, 2026-12-15). So there it always gets one layout,
        // built for the cell (GRID_SCALED), the map never.
        // And it reports every widget's sizes for a 5 x 5 grid, also one
        // added fresh on another grid (Oppo CPH2119, 2026-12-16: a pill added
        // on 5 x 6 reported 185 x 100 dp, the 5 x 5 cell, in an 84 dp row).
        // So the sizes are read as 5 x 5 and scaled to the live grid. The
        // per-widget grid stamp is not used: a pill stamped on 5 x 6 drew
        // 1.2 x too tall once the grid went back to 5 x 5.
        val base = COLOROS_REPORT_GRID
        if (base.first == now.first && base.second == now.second)
            return Bundle(options).apply { putBoolean(GRID_SCALED, true) }
        val sx = base.first.toFloat() / now.first
        val sy = base.second.toFloat() / now.second
        @Suppress("DEPRECATION")
        val sizes = options.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES).orEmpty()
        val out = Bundle(options)
        out.putParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, ArrayList(sizes.map { SizeF(it.width * sx, it.height * sy) }))
        for (k in listOf(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH))
            out.putInt(k, (options.getInt(k, 0) * sx).roundToInt())
        for (k in listOf(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT))
            out.putInt(k, (options.getInt(k, 0) * sy).roundToInt())
        out.putBoolean(GRID_SCALED, true)
        return out
    }

    fun views(
        context: Context,
        kind: WidgetKind,
        options: Bundle?,
        style: WidgetStyle,
        hour: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
    ): RemoteViews {
        hsRatio = resizeRatio(options)
        hsBanded = banded(options)
        val facts = today(context)
        val app = AppLook.read(context)
        if (isPair(kind)) return pair(context, kind, facts, app, style, hour, options)
        fun made(shape: Shape, band: Float = 0f, cap: Int = MAX_STEP, cell: SizeF? = null) = build(context, kind, shape, facts, app, style, hour, band, cap, cell)
        val shapes = shapes(kind)
        val banded = banded(options)
        val narrow = threeColumns(options)
        // A kept box is read at the width it is drawn, so its text takes the
        // step the pair's boxes take (owner, 2026-12-16: the single Time box
        // read smaller than the two boxes).
        fun shareW(w: Float) = if (narrow && hsRatio < 1f) minOf(w, ROW_CARD_MAX_W_SHRUNK / hsRatio) else w
        // One UI reports the one cell a widget really has (hsMode, a single
        // size) and redraws on every resize, but picks from a size map by its
        // own measure: a 5 x 2 "Coming up" (338 x 211 dp) drew the 350 x 250
        // month layout (Galaxy A35, 2026-12-15). So it, too, gets the one
        // layout built for its cell.
        @Suppress("DEPRECATION")
        val oneUiExact = options?.getString("hsMode") == "OneUI" &&
            options.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)?.size == 1
        // One UI's shrunk grid (a Galaxy A55 at 0.83) reports a bigger cell
        // per span than a Galaxy A35, so a 3 x 2 "Date" drew the month and a
        // 4 x 2 "Coming up" the month with events, not the week the list
        // shows (owner, 2026-12-16: "changed when added, font very small").
        // There the layout is chosen by the span, as on an A35, and built
        // for the real cell, so its text grows with it. A two-row widget
        // keeps its own text size; the one-row boxes still share theirs.
        val spanX = options?.getInt("semAppWidgetColumnSpan", 0) ?: 0
        val spanY = options?.getInt("semAppWidgetRowSpan", 0) ?: 0
        if (!banded && hsRatio < 1f && spanX > 0 && spanY > 0 && sized(kind)) {
            @Suppress("DEPRECATION")
            val s = options?.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)?.firstOrNull { it.width > 0f && it.height > 0f }
            if (s != null) {
                val e = entryFor(kind, SPAN_COL_DP * spanX + SPAN_EDGE_DP, SPAN_ROW_DP * spanY + SPAN_EDGE_DP, banded, narrow)
                val cap = if (e.shape in PILLS || spanY > 1) MAX_STEP else sharedStep(context, shareW(s.width), s.height, facts, app, style.textScale, hour, banded, narrow)
                return made(e.shape, oneUiBand(e.shape, s.width, s.height), cap, s)
            }
        }
        if ((options?.getBoolean(GRID_SCALED) == true || oneUiExact) && sized(kind)) {
            @Suppress("DEPRECATION")
            val sizes = options.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES).orEmpty()
            val m = context.resources.displayMetrics
            val portrait = m.heightPixels >= m.widthPixels
            val s = sizes.filter { it.width > 0f && it.height > 0f }
                .let { l -> if (portrait) l.maxByOrNull { it.height } else l.maxByOrNull { it.width } }
            if (s != null) {
                val e = entryFor(kind, s.width, s.height, banded, narrow)
                val shape = e.shape
                val cap = if (shape in PILLS) MAX_STEP else sharedStep(context, shareW(s.width), s.height, facts, app, style.textScale, hour, banded, narrow)
                // A two-row short "Coming up" in a tall cell (ColorOS 5 x 5:
                // 216 dp) takes clear room above and below, as One UI's does
                // (owner, 2026-12-15); a 5 x 6 cell (180) is filled.
                val band = if (banded && (shape == Shape.UPCOMING_STACK_M || shape == Shape.UPCOMING_STACK_MN) && s.height >= 200f) COLOROS_TWO_ROW_BAND else e.band
                return made(shape, band, cap, s)
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && sized(kind)) {
            // The cells this widget really has (portrait and landscape): the
            // layout each one shows takes the text step every other widget
            // of that size takes, so widgets side by side match.
            val caps = HashMap<SizeF, Int>()
            // The smallest real cell each entry is shown in: its text is sized there.
            val cells = HashMap<SizeF, SizeF>()
            @Suppress("DEPRECATION")
            val sizes = options?.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES).orEmpty()
            for (s in sizes) {
                if (s.width <= 0f || s.height <= 0f) continue
                val e = entryFor(kind, s.width, s.height, banded, narrow)
                // A pill is its own design, one size in any cell: never held to
                // the step the cards share (owner, 2026-12-15: the single
                // pills read smaller than the pair).
                caps[e.key] = if (e.shape in PILLS) MAX_STEP else minOf(caps[e.key] ?: MAX_STEP, sharedStep(context, shareW(s.width), s.height, facts, app, style.textScale, hour, banded, narrow))
                val c = cells[e.key]
                cells[e.key] = if (c == null) s else SizeF(minOf(c.width, s.width), minOf(c.height, s.height))
            }
            val map = LinkedHashMap<SizeF, RemoteViews>()
            for (e in entries(kind, banded, narrow)) {
                val c = cells[e.key]
                val band = if (!banded && c != null) oneUiBand(e.shape, c.width, c.height) else e.band
                map[e.key] = made(e.shape, band, caps[e.key] ?: MAX_STEP, c)
            }
            return RemoteViews(map)
        }
        val (w, h) = reportedSize(context, kind, options)
        val cap = if (shapes.size > 1) sharedStep(context, w, h, facts, app, style.textScale, hour, banded) else MAX_STEP
        return made(shapeFor(kind, w, h), cap = cap)
    }

    /**
     * Whether this home screen gets the banded tall-cell card. One UI's
     * one-row cell is 196 x 97 dp (Galaxy A35, 2026-12-15): tall enough to
     * trip the 5 x 5 grid rule made for ColorOS, but One UI already puts
     * its own margin round every widget, so the band doubled it and the
     * widget drew short with its text a step smaller. One UI names itself
     * in the widget's options (hsMode = OneUI, semAppWidgetColumnSpan).
     */
    /**
     * One UI lays a widget out at its size divided by this, then shrinks the
     * whole view to fit (hsResizeRatio, 0.83 on a 5 x 6 grid). A size meant
     * to be SEEN (a pill's height, a row card's width) is divided by it, or
     * it draws a sixth smaller than on a 5 x 5 grid (owner, 2026-12-15).
     */
    @Volatile
    private var hsRatio = 1f

    /** The widget being drawn is on a banded (ColorOS-style) home screen. */
    @Volatile
    private var hsBanded = false

    private fun resizeRatio(options: Bundle?): Float =
        (options?.getFloat("hsResizeRatio", 1f) ?: 1f).takeIf { it in 0.4f..1f } ?: 1f

    fun banded(options: Bundle?): Boolean =
        options == null || (options.getString("hsMode") != "OneUI" && !options.containsKey("semAppWidgetColumnSpan"))

    /** Above every text step: no cap. */
    const val MAX_STEP = 160

    /** The kinds whose text steps are matched when side by side (Pair is two of them already). */
    private val MATCHED = listOf(WidgetKind.TODAY, WidgetKind.DATE, WidgetKind.UPCOMING, WidgetKind.TIME)

    private val sharedSteps = java.util.concurrent.ConcurrentHashMap<String, Int>()

    /**
     * The text step for a [w] x [h] dp cell: the smallest step any matched
     * kind takes there at [textScale], with the phone's font and font size.
     * A Today beside a Time of the same size then draws its words at the
     * same step, where each alone would step down at a different font size.
     */
    /**
     * A One UI widget three columns wide or less (semAppWidgetColumnSpan).
     * A Galaxy A55's 3 columns report 315 dp, wide enough for the wide
     * Time and Today rows, so the widget landed bigger than the short box
     * its preview shows (owner, 2026-12-16: "i added shorter, why is it
     * bigger after placing"). There it keeps the box, as on a Galaxy A35.
     */
    fun threeColumns(options: android.os.Bundle?): Boolean =
        !banded(options) && (options?.getInt("semAppWidgetColumnSpan", 0) ?: 0) in 1..3

    private val WIDE_ROWS = setOf(Shape.ROW_WIDE_S, Shape.ROW_WIDE, Shape.TIME_ROW_WIDE_S, Shape.TIME_ROW_WIDE)

    fun sharedStep(context: Context, w: Float, h: Float, f: TodayFacts, app: AppLook, textScale: Int, hour: Int, banded: Boolean = true, narrow: Boolean = false): Int {
        val c = context.resources.configuration
        val key = "${w.toInt()}x${h.toInt()}|$banded|$narrow|$textScale|${c.fontScale}|${c.densityDpi}|${c.locales}|${f.year}-${f.month}-${f.day}|$hour|$app"
        sharedSteps[key]?.let { return it }
        var step = MAX_STEP
        for (k in MATCHED) {
            val e = entryFor(k, w, h, banded, narrow)
            step = minOf(step, pick(context, k, e.shape, f, app, WidgetStyle.default(k).copy(textScale = textScale), hour, e.band, MAX_STEP, SizeF(w, h)).second)
        }
        if (sharedSteps.size > 64) sharedSteps.clear()
        sharedSteps[key] = step
        return step
    }

    /** One size of the size map: the size the launcher reads, the layout, and the band it carries. */
    data class Entry(val key: SizeF, val shape: Shape, val band: Float)

    /**
     * The size map's sizes for [kind], in the order they are put in the map.
     * The home screen and the settings preview both read this one list, so
     * the preview never draws a layout the home screen would not (it drew
     * the month where a 5 x 5 grid's tall cell shows the banded week).
     */
    fun entries(kind: WidgetKind, banded: Boolean = true, narrow: Boolean = false): List<Entry> {
        val shapes = shapes(kind).let { l -> if (narrow) l.filter { it !in WIDE_ROWS } else l }
        fun key(w: Float, h: Float) = SizeF(w.coerceAtLeast(40f), h.coerceAtLeast(40f))
        val out = LinkedHashMap<SizeF, Entry>()
        for (shape in shapes) {
            // A layout made for a 5 x 5 grid's height (two rows) is only
            // ever used there: it carries that grid's band itself.
            val own = if (!banded) null else TALL_CELLS.firstOrNull { (tall, _) -> shape.height >= tall && shape.height < tall + 20f }
            val k = key(shape.width, shape.height)
            out[k] = Entry(k, shape, own?.second ?: 0f)
        }
        if (!banded) return out.values.toList()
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
            val k = key(shape.width, tall)
            if (!outranks && k !in out) out[k] = Entry(k, shape, band)
        }
        return out.values.toList()
    }

    /**
     * The size-map entry Android 12+ draws for a widget of [w] x [h] dp: of
     * the sizes that fit, the largest by area (the taller on a tie); the
     * smallest when none fits. [shapeFor] is the same rule without the
     * banded tall-cell sizes, for Android 11 and older.
     */
    fun entryFor(kind: WidgetKind, w: Float, h: Float, banded: Boolean = true, narrow: Boolean = false): Entry {
        val all = entries(kind, banded, narrow)
        val area = compareBy<Entry>({ it.key.width * it.key.height }, { it.key.height })
        val e = all.filter { w >= it.key.width && h >= it.key.height }.maxWithOrNull(area)
            ?: all.minWith(area)
        return if (banded) e else e.copy(band = oneUiBand(e.shape, w, h))
    }

    /**
     * One UI's own band: its one-row cell (97 dp on a Galaxy A35) draws a
     * one-row card a little shorter, as an Oppo's 5 x 5 grid does (owner,
     * 2026-12-15: the full 97 read too tall). Not the ColorOS band: One UI
     * already spaces widgets, so this one is thinner, and the text keeps
     * its size (a band under [BAND_STEP_DOWN] does not step it down).
     */
    fun oneUiBand(shape: Shape, w: Float, h: Float): Float =
        // One band for every width: the 70 dp half of "Date & time" (a band
        // from its width) read far worse than a single widget beside it
        // (owner, 2026-12-15). 8 makes the A35's 97 dp row an 81 dp card,
        // the Oppo's own 80 at 90.
        // A 5 x 6 grid's shorter row (93 dp) takes a thinner band, so its
        // card is not drawn small there (owner, 2026-12-15: "lessen the
        // transparency above and below"); the text and corner grow with it.
        if ((shape == Shape.UPCOMING_STACK_M || shape == Shape.UPCOMING_STACK_MN || shape == Shape.WEEK_ROOMY_T) && h >= 190f) ONE_UI_TWO_ROW_BAND
        // The grid is told by the row as SEEN (h x hsRatio): a phone with a
        // smaller display size (Galaxy A55 at density 420) reports its 5 x 6
        // row as 102 dp, drawn at 0.83, so it took the 5 x 5 band and its
        // card stood 71 dp in an 85 dp row (owner, 2026-12-16: "height is less").
        else if (h >= 90f && h < 130f && shape.height < 90f) (if (h * hsRatio < ONE_UI_SHORT_ROW) ONE_UI_BAND_SHORT else ONE_UI_BAND) else 0f

    /** One UI's 5 x 6 grid row is 93 dp, the 5 x 5 one 97. */
    private const val ONE_UI_SHORT_ROW = 95f
    private const val ONE_UI_BAND_SHORT = 0f

    private const val ONE_UI_BAND = 8f

    /** The transparent gap between the pair's halves (widget_pair.xml: 7 dp each side). */
    private const val PAIR_GAP = 14f

    /** A band this deep or deeper (a 5 x 5 grid's) takes the text a step smaller. */
    private const val BAND_STEP_DOWN = 10f

    /**
     * Cell heights (dp) only a 5 x 5 grid reaches (one row about 100, two
     * about 216; a 5 x 6 grid's are about 83 and 180), each with the
     * see-through band above and below the card there.
     */
    // The two-row cell takes no band: its card fills the cell, as One UI's
    // does (owner, 2026-12-15: the Oppo's "Coming up" read short of its frame).
    private val TALL_CELLS = listOf(96f to 10f, 205f to 0f)

    /**
     * "Date & time": Today's one-row widget and Time's, each drawn exactly as
     * it is alone, side by side with a transparent gap, so one widget across
     * the row reads as two (half a 5-column row each). Each half keeps its
     * own corners and its own tap (the app, the clock).
     */
    private fun pair(context: Context, kind: WidgetKind, f: TodayFacts, app: AppLook, style: WidgetStyle, hour: Int, options: Bundle?): RemoteViews {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val banded = banded(options)
            val tall = if (banded) TALL_CELLS[0] else 90f to ONE_UI_BAND
            // (key, band, narrow): the launcher takes the largest by area that fits.
            val keys = listOf(
                Triple(SizeF(ROW_MIN_W, 40f), 0f, true),
                Triple(SizeF(ROW_MIN_W, tall.first), tall.second, true),
                Triple(SizeF(PAIR_ROOMY_W, 40f), 0f, false),
                Triple(SizeF(PAIR_ROOMY_W, tall.first), tall.second, false),
            )
            @Suppress("DEPRECATION")
            val sizes = options?.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES).orEmpty()
            if (options?.getBoolean(GRID_SCALED) == true) {
                // The grid changed under sizes the launcher kept (see gridFixed):
                // one pair, built for the real cell, not a map it would misread.
                val m = context.resources.displayMetrics
                val r = sizes.filter { it.width > 0f && it.height > 0f }
                    .let { l -> if (m.heightPixels >= m.widthPixels) l.maxByOrNull { it.height } else l.maxByOrNull { it.width } }
                val t = r?.let { c -> keys.filter { c.width >= it.first.width && c.height >= it.first.height }.maxByOrNull { it.first.width * it.first.height } }
                if (r != null && t != null) {
                    val b = if (r.height >= tall.first) tall.second else 0f
                    return pairOf(context, f, app, style, hour, b, t.third, r, kind)
                }
            }
            // The smallest real cell each size is shown in: the halves are sized there.
            val cells = HashMap<SizeF, SizeF>()
            for (r in sizes) {
                if (r.width <= 0f || r.height <= 0f) continue
                val k = keys.map { it.first }.filter { r.width >= it.width && r.height >= it.height }
                    .maxByOrNull { it.width * it.height } ?: continue
                val c = cells[k]
                cells[k] = if (c == null) r else SizeF(minOf(c.width, r.width), minOf(c.height, r.height))
            }
            return RemoteViews(keys.associate { (k, band, narrow) ->
                val c = cells[k]
                val b = if (!banded && c != null && band > 0f) oneUiBand(Shape.ROW, (c.width - PAIR_GAP) / 2f, c.height) else band
                k to pairOf(context, f, app, style, hour, b, narrow, c, kind)
            })
        }
        return pairOf(context, f, app, style, hour, 0f, kind = kind)
    }

    /** The band the pair's halves take in a [h] dp tall cell (the settings preview's). */
    fun pairBand(options: Bundle?, w: Float, h: Float): Float {
        if (!banded(options)) return oneUiBand(Shape.ROW, (w - PAIR_GAP) / 2f, h)
        return if (h >= TALL_CELLS[0].first) TALL_CELLS[0].second else 0f
    }

    /** The pair drawn once, Today's row beside Time's (the settings preview draws this too). */
    fun pairOf(
        context: Context, f: TodayFacts, app: AppLook, style: WidgetStyle, hour: Int, band: Float,
        narrow: Boolean = false,
        cell: SizeF? = null,
        kind: WidgetKind = WidgetKind.PAIR,
    ): RemoteViews {
        val rv = RemoteViews(context.packageName, R.layout.widget_pair)
        val pills = kind == WidgetKind.PILL_PAIR
        rv.removeAllViews(R.id.pair_start)
        rv.removeAllViews(R.id.pair_end)
        // No fine edge on the halves: a single widget is clipped by the home
        // screen to its corner, which trims the edge to a whisper, but the
        // halves are not, so it drew a full light ring round each (owner,
        // 2026-12-13: "border visible").
        // Each half is sized for its own share of the real cell (the gap
        // between them is PAIR_GAP), and both take the smaller of their two
        // text steps, so the two read as one size.
        val halfCell = cell?.let { SizeF((it.width - PAIR_GAP) / 2f, it.height) }
        // The boxes take the time first and the date after it; the pills keep
        // the date first (owner, 2026-12-16).
        val startKind = if (pills) WidgetKind.PILL_DATE else WidgetKind.TIME
        val endKind = if (pills) WidgetKind.PILL_TIME else WidgetKind.TODAY
        val startShape = if (pills) Shape.PILL_DATE else if (narrow) Shape.TIME_ROW_N else Shape.TIME_ROW
        val endShape = if (pills) Shape.PILL_TIME else Shape.ROW
        var cap = MAX_STEP
        if (halfCell != null) {
            build(context, startKind, startShape, f, app, style, hour, band, MAX_STEP, halfCell); cap = lastStep
            build(context, endKind, endShape, f, app, style, hour, band, MAX_STEP, halfCell); cap = minOf(cap, lastStep)
            // The boxes take the step a single box of their size takes, so the
            // pair reads the size of a Time or Today beside it (owner,
            // 2026-12-16: the pair's text read bigger than the single box's).
            if (!pills) cap = minOf(cap, sharedStep(context, halfCell.width, halfCell.height, f, app, style.textScale, hour, hsBanded))
        }
        fun half(kind: WidgetKind, shape: Shape) = build(context, kind, shape, f, app, style, hour, band, cap, halfCell)
            .apply { setViewVisibility(R.id.edge, View.GONE) }
        rv.addView(R.id.pair_start, half(startKind, startShape))
        rv.addView(R.id.pair_end, half(endKind, endShape))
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

    /** The short "Coming up" (widget_upcoming_week), at each of its sizes. */
    private val SHORT_UPCOMING = setOf(Shape.UPCOMING_STACK_S, Shape.UPCOMING_STACK_MN, Shape.UPCOMING_STACK_M)

    private val WIDE_SHAPES = setOf(Shape.WEEK_ROOMY, Shape.WEEK_ROOMY_T, Shape.TIME_SW, Shape.ROW_WIDE_S, Shape.ROW_WIDE, Shape.TODAY_WIDE_S, Shape.TODAY_WIDE, Shape.WEEK_WIDE, Shape.DATE_WIDE, Shape.UPCOMING_SS, Shape.UPCOMING_S, Shape.UPCOMING, Shape.TIME_ROW_WIDE_S, Shape.TIME_ROW_WIDE, Shape.TIME_WIDE, Shape.TODAY_BIG, Shape.UPCOMING_MID, Shape.UPCOMING_STACK_S, Shape.UPCOMING_STACK_MN, Shape.UPCOMING_STACK_M, Shape.UPCOMING_STACK_N, Shape.UPCOMING_STACK, Shape.UPCOMING_TALL)

    /**
     * The text size steps a layout exists at (gen_layouts.py), smallest first.
     * The slider offers 90 to 130; 70 and 80 are only stepped down to, for a
     * big phone font.
     */
    private val TEXT_STEPS = listOf(70, 80, 90, 100, 110, 120, 130, 140, 150, 160)

    /**
     * The card height (dp) a layout's text is drawn for at its chosen size.
     * A taller card grows the text in proportion, so a card reads as filled
     * the same way on every phone, taller or shorter (owner, 2026-12-15,
     * side by side): the Oppo 5 x 5 grid's 80 dp card at 90 is the look,
     * so a Galaxy A35's 85 dp row takes 100, the 70 dp half of its
     * "Date & time" 80, a 94 dp Pixel row 110.
     */
    private const val CARD_REF_H = 89f

    /**
     * A row card on One UI's shrunk 5 x 6 grid already fills its row, so it
     * cannot stand taller; its text is read against a smaller reference
     * instead, a step bigger (owner, 2026-12-16: "slight height more in
     * boxes and accordingly font will increase").
     */
    private const val SHRUNK_ROW_REF = 0.96f

    /**
     * The short "Coming up" is sized for a 4-column cell (One UI: 267 dp); a
     * full-width one (5 columns, 338 dp) reads its text up by its width, so it
     * does not look small in the wider card (owner, 2026-12-15).
     */
    private const val UPCOMING_FULL_REF_W = 267f

    /** The tall Date week card is full size from about 212 dp: the Oppo 4 x 2 (216) and the banded A35 (203) both draw step 100 (owner, 2026-12-15: the Oppo's read too big). */
    // On One UI's shrunk grid it is read as seen (x hsRatio): the A55's 3 x 2
    // "Date" read smaller than the A35's (owner, 2026-12-16: "font can be big").
    private const val WEEK_TALL_REF_H = 212f

    /** The smallest step a short card shrinks the text to (before the slider). */
    private const val SHRINK_MIN = 80

    /** The most a tall card grows the text (before the slider). */
    private const val GROW_MAX = 120

    /** The smallest cell (dp) any layout is measured at: no widget here resizes below 60 dp high. */
    private const val FIT_FLOOR_W = 57f
    private const val FIT_FLOOR_H = 56f

    /**
     * The widget for [shape], its text at the size chosen, or the largest step
     * under it that fits the smallest cell this layout is ever given, measured
     * with the phone's own font and font size (WidgetFit). A big phone font or
     * the widget's 130% therefore shrinks the words a step rather than cutting
     * them; nothing ever grows past the user's choice.
     */
    fun build(
        context: Context,
        kind: WidgetKind,
        shape: Shape,
        f: TodayFacts,
        app: AppLook,
        saved: WidgetStyle,
        hour: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
        bandDp: Float = 0f,
        cap: Int = MAX_STEP,
        cell: SizeF? = null,
    ): RemoteViews = pick(context, kind, shape, f, app, saved, hour, bandDp, cap, cell).also { lastStep = it.second }.first

    /** [build]'s views and the text step they settled on. */
    private fun pick(
        context: Context,
        kind: WidgetKind,
        shape: Shape,
        f: TodayFacts,
        app: AppLook,
        saved: WidgetStyle,
        hour: Int,
        bandDp: Float,
        cap: Int,
        cell: SizeF? = null,
    ): Pair<RemoteViews, Int> {
        val style = saved.drawnAt(isWide(shape))
        // A pill stands a little shorter than a card (owner, 2026-12-15:
        // "slightly less height"): the band takes up the rest of the cell.
        @Suppress("NAME_SHADOWING")
        // Its card is PILL_H tall in any cell (a 64 dp row on one page, 97 on
        // another), so the text is one size everywhere (owner, 2026-12-15:
        // the pair's read bigger than the single pills).
        // On One UI's shrunk 5 x 6 grid (hsRatio < 1, a Galaxy A55 at display
        // size 420) the pill stands a little taller: 64 dp left 10 dp empty
        // above and below (owner, 2026-12-16: "i want big"), and filling the
        // row read too tall ("before was good, just slightly big").
        val pillH = if (cell != null && hsRatio < 1f) PILL_H_SHRUNK.coerceAtMost(cell.height * hsRatio) else PILL_H
        // A banded home screen (Oppo, ColorOS) does not report the cell it
        // draws (5 x 6 over-reports it: a fixed 64 dp pill came out 47 dp),
        // so there the pill follows the row card: its band plus
        // PILL_BANDED_INSET, 10 dp shorter than a box beside it on any grid
        // (owner, 2026-12-16: on 5 x 5 the pill stood 95 dp, over the 83 dp
        // boxes, "rounded ones look very bad").
        val bandDp = if (cell != null && shape in PILLS) {
            if (hsBanded) bandDp + PILL_BANDED_INSET else maxOf(0f, (cell.height - pillH / hsRatio) / 2f)
        } else bandDp
        // The disc fills the pill less PILL_DISC_INSET on every side, so the
        // space above, below and before it is one width: Samsung's own pill
        // (and ours till now) kept 14 dp above and below but 7 dp before it
        // (owner, 2026-12-16: "we can do better than Samsung's own, balanced").
        pillDiscDp = if (cell != null && shape in PILLS) {
            val seen = (cell.height - 2f * bandDp) * hsRatio
            (seen - 2f * PILL_DISC_INSET).coerceAtLeast(PILL_DISC_MIN)
        } else PILL_DISC
        val chosen: Int
        val w: Float
        val h: Float
        if (cell != null && cell.width > 0f && cell.height > 0f) {
            // The cell this widget really has: a taller card than the layout
            // is drawn for grows the text in proportion, a shorter one shrinks
            // it (the card's height already counts the band).
            w = cell.width
            h = cell.height
            val own = style.textScale
            // A wide "Coming up" on a short cell (ColorOS: 175 dp where One UI
            // gives 211) reads by its width too, so it is not drawn smaller
            // than on a Samsung; the fit check below still steps it down if
            // it would overflow (owner, 2026-12-15).
            val card = if (shape in UPCOMING_WIDE) maxOf(h - 2 * bandDp, w * UPCOMING_ASPECT) else h - 2 * bandDp
            // A pill is drawn for its own height: its text is full size there.
            // The narrow stack is sized as the stack it narrows (its own 200 dp
            // took the text a size up on a Samsung, owner 2026-12-15).
            val ref = if (shape in PILLS) (if (hsBanded) card else PILL_H) else if (shape == Shape.UPCOMING_STACK_N) UPCOMING_TALL_H else if (shape == Shape.UPCOMING_STACK_S) 200f else if (shape == Shape.UPCOMING_STACK_M || shape == Shape.UPCOMING_STACK_MN) (186f * minOf(1f, UPCOMING_FULL_REF_W / w)).coerceAtLeast(160f) else if (shape == Shape.WEEK_ROOMY_T) WEEK_TALL_REF_H * (if (hsRatio < 1f) hsRatio else 1f) else if (hsRatio < 1f && (shape in NARROW_ROWS || shape == Shape.UPCOMING_ONE)) CARD_REF_H * SHRUNK_ROW_REF else maxOf(CARD_REF_H, shape.height)
            val grown = (own * card / ref / 10f).roundToInt() * 10
            val roof = ((GROW_MAX + (style.textScale - 100)) / hsRatio).roundToInt()
            val floor = SHRINK_MIN + (style.textScale - 100)
            chosen = TEXT_STEPS.lastOrNull { it <= grown.coerceIn(floor, roof) } ?: TEXT_STEPS.first()
        } else {
            // No real cell (Android 11 and older, a size no launcher reported):
            // the smallest cell the layout is used at.
            // A card made shorter by the band (a 5 x 5 grid) takes its text a
            // step smaller, so it reads as a 5 x 6 grid's does.
            chosen = if (bandDp >= BAND_STEP_DOWN) TEXT_STEPS.getOrElse(TEXT_STEPS.indexOf(style.textScale) - 1) { 90 } else style.textScale
            w = shape.width.coerceAtLeast(FIT_FLOOR_W)
            // A banded card stands in a 5 x 5 grid's tall cell, inset by the band.
            val tall = TALL_CELLS.firstOrNull { it.second == bandDp && bandDp > 0f }?.first ?: 0f
            h = maxOf(shape.height, tall).coerceAtLeast(FIT_FLOOR_H)
        }
        val endDp = rowEnd(shape, cell)
        val start = minOf(chosen, cap)
        var made: Pair<RemoteViews, Int>? = null
        for (step in TEXT_STEPS.filter { it <= start }.reversed().ifEmpty { listOf(start) }) {
            made = buildAt(context, kind, shape, f, app, saved, hour, bandDp, step, endDp) to step
            // A narrow short "Coming up" shows two dates, each read at a glance;
            // hidden before the fit check, so the text is sized for two (owner, 2026-12-15).
            if ((shape in SHORT_UPCOMING) && w < UPCOMING_THREE_W) made.first.setViewVisibility(R.id.up2_col, View.GONE)
            if (WidgetFit.fits(context, made.first, w, h)) return made
        }
        // Not even the smallest step fits (a cell no launcher gives): the
        // smallest, which cuts least.
        return made ?: (buildAt(context, kind, shape, f, app, saved, hour, bandDp, start, endDp) to start)
    }

    /**
     * A card inset by a band takes the phone's corner less the inset, so its
     * corner runs concentric with the cell's: the phone's own radius on a
     * shorter card read rounder than the widgets beside it (owner,
     * 2026-12-15, Galaxy A35). Only the phone's own corners; a corner the
     * user picked is drawn as picked.
     */
    private fun concentric(context: Context, style: WidgetStyle, bandDp: Float): WidgetStyle {
        if (style.step != null || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return style
        val d = context.resources.displayMetrics.density
        val phone = try {
            context.resources.getDimension(android.R.dimen.system_app_widget_background_radius) / d
        } catch (e: Exception) {
            return style
        }
        // A phone whose own corner is nearly square (ColorOS: about 8 dp)
        // takes the rounded corner One UI draws, so the widgets look the same
        // on every phone (owner, 2026-12-15).
        if (phone - bandDp < MIN_PHONE_CORNER) {
            val step = WidgetRadii.DP.indices.minBy { kotlin.math.abs(WidgetRadii.DP[it] - ROUND_FALLBACK_DP) }
            return style.copy(corners = Corners.ROUND, roundness = step * 10)
        }
        if (bandDp <= 0f) return style
        val want = (phone - bandDp).coerceAtLeast(0f)
        val step = WidgetRadii.DP.indices.minBy { kotlin.math.abs(WidgetRadii.DP[it] - want) }
        return style.copy(corners = Corners.ROUND, roundness = step * 10)
    }

    /**
     * The clear space after a one-row card (dp): a row is drawn at most
     * [ROW_CARD_MAX_W] wide, the rest of the cell left see-through, so a
     * 3-column cell (196 dp, Galaxy A35) is not a card half empty on the
     * right (owner, 2026-12-15: "smaller from the right, transparent
     * space"). Only the narrow rows; a wide row has its side card there.
     */
    private fun rowEnd(shape: Shape, cell: SizeF?): Float {
        if (cell == null) return 0f
        // A lone pill is drawn no wider than a pair's half: a 3-column cell
        // on a Galaxy A55 stretched it to 263 dp, wider than the add sheet's
        // preview showed (owner, 2026-12-16).
        if (shape in PILLS) return (cell.width - PILL_MAX_W / hsRatio).coerceAtLeast(0f)
        if (shape !in NARROW_ROWS) return 0f
        return (cell.width - (if (hsRatio < 1f) ROW_CARD_MAX_W_SHRUNK else ROW_CARD_MAX_W) / hsRatio).coerceAtLeast(0f)
    }

    private val PILLS = setOf(Shape.PILL_DATE, Shape.PILL_TIME)

    /** A pill's circle (48 dp in the layout), as large as seen on any grid. */
    private const val PILL_DISC = 48f

    /** Seen dp kept clear round the disc inside a pill, the layout's own start padding. */
    private const val PILL_DISC_INSET = 10f

    /** The smallest disc (seen dp), for a short pill. */
    private const val PILL_DISC_MIN = 40f

    /** The disc size (seen dp) for the pill being built. */
    @Volatile
    private var pillDiscDp = PILL_DISC

    /** A pill's height (dp): a touch shorter than a row card, as One UI's pill sits. */
    private const val PILL_H = 64f

    /** A pill's seen height (dp) on One UI's shrunk 5 x 6 grid: Samsung Calendar's own Today pill measured 77 dp there, and the owner took it a touch shorter (2026-12-16: "slightly less height overall"). */
    private const val PILL_H_SHRUNK = 72f

    /** Band (dp) a pill takes over a row card's on a banded home screen, each side. */
    private const val PILL_BANDED_INSET = 5f

    /** A lone pill's widest (seen dp): Samsung Calendar's own Today pill on a Galaxy A55 (owner, 2026-12-16: "same as Samsung's"). */
    private const val PILL_MAX_W = 168f

    private val UPCOMING_WIDE = setOf(Shape.UPCOMING, Shape.UPCOMING_MID, Shape.UPCOMING_TALL)
    private const val UPCOMING_ASPECT = 0.6f

    /** Below this phone corner (dp) the widgets take [ROUND_FALLBACK_DP] instead. */
    private const val MIN_PHONE_CORNER = 14f
    private const val ROUND_FALLBACK_DP = 20f

    /** A pill's second line: the ink a touch softer, as One UI's own pill (owner, 2026-12-15). */
    private fun pillSecond(ink: Paint): Paint =
        if (ink is Paint.Fixed) Paint.Fixed(ink.light and 0x00FFFFFF or (0xD9 shl 24), ink.dark and 0x00FFFFFF or (0xD9 shl 24)) else ink

    // Not the pills: a pill fills its slot's width (owner, 2026-12-15: a
    // narrower one "looks shrunk"), only a little shorter than the cell.
    private val NARROW_ROWS = setOf(Shape.ROW, Shape.TIME_ROW, Shape.TIME_ROW_N)

    /** The widest a one-row card is drawn: the half of "Date & time" on a Galaxy A35, which reads right. */
    private const val ROW_CARD_MAX_W = 162f

    /** A Galaxy A35's cell per span (c3 196, c4 267, c5 338; one row 97, two 211 dp). */
    private const val SPAN_COL_DP = 71.11f
    private const val SPAN_ROW_DP = 114.13f
    private const val SPAN_EDGE_DP = -17.07f

    /**
     * The box on One UI's shrunk 5 x 6 grid, as seen. A Galaxy A55's screen
     * is 411 dp where the A35's is 384, so the A35's 162 dp box drew a
     * smaller share of it (owner, 2026-12-16: "less width, height and font
     * than the A35"): 174 is the same 42% of the screen.
     */
    private const val ROW_CARD_MAX_W_SHRUNK = 174f

    /** The text step the last [build] settled on (for WidgetFitTest). */
    @Volatile internal var lastStep = 100

    internal fun buildAt(
        context: Context,
        kind: WidgetKind,
        shape: Shape,
        f: TodayFacts,
        app: AppLook,
        saved: WidgetStyle,
        hour: Int,
        bandDp: Float,
        scale: Int,
        endDp: Float = 0f,
    ): RemoteViews {
        val style = concentric(context, saved.drawnAt(isWide(shape)), bandDp)
        val layout = (if (scale == 100) null else WidgetIds.TEXT[scale]?.get(shape.layout)) ?: shape.layout
        val rv = RemoteViews(context.packageName, layout)
        val bandPx = (bandDp * context.resources.displayMetrics.density).toInt()
        rv.setViewPadding(R.id.inset, 0, bandPx, (endDp * context.resources.displayMetrics.density).toInt(), bandPx)
        val look = Look.of(style, app, f, hour).let { l ->
            // A pill on Light is black in dark mode, as One UI's own pills
            // (owner, 2026-12-15: "the colour", beside Samsung's weather pill).
            val bg = l.bg
            if (shape in PILLS && style.background == Background.LIGHT && bg is Paint.Fixed) {
                Look(
                    bgDrawable = l.bgDrawable, bg = Paint.Fixed(bg.light, 0xFF000000.toInt()),
                    ink = l.ink, sub = l.sub, accentText = l.accentText, accent = l.accent,
                    track = l.track, pill = l.pill, pillInk = l.pillInk, icons = l.icons,
                    art = l.art, artTint = l.artTint, follows = l.follows, card = l.card, onAccent = l.onAccent,
                )
            } else l
        }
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

        // The one-row widgets' label (weekday, part of the day) takes the
        // accent; on Daily that is orange at night and soft white on the
        // lighter skies (Sky.LABEL, owner, 2026-12-17).
        val rowLabel = look.accentText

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
        // One UI's 5 x 6 grid shrinks the laid-out view by hsRatio: the
        // circle is drawn that much larger so it is seen at its own size.
        fun discSize(view: Int) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || (hsRatio >= 1f && pillDiscDp == PILL_DISC)) return
            rv.setViewLayoutWidth(view, pillDiscDp / hsRatio, android.util.TypedValue.COMPLEX_UNIT_DIP)
            rv.setViewLayoutHeight(view, pillDiscDp / hsRatio, android.util.TypedValue.COMPLEX_UNIT_DIP)
        }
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
                // Two rows tall, the week is drawn larger (widget_week_tall), its circle with it.
                val tall = shape == Shape.WEEK_ROOMY_T
                if (today) markAt(WidgetIds.WEEK_MARKS[i], if (snug) 17 else if (tall) 28 else 21, look.accent, cell = cell, label = "$shown",
                    labelSp = if (snug) 9.5f else if (tall) 16f else 12.5f, ink = look.onAccent)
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
            Shape.ROW, Shape.ROW_WIDE_S, Shape.ROW_WIDE -> {
                // The weekday in caps over "2 Dec": the month short, so the date
                // runs about as wide as the Time row's "12:59 PM" beside it.
                text(R.id.weekday, f.weekdayName.uppercase(), rowLabel)
                text(R.id.day, "${f.day} ${f.monthShort}", look.ink)
                // The week under the date, today the pill.
                steps(7, if (app.mondayFirst) f.weekday - 1 else f.weekday % 7)
                edge()
                val wide = shape != Shape.ROW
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
                    // Samsung's short row: the card's third line goes, never cut.
                    if (shape == Shape.ROW_WIDE_S) rv.setViewVisibility(R.id.info, View.GONE)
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
                // ...and the days left, so the date keeps its size.
                if (compact) rv.setViewVisibility(R.id.ring_sub, View.GONE)
                art()
            }
            Shape.TODAY_WIDE_S, Shape.TODAY_WIDE, Shape.TODAY_BIG -> {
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
                if (shape == Shape.TODAY_WIDE_S) {
                    rv.setViewVisibility(R.id.ring_sub, View.GONE)
                    rv.setViewVisibility(R.id.ring2_sub, View.GONE)
                }
                art()
            }
            Shape.WEEK, Shape.WEEK_ROOMY, Shape.WEEK_ROOMY_T, Shape.WEEK_WIDE -> {
                text(R.id.weekday, f.weekdayName.uppercase(), look.accentText)
                text(R.id.day, "${f.day}", look.ink)
                if (shape == Shape.WEEK) {
                    text(R.id.info, f.monthName, look.ink)
                } else {
                    text(R.id.info, "${f.monthName} ${f.year}", look.ink)
                    text(R.id.week, "$week · Day ${f.dayOfYear}", look.sub)
                    // The room under the month: how much of the year is left
                    // (owner, 2026-12-15: a wider Date left that space empty).
                    val left = java.util.Calendar.getInstance().getActualMaximum(java.util.Calendar.DAY_OF_YEAR) - f.dayOfYear
                    text(R.id.info2, if (left == 1) "1 day left this year" else "$left days left this year", look.sub)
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
            Shape.PILL_DATE -> {
                // One UI's pill: the day in a circle (the style's track
                // colour), the month in caps and the weekday beside it.
                text(R.id.day, "${f.day}", look.ink)
                tintBackground(R.id.day, look.track)
                text(R.id.month, f.monthShort.uppercase(), look.ink)
                text(R.id.weekday, f.weekdayName, pillSecond(look.ink))
                discSize(R.id.day)
            }
            Shape.PILL_TIME -> {
                // AM/PM in the circle and the bare time beside it (owner,
                // 2026-12-16: "in place of 2h left write am pm, remove it from
                // beside the time"); the widgets redraw on the hour, so noon
                // and midnight turn it. A 24-hour phone has no AM/PM: the
                // circle keeps the hours left today there.
                val part = DayPart.of(hour)
                val h24 = android.text.format.DateFormat.is24HourFormat(context)
                tintBackground(R.id.disc, look.track)
                discSize(R.id.disc)
                if (h24) {
                    val hoursLeft = 24 - Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                    text(R.id.left_n, "${hoursLeft}h", look.ink)
                    text(R.id.left_label, "left", look.sub)
                    rv.setViewVisibility(R.id.left_label, View.VISIBLE)
                } else {
                    val amPm = java.text.DateFormatSymbols.getInstance().amPmStrings[if (hour < 12) 0 else 1]
                    text(R.id.left_n, amPm.uppercase(java.util.Locale.getDefault()), look.ink)
                    rv.setViewVisibility(R.id.left_label, View.GONE)
                }
                paint(R.id.time, look.ink, image = false)
                rv.setViewVisibility(R.id.ampm, View.GONE)
                text(R.id.weekday, part.lowercase(java.util.Locale.ROOT).replaceFirstChar { it.titlecase(java.util.Locale.ROOT) }, pillSecond(look.ink))
            }
            Shape.TIME_TINY, Shape.TIME_ROW_N, Shape.TIME_ROW, Shape.TIME_ROW_WIDE_S, Shape.TIME_ROW_WIDE, Shape.TIME_S, Shape.TIME_SW, Shape.TIME, Shape.TIME_WIDE -> {
                // Today's twin, the time alone: the part of the day where Today
                // has the weekday, the time where it has the date. The time is
                // a TextClock and keeps itself current in the phone's 12- or
                // 24-hour format; a change of that setting comes as TIME_SET,
                // which redraws every widget, and the part of the day is
                // redrawn at its own turns (DayPart, with the sky's alarm).
                val part = DayPart.of(hour)
                val row = shape == Shape.TIME_ROW_N || shape == Shape.TIME_ROW || shape == Shape.TIME_ROW_WIDE_S || shape == Shape.TIME_ROW_WIDE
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
                    val wide = shape == Shape.TIME_ROW_WIDE_S || shape == Shape.TIME_ROW_WIDE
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
                        if (shape == Shape.TIME_ROW_WIDE_S) rv.setViewVisibility(R.id.info, View.GONE)
                    }
                }
                // A Samsung-sized cell drops the AM/PM line, as Today drops its month.
                rv.setViewVisibility(R.id.ampm, if (h24 || shape == Shape.TIME_S || shape == Shape.TIME_ROW_N) View.GONE else View.VISIBLE)
                if (shape == Shape.TIME_S || shape == Shape.TIME_SW || shape == Shape.TIME || shape == Shape.TIME_WIDE) {
                    // The next alarm, in the card where Today has the year: the
                    // same card, its bar kept but invisible, so the two match.
                    card(R.id.card0)
                    rv.setViewVisibility(R.id.ring_box, View.INVISIBLE)
                    rv.setViewVisibility(R.id.ring_text, View.GONE)
                    val (title, sub) = nextAlarm(context, f)
                    text(R.id.ring_title, title, look.ink)
                    text(R.id.ring_sub, sub, look.sub)
                    // Samsung's small square keeps the time its size, as Today keeps its date.
                    if (shape == Shape.TIME_S || shape == Shape.TIME_SW) rv.setViewVisibility(R.id.ring_sub, View.GONE)
                }
            }
            Shape.UPCOMING_SS, Shape.UPCOMING_S, Shape.UPCOMING, Shape.UPCOMING_MID, Shape.UPCOMING_STACK_S, Shape.UPCOMING_STACK_MN, Shape.UPCOMING_STACK_M, Shape.UPCOMING_STACK_N, Shape.UPCOMING_STACK, Shape.UPCOMING_TALL -> {
                // Soonest first.
                val rows = MyDates.comingUp(context, f).sortedBy { it.days }
                if (shape != Shape.UPCOMING_S && shape != Shape.UPCOMING_SS) {
                    // This month, your dates in their colours, today circled;
                    // the next four beside it.
                    text(R.id.month, f.monthName.uppercase(), look.accentText)
                    if (shape in SHORT_UPCOMING) {
                        // This week large: today circled in today's date colour,
                        // your dates as dots under their numbers.
                        weekStrip()
                        val wd = TodayFacts.weekdayOf(TodayFacts.epochDay(f.year, f.month, f.day))
                        val idx = if (app.mondayFirst) wd - 1 else wd % 7
                        val todayRow = rows.firstOrNull { it.days == 0 }
                        markAt(WidgetIds.WEEK_MARKS[idx], 32, if (todayRow != null) colourOf(todayRow) else look.accent,
                            bottom = 10, cell = WidgetIds.WEEK_DAYS[idx], label = "${f.day}", labelSp = 17f,
                            ink = if (todayRow != null) Paint.Fixed(0xFFFFFFFF.toInt()) else look.onAccent)
                        for (row in rows) {
                            val at = idx + row.days
                            if (row.days < 1 || at > 6) continue
                            markAt(WidgetIds.WEEK_MARKS[at], 5, colourOf(row), top = 30)
                        }
                    } else {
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
                        when (shape) { Shape.UPCOMING -> 17; Shape.UPCOMING_STACK, Shape.UPCOMING_STACK_N, Shape.UPCOMING_STACK_S -> 21; else -> 21 },
                        if (todayRow != null) colourOf(todayRow) else look.accent,
                        bottom = 4,
                        cell = WidgetIds.CELLS[todayAt],
                        label = "${f.day}",
                        labelSp = 0.88f * when (shape) { Shape.UPCOMING -> 11f; Shape.UPCOMING_MID -> 12f; Shape.UPCOMING_STACK, Shape.UPCOMING_STACK_N, Shape.UPCOMING_STACK_S -> 15f; else -> 14f },
                        ink = if (todayRow != null) Paint.Fixed(0xFFFFFFFF.toInt()) else look.onAccent,
                    )
                    for (row in rows) {
                        if (row.days !in 1..left) continue
                        // The number sits lifted; a small dot in the room under it.
                        markAt(WidgetIds.MARKS[offset + f.day - 1 + row.days], 4, colourOf(row), top = 14)
                    }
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
                    // Samsung's short row: the numbers alone, so nothing is cut.
                    if (shape == Shape.UPCOMING_SS) for (id in WidgetIds.STRIP_HEADS) rv.setViewVisibility(id, View.GONE)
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
        if (kind != WidgetKind.TIME && kind != WidgetKind.PILL_TIME) rv.setContentDescription(android.R.id.background, spoken(context, kind, f))
        // The Time widget opens the phone's clock, as One UI's own clock
        // widget does; the others open this app.
        rv.setOnClickPendingIntent(android.R.id.background, if (kind == WidgetKind.TIME || kind == WidgetKind.PILL_TIME) openClock(context) else openApp(context))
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
