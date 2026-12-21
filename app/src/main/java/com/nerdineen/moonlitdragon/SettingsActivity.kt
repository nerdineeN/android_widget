package com.nerdineen.moonlitdragon

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.WallpaperManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.os.SystemClock
import android.view.MotionEvent
import kotlin.math.abs
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.roundToInt

/** The app screen: allow location, set the wallpaper, and preview the weather looks. */
class SettingsActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var locationButton: Button
    private lateinit var weatherButton: Button
    private lateinit var timeButton: Button
    private lateinit var windButton: Button
    private lateinit var tempButton: Button
    private lateinit var seasonButton: Button
    private lateinit var batteryButton: Button
    private lateinit var preview: GalleryView
    private lateinit var sceneTitle: TextView
    private lateinit var sceneBadges: TextView
    private lateinit var activeHint: TextView
    private lateinit var turnOnButton: Button
    private val timeChips = mutableListOf<TextView>()
    private val thumbs = HashMap<Int, LinearLayout>()
    /** The scene shown in the big preview. */
    private var selected = 0
    private var previewTime = 0

    private val gold = 0xFFE9C46A.toInt()
    /** Scene ids in the order the button steps through them, with their names. */
    private val SCENE_ORDER = listOf(0, 1, 3, 4, 5, 6, 7, 2)
    private val SCENE_NAMES = mapOf(
        0 to "Castle with dragon", 1 to "Western porch", 3 to "Temple on the Nile", 4 to "Greek temple",
        5 to "Neon city", 6 to "Pirate dock", 7 to "Red ruined city", 2 to "Take turns (every 3 hours)",
    )
    private val BATTERY_CHOICES = listOf("Balanced (20 fps)", "Smooth (30 fps)", "Battery saver (10 fps)")
    private val violet = 0xFF1B1638.toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(48), dp(24), dp(32))
        }
        root.addView(text("Moonlit Dragon", 30f, gold, bold = true))
        root.addView(text("Swipe through your scenes, try a time of day, then choose where each one goes.", 14f, 0xFFE8E0FF.toInt()).apply {
            setPadding(0, dp(4), 0, dp(14))
        })

        // ---- the gallery: a big live preview you can swipe ----
        val dm = resources.displayMetrics
        val previewH = (dm.heightPixels * 0.56f).roundToInt()
        preview = GalleryView(this)
        val frame = android.widget.FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, previewH)
            background = GradientDrawable().apply { setColor(Color.BLACK); cornerRadius = dp(22).toFloat(); setStroke(dp(2), gold) }
            clipToOutline = true
            outlineProvider = android.view.ViewOutlineProvider.BACKGROUND
            setPadding(dp(2), dp(2), dp(2), dp(2))
        }
        frame.addView(preview, android.widget.FrameLayout.LayoutParams(-1, -1))
        sceneTitle = text("", 22f, gold, bold = true).apply {
            setShadowLayer(8f, 0f, 2f, Color.BLACK)
            gravity = Gravity.CENTER
        }
        sceneBadges = text("", 13f, Color.WHITE).apply {
            setShadowLayer(6f, 0f, 1f, Color.BLACK)
            gravity = Gravity.CENTER
        }
        val caption = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(28), dp(12), dp(12))
            background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.BOTTOM_TOP, intArrayOf(0xCC000000.toInt(), 0x00000000),
            )
            addView(sceneTitle); addView(sceneBadges)
        }
        frame.addView(caption, android.widget.FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
        frame.addView(arrow("‹") { step(-1) }, android.widget.FrameLayout.LayoutParams(dp(44), dp(72), Gravity.START or Gravity.CENTER_VERTICAL))
        frame.addView(arrow("›") { step(1) }, android.widget.FrameLayout.LayoutParams(dp(44), dp(72), Gravity.END or Gravity.CENTER_VERTICAL))
        frame.addView(text("⤢", 20f, gold, bold = true).apply {
            gravity = Gravity.CENTER
            background = GradientDrawable().apply { setColor(0x99000000.toInt()); cornerRadius = dp(18).toFloat() }
            setOnClickListener {
                startActivity(Intent(this@SettingsActivity, PreviewActivity::class.java)
                    .putExtra("show", selected).putExtra("showTime", previewTime))
            }
        }, android.widget.FrameLayout.LayoutParams(dp(36), dp(36), Gravity.END or Gravity.TOP).apply { setMargins(0, dp(10), dp(10), 0) })
        root.addView(frame)

        // time of day, just for this preview
        val chips = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(10), 0, 0) }
        for ((label, t) in listOf("Now" to 0, "Sunrise" to 2, "Day" to 1, "Sunset" to 3, "Night" to 4, "Fast" to 5)) {
            val chip = chip(label) { previewTime = t; preview.scene.previewTime = t; refreshGallery() }
            chip.tag = t
            timeChips += chip
            chips.addView(chip, LinearLayout.LayoutParams(0, dp(36), 1f).apply { marginEnd = dp(4) })
        }
        root.addView(chips)

        // where to put it
        val setRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        setRow.addView(button("Home") { assign(home = true, lock = false) }, LinearLayout.LayoutParams(0, dp(52), 1f).apply { topMargin = dp(12); marginEnd = dp(6) })
        setRow.addView(button("Lock") { assign(home = false, lock = true) }, LinearLayout.LayoutParams(0, dp(52), 1f).apply { topMargin = dp(12); marginEnd = dp(6) })
        setRow.addView(button("Both") { assign(home = true, lock = true) }, LinearLayout.LayoutParams(0, dp(52), 1f).apply { topMargin = dp(12) })
        root.addView(text("Use this scene on my…", 13f, 0xFFCFC6EE.toInt()).apply { setPadding(dp(4), dp(16), 0, 0) })
        root.addView(setRow)
        activeHint = text("", 13f, 0xFFFFD98A.toInt()).apply { setPadding(dp(4), dp(8), dp(4), 0) }
        root.addView(activeHint)
        root.addView(button("Turn on Moonlit wallpaper") { setWallpaper() }.also { turnOnButton = it })

        // every scene as a little card
        root.addView(text("All scenes", 18f, gold, bold = true).apply { setPadding(0, dp(22), 0, dp(6)) })
        val strip = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 0, dp(8), 0) }
        for (id in SCENE_ORDER) {
            val card = thumbCard(id)
            thumbs[id] = card
            strip.addView(card)
        }
        root.addView(android.widget.HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(strip)
        })

        status = text("", 14f, Color.WHITE).apply {
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = GradientDrawable().apply {
                setColor(0xCC1B1638.toInt()); cornerRadius = dp(14).toFloat(); setStroke(dp(1), 0x66E9C46A)
            }
            setLineSpacing(0f, 1.25f)
        }
        root.addView(text("Sky and weather", 18f, gold, bold = true).apply { setPadding(0, dp(22), 0, dp(6)) })
        root.addView(status)
        locationButton = button("Use my location for weather") { askLocation() }
        root.addView(locationButton)
        root.addView(button("Refresh weather now") {
            status.text = "Checking the sky…"
            WeatherRepo.refreshAsync(this, force = true) { refreshStatus() }
        })

        root.addView(text("Try the weather on your wallpaper", 18f, gold, bold = true).apply { setPadding(0, dp(22), 0, dp(4)) })
        root.addView(text("These change the real wallpaper (and the preview above) so you can test looks. Set them back to Live to follow the real sky.", 13f, 0xFFCFC6EE.toInt()))
        weatherButton = button("") { cycleWeather() }
        timeButton = button("") { cycleTime() }
        windButton = button("") { cycleWind() }
        tempButton = button("") { cycle("override_temp", Env.TEMP_CHOICES.size) }
        seasonButton = button("") { cycle("override_season", Env.SEASON_CHOICES.size) }
        root.addView(weatherButton)
        root.addView(windButton)
        root.addView(timeButton)
        root.addView(tempButton)
        root.addView(seasonButton)

        root.addView(text("Extras", 18f, gold, bold = true).apply { setPadding(0, dp(22), 0, dp(4)) })
        root.addView(text("Little creatures and lights. Switch off any you don't want; the preview above follows along.", 13f, 0xFFCFC6EE.toInt()))
        val xp = WeatherRepo.prefs(this)
        for (item in Extras.ITEMS) {
            root.addView(android.widget.Switch(this).apply {
                text = item.label + "\n" + item.where
                textSize = 15f
                setTextColor(0xFFEDE6FF.toInt())
                isChecked = xp.getBoolean(Extras.key(item.key), true)
                setPadding(0, dp(8), 0, dp(8))
                thumbTintList = android.content.res.ColorStateList.valueOf(gold)
                setOnCheckedChangeListener { _, on ->
                    xp.edit().putBoolean(Extras.key(item.key), on).apply()
                    try { preview.scene.updateEnvironment() } catch (e: Throwable) {}
                }
            })
        }

        root.addView(text("Battery", 18f, gold, bold = true).apply { setPadding(0, dp(22), 0, dp(4)) })
        root.addView(text("Balanced is smooth enough for most eyes and uses far less battery than Smooth. Saver turns on by itself when battery saver is on or you're under 20%.", 13f, 0xFFCFC6EE.toInt()))
        batteryButton = button("") { cycle("battery_mode", BATTERY_CHOICES.size) }
        root.addView(batteryButton)

        root.addView(text("Tip: on the castle, tap an empty spot on your home screen and the dragon flies there.", 13f, 0xFFCFC6EE.toInt()).apply {
            setPadding(0, dp(20), 0, 0)
        })

        val scroll = ScrollView(this).apply { addView(root) }
        scroll.background = backgroundArt()
        setContentView(scroll)
        window.statusBarColor = Color.TRANSPARENT
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
    }

    private var firstResume = true

    override fun onResume() {
        super.onResume()
        if (firstResume) { firstResume = false; select(homeScene()) }
        preview.resume()
        refreshStatus()
        if (WeatherRepo.hasLocationPermission(this)) updateLocation()
        else WeatherRepo.refreshAsync(this, force = false) { refreshStatus() }
    }

    private fun refreshStatus() {
        val prefs = WeatherRepo.prefs(this)
        val moon = MoonPhase.at(System.currentTimeMillis())
        val w = WeatherRepo.cached(this)
        val lines = mutableListOf<String>()
        lines += "🌙  Moon: ${moon.name}, ${(moon.illumination * 100).roundToInt()}% lit"
        lines += if (w != null) {
            val mins = ((System.currentTimeMillis() - w.fetchedAt) / 60000).toInt()
            val ago = if (mins < 1) "just now" else if (mins < 60) "$mins min ago" else "${mins / 60} h ago"
            "☁️  Weather: ${w.sky.label}, ${w.tempF.roundToInt()}°F, wind ${(w.windKmh * 0.621).roundToInt()} mph  (checked $ago)"
        } else {
            "☁️  Weather: not checked yet"
        }
        val hasPerm = WeatherRepo.hasLocationPermission(this)
        lines += when {
            hasPerm && WeatherRepo.savedLocation(this) != null -> "📍  Location: from your phone"
            hasPerm -> "📍  Location: looking… (Las Vegas until found)"
            else -> "📍  Location: Las Vegas (allow location to use yours)"
        }
        val os = prefs.getInt("override_sky", -1)
        val ot = prefs.getInt("override_time", 0)
        val ow = prefs.getInt("override_wind", 0)
        val oT = prefs.getInt("override_temp", 0)
        val oS = prefs.getInt("override_season", 0)
        val season = if (oS in 1..4) oS - 1 else Env.seasonAt(System.currentTimeMillis(), (WeatherRepo.savedLocation(this)?.first ?: WeatherRepo.DEFAULT_LAT) < 0)
        lines += "🍂  Season: " + Env.SEASON_CHOICES[season + 1]
        if (os >= 0 || ot > 0 || ow > 0 || oT > 0 || oS > 0) lines += "✨  Preview is on, so the wallpaper isn't following the real sky."
        status.text = lines.joinToString("\n")

        locationButton.visibility = if (hasPerm) View.GONE else View.VISIBLE
        weatherButton.text = "Weather: " + (if (os in Sky.values().indices) Sky.values()[os].label else "Live")
        windButton.text = "Wind: " + Env.WIND_CHOICES[ow.coerceIn(0, Env.WIND_CHOICES.lastIndex)]
        timeButton.text = "Time of day: " + Env.TIME_CHOICES[ot.coerceIn(0, Env.TIME_CHOICES.lastIndex)]
        tempButton.text = "Temperature: " + Env.TEMP_CHOICES[oT.coerceIn(0, Env.TEMP_CHOICES.lastIndex)]
        refreshGallery()
        batteryButton.text = "Motion: " + BATTERY_CHOICES[prefs.getInt("battery_mode", 0).coerceIn(0, BATTERY_CHOICES.lastIndex)]
        seasonButton.text = "Season: " + Env.SEASON_CHOICES[oS.coerceIn(0, Env.SEASON_CHOICES.lastIndex)]
    }

    private fun cycleWeather() {
        val p = WeatherRepo.prefs(this)
        val next = p.getInt("override_sky", -1) + 1
        p.edit().putInt("override_sky", if (next >= Sky.values().size) -1 else next).apply()
        refreshStatus()
    }

    private fun cycleTime() {
        val p = WeatherRepo.prefs(this)
        val next = (p.getInt("override_time", 0) + 1) % Env.TIME_CHOICES.size
        p.edit().putInt("override_time", next).apply()
        refreshStatus()
    }

    private fun cycle(key: String, size: Int) {
        val p = WeatherRepo.prefs(this)
        p.edit().putInt(key, (p.getInt(key, 0) + 1) % size).apply()
        refreshStatus()
    }

    private fun homeScene() = WeatherRepo.prefs(this).let { it.getInt("scene_home", it.getInt("scene", 0)) }
    private fun lockScene() = WeatherRepo.prefs(this).let { it.getInt("scene_lock", it.getInt("scene", 0)) }

    private fun select(id: Int) {
        selected = id
        preview.scene.forceScene = id
        refreshGallery()
        thumbs[id]?.let { card -> (card.parent?.parent as? android.widget.HorizontalScrollView)?.smoothScrollTo((card.left - dp(40)).coerceAtLeast(0), 0) }
    }

    fun swipe(d: Int) = step(d)

    private fun step(d: Int) {
        val i = SCENE_ORDER.indexOf(selected).coerceAtLeast(0)
        select(SCENE_ORDER[(i + d + SCENE_ORDER.size) % SCENE_ORDER.size])
    }

    private fun assign(home: Boolean, lock: Boolean) {
        val e = WeatherRepo.prefs(this).edit()
        if (home) e.putInt("scene_home", selected)
        if (lock) e.putInt("scene_lock", selected)
        e.apply()
        val where = if (home && lock) "home and lock screens" else if (home) "home screen" else "lock screen"
        android.widget.Toast.makeText(this, "${SCENE_NAMES[selected]} is on your $where", android.widget.Toast.LENGTH_SHORT).show()
        refreshGallery()
        if (!wallpaperActive()) setWallpaper()
    }

    private fun wallpaperActive(): Boolean = try {
        WallpaperManager.getInstance(this).wallpaperInfo?.packageName == packageName
    } catch (e: Throwable) { false }

    private fun refreshGallery() {
        if (!::preview.isInitialized) return
        val h = homeScene(); val l = lockScene()
        sceneTitle.text = SCENE_NAMES[selected]
        val on = listOfNotNull(if (h == selected) "Home screen" else null, if (l == selected) "Lock screen" else null)
        sceneBadges.text = (if (on.isEmpty()) "Not in use" else "On your " + on.joinToString(" and ")) +
            (if (selected == Keyframes.TAKE_TURNS) "  ·  a new scene every 3 hours" else "")
        for (c in timeChips) styleChip(c, c.tag == previewTime)
        for ((id, card) in thumbs) {
            val sel = id == selected
            (card.getChildAt(0).background as? GradientDrawable)?.setStroke(dp(if (sel) 3 else 1), if (sel) gold else 0x55E9C46A)
            val tags = listOfNotNull(if (h == id) "Home" else null, if (l == id) "Lock" else null)
            (card.getChildAt(2) as TextView).text = if (tags.isEmpty()) " " else tags.joinToString(" · ")
        }
        val active = wallpaperActive()
        turnOnButton.visibility = if (active) View.GONE else View.VISIBLE
        activeHint.text = if (active) "Home: ${SCENE_NAMES[h]}   ·   Lock: ${SCENE_NAMES[l]}"
        else "Moonlit isn't your wallpaper yet. Tap below, then choose Home and lock screens."
    }

    private fun thumbCard(id: Int): LinearLayout {
        val w = dp(96); val h = dp(160)
        val img = android.widget.ImageView(this).apply {
            scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
            background = GradientDrawable().apply { setColor(violet); cornerRadius = dp(12).toFloat(); setStroke(dp(1), 0x55E9C46A) }
            clipToOutline = true
            outlineProvider = android.view.ViewOutlineProvider.BACKGROUND
            setPadding(dp(2), dp(2), dp(2), dp(2))
            setImageBitmap(thumbFor(id))
        }
        val name = text(SCENE_NAMES[id] ?: "", 12f, Color.WHITE).apply { gravity = Gravity.CENTER; maxLines = 2 }
        val tag = text(" ", 11f, gold, bold = true).apply { gravity = Gravity.CENTER }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, dp(10), 0)
            addView(img, LinearLayout.LayoutParams(w, h))
            addView(name, LinearLayout.LayoutParams(w, -2).apply { topMargin = dp(4) })
            addView(tag, LinearLayout.LayoutParams(w, -2))
            setOnClickListener { select(id) }
            img.setOnClickListener { select(id) }
        }
    }

    private fun thumbFor(id: Int): android.graphics.Bitmap? {
        val def = Keyframes.byId(if (id == Keyframes.TAKE_TURNS) Keyframes.turnNow() else id)
        val file = if (id == Keyframes.TAKE_TURNS) "${def.prefix}kf_night.jpg" else "${def.prefix}kf_sunset.jpg"
        return try {
            assets.open(file).use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = 4 }) }
        } catch (e: Throwable) { null }
    }

    private fun chip(label: String, onClick: () -> Unit) = TextView(this).apply {
        text = label
        gravity = Gravity.CENTER
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        maxLines = 1
        typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        setOnClickListener { onClick() }
    }

    private fun styleChip(c: TextView, on: Boolean) {
        c.setTextColor(if (on) violet else gold)
        c.background = GradientDrawable().apply {
            setColor(if (on) gold else 0xE62A2254.toInt()); cornerRadius = dp(18).toFloat(); setStroke(dp(1), gold)
        }
    }

    private fun arrow(label: String, onClick: () -> Unit) = text(label, 34f, gold, bold = true).apply {
        gravity = Gravity.CENTER
        setShadowLayer(8f, 0f, 0f, Color.BLACK)
        setOnClickListener { onClick() }
    }

    private fun cycleWind() {
        val p = WeatherRepo.prefs(this)
        val next = (p.getInt("override_wind", 0) + 1) % Env.WIND_CHOICES.size
        p.edit().putInt("override_wind", next).apply()
        refreshStatus()
    }

    override fun onPause() {
        super.onPause()
        preview.pause()
    }

    private fun setWallpaper() {
        val component = ComponentName(this, DragonWallpaperService::class.java)
        try {
            startActivity(Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, component))
        } catch (e: ActivityNotFoundException) {
            try {
                startActivity(Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER))
            } catch (e2: ActivityNotFoundException) {
                status.text = "Your phone didn't open the wallpaper picker. Long-press your home screen, tap Wallpaper, and look for Moonlit Dragon under live wallpapers."
            }
        }
    }

    private fun askLocation() {
        requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION), 7)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (grantResults.any { it == PackageManager.PERMISSION_GRANTED }) updateLocation()
        refreshStatus()
    }

    /** Asks the phone for a fresh position once, saves it, then checks the weather there. */
    @SuppressLint("MissingPermission")
    private fun updateLocation() {
        WeatherRepo.lastKnown(this)?.let { WeatherRepo.saveLocation(this, it) }
        val lm = getSystemService(LOCATION_SERVICE) as LocationManager
        val providers = try { lm.getProviders(true) } catch (e: Exception) { emptyList<String>() }
        val provider = listOf("fused", LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
            .firstOrNull { it in providers }
        val onFix: (Location?) -> Unit = { loc ->
            if (loc != null) WeatherRepo.saveLocation(this, loc)
            WeatherRepo.refreshAsync(this, force = loc != null) { if (!isFinishing) refreshStatus() }
        }
        if (provider == null) { onFix(null); return }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                lm.getCurrentLocation(provider, null, mainExecutor) { onFix(it) }
            } else {
                @Suppress("DEPRECATION")
                lm.requestSingleUpdate(provider, object : LocationListener {
                    override fun onLocationChanged(location: Location) { onFix(location) }
                    @Deprecated("Deprecated in Java")
                    override fun onStatusChanged(p: String?, s: Int, e: Bundle?) {}
                    override fun onProviderEnabled(p: String) {}
                    override fun onProviderDisabled(p: String) {}
                }, Looper.getMainLooper())
            }
        } catch (e: Exception) {
            onFix(null)
        }
    }

    private fun backgroundArt(): android.graphics.drawable.Drawable {
        val bmp = try {
            assets.open("kf_night.jpg").use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = 3 })
            }
        } catch (e: Throwable) {
            null
        }
        if (bmp == null) return ColorDrawable(violet)
        val art = BitmapDrawable(resources, bmp).apply { gravity = Gravity.FILL }
        return LayerDrawable(arrayOf(ColorDrawable(violet), art, ColorDrawable(0xB30B0920.toInt())))
    }

    private fun text(s: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = s
        setTextColor(color)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
        typeface = Typeface.create(Typeface.SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
    }

    private fun button(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        setTextColor(gold)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        background = GradientDrawable().apply {
            setColor(0xE62A2254.toInt()); cornerRadius = dp(24).toFloat(); setStroke(dp(1), gold)
        }
        stateListAnimator = null
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(52)).apply { topMargin = dp(12) }
        setOnClickListener { onClick() }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).roundToInt()
}

/** The live preview in the gallery: draws the chosen scene, swipe left or right to change it. */
class GalleryView(private val activity: SettingsActivity) : View(activity) {
    val scene = Scene(activity.applicationContext).apply { screen = Keyframes.SCREEN_HOME }
    private var last = 0L
    private var running = true
    private var downX = 0f

    fun pause() { running = false }
    fun resume() { running = true; last = 0L; invalidate() }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        if (w > 0 && h > 0) scene.setSize(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        val now = SystemClock.uptimeMillis()
        val dt = if (last == 0L || now - last > 500) 0.033f else (now - last) / 1000f
        last = now
        try { scene.draw(canvas, dt) } catch (e: Throwable) { canvas.drawColor(0xFF0B0920.toInt()) }
        if (running) postInvalidateDelayed(33)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { downX = e.x; parent?.requestDisallowInterceptTouchEvent(true) }
            MotionEvent.ACTION_UP -> {
                val dx = e.x - downX
                if (abs(dx) > width * 0.15f) activity.swipe(if (dx < 0) 1 else -1)
                else scene.onTap(e.x, e.y)
                parent?.requestDisallowInterceptTouchEvent(false)
            }
            MotionEvent.ACTION_CANCEL -> parent?.requestDisallowInterceptTouchEvent(false)
        }
        return true
    }
}
