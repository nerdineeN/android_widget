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
    private lateinit var homeSceneButton: Button
    private lateinit var lockSceneButton: Button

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
        root.addView(text("Your paintings, alive: tonight's real moon, your sky's weather and the light of the day. Pick a scene below.", 15f, 0xFFE8E0FF.toInt()).apply {
            setPadding(0, dp(6), 0, dp(18))
        })

        status = text("", 15f, Color.WHITE).apply {
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = GradientDrawable().apply {
                setColor(0xCC1B1638.toInt()); cornerRadius = dp(14).toFloat(); setStroke(dp(1), 0x66E9C46A)
            }
            setLineSpacing(0f, 1.25f)
        }
        root.addView(status)

        homeSceneButton = button("") { cycleScene("scene_home") }
        lockSceneButton = button("") { cycleScene("scene_lock") }
        root.addView(homeSceneButton)
        root.addView(lockSceneButton)
        root.addView(button("Set as my wallpaper") { setWallpaper() })
        root.addView(button("Watch it here") { startActivity(Intent(this, PreviewActivity::class.java)) })
        locationButton = button("Use my location for weather") { askLocation() }
        root.addView(locationButton)
        root.addView(button("Refresh weather now") {
            status.text = "Checking the sky…"
            WeatherRepo.refreshAsync(this, force = true) { refreshStatus() }
        })

        root.addView(text("Preview the looks", 18f, gold, bold = true).apply { setPadding(0, dp(22), 0, dp(4)) })
        root.addView(text("Tap a button to step through the choices, then look at your home screen. Fast day plays a whole day, sunrise to night, in 2 minutes. Set them all back to Live to follow the real sky.", 13f, 0xFFCFC6EE.toInt()))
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

        root.addView(text("Battery", 18f, gold, bold = true).apply { setPadding(0, dp(22), 0, dp(4)) })
        root.addView(text("Balanced is smooth enough for most eyes and uses far less battery than Smooth. Saver turns on by itself when battery saver is on or you're under 20%.", 13f, 0xFFCFC6EE.toInt()))
        batteryButton = button("") { cycle("battery_mode", BATTERY_CHOICES.size) }
        root.addView(batteryButton)

        root.addView(text("Tip: tap an empty spot on your home screen and the dragon flies there.", 13f, 0xFFCFC6EE.toInt()).apply {
            setPadding(0, dp(20), 0, 0)
        })

        val scroll = ScrollView(this).apply { addView(root) }
        scroll.background = backgroundArt()
        setContentView(scroll)
        window.statusBarColor = Color.TRANSPARENT
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
    }

    override fun onResume() {
        super.onResume()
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
        val old = prefs.getInt("scene", 0)
        homeSceneButton.text = "Home screen: " + (SCENE_NAMES[prefs.getInt("scene_home", old)] ?: SCENE_NAMES[0])
        lockSceneButton.text = "Lock screen: " + (SCENE_NAMES[prefs.getInt("scene_lock", old)] ?: SCENE_NAMES[0])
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

    private fun cycleScene(key: String) {
        val p = WeatherRepo.prefs(this)
        val cur = p.getInt(key, p.getInt("scene", 0))
        val i = SCENE_ORDER.indexOf(cur)
        p.edit().putInt(key, SCENE_ORDER[(i + 1) % SCENE_ORDER.size]).apply()
        refreshStatus()
    }

    private fun cycleWind() {
        val p = WeatherRepo.prefs(this)
        val next = (p.getInt("override_wind", 0) + 1) % Env.WIND_CHOICES.size
        p.edit().putInt("override_wind", next).apply()
        refreshStatus()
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
