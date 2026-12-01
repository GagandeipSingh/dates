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
    /** One UI's dynamic widget: the Daily colour, the date large. */
    TODAY(Background.DAILY),

    /** One UI's plain widget, centred: ring, date, weekday. */
    DATE(Background.LIGHT),

    /** The nearest date large, the next three in a card; on the Slate gradient, soft corners. */
    UPCOMING(Background.COLOUR, Corners.SOFT, WidgetPalette.SOLID_START + 5),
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
) {
    /**
     * The corners to draw: a widget stretched wide gets Soft corners, as
     * One UI's large widgets have, unless the user picked corners themselves.
     */
    fun cornersFor(wide: Boolean): Corners = if (wide && !cornersChosen) Corners.SOFT else corners

    /**
     * Whether "Match dark mode" means anything for this background: a light
     * or coloured one turns dark with the phone (the wallpaper palette too).
     * Dark is dark already, and the Daily colour is its own.
     */
    val matchApplies: Boolean
        get() = background == Background.LIGHT || background == Background.COLOUR ||
            background == Background.WALLPAPER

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

        fun default(kind: WidgetKind) = WidgetStyle(background = kind.defaultBackground, colour = kind.defaultColour, corners = kind.defaultCorners)

        fun load(context: Context, id: Int, kind: WidgetKind): WidgetStyle {
            val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val fallback = default(kind)
            val bg = Background.entries.getOrNull(p.getInt("bg_$id", -1))
                ?.takeIf { it in Background.available } ?: fallback.background
            return WidgetStyle(
                background = bg,
                colour = p.getInt("colour_$id", fallback.colour).coerceIn(0, WidgetPalette.SWATCHES.size - 1),
                corners = Corners.entries.getOrNull(p.getInt("corners_$id", -1)) ?: fallback.corners,
                transparency = p.getInt("transparency_$id", 0).coerceIn(0, 100),
                matchDarkMode = p.getBoolean("match_$id", true),
                cornersChosen = p.getBoolean("corners_set_$id", false),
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
                .apply()
        }

        fun delete(context: Context, ids: IntArray) {
            val e = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            for (id in ids) {
                for (k in listOf("bg_", "colour_", "corners_", "transparency_", "match_")) e.remove("$k$id")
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
        )

        /** Where the solids start in [SWATCHES]. */
        val SOLID_START = SWATCHES.size - SOLIDS.size

        fun isSolid(swatch: Int): Boolean = swatch >= SOLID_START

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

        private fun block(dark: Boolean) = if (dark) 0xFF17171A.toInt() else 0xFFFCFCFF.toInt()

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
            val c = style.corners
            return when (style.background) {
                Background.DAILY -> {
                    val white = Paint.Fixed(0xFFFFFFFF.toInt())
                    val soft = Paint.Fixed(0xE0FFFFFF.toInt())
                    val special = special(f.month, f.day)
                    Look(
                        bgDrawable = dailyDrawable(if (special) "special" else Sky.phase(hour), c),
                        bg = null,
                        ink = white, sub = soft, accentText = white, accent = white,
                        track = Paint.Fixed(0x47FFFFFF), pill = Paint.Fixed(0x33FFFFFF), pillInk = white,
                        icons = white,
                        art = when {
                            special -> R.drawable.wi_sparkle
                            f.weekday >= TodayFacts.SATURDAY -> R.drawable.wi_weekend
                            else -> 0
                        },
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
                    // Light follows the phone only with "Match dark mode";
                    // Dark is the dark rendering in both.
                    val lo = if (style.background == Background.DARK) dark else light
                    val hi = if (style.background == Background.DARK || style.matchDarkMode) dark else light
                    fun p(role: (WidgetPalette) -> Int) = Paint.Fixed(role(lo), role(hi))
                    val solid = style.background == Background.COLOUR && WidgetPalette.isSolid(style.colour)
                    Look(
                        // A solid is its gradient, drawn as is; the rest a shape in the colour.
                        bgDrawable = if (solid) WidgetSolids.DRAWABLES[style.colour - WidgetPalette.SOLID_START][c.ordinal] else shapeDrawable(c),
                        bg = if (solid) null else p { it.background },
                        ink = p { it.ink }, sub = p { it.sub },
                        accentText = p { it.accentText }, accent = p { it.accent },
                        track = p { it.track }, pill = p { it.pill }, pillInk = p { it.pillInk },
                        // On a solid colour the icons are white, as on the Daily sky.
                        icons = if (solid) Paint.Fixed(0xFFFFFFFF.toInt()) else null,
                        art = 0,
                        follows = style.followsPhone,
                        // A faint lift: darker on a light background, lighter on a dark one;
                        // frosted on a solid, as on the Daily sky.
                        card = p {
                            when {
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

        fun shapeDrawable(c: Corners): Int = when (c) {
            Corners.DEFAULT -> R.drawable.widget_bg_default
            Corners.ROUND -> R.drawable.widget_bg_round
            Corners.SOFT -> R.drawable.widget_bg_soft
            Corners.SQUARE -> R.drawable.widget_bg_square
        }

        fun outlineDrawable(c: Corners): Int = when (c) {
            Corners.DEFAULT -> R.drawable.widget_outline_default
            Corners.ROUND -> R.drawable.widget_outline_round
            Corners.SOFT -> R.drawable.widget_outline_soft
            Corners.SQUARE -> R.drawable.widget_outline_square
        }

        /** The Daily gradient for a [Sky] phase (or "special"), in corner [c] (tool-generated drawables). */
        fun dailyDrawable(key: String, c: Corners): Int {
            val table = DAILY[key] ?: DAILY.getValue(Sky.DAY)
            return table[c.ordinal]
        }

        private val DAILY: Map<String, IntArray> = mapOf(
            Sky.DAWN to intArrayOf(R.drawable.sky_dawn_default, R.drawable.sky_dawn_round, R.drawable.sky_dawn_soft, R.drawable.sky_dawn_square),
            Sky.DAY to intArrayOf(R.drawable.sky_day_default, R.drawable.sky_day_round, R.drawable.sky_day_soft, R.drawable.sky_day_square),
            Sky.GOLDEN to intArrayOf(R.drawable.sky_golden_default, R.drawable.sky_golden_round, R.drawable.sky_golden_soft, R.drawable.sky_golden_square),
            Sky.DUSK to intArrayOf(R.drawable.sky_dusk_default, R.drawable.sky_dusk_round, R.drawable.sky_dusk_soft, R.drawable.sky_dusk_square),
            Sky.NIGHT to intArrayOf(R.drawable.sky_night_default, R.drawable.sky_night_round, R.drawable.sky_night_soft, R.drawable.sky_night_square),
            "special" to intArrayOf(R.drawable.day_special_default, R.drawable.day_special_round, R.drawable.day_special_soft, R.drawable.day_special_square),
        )
    }
}

/**
 * The Daily colour follows the sky: dawn, day, golden hour, dusk and night,
 * by the phone's clock. The widgets redraw at each change (an inexact alarm,
 * booked only while a widget is placed; a few minutes late is fine for a sky).
 */
object Sky {
    const val DAWN = "dawn"
    const val DAY = "day"
    const val GOLDEN = "golden"
    const val DUSK = "dusk"
    const val NIGHT = "night"

    /** The hours a phase starts, in order: dawn 5, day 8, golden 16, dusk 18, night 20. */
    val STARTS = intArrayOf(5, 8, 16, 18, 20)

    fun phase(hour: Int): String = when (hour) {
        in 5..7 -> DAWN
        in 8..15 -> DAY
        in 16..17 -> GOLDEN
        in 18..19 -> DUSK
        else -> NIGHT
    }

    /** The next moment the phase changes after [nowMs] in [zone], built from the calendar so a clock change lands right. */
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
