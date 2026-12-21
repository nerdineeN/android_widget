package com.nerdineen.moonlitdragon

import android.app.WallpaperManager
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Canvas
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder

/**
 * The live wallpaper. It only draws while you can see it (about 30 frames a
 * second, or 15 in battery saver) and checks the weather at most every 30 minutes.
 */
class DragonWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = DragonEngine()

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_RUNNING_LOW) Scene.Cache.trim()
    }

    inner class DragonEngine : Engine(), SharedPreferences.OnSharedPreferenceChangeListener {
        private val handler = Handler(Looper.getMainLooper())
        private var scene: Scene? = null
        private var visible = false
        private var hasSurface = false
        private var lastFrame = 0L
        private val frame = Runnable { drawFrame() }
        private val power by lazy { getSystemService(Context.POWER_SERVICE) as PowerManager }

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            setTouchEventsEnabled(false)
            makeScene()
            WeatherRepo.prefs(applicationContext).registerOnSharedPreferenceChangeListener(this)
            try {
                registerReceiver(lockReceiver, android.content.IntentFilter().apply {
                    addAction(android.content.Intent.ACTION_USER_PRESENT)
                    addAction(android.content.Intent.ACTION_SCREEN_OFF)
                    addAction(android.content.Intent.ACTION_SCREEN_ON)
                })
            } catch (e: Throwable) { }
        }

        /** Locking and unlocking: when the same wallpaper is on both screens, swap scenes. */
        private val lockReceiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: android.content.Intent?) {
                safely { scene?.updateEnvironment() }
            }
        }

        /** Home screen, lock screen, or both, as Android tells us (Android 14 and later). */
        private fun whichScreen(): Int {
            if (isPreview || android.os.Build.VERSION.SDK_INT < 34) return Keyframes.SCREEN_BOTH
            val f = try { wallpaperFlags } catch (e: Throwable) { return Keyframes.SCREEN_BOTH }
            val home = f and WallpaperManager.FLAG_SYSTEM != 0
            val lock = f and WallpaperManager.FLAG_LOCK != 0
            return when {
                home && !lock -> Keyframes.SCREEN_HOME
                lock && !home -> Keyframes.SCREEN_LOCK
                else -> Keyframes.SCREEN_BOTH
            }
        }

        override fun onWallpaperFlagsChanged(which: Int) {
            super.onWallpaperFlagsChanged(which)
            safely { scene?.screen = whichScreen(); scene?.updateEnvironment() }
        }

        override fun onDestroy() {
            handler.removeCallbacks(frame)
            WeatherRepo.prefs(applicationContext).unregisterOnSharedPreferenceChangeListener(this)
            try { unregisterReceiver(lockReceiver) } catch (e: Throwable) { }
            scene = null
            super.onDestroy()
        }

        private fun makeScene() {
            if (scene != null) return
            try {
                val s = Scene(applicationContext)
                s.screen = whichScreen()
                s.updateEnvironment()
                s.onMinute = { maybeRefreshWeather() }
                if (width > 0) s.setSize(width, height)
                scene = s
            } catch (e: Throwable) {
                // Leave scene empty: a plain night sky is drawn instead, and we try again later.
                Scene.Cache.trim()
                scene = null
            }
        }

        private var width = 0
        private var height = 0

        override fun onSharedPreferenceChanged(prefs: SharedPreferences?, key: String?) {
            safely { scene?.updateEnvironment() }
        }

        /** Runs [block], and if anything goes wrong drops the scene instead of crashing the wallpaper. */
        private inline fun safely(block: () -> Unit) {
            try {
                block()
            } catch (e: Throwable) {
                scene = null
                Scene.Cache.trim()
            }
        }

        override fun onVisibilityChanged(isVisible: Boolean) {
            visible = isVisible
            if (isVisible) {
                makeScene()
                safely { scene?.screen = whichScreen(); scene?.onShown(); scene?.updateEnvironment() }
                maybeRefreshWeather()
                schedule(0)
            } else {
                handler.removeCallbacks(frame)
            }
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            hasSurface = true
            this.width = width
            this.height = height
            safely { scene?.setSize(width, height) }
            schedule(0)
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            hasSurface = false
            handler.removeCallbacks(frame)
            super.onSurfaceDestroyed(holder)
        }

        override fun onCommand(
            action: String?, x: Int, y: Int, z: Int, extras: Bundle?, resultRequested: Boolean,
        ): Bundle? {
            // Tapping an empty spot on the home screen calls the dragon over.
            if (action == WallpaperManager.COMMAND_TAP) safely { scene?.onTap(x.toFloat(), y.toFloat()) }
            return null
        }

        private var lowBattery = false

        /** How long each frame waits: smoother costs more battery. */
        private fun frameMs(): Long {
            if (power.isPowerSaveMode || lowBattery) return 100L          // 10 fps
            return when (WeatherRepo.prefs(applicationContext).getInt("battery_mode", 0)) {
                1 -> 33L      // Smooth, 30 fps
                2 -> 100L     // Saver, 10 fps
                else -> 50L   // Balanced, 20 fps
            }
        }

        private fun checkBattery() {
            try {
                val bm = getSystemService(Context.BATTERY_SERVICE) as android.os.BatteryManager
                val level = bm.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY)
                lowBattery = level in 1..20 && !bm.isCharging
            } catch (e: Throwable) { lowBattery = false }
        }

        private fun maybeRefreshWeather() {
            checkBattery()
            if (WeatherRepo.isStale(applicationContext)) {
                WeatherRepo.refreshAsync(applicationContext, force = false) { safely { scene?.updateEnvironment() } }
            }
        }

        private var retryAt = 0L
        private val fallbackPaint = android.graphics.Paint()

        private fun fallback(c: Canvas) {
            val h = c.height.toFloat().coerceAtLeast(1f)
            fallbackPaint.shader = android.graphics.LinearGradient(
                0f, 0f, 0f, h, 0xFF0B0A24.toInt(), 0xFF3A2A6B.toInt(), android.graphics.Shader.TileMode.CLAMP,
            )
            c.drawRect(0f, 0f, c.width.toFloat(), h, fallbackPaint)
        }

        private fun schedule(delayMs: Long) {
            handler.removeCallbacks(frame)
            if (visible && hasSurface) handler.postDelayed(frame, delayMs)
        }

        private fun drawFrame() {
            val start = SystemClock.elapsedRealtime()
            val dt = if (lastFrame == 0L || start - lastFrame > 500) 0.033f else (start - lastFrame) / 1000f
            lastFrame = start

            val holder = surfaceHolder
            var c: Canvas? = null
            try {
                c = try {
                    holder.lockHardwareCanvas()
                } catch (e: Exception) {
                    holder.lockCanvas()
                }
                if (c != null) {
                    val s = scene
                    if (s != null) {
                        try {
                            s.draw(c, dt)
                        } catch (e: Throwable) {
                            // Something went wrong: show a calm night sky now and rebuild soon.
                            scene = null
                            Scene.Cache.trim()
                            fallback(c)
                            retryAt = start + 3000L
                        }
                    } else {
                        fallback(c)
                        if (start > retryAt) { retryAt = start + 10_000L; makeScene() }
                    }
                }
            } catch (e: Throwable) {
                // Skip this frame; the next one will try again.
            } finally {
                if (c != null) {
                    try { holder.unlockCanvasAndPost(c) } catch (e: Exception) { }
                }
            }

            val target = frameMs()
            val spent = SystemClock.elapsedRealtime() - start
            schedule((target - spent).coerceAtLeast(4L))
        }
    }
}
