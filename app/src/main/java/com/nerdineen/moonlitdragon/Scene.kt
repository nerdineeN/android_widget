package com.nerdineen.moonlitdragon

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LightingColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/**
 * Draws the whole wallpaper. Everything is placed in the castle painting's own
 * pixels (941 x 1672) and the canvas is scaled to fill the screen.
 */
class Scene(private val ctx: Context) {
    private val rnd = Random(7)

    private val castle = loadAsset("castle.png")
    private val skyMask = loadAsset("sky_mask.png")
    private val moonMask = loadAsset("moon_mask.png")
    private val lights = loadAsset("lights.png")
    private val dragon = Dragon(loadAsset("dragon.png"))
    private val clouds = List(4) { makeCloud(Random(it * 31 + 5)) }
    private val fog = makeFog()
    private val moonShade = Bitmap.createBitmap(moonMask.width, moonMask.height, Bitmap.Config.ARGB_8888)
    private var shadePhase = -1.0
    private var shadeSouth = false

    // Screen to painting mapping.
    private var artScale = 1f
    private var offX = 0f
    private var offY = 0f
    private val vis = RectF(0f, 0f, ART_W, ART_H)

    private var t = 0f
    private var envTimer = 0f
    private var minuteTimer = 60f
    var env: Env = Env.compute(ctx)
        private set

    /** Called about once a minute, so the service can check the weather. */
    var onMinute: (() -> Unit)? = null

    // ---- paints ----
    private val bgPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val plain = Paint(Paint.FILTER_BITMAP_FLAG)
    private val maskPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
    }
    private val addPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD)
    }
    private val dayTint = Paint()
    private val twiTint = Paint()
    private val nightDim = Paint()
    private val haloPaint = Paint()
    private val cloudPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val fogPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val starPaint = stroke(0xFFFFEBC0.toInt(), 1.3f)
    private val sparkPaint = stroke(0xFFFFE08A.toInt(), 1.6f)
    private val streakPaint = stroke(0xFFEAF2FF.toInt(), 1.8f)
    private val glintPaint = stroke(0xFFFFE2A6.toInt(), 1.6f)
    private val ripplePaint = stroke(0xFFCFD8FF.toInt(), 1.2f)
    private val rainPaint = stroke(0xFFC8D2FF.toInt(), 1.6f)
    private val snowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val fireflyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFE08A.toInt() }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val boltPaint = stroke(Color.WHITE, 3f)
    private val boltGlow = stroke(0xFFCFC6FF.toInt(), 10f)
    private val flashPaint = Paint().apply { color = 0xFFDCD8FF.toInt() }
    private val rect = RectF()

    // ---- ambient things ----
    private class Star(val x: Float, val y: Float, val size: Float, val speed: Float, val phase: Float)
    private val stars = ArrayList<Star>()

    private class Cloud(var x: Float, val y: Float, val scale: Float, val depth: Float, val kind: Int, val alpha: Float)
    private val activeClouds = ArrayList<Cloud>()

    private class Glint(val x: Float, val y: Float, val len: Float, val freq: Float, val phase: Float)
    private val glints = ArrayList<Glint>()

    private class Firefly(val bx: Float, val by: Float, val f1: Float, val f2: Float, val phase: Float)
    private val fireflies = ArrayList<Firefly>()

    private class Drop(var x: Float, var y: Float, var len: Float, var speed: Float)
    private val drops = ArrayList<Drop>()
    private var dropLines = FloatArray(0)

    private class Flake(var x: Float, var y: Float, val r: Float, val speed: Float, val phase: Float)
    private val flakes = ArrayList<Flake>()

    private class Ripple(var x: Float, var y: Float, var age: Float, val max: Float)
    private val ripples = ArrayList<Ripple>()

    private class Petal(
        var x: Float, var y: Float, var vy: Float, var rot: Float, val spin: Float,
        val size: Float, val color: Int, val phase: Float,
    )
    private val petals = ArrayList<Petal>()
    private val petalPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val petalColors = intArrayOf(0xFFC9B3F0.toInt(), 0xFF9F7FD6.toInt(), 0xFFE3D2FF.toInt(), 0xFFD9A84A.toInt())

    private var flash = 0f
    private var flashAge = 99f
    private var nextStrike = 6f
    private val bolt = Path()

    // Waterfalls painted in the art, as rectangles in painting pixels.
    private val falls = listOf(
        RectF(334f, 748f, 388f, 888f),
        RectF(749f, 682f, 828f, 932f),
        RectF(670f, 962f, 778f, 1168f),
        RectF(646f, 1268f, 734f, 1328f),
    )
    private val lanterns = listOf(floatArrayOf(185f, 745f, 70f), floatArrayOf(408f, 1080f, 40f))
    private val lanternShaders = lanterns.map {
        RadialGradient(it[0], it[1], it[2], 0x70FFC070, 0x00FFC070, Shader.TileMode.CLAMP)
    }

    init {
        pickStars()
        repeat(34) {
            val inColumn = rnd.nextFloat() < 0.55f
            val (x, y) = if (inColumn) (610f + rnd.nextFloat() * 170f) to (1370f + rnd.nextFloat() * 290f)
            else if (rnd.nextBoolean()) (300f + rnd.nextFloat() * 430f) to (1365f + rnd.nextFloat() * 110f)
            else (560f + rnd.nextFloat() * 380f) to (1485f + rnd.nextFloat() * 180f)
            glints.add(Glint(x, y, 6f + rnd.nextFloat() * 14f, 0.6f + rnd.nextFloat() * 1.6f, rnd.nextFloat() * 6.28f))
        }
        repeat(16) {
            val (x, y) = if (rnd.nextFloat() < 0.6f) (130f + rnd.nextFloat() * 420f) to (1050f + rnd.nextFloat() * 420f)
            else (200f + rnd.nextFloat() * 260f) to (840f + rnd.nextFloat() * 180f)
            fireflies.add(Firefly(x, y, 0.15f + rnd.nextFloat() * 0.3f, 0.2f + rnd.nextFloat() * 0.3f, rnd.nextFloat() * 6.28f))
        }
        applyEnv()
    }

    fun setSize(w: Int, h: Int) {
        artScale = max(w / ART_W, h / ART_H)
        offX = (w - ART_W * artScale) / 2f
        offY = (h - ART_H * artScale) / 2f
        vis.set(-offX / artScale, -offY / artScale, (w - offX) / artScale, (h - offY) / artScale)
        // The dragon is about a third of the screen's width.
        dragon.size = (vis.width() * 0.32f) / 600f
        resetParticles()
    }

    fun onTap(sx: Float, sy: Float) {
        dragon.callTo((sx - offX) / artScale, (sy - offY) / artScale)
    }

    fun updateEnvironment() {
        env = Env.compute(ctx)
        applyEnv()
    }

    // ------------------------------------------------------------------ frame

    fun draw(c: Canvas, dt: Float) {
        t += dt
        envTimer -= dt
        if (envTimer <= 0f) {
            // Re-check the light often so the day changes smoothly.
            envTimer = if (env.fastDay) 0.2f else 15f
            updateEnvironment()
        }
        minuteTimer -= dt
        if (minuteTimer <= 0f) {
            minuteTimer = 60f
            onMinute?.invoke()
        }
        step(dt)

        c.drawColor(Color.BLACK)
        c.save()
        c.translate(offX, offY)
        c.scale(artScale, artScale)

        c.drawBitmap(castle, 0f, 0f, bgPaint)
        c.drawBitmap(moonShade, MOON_X0, MOON_Y0, plain)
        drawSky(c)
        drawLights(c)
        drawWaterfalls(c)
        drawWater(c)
        drawFog(c)
        drawFireflies(c)
        drawPetals(c)
        dragon.drawSparks(c, sparkPaint, 0.55f + 0.45f * (1f - env.dayness))
        dragon.draw(c)
        drawPrecipitation(c)
        if (flash > 0.01f) {
            flashPaint.alpha = (110 * flash).toInt()
            c.drawRect(vis, flashPaint)
        }
        c.restore()
    }

    private fun step(dt: Float) {
        dragon.wind = env.windKmh
        dragon.update(dt, t, vis)

        // Wisteria petals and leaves blow across when it is windy.
        val wantPetals = if (env.sky == Sky.SNOW) 0 else ((env.windKmh - 14f) / 45f * 45f).toInt().coerceIn(0, 45)
        while (petals.size < wantPetals) petals.add(newPetal(fromEdge = petals.isNotEmpty()))
        while (petals.size > wantPetals) petals.removeAt(petals.size - 1)
        for (p in petals) {
            p.x += (env.windKmh * 2.4f + p.size * 6f) * dt
            p.y += (p.vy + sin(t * 3f + p.phase) * 30f) * dt
            p.rot += p.spin * dt
            if (p.x > vis.right + 20f || p.y > vis.bottom + 20f) {
                val n = newPetal(fromEdge = true)
                p.x = n.x; p.y = n.y; p.vy = n.vy
            }
        }

        val wind = 6f + env.windKmh * 0.8f
        for (cl in activeClouds) {
            cl.x += wind * cl.depth * dt
            val w = CLOUD_W * cl.scale
            if (cl.x > vis.right + 20f) cl.x = vis.left - w - rnd.nextFloat() * 120f
        }

        if (drops.isNotEmpty()) {
            val slant = 0.12f + env.windKmh * 0.006f
            for (d in drops) {
                d.y += d.speed * dt
                d.x += d.speed * slant * dt
                if (d.y > vis.bottom) {
                    d.y = vis.top - rnd.nextFloat() * 200f
                    d.x = vis.left - 100f + rnd.nextFloat() * (vis.width() + 100f)
                }
            }
            for (r in ripples) {
                r.age += dt
                if (r.age > r.max) {
                    r.age = 0f
                    if (rnd.nextBoolean()) { r.x = 300f + rnd.nextFloat() * 430f; r.y = 1370f + rnd.nextFloat() * 100f }
                    else { r.x = 560f + rnd.nextFloat() * 380f; r.y = 1490f + rnd.nextFloat() * 170f }
                }
            }
        }
        for (f in flakes) {
            f.y += f.speed * dt
            f.x += (sin(t * 1.3f + f.phase) * 16f + env.windKmh * 0.6f) * dt
            if (f.y > vis.bottom + 5f) { f.y = vis.top - 5f; f.x = vis.left + rnd.nextFloat() * vis.width() }
            if (f.x > vis.right + 5f) f.x = vis.left - 5f
        }

        if (env.sky == Sky.STORM) {
            nextStrike -= dt
            if (nextStrike <= 0f) {
                nextStrike = 5f + rnd.nextFloat() * 10f
                flashAge = 0f
                makeBolt()
            }
        }
        flashAge += dt
        flash = when {
            flashAge < 0.07f -> 1f
            flashAge < 0.15f -> 0.25f
            flashAge < 0.24f -> 0.85f
            else -> 0.85f * kotlin.math.exp(-(flashAge - 0.24f) * 6f)
        }
    }

    private fun drawSky(c: Canvas) {
        val layer = c.saveLayer(0f, 0f, ART_W, SKY_H, null)

        // A thinner moon gives off less glow.
        val dim = ((1f - env.moon.illumination.toFloat()) * 0.85f * (1f - env.dayness)).coerceIn(0f, 1f)
        if (dim > 0.02f) {
            haloPaint.alpha = (255 * dim).toInt()
            c.drawCircle(MOON_CX, MOON_CY, MOON_R * 2f, haloPaint)
        }
        if (dayTint.alpha > 0) c.drawRect(0f, 0f, ART_W, SKY_H, dayTint)
        if (twiTint.alpha > 0) c.drawRect(0f, 0f, ART_W, SKY_H, twiTint)
        if (nightDim.alpha > 0) c.drawRect(0f, 0f, ART_W, SKY_H, nightDim)

        val starVis = (1f - env.dayness) * (1f - env.twilight * 0.5f) * (if (env.overcast) 0.25f else 1f)
        if (starVis > 0.03f) {
            for (s in stars) {
                val tw = 0.5f + 0.5f * sin(t * s.speed + s.phase)
                val a = (starVis * tw * tw * 255).toInt()
                if (a < 8) continue
                starPaint.alpha = a
                val r = s.size * (0.6f + 0.6f * tw)
                c.drawLine(s.x - r, s.y, s.x + r, s.y, starPaint)
                c.drawLine(s.x, s.y - r, s.x, s.y + r, starPaint)
            }
        }

        for (cl in activeClouds) {
            val bmp = clouds[cl.kind]
            rect.set(cl.x, cl.y, cl.x + bmp.width * cl.scale, cl.y + bmp.height * cl.scale)
            cloudPaint.alpha = (255 * cl.alpha).toInt()
            c.drawBitmap(bmp, null, rect, cloudPaint)
        }

        if (flashAge < 0.3f) {
            boltGlow.alpha = 90
            c.drawPath(bolt, boltGlow)
            boltPaint.alpha = 255
            c.drawPath(bolt, boltPaint)
        }

        c.drawBitmap(skyMask, 0f, 0f, maskPaint)
        c.restoreToCount(layer)
    }

    private fun drawLights(c: Canvas) {
        val f = 0.5f + 0.5f * (sin(t * 1.7f) * 0.55f + sin(t * 4.3f + 1f) * 0.3f + sin(t * 9.1f) * 0.15f)
        val night = 1f - 0.7f * env.dayness
        addPaint.alpha = (255 * (0.14f + 0.22f * f) * night).toInt()
        c.drawBitmap(lights, LIGHTS_X0, LIGHTS_Y0, addPaint)
        for ((i, l) in lanterns.withIndex()) {
            val g = 0.75f + 0.25f * sin(t * (3.1f + i) + i * 2f)
            glowPaint.shader = lanternShaders[i]
            glowPaint.alpha = (255 * g * night).toInt()
            c.drawCircle(l[0], l[1], l[2], glowPaint)
        }
    }

    private fun drawWaterfalls(c: Canvas) {
        streakPaint.alpha = (255 * (0.22f + 0.1f * (1f - env.dayness))).toInt()
        for ((fi, r) in falls.withIndex()) {
            c.save()
            c.clipRect(r)
            val n = (r.width() / 7f).toInt().coerceAtLeast(3)
            for (i in 0 until n) {
                val seed = fi * 97 + i * 13
                val x = r.left + (i + 0.5f) * r.width() / n + ((seed * 7) % 5 - 2)
                val len = 18f + (seed % 23)
                val speed = 110f + (seed * 31 % 90)
                val span = r.height() + len
                val y = r.top - len + ((t * speed + seed * 37f) % span)
                c.drawLine(x, y, x, y + len, streakPaint)
                val y2 = r.top - len + ((t * speed + seed * 37f + span / 2f) % span)
                c.drawLine(x + 2f, y2, x + 2f, y2 + len * 0.6f, streakPaint)
            }
            c.restore()
        }
    }

    private fun drawWater(c: Canvas) {
        val strength = (0.35f + 0.65f * env.moon.illumination.toFloat()) * (1f - 0.6f * env.dayness) *
            (if (env.rainy) 0.5f else 1f)
        for (g in glints) {
            val s = sin(t * g.freq + g.phase)
            if (s <= 0f) continue
            val a = (s.pow(4) * strength * 255).toInt()
            if (a < 6) continue
            glintPaint.alpha = a
            c.drawLine(g.x - g.len / 2f, g.y, g.x + g.len / 2f, g.y, glintPaint)
        }
        for (r in ripples) {
            val p = r.age / r.max
            ripplePaint.alpha = (150 * (1f - p)).toInt()
            val rx = 3f + p * 16f
            rect.set(r.x - rx, r.y - rx * 0.3f, r.x + rx, r.y + rx * 0.3f)
            c.drawOval(rect, ripplePaint)
        }
    }

    private fun drawFog(c: Canvas) {
        val amount = when (env.sky) {
            Sky.FOG -> 1f
            Sky.DRIZZLE -> 0.35f
            Sky.SNOW -> 0.3f
            Sky.RAIN, Sky.STORM -> 0.25f
            else -> 0f
        }
        if (amount <= 0f) return
        val bands = floatArrayOf(640f, 900f, 1180f, 1420f)
        for ((i, y) in bands.withIndex()) {
            val w = 1100f
            val speed = 8f + i * 4f + env.windKmh * 0.9f
            val x = vis.left - w + ((t * speed + i * 333f) % (vis.width() + w))
            fogPaint.alpha = (255 * 0.32f * amount).toInt()
            rect.set(x, y - 120f, x + w, y + 120f)
            c.drawBitmap(fog, null, rect, fogPaint)
            rect.offset(-(vis.width() + w) * 0.55f, 0f)
            c.drawBitmap(fog, null, rect, fogPaint)
        }
    }

    private fun drawFireflies(c: Canvas) {
        val show = (1f - env.dayness) * (if (env.rainy || env.sky == Sky.SNOW) 0f else 1f)
        if (show < 0.05f) return
        for (f in fireflies) {
            val x = f.bx + sin(t * f.f1 + f.phase) * 34f + sin(t * f.f2 * 2.3f) * 8f
            val y = f.by + cos(t * f.f2 + f.phase) * 22f
            val pulse = (0.5f + 0.5f * sin(t * 2.4f * f.f2 * 4f + f.phase)).pow(2)
            fireflyPaint.alpha = (60 * pulse * show).toInt()
            c.drawCircle(x, y, 6f, fireflyPaint)
            fireflyPaint.alpha = (230 * pulse * show).toInt()
            c.drawCircle(x, y, 1.8f, fireflyPaint)
        }
    }

    private fun newPetal(fromEdge: Boolean): Petal {
        // Most petals start near the wisteria on the left side of the painting.
        val y = if (rnd.nextFloat() < 0.6f) rnd.nextFloat() * 1100f else rnd.nextFloat() * 1600f
        val x = if (fromEdge) vis.left - 10f - rnd.nextFloat() * 80f else vis.left + rnd.nextFloat() * vis.width()
        return Petal(
            x, y, 10f + rnd.nextFloat() * 40f, rnd.nextFloat() * 360f, (rnd.nextFloat() - 0.5f) * 400f,
            2.5f + rnd.nextFloat() * 3f, petalColors[rnd.nextInt(petalColors.size)], rnd.nextFloat() * 6.28f,
        )
    }

    private fun drawPetals(c: Canvas) {
        for (p in petals) {
            petalPaint.color = p.color
            petalPaint.alpha = 220
            c.save()
            c.rotate(p.rot, p.x, p.y)
            rect.set(p.x - p.size, p.y - p.size * 0.5f, p.x + p.size, p.y + p.size * 0.5f)
            c.drawOval(rect, petalPaint)
            c.restore()
        }
    }

    private fun drawPrecipitation(c: Canvas) {
        if (drops.isNotEmpty()) {
            val slant = 0.12f + env.windKmh * 0.006f
            var i = 0
            for (d in drops) {
                dropLines[i++] = d.x; dropLines[i++] = d.y
                dropLines[i++] = d.x + d.len * slant; dropLines[i++] = d.y + d.len
            }
            rainPaint.alpha = if (env.sky == Sky.DRIZZLE) 90 else 120
            c.drawLines(dropLines, 0, i, rainPaint)
        }
        if (flakes.isNotEmpty()) {
            for (f in flakes) {
                snowPaint.alpha = (150 + f.r * 25).toInt().coerceAtMost(240)
                c.drawCircle(f.x, f.y, f.r, snowPaint)
            }
        }
    }

    // ------------------------------------------------------------ environment

    private fun applyEnv() {
        val e = env
        val d = e.dayness
        val tw = e.twilight

        // Colour grade for the painting: brighter and bluer by day, warmer at
        // sunrise and sunset, greyer and darker in bad weather.
        val desat = when (e.sky) {
            Sky.PARTLY -> 0.08f; Sky.CLOUDY -> 0.25f; Sky.FOG -> 0.35f; Sky.DRIZZLE -> 0.25f
            Sky.RAIN -> 0.35f; Sky.SNOW -> 0.3f; Sky.STORM -> 0.45f; else -> 0f
        }
        val bright = when (e.sky) {
            Sky.CLOUDY -> 0.9f; Sky.DRIZZLE -> 0.88f; Sky.RAIN -> 0.8f; Sky.STORM -> 0.68f
            Sky.FOG -> 0.95f; else -> 1f
        }
        val cm = ColorMatrix().apply { setSaturation(1f - desat) }
        val r = bright * (1f + 0.22f * d + 0.12f * tw)
        val g = bright * (1f + 0.24f * d + 0.02f * tw)
        val b = bright * (1f + 0.20f * d - 0.06f * tw)
        val off = 22f * d + 6f * tw
        val cool = if (e.sky == Sky.SNOW) 10f else 0f
        cm.postConcat(
            ColorMatrix(
                floatArrayOf(
                    r, 0f, 0f, 0f, off + 6f * tw,
                    0f, g, 0f, 0f, off + cool * 0.5f,
                    0f, 0f, b, 0f, off + cool,
                    0f, 0f, 0f, 1f, 0f,
                )
            )
        )
        bgPaint.colorFilter = ColorMatrixColorFilter(cm)

        // Sky washes, kept to the sky by the mask.
        val dull = e.overcast
        dayTint.shader = LinearGradient(
            0f, 0f, 0f, SKY_H,
            if (dull) 0xFF8E8FB0.toInt() else 0xFF6F7BD0.toInt(),
            if (dull) 0xFFCFC8DE.toInt() else 0xFFE6D2F2.toInt(),
            Shader.TileMode.CLAMP,
        )
        dayTint.alpha = (255 * d * 0.62f).toInt()
        twiTint.shader = LinearGradient(
            0f, 0f, 0f, SKY_H,
            if (e.morning) 0xFF4A3D96.toInt() else 0xFF33287A.toInt(),
            if (e.morning) 0xFFF7B184.toInt() else 0xFFEE8F70.toInt(),
            Shader.TileMode.CLAMP,
        )
        twiTint.alpha = (255 * tw * 0.5f * (if (dull) 0.6f else 1f)).toInt()
        nightDim.color = 0xFF0A0920.toInt()
        nightDim.alpha = (255 * (1f - d) * when (e.sky) {
            Sky.STORM -> 0.35f; Sky.RAIN -> 0.22f; Sky.DRIZZLE -> 0.15f; Sky.CLOUDY -> 0.12f; else -> 0f
        }).toInt()
        haloPaint.shader = RadialGradient(
            MOON_CX, MOON_CY, MOON_R * 2f,
            intArrayOf(0x00000000, 0x00000000, 0xE0120F2E.toInt(), 0x00120F2E),
            floatArrayOf(0f, 0.49f, 0.53f, 1f),
            Shader.TileMode.CLAMP,
        )

        // Clouds: moonlit lavender at night, white by day, darker in storms.
        val night = 0xFF9C9CD8.toInt()
        val day = 0xFFF4F0FF.toInt()
        val warm = if (e.morning) 0xFFF5C0A8.toInt() else 0xFFF0A898.toInt()
        var tint = lerpColor(lerpColor(night, day, d), warm, tw * 0.6f)
        val shade = when (e.sky) { Sky.STORM -> 0.55f; Sky.RAIN -> 0.7f; Sky.DRIZZLE, Sky.CLOUDY -> 0.8f; else -> 1f }
        tint = scaleColor(tint, shade)
        cloudPaint.colorFilter = LightingColorFilter(tint, 0)
        fogPaint.colorFilter = LightingColorFilter(scaleColor(tint, 1.05f), 0)

        val (count, alpha) = when (e.sky) {
            Sky.CLEAR -> 1 to 0.35f; Sky.PARTLY -> 4 to 0.75f; Sky.CLOUDY -> 8 to 0.92f; Sky.FOG -> 5 to 0.55f
            Sky.DRIZZLE -> 7 to 0.9f; Sky.RAIN -> 9 to 0.95f; Sky.SNOW -> 8 to 0.9f; Sky.STORM -> 10 to 1f
        }
        if (activeClouds.size != count) {
            activeClouds.clear()
            repeat(count) { i ->
                val scale = 0.9f + rnd.nextFloat() * 0.9f
                activeClouds.add(
                    Cloud(
                        x = vis.left - 150f + rnd.nextFloat() * (vis.width() + 150f),
                        y = 20f + (i.toFloat() / max(1, count)) * 520f + rnd.nextFloat() * 60f,
                        scale = scale, depth = 0.6f + scale * 0.35f,
                        kind = rnd.nextInt(clouds.size), alpha = alpha * (0.75f + rnd.nextFloat() * 0.25f),
                    )
                )
            }
        }

        if (abs(e.moon.phase - shadePhase) > 0.002 || e.southern != shadeSouth) rebuildMoonShade(e.moon.phase, e.southern)
        resetParticles()
    }

    private var particleKey = ""

    private fun resetParticles() {
        val key = "${env.sky}-${env.intensity}-${vis}"
        if (key == particleKey) return
        particleKey = key
        drops.clear(); flakes.clear(); ripples.clear()
        val rainy = env.sky == Sky.RAIN || env.sky == Sky.DRIZZLE || env.sky == Sky.STORM
        if (rainy) {
            val n = ((if (env.sky == Sky.STORM) 220 else 160) * max(env.intensity, 0.3f)).toInt()
            repeat(n) {
                drops.add(
                    Drop(
                        vis.left - 100f + rnd.nextFloat() * (vis.width() + 100f),
                        vis.top + rnd.nextFloat() * vis.height(),
                        if (env.sky == Sky.DRIZZLE) 10f + rnd.nextFloat() * 8f else 22f + rnd.nextFloat() * 22f,
                        (if (env.sky == Sky.DRIZZLE) 520f else 950f) + rnd.nextFloat() * 400f,
                    )
                )
            }
            dropLines = FloatArray(n * 4)
            repeat(10) { ripples.add(Ripple(0f, 0f, rnd.nextFloat() * 1.2f, 0.9f + rnd.nextFloat() * 0.5f)) }
        }
        if (env.sky == Sky.SNOW) {
            repeat((110 * max(env.intensity, 0.3f)).toInt()) {
                flakes.add(
                    Flake(
                        vis.left + rnd.nextFloat() * vis.width(), vis.top + rnd.nextFloat() * vis.height(),
                        1.4f + rnd.nextFloat() * 2.6f, 35f + rnd.nextFloat() * 55f, rnd.nextFloat() * 6.28f,
                    )
                )
            }
        }
    }

    private fun rebuildMoonShade(phase: Double, southern: Boolean) {
        shadePhase = phase
        shadeSouth = southern
        moonShade.eraseColor(Color.TRANSPARENT)
        val c = Canvas(moonShade)
        val cx = MOON_CX - MOON_X0
        val cy = MOON_CY - MOON_Y0
        val r = MOON_R + 2f
        // Draw the dark part for a waxing moon (lit on the right), then mirror
        // it for a waning moon, and again for the southern hemisphere.
        var p = phase
        var mirror = false
        if (p > 0.5) { p = 1.0 - p; mirror = true }
        if (southern) mirror = !mirror
        val e = (r * cos(2 * PI * p)).toFloat()
        val path = Path()
        path.moveTo(cx, cy - r)
        path.arcTo(RectF(cx - r, cy - r, cx + r, cy + r), 270f, -180f)
        val ae = abs(e).coerceAtLeast(0.5f)
        path.arcTo(RectF(cx - ae, cy - r, cx + ae, cy + r), 90f, if (e >= 0f) -180f else 180f)
        path.close()
        if (mirror) path.transform(Matrix().apply { setScale(-1f, 1f, cx, cy) })
        val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xF0100C2A.toInt()
            maskFilter = BlurMaskFilter(4f, BlurMaskFilter.Blur.NORMAL)
        }
        c.drawPath(path, shadow)
        c.drawBitmap(moonMask, 0f, 0f, Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) })
    }

    private fun pickStars() {
        val r = Random(11)
        var tries = 0
        while (stars.size < 46 && tries < 2000) {
            tries++
            val x = 120f + r.nextFloat() * (ART_W - 125f)
            val y = 15f + r.nextFloat() * 560f
            val dx = x - MOON_CX; val dy = y - MOON_CY
            if (dx * dx + dy * dy < 185f * 185f) continue
            val a = Color.alpha(skyMask.getPixel(x.toInt().coerceIn(0, skyMask.width - 1), y.toInt().coerceIn(0, skyMask.height - 1)))
            if (a < 220) continue
            stars.add(Star(x, y, 1.5f + r.nextFloat() * 3.5f, 0.6f + r.nextFloat() * 1.8f, r.nextFloat() * 6.28f))
        }
    }

    private fun makeBolt() {
        bolt.reset()
        var x = 260f + rnd.nextFloat() * 620f
        var y = 0f
        bolt.moveTo(x, y)
        val endY = 380f + rnd.nextFloat() * 200f
        var branchAt = 3 + rnd.nextInt(4)
        var i = 0
        while (y < endY) {
            x += (rnd.nextFloat() - 0.5f) * 50f
            y += 30f + rnd.nextFloat() * 25f
            bolt.lineTo(x, y)
            if (i == branchAt) {
                var bx = x; var by = y
                repeat(4) { bx += 10f + rnd.nextFloat() * 25f * (if (rnd.nextBoolean()) 1 else -1); by += 25f; bolt.lineTo(bx, by) }
                bolt.moveTo(x, y)
                branchAt = -1
            }
            i++
        }
    }

    // ---------------------------------------------------------------- helpers

    private fun loadAsset(name: String): Bitmap =
        ctx.assets.open(name).use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.ARGB_8888
                inScaled = false
            })!!
        }

    private fun stroke(color: Int, width: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.STROKE
        strokeWidth = width
        strokeCap = Paint.Cap.ROUND
    }

    private fun makeCloud(r: Random): Bitmap {
        val w = CLOUD_W.toInt()
        val h = 150
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            maskFilter = BlurMaskFilter(9f, BlurMaskFilter.Blur.NORMAL)
        }
        val n = 8 + r.nextInt(5)
        for (i in 0 until n) {
            val cx = 50f + r.nextFloat() * (w - 100f)
            val centre = 1f - abs(cx - w / 2f) / (w / 2f)
            val rad = 18f + r.nextFloat() * 22f + centre * 22f
            val cy = h * 0.64f - r.nextFloat() * rad * 0.7f
            c.drawCircle(cx, cy, rad, p)
        }
        c.drawRoundRect(40f, h * 0.55f, w - 40f, h * 0.8f, 30f, 30f, p)
        val shade = Paint().apply {
            shader = LinearGradient(
                0f, 0f, 0f, h.toFloat(),
                intArrayOf(0xFFFFFFFF.toInt(), 0xFFBDB6DA.toInt(), 0xFF6E6A9A.toInt()),
                floatArrayOf(0.15f, 0.5f, 0.95f), Shader.TileMode.CLAMP,
            )
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
        }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), shade)
        return bmp
    }

    private fun makeFog(): Bitmap {
        val bmp = Bitmap.createBitmap(400, 90, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            maskFilter = BlurMaskFilter(22f, BlurMaskFilter.Blur.NORMAL)
        }
        c.drawOval(RectF(30f, 25f, 370f, 65f), p)
        return bmp
    }

    private fun lerpColor(a: Int, b: Int, f: Float): Int {
        val k = f.coerceIn(0f, 1f)
        return Color.rgb(
            (Color.red(a) + (Color.red(b) - Color.red(a)) * k).toInt(),
            (Color.green(a) + (Color.green(b) - Color.green(a)) * k).toInt(),
            (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * k).toInt(),
        )
    }

    private fun scaleColor(a: Int, f: Float) = Color.rgb(
        (Color.red(a) * f).toInt().coerceIn(0, 255),
        (Color.green(a) * f).toInt().coerceIn(0, 255),
        (Color.blue(a) * f).toInt().coerceIn(0, 255),
    )

    fun release() {
        // Bitmaps are freed with the process; nothing else holds on to them.
    }

    companion object {
        const val ART_W = 941f
        const val ART_H = 1672f
        const val SKY_H = 780f
        const val MOON_CX = 657f
        const val MOON_CY = 304f
        const val MOON_R = 149f
        const val MOON_X0 = 504f
        const val MOON_Y0 = 151f
        const val LIGHTS_X0 = 130f
        const val LIGHTS_Y0 = 320f
        const val CLOUD_W = 360f
    }
}
