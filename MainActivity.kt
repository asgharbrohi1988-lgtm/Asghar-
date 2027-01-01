package com.novaisland.launcher

import android.app.Activity
import android.app.AlertDialog
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Intent
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.os.Build
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.provider.Settings
import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.*
import android.view.MotionEvent
import android.text.Editable
import android.text.TextWatcher
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Minimal glass-inspired launcher UI. System-protected toggles deliberately open Android settings. */
class MainActivity : Activity() {
    private lateinit var root: LinearLayout
    private var page = "home"
    private var allApps = listOf<ApplicationInfo>()
    private lateinit var regularFont: Typeface
    private lateinit var mediumFont: Typeface
    private lateinit var semiFont: Typeface
    private lateinit var boldFont: Typeface

    private val prefs by lazy { getSharedPreferences("nova_settings", MODE_PRIVATE) }
    private val isDarkTheme: Boolean get() {
        return when (prefs.getString("appearance_mode", "Dark")) {
            "Light" -> false
            "AMOLED" -> true
            "System" -> (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
            else -> true
        }
    }
    private val ink: Int get() = if (isDarkTheme) Color.rgb(245, 247, 252) else Color.rgb(25, 31, 43)
    private val muted: Int get() = if (isDarkTheme) Color.rgb(177, 185, 201) else Color.rgb(91, 101, 118)
    private val accent: Int get() = prefs.getInt("accent_color", Color.rgb(35, 190, 202))
    private val lavender: Int get() = Color.rgb(193, 180, 255)
    private val rose: Int get() = Color.rgb(255, 184, 211)
    private val glass: Int get() = if (isDarkTheme) Color.argb((18 + prefs.getInt("glass_intensity", 55) * 0.55f).toInt().coerceIn(18, 90), 255, 255, 255) else Color.argb((70 + prefs.getInt("glass_intensity", 55) * 0.9f).toInt().coerceIn(70, 190), 255, 255, 255)
    private val glassStrong: Int get() = if (isDarkTheme) Color.argb((30 + prefs.getInt("glass_intensity", 55) * 0.65f).toInt().coerceIn(30, 105), 255, 255, 255) else Color.argb((105 + prefs.getInt("glass_intensity", 55) * 1.0f).toInt().coerceIn(105, 220), 255, 255, 255)
    private val stroke: Int get() = if (isDarkTheme) Color.argb(92, 255, 255, 255) else Color.argb(145, 70, 80, 100)
    private var touchStartY = 0f
    private var trackingTopSwipe = false
    private var lastTapAt = 0L
    private var lastTapX = 0f
    private var lastTapY = 0f
    private var iconPackCachePackage: String? = null
    private var iconPackMap: Map<String, String> = emptyMap()

    private val notificationReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (page == "home") {
                showHome()
                if (prefs.getBoolean("island_expand_new", false) && prefs.getBoolean("island_enabled", true)) showIslandDetails()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyFontChoice()
        // Transparent Android status bar with light (iOS-like) status icons.
        // The OS owns the real clock, signal, Wi-Fi and battery indicators.
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.rgb(13, 17, 29)
        if (Build.VERSION.SDK_INT >= 29) {
            window.isNavigationBarContrastEnforced = false
            window.isStatusBarContrastEnforced = false
        }
        updateSystemBars()
        loadApps()
        val filter = IntentFilter(NotificationBridge.ACTION_UPDATED)
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(notificationReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        else registerReceiver(notificationReceiver, filter)
        showHome()
    }

    override fun onDestroy() {
        try { unregisterReceiver(notificationReceiver) } catch (_: IllegalArgumentException) { }
        super.onDestroy()
    }

    private fun applyFontChoice() {
        when (prefs.getString("font_family", "Cabin")) {
            "System" -> { regularFont = Typeface.DEFAULT; mediumFont = Typeface.DEFAULT_BOLD; semiFont = Typeface.DEFAULT_BOLD; boldFont = Typeface.DEFAULT_BOLD }
            "Serif" -> { regularFont = Typeface.SERIF; mediumFont = Typeface.create(Typeface.SERIF, Typeface.BOLD); semiFont = Typeface.create(Typeface.SERIF, Typeface.BOLD); boldFont = Typeface.create(Typeface.SERIF, Typeface.BOLD) }
            else -> {
                regularFont = Typeface.createFromAsset(assets, "fonts/Cabin-Regular.otf")
                mediumFont = Typeface.createFromAsset(assets, "fonts/Cabin-Medium.otf")
                semiFont = Typeface.createFromAsset(assets, "fonts/Cabin-SemiBold.otf")
                boldFont = Typeface.createFromAsset(assets, "fonts/Cabin-Bold.otf")
            }
        }
    }

    private fun loadApps() {
        allApps = packageManager.getInstalledApplications(PackageManager.GET_META_DATA)
            .filter { packageManager.getLaunchIntentForPackage(it.packageName) != null }
            .sortedBy { packageManager.getApplicationLabel(it).toString().lowercase(Locale.ROOT) }
    }

    private fun updateSystemBars() {
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = if (isDarkTheme) Color.rgb(13, 17, 29) else Color.rgb(238, 243, 250)
        var flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
        if (!isDarkTheme) flags = flags or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        window.decorView.systemUiVisibility = flags
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun lp(w: Int, h: Int) = LinearLayout.LayoutParams(w, h)
    private fun vertical() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

    private fun gradient(colors: IntArray, radius: Float = 24f, border: Int = stroke): GradientDrawable =
        GradientDrawable(GradientDrawable.Orientation.TL_BR, colors).apply {
            cornerRadius = radius * resources.displayMetrics.density
            if (border != Color.TRANSPARENT) setStroke(dp(1), border)
        }

    private fun backdrop() = GradientDrawable(GradientDrawable.Orientation.TL_BR,
        if (!isDarkTheme) intArrayOf(Color.rgb(238, 243, 250), Color.rgb(222, 231, 246), Color.rgb(246, 239, 248))
        else if (prefs.getString("appearance_mode", "Dark") == "AMOLED") intArrayOf(Color.BLACK, Color.rgb(7, 10, 18), Color.BLACK)
        else intArrayOf(Color.rgb(28, 35, 55), Color.rgb(48, 43, 72), Color.rgb(26, 31, 48)))

    private fun glassCard(strong: Boolean = false, radius: Float = 25f) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(14), dp(16), dp(14))
        background = gradient(intArrayOf(if (strong) glassStrong else glass, Color.argb(25, 255, 255, 255)), radius)
        elevation = dp(3).toFloat()
    }

    private fun text(s: String, size: Float, color: Int = ink, face: Typeface = regularFont) =
        TextView(this).apply { text = s; textSize = size; setTextColor(color); typeface = face; gravity = Gravity.CENTER_VERTICAL }

    private fun button(s: String, click: () -> Unit) = TextView(this).apply {
        text = s; textSize = 14f; typeface = semiFont; setTextColor(ink); gravity = Gravity.CENTER
        background = gradient(intArrayOf(Color.argb(70, 255, 255, 255), Color.argb(28, 255, 255, 255)), 19f)
        setPadding(dp(12), dp(11), dp(12), dp(11)); isClickable = true; isFocusable = true
        setOnClickListener {
            if (prefs.getBoolean("haptics", true)) performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
            click()
        }
    }

    private fun basePage(top: Int = 48) = vertical().apply {
        setPadding(dp(20), dp(top), dp(20), dp(18)); background = backdrop()
    }

    private fun showHome() {
        updateSystemBars()
        page = "home"
        root = basePage(44)
        val header = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        header.addView(text("NOVA", 22f, ink, boldFont), LinearLayout.LayoutParams(0, dp(44), 1f))
        header.addView(button("⚙") { showLauncherSettings() }, lp(dp(46), dp(42)))
        root.addView(header, lp(-1, dp(48)))

        if (prefs.getBoolean("island_enabled", true)) {
            val islandWrap = LinearLayout(this).apply { gravity = Gravity.CENTER; setPadding(0, dp(8), 0, dp(10)) }
            val island = TextView(this).apply {
                text = NotificationBridge.islandText(this@MainActivity)
                textSize = 12f; typeface = mediumFont; setTextColor(ink); gravity = Gravity.CENTER
                maxLines = 2; setPadding(dp(22), dp(12), dp(22), dp(12))
                background = gradient(intArrayOf(Color.argb(225, 5, 8, 16), Color.argb(190, 25, 30, 48)), 30f, Color.argb(125,255,255,255))
                setOnClickListener {
                    if (!NotificationBridge.hasAccess(this@MainActivity)) {
                        startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    } else {
                        val item = NotificationBridge.latest
                        try {
                            val pending = NotificationBridge.latestContentIntent
                            if (pending != null) pending.send()
                            else item?.let { packageManager.getLaunchIntentForPackage(it.packageName)?.let { launch -> startActivity(launch) } } ?: showIslandDetails()
                        } catch (_: Exception) { showIslandDetails() }
                    }
                }
                setOnLongClickListener { showIslandDetails(); true }
            }
            islandWrap.addView(island, lp(-2, -2)); root.addView(islandWrap, lp(-1, dp(58)))
        }

        val date = SimpleDateFormat("EEEE  ·  d MMMM", Locale.getDefault()).format(Date()).uppercase(Locale.getDefault())
        root.addView(text(date, 11f, muted, mediumFont).apply { gravity = Gravity.CENTER }, lp(-1, dp(28)))
        root.addView(text(SimpleDateFormat("h:mm", Locale.getDefault()).format(Date()), 60f, ink, regularFont).apply {
            gravity = Gravity.CENTER; letterSpacing = -0.035f
        }, lp(-1, dp(86)))
        root.addView(text("A calmer space for your everyday.", 14f, muted, regularFont).apply { gravity = Gravity.CENTER }, lp(-1, dp(32)))

        val spacer = View(this); root.addView(spacer, LinearLayout.LayoutParams(1, 0, 1f))
        val info = glassCard(true, 26f)
        info.addView(text("YOUR SPACE", 10f, accent, boldFont), lp(-1, dp(20)))
        info.addView(text("Thoughtfully simple.\nBeautifully yours.", 21f, ink, mediumFont), lp(-1, dp(66)))
        info.addView(text("A clean interface with a little personality.", 12f, muted), lp(-1, dp(24)))
        root.addView(info, lp(-1, dp(142)))

        val dock = LinearLayout(this).apply {
            gravity = Gravity.CENTER; orientation = LinearLayout.HORIZONTAL; setPadding(dp(7), dp(7), dp(7), dp(7))
            background = gradient(intArrayOf(Color.argb(90,255,255,255), Color.argb(38,255,255,255)), 25f)
            elevation = dp(8).toFloat()
        }
        listOf("Apps" to "▦", "Search" to "⌕", "Control" to "◉", "Style" to "◌").forEach { (name, glyph) ->
            val item = TextView(this).apply {
                text = "$glyph\n$name"; textSize = 11f; typeface = mediumFont; setTextColor(ink); gravity = Gravity.CENTER
                setOnClickListener { when(name) { "Apps" -> showDrawer(); "Search" -> showDrawer(true); "Control" -> showControlCentre(); else -> showLauncherSettings() } }
            }
            dock.addView(item, LinearLayout.LayoutParams(0, dp(58), 1f))
        }
        root.addView(dock, lp(-1, dp(72)))
        setContentView(root)
    }


    private fun showDrawer(searchFirst: Boolean = true) {
        updateSystemBars()
        page = "drawer"
        root = basePage(46)
        root.addView(text("App Library", 28f, ink, semiFont), lp(-1, dp(54)))
        root.addView(text("YOUR INSTALLED APPLICATIONS", 10f, muted, mediumFont), lp(-1, dp(24)))
        val search = EditText(this).apply {
            hint = "Search apps"; textSize = 15f; typeface = regularFont; setSingleLine()
            setTextColor(ink); setHintTextColor(muted)
            background = gradient(intArrayOf(Color.argb(70,255,255,255), Color.argb(30,255,255,255)), 18f)
            setPadding(dp(16), 0, dp(16), 0)
        }
        root.addView(search, lp(-1, dp(52)))
        val scroll = ScrollView(this)
        val compactControls = prefs.getString("control_density", "Comfortable") == "Compact"
        val grid = GridLayout(this).apply { columnCount = 4; useDefaultMargins = false }
        scroll.addView(grid)
        fun populate(q: String) {
            grid.removeAllViews()
            allApps.filter { packageManager.getApplicationLabel(it).toString().contains(q, true) }.forEach { app ->
                val name = packageManager.getApplicationLabel(app).toString()
                val tile = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(dp(2), dp(9), dp(2), dp(8))
                    setOnClickListener { packageManager.getLaunchIntentForPackage(app.packageName)?.let { startActivity(it) } }
                }
                val iconSize = prefs.getInt("icon_size", 46).coerceIn(32, 72)
                val icon = ImageView(this).apply {
                    setImageDrawable(resolveLauncherIcon(app)); scaleType = ImageView.ScaleType.FIT_CENTER
                    if (prefs.getBoolean("icon_background", false)) {
                        background = gradient(intArrayOf(Color.argb(95,255,255,255), Color.argb(45,255,255,255)), 16f)
                        setPadding(dp(7), dp(7), dp(7), dp(7))
                    }
                }
                tile.addView(icon, lp(dp(iconSize), dp(iconSize)))
                tile.addView(TextView(this).apply {
                    text = name; textSize = 10.5f; typeface = mediumFont; setTextColor(ink); gravity = Gravity.CENTER
                    maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END
                }, lp(-1, dp(35)))
                grid.addView(tile, GridLayout.LayoutParams().apply { width = 0; height = dp(iconSize + 45); columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f) })
            }
        }
        populate("")
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { populate(s?.toString().orEmpty()) }
            override fun afterTextChanged(s: Editable?) {}
        })
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(button("Back to home") { showHome() }, lp(-1, dp(52)))
        setContentView(root)
        // The app drawer always opens ready to search, with the keyboard visible.
        search.requestFocus()
        search.post { (getSystemService(INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager).showSoftInput(search, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT) }
    }

    private fun settingTile(title: String, subtitle: String, symbol: String, setting: String) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.START; setPadding(dp(14), dp(12), dp(12), dp(10))
        background = gradient(intArrayOf(Color.argb(95,255,255,255), Color.argb(42,255,255,255)), 23f)
        isClickable = true; isFocusable = true
        addView(text(symbol, 23f, ink, mediumFont), lp(-1, dp(32)))
        addView(text(title, 14f, ink, semiFont), lp(-1, dp(24)))
        addView(text(subtitle, 10f, muted, regularFont), lp(-1, dp(20)))
        setOnClickListener {
            try { startActivity(Intent(setting).apply { if (setting == Settings.ACTION_APP_NOTIFICATION_SETTINGS) putExtra(Settings.EXTRA_APP_PACKAGE, packageName) }) }
            catch (_: Exception) { startActivity(Intent(Settings.ACTION_SETTINGS)) }
        }
    }

    private fun quickTile(title: String, detail: String, symbol: String, active: Boolean, setting: String) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(15), dp(12), dp(14), dp(12))
        background = gradient(
            if (active) intArrayOf(Color.argb(118, 122, 153, 255), Color.argb(62, 100, 119, 206))
            else intArrayOf(Color.argb(75, 255, 255, 255), Color.argb(28, 255, 255, 255)),
            22f, Color.argb(if (active) 125 else 78, 255, 255, 255)
        )
        val icon = TextView(this@MainActivity).apply {
            text = symbol; textSize = 22f; typeface = mediumFont; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(if (active) Color.argb(210, 75, 113, 235) else Color.argb(55, 255, 255, 255))
            }
        }
        addView(icon, lp(dp(43), dp(43)))
        val labels = vertical().apply {
            setPadding(dp(12), 0, 0, 0)
            addView(text(title, 14f, ink, semiFont), lp(-1, dp(23)))
            addView(text(detail, 10f, muted, regularFont), lp(-1, dp(18)))
        }
        addView(labels, LinearLayout.LayoutParams(0, -2, 1f))
        addView(text("›", 25f, muted, regularFont), lp(dp(18), dp(36)))
        isClickable = true; isFocusable = true
        setOnClickListener {
            try { startActivity(Intent(setting).apply { if (setting == Settings.ACTION_APP_NOTIFICATION_SETTINGS) putExtra(Settings.EXTRA_APP_PACKAGE, packageName) }) }
            catch (_: Exception) { startActivity(Intent(Settings.ACTION_SETTINGS)) }
        }
    }

    private fun roundControl(symbol: String, label: String, setting: String) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
        background = gradient(intArrayOf(Color.argb(78,255,255,255), Color.argb(28,255,255,255)), 22f)
        addView(text(symbol, 21f, ink, mediumFont).apply { gravity = Gravity.CENTER }, lp(-1, dp(35)))
        addView(text(label, 10f, muted, mediumFont).apply { gravity = Gravity.CENTER }, lp(-1, dp(20)))
        setOnClickListener { try { startActivity(Intent(setting)) } catch (_: Exception) { startActivity(Intent(Settings.ACTION_SETTINGS)) } }
    }

    private fun showControlCentre() {
        updateSystemBars()
        page = "control"
        // Full-screen panel; appearance mode and interface preset control its palette.
        val iosMode = (prefs.getString("ui_style", "ColorOS") == "iOS")
        root = vertical().apply {
            setPadding(dp(18), dp(20), dp(18), dp(8))
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                if (!isDarkTheme) intArrayOf(Color.rgb(225, 234, 245), Color.rgb(207, 219, 239), Color.rgb(238, 226, 243))
                else if (prefs.getString("appearance_mode", "Dark") == "AMOLED") intArrayOf(Color.BLACK, Color.rgb(8, 12, 22), Color.BLACK)
                else if (iosMode) intArrayOf(Color.rgb(20, 29, 49), Color.rgb(42, 48, 72), Color.rgb(15, 20, 35))
                else intArrayOf(Color.rgb(22, 27, 38), Color.rgb(40, 43, 55), Color.rgb(18, 22, 32)))
        }
        val activeTint = accent
        val top = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        top.addView(button("✎") { showThemes() }, lp(dp(48), dp(44)))
        val spacer = View(this); top.addView(spacer, LinearLayout.LayoutParams(0, 1, 1f))
        top.addView(button("⚙") { startActivity(Intent(Settings.ACTION_SETTINGS)) }, lp(dp(48), dp(44)))
        root.addView(top, lp(-1, dp(42)))

        val carrier = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        carrier.addView(text(if (iosMode) "CONTROL CENTRE  ·  DEVICE STATUS" else "MOBILE NETWORK  ·  DEVICE STATUS", 10f, ink, semiFont), LinearLayout.LayoutParams(0, dp(34), 1f))
        carrier.addView(text("4G  ▮▮  5G  ▮▮  ◉  ◌", 11f, ink, mediumFont), lp(-2, dp(34)))
        root.addView(carrier, lp(-1, dp(30)))

        val devices = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun devicePill(symbol: String, title: String, detail: String, active: Boolean, action: String) = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(8), dp(8), dp(8))
            background = gradient(intArrayOf(Color.argb(92,255,255,255), Color.argb(32,255,255,255)), 34f, Color.argb(80,255,255,255))
            addView(TextView(this@MainActivity).apply {
                text = symbol; textSize = 22f; gravity = Gravity.CENTER; setTextColor(Color.WHITE)
                background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(if (active) activeTint else Color.argb(65,255,255,255)) }
            }, lp(dp(44), dp(44)))
            val labels = vertical().apply {
                setPadding(dp(9), 0, 0, 0)
                addView(text(title, 13f, ink, semiFont), lp(-1, dp(22)))
                addView(text(detail, 10f, muted, regularFont), lp(-1, dp(19)))
            }
            addView(labels, LinearLayout.LayoutParams(0, -2, 1f))
            isClickable = true
            setOnClickListener { try { startActivity(Intent(action)) } catch (_: Exception) { startActivity(Intent(Settings.ACTION_SETTINGS)) } }
        }
        devices.addView(devicePill("◉", "Wi-Fi", "Open network settings", true, Settings.ACTION_WIFI_SETTINGS), LinearLayout.LayoutParams(0, dp(60), 1f))
        val deviceGap = View(this); devices.addView(deviceGap, lp(dp(8), 1))
        devices.addView(devicePill("ᛒ", "Bluetooth", "Open device settings", true, Settings.ACTION_BLUETOOTH_SETTINGS), LinearLayout.LayoutParams(0, dp(60), 1f))
        val devParams = lp(-1, dp(60)); devParams.topMargin = dp(8); root.addView(devices, devParams)

        val mainRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val media = glassCard(false, 34f).apply {
            setPadding(dp(16), dp(14), dp(14), dp(12))
            background = gradient(intArrayOf(Color.argb(105,255,255,255), Color.argb(30,255,255,255)), 34f, Color.argb(85,255,255,255))
        }
        media.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(TextView(this@MainActivity).apply {
                text = "♫"; textSize = 25f; gravity = Gravity.CENTER; setTextColor(ink)
                background = gradient(intArrayOf(Color.rgb(105,78,130), Color.rgb(44,53,86)), 14f)
            }, lp(dp(48), dp(48)))
            addView(text("◉", 22f, ink, mediumFont).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(0, dp(48), 1f))
        }, lp(-1, dp(52)))
        media.addView(text("Now playing", 14f, ink, semiFont), lp(-1, dp(25)))
        media.addView(text("No media session active", 11f, muted, regularFont), lp(-1, dp(22)))
        media.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER
            listOf("|◀", "Ⅱ", "▶|").forEach { glyph ->
                addView(text(glyph, 22f, ink, semiFont).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(0, dp(40), 1f))
            }
        }, lp(-1, dp(40)))
        mainRow.addView(media, LinearLayout.LayoutParams(0, dp(174), 1.35f))
        val sliderGap = View(this); mainRow.addView(sliderGap, lp(dp(8), 1))
        fun verticalSlider(icon: String, initial: Int, label: String) = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            background = gradient(intArrayOf(Color.argb(58,255,255,255), Color.argb(24,255,255,255)), 34f, Color.argb(65,255,255,255))
            val fill = View(this@MainActivity).apply {
                background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    intArrayOf(Color.argb(0,255,255,255), Color.argb(245,255,255,255))).apply { cornerRadius = dp(28).toFloat() }
            }
            val track = FrameLayout(this@MainActivity).apply {
                background = GradientDrawable().apply { setColor(Color.argb(32,0,0,0)); cornerRadius = dp(30).toFloat() }
                addView(fill, FrameLayout.LayoutParams(-1, (dp(100) * initial / 100f).toInt(), Gravity.BOTTOM))
            }
            addView(track, lp(dp(66), dp(100)))
            addView(text(icon, 24f, Color.rgb(35,39,49), semiFont).apply { gravity = Gravity.CENTER }, lp(dp(66), dp(46)))
            addView(text(label, 9f, muted, mediumFont).apply { gravity = Gravity.CENTER }, lp(dp(66), dp(18)))
        }
        mainRow.addView(verticalSlider("☼", 55, "LIGHT"), lp(dp(70), dp(174)))
        val sliderGap2 = View(this); mainRow.addView(sliderGap2, lp(dp(6), 1))
        mainRow.addView(verticalSlider("◖", 48, "SOUND"), lp(dp(70), dp(174)))
        val mainParams = lp(-1, dp(174)); mainParams.topMargin = dp(12); root.addView(mainRow, mainParams)

        val controls = listOf(
            Triple("◉", "Wearable", Settings.ACTION_BLUETOOTH_SETTINGS),
            Triple("◌", "Earbuds", Settings.ACTION_BLUETOOTH_SETTINGS),
            Triple("◎", "Audio", Settings.ACTION_SOUND_SETTINGS),
            Triple("◉", "Cast", Settings.ACTION_CAST_SETTINGS),
            Triple("↕", "Mobile data", Settings.ACTION_WIRELESS_SETTINGS),
            Triple("▤", "Flashlight", Settings.ACTION_SETTINGS),
            Triple("⌖", "Location", Settings.ACTION_LOCATION_SOURCE_SETTINGS),
            Triple("✈", "Airplane", Settings.ACTION_AIRPLANE_MODE_SETTINGS),
            Triple("▣", "Auto rotate", Settings.ACTION_DISPLAY_SETTINGS),
            Triple("☼", "Eye comfort", Settings.ACTION_DISPLAY_SETTINGS),
            Triple("◉", "Nearby share", Settings.ACTION_SETTINGS),
            Triple("☾", "Do not disturb", Settings.ACTION_SOUND_SETTINGS),
            Triple("◐", "Dark mode", Settings.ACTION_DISPLAY_SETTINGS),
            Triple("▧", "Screenshot", Settings.ACTION_SETTINGS),
            Triple("▣", "Screen record", Settings.ACTION_SETTINGS),
            Triple("⌁", "Hotspot", Settings.ACTION_WIRELESS_SETTINGS)
        )
        val compactControls = prefs.getString("control_density", "Comfortable") == "Compact"
        val grid = GridLayout(this).apply { columnCount = 4; useDefaultMargins = false }
        controls.forEachIndexed { index, item ->
            val active = index == 0 || index == 6 || index == 9
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                val disc = TextView(this@MainActivity).apply {
                    text = item.first; textSize = 25f; gravity = Gravity.CENTER; setTextColor(Color.WHITE)
                    background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(if (active) activeTint else Color.argb(65,255,255,255)); setStroke(dp(1), Color.argb(70,255,255,255)) }
                }
                addView(disc, lp(dp(58), dp(58)))
                addView(text(item.second, 9.5f, ink, mediumFont).apply { gravity = Gravity.CENTER }, lp(-1, dp(20)))
                isClickable = true; setOnClickListener { try { startActivity(Intent(item.third)) } catch (_: Exception) { startActivity(Intent(Settings.ACTION_SETTINGS)) } }
            }
            grid.addView(cell, GridLayout.LayoutParams().apply {
                width = 0; height = dp(if (compactControls) 67 else 80); columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                setMargins(dp(2), dp(3), dp(2), dp(3))
            })
        }
        val gridParams = lp(-1, dp(if (compactControls) 290 else 340)); gridParams.topMargin = dp(8); root.addView(grid, gridParams)
        root.addView(text("●   ○", 12f, muted, mediumFont).apply { gravity = Gravity.CENTER }, lp(-1, dp(18)))
        root.addView(button("Done") { showHome() }, lp(-1, dp(42)))
        setContentView(root)
    }

    private fun showLauncherSettings() {
        updateSystemBars()
        page = "settings"
        root = basePage(42)
        root.addView(text("Launcher settings", 27f, ink, semiFont), lp(-1, dp(52)))
        root.addView(text("PERSONALIZE YOUR NOVA EXPERIENCE", 10f, muted, mediumFont), lp(-1, dp(28)))

        val iconCard = glassCard(true)
        iconCard.addView(text("Icon size", 16f, ink, semiFont), lp(-1, dp(28)))
        val sizeValue = text("${prefs.getInt("icon_size", 46)} dp", 12f, accent, mediumFont)
        iconCard.addView(sizeValue, lp(-1, dp(22)))
        val size = SeekBar(this).apply {
            max = 40; progress = (prefs.getInt("icon_size", 46) - 32).coerceIn(0, 40)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    val value = progress + 32; sizeValue.text = "$value dp"
                    prefs.edit().putInt("icon_size", value).apply()
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }
        iconCard.addView(size, lp(-1, dp(42)))
        val bgSwitch = Switch(this).apply {
            text = "Icon background"
            setTextColor(ink); typeface = mediumFont; textSize = 14f
            isChecked = prefs.getBoolean("icon_background", false)
            setOnCheckedChangeListener { _, checked -> prefs.edit().putBoolean("icon_background", checked).apply() }
        }
        iconCard.addView(bgSwitch, lp(-1, dp(48)))
        root.addView(iconCard, lp(-1, dp(174)))

        val styleCard = glassCard(true)
        styleCard.addView(text("Interface style", 16f, ink, semiFont), lp(-1, dp(30)))
        val style = prefs.getString("ui_style", "ColorOS") ?: "ColorOS"
        val styleGroup = RadioGroup(this).apply { orientation = RadioGroup.HORIZONTAL }
        listOf("ColorOS", "iOS", "OxygenOS").forEach { name ->
            val radio = RadioButton(this).apply { text = name; setTextColor(ink); typeface = mediumFont; isChecked = name == style; id = View.generateViewId() }
            styleGroup.addView(radio, RadioGroup.LayoutParams(0, dp(48), 1f))
        }
        styleGroup.setOnCheckedChangeListener { group, checkedId ->
            val chosen = group.findViewById<RadioButton>(checkedId)?.text?.toString() ?: "ColorOS"
            prefs.edit().putString("ui_style", chosen).apply()
        }
        styleCard.addView(styleGroup, lp(-1, dp(52)))
        root.addView(styleCard, lp(-1, dp(104)))

        val iconPackCard = glassCard(true)
        iconPackCard.addView(text("Third-party icon pack", 16f, ink, semiFont), lp(-1, dp(28)))
        val currentPack = prefs.getString("icon_pack_name", "System icons") ?: "System icons"
        iconPackCard.addView(text("Selected: $currentPack", 11f, muted), lp(-1, dp(24)))
        iconPackCard.addView(button("Choose installed icon pack") { chooseIconPack() }, lp(-1, dp(46)))
        root.addView(iconPackCard, lp(-1, dp(126)))

        val lockCard = glassCard(true)
        lockCard.addView(text("Gestures", 16f, ink, semiFont), lp(-1, dp(28)))
        val lockSwitch = Switch(this).apply {
            text = "Double-tap home to lock"
            setTextColor(ink); typeface = mediumFont; textSize = 13f
            isChecked = prefs.getBoolean("double_tap_lock", true)
            setOnCheckedChangeListener { _, checked -> prefs.edit().putBoolean("double_tap_lock", checked).apply() }
        }
        lockCard.addView(lockSwitch, lp(-1, dp(48)))
        lockCard.addView(text("Swipe down from the top of the home screen to open only the Control Centre.", 11f, muted), lp(-1, dp(38)))
        root.addView(lockCard, lp(-1, dp(122)))
        root.addView(button("Enable device-admin permission for screen lock") { requestLockPermission() }, lp(-1, dp(48)))

        val appearanceCard = glassCard(true)
        appearanceCard.addView(text("Appearance mode", 16f, ink, semiFont), lp(-1, dp(28)))
        appearanceCard.addView(text("Choose a true light, dark, AMOLED-black or system-following theme.", 11f, muted), lp(-1, dp(34)))
        appearanceCard.addView(button("Mode: ${prefs.getString("appearance_mode", "Dark")}") {
            val modes = arrayOf("Light", "Dark", "AMOLED", "System")
            AlertDialog.Builder(this).setTitle("Appearance mode").setSingleChoiceItems(modes, modes.indexOf(prefs.getString("appearance_mode", "Dark"))) { dialog, which ->
                prefs.edit().putString("appearance_mode", modes[which]).apply(); dialog.dismiss(); showLauncherSettings()
            }.setNegativeButton("Cancel", null).show()
        }, lp(-1, dp(44)))
        root.addView(appearanceCard, lp(-1, dp(132)))

        val colorCard = glassCard(true)
        colorCard.addView(text("Accent colour", 16f, ink, semiFont), lp(-1, dp(28)))
        colorCard.addView(text("Used for active controls and highlights.", 11f, muted), lp(-1, dp(24)))
        colorCard.addView(button("Choose accent colour") {
            val names = arrayOf("Ocean cyan", "iOS blue", "Violet", "Emerald", "Rose", "Amber")
            val colors = intArrayOf(Color.rgb(35,190,202), Color.rgb(45,125,255), Color.rgb(145,95,245), Color.rgb(35,190,130), Color.rgb(238,105,155), Color.rgb(235,170,65))
            AlertDialog.Builder(this).setTitle("Accent colour").setItems(names) { _, which -> prefs.edit().putInt("accent_color", colors[which]).apply(); showLauncherSettings() }.show()
        }, lp(-1, dp(44)))
        root.addView(colorCard, lp(-1, dp(118)))

        val displayCard = glassCard(true)
        displayCard.addView(text("Display & layout", 16f, ink, semiFont), lp(-1, dp(28)))
        displayCard.addView(text("App drawer columns: ${prefs.getInt("drawer_columns", 4)}", 12f, muted), lp(-1, dp(22)))
        val columns = RadioGroup(this).apply { orientation = RadioGroup.HORIZONTAL }
        listOf(3, 4, 5).forEach { count ->
            val radio = RadioButton(this).apply { text = "${count} columns"; setTextColor(ink); textSize = 11f; isChecked = prefs.getInt("drawer_columns", 4) == count; id = View.generateViewId() }
            columns.addView(radio, RadioGroup.LayoutParams(0, dp(44), 1f))
        }
        columns.setOnCheckedChangeListener { group, id ->
            val chosen = group.findViewById<RadioButton>(id)?.text?.toString()?.substringBefore(" ")?.toIntOrNull() ?: 4
            prefs.edit().putInt("drawer_columns", chosen).apply()
        }
        displayCard.addView(columns, lp(-1, dp(46)))
        val fontRow = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        fontRow.addView(text("Font family", 13f, ink, mediumFont), LinearLayout.LayoutParams(0, dp(44), 1f))
        fontRow.addView(button(prefs.getString("font_family", "Cabin") ?: "Cabin") {
            val fonts = arrayOf("Cabin", "System", "Serif")
            AlertDialog.Builder(this).setTitle("Font family").setItems(fonts) { _, which ->
                prefs.edit().putString("font_family", fonts[which]).apply(); applyFontChoice(); showLauncherSettings()
            }.show()
        }, lp(dp(130), dp(42)))
        displayCard.addView(fontRow, lp(-1, dp(46)))
        root.addView(displayCard, lp(-1, dp(160)))

        val glassCardSettings = glassCard(true)
        glassCardSettings.addView(text("Glass & translucency", 16f, ink, semiFont), lp(-1, dp(28)))
        glassCardSettings.addView(text("Tune the frosted panels across the launcher and Control Centre.", 11f, muted), lp(-1, dp(30)))
        val glassValue = text("Glass intensity: ${prefs.getInt("glass_intensity", 55)}%", 12f, accent, mediumFont)
        glassCardSettings.addView(glassValue, lp(-1, dp(22)))
        glassCardSettings.addView(SeekBar(this).apply {
            max = 100
            progress = prefs.getInt("glass_intensity", 55).coerceIn(0, 100)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    prefs.edit().putInt("glass_intensity", progress).apply()
                    glassValue.text = "Glass intensity: $progress%"
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }, lp(-1, dp(42)))
        root.addView(glassCardSettings, lp(-1, dp(142)))

        val controlCard = glassCard(true)
        controlCard.addView(text("Control Centre", 16f, ink, semiFont), lp(-1, dp(28)))
        controlCard.addView(text("Choose a denser or more spacious quick-settings layout.", 11f, muted), lp(-1, dp(30)))
        controlCard.addView(button("Layout: ${prefs.getString("control_density", "Comfortable")}") {
            val options = arrayOf("Comfortable", "Compact")
            AlertDialog.Builder(this).setTitle("Control Centre layout")
                .setSingleChoiceItems(options, options.indexOf(prefs.getString("control_density", "Comfortable"))) { dialog, which ->
                    prefs.edit().putString("control_density", options[which]).apply()
                    dialog.dismiss(); showLauncherSettings()
                }.setNegativeButton("Cancel", null).show()
        }, lp(-1, dp(44)))
        root.addView(controlCard, lp(-1, dp(112)))

        val homeCard = glassCard(true)
        homeCard.addView(text("Home screen & behaviour", 16f, ink, semiFont), lp(-1, dp(28)))
        val hapticsPreview = Switch(this).apply {
            text = "Haptic feedback"
            setTextColor(ink); typeface = mediumFont; textSize = 13f
            isChecked = prefs.getBoolean("haptics", true)
            setOnCheckedChangeListener { _, checked -> prefs.edit().putBoolean("haptics", checked).apply() }
        }
        homeCard.addView(hapticsPreview, lp(-1, dp(46)))
        val doubleTap = Switch(this).apply {
            text = "Double-tap to lock"
            setTextColor(ink); typeface = mediumFont; textSize = 13f
            isChecked = prefs.getBoolean("double_tap_lock", true)
            setOnCheckedChangeListener { _, checked -> prefs.edit().putBoolean("double_tap_lock", checked).apply() }
        }
        homeCard.addView(doubleTap, lp(-1, dp(46)))
        homeCard.addView(text("Swipe down on the home screen opens the launcher Control Centre. Locking needs Device Admin approval.", 10.5f, muted), lp(-1, dp(40)))
        root.addView(homeCard, lp(-1, dp(166)))

        val islandCard = glassCard(true)
        islandCard.addView(text("Dynamic Island", 17f, ink, semiFont), lp(-1, dp(30)))
        islandCard.addView(text("Live notification previews from apps that post Android notifications. Each option can be changed here.", 11f, muted), lp(-1, dp(42)))
        fun islandSwitch(label: String, key: String, defaultValue: Boolean, description: String? = null) {
            val row = Switch(this).apply {
                text = label; textSize = 13f; setTextColor(ink); typeface = mediumFont
                isChecked = prefs.getBoolean(key, defaultValue)
                setOnCheckedChangeListener { _, checked ->
                    prefs.edit().putBoolean(key, checked).apply()
                    if (page == "settings") { /* persisted immediately; home preview refreshes when returning */ }
                }
            }
            islandCard.addView(row, lp(-1, dp(46)))
            if (description != null) islandCard.addView(text(description, 10f, muted), lp(-1, dp(30)))
        }
        islandSwitch("Enable Dynamic Island", "island_enabled", true)
        islandSwitch("Show app name", "island_show_app", true)
        islandSwitch("Show notification text", "island_show_text", true)
        islandSwitch("Expand on new notification", "island_expand_new", false)
        islandCard.addView(button(if (NotificationBridge.hasAccess(this)) "Notification access: enabled · Manage" else "Grant notification access") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }, lp(-1, dp(44)))
        islandCard.addView(button("Preview notification history") { showIslandDetails() }, lp(-1, dp(44)))
        root.addView(islandCard, lp(-1, dp(390)))

        val comfortCard = glassCard(true)
        comfortCard.addView(text("Experience", 16f, ink, semiFont), lp(-1, dp(28)))
        val haptics = Switch(this).apply {
            text = "Haptic feedback on launcher actions"; textSize = 12f; setTextColor(ink); typeface = mediumFont
            isChecked = prefs.getBoolean("haptics", true)
            setOnCheckedChangeListener { _, checked -> prefs.edit().putBoolean("haptics", checked).apply() }
        }
        comfortCard.addView(haptics, lp(-1, dp(48)))
        comfortCard.addView(text("More controls: notification access, Android wallpaper, accessibility and app permissions.", 11f, muted), lp(-1, dp(38)))
        comfortCard.addView(button("Open Android display & wallpaper settings") { startActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS)) }, lp(-1, dp(44)))
        comfortCard.addView(button("Open notification access") { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }, lp(-1, dp(44)))
        root.addView(comfortCard, lp(-1, dp(190)))

        root.addView(button("Back to home") { showHome() }, lp(-1, dp(48)))
        val settingsContent = root
        val settingsScroll = ScrollView(this).apply { isFillViewport = true; addView(settingsContent) }
        setContentView(settingsScroll)
    }

    private fun chooseIconPack() {
        val candidates = linkedMapOf<String, String>()
        val actions = listOf("org.adw.launcher.THEMES", "com.novalauncher.THEME", "com.teslacoilsw.launcher.THEME", "com.gau.go.launcherex.theme")
        actions.forEach { action ->
            try {
                val intent = Intent(action)
                val matches = packageManager.queryIntentActivities(intent, PackageManager.MATCH_ALL)
                matches.forEach { info ->
                    val pkg = info.activityInfo.packageName
                    val label = packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
                    candidates[pkg] = label
                }
            } catch (_: Exception) { }
        }
        val entries = listOf("System icons") + candidates.entries.map { "${it.value}  (${it.key})" }
        AlertDialog.Builder(this).setTitle("Choose icon pack")
            .setItems(entries.toTypedArray()) { _, which ->
                if (which == 0) {
                    prefs.edit().remove("icon_pack_package").putString("icon_pack_name", "System icons").apply()
                } else {
                    val selected = candidates.entries.elementAt(which - 1)
                    prefs.edit().putString("icon_pack_package", selected.key).putString("icon_pack_name", selected.value).apply()
                }
                iconPackCachePackage = null
                loadApps()
                Toast.makeText(this, "Icon pack selection saved. Compatible appfilter entries will be used.", Toast.LENGTH_LONG).show()
                showLauncherSettings()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun resolveLauncherIcon(app: ApplicationInfo): Drawable {
        val pack = prefs.getString("icon_pack_package", null) ?: return packageManager.getApplicationIcon(app)
        if (iconPackCachePackage != pack) {
            val map = mutableMapOf<String, String>()
            try {
                val resources = packageManager.getResourcesForApplication(pack)
                val xmlId = resources.getIdentifier("appfilter", "xml", pack)
                if (xmlId != 0) {
                    val parser = resources.getXml(xmlId)
                    var event = parser.eventType
                    while (event != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
                        if (event == org.xmlpull.v1.XmlPullParser.START_TAG && parser.name == "item") {
                            val component = parser.getAttributeValue(null, "component").orEmpty()
                            val drawable = parser.getAttributeValue(null, "drawable").orEmpty()
                            val componentBody = component.removePrefix("ComponentInfo{").removeSuffix("}")
                            val appPackage = componentBody.substringBefore("/")
                            if (appPackage.isNotBlank() && drawable.isNotBlank()) map[appPackage] = drawable
                        }
                        event = parser.next()
                    }
                    parser.close()
                }
            } catch (_: Exception) { }
            iconPackMap = map
            iconPackCachePackage = pack
        }
        return try {
            val resources = packageManager.getResourcesForApplication(pack)
            val drawableName = iconPackMap[app.packageName]
            val id = if (drawableName == null) 0 else resources.getIdentifier(drawableName, "drawable", pack)
            if (id != 0) resources.getDrawable(id, theme) else packageManager.getApplicationIcon(app)
        } catch (_: Exception) { packageManager.getApplicationIcon(app) }
    }

    private fun requestLockPermission() {
        val component = ComponentName(this, NovaDeviceAdminReceiver::class.java)
        val manager = getSystemService(DEVICE_POLICY_SERVICE) as DevicePolicyManager
        if (manager.isAdminActive(component)) {
            Toast.makeText(this, "Screen-lock permission is already enabled", Toast.LENGTH_SHORT).show(); return
        }
        val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
            putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, component)
            putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Allow Mochi Nova to lock the screen when you double-tap the home screen.")
        }
        startActivity(intent)
    }

    private fun lockScreen() {
        val component = ComponentName(this, NovaDeviceAdminReceiver::class.java)
        val manager = getSystemService(DEVICE_POLICY_SERVICE) as DevicePolicyManager
        if (manager.isAdminActive(component)) manager.lockNow() else {
            Toast.makeText(this, "Enable device-admin permission to use double-tap lock", Toast.LENGTH_LONG).show()
            requestLockPermission()
        }
    }

    private fun showThemes() {
        updateSystemBars()
        page = "themes"
        root = basePage(48)
        root.addView(text("Appearance", 28f, ink, semiFont), lp(-1, dp(54)))
        root.addView(text("A restrained palette, soft depth and clean typography.", 13f, muted), lp(-1, dp(48)))
        val preview = glassCard(true, 28f)
        preview.addView(text("NOVA  /  GLASS", 11f, accent, boldFont), lp(-1, dp(24)))
        preview.addView(text("Quietly premium.", 24f, ink, mediumFont), lp(-1, dp(52)))
        preview.addView(text("Cabin type family · Midnight glass", 12f, muted), lp(-1, dp(24)))
        root.addView(preview, lp(-1, dp(130)))
        val gap = View(this); root.addView(gap, LinearLayout.LayoutParams(1, dp(14)))
        root.addView(button("Full launcher settings") { showLauncherSettings() }, lp(-1, dp(52)))
        root.addView(button("Open Android wallpaper settings") { startActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS)) }, lp(-1, dp(52)))
        root.addView(button("Back to home") { showHome() }, lp(-1, dp(52)))
        setContentView(root)
    }

    private fun showIslandDetails() {
        val hasAccess = NotificationBridge.hasAccess(this)
        if (!hasAccess) {
            AlertDialog.Builder(this).setTitle("Nova Island")
                .setMessage("To receive notifications from other apps, enable Mochi Nova under Android Notification access. Android requires your approval. The launcher cannot read notifications until you grant access.")
                .setPositiveButton("Open notification access") { _, _ -> startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                .setNegativeButton("Cancel", null).show()
            return
        }
        val items = NotificationBridge.items
        val lines = if (items.isEmpty()) listOf("No recent notifications") else items.map {
            val body = it.text.replace('\n', ' ').take(90)
            "${it.appName}\n${it.title}" + if (body.isBlank()) "" else "\n$body"
        }
        AlertDialog.Builder(this).setTitle("Dynamic Island · Recent notifications")
            .setItems(lines.toTypedArray()) { _, which ->
                val item = items.getOrNull(which) ?: return@setItems
                try {
                    val pending = NotificationBridge.contentIntent(item.key)
                    if (pending != null) pending.send()
                    else packageManager.getLaunchIntentForPackage(item.packageName)?.let { startActivity(it) }
                } catch (_: Exception) { packageManager.getLaunchIntentForPackage(item.packageName)?.let { startActivity(it) } }
            }
            .setNeutralButton("Clear history") { _, _ -> NotificationBridge.clear(); if (page == "home") showHome() }
            .setNegativeButton("Close", null).show()
    }

    override fun onResume() {
        super.onResume()
        if (::root.isInitialized && page == "home") showHome()
        if (::root.isInitialized && page == "drawer") loadApps()
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (page == "home") {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    touchStartY = event.y
                    trackingTopSwipe = event.y <= dp(105)
                    val now = System.currentTimeMillis()
                    val dx = event.x - lastTapX; val dy = event.y - lastTapY
                    if (prefs.getBoolean("double_tap_lock", true) && now - lastTapAt in 1..330 && dx * dx + dy * dy < dp(48) * dp(48) && event.y > dp(150) && event.y < resources.displayMetrics.heightPixels * 0.78f) {
                        lastTapAt = 0L
                        lockScreen()
                        return true
                    }
                    lastTapAt = now; lastTapX = event.x; lastTapY = event.y
                }
                MotionEvent.ACTION_MOVE -> if (trackingTopSwipe && event.y - touchStartY > dp(75)) {
                    trackingTopSwipe = false
                    showControlCentre()
                    return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> trackingTopSwipe = false
            }
        }
        return super.dispatchTouchEvent(event)
    }

    @Deprecated("Deprecated in Android")
    override fun onBackPressed() { if (page == "home") super.onBackPressed() else showHome() }
}
