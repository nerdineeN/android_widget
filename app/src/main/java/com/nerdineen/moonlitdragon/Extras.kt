package com.nerdineen.moonlitdragon

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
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
 * Little creatures and lights that Melissa can switch on or off in the app (Extras).
 * Everything is drawn in painting pixels. Sky ones are drawn inside the sky layer,
 * so they pass behind towers, cliffs and trees.
 */
object Extras {
    class Item(val key: String, val label: String, val where: String)

    val ITEMS = listOf(
        Item("dragon", "Dragon", "castle"),
        Item("phoenix", "Constellation phoenix", "every scene, at night"),
        Item("shooting", "Shooting stars", "every scene, clear nights"),
        Item("koi", "Koi of light", "Nile and Greek temple, at night"),
        Item("owl", "Owl", "Greek temple, dusk and night"),
        Item("lanterns", "Sky lanterns", "pirate dock and neon city, evenings"),
        Item("wisp", "Wisp spirit", "red ruined city"),
        Item("bats", "Bats", "castle, at dusk"),
        Item("birds", "Birds", "daytime and sunset skies"),
    )

    fun key(k: String) = "extra_$k"

    fun enabled(ctx: Context): Set<String> {
        val p = WeatherRepo.prefs(ctx)
        return ITEMS.filter { p.getBoolean(key(it.key), true) }.map { it.key }.toSet()
    }
}

/** One scene's set of extras and their state. */
class ExtrasFx {
    private val add = Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD) }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val path = Path()
    private val rect = RectF()

    private fun glowDot(c0: Int, c1: Int): Bitmap {
        val b = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(16f, 16f, 16f, intArrayOf(c0, c1, c1 and 0x00FFFFFF), floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP)
        }
        Canvas(b).drawCircle(16f, 16f, 16f, p)
        return b
    }
    private val warmGlow by lazy { glowDot(0xFFFFF1D0.toInt(), 0x99FFA040.toInt()) }
    private val koiGlow by lazy { glowDot(0xFFFFF6E8.toInt(), 0x99FF8A3A.toInt()) }
    private val wispGlow by lazy { glowDot(0xFFEFFFFF.toInt(), 0x9950E8FF.toInt()) }
    private val starGlow by lazy { glowDot(0xFFFFFFFF.toInt(), 0x88BFD8FF.toInt()) }

    private fun hash(x: Int): Float {
        var h = x * 374761393 + 668265263
        h = (h xor (h ushr 13)) * 1274126177
        return ((h xor (h ushr 16)) and 0xFFFF) / 65535f
    }

    private fun glow(c: Canvas, b: Bitmap, x: Float, y: Float, r: Float, a: Float) {
        if (a <= 0.01f) return
        rect.set(x - r, y - r, x + r, y + r)
        add.alpha = (255 * a).toInt().coerceIn(0, 255)
        c.drawBitmap(b, null, rect, add)
    }

    // ------------------------------------------------------------ shooting stars

    /** In the sky layer. [vis] is how dark and clear the sky is. */
    fun shootingStars(c: Canvas, t: Float, def: SceneDef, vis: Float) {
        if (vis < 0.05f) return
        // one every 9 to 25 seconds, the first one early
        var start = 3f; var n = 0
        while (true) {
            val next = start + 9f + hash(n * 11 + def.id) * 16f
            if (next > t) break
            start = next; n++
        }
        val age = t - start
        val dur = 0.9f
        if (age > dur) return
        val top = 30f
        val low = def.arcHorizon - def.arcH * 0.35f
        val x0 = 120f + hash(n * 3 + 1) * 700f
        val y0 = top + hash(n * 5 + 2) * (low - top) * 0.6f
        val dir = if (hash(n * 7 + 3) < 0.5f) 1f else -1f
        val len = 260f
        val u = age / dur
        val hx = x0 + dir * u * len; val hy = y0 + u * len * 0.45f
        val tail = 90f * (1f - u * 0.4f)
        val tx = hx - dir * tail; val ty = hy - tail * 0.45f
        val a = (if (u < 0.15f) u / 0.15f else (1f - u) / 0.85f) * vis
        stroke.shader = LinearGradient(tx, ty, hx, hy, 0x00FFFFFF, 0xFFFFFFFF.toInt(), Shader.TileMode.CLAMP)
        stroke.strokeWidth = 2.2f
        stroke.alpha = (255 * a).toInt()
        c.drawLine(tx, ty, hx, hy, stroke)
        stroke.shader = null
        glow(c, starGlow, hx, hy, 9f, a)
    }

    // ------------------------------------------------------------ koi of light

    private val koiX = FloatArray(14); private val koiY = FloatArray(14)
    private val ripples = ArrayList<FloatArray>()   // x, y, age
    private var lastRipple = -10f
    private var lastT = 0f

    /** A glowing koi swimming through the night sky, leaving rings of light. In the sky layer. */
    fun koi(c: Canvas, t: Float, def: SceneDef, vis: Float) {
        val dt = (t - lastT).coerceIn(0f, 0.2f); lastT = t
        // old ripples keep spreading even after the koi has gone
        val it = ripples.iterator()
        while (it.hasNext()) { val r = it.next(); r[2] += dt; if (r[2] > 3.5f) it.remove() }
        for (r in ripples) {
            val f = r[2] / 3.5f
            stroke.strokeWidth = 1.6f
            stroke.color = 0xFFFFD9A0.toInt()
            stroke.alpha = (110 * (1f - f) * vis).toInt()
            rect.set(r[0] - 10f - 60f * f, r[1] - 4f - 18f * f, r[0] + 10f + 60f * f, r[1] + 4f + 18f * f)
            c.drawOval(rect, stroke)
        }
        if (vis < 0.05f) return
        val cycle = 50f; val cross = 20f
        val n = ((t - 4f) / cycle).toInt()
        val u = ((t - 4f) % cycle + cycle) % cycle / cross
        if (u > 1f || t < 4f) return
        val ltr = (n + def.id) % 2 == 1
        val top = 60f; val low = def.arcHorizon - def.arcH * 0.4f
        val y0 = top + (low - top) * (0.35f + 0.3f * hash(n + 9))
        // the body follows the head along a gentle S, each segment a moment behind
        for (i in koiX.indices) {
            val uu = u - i * 0.0075f
            val x = if (ltr) -80f + uu * 1100f else 1020f - uu * 1100f
            val y = y0 + sin(uu * 7f + n) * 45f + sin(t * 3.2f - i * 0.5f) * (1.5f + i * 0.35f)
            koiX[i] = x; koiY[i] = y
        }
        val a = (if (u < 0.06f) u / 0.06f else if (u > 0.94f) (1f - u) / 0.06f else 1f) * vis
        if (t - lastRipple > 1.4f) { lastRipple = t; ripples.add(floatArrayOf(koiX[6], koiY[6], 0f)) }
        // tail fan
        val tx = koiX[13]; val ty = koiY[13]
        val ang = atan2(koiY[12] - koiY[13], koiX[12] - koiX[13])
        val sw = sin(t * 6f) * 0.5f
        path.reset()
        path.moveTo(tx, ty)
        path.lineTo(tx - cos(ang + 0.5f + sw) * 26f, ty - sin(ang + 0.5f + sw) * 26f)
        path.quadTo(tx - cos(ang) * 14f, ty - sin(ang) * 14f, tx - cos(ang - 0.5f + sw) * 26f, ty - sin(ang - 0.5f + sw) * 26f)
        path.close()
        fill.color = 0xFFFFB070.toInt(); fill.alpha = (150 * a).toInt()
        c.drawPath(path, fill)
        // side fins near the head
        val ha = atan2(koiY[2] - koiY[4], koiX[2] - koiX[4])
        val fs = sin(t * 4f) * 0.4f
        for (s in floatArrayOf(1f, -1f)) {
            val bx = koiX[4]; val by = koiY[4]
            path.reset(); path.moveTo(bx, by)
            path.lineTo(bx + cos(ha + s * (2.2f + fs)) * 16f, by + sin(ha + s * (2.2f + fs)) * 16f)
            path.lineTo(bx + cos(ha + s * 2.8f) * 8f, by + sin(ha + s * 2.8f) * 8f)
            path.close()
            fill.color = 0xFFFFC890.toInt(); fill.alpha = (120 * a).toInt()
            c.drawPath(path, fill)
        }
        for (i in koiX.indices.reversed()) {
            val r = (if (i < 3) 9f + i * 1.5f else 13f - (i - 3) * 0.9f).coerceAtLeast(3f)
            glow(c, koiGlow, koiX[i], koiY[i], r * 2.6f, a * 0.55f)
            fill.color = if (i % 4 == 1) 0xFFFF7A3A.toInt() else 0xFFFFF0DC.toInt()
            fill.alpha = (210 * a).toInt()
            c.drawCircle(koiX[i], koiY[i], r * 0.75f, fill)
        }
    }

    // ------------------------------------------------------------ owl

    /** Athena's owl: glides in from the temple, sits on the column a while, then leaves. */
    fun owl(c: Canvas, t: Float, vis: Float) {
        if (vis < 0.05f) return
        val perchX = 364f; val perchY = 247f
        val fromX = 640f; val fromY = 300f
        val cycle = 70f
        val ph = ((t - 3f) % cycle + cycle) % cycle
        if (t < 3f) return
        val x: Float; val y: Float; val flap: Float; val flying: Boolean; var face = -1f
        when {
            ph < 4f -> { val u = ph / 4f; val e = u * u * (3 - 2 * u)
                x = fromX + (perchX - fromX) * e; y = fromY + (perchY - fromY) * e - sin(u * PI.toFloat()) * 40f
                flap = sin(t * 9f); flying = true }
            ph < 30f -> { x = perchX; y = perchY; flap = 0f; flying = false }
            ph < 34f -> { val u = (ph - 30f) / 4f
                x = perchX - u * 450f; y = perchY - u * 120f - sin(u * PI.toFloat()) * 20f
                flap = sin(t * 9f); flying = true }
            else -> return
        }
        val a = vis
        val body = 0xFF3A2C22.toInt(); val belly = 0xFF8A6A4A.toInt()
        c.save()
        c.scale(1.5f, 1.5f, x, y)
        if (flying) {
            // spread wings, beating
            val span = 30f; val lift = flap * 14f
            fill.color = body; fill.alpha = (255 * a).toInt()
            path.reset()
            path.moveTo(x - 4f, y - 10f)
            path.quadTo(x - span * 0.6f, y - 14f - lift, x - span, y - 8f - lift * 1.4f)
            path.quadTo(x - span * 0.5f, y - 4f, x - 3f, y - 2f)
            path.moveTo(x + 4f, y - 10f)
            path.quadTo(x + span * 0.6f, y - 14f - lift, x + span, y - 8f - lift * 1.4f)
            path.quadTo(x + span * 0.5f, y - 4f, x + 3f, y - 2f)
            c.drawPath(path, fill)
            rect.set(x - 7f, y - 16f, x + 7f, y + 4f); c.drawOval(rect, fill)
            c.drawCircle(x, y - 18f, 7f, fill)
        } else {
            // sitting: round body, ear tufts, big eyes that blink, head turns now and then
            fill.color = body; fill.alpha = (255 * a).toInt()
            rect.set(x - 11f, y - 26f, x + 11f, y); c.drawOval(rect, fill)
            fill.color = belly; fill.alpha = (255 * a).toInt()
            rect.set(x - 7f, y - 20f, x + 7f, y - 2f); c.drawOval(rect, fill)
            val turn = if ((t % 9f) < 2.5f) 3f else 0f
            fill.color = body; fill.alpha = (255 * a).toInt()
            c.drawCircle(x + turn, y - 31f, 10f, fill)
            path.reset()
            path.moveTo(x + turn - 9f, y - 36f); path.lineTo(x + turn - 10f, y - 45f); path.lineTo(x + turn - 4f, y - 39f)
            path.moveTo(x + turn + 9f, y - 36f); path.lineTo(x + turn + 10f, y - 45f); path.lineTo(x + turn + 4f, y - 39f)
            c.drawPath(path, fill)
            val blink = (t % 4.3f) < 0.15f
            if (!blink) {
                for (s in floatArrayOf(-1f, 1f)) {
                    glow(c, warmGlow, x + turn + s * 4.2f, y - 32f, 6f, 0.7f * a)
                    fill.color = 0xFFFFD25A.toInt(); fill.alpha = (255 * a).toInt()
                    c.drawCircle(x + turn + s * 4.2f, y - 32f, 2.6f, fill)
                    fill.color = 0xFF120C08.toInt()
                    c.drawCircle(x + turn + s * 4.2f, y - 32f, 1.2f, fill)
                }
            }
            fill.color = 0xFFC8A060.toInt(); fill.alpha = (255 * a).toInt()
            c.drawCircle(x + turn, y - 28f, 1.4f, fill)
        }
        c.restore()
    }

    // ------------------------------------------------------------ sky lanterns

    /** Paper lanterns floating up from [x0]..[x1] at [yStart], fading out by [yEnd]. */
    fun lanterns(c: Canvas, t: Float, x0: Float, x1: Float, yStart: Float, yEnd: Float, vis: Float, wind: Float) {
        if (vis < 0.05f) return
        val period = 26f
        for (i in 0 until 7) {
            val off = i * period / 7f
            val n = ((t + off) / period).toInt()
            val u = ((t + off) % period) / period
            val seed = i * 37 + n * 101
            val sx = x0 + (x1 - x0) * hash(seed)
            val far = 0.55f + 0.45f * hash(seed + 1)
            val x = sx + sin(t * 0.6f + i) * 10f + u * wind * 3f
            val y = yStart - u * (yStart - yEnd)
            val a = (if (u < 0.1f) u / 0.1f else if (u > 0.75f) (1f - u) / 0.25f else 1f) * vis
            val w = 12f * far; val h = 15f * far
            val fl = 0.85f + 0.15f * sin(t * 11f + i * 3f)
            glow(c, warmGlow, x, y, 40f * far * fl, 0.6f * a)
            fill.color = 0xFFFFB45A.toInt(); fill.alpha = (235 * a).toInt()
            path.reset()
            path.moveTo(x - w, y - h); path.lineTo(x + w, y - h)
            path.lineTo(x + w * 0.75f, y + h); path.lineTo(x - w * 0.75f, y + h); path.close()
            c.drawPath(path, fill)
            fill.color = 0xFFFFF2C8.toInt(); fill.alpha = (255 * a * fl).toInt()
            c.drawCircle(x, y + h * 0.55f, w * 0.4f, fill)
        }
    }

    // ------------------------------------------------------------ wisp

    private val wispX = FloatArray(24); private val wispY = FloatArray(24)
    private var wispInit = false

    /** A pale spirit drifting through the fog, with a fading tail. */
    fun wisp(c: Canvas, t: Float, vis: Float) {
        val x = 620f + sin(t * 0.13f) * 170f + sin(t * 0.37f + 1f) * 60f
        val y = 900f + sin(t * 0.21f + 2f) * 110f + sin(t * 0.9f) * 12f
        if (!wispInit) { for (i in wispX.indices) { wispX[i] = x; wispY[i] = y }; wispInit = true }
        for (i in wispX.lastIndex downTo 1) {
            wispX[i] += (wispX[i - 1] - wispX[i]) * 0.35f
            wispY[i] += (wispY[i - 1] - wispY[i]) * 0.35f - 0.25f
        }
        wispX[0] = x; wispY[0] = y
        val pulse = 0.8f + 0.2f * sin(t * 2.3f)
        for (i in wispX.indices.reversed()) {
            val f = 1f - i / wispX.size.toFloat()
            glow(c, wispGlow, wispX[i] + sin(t * 3f + i) * 1.5f, wispY[i], 6f + 12f * f, 0.35f * f * vis * pulse)
        }
        glow(c, wispGlow, x, y, 30f * pulse, 0.75f * vis)
        fill.color = 0xFFF4FFFF.toInt(); fill.alpha = (230 * vis).toInt()
        c.drawCircle(x, y, 3.5f, fill)
        // two little eyes
        fill.color = 0xFF0E3A48.toInt(); fill.alpha = (170 * vis).toInt()
        val blink = (t % 5f) < 0.12f
        if (!blink) { c.drawCircle(x - 3.5f, y - 1f, 1.1f, fill); c.drawCircle(x + 3.5f, y - 1f, 1.1f, fill) }
    }

    // ------------------------------------------------------------ bats

    /** Bats looping around the castle towers at dusk. In the sky layer. */
    fun bats(c: Canvas, t: Float, vis: Float) {
        if (vis < 0.05f) return
        fill.color = 0xFF120C18.toInt()
        for (i in 0 until 7) {
            val sp = 0.5f + hash(i) * 0.4f
            val ph = i * 0.9f + t * sp
            val cx = 670f + sin(t * 0.11f + i) * 40f
            val x = cx + cos(ph) * (110f + 40f * hash(i + 3)) + sin(ph * 2.3f) * 18f
            val y = 400f + sin(ph) * (45f + 15f * hash(i + 5)) + sin(ph * 3.1f + i) * 14f
            val flap = sin(t * 17f + i * 2f)
            val s = 5f + 2f * hash(i + 7)
            fill.alpha = (230 * vis).toInt()
            path.reset()
            path.moveTo(x, y)
            path.lineTo(x - s * 1.6f, y - flap * s * 0.9f - 1f)
            path.lineTo(x - s * 0.9f, y + s * 0.2f)
            path.lineTo(x - s * 0.4f, y - flap * s * 0.3f + s * 0.4f)
            path.lineTo(x, y + s * 0.3f)
            path.lineTo(x + s * 0.4f, y - flap * s * 0.3f + s * 0.4f)
            path.lineTo(x + s * 0.9f, y + s * 0.2f)
            path.lineTo(x + s * 1.6f, y - flap * s * 0.9f - 1f)
            path.close()
            c.drawPath(path, fill)
        }
    }
}
