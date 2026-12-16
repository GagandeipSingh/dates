package com.blessing.dates

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * A widget's settings, One UI's own widget options over a live preview of
 * the widget itself (its real views, at its own size):
 *
 *  - Background: Daily, Wallpaper (Android 12+), Light, Dark, Colour; with
 *    Colour, a row of colours to pick from.
 *  - Corners: System (the phone's own), Round, Soft, Square, and a
 *    Roundness slider for any step between square and fully round.
 *  - Text size: a slider, 90% to 130%.
 *  - Transparency, and Match dark mode (greyed out where it means nothing).
 *
 * Opened by the home screen: on Android 12+ from the widget's long-press
 * "Settings" (the widget is added with its default look first, as One UI's
 * own are); on 11 and older as the widget is added, where Cancel or Back
 * keeps it off the home screen, as Android expects of a widget's setup.
 *
 * Plain Android views on the phone's DeviceDefault theme, not Flutter: it
 * opens instantly on a slow phone, and the switch and slider are the
 * phone's own (One UI's on a Samsung), as on Samsung's widget settings.
 */
class TodayWidgetSettings : Activity() {

    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID
    private var kind = WidgetKind.TODAY
    private lateinit var style: WidgetStyle

    private lateinit var preview: FrameLayout
    private lateinit var bgOptions: LinearLayout
    private lateinit var colourOptions: LinearLayout
    private lateinit var cornerOptions: LinearLayout
    private lateinit var textSize: SeekBar
    private lateinit var textSizeValue: TextView
    private lateinit var roundness: SeekBar
    private lateinit var roundnessValue: TextView
    private lateinit var transparencyValue: TextView
    private lateinit var seek: SeekBar
    private lateinit var match: Switch
    private lateinit var matchRow: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        widgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        // Until Save: a widget being added is not kept (Android 11 and
        // older), and a reconfigured one keeps its old look.
        setResult(RESULT_CANCELED, resultIntent())

        // This screen is exported (the home screen opens it), so it acts
        // only on a widget that is really one of this app's.
        val info = AppWidgetManager.getInstance(this)?.getAppWidgetInfo(widgetId)
        val found = info?.takeIf { it.provider.packageName == packageName }
            ?.let { HomeWidgets.kindOf(it.provider.className) }
        if (found == null) {
            finish()
            return
        }
        kind = found

        style = savedInstanceState?.let {
            WidgetStyle(
                background = Background.entries.getOrNull(it.getInt(KEY_BG)) ?: kind.defaultBackground,
                colour = it.getInt(KEY_COLOUR),
                corners = Corners.entries.getOrNull(it.getInt(KEY_CORNERS)) ?: Corners.DEFAULT,
                transparency = it.getInt(KEY_TRANSPARENCY),
                matchDarkMode = it.getBoolean(KEY_MATCH),
                cornersChosen = it.getBoolean(KEY_CORNERS_SET),
                textScale = it.getInt(KEY_TEXT, 100),
                roundness = it.getInt(KEY_ROUND, -1),
                daily = it.getInt(KEY_DAILY, 0),
            )
        } ?: WidgetStyle.load(this, widgetId, kind)

        setContentView(R.layout.activity_widget_settings)
        edgeToEdge()

        preview = findViewById(R.id.preview)
        bgOptions = findViewById(R.id.bg_options)
        colourOptions = findViewById(R.id.colour_options)
        cornerOptions = findViewById(R.id.corner_options)
        textSize = findViewById(R.id.text_size)
        textSizeValue = findViewById(R.id.text_size_value)
        textSize.contentDescription = "Text size"
        textSize.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                if (fromUser) update(style.copy(textScale = WidgetStyle.TEXT_MIN + value * 10))
            }
            override fun onStartTrackingTouch(bar: SeekBar) {}
            override fun onStopTrackingTouch(bar: SeekBar) {}
        })
        roundness = findViewById(R.id.roundness)
        roundnessValue = findViewById(R.id.roundness_value)
        roundness.contentDescription = "Roundness"
        roundness.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                // A step on the slider is the user's own corner, whatever size the widget is.
                if (fromUser) {
                    update(style.copy(corners = if (style.corners == Corners.DEFAULT) Corners.ROUND else style.corners, roundness = value * 10, cornersChosen = true))
                }
            }
            override fun onStartTrackingTouch(bar: SeekBar) {}
            override fun onStopTrackingTouch(bar: SeekBar) {}
        })
        transparencyValue = findViewById(R.id.transparency_value)
        seek = findViewById(R.id.transparency)
        match = findViewById(R.id.match)
        matchRow = findViewById(R.id.match_row)

        // The stage shows the home wallpaper itself (the window shows it,
        // windowShowWallpaper): the page is painted everywhere but there, so
        // the widget is judged on the wallpaper it will sit on.
        val stage = findViewById<FrameLayout>(R.id.stage)
        val pageRoot = findViewById<View>(R.id.root)
        val hole = WallpaperHole(getColor(R.color.settings_field), dp(26f))
        pageRoot.background = hole
        val follow = {
            val r = IntArray(2)
            val s = IntArray(2)
            pageRoot.getLocationInWindow(r)
            stage.getLocationInWindow(s)
            hole.at(
                (s[0] - r[0]).toFloat(), (s[1] - r[1]).toFloat(),
                (s[0] - r[0] + stage.width).toFloat(), (s[1] - r[1] + stage.height).toFloat(),
            )
        }
        stage.viewTreeObserver.addOnGlobalLayoutListener { follow() }
        findViewById<View>(R.id.scroll).setOnScrollChangeListener { _, _, _, _, _ -> follow() }

        seek.progress = style.transparency
        seek.contentDescription = "Transparency"
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                if (fromUser) update(style.copy(transparency = value))
            }
            override fun onStartTrackingTouch(bar: SeekBar) {}
            override fun onStopTrackingTouch(bar: SeekBar) {}
        })

        matchRow.setOnClickListener {
            if (style.matchApplies) update(style.copy(matchDarkMode = !style.matchDarkMode))
        }
        // The row is the switch to TalkBack: one stop, read as a switch.
        matchRow.accessibilityDelegate = object : View.AccessibilityDelegate() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.className = Switch::class.java.name
                info.isCheckable = true
                info.isChecked = style.matchDarkMode
                info.isEnabled = style.matchApplies
            }
        }

        findViewById<Button>(R.id.cancel).setOnClickListener { finish() }
        findViewById<Button>(R.id.save).setOnClickListener { save() }

        render()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (!::style.isInitialized) return
        outState.putInt(KEY_BG, style.background.ordinal)
        outState.putInt(KEY_COLOUR, style.colour)
        outState.putInt(KEY_CORNERS, style.corners.ordinal)
        outState.putBoolean(KEY_CORNERS_SET, style.cornersChosen)
        outState.putInt(KEY_TRANSPARENCY, style.transparency)
        outState.putBoolean(KEY_MATCH, style.matchDarkMode)
        outState.putInt(KEY_TEXT, style.textScale)
        outState.putInt(KEY_ROUND, style.roundness)
        outState.putInt(KEY_DAILY, style.daily)
    }

    private fun update(next: WidgetStyle) {
        if (next == style) return
        style = next
        render()
    }

    private fun save() {
        WidgetStyle.save(this, widgetId, style)
        AppWidgetManager.getInstance(this)?.let { HomeWidgets.draw(this, it, widgetId, kind) }
        setResult(RESULT_OK, resultIntent())
        finish()
    }

    private fun resultIntent() = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)

    /** Every control and the preview, from [style]. */
    private fun render() {
        val accent = themeColor(android.R.attr.colorAccent)
        val today = HomeWidgets.today(this)

        // Background: one round choice per kind, each showing what it is.
        bgOptions.removeAllViews()
        for (bg in Background.available) {
            val icon: Drawable = when (bg) {
                // Today's own Daily gradient; its corner (36dp) rounds a
                // 38dp image into a circle.
                Background.DAILY -> getDrawable(Look.dailyDrawable(dailyKey(today), 10, style.daily))!!.mutate()
                Background.WALLPAPER -> circle(
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) getColor(android.R.color.system_accent1_100) else 0xFFD6E3FF.toInt(),
                )
                Background.LIGHT -> circle(0xFFFCFCFF.toInt(), 0xFFC8C8CC.toInt())
                Background.DARK -> circle(0xFF17171A.toInt(), 0xFF5A5A5F.toInt())
                Background.COLOUR -> GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    gradientType = GradientDrawable.SWEEP_GRADIENT
                    colors = WidgetPalette.SWATCHES.filterIndexed { i, _ -> i != 6 }.toIntArray() +
                        WidgetPalette.SWATCHES[0]
                }
            }
            bgOptions.addView(
                choice(icon, BG_LABELS.getValue(bg), style.background == bg, accent, round = true) {
                    update(style.copy(background = bg))
                },
            )
        }

        // Colours: shown while Colour is picked. The Daily colour's skies
        // first, in the order of the day; then the gradients, each dot drawn
        // as its gradient; then the soft colours, each dot drawn as the pale
        // card it gives, so the kinds never look alike.
        colourOptions.removeAllViews()
        colourOptions.visibility = if (style.background == Background.COLOUR || style.background == Background.DAILY) View.VISIBLE else View.GONE
        // Daily: its kinds, each dot drawn in its daytime colour. At night
        // every kind is a deep near-black, so the hour's own colour would draw
        // four alike dots; the preview above shows this hour.
        if (style.background == Background.DAILY) {
            colourOptions.addView(groupLabel("Daily colour"))
            val line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            DAILY_LABELS.forEachIndexed { i, name ->
                // Each kind at the hour that is most its own: Golden as blue
                // sky with its gold glow, the rest by day (clouds, Summer white).
                val phase = if (WidgetDaily.KINDS.getOrNull(i - 1) == "golden") Sky.AFTERNOON else Sky.DAY
                val fill = dot(getDrawable(Look.dailyDrawable(phase, 10, i))!!)
                // Named under each dot, as the backgrounds are: four colours
                // alone do not say which is which.
                line.addView(choice(fill, name, i == style.daily, accent, round = true) { update(style.copy(daily = i)) })
            }
            colourOptions.addView(line)
        }
        if (style.background == Background.COLOUR) {
            val night = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
            val nine = (WidgetPalette.SKY_START until WidgetPalette.SKY_START + WidgetPalette.SKY_COUNT).toList()
            // Bay sits beside Day, the blue it deepens.
            val skies = nine.take(3) + WidgetPalette.SKY_EXTRAS + nine.drop(3)
            val solids = (WidgetPalette.SOLID_START until WidgetPalette.SKY_START).toList()
            val soft = (0 until WidgetPalette.SOLID_START).toList()
            for ((title, group) in listOf("Sky" to skies, "Gradient" to solids, "Soft" to soft)) {
                colourOptions.addView(groupLabel(title))
                group.chunked(5).forEach { row ->
                    val line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                    for (i in row) {
                        val fill: Drawable = if (WidgetPalette.isSolid(i)) {
                            getDrawable(Look.cornered(WidgetSolids.DRAWABLES[i - WidgetPalette.SOLID_START][0], 10))!!.mutate()
                        } else {
                            val p = WidgetPalette.colour(i, night)
                            GradientDrawable().apply {
                                shape = GradientDrawable.OVAL
                                setColor(p.background)
                                setStroke(dp(5f).roundToInt(), WidgetPalette.SWATCHES[i])
                            }
                        }
                        line.addView(
                            swatchDot(fill, i == style.colour, accent, WidgetPalette.SWATCH_NAMES[i]) {
                                update(style.copy(colour = i))
                            },
                        )
                    }
                    // A short last row keeps the grid: its dots sit under the ones above.
                    repeat(5 - row.size) {
                        line.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
                    }
                    colourOptions.addView(line)
                }
            }
        }

        // Corners: a rounded square per style, drawn at its own roundness.
        cornerOptions.removeAllViews()
        for (c in Corners.entries) {
            val radius = when (c) {
                Corners.DEFAULT -> 11f
                Corners.ROUND -> 17f
                Corners.SOFT -> 7f
                Corners.SQUARE -> 2f
            }
            // What the widget draws (Soft when stretched wide, until a pick):
            // a named corner is lit only while the slider sits on its step.
            val drawn = style.drawnAt(HomeWidgets.isWide(previewShape()))
            val selected = if (c == Corners.DEFAULT) drawn.step == null else drawn.step != null && drawn.step == WidgetStyle.presetStep(c)
            val icon = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(radius)
                setColor(if (selected) WidgetPalette.withAlpha(accent, 0.14) else 0)
                setStroke(dp(if (selected) 2.5f else 1.6f).roundToInt(), if (selected) accent else getColor(R.color.settings_sub))
            }
            cornerOptions.addView(
                choice(icon, CORNER_LABELS.getValue(c), selected, accent, round = false) {
                    update(style.copy(corners = c, roundness = -1, cornersChosen = true))
                },
            )
        }

        // Roundness: the step drawn, from square to fully round; on the
        // phone's own corners it rests greyed out at the phone's step.
        val drawnStep = style.drawnAt(HomeWidgets.isWide(previewShape())).step
        if (roundness.progress != (drawnStep ?: SYSTEM_STEP)) roundness.progress = drawnStep ?: SYSTEM_STEP
        roundness.alpha = if (drawnStep == null) 0.4f else 1f
        roundnessValue.text = if (drawnStep == null) "System" else "${drawnStep * 10}%"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) roundness.stateDescription = roundnessValue.text

        // Text size: the slider's step, 90% to 130%.
        val textStep = (style.textScale - WidgetStyle.TEXT_MIN) / 10
        if (textSize.progress != textStep) textSize.progress = textStep
        textSizeValue.text = "${style.textScale}%"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) textSize.stateDescription = textSizeValue.text

        transparencyValue.text = "${style.transparency}%"
        if (seek.progress != style.transparency) seek.progress = style.transparency
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) seek.stateDescription = "${style.transparency}%"

        // Dark is dark in both modes and the Daily colour is its own:
        // nothing to match, so the option rests greyed out, as on One UI.
        match.isChecked = style.matchDarkMode
        match.isEnabled = style.matchApplies
        matchRow.isEnabled = style.matchApplies
        matchRow.alpha = if (style.matchApplies) 1f else 0.4f

        renderPreview()
    }

    private fun dailyKey(f: TodayFacts): String =
        if (Look.special(f.month, f.day)) "special" else Sky.now()

    private fun circle(fill: Int, edge: Int = 0): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(fill)
        if (edge != 0) setStroke(dp(1f).roundToInt(), edge)
    }

    /**
     * One choice: its image in a ring when chosen, its label under it in
     * the ink colour (sub when not chosen). The whole column is the target,
     * 48dp and more, and TalkBack reads it as a selected or plain button.
     */
    /**
     * [d] drawn as a widget-sized square and cut to a circle: a layered sky
     * (Cloudy's clouds) has no square size of its own, so drawn straight into
     * a dot it was squashed to a pill, its clouds out of proportion.
     */
    private fun dot(d: Drawable): Drawable {
        val px = dp(120f).roundToInt()
        val bmp = android.graphics.Bitmap.createBitmap(px, px, android.graphics.Bitmap.Config.ARGB_8888)
        d.setBounds(0, 0, px, px)
        d.draw(android.graphics.Canvas(bmp))
        return androidx.core.graphics.drawable.RoundedBitmapDrawableFactory.create(resources, bmp).apply { isCircular = true }
    }

    private fun choice(
        image: Drawable,
        label: String,
        selected: Boolean,
        accent: Int,
        round: Boolean,
        onTap: () -> Unit,
    ): View {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, dp(6f).toInt(), 0, dp(6f).toInt())
            background = getDrawable(R.drawable.settings_press)
            isSelected = selected
            contentDescription = label + if (selected) ", selected" else ""
            setOnClickListener { onTap() }
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val ring = FrameLayout(this).apply {
            val size = dp(48f).toInt()
            layoutParams = LinearLayout.LayoutParams(size, size)
            if (selected && round) {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setStroke(dp(2.5f).roundToInt(), accent)
                }
            }
        }
        val img = ImageView(this).apply {
            setImageDrawable(image)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            val size = dp(if (round) 38f else 34f).toInt()
            layoutParams = FrameLayout.LayoutParams(size, size, Gravity.CENTER)
        }
        ring.addView(img)
        box.addView(ring)
        box.addView(
            TextView(this).apply {
                text = label
                textSize = 12f
                setTextColor(getColor(if (selected) R.color.settings_ink else R.color.settings_sub))
                typeface = Typeface.create(if (selected) "sans-serif-medium" else "sans-serif", Typeface.NORMAL)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                setPadding(0, dp(4f).toInt(), 0, 0)
                maxLines = 1
            },
        )
        return box
    }

    /** A small heading over a group of colours. */
    private fun groupLabel(title: String): View = TextView(this).apply {
        text = title
        textSize = 13f
        setTextColor(getColor(R.color.settings_sub))
        setPadding(dp(4f).toInt(), dp(10f).toInt(), 0, dp(2f).toInt())
    }

    /** One colour to paint the widget in: drawn as it will look, ringed when chosen. */
    private fun swatchDot(fill: Drawable, selected: Boolean, accent: Int, name: String, onTap: () -> Unit): View {
        val size = dp(48f).toInt()
        return FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, size, 1f)
            contentDescription = name + if (selected) ", selected" else ""
            isSelected = selected
            setOnClickListener { onTap() }
            background = getDrawable(R.drawable.settings_press)
            val d = dp(if (selected) 34f else 30f).toInt()
            addView(
                ImageView(context).apply {
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                    setImageDrawable(fill)
                    clipToOutline = true
                    outlineProvider = object : android.view.ViewOutlineProvider() {
                        override fun getOutline(view: View, outline: android.graphics.Outline) {
                            outline.setOval(0, 0, view.width, view.height)
                        }
                    }
                    layoutParams = FrameLayout.LayoutParams(d, d, Gravity.CENTER)
                },
            )
            if (selected) {
                val ring = dp(42f).toInt()
                addView(
                    View(context).apply {
                        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.OVAL
                            setStroke(dp(2.5f).roundToInt(), accent)
                        }
                        layoutParams = FrameLayout.LayoutParams(ring, ring, Gravity.CENTER)
                    },
                )
            }
        }
    }

    /**
     * The widget's real views at its own size (the size the home screen
     * reports; its default size while it is still being added), scaled down
     * only if the screen is narrower than the widget.
     */
    /** The preview's size (dp): the widget's own, fitted to the screen. */
    private fun previewSizeDp(): Pair<Float, Float> {
        val (wDp, hDp) = widgetSizeDp()
        val stageW = resources.displayMetrics.widthPixels / resources.displayMetrics.density - 32f - 32f
        // ColorOS can report a one-row widget far shorter than it is drawn
        // (48dp for a row drawn about 95dp tall), which clipped the preview's
        // inner card to a strip, a widget that is not on the home screen. A
        // row is never shorter than this on a phone.
        val h = if (hDp < ROW_PREVIEW_MIN_H) ROW_PREVIEW_H else hDp
        // The widget's OWN size picks the layout, never the stage's: clamping
        // first turned a 320dp row into a 296dp one and drew the narrower
        // layout (a Week card where the home screen shows the Year). A
        // widget wider than the stage is drawn at its size and scaled down.
        return wDp to min(h, 206f)
    }

    /** How much the preview is scaled down to fit the stage (1 when it fits). */
    private fun previewScale(w: Float): Float {
        val stageW = resources.displayMetrics.widthPixels / resources.displayMetrics.density - 32f - 32f
        return if (w > stageW) stageW / w else 1f
    }

    private fun previewShape(): HomeWidgets.Shape = previewEntry().shape

    /**
     * The layout and band the home screen draws at the preview's size. On
     * Android 12+ the launcher picks from the size map, banded tall-cell
     * sizes included, so the preview picks from the same list; older
     * launchers get the one layout [HomeWidgets.shapeFor] chooses.
     */
    private fun previewEntry(): HomeWidgets.Entry {
        val (w, h) = previewSizeDp()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && HomeWidgets.shapes(kind).size > 1) {
            return AppWidgetManager.getInstance(this)?.getAppWidgetOptions(widgetId).let { o -> HomeWidgets.entryFor(kind, w, h, HomeWidgets.banded(o), HomeWidgets.threeColumns(o)) }
        }
        val shape = HomeWidgets.shapeFor(kind, w, h)
        return HomeWidgets.Entry(SizeF(shape.width, shape.height), shape, 0f)
    }

    private fun renderPreview() {
        val (w, h) = previewSizeDp()
        val entry = previewEntry()
        // The pair is two widgets side by side, never one row of its own: a
        // plain build drew a single date row with a week card, a widget that
        // does not exist.
        val views = if (HomeWidgets.isPair(kind)) {
            // Sized for the cell it really has, as the home screen sizes it.
            val real = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) widgetSizeDp().let { (cw, ch) -> SizeF(cw, ch) } else null
            val band = if (real != null) HomeWidgets.pairBand(AppWidgetManager.getInstance(this)?.getAppWidgetOptions(widgetId), real.width, real.height) else 0f
            HomeWidgets.pairOf(this, HomeWidgets.today(this), AppLook.read(this), style,
                java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY), band,
                narrow = w < HomeWidgets.PAIR_ROOMY_W, cell = real, kind = kind)
        } else {
            val facts = HomeWidgets.today(this)
            val app = AppLook.read(this)
            val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
            // The step the home screen shares with every widget of this size.
            val cap = if (HomeWidgets.sized(kind)) widgetSizeDp().let { (cw, ch) -> AppWidgetManager.getInstance(this)?.getAppWidgetOptions(widgetId).let { o -> HomeWidgets.sharedStep(this, cw, ch, facts, app, style.textScale, hour, HomeWidgets.banded(o), HomeWidgets.threeColumns(o)) } } else HomeWidgets.MAX_STEP
            // Sized for the cell it really has, as the home screen sizes it.
            val cell = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && HomeWidgets.sized(kind)) widgetSizeDp().let { (cw, ch) -> SizeF(cw, ch) } else null
            HomeWidgets.build(this, kind, entry.shape, facts, app, style, hour, entry.band, cap, cell)
        }
        preview.removeAllViews()
        try {
            val v = views.apply(applicationContext, preview)
            // The preview is a picture: a tap on it must not open the app.
            disableClicks(v)
            val scale = previewScale(w)
            v.pivotX = 0f; v.pivotY = 0f; v.scaleX = scale; v.scaleY = scale
            // The frame takes the scaled size, so the stage centres what is seen.
            val frame = FrameLayout(this)
            frame.addView(v, FrameLayout.LayoutParams(dp(w).roundToInt(), dp(h).roundToInt()))
            preview.addView(frame, FrameLayout.LayoutParams(dp(w * scale).roundToInt(), dp(h * scale).roundToInt()).apply { gravity = android.view.Gravity.CENTER })
        } catch (e: Exception) {
            // A preview is never worth losing the settings over.
        }
    }

    private fun disableClicks(v: View) {
        v.setOnClickListener(null)
        v.isClickable = false
        if (v is ViewGroup) for (i in 0 until v.childCount) disableClicks(v.getChildAt(i))
    }

    private fun widgetSizeDp(): Pair<Float, Float> {
        val options = AppWidgetManager.getInstance(this)?.getAppWidgetOptions(widgetId)
        if (options != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            @Suppress("DEPRECATION")
            val sizes = options.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
            // Android lists the widget's sizes as landscape (wide and short)
            // and portrait (narrow and tall); the one for the way the phone
            // is held is the size the home screen draws. Measured on an Oppo
            // (ColorOS 12), 2026-12-15: Time 185 x 100, Date 185 x 216 and
            // Coming up 319 x 216 are each the portrait entry, which matched
            // the drawn widget exactly. The widest width, used before, drew
            // the month in this preview where the home screen shows the week.
            // (An earlier ColorOS report, 2026-12-12, had a 320-wide widget
            // listed at 252; the debug log below is how to check a phone.)
            val fit = sizes?.filter { it.width > 0 && it.height > 0 }
            if (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0) {
                android.util.Log.d("DatesWidget", "sizes=$sizes min=${options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)}x${options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)} max=${options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH)}x${options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)}")
            }
            if (!fit.isNullOrEmpty()) {
                val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
                val held = if (landscape) fit.maxBy { it.width } else fit.minBy { it.width }
                val screenW = resources.displayMetrics.widthPixels / resources.displayMetrics.density - 40f
                return min(held.width, screenW) to held.height
            }
        }
        val w = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0) ?: 0
        val h = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0) ?: 0
        if (w > 0 && h > 0) return w.toFloat() to h.toFloat()
        return when (kind) {
            WidgetKind.UPCOMING -> 320f to 170f
            WidgetKind.TIME -> 170f to 94f
            WidgetKind.PAIR, WidgetKind.PILL_PAIR -> 340f to 94f
            WidgetKind.PILL_DATE, WidgetKind.PILL_TIME -> 170f to 94f
            else -> 170f to 170f
        }
    }

    private fun edgeToEdge() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val night = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = !night
            isAppearanceLightNavigationBars = !night
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        val root = findViewById<View>(R.id.root)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout(),
            )
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            WindowInsetsCompat.CONSUMED
        }
    }

    private fun themeColor(attr: Int): Int {
        val tv = TypedValue()
        theme.resolveAttribute(attr, tv, true)
        return if (tv.resourceId != 0) getColor(tv.resourceId) else tv.data
    }

    private fun dp(v: Float): Float = v * resources.displayMetrics.density

    /** The page's colour everywhere but one rounded window onto the wallpaper. */
    private class WallpaperHole(colour: Int, private val radius: Float) : Drawable() {
        private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = colour }
        private val rect = android.graphics.RectF()
        private val path = android.graphics.Path()

        fun at(l: Float, t: Float, r: Float, b: Float) {
            if (rect.left == l && rect.top == t && rect.right == r && rect.bottom == b) return
            rect.set(l, t, r, b)
            invalidateSelf()
        }

        override fun draw(canvas: android.graphics.Canvas) {
            // One even-odd path, drawn anti-aliased, so the window's corners
            // are as smooth as the widget's (a clip would be jagged).
            path.reset()
            path.fillType = android.graphics.Path.FillType.EVEN_ODD
            path.addRect(android.graphics.RectF(bounds), android.graphics.Path.Direction.CW)
            if (!rect.isEmpty) path.addRoundRect(rect, radius, radius, android.graphics.Path.Direction.CW)
            canvas.drawPath(path, paint)
        }

        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) {}
        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = android.graphics.PixelFormat.TRANSLUCENT
    }

    private companion object {
        const val KEY_BG = "bg"
        const val KEY_COLOUR = "colour"
        const val KEY_CORNERS = "corners"
        const val KEY_CORNERS_SET = "corners_set"
        const val KEY_TRANSPARENCY = "transparency"
        const val KEY_MATCH = "match"
        const val KEY_TEXT = "text"
        const val KEY_ROUND = "round"
        const val KEY_DAILY = "daily"

        /** Below this reported height (dp) a row is drawn at [ROW_PREVIEW_H] in the preview. */
        const val ROW_PREVIEW_MIN_H = 72f
        const val ROW_PREVIEW_H = 92f

        /** The Daily colour's kinds, in [WidgetStyle.daily]'s order. */
        val DAILY_LABELS = listOf("Blue", "Clear", "Cloudy", "Misty", "Golden", "Summer")

        /** Where the slider rests on the phone's own corners (about Android's own radius). */
        const val SYSTEM_STEP = 6

        val BG_LABELS = mapOf(
            Background.DAILY to "Daily",
            Background.WALLPAPER to "Wallpaper",
            Background.LIGHT to "Light",
            Background.DARK to "Dark",
            Background.COLOUR to "Colour",
        )
        val CORNER_LABELS = mapOf(
            Corners.DEFAULT to "System",
            Corners.ROUND to "Round",
            Corners.SOFT to "Soft",
            Corners.SQUARE to "Square",
        )

    }
}
