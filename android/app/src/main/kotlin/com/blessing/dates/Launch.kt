package com.blessing.dates

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.os.Build

/**
 * Opening the app AT something: a long-press shortcut on the app icon ("Add a
 * date", "Holidays", "Age", "Between dates") or a reminder's notification
 * (that date). Each goes through DateEntryActivity like the icon itself, so
 * the task and Recents behave exactly as a normal launch; the request rides
 * along as one checked word and waits here until Dart takes it.
 *
 * The shortcuts are dynamic rather than in the manifest: the launcher entry
 * changes every day (DateIcon), and a manifest shortcut belongs to one entry.
 * A dynamic one belongs to the app, so every daily icon shows it.
 */
object Launch {
    const val EXTRA = "com.blessing.dates.OPEN"

    /** What may be asked for. Anything else is dropped unread. */
    private val PLAIN = setOf("add", "holidays", "age", "between")
    private val DATE = Regex("date:[0-9a-z]{1,24}")

    fun valid(open: String?): String? =
        open?.takeIf { it in PLAIN || DATE.matches(it) }

    /** Waiting for Dart: set by DateEntryActivity, taken once. */
    @Volatile
    var pending: String? = null

    /** Set by the activity: sends a request straight to a running Dart. */
    @Volatile
    var deliver: ((String) -> Unit)? = null

    fun take(): String? = pending.also { pending = null }

    fun request(open: String) {
        val d = deliver
        if (d != null) d(open) else pending = open
    }

    fun intent(context: Context, open: String): Intent =
        Intent(context, DateEntryActivity::class.java)
            .setAction(Intent.ACTION_VIEW)
            .putExtra(EXTRA, open)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /**
     * Publishes the long-press shortcuts (Android 7.1+), on the launcher
     * entry that is on now. Android removes dynamic shortcuts whose entry is
     * switched off, so this runs at start and after every icon switch
     * (DateIcon.apply). Cheap.
     */
    fun publishShortcuts(context: Context) {
        if (Build.VERSION.SDK_INT < 25) return
        try {
            val sm = context.getSystemService(ShortcutManager::class.java) ?: return
            val entry = context.packageManager.queryIntentActivities(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(context.packageName),
                0,
            ).firstOrNull()?.activityInfo?.let { ComponentName(context.packageName, it.name) } ?: return
            fun make(id: String, rank: Int, short: String, long: String, icon: Int) =
                ShortcutInfo.Builder(context, id)
                    .setActivity(entry)
                    .setShortLabel(short)
                    .setLongLabel(long)
                    .setIcon(Icon.createWithResource(context, icon))
                    .setRank(rank)
                    .setIntent(intent(context, id))
                    .build()
            sm.dynamicShortcuts = listOf(
                make("add", 0, "Add a date", "Add a date", R.drawable.sc_add),
                make("holidays", 1, "Holidays", "Holidays", R.drawable.sc_holidays),
                make("age", 2, "Age", "Age calculator", R.drawable.sc_age),
                make("between", 3, "Between dates", "Between dates", R.drawable.sc_between),
            )
        } catch (e: Exception) {
            // A launcher that refuses shortcuts: the app works as before.
        }
    }
}
