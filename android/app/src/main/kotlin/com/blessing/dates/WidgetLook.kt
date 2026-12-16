package com.blessing.dates

import android.content.Context
import android.os.Build
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/** The three home-screen widgets, each its own design, as One UI offers. */
enum class WidgetKind(
    val defaultBackground: Background,
    val defaultCorners: Corners = Corners.DEFAULT,
    /** The swatch a Colour background starts on ([WidgetPalette.SWATCHES]). */
    val defaultColour: Int = 0,
) {
    /** One UI's dynamic widget: the date large; light, dark with the phone. */
    TODAY(Background.LIGHT),

    /** One UI's plain widget, centred: ring, date, weekday. */
    DATE(Background.LIGHT),

    /** The nearest date large, the next three in a card; on the Slate gradient, soft corners. */
    UPCOMING(Background.LIGHT, Corners.SOFT, WidgetPalette.SOLID_START + 5),

    /** The time, as large as fits, with the date; on the Daily colour, as Today. */
    TIME(Background.LIGHT),

    /** Today's row and Time's row side by side, one widget that reads as two (owner's call, 2026-12-12). */
    PAIR(Background.LIGHT),

    /** One UI's pill (owner's call, 2026-12-15): the day in a circle, the month and weekday beside it; Round corners, so fully round. */
    PILL_DATE(Background.LIGHT, Corners.ROUND),

    /** The Time pill: the hours left today in a circle, the time and the part of the day beside it. */
    PILL_TIME(Background.LIGHT, Corners.ROUND),

    /** The two pills side by side in one widget, as "Date & time" is the two rows. */
    PILL_PAIR(Background.LIGHT, Corners.ROUND),

    /** The nearest date, the next two weeks under it, the one after; white, soft corners. */
}

/** What a widget is drawn on. */
enum class Background {
    /** A new colour every day: each weekday its own, special days their own. */
    DAILY,

    /** The wallpaper's palette (Android 12+), as One UI's own widgets offer. */
    WALLPAPER,

    LIGHT,
    DARK,

    /** A colour the user picked ([WidgetPalette.SWATCHES]). */
    COLOUR,
    ;

    companion object {
        /** What this phone can draw: the wallpaper palette needs Android 12. */
        val available: List<Background>
            get() = entries.filter { it != WALLPAPER || Build.VERSION.SDK_INT >= Build.VERSION_CODES.S }
    }
}

/** The widget's corner. DEFAULT is the phone's own, as Android asks. */
enum class Corners { DEFAULT, ROUND, SOFT, SQUARE }

/**
 * How one widget looks, kept per widget as One UI keeps its own widgets'
 * options: the background, the corner, the transparency, and whether a
 * light background turns dark with the phone.
 */
data class WidgetStyle(
    val background: Background,
    val colour: Int = 0,
    val corners: Corners = Corners.DEFAULT,
    val transparency: Int = 0,
    val matchDarkMode: Boolean = true,
    /** Whether the user picked [corners] themselves (never inferred from a save). */
    val cornersChosen: Boolean = false,
    /** The text size slider: 90..130 percent in tens; 100 is the widget as designed (WidgetIds.TEXT). */
    val textScale: Int = 100,
    /**
     * Roundness the user set on the slider, 0..100 in tens; -1 when it
     * follows [corners]' own (Square 10%, Soft 40%, Round 100%).
     */
    val roundness: Int = -1,
    /** Which Daily colour: 0 the sky, then [WidgetDaily.KINDS] in order. */
    val daily: Int = 0,
) {
    /**
     * The corners to draw: a widget stretched wide gets Soft corners, as
     * One UI's large widgets have, unless the user picked corners themselves.
     */
    fun cornersFor(wide: Boolean): Corners = if (wide && !cornersChosen) Corners.SOFT else corners

    /** This style as drawn at a size: Soft corners when stretched wide, until the user picks. */
    fun drawnAt(wide: Boolean): WidgetStyle =
        if (wide && !cornersChosen) copy(corners = Corners.SOFT, roundness = -1) else this

    /** The roundness step drawn (0..10, WidgetRadii), or null for the phone's own corners. */
    val step: Int?
        get() = when {
            corners == Corners.DEFAULT -> null
            roundness >= 0 -> (roundness / 10).coerceIn(0, 10)
            else -> presetStep(corners)
        }

    /**
     * Whether "Match dark mode" means anything for this background: a
     * coloured one turns dark with the phone (the wallpaper palette too), and
     * so does Light, every widget's default (owner's call, 2026-12-12: light
     * in light mode, dark in dark mode). Dark is dark, as picked, and the
     * Daily colour is its own.
     */
    val matchApplies: Boolean
        get() = background == Background.COLOUR || background == Background.WALLPAPER || background == Background.LIGHT

    /** Whether the widget draws dark, given the phone's mode now. */
    fun dark(phoneDark: Boolean): Boolean = when (background) {
        Background.DARK -> true
        Background.DAILY -> false
        else -> matchDarkMode && phoneDark
    }

    /** The light and dark renderings differ only while this holds. */
    val followsPhone: Boolean get() = matchApplies && matchDarkMode

    /** The background's alpha, 0..255, from the transparency percentage. */
    val backgroundAlpha: Int get() = ((100 - transparency.coerceIn(0, 100)) * 255 / 100.0).roundToInt()

    companion object {
        private const val PREFS = "today_widget"

        /** The text size slider's ends, percent. */
        const val TEXT_MIN = 90
        const val TEXT_MAX = 130

        /** Each named corner's roundness step: Square 10%, Soft 40%, Round 100%. */
        fun presetStep(c: Corners): Int? = when (c) {
            Corners.DEFAULT -> null
            Corners.SQUARE -> 1
            Corners.SOFT -> 4
            Corners.ROUND -> 10
        }

        /** A new widget lets a little of the wallpaper through (owner's pick, 2026-12-02). */
        const val DEFAULT_TRANSPARENCY = 6

        fun default(kind: WidgetKind) = WidgetStyle(
            background = kind.defaultBackground, colour = kind.defaultColour, corners = kind.defaultCorners,
            transparency = DEFAULT_TRANSPARENCY,
        )

        fun load(context: Context, id: Int, kind: WidgetKind): WidgetStyle {
            val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val fallback = default(kind)
            val bg = Background.entries.getOrNull(p.getInt("bg_$id", -1))
                ?.takeIf { it in Background.available } ?: fallback.background
            return WidgetStyle(
                background = bg,
                colour = p.getInt("colour_$id", fallback.colour).coerceIn(0, WidgetPalette.SWATCHES.size - 1),
                corners = Corners.entries.getOrNull(p.getInt("corners_$id", -1)) ?: fallback.corners,
                transparency = p.getInt("transparency_$id", fallback.transparency).coerceIn(0, 100),
                matchDarkMode = p.getBoolean("match_$id", true),
                cornersChosen = p.getBoolean("corners_set_$id", false),
                // The slider's percent; a widget from before the slider keeps its
                // Large (120%) or Larger (130%).
                textScale = p.getInt("textpct_$id", when (p.getInt("text_$id", 0)) { 1 -> 120; 2 -> 130; else -> 100 })
                    .let { (it / 10 * 10).coerceIn(TEXT_MIN, TEXT_MAX) },
                roundness = p.getInt("round_$id", -1).let { if (it < 0) -1 else it.coerceIn(0, 100) },
                daily = p.getInt("daily_$id", 0).coerceIn(0, WidgetDaily.KINDS.size),
            )
        }

        fun save(context: Context, id: Int, s: WidgetStyle) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putInt("bg_$id", s.background.ordinal)
                .putInt("colour_$id", s.colour)
                .putInt("corners_$id", s.corners.ordinal)
                .putInt("transparency_$id", s.transparency.coerceIn(0, 100))
                .putBoolean("match_$id", s.matchDarkMode)
                .putBoolean("corners_set_$id", s.cornersChosen)
                .putInt("textpct_$id", s.textScale)
                .remove("text_$id")
                .putInt("round_$id", s.roundness)
                .putInt("daily_$id", s.daily)
                .apply()
        }

        fun delete(context: Context, ids: IntArray) {
            val e = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            for (id in ids) {
                for (k in listOf("bg_", "colour_", "corners_", "corners_set_", "transparency_", "match_", "text_", "textpct_", "round_", "daily_")) e.remove("$k$id")
            }
            e.apply()
        }

        /** A widget restored from a backup gets a new id: its look moves with it. */
        fun move(context: Context, from: IntArray, to: IntArray, kind: WidgetKind) {
            for (i in from.indices) {
                if (i >= to.size) break
                save(context, to[i], load(context, from[i], kind))
            }
            delete(context, from)
        }
    }
}

/** The app's settings the widgets follow, read from Flutter's own store. */
data class AppLook(val accentIndex: Int, val mondayFirst: Boolean) {
    companion object {
        /**
         * shared_preferences' legacy store (Settings.load uses
         * SharedPreferences.getInstance): file "FlutterSharedPreferences",
         * every key prefixed "flutter.", every int stored as a Long. The
         * defaults are the app's own (Settings.accent, Settings.mondayFirst).
         */
        const val FLUTTER_PREFS = "FlutterSharedPreferences"
        const val ACCENT_KEY = "flutter.accent"
        const val MONDAY_KEY = "flutter.monday_first"
        const val DEFAULT_ACCENT = 4 // Sunset

        fun read(context: Context): AppLook {
            val p = context.getSharedPreferences(FLUTTER_PREFS, Context.MODE_PRIVATE)
            val accent = try {
                p.getLong(ACCENT_KEY, DEFAULT_ACCENT.toLong()).toInt()
            } catch (e: ClassCastException) {
                DEFAULT_ACCENT
            }
            val monday = try {
                p.getBoolean(MONDAY_KEY, true)
            } catch (e: ClassCastException) {
                true
            }
            return AppLook(accent.coerceIn(0, WidgetPalette.ACCENTS.size - 1), monday)
        }
    }
}

/**
 * The colours of one rendering. Light and Dark are One UI's (lib/ui/one_ui.dart
 * OnePalette) with the app's accent, made readable the way the app makes it.
 * A picked colour builds the same roles from that colour: soft in light,
 * deep in dark.
 */
class WidgetPalette private constructor(
    val background: Int,
    val ink: Int,
    val sub: Int,
    val track: Int,
    /** The ring's fill (the app's ring colour). */
    val accent: Int,
    /** Small accent text, the weekday: 4.5:1 against the background. */
    val accentText: Int,
    val pill: Int,
    val pillInk: Int,
) {
    companion object {
        /** lib/state/settings.dart `accents`, in order. */
        val ACCENTS = intArrayOf(
            0xFFD9584A.toInt(), // Coral
            0xFF3B7BDB.toInt(), // Ocean
            0xFF7068E0.toInt(), // Iris
            0xFF14A37F.toInt(), // Mint
            0xFFF08A1D.toInt(), // Sunset
            0xFFD04F80.toInt(), // Rose
            0xFF474C54.toInt(), // Graphite
        )

        /**
         * Solid colours, as One UI's Weather cards: a muted mid-tone, white
         * text on it. Each holds 4.5:1 against white.
         */
        val SOLIDS = intArrayOf(
            0xFF4672CE.toInt(), // Periwinkle
            0xFF6A6CBD.toInt(), // Lavender
            0xFF8767AC.toInt(), // Plum
            0xFFB75374.toInt(), // Berry
            0xFFAA623D.toInt(), // Clay
            0xFF517C82.toInt(), // Slate
            0xFF5A7C65.toInt(), // Sage
            0xFF6B7A4A.toInt(), // Moss
            0xFF667690.toInt(), // Storm
            0xFF3E5288.toInt(), // Navy
            // The Daily colour's skies, to keep all day (drawn from sky_*):
            // each one's middle stop, which the text roles read against.
            0xFFA2A6AE.toInt(), // Dawn
            0xFF95B8D6.toInt(), // Morning
            0xFF8BB9DD.toInt(), // Day
            0xFF6C9EBC.toInt(), // Afternoon
            0xFF90A0AD.toInt(), // Driftwood
            0xFF6F8FA3.toInt(), // Evening
            0xFF7E8794.toInt(), // Sundown
            0xFF58678A.toInt(), // Dusk
            0xFF0E1014.toInt(), // Night (near black, as dark mode)
            // After the skies, so no saved choice moves: picked by hand only.
            0xFF81ACCD.toInt(), // Bay (a deeper Day blue)
        )

        /** The colours a widget can be painted in: the app's seven, three more (soft), then the solids. */
        val SWATCHES = ACCENTS + intArrayOf(
            0xFF0E9AA7.toInt(), // Teal
            0xFFB8863B.toInt(), // Ochre
            0xFF8A5CD6.toInt(), // Violet
        ) + SOLIDS
        val SWATCH_NAMES = listOf(
            "Coral", "Ocean", "Iris", "Mint", "Sunset", "Rose", "Graphite", "Teal", "Ochre", "Violet",
            "Periwinkle", "Lavender", "Plum", "Berry", "Clay", "Slate", "Sage", "Moss", "Storm", "Navy",
            "Dawn", "Morning", "Day", "Afternoon", "Late day", "Evening", "Sundown", "Dusk", "Night",
            "Bay",
        )

        /** The Daily colour's skies in [SOLIDS], dawn to night. */
        const val SKY_COUNT = 9

        /** The gradients before the skies in [SOLIDS]. */
        private const val GRADIENT_COUNT = 10

        /** Where the solids start in [SWATCHES]. */
        val SOLID_START = SWATCHES.size - SOLIDS.size

        fun isSolid(swatch: Int): Boolean = swatch >= SOLID_START

        /** Where the skies start in [SWATCHES]; the sky-like extras (Bay) follow them. */
        val SKY_START get() = SOLID_START + GRADIENT_COUNT

        /** The swatches after the nine skies, offered in the Sky group. */
        val SKY_EXTRAS get() = (SKY_START + SKY_COUNT until SWATCHES.size).toList()

        /** One UI's light or dark block, with the app's accent. */
        fun oneUi(dark: Boolean, accentIndex: Int): WidgetPalette {
            val raw = ACCENTS[accentIndex.coerceIn(0, ACCENTS.size - 1)]
            val bg = block(dark)
            val primary = readablePrimary(raw, dark)
            val text = towards(primary, bg, 4.5, dark)
            return WidgetPalette(
                background = bg,
                ink = if (dark) 0xFFFCFCFF.toInt() else 0xFF010102.toInt(),
                sub = if (dark) 0xFF9A9AA0.toInt() else 0xFF6F6F75.toInt(),
                track = if (dark) 0xFF3A3A3D.toInt() else 0xFFE4E4E7.toInt(),
                accent = ringColor(raw, dark),
                accentText = text,
                pill = withAlpha(primary, if (dark) 0.22 else 0.12),
                pillInk = text,
            )
        }

        /** A background in a picked colour: soft in light, deep in dark; a solid as is, white on it. */
        fun colour(swatch: Int, dark: Boolean): WidgetPalette {
            val c = SWATCHES[swatch.coerceIn(0, SWATCHES.size - 1)]
            if (isSolid(swatch)) {
                // A light sky (none at present): dark text and its accent, as on Daily.
                Sky.lightOf(c)?.let { return lightSky(it) }
                // Drawn as its gradient (WidgetSolids), the same in dark mode as
                // One UI's Weather cards; the roles read against its top.
                val bg = c
                val white = 0xFFFFFFFF.toInt()
                return WidgetPalette(
                    background = bg,
                    ink = white,
                    sub = mix(white, bg, 0.9),
                    track = mix(white, bg, 0.32),
                    accent = white,
                    accentText = white,
                    pill = withAlpha(white, 0.2),
                    pillInk = white,
                )
            }
            val h = Hsl.of(c)
            val grey = h.s < 0.2
            val s = if (grey) h.s else min(h.s, 0.75)
            val bg = Hsl(h.h, if (grey) s else s * 0.55, if (dark) 0.17 else 0.92).toColor(c)
            val accent = towards(Hsl(h.h, s, if (dark) 0.70 else 0.42).toColor(c), bg, 3.0, dark)
            val text = towards(accent, bg, 4.5, dark)
            return WidgetPalette(
                background = bg,
                ink = Hsl(h.h, if (grey) 0.05 else 0.30, if (dark) 0.96 else 0.11).toColor(c),
                sub = towards(Hsl(h.h, if (grey) 0.04 else 0.18, if (dark) 0.74 else 0.36).toColor(c), bg, 4.5, dark),
                track = Hsl(h.h, if (grey) s else s * 0.45, if (dark) 0.30 else 0.83).toColor(c),
                accent = accent,
                accentText = text,
                pill = withAlpha(accent, if (dark) 0.24 else 0.16),
                pillInk = text,
            )
        }

        /** A light Daily sky's roles: its tinted ink and line, its accent. */
        fun lightSky(l: Sky.Light): WidgetPalette = WidgetPalette(
            background = l.centre,
            ink = l.ink,
            sub = l.sub,
            track = withAlpha(l.ink, 0.12),
            accent = l.accent,
            accentText = l.accent,
            pill = withAlpha(l.accent, 0.14),
            pillInk = l.accent,
        )

        private fun block(dark: Boolean) = if (dark) 0xFF000000.toInt() else 0xFFFCFCFF.toInt()

        /** [a] laid over [b] at [t] (0 to 1), opaque. */
        fun mix(a: Int, b: Int, t: Double): Int {
            fun ch(x: Int, shift: Int) = (x shr shift) and 0xFF
            fun m(shift: Int) = (ch(a, shift) * t + ch(b, shift) * (1 - t)).roundToInt()
            return (0xFF shl 24) or (m(16) shl 16) or (m(8) shl 8) or m(0)
        }

        fun withAlpha(c: Int, a: Double): Int = ((a * 255).roundToInt() shl 24) or (c and 0xFFFFFF)

        /**
         * Pal._readable (lib/ui/kit.dart): the accent as is, except a
         * near-grey one (Graphite) lifted to a bright silver in dark mode.
         */
        fun ringColor(c: Int, dark: Boolean): Int {
            if (!dark) return c
            val hsl = Hsl.of(c)
            return if (hsl.s < 0.35 && hsl.l < 0.62) hsl.withL(0.84).toColor(c) else c
        }

        /** OnePalette.readablePrimary, step for step. */
        fun readablePrimary(c: Int, dark: Boolean): Int {
            val bg = block(dark)
            var hsl = Hsl.of(c)
            var changed = false
            if (dark && hsl.l < 0.55) {
                hsl = hsl.withL(if (hsl.s < 0.35) 0.84 else 0.66)
                changed = true
            }
            if (!dark && hsl.l > 0.62) {
                hsl = hsl.withL(0.48)
                changed = true
            }
            var i = 0
            while (i < 40 && contrast(hsl.toColor(c), bg) < 3) {
                hsl = hsl.withL((hsl.l + if (dark) 0.02 else -0.02).coerceIn(0.0, 1.0))
                changed = true
                i++
            }
            return if (changed) hsl.toColor(c) else c
        }

        /** OnePalette._towards: stepped away from [bg] until [ratio] holds. */
        fun towards(c: Int, bg: Int, ratio: Double, dark: Boolean): Int {
            if (contrast(c, bg) >= ratio) return c
            var hsl = Hsl.of(c)
            var i = 0
            while (i < 50 && contrast(hsl.toColor(c), bg) < ratio) {
                hsl = hsl.withL((hsl.l + if (dark) 0.02 else -0.02).coerceIn(0.0, 1.0))
                i++
            }
            return hsl.toColor(c)
        }

        /** Flutter's Color.computeLuminance. */
        fun luminance(c: Int): Double {
            fun lin(v: Int): Double {
                val x = v / 255.0
                return if (x <= 0.03928) x / 12.92 else ((x + 0.055) / 1.055).pow(2.4)
            }
            return 0.2126 * lin((c shr 16) and 0xFF) + 0.7152 * lin((c shr 8) and 0xFF) + 0.0722 * lin(c and 0xFF)
        }

        fun contrast(a: Int, b: Int): Double {
            val l1 = luminance(a)
            val l2 = luminance(b)
            return (max(l1, l2) + 0.05) / (min(l1, l2) + 0.05)
        }
    }
}

/** Flutter's HSLColor, so a colour stepped here lands where Dart's lands. */
data class Hsl(val h: Double, val s: Double, val l: Double) {
    fun withL(v: Double) = copy(l = v)

    /** Back to an ARGB colour, keeping [like]'s alpha. */
    fun toColor(like: Int): Int {
        val chroma = (1.0 - abs(2.0 * l - 1.0)) * s
        val secondary = chroma * (1.0 - abs(((h / 60.0) % 2.0) - 1.0))
        val match = l - chroma / 2.0
        val (r, g, b) = when {
            h < 60.0 -> Triple(chroma, secondary, 0.0)
            h < 120.0 -> Triple(secondary, chroma, 0.0)
            h < 180.0 -> Triple(0.0, chroma, secondary)
            h < 240.0 -> Triple(0.0, secondary, chroma)
            h < 300.0 -> Triple(secondary, 0.0, chroma)
            else -> Triple(chroma, 0.0, secondary)
        }
        fun ch(v: Double) = ((v + match) * 0xFF).roundToInt().coerceIn(0, 255)
        return (like and 0xFF000000.toInt()) or (ch(r) shl 16) or (ch(g) shl 8) or ch(b)
    }

    companion object {
        fun of(c: Int): Hsl {
            val r = ((c shr 16) and 0xFF) / 255.0
            val g = ((c shr 8) and 0xFF) / 255.0
            val b = (c and 0xFF) / 255.0
            val mx = max(r, max(g, b))
            val mn = min(r, min(g, b))
            val delta = mx - mn
            val hue = when {
                mx == 0.0 || delta == 0.0 -> 0.0
                mx == r -> 60.0 * (((g - b) / delta) % 6)
                mx == g -> 60.0 * (((b - r) / delta) + 2)
                else -> 60.0 * (((r - g) / delta) + 4)
            }.let { if (it.isNaN()) 0.0 else if (it < 0) it + 360.0 else it }
            val light = (mx + mn) / 2.0
            // Flutter: min == max ? 0 : clamp(...). Testing delta (not the
            // lightness) also keeps black and white out of a 0/0.
            val sat = if (delta == 0.0) 0.0 else (delta / (1.0 - abs(2 * light - 1))).coerceIn(0.0, 1.0)
            return Hsl(hue, sat, light)
        }
    }
}

/**
 * One colour role on a widget: either a fixed colour (one for light, one
 * for dark, the same twice when it does not follow the phone) or one of the
 * wallpaper palette's colour resources, which the home screen resolves as
 * it draws.
 */
sealed interface Paint {
    data class Fixed(val light: Int, val dark: Int = light) : Paint
    data class Res(val res: Int) : Paint
}

/** Every colour role of one widget, resolved from its style and today. */
class Look(
    /** The background drawable: a shape coloured by [bg], or a gradient drawn as is. */
    val bgDrawable: Int,
    val bg: Paint?,
    val ink: Paint,
    val sub: Paint,
    val accentText: Paint,
    val accent: Paint,
    val track: Paint,
    val pill: Paint,
    val pillInk: Paint,
    /** The countdown icons: their own colours (null) or one paint for all. */
    val icons: Paint?,
    /** The faint corner glyph on the Daily colour (0: none). */
    val art: Int,
    /** The corner glyph's colour: white on a deep background, the ink on a light one. */
    val artTint: Int = 0xFFFFFFFF.toInt(),
    /** Whether fixed colours follow the phone's dark mode. */
    val follows: Boolean,
    /** An inner card's fill (the Today tab's cards): a faint lift off the background. */
    val card: Paint,
    /** Text on the accent (today's number in its circle). */
    val onAccent: Paint,
) {
    companion object {
        /** The Coming up icons' own colours (the Today tab's). */
        val ICON_COLOURS = intArrayOf(
            0xFFF08A1D.toInt(), // weekend, sun
            0xFF1E7BF2.toInt(), // next month, calendar
            0xFFE5407F.toInt(), // New Year, confetti
            0xFF6A4CF5.toInt(), // leap day, a calendar with one day added
        )

        /** The Coming up icons, in the Today tab's order. */
        val ICONS = intArrayOf(R.drawable.wi_weekend, R.drawable.wi_month, R.drawable.wi_new_year, R.drawable.wi_leap)

        /** Days with their own Daily colour: New Year's Day and Eve, the leap day. */
        fun special(month: Int, day: Int): Boolean =
            (month == 1 && day == 1) || (month == 12 && day == 31) || (month == 2 && day == 29)

        /**
         * [hour] picks the Daily colour's sky (0 to 23, the phone's clock);
         * the other backgrounds ignore it.
         */
        fun of(
            style: WidgetStyle,
            app: AppLook,
            f: TodayFacts,
            hour: Int = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY),
        ): Look {
            val c = style.step
            return when (style.background) {
                Background.DAILY -> {
                    val white = Paint.Fixed(0xFFFFFFFF.toInt())
                    val soft = Paint.Fixed(0xE0FFFFFF.toInt())
                    val special = special(f.month, f.day)
                    // Drawn for now, the minute counts (phases change on the half
                    // hour); drawn for another hour (a preview), its start.
                    val cal = java.util.Calendar.getInstance()
                    val minute = if (cal.get(java.util.Calendar.HOUR_OF_DAY) == hour) cal.get(java.util.Calendar.MINUTE) else 0
                    val key = if (special) "special" else Sky.phase(hour, minute)
                    val art = when {
                        special -> R.drawable.wi_sparkle
                        f.weekday >= TodayFacts.SATURDAY -> R.drawable.wi_weekend
                        else -> 0
                    }
                    // A light phase (Summer's white haze by day): dark text, its accent.
                    val kind = WidgetDaily.KINDS.getOrNull(style.daily - 1)
                    (kind?.let { WidgetDaily.LIGHT[it]?.get(key) } ?: Sky.LIGHT[key])?.let { l ->
                        val p = WidgetPalette.lightSky(l)
                        return Look(
                            bgDrawable = dailyDrawable(key, c, style.daily),
                            bg = null,
                            ink = Paint.Fixed(p.ink), sub = Paint.Fixed(p.sub),
                            accentText = Paint.Fixed(p.accentText), accent = Paint.Fixed(p.accent),
                            track = Paint.Fixed(p.track), pill = Paint.Fixed(p.pill), pillInk = Paint.Fixed(p.pillInk),
                            // The countdown icons keep their own colours, as on Light.
                            icons = null,
                            art = art,
                            artTint = l.ink,
                            follows = false,
                            card = Paint.Fixed(0x0D000000),
                            onAccent = white,
                        )
                    }
                    Look(
                        bgDrawable = dailyDrawable(key, c, style.daily),
                        bg = null,
                        ink = white, sub = soft, accentText = Sky.LABEL[key]?.let { Paint.Fixed(it) } ?: white, accent = white,
                        track = Paint.Fixed(0x47FFFFFF), pill = Paint.Fixed(0x33FFFFFF), pillInk = white,
                        icons = white,
                        art = art,
                        follows = false,
                        card = Paint.Fixed(0x29FFFFFF),
                        // Today's circle is white: its number takes the day's deep colour.
                        onAccent = Paint.Fixed(0xFF1C1B33.toInt()),
                    )
                }
                Background.WALLPAPER -> {
                    fun r(auto: Int, light: Int) = Paint.Res(if (style.matchDarkMode) auto else light)
                    Look(
                        bgDrawable = shapeDrawable(c),
                        bg = r(R.color.wda_bg, R.color.wdl_bg),
                        ink = r(R.color.wda_ink, R.color.wdl_ink),
                        sub = r(R.color.wda_sub, R.color.wdl_sub),
                        accentText = r(R.color.wda_accent_text, R.color.wdl_accent_text),
                        accent = r(R.color.wda_accent, R.color.wdl_accent),
                        track = r(R.color.wda_track, R.color.wdl_track),
                        pill = r(R.color.wda_pill, R.color.wdl_pill),
                        pillInk = r(R.color.wda_pill_ink, R.color.wdl_pill_ink),
                        icons = null, art = 0, follows = false,
                        card = r(R.color.wda_pill, R.color.wdl_pill),
                        onAccent = r(R.color.wda_bg, R.color.wdl_bg),
                    )
                }
                else -> {
                    val (light, dark) = when (style.background) {
                        Background.COLOUR -> WidgetPalette.colour(style.colour, false) to WidgetPalette.colour(style.colour, true)
                        else -> WidgetPalette.oneUi(false, app.accentIndex) to WidgetPalette.oneUi(true, app.accentIndex)
                    }
                    // A colour follows the phone only with "Match dark mode";
                    // Light is the light rendering and Dark the dark one in both.
                    val lo = if (style.background == Background.DARK) dark else light
                    val hi = if (style.background == Background.DARK || style.followsPhone) dark else light
                    fun p(role: (WidgetPalette) -> Int) = Paint.Fixed(role(lo), role(hi))
                    val solid = style.background == Background.COLOUR && WidgetPalette.isSolid(style.colour)
                    // A light sky solid (none at present) is drawn as is, but reads as Light.
                    val lightSky = if (solid) Sky.lightOf(WidgetPalette.SWATCHES[style.colour]) else null
                    val lightSolid = lightSky != null
                    Look(
                        // A solid is its gradient, drawn as is; the rest a shape in the colour.
                        bgDrawable = if (solid) cornered(WidgetSolids.DRAWABLES[style.colour - WidgetPalette.SOLID_START][0], c) else shapeDrawable(c),
                        bg = if (solid) null else p { it.background },
                        ink = p { it.ink }, sub = p { it.sub },
                        accentText = p { it.accentText }, accent = p { it.accent },
                        track = p { it.track }, pill = p { it.pill }, pillInk = p { it.pillInk },
                        // On a solid colour the icons are white, as on the Daily sky.
                        icons = if (solid && !lightSolid) Paint.Fixed(0xFFFFFFFF.toInt()) else null,
                        artTint = lightSky?.ink ?: 0xFFFFFFFF.toInt(),
                        art = 0,
                        follows = style.followsPhone,
                        // A faint lift: darker on a light background, lighter on a dark one;
                        // frosted on a solid, as on the Daily sky.
                        card = p {
                            when {
                                lightSolid -> 0x0D000000
                                solid -> 0x29FFFFFF
                                WidgetPalette.luminance(it.background) > 0.4 -> 0x0B000000
                                else -> 0x17FFFFFF
                            }
                        },
                        onAccent = p { it.background },
                    )
                }
            }
        }

        /** A corner-carrying drawable ([default], the phone's own corners) at roundness [step]; null: the phone's own. */
        fun cornered(default: Int, step: Int?): Int = if (step == null) default else WidgetRadii.of(default, step)

        fun shapeDrawable(step: Int?): Int = cornered(R.drawable.widget_bg_default, step)

        fun outlineDrawable(step: Int?): Int = cornered(R.drawable.widget_outline_default, step)

        /** The Daily gradient for a [Sky] phase (or "special"), at roundness [step] (tool-generated drawables). */
        fun dailyDrawable(key: String, step: Int?, daily: Int = 0): Int {
            // Another kind of Daily (special days stay the sky's own).
            WidgetDaily.KINDS.getOrNull(daily - 1)?.let { kind ->
                WidgetDaily.DRAWABLES[kind]?.get(key)?.let { return cornered(it, step) }
            }
            val table = DAILY[key] ?: DAILY.getValue(Sky.DAY)
            return cornered(table[0], step)
        }

        private val DAILY: Map<String, IntArray> = mapOf(
            Sky.DAWN to intArrayOf(R.drawable.sky_dawn_default, R.drawable.sky_dawn_round, R.drawable.sky_dawn_soft, R.drawable.sky_dawn_square),
            Sky.MORNING to intArrayOf(R.drawable.sky_morning_default, R.drawable.sky_morning_round, R.drawable.sky_morning_soft, R.drawable.sky_morning_square),
            Sky.DAY to intArrayOf(R.drawable.sky_day_default, R.drawable.sky_day_round, R.drawable.sky_day_soft, R.drawable.sky_day_square),
            Sky.AFTERNOON to intArrayOf(R.drawable.sky_afternoon_default, R.drawable.sky_afternoon_round, R.drawable.sky_afternoon_soft, R.drawable.sky_afternoon_square),
            Sky.DRIFTWOOD to intArrayOf(R.drawable.sky_driftwood_default, R.drawable.sky_driftwood_round, R.drawable.sky_driftwood_soft, R.drawable.sky_driftwood_square),
            Sky.EVENING to intArrayOf(R.drawable.sky_evening_default, R.drawable.sky_evening_round, R.drawable.sky_evening_soft, R.drawable.sky_evening_square),
            Sky.SUNDOWN to intArrayOf(R.drawable.sky_sundown_default, R.drawable.sky_sundown_round, R.drawable.sky_sundown_soft, R.drawable.sky_sundown_square),
            Sky.DUSK to intArrayOf(R.drawable.sky_dusk_default, R.drawable.sky_dusk_round, R.drawable.sky_dusk_soft, R.drawable.sky_dusk_square),
            Sky.NIGHT to intArrayOf(R.drawable.sky_night_default, R.drawable.sky_night_round, R.drawable.sky_night_soft, R.drawable.sky_night_square),
            "special" to intArrayOf(R.drawable.day_special_default, R.drawable.day_special_round, R.drawable.day_special_soft, R.drawable.day_special_square),
        )
    }
}

/**
 * The Daily colour follows the sky through nine phases, dawn to night,
 * by the phone's clock. The widgets redraw at each change (an inexact alarm,
 * booked only while a widget is placed; a few minutes late is fine for a sky).
 */
object Sky {
    const val DAWN = "dawn"
    const val MORNING = "morning"
    const val DAY = "day"
    const val AFTERNOON = "afternoon"
    const val DRIFTWOOD = "driftwood"
    const val EVENING = "evening"
    const val SUNDOWN = "sundown"
    const val DUSK = "dusk"
    const val NIGHT = "night"

    /**
     * A light phase: its gradient centre, its accent (the caps label, bars),
     * and its ink and softer line, each tinted toward the phase rather than
     * flat black or grey. All read 4.5:1 or more across the whole gradient.
     */
    class Light(val centre: Int, val accent: Int, val ink: Int, val sub: Int)

    /**
     * The caps label (NIGHT, WEDNESDAY) takes a colour of its sky's hour, as
     * the dark look's is orange (owner, 2026-12-16: "like the orange at
     * night, likewise at other times"), a notch deeper than a pastel so it
     * reads as a colour ("slightly more dark"). The time and the rest stay white.
     */
    val LABEL: Map<String, Int> = mapOf(
        DAWN to 0xFFFFB694.toInt(),      // peach blush
        MORNING to 0xFFFFDA70.toInt(),   // morning sun
        DAY to 0xFFFFE975.toInt(),       // sunlight
        AFTERNOON to 0xFFFFD257.toInt(), // warm gold
        DRIFTWOOD to 0xFFF2C98E.toInt(), // sand
        EVENING to 0xFFFFB669.toInt(),   // apricot
        SUNDOWN to 0xFFFF9E63.toInt(),   // coral
        DUSK to 0xFFF09FD8.toInt(),      // lilac
        NIGHT to 0xFFF4AB5C.toInt(),     // the dark look's orange
    )
    // None: every phase takes white text, as One UI's weather card does.
    val LIGHT: Map<String, Light> = emptyMap()

    /** The light phase whose centre is [colour] (a sky swatch); null for any other. */
    fun lightOf(colour: Int): Light? = LIGHT.values.firstOrNull { it.centre == colour }

    /** The minute of the day each phase starts, in order: dawn 5:00, morning 7:00,
     *  day 10:00, afternoon 15:00, driftwood 16:30, evening 17:00, sundown 17:30, dusk 18:30, night 20:00. */
    val STARTS = intArrayOf(5 * 60, 7 * 60, 10 * 60, 15 * 60, 16 * 60 + 30, 17 * 60, 17 * 60 + 30, 18 * 60 + 30, 20 * 60)
    private val ORDER = arrayOf(DAWN, MORNING, DAY, AFTERNOON, DRIFTWOOD, EVENING, SUNDOWN, DUSK, NIGHT)

    /** The phase at [hour]:[minute]; before dawn is still night. */
    fun phase(hour: Int, minute: Int = 0): String {
        val m = hour * 60 + minute
        val i = STARTS.indexOfLast { it <= m }
        return if (i < 0) NIGHT else ORDER[i]
    }

    /** A phase's centre colour in Daily kind [daily] (0: the sky). */
    fun centre(phase: String, daily: Int): Int =
        WidgetDaily.KINDS.getOrNull(daily - 1)?.let { WidgetDaily.CENTRES[it]?.get(phase) } ?: centre(phase)

    /** A phase's centre colour (its swatch); the night's for "special" or an unknown key. */
    fun centre(phase: String): Int {
        val i = ORDER.indexOf(phase).let { if (it < 0) ORDER.size - 1 else it }
        return WidgetPalette.SWATCHES[WidgetPalette.SKY_START + i]
    }

    /** The phase now, by the phone's clock. */
    fun now(): String {
        val c = java.util.Calendar.getInstance()
        return phase(c.get(java.util.Calendar.HOUR_OF_DAY), c.get(java.util.Calendar.MINUTE))
    }

    /** The next moment the phase changes after [nowMs] in [zone], built from the calendar so a clock change lands right. */
    fun nextChange(nowMs: Long, zone: java.util.TimeZone): Long {
        val c = java.util.Calendar.getInstance(zone)
        c.timeInMillis = nowMs
        val now = c.get(java.util.Calendar.HOUR_OF_DAY) * 60 + c.get(java.util.Calendar.MINUTE)
        var next = STARTS.firstOrNull { it > now }
        if (next == null) {
            c.add(java.util.Calendar.DAY_OF_YEAR, 1)
            next = STARTS[0]
        }
        c.set(java.util.Calendar.HOUR_OF_DAY, next / 60)
        c.set(java.util.Calendar.MINUTE, next % 60)
        c.set(java.util.Calendar.SECOND, 0)
        c.set(java.util.Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }
}

/**
 * The part of the day the Time widget names over the time, where Today names
 * the weekday: morning 5 to 12, afternoon 12 to 17, evening 17 to 21, night.
 */
object DayPart {
    /** The hours a part starts, in order. */
    val STARTS = intArrayOf(5, 12, 17, 21)

    /** The parts in the day's order, as the Time row's steps show them. */
    val ORDER = listOf("MORNING", "AFTERNOON", "EVENING", "NIGHT")

    fun of(hour: Int): String = when (hour) {
        in 5..11 -> "MORNING"
        in 12..16 -> "AFTERNOON"
        in 17..20 -> "EVENING"
        else -> "NIGHT"
    }

    /** The next moment the part changes after [nowMs] in [zone]. */
    fun nextChange(nowMs: Long, zone: java.util.TimeZone): Long {
        val c = java.util.Calendar.getInstance(zone)
        c.timeInMillis = nowMs
        val hour = c.get(java.util.Calendar.HOUR_OF_DAY)
        val next = STARTS.firstOrNull { it > hour }
        if (next == null) {
            c.add(java.util.Calendar.DAY_OF_YEAR, 1)
            c.set(java.util.Calendar.HOUR_OF_DAY, STARTS[0])
        } else {
            c.set(java.util.Calendar.HOUR_OF_DAY, next)
        }
        c.set(java.util.Calendar.MINUTE, 0)
        c.set(java.util.Calendar.SECOND, 0)
        c.set(java.util.Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }
}
