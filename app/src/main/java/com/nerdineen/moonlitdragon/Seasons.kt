package com.nerdineen.moonlitdragon

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * The season and the temperature: autumn leaves, spring butterflies, frost creeping in
 * from the edges when it is cold, and a golden heat haze with rising motes when it is hot.
 * Leaves and motes move in world units; butterflies in the painting's own pixels.
 */
class SeasonFx {
    private val rnd = Random(23)

    // ---- autumn leaves ----
    private class Leaf(
        var x: Float, var y: Float, var phase: Float, val rock: Float, val swing: Float,
        val fall: Float, val size: Float, val color: Int, var spin: Float,
    )
    private val leaves = ArrayList<Leaf>()
    private val leafColors = intArrayOf(0xFFE0A030.toInt(), 0xFFD9822B.toInt(), 0xFFB8562A.toInt(), 0xFFEBC25A.toInt(), 0xFFA0662E.toInt())
    private val leafPath = Path().apply {
        // A pointed leaf, 2 units long, centred on 0,0, with a little stem.
        moveTo(-1f, 0f)
        quadTo(-0.2f, -0.75f, 1f, 0f)
        quadTo(-0.2f, 0.75f, -1f, 0f)
        close()
    }
    private val leafPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val veinPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 0.12f; color = 0x66402010 }

    // ---- butterflies (painting pixels) ----
    private class Butterfly(var x: Float, var y: Float, var tx: Float, var ty: Float, var vx: Float, var vy: Float,
                            val color: Int, val flapSpeed: Float, var timer: Float)
    private val butterflies = ArrayList<Butterfly>()
    private val wingPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF3A2A40.toInt() }

    // ---- heat ----
    private class Mote(var x: Float, var y: Float, val vy: Float, val phase: Float, val size: Float)
    private val motes = ArrayList<Mote>()
    private val motePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFD98A.toInt() }
    private val hazePaint = Paint()

    // ---- frost ----
    private var frost: Bitmap? = null
    private val frostPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private class Glint(val u: Float, val v: Float, val speed: Float, val phase: Float, val size: Float)
    private val glints = ArrayList<Glint>()
    private val glintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; strokeWidth = 1.4f }

    private val rect = RectF()

    /** Where the butterflies like to land in this painting, x/y pairs. */
    var flowers = Keyframes.CASTLE.flowers

    /** Builds the frost picture for a screen of this size (drawn at a third of the size). */
    fun setSize(w: Int, h: Int) {
        val fw = max(64, w / 3); val fh = max(64, h / 3)
        frost?.recycle()
        frost = try { makeFrost(fw, fh) } catch (e: Throwable) { null }
        glints.clear()
        val r = Random(5)
        while (glints.size < 18) {
            val u = r.nextFloat(); val v = r.nextFloat()
            val edge = min(min(u, 1f - u) * fw / fh.toFloat(), min(v, 1f - v))
            if (edge > 0.09f) continue
            glints.add(Glint(u, v, 0.8f + r.nextFloat() * 1.6f, r.nextFloat() * 6.28f, 3f + r.nextFloat() * 4f))
        }
    }

    fun step(dt: Float, t: Float, env: Env, vis: RectF) {
        val calmSky = !env.rainy && env.sky != Sky.SNOW
        // Autumn leaves: a steady few, more when windy; a handful blow about in any strong wind.
        val wantLeaves = when {
            !calmSky -> 0
            env.season == Env.AUTUMN -> (14 + env.windKmh / 3f).toInt().coerceAtMost(32)
            env.season != Env.WINTER && env.windKmh > 40f -> 4
            else -> 0
        }
        while (leaves.size < wantLeaves) leaves.add(newLeaf(vis, fromTop = leaves.isNotEmpty() || true, anywhere = leaves.isEmpty()))
        while (leaves.size > wantLeaves) leaves.removeAt(leaves.size - 1)
        for (l in leaves) {
            l.phase += dt * l.rock
            // A falling leaf rocks side to side like a pendulum and slows at each end of the swing.
            l.x += (env.windKmh * 1.6f + cos(l.phase) * l.swing) * dt
            l.y += l.fall * (0.45f + 0.55f * abs(sin(l.phase))) * dt
            l.spin = sin(l.phase) * 40f
            if (l.y > vis.bottom + 20f || l.x > vis.right + 40f || l.x < vis.left - 80f) {
                val n = newLeaf(vis, fromTop = true, anywhere = false)
                l.x = n.x; l.y = n.y
            }
        }

        // Heat motes rising from the warm ground.
        val wantMotes = if (env.hot > 0.15f && calmSky) (8 + env.hot * 26f).toInt() else 0
        while (motes.size < wantMotes) motes.add(Mote(vis.left + rnd.nextFloat() * vis.width(), 700f + rnd.nextFloat() * 900f,
            12f + rnd.nextFloat() * 22f, rnd.nextFloat() * 6.28f, 1.2f + rnd.nextFloat() * 1.8f))
        while (motes.size > wantMotes) motes.removeAt(motes.size - 1)
        for (m in motes) {
            m.y -= m.vy * dt
            m.x += (sin(t * 0.7f + m.phase) * 10f + env.windKmh * 0.6f) * dt
            if (m.y < 500f || m.x > vis.right + 10f) { m.y = 1400f + rnd.nextFloat() * 250f; m.x = vis.left + rnd.nextFloat() * vis.width() }
        }

        // Butterflies on spring and summer days, near the flowers on the left.
        val wantFlies = if ((env.season == Env.SPRING || env.season == Env.SUMMER) && env.dayness > 0.45f && calmSky && env.windKmh < 45f) 3 else 0
        while (butterflies.size < wantFlies) {
            val c = intArrayOf(0xFFE8D8FF.toInt(), 0xFFFFE08A.toInt(), 0xFFC9A8F5.toInt())[butterflies.size % 3]
            val b = Butterfly(60f + rnd.nextFloat() * 300f, 1000f + rnd.nextFloat() * 500f, 0f, 0f, 0f, 0f, c, 14f + rnd.nextFloat() * 6f, 0f)
            pickFlower(b); butterflies.add(b)
        }
        while (butterflies.size > wantFlies) butterflies.removeAt(butterflies.size - 1)
        for (b in butterflies) {
            b.timer -= dt
            val dx = b.tx - b.x; val dy = b.ty - b.y
            if (b.timer <= 0f || hypot(dx, dy) < 12f) pickFlower(b)
            val d = max(1f, hypot(dx, dy))
            // Wobbly, fluttering flight towards the next flower.
            b.vx += (dx / d * 70f - b.vx) * min(1f, dt * 1.5f) + sin(t * 5.3f + b.flapSpeed) * 40f * dt
            b.vy += (dy / d * 55f - b.vy) * min(1f, dt * 1.5f) + cos(t * 4.1f + b.flapSpeed) * 60f * dt
            b.x += b.vx * dt; b.y += b.vy * dt
        }
    }

    private fun pickFlower(b: Butterfly) {
        // Wisteria and flowers along the left side and the bridge, in painting pixels.
        val spots = flowers
        val i = rnd.nextInt(spots.size / 2) * 2
        b.tx = spots[i] + (rnd.nextFloat() - 0.5f) * 60f
        b.ty = spots[i + 1] + (rnd.nextFloat() - 0.5f) * 60f
        b.timer = 2.5f + rnd.nextFloat() * 4f
    }

    private fun newLeaf(vis: RectF, fromTop: Boolean, anywhere: Boolean): Leaf {
        val x = vis.left - 40f + rnd.nextFloat() * (vis.width() * 0.9f)
        val y = if (anywhere) rnd.nextFloat() * vis.height() else vis.top - 20f - rnd.nextFloat() * 200f
        return Leaf(x, y, rnd.nextFloat() * 6.28f, 1.6f + rnd.nextFloat() * 1.6f, 25f + rnd.nextFloat() * 45f,
            45f + rnd.nextFloat() * 45f, 11f + rnd.nextFloat() * 7f, leafColors[rnd.nextInt(leafColors.size)], 0f)
    }

    /** The heat haze on the horizon, drawn in world units over the painting. */
    fun drawHaze(c: Canvas, env: Env, vis: RectF) {
        val h = env.hot * (0.35f + 0.65f * env.dayness)
        if (h < 0.02f) return
        hazePaint.shader = LinearGradient(0f, 560f, 0f, 1150f, intArrayOf(0x00FF9A40, 0x70FF9A40, 0x40FFB870, 0x00FFB870),
            floatArrayOf(0f, 0.35f, 0.7f, 1f), Shader.TileMode.CLAMP)
        hazePaint.alpha = (255 * h).toInt()
        c.drawRect(vis.left, 560f, vis.right, 1150f, hazePaint)
    }

    /** Leaves, motes and butterflies. [toPainting] maps painting pixels into world units. */
    fun drawFront(c: Canvas, t: Float, env: Env, toPainting: Matrix) {
        for (m in motes) {
            val a = (0.5f + 0.5f * sin(t * 2.2f + m.phase)) * env.hot
            motePaint.alpha = (200 * a).toInt()
            c.drawCircle(m.x, m.y, m.size, motePaint)
        }
        for (l in leaves) {
            c.save()
            c.translate(l.x, l.y)
            c.rotate(l.spin + l.phase * 20f)
            c.scale(l.size, l.size * (0.35f + 0.65f * abs(cos(l.phase * 0.7f))))
            leafPaint.color = l.color
            c.drawPath(leafPath, leafPaint)
            c.drawLine(-1f, 0f, 0.9f, 0f, veinPaint)
            c.restore()
        }
        if (butterflies.isNotEmpty()) {
            c.save()
            c.concat(toPainting)
            for (b in butterflies) {
                val flap = abs(sin(t * b.flapSpeed + b.flapSpeed))
                val dir = if (b.vx >= 0f) 1f else -1f
                c.save()
                c.translate(b.x, b.y)
                c.scale(dir * 2.2f, 2.2f)
                wingPaint.color = b.color
                val w = 7f * (0.25f + 0.75f * flap)
                rect.set(-w, -9f, 0f, 0f); c.drawOval(rect, wingPaint)
                rect.set(-w * 0.8f, -1f, 0f, 6f); c.drawOval(rect, wingPaint)
                wingPaint.alpha = 200
                rect.set(0f, -9f, w * 0.9f, 0f); c.drawOval(rect, wingPaint)
                rect.set(0f, -1f, w * 0.7f, 5f); c.drawOval(rect, wingPaint)
                rect.set(-1f, -6f, 1f, 5f); c.drawOval(rect, bodyPaint)
                c.restore()
            }
            c.restore()
        }
    }

    /** Frost creeping in from the screen's edges, over everything. */
    fun drawFrost(c: Canvas, t: Float, env: Env, vis: RectF) {
        val f = env.cold
        if (f < 0.03f) return
        frost?.let {
            frostPaint.alpha = (255 * (0.2f + 0.8f * f)).toInt().coerceIn(0, 255)
            // Grow in from the edges as it gets colder: scale the picture so less or more shows.
            val grow = 1.18f - 0.18f * f
            val cx = vis.centerX(); val cy = vis.centerY()
            rect.set(cx - vis.width() / 2f * grow, cy - vis.height() / 2f * grow, cx + vis.width() / 2f * grow, cy + vis.height() / 2f * grow)
            c.drawBitmap(it, null, rect, frostPaint)
        }
        for (g in glints) {
            val tw = sin(t * g.speed + g.phase)
            if (tw < 0.6f) continue
            val a = ((tw - 0.6f) / 0.4f) * f
            glintPaint.alpha = (255 * a).toInt()
            val x = vis.left + g.u * vis.width(); val y = vis.top + g.v * vis.height()
            val r = g.size * (0.6f + 0.4f * a)
            c.drawLine(x - r, y, x + r, y, glintPaint)
            c.drawLine(x, y - r, x, y + r, glintPaint)
        }
    }

    private fun makeFrost(w: Int, h: Int): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val r = Random(11)
        // A soft icy rim.
        val rim = Paint(Paint.ANTI_ALIAS_FLAG)
        val edge = min(w, h) * 0.13f
        fun band(x0: Float, y0: Float, x1: Float, y1: Float, gx0: Float, gy0: Float, gx1: Float, gy1: Float) {
            rim.shader = LinearGradient(gx0, gy0, gx1, gy1, 0x40E6F2FF, 0x00E6F2FF, Shader.TileMode.CLAMP)
            c.drawRect(x0, y0, x1, y1, rim)
        }
        band(0f, 0f, w.toFloat(), edge, 0f, 0f, 0f, edge)
        band(0f, h - edge, w.toFloat(), h.toFloat(), 0f, h.toFloat(), 0f, h - edge)
        band(0f, 0f, edge, h.toFloat(), 0f, 0f, edge, 0f)
        band(w - edge, 0f, w.toFloat(), h.toFloat(), w.toFloat(), 0f, w - edge, 0f)
        for ((cx, cy) in listOf(0f to 0f, w.toFloat() to 0f, 0f to h.toFloat(), w.toFloat() to h.toFloat())) {
            rim.shader = RadialGradient(cx, cy, edge * 1.8f, 0x80EEF6FF.toInt(), 0x00EEF6FF, Shader.TileMode.CLAMP)
            c.drawCircle(cx, cy, edge * 1.8f, rim)
        }
        // Branching ice crystals growing inward from the edges.
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF2F8FF.toInt(); style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
        fun branch(x: Float, y: Float, ang: Float, len: Float, depth: Int) {
            if (depth == 0 || len < 2f) return
            val x2 = x + cos(ang) * len; val y2 = y + sin(ang) * len
            p.strokeWidth = 0.35f + depth * 0.25f
            p.alpha = 40 + depth * 25
            c.drawLine(x, y, x2, y2, p)
            val n = 2 + r.nextInt(2)
            for (i in 0 until n) {
                val f = 0.3f + r.nextFloat() * 0.6f
                val bx = x + (x2 - x) * f; val by = y + (y2 - y) * f
                val side = if (i % 2 == 0) 1f else -1f
                branch(bx, by, ang + side * (0.6f + r.nextFloat() * 0.5f), len * (0.35f + r.nextFloat() * 0.25f), depth - 1)
            }
            branch(x2, y2, ang + (r.nextFloat() - 0.5f) * 0.5f, len * 0.45f, depth - 1)
        }
        val count = 44
        for (i in 0 until count) {
            val side = i % 4
            val u = r.nextFloat()
            val (x, y, a) = when (side) {
                0 -> Triple(u * w, 0f, 1.57f)
                1 -> Triple(u * w, h.toFloat(), -1.57f)
                2 -> Triple(0f, u * h, 0f)
                else -> Triple(w.toFloat(), u * h, 3.14f)
            }
            // Corners get the longest fronds.
            val nearCorner = 1f - min(u, 1f - u) * 2f
            branch(x, y, a + (r.nextFloat() - 0.5f) * 0.8f, edge * (0.18f + 0.5f * nearCorner * nearCorner + r.nextFloat() * 0.15f), 3)
        }
        return bmp
    }
}
