package com.blessing.dates

import android.app.ActivityManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.AdaptiveIconDrawable
import android.util.Log
import android.widget.RemoteViews
import java.util.Calendar

/**
 * "Date icon": a 1 x 1 widget that looks like the app's icon and shows
 * today's weekday and date, with the app's name under it.
 *
 * It exists for the home screens where the launcher icon itself cannot
 * follow the date (DateIcon.FOLLOWING_HOMES): Xiaomi's and vivo's home
 * screens move or delete an icon whose launcher entry is switched, so the
 * app keeps a fixed icon there. A widget is drawn by this app, so it turns
 * over at midnight on every home screen, with no switch at all.
 *
 * Drawn from the same per-date icons the launcher entries use
 * (tool/date_icons.py), masked to the phone's own icon shape by
 * AdaptiveIconDrawable. Redrawn with the other widgets (HomeWidgets.refreshAll)
 * by the midnight alarm, a reboot, an update and a clock or time-zone change.
 */
class IconWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) draw(context, manager, id)
    }

    /** The first one placed: make sure the midnight alarm is booked. */
    override fun onEnabled(context: Context) {
        DateIcon.update(context, switchIcon = false)
    }

    override fun onDisabled(context: Context) {
        DateIcon.update(context, switchIcon = false)
    }

    companion object {
        private const val TAG = "IconWidget"

        /** The tile's corner, as a share of its width (a launcher's squircle). */
        private const val CORNER = 0.26f

        /** Redraws every Date icon widget. Never throws. */
        fun refreshAll(context: Context) {
            try {
                val manager = AppWidgetManager.getInstance(context) ?: return
                for (id in manager.getAppWidgetIds(ComponentName(context, IconWidget::class.java))) {
                    draw(context, manager, id)
                }
            } catch (e: Exception) {
                Log.w(TAG, "icon widget refresh failed", e)
            }
        }

        /** Whether any Date icon widget is on a home screen. */
        fun placed(context: Context): Boolean = try {
            AppWidgetManager.getInstance(context)
                ?.getAppWidgetIds(ComponentName(context, IconWidget::class.java))
                ?.isNotEmpty() == true
        } catch (e: Exception) {
            false
        }

        fun draw(context: Context, manager: AppWidgetManager, id: Int) {
            try {
                val rv = RemoteViews(context.packageName, R.layout.widget_icon)
                val cal = Calendar.getInstance()
                todaysIcon(context, cal)?.let { rv.setImageViewBitmap(R.id.icon, it) }
                rv.setContentDescription(
                    R.id.icon,
                    android.text.format.DateFormat.format("EEEE d MMMM", cal).toString(),
                )
                rv.setOnClickPendingIntent(R.id.root, openApp(context))
                manager.updateAppWidget(id, rv)
            } catch (e: Exception) {
                Log.w(TAG, "icon widget draw failed", e)
            }
        }

        /**
         * Today's launcher icon as a bitmap, masked to the phone's icon
         * shape, at the launcher's icon size.
         */
        fun todaysIcon(context: Context, cal: Calendar): Bitmap? {
            val res = context.packageManager.getActivityInfo(
                ComponentName(context.packageName, DateIcon.aliasFor(cal)),
                PackageManager.MATCH_DISABLED_COMPONENTS,
            ).icon
            if (res == 0) return null
            val drawable = context.getDrawable(res) ?: return null
            val size = context.getSystemService(ActivityManager::class.java)
                ?.launcherLargeIconSize?.takeIf { it > 0 } ?: 192
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            if (drawable is AdaptiveIconDrawable) {
                // Masked here, not by the system mask: that mask is the
                // phone's default (a near-square on ColorOS), while home
                // screens draw their own rounded tile. A rounded square with
                // a quarter-width corner sits closest to the launcher icons
                // beside it. The layers are 108 dp of which 72 show, so they
                // are drawn 1.5x the tile, centred.
                val r = size * CORNER
                canvas.clipPath(Path().apply {
                    addRoundRect(RectF(0f, 0f, size.toFloat(), size.toFloat()), r, r, Path.Direction.CW)
                })
                val out = size / 4
                for (layer in listOfNotNull(drawable.background, drawable.foreground)) {
                    layer.setBounds(-out, -out, size + out, size + out)
                    layer.draw(canvas)
                }
            } else {
                drawable.setBounds(0, 0, size, size)
                drawable.draw(canvas)
            }
            return bmp
        }

        private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
            context,
            21,
            Intent(context, DatesActivity::class.java)
                .setAction(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
