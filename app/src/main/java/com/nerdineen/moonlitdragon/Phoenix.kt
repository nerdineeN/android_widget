package com.nerdineen.moonlitdragon

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * A phoenix made of stars: bright points joined by faint lines, wings that beat,
 * and a trail of sparks. It crosses the night sky now and then and fades by day.
 * Everything here is in painting pixels.
 */
class Phoenix {
    // The body, facing right. Wing points are moved by the wingbeat.
    private val bodyPts = arrayOf(
        floatArrayOf(74f, -9f),    // 0 beak
        floatArrayOf(62f, -12f),   // 1 head
        floatArrayOf(52f, -26f),   // 2 crest
        floatArrayOf(40f, -34f),   // 3 crest tip
        floatArrayOf(56f, -30f),   // 4 crest
        floatArrayOf(46f, -4f),    // 5 neck
        floatArrayOf(30f, 5f),     // 6 chest
        floatArrayOf(10f, 8f),     // 7 body
        floatArrayOf(-12f, 6f),    // 8 hip
        floatArrayOf(-34f, 6f),    // 9 tail root
        floatArrayOf(-70f, -6f),   // 10
        floatArrayOf(-110f, -26f), // 11 upper plume
        floatArrayOf(-74f, 20f),   // 12
        floatArrayOf(-118f, 40f),  // 13 lower plume
        floatArrayOf(-96f, 8f),    // 14
        floatArrayOf(-140f, 4f),   // 15 middle plume
        floatArrayOf(26f, -2f),    // 16 shoulder
    )
    private val wingPts = arrayOf(
        floatArrayOf(8f, -44f), floatArrayOf(-20f, -84f), floatArrayOf(-48f, -104f),
        floatArrayOf(-62f, -88f), floatArrayOf(-68f, -66f), floatArrayOf(-34f, -34f),
    )
    private val bodyLines = intArrayOf(0, 1, 1, 2, 2, 3, 1, 4, 1, 5, 5, 6, 6, 7, 7, 8, 8, 9, 9, 10, 10, 11, 9, 12, 12, 13, 9, 14, 14, 15)
    // Wing lines: indices 100+ are wing points, 16 the shoulder, 8 the hip.
    private val wingLines = intArrayOf(16, 100, 100, 101, 101, 102, 101, 103, 101, 104, 104, 105, 105, 8, 100, 105)
    private val bright = setOf(1, 6, 11, 13, 15)

    private val px = FloatArray(17 + 6)
    private val py = FloatArray(17 + 6)
    private val fx = FloatArray(6)
    private val fy = FloatArray(6)

    private val glow: Bitmap by lazy {
        val b = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(16f, 16f, 16f, intArrayOf(0xFFFFF4E0.toInt(), 0x88FFC870.toInt(), 0x00FF9040), floatArrayOf(0f, 0.35f, 1f), Shader.TileMode.CLAMP)
        }
        Canvas(b).drawCircle(16f, 16f, 16f, p)
        b
    }
    private val glowPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD) }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 1.4f; color = 0xFFC8B4FF.toInt()
    }
    private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
    private val rect = RectF()

    // Sparks left behind: x, y, age, life.
    private val maxSparks = 140
    private val sx = FloatArray(maxSparks); private val sy = FloatArray(maxSparks)
    private val sAge = FloatArray(maxSparks) { 99f }; private val sLife = FloatArray(maxSparks) { 1f }
    private var next = 0
    private var spawnDebt = 0f
    private var lastT = 0f

    /** Seconds between flights and how long one crossing takes. */
    private val cycle = 60f
    private val cross = 16f

    /**
     * Draws the phoenix if it is flying now. [x0]..[x1] is the width of sky to cross,
     * [yTop]..[yLow] the band it flies in; [vis] 0..1 is how dark the sky is.
     */
    fun draw(c: Canvas, t: Float, x0: Float, x1: Float, yTop: Float, yLow: Float, vis: Float, scale: Float, seed: Int) {
        val dt = (t - lastT).coerceIn(0f, 0.2f)
        lastT = t
        stepSparks(dt)
        if (vis < 0.02f) { drawSparks(c, vis); return }
        val n = ((t - 2f) / cycle).toInt()
        val u = ((t - 2f) % cycle + cycle) % cycle / cross
        if (u <= 1f) {
            val ltr = (n + seed) % 2 == 0
            val span = x1 - x0 + 360f * scale
            val x = if (ltr) x0 - 180f * scale + u * span else x1 + 180f * scale - u * span
            val band = yLow - yTop
            val y = yLow - band * (0.25f + 0.5f * u) + sin(u * PI.toFloat() * 2f + n) * band * 0.18f
            // heading follows the path a little
            val dy = -band * 0.5f + cos(u * PI.toFloat() * 2f + n) * band * 0.18f * PI.toFloat() * 2f
            val ang = atan2(dy, span) * (if (ltr) 1f else -1f)
            val fade = (if (u < 0.08f) u / 0.08f else if (u > 0.92f) (1f - u) / 0.08f else 1f) * vis
            // a few strong beats, then a glide
            val beat = t * 5.2f
            val glide = sin(t * 0.7f + n) > 0.55f
            val flap = if (glide) 0.35f + 0.1f * sin(beat) else sin(beat)
            pose(x, y, ang, scale * (if (ltr) 1f else -1f), scale, flap)
            spawn(dt, fade)
            drawSparks(c, vis)
            drawFigure(c, fade, t)
        } else {
            drawSparks(c, vis)
        }
    }

    private fun pose(x: Float, y: Float, ang: Float, sxs: Float, sys: Float, flap: Float) {
        val ca = cos(ang); val sa = sin(ang)
        fun put(i: Int, lx: Float, ly: Float, out: Int) {
            val ax = lx * sxs; val ay = ly * sys
            px[out] = x + ax * ca - ay * sa
            py[out] = y + ax * sa + ay * ca
        }
        for (i in bodyPts.indices) put(i, bodyPts[i][0], bodyPts[i][1], i)
        val shx = bodyPts[16][0]; val shy = bodyPts[16][1]
        for (i in wingPts.indices) {
            val dx = wingPts[i][0] - shx; val dy = wingPts[i][1] - shy
            put(i, shx + dx * (0.85f + 0.15f * flap), shy + dy * flap, 17 + i)
            // the far wing, smaller and a beat behind
            val f2 = flap * 0.85f
            val lx = shx + 8f + dx * 0.8f; val ly = shy - 4f + dy * 0.8f * f2
            val ax = lx * sxs; val ay = ly * sys
            fx[i] = x + ax * ca - ay * sa; fy[i] = y + ax * sa + ay * ca
        }
    }

    private fun idx(i: Int) = if (i >= 100) 17 + (i - 100) else i

    private fun drawFigure(c: Canvas, a: Float, t: Float) {
        // far wing outline first, dim
        linePaint.alpha = (70 * a).toInt()
        val sh = 16
        c.drawLine(px[sh], py[sh], fx[0], fy[0], linePaint)
        c.drawLine(fx[0], fy[0], fx[1], fy[1], linePaint)
        c.drawLine(fx[1], fy[1], fx[2], fy[2], linePaint)
        c.drawLine(fx[1], fy[1], fx[4], fy[4], linePaint)
        c.drawLine(fx[4], fy[4], fx[5], fy[5], linePaint)
        linePaint.alpha = (120 * a).toInt()
        var i = 0
        while (i < bodyLines.size) { c.drawLine(px[bodyLines[i]], py[bodyLines[i]], px[bodyLines[i + 1]], py[bodyLines[i + 1]], linePaint); i += 2 }
        i = 0
        while (i < wingLines.size) {
            val p = idx(wingLines[i]); val q = idx(wingLines[i + 1])
            c.drawLine(px[p], py[p], px[q], py[q], linePaint); i += 2
        }
        for (k in 0 until 6) star(c, fx[k], fy[k], 0.45f * a, 3f, t, k + 40)
        for (k in 0 until 17 + 6) {
            if (k == 16) continue
            star(c, px[k], py[k], a, if (k in bright) 5.5f else 3.8f, t, k)
        }
    }

    private fun star(c: Canvas, x: Float, y: Float, a: Float, r: Float, t: Float, k: Int) {
        val tw = 0.75f + 0.25f * sin(t * (3f + k % 5) + k * 1.7f)
        val g = r * 3.2f * tw
        rect.set(x - g, y - g, x + g, y + g)
        glowPaint.alpha = (255 * a * tw).toInt().coerceIn(0, 255)
        c.drawBitmap(glow, null, rect, glowPaint)
        corePaint.alpha = (255 * a).toInt().coerceIn(0, 255)
        c.drawCircle(x, y, r * 0.38f, corePaint)
    }

    private fun spawn(dt: Float, a: Float) {
        if (a < 0.05f) return
        spawnDebt += dt * 34f
        val tips = intArrayOf(11, 13, 15, 19, 21, 9)
        while (spawnDebt >= 1f) {
            spawnDebt -= 1f
            val k = tips[next % tips.size]
            sx[next] = px[k] + (Math.random().toFloat() - 0.5f) * 6f
            sy[next] = py[k] + (Math.random().toFloat() - 0.5f) * 6f
            sAge[next] = 0f
            sLife[next] = 1.4f + Math.random().toFloat() * 1.6f
            next = (next + 1) % maxSparks
        }
    }

    private fun stepSparks(dt: Float) {
        for (i in 0 until maxSparks) {
            if (sAge[i] > sLife[i]) continue
            sAge[i] += dt
            sy[i] += dt * 9f
            sx[i] += sin(sAge[i] * 4f + i) * dt * 6f
        }
    }

    private fun drawSparks(c: Canvas, vis: Float) {
        for (i in 0 until maxSparks) {
            val life = sLife[i]
            if (sAge[i] > life) continue
            val f = 1f - sAge[i] / life
            val g = 2f + 5f * f
            rect.set(sx[i] - g, sy[i] - g, sx[i] + g, sy[i] + g)
            glowPaint.alpha = (200 * f * vis).toInt().coerceIn(0, 255)
            c.drawBitmap(glow, null, rect, glowPaint)
        }
    }
}
