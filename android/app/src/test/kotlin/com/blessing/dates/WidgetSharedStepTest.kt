package com.blessing.dates

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Widgets of one size side by side draw their words at one text step, at
 * every phone font size. Alone, each kind steps down at a different font
 * size (Today at 80 beside a Date at 100 on an Oppo 5 x 2 cell), which
 * read as mismatched widgets.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetSharedStepTest {
    private val kinds = listOf(WidgetKind.TODAY, WidgetKind.DATE, WidgetKind.UPCOMING, WidgetKind.TIME)

    /** Real cells: Oppo 5 x 5, Samsung One UI, Pixel. */
    private val cells = listOf(
        185f to 100f, 185f to 216f, 319f to 100f, 319f to 216f,
        126f to 62f, 330f to 62f, 156f to 160f, 330f to 160f, 250f to 62f,
        179f to 94f, 373f to 94f, 179f to 200f, 373f to 200f, 268f to 94f,
    )

    @Test
    fun sameCellSameStepAtEveryFontSize() {
        val bad = mutableListOf<String>()
        for (font in listOf(1.0f, 1.3f)) {
            RuntimeEnvironment.setQualifiers("xxhdpi")
            RuntimeEnvironment.setFontScale(font)
            val c = ApplicationProvider.getApplicationContext<Context>()
            val f = HomeWidgets.today(c)
            val app = AppLook.read(c)
            for ((w, h) in cells) {
                val cap = HomeWidgets.sharedStep(c, w, h, f, app, 100, 12)
                val steps = kinds.associateWith { kind ->
                    val e = HomeWidgets.entryFor(kind, w, h)
                    val rv = HomeWidgets.build(c, kind, e.shape, f, app, WidgetStyle.default(kind), 12, e.band, cap, android.util.SizeF(w, h))
                    // Whole at the real cell (a banded card is inset, WidgetFitTest covers it).
                    assertTrue("$kind ${e.shape} at $font ${w.toInt()}x${h.toInt()} does not fit", e.band > 0f || WidgetFit.fits(c, rv, w, h))
                    HomeWidgets.lastStep
                }
                if (steps.values.toSet().size != 1) bad += "font $font ${w.toInt()}x${h.toInt()}: $steps"
                assertEquals("font $font ${w.toInt()}x${h.toInt()}", cap, steps.values.min())
            }
        }
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }

    /**
     * One UI's one-row cell (196 x 97, Galaxy A35) is tall enough for the
     * ColorOS 5 x 5 band, but One UI adds its own margin, so there the card
     * is never banded: full height, text no smaller than the banded card's.
     */
    @Test
    fun oneUiTallRowIsNotBanded() {
        RuntimeEnvironment.setQualifiers("xxhdpi")
        val c = ApplicationProvider.getApplicationContext<Context>()
        val f = HomeWidgets.today(c)
        val app = AppLook.read(c)
        val oneUi = android.os.Bundle().apply { putString("hsMode", "OneUI"); putInt("semAppWidgetColumnSpan", 3) }
        assertTrue(!HomeWidgets.banded(oneUi))
        assertTrue(HomeWidgets.banded(android.os.Bundle()))
        for (font in listOf(1.0f, 1.3f)) {
            RuntimeEnvironment.setFontScale(font)
            for ((w, h) in listOf(196f to 97f, 330f to 97f)) {
                val flat = HomeWidgets.sharedStep(c, w, h, f, app, 100, 12, banded = false)
                val band = HomeWidgets.sharedStep(c, w, h, f, app, 100, 12)
                assertTrue("font $font ${w.toInt()}x${h.toInt()}: $flat < $band", flat >= band)
                for (kind in kinds) {
                    val e = HomeWidgets.entryFor(kind, w, h, banded = false)
                    // One UI's own band only (a short one-row card, owner
                    // 2026-12-15), never the 5 x 5 grid's 10 / 24.
                    assertTrue("$kind band ${e.band}", e.band <= 8f)
                    assertTrue(HomeWidgets.entries(kind, banded = false).all { it.band == 0f })
                    val rv = HomeWidgets.build(c, kind, e.shape, f, app, WidgetStyle.default(kind), 12, e.band, flat, android.util.SizeF(w, h))
                    assertTrue("$kind at $font ${w.toInt()}x${h.toInt()} does not fit", WidgetFit.fits(c, rv, w, h))
                    assertEquals("$kind $font", flat, HomeWidgets.lastStep)
                }
            }
        }
    }
}
