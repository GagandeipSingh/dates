package com.blessing.dates

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log

/**
 * Redraws every widget when the home-screen grid changes.
 *
 * ColorOS sends a widget nothing when the user switches the grid (5 x 5 to
 * 5 x 6): no resize, no update. The widget kept the drawing made for the old
 * cells until something else redrew it, so pills overflowed and cards drew
 * cramped (Oppo CPH2119, 2026-12-15). The launcher does publish the grid
 * (Settings.System layout_cellcount_x / _y), so a content-trigger job watches
 * those two values and redraws; HomeWidgets.gridFixed then scales each
 * widget's stale sizes to the new grid. A content-trigger job fires once, so
 * it books itself again every time it runs. Costs nothing on a launcher that
 * never writes those keys.
 */
class GridWatchJob : JobService() {

    override fun onStartJob(params: JobParameters): Boolean {
        HomeWidgets.refreshAll(this)
        // The launcher may still be laying the new grid out: draw again once it has.
        val handler = Handler(Looper.getMainLooper())
        handler.postDelayed({ HomeWidgets.refreshAll(this) }, 1500L)
        handler.postDelayed({
            HomeWidgets.refreshAll(this)
            schedule(this)
            jobFinished(params, false)
        }, 4000L)
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        schedule(this)
        return false
    }

    companion object {
        private const val JOB_ID = 7301

        /** Books the watch if it is not booked. Never throws. */
        fun ensure(context: Context) {
            try {
                val js = context.getSystemService(JobScheduler::class.java) ?: return
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && js.getPendingJob(JOB_ID) != null) return
                schedule(context)
            } catch (e: Exception) {
                Log.w("DatesWidgets", "grid watch not booked", e)
            }
        }

        private fun schedule(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return
            try {
                val js = context.getSystemService(JobScheduler::class.java) ?: return
                val b = JobInfo.Builder(JOB_ID, ComponentName(context, GridWatchJob::class.java))
                for (key in listOf("layout_cellcount_x", "layout_cellcount_y"))
                    b.addTriggerContentUri(JobInfo.TriggerContentUri(Settings.System.getUriFor(key), 0))
                b.setTriggerContentUpdateDelay(300L)
                b.setTriggerContentMaxDelay(1500L)
                js.schedule(b.build())
            } catch (e: Exception) {
                Log.w("DatesWidgets", "grid watch not booked", e)
            }
        }
    }
}
