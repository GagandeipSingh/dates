package com.blessing.dates

import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.IsoFields
import java.time.temporal.WeekFields
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Today widget's facts, look and wiring. The date rules are checked
 * against java.time over four centuries, so a week number, a weekday or a
 * day count can never drift from the calendar, and the words against the
 * app's Today tab.
 */
class TodayWidgetTest {

    private fun facts(d: LocalDate, mondayFirst: Boolean = true) =
        TodayFacts(d.year, d.monthValue, d.dayOfMonth, mondayFirst)

    @Test
    fun calendarArithmeticMatchesJavaTimeOverFourCenturies() {
        var d = LocalDate.of(1900, 1, 1)
        val end = LocalDate.of(2300, 12, 31)
        while (!d.isAfter(end)) {
            val e = TodayFacts.epochDay(d.year, d.monthValue, d.dayOfMonth)
            assertEquals("epoch day $d", d.toEpochDay(), e)
            assertEquals("civil $d", Triple(d.year, d.monthValue, d.dayOfMonth), TodayFacts.civil(e))
            assertEquals("weekday $d", d.dayOfWeek.value, TodayFacts.weekdayOf(e))
            assertEquals("day of year $d", d.dayOfYear, TodayFacts.dayOfYear(d.year, d.monthValue, d.dayOfMonth))
            d = d.plusDays(1)
        }
    }

    @Test
    fun mondayFirstIsIsoWeeks() {
        var d = LocalDate.of(1990, 1, 1)
        while (d.year < 2060) {
            assertEquals("ISO week $d", d.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR), facts(d).week)
            d = d.plusDays(1)
        }
    }

    @Test
    fun sundayFirstIsUsWeeks() {
        // Week 1 holds 1 January; weeks start on Sunday (date_math.dart).
        val us = WeekFields.of(DayOfWeek.SUNDAY, 1)
        var d = LocalDate.of(1990, 1, 1)
        while (d.year < 2060) {
            assertEquals("US week $d", d.get(us.weekOfYear()), facts(d, mondayFirst = false).week)
            d = d.plusDays(1)
        }
    }

    @Test
    fun isoWeekEdgesAroundNewYear() {
        // 29 Dec 2025 (a Monday) is week 1 of 2026; 1 Jan 2021 is week 53.
        assertEquals(1, facts(LocalDate.of(2025, 12, 29)).week)
        assertEquals(53, facts(LocalDate.of(2021, 1, 1)).week)
        assertEquals(53, facts(LocalDate.of(2026, 12, 31)).week)
    }

    @Test
    fun todayTabWordsForTheFirstOfDecember2026() {
        val f = facts(LocalDate.of(2026, 12, 1))
        assertEquals("Tuesday", f.weekdayName)
        assertEquals("Tue", f.weekdayShort)
        assertEquals("1 December 2026", f.longDate)
        assertEquals("1 December", f.dayMonth)
        assertEquals(49, f.week)
        assertEquals("Week 49  ·  Day 335 of 365", f.weekLine)
        assertEquals("The weekend is 4 days away", f.weekendLine)
        assertEquals("30 days left", f.yearLeftLine)
        assertEquals(92, f.yearPercent)
        assertEquals(
            listOf("Weekend" to "4 days", "January" to "31 days", "New Year" to "31 days", "Leap day" to "455 days"),
            f.comingUp.map { it.label to it.count },
        )
    }

    @Test
    fun weekendWordsEveryDayOfTheWeek() {
        // Mon 30 Nov 2026 .. Sun 6 Dec 2026.
        val lines = (0..6).map { facts(LocalDate.of(2026, 11, 30).plusDays(it.toLong())).weekendLine }
        assertEquals(
            listOf(
                "The weekend is 5 days away",
                "The weekend is 4 days away",
                "The weekend is 3 days away",
                "The weekend is 2 days away",
                "The weekend starts tomorrow",
                "It is the weekend",
                "It is the weekend",
            ),
            lines,
        )
        val short = (0..6).map { facts(LocalDate.of(2026, 11, 30).plusDays(it.toLong())).weekendShort }
        assertEquals(
            listOf(
                "Weekend in 5 days",
                "Weekend in 4 days",
                "Weekend in 3 days",
                "Weekend in 2 days",
                "Weekend starts tomorrow",
                "It's the weekend",
                "It's the weekend",
            ),
            short,
        )
        // On the weekend itself the countdown says Today.
        assertEquals("Today", facts(LocalDate.of(2026, 12, 5)).comingUp[0].count)
        assertEquals("Today", facts(LocalDate.of(2026, 12, 6)).comingUp[0].count)
        assertEquals("1 day", facts(LocalDate.of(2026, 12, 4)).comingUp[0].count)
    }

    @Test
    fun comingUpAcrossTheYearEnd() {
        val f = facts(LocalDate.of(2026, 12, 31))
        assertEquals("January" to 1, f.comingUp[1].label to f.comingUp[1].days)
        assertEquals("New Year" to 1, f.comingUp[2].label to f.comingUp[2].days)
        assertEquals("0 days left", f.yearLeftLine)
        assertEquals(100, f.yearPercent)
        // The leap day itself counts as today; the day after looks four years on.
        assertEquals(0, facts(LocalDate.of(2028, 2, 29)).comingUp[3].days)
        val after = facts(LocalDate.of(2028, 3, 1)).comingUp[3].days
        assertEquals(LocalDate.of(2032, 2, 29).toEpochDay() - LocalDate.of(2028, 3, 1).toEpochDay(), after.toLong())
        // 1900 and 2100 are not leap years.
        assertEquals(
            LocalDate.of(2104, 2, 29).toEpochDay() - LocalDate.of(2097, 1, 1).toEpochDay(),
            facts(LocalDate.of(2097, 1, 1)).comingUp[3].days.toLong(),
        )
    }

    @Test
    fun figuresAreGroupedAsInTheApp() {
        assertEquals("1,234 days", TodayFacts.Upcoming("x", 1234).count)
        assertEquals("1 day", TodayFacts.Upcoming("x", 1).count)
    }

    @Test
    fun everyLayoutFitsItsSize() {
        val w = HomeWidgets
        val t = WidgetKind.TODAY
        // Pixel launcher cells (420 dpi, 4 x 5).
        assertEquals(HomeWidgets.Shape.TINY, w.shapeFor(t, 86f, 94f))         // 1 x 1
        assertEquals(HomeWidgets.Shape.TINY_TALL, w.shapeFor(t, 86f, 200f))        // 1 x 2
        assertEquals(HomeWidgets.Shape.ROW, w.shapeFor(t, 179f, 94f))         // 2 x 1
        assertEquals(HomeWidgets.Shape.ROW_WIDE, w.shapeFor(t, 272f, 94f))    // 3 x 1
        assertEquals(HomeWidgets.Shape.ROW_WIDE, w.shapeFor(t, 373f, 94f))    // 4 x 1
        assertEquals(HomeWidgets.Shape.TODAY, w.shapeFor(t, 179f, 200f))      // 2 x 2
        assertEquals(HomeWidgets.Shape.TODAY, w.shapeFor(t, 179f, 305f))      // 2 x 3
        // 3 x 2 at Pixel's 272 dp: side by side (TODAY_WIDE_MIN_W is 240).
        assertEquals(HomeWidgets.Shape.TODAY_WIDE, w.shapeFor(t, 272f, 200f))
        assertEquals(HomeWidgets.Shape.TODAY_WIDE, w.shapeFor(t, 373f, 200f)) // 4 x 2
        assertEquals(HomeWidgets.Shape.TODAY_BIG, w.shapeFor(t, 373f, 305f))  // 4 x 3 (forced): its large design
        // Samsung's smaller cells: a compact square, never a clipped tall one.
        assertEquals(HomeWidgets.Shape.TINY, w.shapeFor(t, 70f, 74f))
        assertEquals(HomeWidgets.Shape.TODAY_S, w.shapeFor(t, 156f, 160f))
        assertEquals(HomeWidgets.Shape.TODAY_S, w.shapeFor(t, 126f, 130f))
        assertEquals(HomeWidgets.Shape.TODAY_WIDE_S, w.shapeFor(t, 330f, 160f))  // Samsung 4 x 2: no days-left lines
        assertEquals(HomeWidgets.Shape.ROW_WIDE_S, w.shapeFor(t, 265f, 62f))  // Samsung one row: no days-left line
        // A wide cell too short for the ring stays a row.
        assertEquals(HomeWidgets.Shape.ROW_WIDE, w.shapeFor(t, 373f, 115f))
        assertEquals(HomeWidgets.Shape.TINY, w.shapeFor(t, 0f, 0f))
        val d = WidgetKind.DATE
        assertEquals(HomeWidgets.Shape.ROW, w.shapeFor(d, 179f, 94f))
        // A square too small for the month without crowding: the date over this week.
        assertEquals(HomeWidgets.Shape.WEEK_ROOMY, w.shapeFor(d, 179f, 200f))
        assertEquals(HomeWidgets.Shape.WEEK, w.shapeFor(d, 156f, 160f))
        // A tall narrow cell: the date over a roomy week (WEEK_ROOMY_T), not
        // the month squeezed into 179 dp.
        assertEquals(HomeWidgets.Shape.WEEK_ROOMY_T, w.shapeFor(d, 179f, 305f))
        // Too narrow for the month's numbers: a calendar page.
        assertEquals(HomeWidgets.Shape.PAGE, w.shapeFor(d, 100f, 130f))
        // A 2 x 2 on a narrow grid (ColorOS reports 118 x 216): still the week.
        assertEquals(HomeWidgets.Shape.WEEK, w.shapeFor(d, 118f, 216f))
        assertEquals(HomeWidgets.Shape.DATE_WIDE, w.shapeFor(d, 373f, 200f))
        // 3 x 2 and Samsung's 4 x 2 are too short for the month beside the date: this week.
        assertEquals(HomeWidgets.Shape.WEEK_ROOMY, w.shapeFor(d, 272f, 200f))
        assertEquals(HomeWidgets.Shape.WEEK_WIDE, w.shapeFor(d, 330f, 160f))
        assertEquals(HomeWidgets.Shape.DATE_WIDE, w.shapeFor(d, 373f, 305f))
        assertEquals(HomeWidgets.Shape.ROW_WIDE, w.shapeFor(d, 373f, 94f))
        val tm = WidgetKind.TIME
        assertEquals(HomeWidgets.Shape.TIME_ROW, w.shapeFor(tm, 179f, 94f))
        assertEquals(HomeWidgets.Shape.TIME_ROW_WIDE, w.shapeFor(tm, 373f, 94f))
        assertEquals(HomeWidgets.Shape.TIME, w.shapeFor(tm, 179f, 200f))
        assertEquals(HomeWidgets.Shape.TIME_S, w.shapeFor(tm, 150f, 140f))
        assertEquals(HomeWidgets.Shape.TIME_WIDE, w.shapeFor(tm, 373f, 200f))
        // Every layout has a twin at every text size step, so no step can miss one.
        for (kind in WidgetKind.entries) for (shape in w.shapes(kind)) {
            for (p in listOf(90, 110, 120, 130)) assertTrue("$shape $p%", WidgetIds.TEXT.getValue(p).containsKey(shape.layout))
        }
        val u = WidgetKind.UPCOMING
        // Two rows (5 x 6 and 5 x 5 grids, a 3 x 2): the month's week over
        // the coming dates (owner, 2026-12-15).
        assertEquals(HomeWidgets.Shape.UPCOMING_STACK_M, w.shapeFor(u, 373f, 183f))
        assertEquals(HomeWidgets.Shape.UPCOMING_STACK_M, w.shapeFor(u, 373f, 223f))
        assertEquals(HomeWidgets.Shape.UPCOMING_TALL, w.shapeFor(u, 373f, 305f))  // taller cells: the roomy twin, never stretched
        assertEquals(HomeWidgets.Shape.UPCOMING_STACK_M, w.shapeFor(u, 272f, 200f))
        assertEquals(HomeWidgets.Shape.UPCOMING, w.shapeFor(u, 330f, 160f))
        // Too short for the header: the cards alone.
        assertEquals(HomeWidgets.Shape.UPCOMING_S, w.shapeFor(u, 330f, 130f))
        assertEquals(HomeWidgets.Shape.UPCOMING_ONE, w.shapeFor(u, 0f, 0f))
        // Every shape a widget lists is one of its own layouts.
        for (k in WidgetKind.entries) assertEquals(k.name, HomeWidgets.shapes(k).size, HomeWidgets.shapes(k).toSet().size)
    }

    @Test
    fun styleFollowsOneUiRules() {
        // Every widget opens on Light, which turns dark with the phone.
        for (k in WidgetKind.entries) assertEquals(k.name, Background.LIGHT, WidgetStyle.default(k).background)
        val light = WidgetStyle(Background.LIGHT)
        assertFalse(light.dark(phoneDark = false))
        assertTrue(light.dark(phoneDark = true))   // Light follows dark mode
        assertTrue(light.followsPhone)
        assertTrue(light.matchApplies)
        assertFalse(light.copy(matchDarkMode = false).dark(phoneDark = true))
        val colour = WidgetStyle(Background.COLOUR)
        assertTrue(colour.dark(phoneDark = true))  // a colour follows with Match dark mode
        assertTrue(colour.followsPhone)
        val dark = WidgetStyle(Background.DARK)
        assertTrue(dark.dark(phoneDark = false))
        assertFalse(dark.followsPhone)              // nothing to follow
        assertFalse(dark.matchApplies)
        val daily = WidgetStyle(Background.DAILY)
        assertFalse(daily.matchApplies)             // the Daily colour is its own
        assertFalse(daily.dark(phoneDark = true))
        assertTrue(WidgetStyle(Background.COLOUR).followsPhone)
        assertTrue(WidgetStyle(Background.WALLPAPER).matchApplies)
        assertEquals(255, WidgetStyle(Background.LIGHT, transparency = 0).backgroundAlpha)
        // A new widget starts at 6%, the owner's pick.
        for (kind in WidgetKind.entries) assertEquals(6, WidgetStyle.default(kind).transparency)
        assertEquals(0, WidgetStyle(Background.LIGHT, transparency = 100).backgroundAlpha)
        assertEquals(128, WidgetStyle(Background.LIGHT, transparency = 50).backgroundAlpha)
        assertEquals(255, WidgetStyle(Background.LIGHT, transparency = -5).backgroundAlpha)
    }

    @Test
    fun specialDaysAreTheYearsOwn() {
        assertTrue(Look.special(1, 1))
        assertTrue(Look.special(12, 31))
        assertTrue(Look.special(2, 29))
        assertFalse(Look.special(2, 28))
        assertFalse(Look.special(12, 1))
    }

    @Test
    fun dailyColoursCarryReadableText() {
        // Every Daily gradient, read from its drawable. The sky is diagonal:
        // the top left and the middle, where the text sits, hold 4.5:1
        // against white; the glow at the bottom right 3:1. The special days'
        // gradient runs top to bottom: 3:1 behind the large date, 4.5:1
        // behind the small text.
        val white = 0xFFFFFFFF.toInt()
        fun read(key: String, corner: String): String = File(main, "res/drawable/${key}_$corner.xml").readText()
        fun colour(xml: String, attr: String) = Regex("""android:$attr="#([0-9A-Fa-f]{8})"""").find(xml)!!
            .groupValues[1].toLong(16).toInt()
        for (corner in listOf("default", "round", "soft", "square")) {
            for (key in listOf("sky_dawn", "sky_morning", "sky_day", "sky_afternoon", "sky_driftwood", "sky_evening", "sky_sundown", "sky_dusk", "sky_night")) {
                val xml = read(key, corner)
                // Dawn to dusk are light colours by the owner's choice (2026-12-02):
                // white on them at about 2:1, as Samsung sets its weather card.
                // Night holds 4.5:1 where the text sits and 3:1 at the glow.
                val day = key != "sky_night"
                assertTrue("$key top", WidgetPalette.contrast(white, colour(xml, "startColor")) >= if (day) 1.75 else 4.5)
                assertTrue("$key middle", WidgetPalette.contrast(white, colour(xml, "centerColor")) >= if (day) 1.75 else 4.5)
                assertTrue("$key glow", WidgetPalette.contrast(white, colour(xml, "endColor")) >= if (day) 1.75 else 3.0)
                assertTrue("$key angle", xml.contains("android:angle=\"315\""))
            }
            // A light phase (none at present): dark text 7:1 and the
            // phase's accent 4.5:1 across the whole gradient, glow included.
            for ((phase, light) in Sky.LIGHT) {
                val xml = read("sky_$phase", corner)
                assertEquals("$phase centre", light.centre, colour(xml, "centerColor"))
                for (attr in listOf("startColor", "centerColor", "endColor")) {
                    val bg = colour(xml, attr)
                    assertTrue("$phase ink $attr", WidgetPalette.contrast(light.ink, bg) >= 7.0)
                    assertTrue("$phase sub $attr", WidgetPalette.contrast(light.sub, bg) >= 4.5)
                    assertTrue("$phase accent $attr", WidgetPalette.contrast(light.accent, bg) >= 4.5)
                }
                // A tint you can see: the glow at least 1.15:1 off the top.
                assertTrue("$phase visible", WidgetPalette.contrast(colour(xml, "startColor"), colour(xml, "endColor")) >= 1.15)
                assertTrue("$phase angle", xml.contains("android:angle=\"315\""))
            }
            val special = read("day_special", corner)
            assertTrue("special top", WidgetPalette.contrast(white, colour(special, "startColor")) >= 3.0)
            assertTrue("special bottom", WidgetPalette.contrast(white, colour(special, "endColor")) >= 4.5)
        }
    }

    @Test
    fun stretchedWideTakesSoftCornersUntilPicked() {
        // A widget stretched wide draws Soft corners, unless the user picked corners.
        val unpicked = WidgetStyle(Background.DAILY)
        assertEquals(Corners.SOFT, unpicked.cornersFor(HomeWidgets.isWide(HomeWidgets.Shape.TODAY_WIDE)))
        assertEquals(Corners.DEFAULT, unpicked.cornersFor(HomeWidgets.isWide(HomeWidgets.Shape.TODAY)))
        val picked = WidgetStyle(Background.DAILY, corners = Corners.ROUND, cornersChosen = true)
        assertEquals(Corners.ROUND, picked.cornersFor(HomeWidgets.isWide(HomeWidgets.Shape.WEEK_WIDE)))
        assertTrue(HomeWidgets.isWide(HomeWidgets.Shape.UPCOMING))
    }

    @Test
    fun timeNamesThePartOfTheDay() {
        assertEquals("NIGHT", DayPart.of(4))
        assertEquals("MORNING", DayPart.of(5))
        assertEquals("AFTERNOON", DayPart.of(12))
        assertEquals("EVENING", DayPart.of(17))
        assertEquals("NIGHT", DayPart.of(21))
        val zone = java.util.TimeZone.getTimeZone("Asia/Kolkata")
        fun at(h: Int, m: Int) = java.util.Calendar.getInstance(zone).apply {
            clear(); set(2026, 11, 2, h, m)
        }.timeInMillis
        assertEquals(at(12, 0), DayPart.nextChange(at(9, 30), zone))
        assertEquals(at(21, 0), DayPart.nextChange(at(17, 0), zone))
        // Time twins Today's row: the same caps line; the time 1sp over the date,
        // since "7:48" is narrower than "12 Dec" and read smaller at one size
        // (owner, 2026-12-16: 23sp, so the time box matches the pair boxes).
        fun sizes(name: String) = Regex("""android:textSize="(\d+)sp"""")
            .findAll(File(main, "res/layout/$name.xml").readText()).map { it.groupValues[1].toInt() }.toList()
        val (rowCaps, rowDate) = sizes("widget_row").take(2)
        val (timeCaps, time) = sizes("widget_time_row").take(2)
        assertEquals(rowCaps, timeCaps)
        assertEquals(rowDate + 1, time)
    }

    @Test
    fun roundnessGoesFromSquareToFullyRound() {
        // The phone's own corners have no step; the named corners sit on theirs.
        assertEquals(null, WidgetStyle(Background.DAILY).step)
        assertEquals(1, WidgetStyle(Background.DAILY, corners = Corners.SQUARE).step)
        assertEquals(4, WidgetStyle(Background.DAILY, corners = Corners.SOFT).step)
        assertEquals(10, WidgetStyle(Background.DAILY, corners = Corners.ROUND).step)
        // The slider's own value wins over the named corner.
        assertEquals(7, WidgetStyle(Background.DAILY, corners = Corners.ROUND, roundness = 70, cornersChosen = true).step)
        // Stretched wide and never picked: Soft, whatever an old value says.
        assertEquals(4, WidgetStyle(Background.DAILY).drawnAt(wide = true).step)
        // Fully round is a pill one row high: past half of a 2 x 1's height.
        assertTrue(WidgetRadii.DP[10] >= 47)
        assertEquals(0, WidgetRadii.DP[0])
        // Every corner-carrying drawable has all eleven steps.
        for (d in listOf(R.drawable.widget_bg_default, R.drawable.widget_outline_default, R.drawable.sky_day_default, R.drawable.solid_slate_default)) {
            val steps = (0..10).map { WidgetRadii.of(d, it) }
            assertEquals(11, steps.toSet().size)
            assertTrue(d !in steps)
        }
    }

    @Test
    fun everySolidIsItsGradient() {
        // One UI's Weather cards: diagonal, deeper than the swatch at the top
        // left (white 4.5:1), lit at the bottom right (3.4:1), clearly apart;
        // one drawable per corner, in order.
        val white = 0xFFFFFFFF.toInt()
        assertEquals(WidgetPalette.SOLIDS.size, WidgetSolids.DRAWABLES.size)
        val names = listOf("periwinkle", "lavender", "plum", "berry", "clay", "slate", "sage", "moss", "storm", "navy")
        for ((i, name) in names.withIndex()) {
            for (corner in listOf("default", "round", "soft", "square")) {
                val xml = File(main, "res/drawable/solid_${name}_$corner.xml").readText()
                fun colour(attr: String) = Regex("""android:$attr="#([0-9A-Fa-f]{8})"""").find(xml)!!
                    .groupValues[1].toLong(16).toInt()
                assertTrue("$name diagonal", xml.contains("""android:angle="315""""))
                assertTrue("$name top", WidgetPalette.contrast(white, colour("startColor")) >= 4.5)
                assertTrue("$name glow", WidgetPalette.contrast(white, colour("endColor")) >= 3.4)
                // A gradient you can see: the two ends at least 1.6:1 apart in light.
                assertTrue("$name visible", WidgetPalette.contrast(colour("startColor"), colour("endColor")) >= 1.6)
            }
        }
    }

    @Test
    fun everyPickedColourReads() {
        for (i in WidgetPalette.SWATCHES.indices) {
            for (dark in listOf(false, true)) {
                val p = WidgetPalette.colour(i, dark)
                // A solid takes white text, as the Daily sky: 4.5:1 for the text,
                // the softer secondary line 4:1.
                val solid = WidgetPalette.isSolid(i)
                // The light skies are the owner's choice: white on them
                // at about 2:1, as Samsung sets its weather card.
                val day = WidgetPalette.SWATCH_NAMES[i] in setOf("Dawn", "Morning", "Day", "Afternoon", "Late day", "Evening", "Sundown", "Dusk", "Bay")
                assertTrue("ink $i dark=$dark", WidgetPalette.contrast(p.ink, p.background) >= if (day) 1.9 else if (solid) 4.5 else 7.0)
                assertTrue("sub $i dark=$dark", WidgetPalette.contrast(p.sub, p.background) >= if (day) 1.6 else if (solid) 4.0 else 4.5)
                assertTrue("text $i dark=$dark", WidgetPalette.contrast(p.accentText, p.background) >= if (day) 1.75 else 4.5)
                assertTrue("ring $i dark=$dark", WidgetPalette.contrast(p.accent, p.background) >= if (day) 1.75 else 3.0)
            }
        }
        assertEquals(WidgetPalette.SWATCHES.size, WidgetPalette.SWATCH_NAMES.size)
        // The picker's Sky row: every Daily phase, dawn to night, and nothing else.
        assertEquals(
            listOf("Dawn", "Morning", "Day", "Afternoon", "Late day", "Evening", "Sundown", "Dusk", "Night"),
            WidgetPalette.SWATCH_NAMES.subList(WidgetPalette.SKY_START, WidgetPalette.SKY_START + WidgetPalette.SKY_COUNT),
        )
    }

    @Test
    fun hslRoundTripsEveryAccent() {
        for (c in WidgetPalette.ACCENTS) assertEquals(c, Hsl.of(c).toColor(c))
        assertEquals(0xFF000000.toInt(), Hsl.of(0xFF000000.toInt()).toColor(0xFF000000.toInt()))
        assertEquals(0xFFFFFFFF.toInt(), Hsl.of(0xFFFFFFFF.toInt()).toColor(0xFFFFFFFF.toInt()))
    }

    @Test
    fun everyAccentReadsOnItsBackground() {
        for (i in WidgetPalette.ACCENTS.indices) {
            for (dark in listOf(false, true)) {
                val p = WidgetPalette.oneUi(dark, i)
                assertTrue("text $i dark=$dark", WidgetPalette.contrast(p.accentText, p.background) >= 4.5)
                assertTrue("ink dark=$dark", WidgetPalette.contrast(p.ink, p.background) >= 7.0)
                assertTrue("sub dark=$dark", WidgetPalette.contrast(p.sub, p.background) >= 4.5)
            }
        }
    }

    @Test
    fun accentColoursAreTheAppsOwn() {
        // Printed from the app's Dart (OnePalette.forBrightness(...).primary
        // and .primaryText) for every accent, light then dark: the widget's
        // weekday must be the Today card's weekday colour exactly.
        val primaryText = listOf(
            0xFFCF3B2B to 0xFFD9584A, // Coral
            0xFF2A6FD8 to 0xFF6D9CE4, // Ocean
            0xFF342ACB to 0xFF7068E0, // Iris (the black dark card reads it unlifted)
            0xFF107F63 to 0xFF65ECCA, // Mint
            0xFFB0600B to 0xFFF4AB5C, // Sunset
            0xFFCC3F74 to 0xFFD04F80, // Rose (the black dark card reads it unlifted)
            0xFF474C54 to 0xFFD3D5DA, // Graphite
        )
        val primary = listOf(
            0xFFD9584A to 0xFFD9584A,
            0xFF3B7BDB to 0xFF6D9CE4,
            0xFF342ACB to 0xFF7068E0,
            0xFF14A37F to 0xFF65ECCA,
            0xFFD6750E to 0xFFF4AB5C,
            0xFFD04F80 to 0xFFD04F80,
            0xFF474C54 to 0xFFD3D5DA,
        )
        for (i in WidgetPalette.ACCENTS.indices) {
            val raw = WidgetPalette.ACCENTS[i]
            assertEquals("primary $i light", primary[i].first.toInt(), WidgetPalette.readablePrimary(raw, false))
            assertEquals("primary $i dark", primary[i].second.toInt(), WidgetPalette.readablePrimary(raw, true))
            assertEquals("text $i light", primaryText[i].first.toInt(), WidgetPalette.oneUi(false, i).accentText)
            assertEquals("text $i dark", primaryText[i].second.toInt(), WidgetPalette.oneUi(true, i).accentText)
            // The bar is the year ring's colour: the accent, Graphite lifted in dark.
            assertEquals(raw, WidgetPalette.oneUi(false, i).accent)
        }
        assertEquals(0xFFD3D5DA.toInt(), WidgetPalette.oneUi(true, 6).accent)
        assertEquals(0xFF14A37F.toInt(), WidgetPalette.oneUi(true, 3).accent)
    }

    @Test
    fun accentsMatchTheAppsColourList() {
        // lib/state/settings.dart lists the same seven, in the same order.
        val dart = File(appRoot, "lib/state/settings.dart").readText()
        val listed = Regex("""Accent\(\s*'(\w+)',\s*Color\(0x([0-9A-Fa-f]{8})\)""").findAll(dart)
            .map { it.groupValues[2].toLong(16).toInt() }.toList()
        assertEquals(WidgetPalette.ACCENTS.toList(), listed)
        // And the app's default (Sunset) and preference keys.
        assertTrue(dart.contains("_prefs.getInt('accent') ?? ${AppLook.DEFAULT_ACCENT}"))
        assertTrue(dart.contains("_prefs.getBool('monday_first') ?? true"))
        assertEquals("flutter.accent", AppLook.ACCENT_KEY)
        assertEquals("flutter.monday_first", AppLook.MONDAY_KEY)
    }

    @Test
    fun widgetsAreRegisteredAndNeedNoPermission() {
        val manifest = File(main, "AndroidManifest.xml").readText()
        for ((cls, xml) in listOf("TodayWidget" to "today_widget", "DateWidget" to "date_widget", "UpcomingWidget" to "upcoming_widget")) {
            assertTrue(cls, manifest.contains("android:name=\".$cls\""))
            assertTrue(cls, manifest.contains("android:resource=\"@xml/$xml\""))
            val info = File(main, "res/xml/$xml.xml").readText()
            assertTrue(info.contains("com.blessing.dates.TodayWidgetSettings"))
            assertTrue(info.contains("reconfigurable|configuration_optional"))
            assertTrue(info.contains("android:updatePeriodMillis=\"0\""))
            // The class the code maps the provider to is this one.
            assertEquals(cls, HomeWidgets.providerClass(HomeWidgets.kindOf("com.blessing.dates.$cls")!!).simpleName)
        }
        assertTrue(manifest.contains("android.appwidget.action.APPWIDGET_UPDATE"))
        assertTrue(manifest.contains("android:name=\".TodayWidgetSettings\""))
        assertTrue(manifest.contains("android.appwidget.action.APPWIDGET_CONFIGURE"))
        // The Default corner is the phone's own on Android 12+.
        assertTrue(File(main, "res/values-v31/widget.xml").readText()
            .contains("@android:dimen/system_app_widget_background_radius"))
    }

    @Test
    fun midnightAlarmStaysWhileAWidgetIsPlaced() {
        val icon = File(main, "kotlin/com/blessing/dates/DateIcon.kt").readText()
        assertTrue(icon.contains("if (settledStatic && !HomeWidgets.placed(app)) cancel(app) else schedule(app)"))
        assertTrue(icon.contains("HomeWidgets.refreshAll(context)"))
    }

    @Test
    fun everyLayoutCarriesTheIdsTheCodeSets() {
        fun ids(name: String) = Regex("""android:id="@\+id/(\w+)"""")
            .findAll(File(main, "res/layout/$name.xml").readText()).map { it.groupValues[1] }.toSet()
        val ring = listOf("ring_box", "ring_track", "ring_fill")
        assertTrue(ids("widget_tiny").containsAll(listOf("bg", "weekday", "day")))
        val yearCard = listOf("card0", "ring_text", "ring_title", "ring_sub") + ring
        // Coming up: the nearest one large (with its unit), three in a list card.
        val up = listOf("card0") + (0..3).flatMap { listOf("up${it}_tile", "up${it}_icon", "up${it}_count", "up${it}_label") }
        // The month grid: seven initials, six weeks of seven days.
        val grid = (0..6).map { "h$it" } + (0..5).map { "row$it" } + (0..41).map { "c$it" }
        assertTrue(ids("widget_row").containsAll(listOf("bg", "day", "weekday", "side_box", "card0", "week", "info", "ring_text") + ring))
        assertTrue(ids("widget_today").containsAll(listOf("bg", "art", "day", "month", "weekday") + yearCard))
        assertTrue(
            ids("widget_today_wide").containsAll(
                listOf("bg", "art", "day", "month", "weekday", "card1", "ring2_box", "ring2_track", "ring2_fill", "ring2_text", "ring2_title", "ring2_sub") + yearCard,
            ),
        )
        assertTrue(ids("widget_date").containsAll(listOf("bg", "month") + grid))
        assertTrue(ids("widget_date_wide").containsAll(listOf("bg", "day", "weekday", "info", "week") + grid))
        assertTrue(ids("widget_upcoming").containsAll(listOf("bg", "month") + grid + (0..2).flatMap { listOf("up${it}_tile", "up${it}_label", "up${it}_count") }))
        assertTrue(ids("widget_upcoming_strip").containsAll(listOf("bg", "up0_label", "up0_count", "up0_icon") + (0..9).flatMap { listOf("sh$it", "sn$it") }))
        // This week: seven initials over seven days.
        val strip = (0..6).map { "wh$it" } + (0..6).map { "wd$it" }
        assertTrue(ids("widget_week").containsAll(listOf("bg", "weekday", "day", "info") + strip))
        assertTrue(ids("widget_week_wide").containsAll(listOf("bg", "weekday", "day", "info", "week") + strip))
        // The code's grid ids are the layout's, in order.
        val kt = File(main, "kotlin/com/blessing/dates/WidgetIds.kt").readText()
        assertTrue(kt.contains((0..41).joinToString(", ") { "R.id.c$it" }))
        assertTrue(kt.contains((0..6).joinToString(", ") { "R.id.wd$it" }))
        // Each shape's layout is one of these.
        val layouts = listOf(
            "widget_tiny", "widget_row", "widget_today", "widget_today_wide",
            "widget_date", "widget_date_wide", "widget_week", "widget_week_wide", "widget_upcoming",
        )
        // Only views a home screen may draw (RemoteViews' allowed classes).
        val allowed = setOf("FrameLayout", "LinearLayout", "TextView", "ImageView")
        for (name in layouts) {
            val text = File(main, "res/layout/$name.xml").readText()
            val tags = Regex("""<(\w+)[\s>]""").findAll(text).map { it.groupValues[1] }.filter { it != "xml" }.toSet()
            assertTrue("$name uses ${tags - allowed}", allowed.containsAll(tags))
            // The background is never tinted in XML: a Daily gradient is drawn as is.
            val bg = Regex("""android:id="@\+id/bg"[^>]*>""").find(text)!!.value
            assertFalse("$name tints its background", bg.contains("android:tint"))
        }
    }

    @Test
    fun theProgressBarIsDrawnNotLevelled() {
        // A level-driven ring drew full on an Android 17 home screen and
        // empty in the picker: the bar's fill is a drawn bitmap.
        val code = File(main, "kotlin/com/blessing/dates/HomeWidgets.kt").readText()
        assertTrue(code.contains("rv.setImageViewBitmap(fill, barFill("))
        assertFalse(code.contains("\"setImageLevel\""))
        assertFalse(File(main, "res/drawable/widget_ring_fill.xml").exists())
        // The preview is republished after an update, not only once a day.
        assertTrue(code.contains("lastUpdateTime"))
    }

    @Test
    fun theDailyColourFollowsTheSky() {
        assertEquals(Sky.NIGHT, Sky.phase(4, 59))
        assertEquals(Sky.DAWN, Sky.phase(5))
        assertEquals(Sky.MORNING, Sky.phase(7))
        assertEquals(Sky.DAY, Sky.phase(10))
        assertEquals(Sky.DAY, Sky.phase(14, 59))
        assertEquals(Sky.AFTERNOON, Sky.phase(15))
        assertEquals(Sky.AFTERNOON, Sky.phase(16, 29))
        assertEquals(Sky.DRIFTWOOD, Sky.phase(16, 30))
        assertEquals(Sky.EVENING, Sky.phase(17))
        assertEquals(Sky.SUNDOWN, Sky.phase(17, 30))
        assertEquals(Sky.DUSK, Sky.phase(18, 30))
        assertEquals(Sky.NIGHT, Sky.phase(20))
        assertEquals(Sky.NIGHT, Sky.phase(23, 59))
        // The next change: the next phase's hour, or tomorrow's dawn after night falls.
        val zone = java.util.TimeZone.getTimeZone("Asia/Kolkata")
        fun at(d: Int, h: Int, m: Int) = java.util.Calendar.getInstance(zone).apply {
            clear(); set(2026, 11, d, h, m)
        }.timeInMillis
        assertEquals(at(1, 10, 0), Sky.nextChange(at(1, 9, 30), zone))
        assertEquals(at(1, 16, 30), Sky.nextChange(at(1, 15, 10), zone))
        assertEquals(at(1, 18, 30), Sky.nextChange(at(1, 17, 30), zone))
        assertEquals(at(2, 5, 0), Sky.nextChange(at(1, 21, 0), zone))
        assertEquals(at(1, 5, 0), Sky.nextChange(at(1, 0, 10), zone))
        // Every phase has a gradient in every corner, and the alarm chain is booked.
        for (p in listOf(Sky.DAWN, Sky.MORNING, Sky.DAY, Sky.AFTERNOON, Sky.DRIFTWOOD, Sky.EVENING, Sky.SUNDOWN, Sky.DUSK, Sky.NIGHT)) {
            for (c in listOf("default", "round", "soft", "square")) {
                assertTrue("sky_${p}_$c", File(main, "res/drawable/sky_${p}_$c.xml").exists())
            }
        }
        val code = File(main, "kotlin/com/blessing/dates/HomeWidgets.kt").readText()
        assertTrue(code.contains("bookSky(context)"))
        assertTrue(File(main, "kotlin/com/blessing/dates/DateIcon.kt").readText().contains("HomeWidgets.ACTION_SKY"))
    }

    private val appRoot: File by lazy {
        var dir: File? = File("").absoluteFile
        while (dir != null && !File(dir, "pubspec.yaml").exists()) dir = dir.parentFile
        dir ?: error("pubspec.yaml not found above ${File("").absolutePath}")
    }
    private val main: File by lazy { File(appRoot, "android/app/src/main") }
}
