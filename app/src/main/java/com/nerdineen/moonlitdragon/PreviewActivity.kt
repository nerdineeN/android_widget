package com.nerdineen.moonlitdragon

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.os.Bundle
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager

/**
 * Shows the wallpaper full screen inside the app, using the same drawing code.
 * Handy for a quick look, and used by the automatic screenshots on GitHub,
 * which pass "sky", "time" and "wind" to pick a look.
 */
class PreviewActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val e = intent?.extras
        if (e != null && (e.containsKey("sky") || e.containsKey("time") || e.containsKey("wind"))) {
            WeatherRepo.prefs(this).edit()
                .putInt("override_sky", e.getInt("sky", -1))
                .putInt("override_time", e.getInt("time", 0))
                .putInt("override_wind", e.getInt("wind", 0))
                .commit()
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(SceneView(this))
    }
}

class SceneView(ctx: Context) : View(ctx) {
    private val scene = Scene(ctx.applicationContext)
    private var last = 0L

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        scene.setSize(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        val now = SystemClock.uptimeMillis()
        val dt = if (last == 0L || now - last > 500) 0.033f else (now - last) / 1000f
        last = now
        scene.draw(canvas, dt)
        postInvalidateOnAnimation()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_UP) scene.onTap(event.x, event.y)
        return true
    }
}
