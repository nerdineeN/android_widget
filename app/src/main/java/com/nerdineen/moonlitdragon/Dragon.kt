package com.nerdineen.moonlitdragon

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin
import kotlin.random.Random

/**
 * The little dragon. Its picture is bent every frame with a mesh, so the wings
 * beat, the tail ripples and the head bobs, while it steers smoothly around.
 * All positions are in the castle picture's own pixels.
 */
class Dragon(private val wingBmp: Bitmap, private val bodyBmp: Bitmap) {
    private val bmp = bodyBmp
    private val sw = bmp.width.toFloat()
    private val sh = bmp.height.toFloat()
    private val base = FloatArray((MW + 1) * (MH + 1) * 2)
    private val verts = FloatArray(base.size)
    private val wingVerts = FloatArray(base.size)
    private val matrix = Matrix()
    private val tmp = FloatArray(2)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val rnd = Random(42)

    var size = 0.38f
    /** Wind speed in km/h; strong wind nudges the dragon along. */
    var wind = 0f
    var x = 300f
    var y = 380f
    private var vx = 90f
    private var vy = 0f
    private var tx = 700f
    private var ty = 300f
    private var facing = 1f
    private var flip = 1f
    private var bank = 0f
    private var flapPhase = 0f
    private var flapAmp = 1f
    private var retarget = 6f
    private var boost = 0f
    private var glide = 0f
    private var firstUpdate = true

    // Gold sparkles trailing from the tail.
    private val sparks = Array(90) { Spark() }
    private var sparkDebt = 0f

    private class Spark {
        var x = 0f; var y = 0f; var vx = 0f; var vy = 0f
        var life = 0f; var max = 1f; var size = 2f
    }

    init {
        var i = 0
        for (gy in 0..MH) for (gx in 0..MW) {
            base[i++] = gx * sw / MW
            base[i++] = gy * sh / MH
        }
    }

    /** Puts the dragon exactly here (used to script a path for the cover screen videos). */
    fun pin(px: Float, py: Float, pvx: Float, pvy: Float) {
        x = px; y = py; vx = pvx; vy = pvy
        tx = px + pvx; ty = py + pvy
        retarget = 99f
        buildMatrix()
    }

    fun callTo(px: Float, py: Float) {
        tx = px; ty = py
        boost = 2.5f
        retarget = 7f
        repeat(18) { emit(burst = true) }
    }

    fun update(dt: Float, t: Float, b: RectF) {
        if (firstUpdate) {
            firstUpdate = false
            x = b.left + b.width() * 0.3f
            y = 420f
            pickTarget(b)
        }
        retarget -= dt
        boost = (boost - dt).coerceAtLeast(0f)
        glide -= dt

        val dx = tx - x
        val dy = ty - y
        val dist = hypot(dx, dy)
        if (dist < 60f || retarget <= 0f) pickTarget(b)

        val speed = BASE_SPEED * (if (boost > 0f) 1.9f else 1f)
        val dvx = if (dist > 1f) dx / dist * speed else 0f
        val dvy = if (dist > 1f) dy / dist * speed * 0.8f else 0f
        val k = min(1f, dt * (if (boost > 0f) 2.2f else 1.1f))
        vx += (dvx - vx) * k
        vy += (dvy - vy) * k
        x += (vx + wind * 0.5f) * dt
        y += vy * dt
        // Keep it on screen even if the screen size changes.
        x = x.coerceIn(b.left - 60f, b.right + 60f)
        y = y.coerceIn(b.top + 40f, b.bottom - 120f)

        if (vx > 14f) facing = 1f else if (vx < -14f) facing = -1f
        val step = dt * 3.2f
        flip = if (abs(facing - flip) <= step) facing else flip + sign(facing - flip) * step

        val targetBank = (atan2(vy, abs(vx)) * 180f / PI.toFloat()).coerceIn(-26f, 26f) * facing
        bank += (targetBank - bank) * min(1f, dt * 3f)

        // Wings: beat faster when climbing or hurrying, glide when diving.
        if (glide < -6f && rnd.nextFloat() < dt * 0.15f) glide = 1.5f + rnd.nextFloat() * 1.5f
        val gliding = (vy > 45f || glide > 0f) && boost <= 0f
        val freq = when {
            boost > 0f -> 2.9f
            vy < -30f -> 2.3f
            else -> 1.6f
        }
        flapAmp += ((if (gliding) 0.12f else 1f) - flapAmp) * min(1f, dt * 2.5f)
        flapPhase += dt * 2f * PI.toFloat() * freq * (if (gliding) 0.5f else 1f)
        if (flapPhase > 2f * PI.toFloat()) flapPhase -= 2f * PI.toFloat()

        bend(t)
        buildMatrix()

        sparkDebt += dt * (if (boost > 0f) 45f else 16f)
        while (sparkDebt >= 1f) { emit(false); sparkDebt -= 1f }
        for (s in sparks) if (s.life > 0f) {
            s.life -= dt
            s.x += s.vx * dt; s.y += s.vy * dt
            s.vy += 12f * dt
        }
    }

    private fun pickTarget(b: RectF) {
        for (attempt in 0 until 8) {
            val nx = b.left + 90f + rnd.nextFloat() * (b.width() - 180f)
            val ny = if (rnd.nextFloat() < 0.65f) 130f + rnd.nextFloat() * 520f
            else 650f + rnd.nextFloat() * (min(b.bottom - 260f, 1400f) - 650f).coerceAtLeast(10f)
            tx = nx; ty = ny
            if (hypot(nx - x, ny - y) > 260f) break
        }
        retarget = 6f + rnd.nextFloat() * 5f
    }

    /**
     * The wing and the body are separate pictures, each bent with its own mesh, so a wing
     * beat never pulls on the tail, and the tail's ripple never wobbles the wing.
     */
    private fun bend(t: Float) {
        val s = 1f - flapAmp * (0.5f - 0.5f * cos(flapPhase)) * 0.85f
        val rise = (1f - s) * 6f
        val nod = sin(t * 2.1f) * 3f
        var i = 0
        while (i < base.size) {
            val bx = base[i]
            val by = base[i + 1]

            // Wing: folds down towards the shoulder line and lifts back up; the far tip
            // lags a little behind the rest, which reads as a softer, curving stroke.
            var wy = by
            var wxp = bx
            val wx = smooth(470f, 405f, bx)
            if (by < SHOULDER_Y && wx > 0f) {
                val up = SHOULDER_Y - by
                val tip = ((405f - bx) / 360f).coerceIn(0f, 1f)
                val lag = 1f - flapAmp * (0.5f - 0.5f * cos(flapPhase - tip * 0.6f)) * 0.85f
                val sl = s + (lag - s) * tip
                wy = SHOULDER_Y - up * sl
                wy = by + (wy - by) * wx
                wxp = bx + (1f - sl) * (up / SHOULDER_Y) * 22f * wx
            }
            wingVerts[i] = wxp
            wingVerts[i + 1] = wy - rise

            // Body: the tail ripples like a ribbon, the head nods.
            var nx = bx
            var ny = by
            val tw = ((300f - bx) / 300f).coerceIn(0f, 1f)
            if (tw > 0f) {
                ny += sin(t * 3.2f - bx * 0.025f) * 10f * tw * tw
                nx += cos(t * 3.2f - by * 0.03f) * 3f * tw
            }
            // On each down-beat the tail swings down a little, pivoting near the hips,
            // and the tip follows a moment later, like a counterweight.
            val tb = ((380f - bx) / 380f).coerceIn(0f, 1f)
            if (tb > 0f) {
                val beat = flapAmp * (0.5f - 0.5f * cos(flapPhase - tb * 0.9f))
                ny += beat * 34f * tb * tb
                nx += beat * 6f * tb
            }
            if (bx > 470f) ny += nod * ((bx - 470f) / 130f)
            verts[i] = nx
            verts[i + 1] = ny - rise
            i += 2
        }
    }

    private fun buildMatrix() {
        matrix.reset()
        matrix.preTranslate(x, y)
        matrix.preRotate(bank)
        matrix.preScale(flip * size, size)
        matrix.preTranslate(-PIVOT_X, -PIVOT_Y)
    }

    private fun emit(burst: Boolean) {
        val s = sparks.firstOrNull { it.life <= 0f } ?: return
        tmp[0] = 40f + rnd.nextFloat() * 120f
        tmp[1] = 300f + rnd.nextFloat() * 70f
        if (burst) { tmp[0] = 200f + rnd.nextFloat() * 300f; tmp[1] = 100f + rnd.nextFloat() * 200f }
        matrix.mapPoints(tmp)
        s.x = tmp[0]; s.y = tmp[1]
        val spread = if (burst) 70f else 14f
        s.vx = (rnd.nextFloat() - 0.5f) * spread
        s.vy = (rnd.nextFloat() - 0.5f) * spread
        s.max = 0.8f + rnd.nextFloat() * 0.9f
        s.life = s.max
        s.size = 1.5f + rnd.nextFloat() * 2.5f
    }

    fun drawSparks(c: Canvas, p: Paint, strength: Float) {
        for (s in sparks) if (s.life > 0f) {
            val a = (s.life / s.max)
            p.alpha = (255 * a * strength).toInt().coerceIn(0, 255)
            val r = s.size * (0.5f + a)
            c.drawLine(s.x - r, s.y, s.x + r, s.y, p)
            c.drawLine(s.x, s.y - r, s.x, s.y + r, p)
        }
    }

    fun draw(c: Canvas) {
        c.save()
        c.concat(matrix)
        c.drawBitmapMesh(wingBmp, MW, MH, wingVerts, 0, null, 0, paint)
        c.drawBitmapMesh(bodyBmp, MW, MH, verts, 0, null, 0, paint)
        c.restore()
    }

    private fun smooth(e0: Float, e1: Float, v: Float): Float {
        val t = ((v - e0) / (e1 - e0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    companion object {
        private const val MW = 24
        private const val MH = 14
        private const val SHOULDER_Y = 222f
        private const val PIVOT_X = 330f
        private const val PIVOT_Y = 230f
        private const val BASE_SPEED = 120f
    }
}
