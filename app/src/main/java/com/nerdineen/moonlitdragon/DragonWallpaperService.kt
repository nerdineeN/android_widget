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
            val s = Scene(applicationContext)
            s.onMinute = { maybeRefreshWeather() }
            scene = s
            WeatherRepo.prefs(applicationContext).registerOnSharedPreferenceChangeListener(this)
        }

        override fun onDestroy() {
            handler.removeCallbacks(frame)
            WeatherRepo.prefs(applicationContext).unregisterOnSharedPreferenceChangeListener(this)
            scene = null
            super.onDestroy()
        }

        override fun onSharedPreferenceChanged(prefs: SharedPreferences?, key: String?) {
            scene?.updateEnvironment()
        }

        override fun onVisibilityChanged(isVisible: Boolean) {
            visible = isVisible
            if (isVisible) {
                scene?.updateEnvironment()
                maybeRefreshWeather()
                schedule(0)
            } else {
                handler.removeCallbacks(frame)
            }
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            hasSurface = true
            scene?.setSize(width, height)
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
            if (action == WallpaperManager.COMMAND_TAP) scene?.onTap(x.toFloat(), y.toFloat())
            return null
        }

        private fun maybeRefreshWeather() {
            if (WeatherRepo.isStale(applicationContext)) {
                WeatherRepo.refreshAsync(applicationContext, force = false) { scene?.updateEnvironment() }
            }
        }

        private fun schedule(delayMs: Long) {
            handler.removeCallbacks(frame)
            if (visible && hasSurface) handler.postDelayed(frame, delayMs)
        }

        private fun drawFrame() {
            val s = scene ?: return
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
                if (c != null) s.draw(c, dt)
            } catch (e: Exception) {
                // Skip this frame; the next one will try again.
            } finally {
                if (c != null) {
                    try { holder.unlockCanvasAndPost(c) } catch (e: Exception) { }
                }
            }

            val target = if (power.isPowerSaveMode) 66L else 33L
            val spent = SystemClock.elapsedRealtime() - start
            schedule((target - spent).coerceAtLeast(4L))
        }
    }
}
