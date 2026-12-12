package com.blessing.dates

import java.text.NumberFormat
import java.util.Locale

/**
 * What the Today widget says about a date: the same facts, in the same
 * words, as the app's Today tab (lib/ui/home.dart) and the same rules as
 * lib/logic/date_math.dart. Plain Kotlin with no Android calls, so every
 * rule is unit-tested on the JVM (TodayFactsTest), and on whole dates only:
 * the date maths counts days, never milliseconds, so a 23- or 25-hour day
 * (a clock change) can never put a count one off.
 *
 * English, like the app: every word on the Today tab is English, and the
 * widget must read as the same product.
 */
class TodayFacts(val year: Int, val month: Int, val day: Int, mondayFirst: Boolean) {

    /** 1 = Monday .. 7 = Sunday, as Dart's DateTime.weekday. */
    val weekday: Int = weekdayOf(epochDay(year, month, day))

    val week: Int = weekOfYear(year, month, day, mondayFirst)
    val dayOfYear: Int = dayOfYear(year, month, day)
    val daysInYear: Int = daysInYear(year)
    val daysLeftInYear: Int = daysInYear - dayOfYear
    val daysLeftInMonth: Int = daysInMonth(year, month) - day

    /** The Today tab's year ring: the day itself counted as done. */
    val yearPercent: Int = Math.round(dayOfYear * 100.0 / daysInYear).toInt()
    val yearProgress: Double = dayOfYear.toDouble() / daysInYear

    val weekdayName: String get() = WEEKDAYS[weekday - 1]
    val weekdayShort: String get() = WEEKDAYS[weekday - 1].take(3)
    val monthName: String get() = MONTHS[month - 1]
    val monthShort: String get() = MONTHS[month - 1].take(3)

    /** "1 December 2026", the Today card's headline (DateFormat('d MMMM y')). */
    val longDate: String get() = "$day $monthName $year"

    /** "1 December", for a widget too narrow for the year. */
    val dayMonth: String get() = "$day $monthName"

    /** "Week 49 · Day 335 of 365", the Today card's first line. */
    val weekLine: String get() = "Week $week  ·  Day $dayOfYear of $daysInYear"

    /** The Today card's second line, word for word. */
    val weekendLine: String
        get() {
            val toWeekend = Math.floorMod(SATURDAY - weekday, 7)
            return when {
                weekday >= SATURDAY -> "It is the weekend"
                toWeekend == 1 -> "The weekend starts tomorrow"
                else -> "The weekend is $toWeekend days away"
            }
        }

    /**
     * The weekend line on a widget, where a column is half a phone wide:
     * the same fact as [weekendLine] in fewer words.
     */
    val weekendShort: String
        get() {
            val toWeekend = Math.floorMod(SATURDAY - weekday, 7)
            return when {
                weekday >= SATURDAY -> "It's the weekend"
                toWeekend == 1 -> "Weekend starts tomorrow"
                else -> "Weekend in $toWeekend days"
            }
        }

    /** "30 days left" under the year bar, as the year ring says it. */
    val yearLeftLine: String get() = "${n(daysLeftInYear)} ${if (daysLeftInYear == 1) "day" else "days"} left"

    /** One "Coming up" row: what it is and how many days away (0 = today). */
    data class Upcoming(
        val label: String,
        val days: Int,
        /** A personal row's own icon and colour (MyDates.comingUp); 0 keeps the slot's. */
        val icon: Int = 0,
        val colour: Int = 0,
    ) {
        /** "Today", "1 day", "31 days", as the Today tab's cards. */
        val count: String get() = if (days == 0) "Today" else "${n(days)} ${if (days == 1) "day" else "days"}"
    }

    /** The Today tab's "Coming up" cards, in its order. */
    val comingUp: List<Upcoming>
        get() {
            val today = epochDay(year, month, day)
            val weekend = if (weekday >= SATURDAY) 0 else SATURDAY - weekday
            val nextMonthYear = if (month == 12) year + 1 else year
            val nextMonth = if (month == 12) 1 else month + 1
            return listOf(
                Upcoming("Weekend", weekend),
                Upcoming(MONTHS[nextMonth - 1], (epochDay(nextMonthYear, nextMonth, 1) - today).toInt()),
                Upcoming("New Year", (epochDay(year + 1, 1, 1) - today).toInt()),
                Upcoming("Leap day", (nextLeapDay(year, month, day) - today).toInt()),
            )
        }

    /** What TalkBack reads for the whole widget. */
    val spoken: String get() = "$weekdayName, $longDate. Week $week. $weekendLine."

    companion object {
        const val SATURDAY = 6

        val WEEKDAYS = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
        val MONTHS = listOf(
            "January", "February", "March", "April", "May", "June",
            "July", "August", "September", "October", "November", "December",
        )

        /** The app's figures: "1,234" (NumberFormat.decimalPattern, en). */
        fun n(v: Int): String = NumberFormat.getIntegerInstance(Locale.US).format(v)

        fun isLeapYear(y: Int): Boolean = (y % 4 == 0 && y % 100 != 0) || y % 400 == 0

        fun daysInMonth(y: Int, m: Int): Int =
            intArrayOf(31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31)[m - 1] +
                if (m == 2 && isLeapYear(y)) 1 else 0

        fun daysInYear(y: Int): Int = if (isLeapYear(y)) 366 else 365

        /**
         * Days since 1970-01-01 of a proleptic Gregorian date (Howard
         * Hinnant's days_from_civil). Whole-date arithmetic needs no zone.
         */
        fun epochDay(y: Int, m: Int, d: Int): Long {
            val yy = (if (m <= 2) y - 1 else y).toLong()
            val era = Math.floorDiv(yy, 400L)
            val yoe = yy - era * 400
            val mp = (m + 9) % 12
            val doy = (153 * mp + 2) / 5 + d - 1
            val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
            return era * 146097 + doe - 719468
        }

        /** The date of an epoch day, as (year, month, day). */
        fun civil(epochDay: Long): Triple<Int, Int, Int> {
            val z = epochDay + 719468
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

        /** 1 = Monday .. 7 = Sunday. 1970-01-01 was a Thursday. */
        fun weekdayOf(epochDay: Long): Int = Math.floorMod(epochDay + 3, 7L).toInt() + 1

        fun dayOfYear(y: Int, m: Int, d: Int): Int = (epochDay(y, m, d) - epochDay(y, 1, 1)).toInt() + 1

        /**
         * date_math.dart's weekOfYear. Monday first is ISO 8601 (week 1
         * holds the year's first Thursday, so 29 Dec can be week 1 and
         * 1 Jan week 53). Sunday first is the US rule (week 1 holds 1 Jan).
         */
        fun weekOfYear(y: Int, m: Int, d: Int, mondayFirst: Boolean): Int {
            val x = epochDay(y, m, d)
            if (mondayFirst) {
                val thursday = x + (4 - weekdayOf(x))
                val (ty, tm, td) = civil(thursday)
                return (dayOfYear(ty, tm, td) - 1) / 7 + 1
            }
            val offset = weekdayOf(epochDay(y, 1, 1)) % 7 // Sunday -> 0
            return (dayOfYear(y, m, d) - 1 + offset) / 7 + 1
        }

        /** The next 29 February on or after the date, as an epoch day. */
        fun nextLeapDay(y: Int, m: Int, d: Int): Long {
            val from = epochDay(y, m, d)
            var year = y
            while (true) {
                if (isLeapYear(year)) {
                    val leap = epochDay(year, 2, 29)
                    if (leap >= from) return leap
                }
                year++
            }
        }
    }
}
