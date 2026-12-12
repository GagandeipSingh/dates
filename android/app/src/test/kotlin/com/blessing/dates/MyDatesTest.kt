package com.blessing.dates

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** MyDates' pure rules: the JSON Dart writes, occurrences, and the reminder plan. */
class MyDatesTest {
    private fun e(y: Int, m: Int, d: Int) = TodayFacts.epochDay(y, m, d)

    private fun saved(
        y: Int, m: Int, d: Int,
        yearly: Boolean = true,
        remind: Int = 0,
        id: String = "a",
        name: String = "Mom",
    ) = MyDates.Saved(id, name, y, m, d, yearly, remind)

    @Test fun parsesDartJsonAndSkipsDamage() {
        val json = """[{"id":"a","name":"Mom","y":1960,"m":3,"d":12,"yearly":true,"remind":1},
            {"id":"b","name":"Bad","y":2026,"m":2,"d":30,"yearly":false,"remind":0},
            {"id":"c","name":"Trip","y":2027,"m":1,"d":5,"yearly":false,"remind":9},
            "junk"]"""
        val l = MyDates.parse(json)
        assertEquals(listOf("a", "c"), l.map { it.id })
        assertEquals(1, l[0].remind)
        assertEquals(-1, l[1].remind) // not a choice the app offers: off
        assertEquals(emptyList<MyDates.Saved>(), MyDates.parse("not json"))
        assertEquals(emptyList<MyDates.Saved>(), MyDates.parse(null))
    }

    @Test fun yearlyRollsOverAndLeapDayFallsOn28th() {
        val s = saved(2000, 2, 29)
        assertEquals(e(2027, 2, 28), MyDates.next(s, e(2026, 12, 12), 2026))
        assertEquals(e(2028, 2, 29), MyDates.next(s, e(2027, 3, 1), 2027))
        val oneOff = saved(2026, 12, 1, yearly = false)
        assertNull(MyDates.next(oneOff, e(2026, 12, 12), 2026))
        assertEquals(e(2026, 12, 12), MyDates.next(saved(1990, 12, 12), e(2026, 12, 12), 2026))
    }

    @Test fun reminderBeforeNineIsBookedAfterNineIsPosted() {
        val s = saved(1990, 12, 12, remind = 0)
        val today = e(2026, 12, 12)
        val (due1, next1) = MyDates.plan(listOf(s), today, 2026, 8 * 60, emptySet())
        assertTrue(due1.isEmpty())
        assertEquals(today * 1440 + 540, next1)
        val (due2, next2) = MyDates.plan(listOf(s), today, 2026, 15 * 60, emptySet())
        assertEquals(listOf(today), due2.map { it.occurrence })
        // Next year's 12 December, at 9:00.
        assertEquals(e(2027, 12, 12) * 1440 + 540, next2)
        // Posted once: never again.
        val (due3, _) = MyDates.plan(listOf(s), today, 2026, 16 * 60, setOf("a@$today"))
        assertTrue(due3.isEmpty())
    }

    @Test fun weekBeforeEarlyJanuaryIsFoundInDecember() {
        val s = saved(1995, 1, 3, remind = 7)
        val (_, next) = MyDates.plan(listOf(s), e(2026, 12, 12), 2026, 600, emptySet())
        assertEquals((e(2027, 1, 3) - 7) * 1440 + 540, next)
    }

    @Test fun missedDayIsNotPostedLate() {
        // The week-before reminder was days ago: not shown today as stale news.
        val s = saved(2026, 12, 13, yearly = false, remind = 7)
        val (due, next) = MyDates.plan(listOf(s), e(2026, 12, 12), 2026, 600, emptySet())
        assertTrue(due.isEmpty())
        assertNull(next)
    }

    @Test fun offIsNeverBooked() {
        val (due, next) = MyDates.plan(listOf(saved(1990, 12, 12, remind = -1)), e(2026, 12, 12), 2026, 600, emptySet())
        assertTrue(due.isEmpty())
        assertNull(next)
    }

    @Test fun bodies() {
        val today = e(2026, 12, 12)
        assertEquals("Today · turns 36", MyDates.body(saved(1990, 12, 12), today, today))
        assertEquals("Tomorrow · Sun, 13 Dec", MyDates.body(saved(2026, 12, 13, yearly = false), today + 1, today))
        assertEquals("In 7 days · Sat, 19 Dec", MyDates.body(saved(2026, 12, 19, yearly = false), today + 7, today))
    }

    @Test fun soonestAndNextHoliday() {
        val today = e(2026, 12, 12)
        val l = listOf(saved(1990, 3, 1, id = "x", name = "March"), saved(1990, 12, 20, id = "y", name = "Dec"))
        assertEquals("y", MyDates.soonest(l, today, 2026)!!.first.id)
        val lines = "2026-11-08|Diwali\n2026-12-25|Christmas\n2027-01-26|Republic Day\nbad line"
        assertEquals("Christmas" to e(2026, 12, 25), MyDates.nextHoliday(lines, today))
        assertNull(MyDates.nextHoliday(lines, e(2027, 1, 27)))
    }

    @Test fun launchWordsAreChecked() {
        assertEquals("add", Launch.valid("add"))
        assertEquals("date:mq1x9z", Launch.valid("date:mq1x9z"))
        assertNull(Launch.valid("date:../x"))
        assertNull(Launch.valid("settings"))
        assertNull(Launch.valid(null))
    }

    @Test
    fun widgetRowsPutTheUsersOwnFirstAndSkipAWeekendAlreadyHere() {
        fun u(l: String, d: Int) = TodayFacts.Upcoming(l, d)
        // A Saturday: weekend 0, January in 20, New Year in 20, leap day far.
        val plain = listOf(u("Weekend", 0), u("January", 20), u("New Year", 20), u("Leap day", 444))
        val rows = MyDates.merge(listOf(TodayFacts.Upcoming("Mom", 0, 1, 1), TodayFacts.Upcoming("Christmas", 13, 1, 1)), plain)
        assertEquals(listOf("Mom", "Christmas", "New Year", "Leap day"), rows.map { it.label })
        assertTrue(rows.none { it.label == "Weekend" })
        // On a Saturday the next weekend fills a row instead.
        val sat = MyDates.merge(listOf(TodayFacts.Upcoming("Mom", 0, 1, 1)), plain, nextWeekend = 7)
        assertEquals(listOf("Mom", "New Year", "Weekend", "Leap day"), sat.map { it.label })
        assertTrue(rows.all { it.icon != 0 && it.colour != 0 })
        // Many saved dates: the soonest five, nothing else.
        val many = MyDates.merge((1..5).map { u("D$it", it) }, plain)
        assertEquals(5, many.size)
        assertTrue(many.none { it.label == "New Year" || it.label == "January" })
    }
}
