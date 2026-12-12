package com.blessing.dates

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import org.json.JSONArray
import java.util.Calendar
import java.util.Locale

/**
 * "My dates" on the native side: the reminders and the Coming up widget's
 * personal rows. Dart owns the list (lib/logic/my_dates.dart) and writes it
 * as JSON to "flutter.my_dates"; this reads the same JSON and never writes it.
 *
 * Reminders fire at 9:00 in the morning, on the day or 1 or 7 days before.
 * A reminder missed while the phone was off is still shown later that same
 * day; one from an earlier day is not (it would arrive as stale news).
 * Each one is posted once, remembered by date id and occurrence.
 */
object MyDates {

    data class Saved(
        val id: String,
        val name: String,
        val y: Int,
        val m: Int,
        val d: Int,
        val yearly: Boolean,
        /** Days before; -1 is no reminder. */
        val remind: Int,
    )

    /** A reminder to show: the date, and the occurrence it is for. */
    data class Due(val date: Saved, val occurrence: Long)

    const val DATES_KEY = "flutter.my_dates"
    const val HOLIDAYS_KEY = "flutter.holidays"
    const val HOLIDAY_LIST_KEY = "flutter.holiday_list"

    /** 9:00 in the morning, in minutes. */
    const val FIRE_MINUTE = 9 * 60

    private const val CHANNEL = "date_reminders"
    private const val ALARM_CODE = 4242
    private const val STATE = "my_dates_native"
    private const val POSTED = "posted"

    // ───────────────────────────── pure rules (MyDatesTest)

    /** Dart's JSON; a damaged entry is skipped, never the whole list. */
    fun parse(json: String?): List<Saved> {
        if (json.isNullOrEmpty()) return emptyList()
        val arr = try {
            JSONArray(json)
        } catch (e: Exception) {
            return emptyList()
        }
        val out = ArrayList<Saved>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id", "")
            val name = o.optString("name", "")
            val y = o.optInt("y", 0)
            val m = o.optInt("m", 0)
            val d = o.optInt("d", 0)
            if (id.isEmpty() || name.isEmpty() || m !in 1..12 || y == 0) continue
            if (d !in 1..TodayFacts.daysInMonth(y, m)) continue
            val remind = o.optInt("remind", -1).let { if (it in setOf(0, 1, 7)) it else -1 }
            out.add(Saved(id, name, y, m, d, o.optBoolean("yearly", false), remind))
        }
        return out
    }

    /** The date in [year]; 29 February falls on the 28th in a common year. */
    fun inYear(s: Saved, year: Int): Long {
        val day = if (s.m == 2 && s.d == 29 && !TodayFacts.isLeapYear(year)) 28 else s.d
        return TodayFacts.epochDay(year, s.m, day)
    }

    /** The occurrence on or after [today] (an epoch day), or null if past. */
    fun next(s: Saved, today: Long, year: Int): Long? {
        if (!s.yearly) return TodayFacts.epochDay(s.y, s.m, s.d).takeIf { it >= today }
        val thisYear = inYear(s, year)
        return if (thisYear >= today) thisYear else inYear(s, year + 1)
    }

    /**
     * What to post now, and the epoch minute of the next reminder (null: none).
     * [minute] is minutes since midnight now; [posted] holds "id@occurrence".
     */
    fun plan(
        list: List<Saved>,
        today: Long,
        year: Int,
        minute: Int,
        posted: Set<String>,
    ): Pair<List<Due>, Long?> {
        val due = ArrayList<Due>()
        var nextAt: Long? = null
        for (s in list) {
            if (s.remind < 0) continue
            // This year's and the next occurrence, so a reminder a week before
            // early January is found in late December.
            val occ = listOfNotNull(next(s, today, year), next(s, today, year)?.let { o ->
                if (s.yearly) inYear(s, yearOf(o) + 1) else null
            })
            for (o in occ) {
                val fireDay = o - s.remind
                val key = "${s.id}@$o"
                if (fireDay == today && minute >= FIRE_MINUTE) {
                    if (key !in posted) due.add(Due(s, o))
                } else if (fireDay > today || (fireDay == today && minute < FIRE_MINUTE)) {
                    val at = fireDay * 24 * 60 + FIRE_MINUTE
                    if (nextAt == null || at < nextAt) nextAt = at
                }
            }
        }
        return due to nextAt
    }

    /** "Today", "Tomorrow · Sat, 12 Mar", "In 7 days · Sat, 12 Mar". */
    fun body(s: Saved, occurrence: Long, today: Long): String {
        val days = (occurrence - today).toInt()
        val turns = if (s.yearly) yearOf(occurrence) - s.y else 0
        val turning = if (turns > 0) " · turns $turns" else ""
        return when (days) {
            0 -> "Today$turning"
            1 -> "Tomorrow · ${shortDate(occurrence)}$turning"
            else -> "In $days days · ${shortDate(occurrence)}$turning"
        }
    }

    /** The saved date coming soonest, with its occurrence; null if none. */
    fun soonest(list: List<Saved>, today: Long, year: Int): Pair<Saved, Long>? =
        list.mapNotNull { s -> next(s, today, year)?.let { s to it } }
            .minWithOrNull(compareBy<Pair<Saved, Long>> { it.second }.thenBy { it.first.name.lowercase(Locale.ROOT) })

    /** The holiday list Dart writes ("2026-11-08|Diwali" lines): the next one. */
    fun nextHoliday(lines: String?, today: Long): Pair<String, Long>? {
        if (lines.isNullOrEmpty()) return null
        var best: Pair<String, Long>? = null
        for (line in lines.split('\n')) {
            val bar = line.indexOf('|')
            if (bar != 10) continue
            val parts = line.substring(0, 10).split('-')
            val y = parts.getOrNull(0)?.toIntOrNull() ?: continue
            val m = parts.getOrNull(1)?.toIntOrNull() ?: continue
            val d = parts.getOrNull(2)?.toIntOrNull() ?: continue
            if (m !in 1..12 || d !in 1..TodayFacts.daysInMonth(y, m)) continue
            val e = TodayFacts.epochDay(y, m, d)
            if (e >= today && (best == null || e < best.second)) best = line.substring(11) to e
        }
        return best
    }

    /**
     * The widget's four "Coming up" rows: as the Today tab, the next holiday
     * (when on) takes the month's place and the user's soonest date the leap
     * day's. Each row carries its own icon and colour.
     */
    fun comingUp(context: Context, f: TodayFacts): List<TodayFacts.Upcoming> {
        val p = context.getSharedPreferences(AppLook.FLUTTER_PREFS, Context.MODE_PRIVATE)
        val today = TodayFacts.epochDay(f.year, f.month, f.day)
        val personal = mutableListOf<TodayFacts.Upcoming>()
        try {
            for (s in parse(p.getString(DATES_KEY, null))) {
                val e = next(s, today, f.year) ?: continue
                personal += TodayFacts.Upcoming(
                    s.name,
                    (e - today).toInt(),
                    if (s.yearly) R.drawable.wi_cake else R.drawable.wi_flag,
                    if (s.yearly) YEARLY_COLOUR else ONCE_COLOUR,
                )
            }
            if (holidaysOn(context)) {
                nextHoliday(p.getString(HOLIDAY_LIST_KEY, null), today)?.let { (name, e) ->
                    personal += TodayFacts.Upcoming(name, (e - today).toInt(), R.drawable.wi_flag, HOLIDAY_COLOUR)
                }
            }
        } catch (e: Exception) {
            // A widget is never worth a crash: the plain rows stand.
        }
        // On a weekend the next one is a week (Saturday) or six days (Sunday) off.
        return merge(personal, f.comingUp, nextWeekend = if (f.weekday >= TodayFacts.SATURDAY) 13 - f.weekday else 0)
    }

    /**
     * The widget's four rows, as the Today tab's Coming up list: the user's
     * own dates and the next holiday first, New Year, then the plain
     * countdowns only to fill the space. A weekend that is already here is
     * not "coming up", so it never takes a row.
     */
    fun merge(
        personal: List<TodayFacts.Upcoming>,
        plain: List<TodayFacts.Upcoming>,
        nextWeekend: Int = 0,
    ): List<TodayFacts.Upcoming> {
        val icons = intArrayOf(R.drawable.wi_weekend, R.drawable.wi_month, R.drawable.wi_new_year, R.drawable.wi_leap)
        val colours = intArrayOf(0xFFF08A1D.toInt(), 0xFF1E7BF2.toInt(), NEW_YEAR_COLOUR, 0xFF6A4CF5.toInt())
        val filled = plain.mapIndexed { i, r ->
            r.copy(icon = if (r.icon != 0) r.icon else icons[i], colour = if (r.colour != 0) r.colour else colours[i])
        }
        // plain is (weekend, next month, New Year, leap day).
        val newYear = filled[2]
        // In December "January" is New Year again: one row says it.
        val weekend = if (filled[0].days == 0 && nextWeekend > 0) filled[0].copy(days = nextWeekend) else filled[0]
        val fillers = listOf(weekend, filled[1], filled[3]).filter { it.days > 0 && it.days != newYear.days }
        val mine = personal.sortedWith(compareBy<TodayFacts.Upcoming> { it.days }.thenBy { it.label.lowercase(Locale.ROOT) })
        // Five: when one is today the header names it and four still count down.
        // Real dates first, soonest first, so the big figure is never a
        // weekend while a birthday or holiday is coming; fillers after.
        val real = (mine + newYear).sortedWith(compareBy<TodayFacts.Upcoming> { it.days }.thenBy { it.label.lowercase(Locale.ROOT) })
        return (real + fillers.sortedBy { it.days }).take(5)
    }

    /** Dart's default: on for a phone set to India, until the user chooses. */
    fun holidaysOn(context: Context): Boolean {
        val p = context.getSharedPreferences(AppLook.FLUTTER_PREFS, Context.MODE_PRIVATE)
        return try {
            if (p.contains(HOLIDAYS_KEY)) p.getBoolean(HOLIDAYS_KEY, false)
            else Locale.getDefault().country == "IN"
        } catch (e: ClassCastException) {
            false
        }
    }

    const val YEARLY_COLOUR = 0xFFE5407F.toInt()
    const val ONCE_COLOUR = 0xFF14A37F.toInt()
    const val HOLIDAY_COLOUR = 0xFF1E7BF2.toInt()
    const val NEW_YEAR_COLOUR = 0xFF6A4CF5.toInt()

    private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    private val DAYS = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

    private fun civil(e: Long): Triple<Int, Int, Int> {
        // Howard Hinnant's civil_from_days, the inverse of TodayFacts.epochDay.
        val z = e + 719468
        val era = Math.floorDiv(z, 146097L)
        val doe = z - era * 146097
        val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
        val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
        val mp = (5 * doy + 2) / 153
        val d = (doy - (153 * mp + 2) / 5 + 1).toInt()
        val m = (if (mp < 10) mp + 3 else mp - 9).toInt()
        val y = (yoe + era * 400 + if (m <= 2) 1 else 0).toInt()
        return Triple(y, m, d)
    }

    fun yearOf(e: Long): Int = civil(e).first

    fun shortDate(e: Long): String {
        val (_, m, d) = civil(e)
        return "${DAYS[TodayFacts.weekdayOf(e) - 1]}, $d ${MONTHS[m - 1]}"
    }

    // ───────────────────────────── on the phone

    /**
     * Posts what is due and books the next reminder. Run whenever the list
     * may have changed or the clock moved: the app saving, a reboot, an
     * update, a time or zone change, and the reminder alarm itself.
     */
    fun run(context: Context) {
        try {
            val p = context.getSharedPreferences(AppLook.FLUTTER_PREFS, Context.MODE_PRIVATE)
            val list = parse(p.getString(DATES_KEY, null))
            val c = Calendar.getInstance()
            val year = c.get(Calendar.YEAR)
            val today = TodayFacts.epochDay(year, c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
            val minute = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
            val state = context.getSharedPreferences(STATE, Context.MODE_PRIVATE)
            val posted = state.getStringSet(POSTED, emptySet())!!.toMutableSet()
            val (due, nextAt) = plan(list, today, year, minute, posted)
            if (due.isNotEmpty() && canPost(context)) {
                for (d in due) {
                    post(context, d, today)
                    posted.add("${d.date.id}@${d.occurrence}")
                }
            }
            // Forget occurrences more than a month gone.
            posted.removeAll { it.substringAfterLast('@').toLongOrNull()?.let { o -> o < today - 31 } ?: true }
            state.edit().putStringSet(POSTED, posted).apply()
            book(context, nextAt)
        } catch (e: Exception) {
            // A reminder is never worth a crash; the next run heals it.
        }
    }

    fun canPost(context: Context): Boolean {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return false
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        return if (Build.VERSION.SDK_INT >= 24) nm.areNotificationsEnabled() else true
    }

    private fun book(context: Context, nextAt: Long?) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(
            context,
            ALARM_CODE,
            Intent(context, ReminderReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (nextAt == null) {
            am.cancel(pi)
            return
        }
        // The epoch minute is a wall-clock time: read it in the phone's zone.
        val (y, m, d) = civil(Math.floorDiv(nextAt, 24L * 60))
        val minute = Math.floorMod(nextAt, 24L * 60).toInt()
        val at = Calendar.getInstance().apply {
            clear()
            set(y, m - 1, d, minute / 60, minute % 60, 0)
        }.timeInMillis
        // On time where the user already allows exact alarms (the icon's
        // midnight turn asks nothing either); otherwise within minutes.
        val exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        try {
            if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    private fun post(context: Context, due: Due, today: Long) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Date reminders", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Reminders you set for your dates"
                },
            )
        }
        val s = due.date
        val open = PendingIntent.getActivity(
            context,
            s.id.hashCode(),
            Launch.intent(context, "date:${s.id}"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        @Suppress("DEPRECATION")
        val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(context, CHANNEL) else Notification.Builder(context)
        b.setSmallIcon(if (s.yearly) R.drawable.wi_cake else R.drawable.wi_flag)
            .setColor(if (s.yearly) YEARLY_COLOUR else ONCE_COLOUR)
            .setContentTitle(s.name)
            .setContentText(body(s, due.occurrence, today))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_REMINDER)
        nm.notify("reminder", s.id.hashCode(), b.build())
    }
}

/** The reminder alarm: post what is due, book the next. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        MyDates.run(context)
    }
}
