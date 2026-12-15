package com.blessing.dates

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The size map and the settings preview pick from one list
 * ([HomeWidgets.entries]) by one rule ([HomeWidgets.entryFor]), so the
 * preview draws what the home screen draws.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WidgetEntryTest {
    private val kinds = WidgetKind.entries.filter { it != WidgetKind.PAIR }

    @Test
    fun everyEntryIsChosenAtItsOwnSize() {
        for (kind in kinds) for (e in HomeWidgets.entries(kind)) {
            assertEquals("$kind at ${e.key}", e, HomeWidgets.entryFor(kind, e.key.width, e.key.height))
        }
    }

    @Test
    fun keysAreUnique() {
        for (kind in kinds) {
            val keys = HomeWidgets.entries(kind).map { it.key }
            assertEquals("$kind", keys.size, keys.toSet().size)
            // Android refuses a size map of more than 16 sizes.
            assertTrue("$kind has ${keys.size} sizes", keys.size <= 16)
        }
    }

    @Test
    fun withoutATallCellTheEntryIsTheShapeForTheSize() {
        // Heights below a 5 x 5 grid's first tall cell (96): no banded size can fit.
        for (kind in kinds) for (w in listOf(57f, 110f, 185f, 250f, 319f, 373f)) for (h in listOf(56f, 62f, 83f, 94f)) {
            val e = HomeWidgets.entryFor(kind, w, h)
            assertEquals("$kind $w x $h", HomeWidgets.shapeFor(kind, w, h), e.shape)
            assertEquals("$kind $w x $h band", 0f, e.band)
        }
    }

    @Test
    fun anOppoThreeByTwoDateIsTheWeekNotTheMonth() {
        // Measured on an Oppo (ColorOS 12, 5 x 5 grid), 2026-12-15: a Date
        // widget 3 x 2 reports 185 x 216 (portrait) and the home screen draws
        // the week there. The preview read the widest size and drew the month.
        val e = HomeWidgets.entryFor(WidgetKind.DATE, 185f, 206f)
        assertTrue("got ${e.shape}", e.shape.name.startsWith("WEEK"))
    }
}
