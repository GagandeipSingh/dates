package com.blessing.dates

import android.Manifest
import android.app.ActivityManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import java.lang.ref.WeakReference
import androidx.core.view.WindowCompat
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel

class DatesActivity : FlutterActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Edge to edge from the first frame, before Dart sets the same: the
        // app draws under clear system bars and pads for them itself, with no
        // grey scrim behind 3-button navigation.
        //
        // setDecorFitsSystemWindows is what makes this true on Android 9 and
        // older: Dart's SystemUiMode.edgeToEdge does nothing below Android 10,
        // so without it the app stopped short of both bars. A white strip
        // showed under a dark app, and headings sat cramped under the status
        // bar because the status bar padding read as zero.
        WindowCompat.setDecorFitsSystemWindows(window, false)
        @Suppress("DEPRECATION")
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        @Suppress("DEPRECATION")
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
            window.isStatusBarContrastEnforced = false
        }
        lockHighRefreshRate()
        // Recents shows today's date from the first frame, before Dart
        // sets the task's title.
        DateIcon.screen = WeakReference(this)
        refreshTaskIcon()
        // The Today widget follows the app's colour and week rule: redraw
        // it the moment either changes in Settings.
        getSharedPreferences(AppLook.FLUTTER_PREFS, Context.MODE_PRIVATE)
            .registerOnSharedPreferenceChangeListener(appLookChanged)
        // Android 15's widget picker: today's date, from the first launch
        // (once a day at most; see publishPreview).
        HomeWidgets.publishPreview(applicationContext)
        // The icon's long-press shortcuts, and any reminder owed.
        Launch.publishShortcuts(applicationContext)
        MyDates.run(applicationContext)
    }

    /**
     * Held in a field: SharedPreferences keeps its listeners weakly, and a
     * lambda passed straight in would be collected and stop firing.
     */
    private val appLookChanged = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == null || key == AppLook.ACCENT_KEY || key == AppLook.MONDAY_KEY ||
            key == MyDates.HOLIDAYS_KEY || key == MyDates.HOLIDAY_LIST_KEY
        ) {
            HomeWidgets.refreshAll(applicationContext)
        }
        // A date saved, changed or deleted: the widget's row and the
        // reminders follow at once.
        if (key == null || key == MyDates.DATES_KEY) {
            HomeWidgets.refreshAll(applicationContext)
            MyDates.run(applicationContext)
        }
    }

    /**
     * The "Daily date icon" switch in Settings. Native holds the value
     * (DateIcon.dailyIcon); Dart reads it at start and writes it here.
     */
    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        // "My dates" reminders: the notification permission is asked only
        // when the user turns a reminder on (Dart's askToNotify).
        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, REMINDERS_CHANNEL)
            .setMethodCallHandler { call, result ->
                when (call.method) {
                    "canNotify" -> result.success(MyDates.canPost(this))
                    "ask" -> {
                        val needsPrompt = Build.VERSION.SDK_INT >= 33 &&
                            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                        if (!needsPrompt || askResult != null) {
                            result.success(notifyAnswer())
                        } else {
                            askResult = result
                            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), NOTIFY_REQUEST)
                        }
                    }
                    "openSettings" -> {
                        val i = if (Build.VERSION.SDK_INT >= 26) {
                            Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, packageName)
                        } else {
                            Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                                .setData(android.net.Uri.fromParts("package", packageName, null))
                        }
                        try {
                            startActivity(i)
                        } catch (e: Exception) {
                            startActivity(
                                Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                                    .setData(android.net.Uri.fromParts("package", packageName, null)),
                            )
                        }
                        result.success(null)
                    }
                    else -> result.notImplemented()
                }
            }
        // A shortcut or a reminder asked to open something (Launch): Dart
        // takes the one waiting at start, and is told of later ones.
        val launch = MethodChannel(flutterEngine.dartExecutor.binaryMessenger, LAUNCH_CHANNEL)
        launch.setMethodCallHandler { call, result ->
            if (call.method == "take") result.success(Launch.take()) else result.notImplemented()
        }
        launchChannel = launch
        Launch.deliver = { open -> runOnUiThread { launch.invokeMethod("open", open) } }
        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, DATE_ICON_CHANNEL)
            .setMethodCallHandler { call, result ->
                when (call.method) {
                    "getDailyIcon" -> result.success(DateIcon.dailyIcon(this))
                    "setDailyIcon" -> {
                        val on = call.argument<Boolean>("on")
                        if (on == null) {
                            result.error("bad_args", "on is required", null)
                        } else {
                            DateIcon.setDailyIcon(this, on)
                            result.success(DateIcon.dailyIcon(this))
                        }
                    }
                    else -> result.notImplemented()
                }
            }
        // Settings' "Home screen widget" row: whether this home screen can
        // add the widget for the user (Android 8+, if the launcher allows
        // it), and the ask itself. The launcher shows its own confirmation.
        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, WIDGET_CHANNEL)
            .setMethodCallHandler { call, result ->
                val manager = AppWidgetManager.getInstance(this)
                val canPin = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                    manager?.isRequestPinAppWidgetSupported == true
                when (call.method) {
                    "canPin" -> result.success(canPin)
                    "placed" -> result.success(HomeWidgets.placed(this))
                    "pin" -> {
                        val asked = canPin && try {
                            manager.requestPinAppWidget(
                                ComponentName(this, TodayWidget::class.java),
                                // The add sheet shows today's real widget,
                                // not the layout's sample date.
                                Bundle().apply {
                                    putParcelable(
                                        AppWidgetManager.EXTRA_APPWIDGET_PREVIEW,
                                        HomeWidgets.samplePreview(this@DatesActivity, WidgetKind.TODAY),
                                    )
                                },
                                null,
                            )
                        } catch (e: Exception) {
                            false
                        }
                        result.success(asked)
                    }
                    else -> result.notImplemented()
                }
            }
    }

    /** The answer owed to Dart's "ask" while Android's prompt is up. */
    private var askResult: MethodChannel.Result? = null

    private fun notifyAnswer(): String = when {
        MyDates.canPost(this) -> "allowed"
        Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
            shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS) -> "refused"
        else -> "blocked"
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != NOTIFY_REQUEST) return
        askResult?.success(notifyAnswer())
        askResult = null
        // Allowed now: a reminder owed today shows at once.
        MyDates.run(applicationContext)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }

    override fun onDestroy() {
        if (Launch.deliver != null && launchChannel != null) Launch.deliver = null
        askResult?.success(notifyAnswer())
        askResult = null
        getSharedPreferences(AppLook.FLUTTER_PREFS, Context.MODE_PRIVATE)
            .unregisterOnSharedPreferenceChangeListener(appLookChanged)
        if (DateIcon.screen?.get() === this) DateIcon.screen = null
        super.onDestroy()
    }

    /** The task description Dart last set (title and colour), if any. */
    private var dartTask: ActivityManager.TaskDescription? = null

    /**
     * Flutter sets the task's title and colour with no icon; keep both
     * and add today's date icon, so Recents matches the home screen.
     */
    override fun setTaskDescription(taskDescription: ActivityManager.TaskDescription?) {
        dartTask = taskDescription
        refreshTaskIcon()
    }

    /** Re-applies the task description with today's icon. */
    fun refreshTaskIcon() {
        val openedAs = intent?.component?.className
        (DateIcon.withTodaysIcon(this, dartTask, openedAs) ?: dartTask)?.let { super.setTaskDescription(it) }
    }

    override fun onPostResume() {
        super.onPostResume()
        // The icon shows today's date. Coming to the screen only books the
        // midnight alarm; the switch itself is made as the app leaves.
        DateIcon.update(this, switchIcon = false)
        // Flutter's PlatformPlugin rewrites the decor flags on every resume to
        // LAYOUT_STABLE | LAYOUT_FULLSCREEN, dropping LAYOUT_HIDE_NAVIGATION
        // below Android 10 (its edge-to-edge mode returns early there). The
        // app then stopped above an opaque white navigation bar. Put the flag
        // back after it. Seen on an Android 9 emulator, 360 x 640.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            val decor = window.decorView
            @Suppress("DEPRECATION")
            decor.systemUiVisibility = decor.systemUiVisibility or
                android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            // Then ask for the insets again once the window is laid out.
            // Below Android 11 Flutter guesses "keyboard" when the bottom
            // inset is 18% or more of the root view height, and on the
            // first pass that height is still 0: the 48 dp nav bar reads
            // as a keyboard and the Scaffold shrinks, clipping the page
            // above an empty strip. Light mode hid it (setting the light
            // nav-icon flag re-sends the insets); dark kept the wrong value.
            decor.post { decor.requestApplyInsets() }
        }
    }

    override fun onStop() {
        super.onStop()
        // Leaving the screen: put the icon on today's date, in case a
        // midnight alarm was held back or missed (never while on screen).
        // A stop for a rotation or other configuration change is not a
        // leave: the activity comes straight back.
        if (!isChangingConfigurations) {
            DateIcon.update(this, leaving = true)
            // Leaving is when the home screen shows again: the widget is
            // redrawn (on Android 11 and older this also brings it into the
            // phone's dark mode), and Android 15's picker gets today's preview.
            HomeWidgets.refreshAll(applicationContext)
            HomeWidgets.publishPreview(applicationContext)
        }
    }

    private fun lockHighRefreshRate() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                display
            } else {
                @Suppress("DEPRECATION")
                windowManager.defaultDisplay
            }
            display?.let { d ->
                val highestMode = d.supportedModes.maxByOrNull { it.refreshRate }
                highestMode?.let { mode ->
                    val layoutParams = window.attributes
                    layoutParams.preferredDisplayModeId = mode.modeId
                    window.attributes = layoutParams
                }
            }
        }
    }

    private var launchChannel: MethodChannel? = null

    private companion object {
        const val NOTIFY_REQUEST = 7301
        const val REMINDERS_CHANNEL = "com.blessing.dates/reminders"
        const val LAUNCH_CHANNEL = "com.blessing.dates/launch"
        const val DATE_ICON_CHANNEL = "com.blessing.dates/date_icon"
        const val WIDGET_CHANNEL = "com.blessing.dates/widget"
    }
}
