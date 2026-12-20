package com.nerdineen.moonlitdragon

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import java.io.File
import java.io.FileOutputStream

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
                .putInt("override_temp", e.getInt("temp", 0))
                .putInt("override_season", e.getInt("season", 0))
                .commit()
        }
        if (e != null && e.containsKey("scene")) WeatherRepo.prefs(this).edit().putInt("scene_home", e.getInt("scene", 0)).commit()
        val frames = e?.getInt("frames", 0) ?: 0
        if (frames > 0) {
            renderFrames(e!!.getString("name") ?: "loop", frames, e.getInt("fw", 948), e.getInt("fh", 1048), e.getFloat("align", 0.5f))
            setContentView(View(this))
            return
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val sv = SceneView(this)
        if (e != null && e.containsKey("show")) sv.scene.forceScene = e.getInt("show")
        if (e != null && e.containsKey("showTime")) sv.scene.previewTime = e.getInt("showTime")
        setContentView(sv)
    }

    /**
     * Draws the scene off screen at a steady 30 frames a second and saves each frame,
     * so a smooth looping video can be made even on a slow emulator.
     */
    private fun renderFrames(name: String, frames: Int, fw: Int, fh: Int, align: Float) {
        Thread {
            val dir = File(filesDir, "frames/$name").apply { deleteRecursively(); mkdirs() }
            val scene = Scene(applicationContext)
            scene.alignY = align
            scene.setSize(fw, fh)
            val bmp = Bitmap.createBitmap(fw, fh, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            repeat(90) { scene.draw(c, 1f / 30f) }   // let everything settle first
            val loopLen = frames - 30   // the last second is blended into the first
            for (i in 0 until frames) {
                // Off screen at the start and end, so the loop has no jump.
                scene.dragonPath = (i - 10f) / (loopLen - 20f)
                scene.draw(c, 1f / 30f)
                FileOutputStream(File(dir, "f%04d.jpg".format(i))).use { bmp.compress(Bitmap.CompressFormat.JPEG, 94, it) }
            }
            File(dir, "done").writeText("ok")
        }.start()
    }
}

class SceneView(ctx: Context) : View(ctx) {
    val scene = Scene(ctx.applicationContext)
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
