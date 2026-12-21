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
import android.os.SystemClock
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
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

    private val phoenix = Phoenix()
    private val extras = ExtrasFx()
    /** Which extras (see [Extras]) are switched on. */
    private var extrasOn: Set<String> = Extras.ITEMS.map { it.key }.toSet()
    private fun dragonOn() = def.hasDragon && "dragon" in extrasOn
    private val dragon = Dragon(loadAsset("dragon_wing.png"), loadAsset("dragon_body.png"))
    private val clouds = List(4) { makeCloud(Random(it * 31 + 5)) }
    private val fog = makeFog()
    private val seasonFx = SeasonFx()

    private val toWorld = Array(Keyframes.all.size) { Matrix() }
    /** Which painting this scene was built for; when the choice changes, it rebuilds. */
    private var def = Keyframes.CASTLE
    private var kfGlints = Keyframes.all.map { makeGlints(it) }
    private var kfLanterns = makeLanterns()

    private fun makeLanterns() = Keyframes.all.map { _ ->
        def.lanterns.map { RadialGradient(it[0], it[1], it[2], 0x70FFC070, 0x00FFC070, Shader.TileMode.CLAMP) }
    }

    /** Switches to the painting picked in the app, if it changed. */
    /** When the paintings take turns, whose turn it is; only changes while the screen is off. */
    private var turn = Keyframes.turnNow()

    /** Called when the wallpaper comes into view: a good moment to change paintings unseen. */
    fun onShown() {
        turn = Keyframes.turnNow()
        followSceneChoice()
    }

    /** Which screen this wallpaper is on; on both, it follows whether the phone is locked. */
    var screen = Keyframes.SCREEN_HOME
    private val keyguard by lazy { ctx.getSystemService(Context.KEYGUARD_SERVICE) as android.app.KeyguardManager }

    private fun locked() = when (screen) {
        Keyframes.SCREEN_LOCK -> true
        Keyframes.SCREEN_HOME -> false
        else -> try { keyguard.isKeyguardLocked } catch (e: Throwable) { false }
    }

    /** In the app's gallery: show this painting whatever the screens are set to. */
    var forceScene: Int? = null
        set(v) { field = v; updateEnvironment() }

    /** In the app's gallery: a time of day to show (Env time choices), or null to follow the setting. */
    var previewTime: Int? = null
        set(v) { field = v; updateEnvironment() }

    /** The painting showing now. */
    val sceneId get() = def.id

    private fun resetForScene() {
            stars.clear()
            kfGlints = Keyframes.all.map { makeGlints(it) }
            kfLanterns = makeLanterns()
            activeClouds.clear(); frontClouds.clear()
            baseDirty = true
    }

    private fun followSceneChoice() {
        forceScene?.let { id ->
            val want = Keyframes.byId(if (id == Keyframes.TAKE_TURNS) turn else id)
            if (def !== want) { def = want; resetForScene() }
            return
        }
        val prefs = WeatherRepo.prefs(ctx)
        val old = prefs.getInt("scene", Keyframes.CASTLE_ID)
        val pick = if (locked()) prefs.getInt("scene_lock", old) else prefs.getInt("scene_home", old)
        val want = Keyframes.byId(if (pick == Keyframes.TAKE_TURNS) turn else pick)
        if (def !== want) {
            def = want
            resetForScene()
        }
    }

    // The world is the screen, scaled so it is WORLD_H units tall.
    private var worldScale = 1f
    private var screenW = 1
    private var screenH = 1
    private val vis = RectF(0f, 0f, 860f, WORLD_H)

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
    private val nightDim = Paint()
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
    private val pts = FloatArray(4)

    // ---- ambient things ----
    private class Star(val x: Float, val y: Float, val size: Float, val speed: Float, val phase: Float)
    private val stars = ArrayList<Star>()

    private class Cloud(var x: Float, val y: Float, val scale: Float, val depth: Float, val kind: Int, val alpha: Float)
    private val activeClouds = ArrayList<Cloud>()
    /** Thin, faster clouds that drift in front of the castle and cliffs. */
    private val frontClouds = ArrayList<Cloud>()

    private class Glint(val x: Float, val y: Float, val len: Float, val freq: Float, val phase: Float)

    private class Firefly(val u: Float, val v: Float, val f1: Float, val f2: Float, val phase: Float)
    private val fireflies = List(22) { Firefly(rnd.nextFloat(), rnd.nextFloat(), 0.15f + rnd.nextFloat() * 0.3f, 0.2f + rnd.nextFloat() * 0.3f, rnd.nextFloat() * 6.28f) }

    private class Drop(var x: Float, var y: Float, var len: Float, var speed: Float)
    private val drops = ArrayList<Drop>()
    private var dropLines = FloatArray(0)

    private class Flake(var x: Float, var y: Float, val r: Float, val speed: Float, val phase: Float)
    private val flakes = ArrayList<Flake>()

    /** Rain rings on the water, placed by fractions of a water area so they fit any painting. */
    private class Ripple(var area: Int, var u: Float, var v: Float, var age: Float, val max: Float)
    private val ripples = ArrayList<Ripple>()

    private class Petal(
        var x: Float, var y: Float, var vx: Float, var vy: Float,
        var rot: Float, var spin: Float, val size: Float, val color: Int, val phase: Float,
        val speedMul: Float, val fall: Float, val flutterF: Float, val flutterA: Float,
        var flip: Float, val flipSpeed: Float, var swirl: Float = 0f, var swirlAng: Float = 0f,
        var nextSwirl: Float = 2f,
    )
    private val petals = ArrayList<Petal>()
    private val petalPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val petalColors = intArrayOf(0xFFC9B3F0.toInt(), 0xFF9F7FD6.toInt(), 0xFFE3D2FF.toInt(), 0xFFD9A84A.toInt())

    private var flash = 0f
    private var flashAge = 99f
    private var nextStrike = 6f
    private val bolt = Path()

    init {
        followSceneChoice()
        applyEnv()
    }

    /** When set (0..1), the dragon follows a fixed path across the screen instead of roaming. */
    var dragonPath: Float? = null

    /** Where the painting sits when the screen is wider than it: 0.5 centred, 0 top. */
    var alignY = 0.5f

    fun setSize(w: Int, h: Int) {
        screenW = w; screenH = h
        worldScale = h / WORLD_H
        vis.set(0f, 0f, w / worldScale, WORLD_H)
        for ((i, kf) in Keyframes.all.withIndex()) {
            val k = max(w / kf.w, h / kf.h)
            val ox = (w - kf.w * k) / 2f
            val oy = (h - kf.h * k) * alignY
            toWorld[i].reset()
            toWorld[i].setScale(k / worldScale, k / worldScale)
            toWorld[i].postTranslate(ox / worldScale, oy / worldScale)
        }
        // The dragon is about a third of the screen's width.
        dragon.size = (vis.width() * 0.32f) / 600f
        seasonFx.setSize(w, h)
        baseDirty = true
        particleKey = ""
        resetParticles()
    }

    fun onTap(sx: Float, sy: Float) {
        if (!dragonOn()) return
        dragon.callTo(sx / worldScale, sy / worldScale)
    }

    fun updateEnvironment() {
        extrasOn = Extras.enabled(ctx)
        followSceneChoice()
        env = Env.compute(ctx, timeOverride = previewTime)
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

        // The painting for this time of day (fading into the next one) changes only every
        // few seconds, so it is drawn once into a screen-sized picture and reused each frame.
        val base = baseCache
        if (base == null || baseDirty) {
            if (!rebuildBase()) {
                c.drawColor(Color.BLACK)
                c.save(); c.scale(worldScale, worldScale)
                drawPaintingBase(c, env.kfFrom, 1f)
                if (env.kfTo != env.kfFrom && env.kfMix > 0.002f) drawPaintingBase(c, env.kfTo, env.kfMix)
                c.restore()
            }
        }
        baseCache?.let { c.drawBitmap(it, 0f, 0f, null) }
        c.save()
        c.scale(worldScale, worldScale)

        // Lights, lanterns, waterfalls and water move every frame, on top.
        val wFrom = env.weight(env.kfFrom)
        drawPaintingOverlays(c, env.kfFrom, wFrom)
        if (env.kfTo != env.kfFrom && env.kfMix > 0.002f) drawPaintingOverlays(c, env.kfTo, env.kfMix)

        def.fixedMoon?.let { drawFixedMoon(c, it) }
        drawWobble(c)
        drawTail(c)
        drawNeonFx(c)
        drawSky(c)
        seasonFx.drawHaze(c, env, vis)
        drawFrontClouds(c)
        drawFog(c)
        drawFireflies(c)
        drawPetals(c)
        seasonFx.drawFront(c, t, env, toWorld[env.dominant])
        drawSteam(c)
        drawEmbers(c)
        drawFrontExtras(c)
        if (dragonOn()) {
            dragon.drawSparks(c, sparkPaint, 0.55f + 0.45f * (1f - env.dayness))
            dragon.draw(c)
        }
        drawPrecipitation(c)
        if (flash > 0.01f) {
            flashPaint.alpha = (110 * flash).toInt()
            c.drawRect(vis, flashPaint)
        }
        seasonFx.drawFrost(c, t, env, vis)
        c.restore()
    }

    private fun step(dt: Float) {
        if (dragonOn()) {
            dragon.wind = env.windKmh
            dragon.update(dt, t, vis)
        }
        seasonFx.flowers = def.flowers
        seasonFx.step(dt, t, env, vis)
        dragonPath?.let { p ->
            // Scripted flight across the screen, off one side to off the other.
            val span = vis.width() * 1.8f
            val x = vis.left - vis.width() * 0.4f + p * span
            val y = 330f + sin(p * 6.283f * 1.2f) * 70f
            val vy = cos(p * 6.283f * 1.2f) * 70f * 6.283f * 1.2f / 15f
            dragon.pin(x, y, span / 15f, vy)
        }

        // Wisteria petals and leaves blow across when it is windy.
        val springDrift = if (env.season == Env.SPRING && !env.rainy) 8 else 0
        val wantPetals = if (env.sky == Sky.SNOW) 0 else (((env.windKmh - 14f) / 45f * 45f).toInt().coerceIn(0, 45) + springDrift).coerceAtMost(45)
        while (petals.size < wantPetals) petals.add(newPetal(fromEdge = petals.isNotEmpty()))
        while (petals.size > wantPetals) petals.removeAt(petals.size - 1)
        // Gusts come and go for everyone; each petal also has its own weight, flutter and
        // the odd little whirl, so they tumble instead of marching across in lines.
        val gust = (0.65f + 0.45f * sin(t * 0.37f + 1.3f) + 0.25f * sin(t * 1.13f)).coerceAtLeast(0.15f)
        val ease = (dt * 1.8f).coerceAtMost(1f)
        for (p in petals) {
            val turbX = 55f * sin(p.y * 0.011f + t * 0.9f + p.phase) + 25f * sin(t * 2.3f + p.phase * 3f)
            val turbY = 45f * cos(p.x * 0.009f - t * 0.7f + p.phase * 2f)
            val tvx = env.windKmh * 2.4f * gust * p.speedMul + turbX
            val tvy = p.fall + p.flutterA * sin(t * p.flutterF + p.phase) + turbY
            p.vx += (tvx - p.vx) * ease
            p.vy += (tvy - p.vy) * ease

            p.nextSwirl -= dt
            if (p.nextSwirl <= 0f && p.swirl <= 0f) {
                p.swirl = 0.8f + rnd.nextFloat() * 1.4f
                p.swirlAng = rnd.nextFloat() * 6.28f
                p.nextSwirl = 3f + rnd.nextFloat() * 9f
                p.spin = (rnd.nextFloat() - 0.5f) * 700f
            }
            var sx = 0f; var sy = 0f
            if (p.swirl > 0f) {
                p.swirl -= dt
                p.swirlAng += dt * 5.5f
                val r = 70f + p.size * 10f
                sx = cos(p.swirlAng) * r; sy = sin(p.swirlAng) * r
            }

            p.x += (p.vx + sx) * dt
            p.y += (p.vy + sy) * dt
            p.rot += p.spin * dt
            p.flip += p.flipSpeed * dt
            if (p.x > vis.right + 30f || p.y > vis.bottom + 30f || p.y < vis.top - 150f || p.x < vis.left - 200f) {
                resetPetal(p)
            }
        }

        val wind = 6f + env.windKmh * 0.8f
        for (list in arrayOf(activeClouds, frontClouds)) for (cl in list) {
            cl.x += wind * cl.depth * dt
            val w = CLOUD_W * cl.scale
            if (cl.x > vis.right + 20f) cl.x = vis.left - w - rnd.nextFloat() * 160f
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
                    r.area = rnd.nextInt(2); r.u = rnd.nextFloat(); r.v = rnd.nextFloat()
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

    // --------------------------------------------------------------- painting

    private fun res(k: Int): Res {
        val r = Cache.get(ctx, def, k)
        if (k == Env.NIGHT && stars.isEmpty()) pickStars(Keyframes.all[k], r)
        return r
    }

    private var baseCache: Bitmap? = null
    private var baseDirty = true

    /** Draws the painting(s) into [baseCache]; false if there is no memory for it. */
    private fun rebuildBase(): Boolean {
        baseDirty = false
        try {
            var b = baseCache
            if (b == null || b.width != screenW || b.height != screenH) {
                b?.recycle()
                b = Bitmap.createBitmap(screenW, screenH, Bitmap.Config.ARGB_8888)
                baseCache = b
            }
            val bc = Canvas(b!!)
            bc.drawColor(Color.BLACK)
            bc.save()
            bc.scale(worldScale, worldScale)
            drawPaintingBase(bc, env.kfFrom, 1f)
            if (env.kfTo != env.kfFrom && env.kfMix > 0.002f) drawPaintingBase(bc, env.kfTo, env.kfMix)
            bc.restore()
            return true
        } catch (e: Throwable) {
            baseCache?.recycle()
            baseCache = null
            return false
        }
    }

    private fun drawPaintingBase(c: Canvas, k: Int, alpha: Float) {
        val kf = Keyframes.all[k]
        val r = res(k)
        c.save()
        c.concat(toWorld[k])
        rect.set(0f, 0f, kf.w, kf.h)
        val a = bgPaint.alpha
        bgPaint.alpha = (alpha * 255).toInt()
        c.drawBitmap(r.bmp, null, rect, bgPaint)
        bgPaint.alpha = a
        c.restore()
    }

    /** The moving parts of painting [k], faded by [w] (how much of that painting shows). */
    private fun drawPaintingOverlays(c: Canvas, k: Int, w: Float) {
        if (w < 0.01f) return
        val kf = Keyframes.all[k]
        val r = res(k)
        overlayW = w
        c.save()
        c.concat(toWorld[k])
        // Windows and lanterns flicker.
        val f = 0.5f + 0.5f * (sin(t * 1.7f) * 0.55f + sin(t * 4.3f + 1f) * 0.3f + sin(t * 9.1f) * 0.15f)
        r.lights?.let {
            addPaint.alpha = (255 * (0.14f + 0.22f * f) * kf.lit * w).toInt()
            rect.set(def.lightsX0, def.lightsY0, def.lightsX0 + it.width * r.sample, def.lightsY0 + it.height * r.sample)
            c.drawBitmap(it, null, rect, addPaint)
        }
        if (kf.lit > 0.01f) {
            for ((i, l) in def.lanterns.withIndex()) {
                val g = 0.75f + 0.25f * sin(t * (3.1f + i) + i * 2f)
                glowPaint.shader = kfLanterns[k][i]
                glowPaint.alpha = (255 * g * kf.lit * w).toInt()
                c.drawCircle(l[0], l[1], l[2], glowPaint)
            }
        }
        drawWaterfalls(c, kf, k)
        drawWater(c, kf, k)
        c.restore()
        overlayW = 1f
    }

    private var overlayW = 1f

    private fun drawWaterfalls(c: Canvas, kf: Keyframe, k: Int) {
        streakPaint.alpha = (255 * (0.22f + 0.1f * (1f - env.dayness)) * overlayW).toInt()
        for ((fi, r) in def.falls.withIndex()) {
            c.save()
            c.clipRect(r)
            val n = (r.width() / 7f).toInt().coerceAtLeast(3)
            for (i in 0 until n) {
                val seed = fi * 97 + i * 13 + k * 7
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

    private fun drawWater(c: Canvas, kf: Keyframe, k: Int) {
        val strength = when (k) {
            Env.NIGHT -> 0.35f + 0.65f * env.moon.illumination.toFloat()
            Env.SUNSET -> 0.9f
            else -> 0.55f
        } * (if (env.rainy) 0.5f else 1f) * (if (env.overcast && k != Env.NIGHT) 0.5f else 1f) * overlayW
        glintPaint.color = kf.glintColor
        for (g in kfGlints[k]) {
            val s = sin(t * g.freq + g.phase)
            if (s <= 0f) continue
            val a = (s.pow(4) * strength * 255).toInt()
            if (a < 6) continue
            glintPaint.alpha = a
            c.drawLine(g.x - g.len / 2f, g.y, g.x + g.len / 2f, g.y, glintPaint)
        }
        if (def.water.isNotEmpty()) for (r in ripples) {
            val area = def.water[r.area.coerceIn(0, def.water.lastIndex)]
            val x = area.left + r.u * area.width()
            val y = area.top + r.v * area.height()
            val p = r.age / r.max
            ripplePaint.alpha = (150 * (1f - p) * overlayW).toInt()
            val rx = 3f + p * 16f
            rect.set(x - rx, y - rx * 0.3f, x + rx, y + rx * 0.3f)
            c.drawOval(rect, ripplePaint)
        }
    }

    private fun makeGlints(kf: Keyframe): List<Glint> {
        val r = Random(kf.name.hashCode())
        val reflect = def.reflect
        if (def.water.isEmpty() || reflect == null) return emptyList()
        return List(36) {
            val area = if (r.nextFloat() < 0.55f) reflect else def.water[r.nextInt(def.water.size)]
            Glint(
                area.left + r.nextFloat() * area.width(), area.top + r.nextFloat() * area.height(),
                6f + r.nextFloat() * 14f, 0.6f + r.nextFloat() * 1.6f, r.nextFloat() * 6.28f,
            )
        }
    }

    // -------------------------------------------------------------------- sky

    private fun drawSky(c: Canvas) {
        val dom = env.dominant
        val kfDom = Keyframes.all[dom]
        // Bottom of the dominant painting's sky, in world units.
        pts[0] = 0f; pts[1] = def.skyRows
        toWorld[dom].mapPoints(pts, 0, pts, 0, 1)
        val bottom = pts[1].coerceAtMost(WORLD_H)
        val layer = c.saveLayer(vis.left, 0f, vis.right, bottom, null)

        val night = env.weight(Env.NIGHT)
        c.save()
        c.concat(toWorld[Env.NIGHT])
        drawTwilight(c)
        if (night > 0.01f) {
            val starVis = night * (if (env.overcast) 0.25f else 1f)
            for (s in stars) {
                val tw = 0.5f + 0.5f * sin(t * s.speed + s.phase)
                val a = (starVis * tw * tw * 255).toInt()
                if (a < 8) continue
                starPaint.alpha = a
                val rr = s.size * (0.6f + 0.6f * tw)
                c.drawLine(s.x - rr, s.y, s.x + rr, s.y, starPaint)
                c.drawLine(s.x, s.y - rr, s.x, s.y + rr, starPaint)
            }
        }
        drawSun(c)
        drawMoon(c)
        val dark = ((night - 0.2f) / 0.5f).coerceIn(0f, 1f)
        if (night > 0.2f && "phoenix" in extrasOn) {
            // The constellation phoenix crosses the sky now and then on clear-ish nights.
            val vis = dark * (if (env.overcast) 0.35f else 1f)
            val top = max(40f, def.arcHorizon - def.arcH * 0.95f)
            val low = def.arcHorizon - def.arcH * 0.3f
            phoenix.draw(c, t, 0f, Keyframes.W, top, low, vis, 0.85f, def.id)
        }
        if ("shooting" in extrasOn && !env.overcast) extras.shootingStars(c, t, def, dark)
        if ("koi" in extrasOn && (def.id == Keyframes.NILE_ID || def.id == Keyframes.GREEK_ID)) extras.koi(c, t, def, dark * (if (env.overcast) 0.5f else 1f))
        if ("bats" in extrasOn && def.id == Keyframes.CASTLE_ID) {
            val dusk = env.weight(Env.SUNSET) + night * 0.7f
            extras.bats(c, t, ((dusk - 0.2f) / 0.5f).coerceIn(0f, 1f))
        }
        c.restore()

        if (dayTint.alpha > 0) c.drawRect(vis.left, 0f, vis.right, bottom, dayTint)
        if (nightDim.alpha > 0) c.drawRect(vis.left, 0f, vis.right, bottom, nightDim)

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

        drawBirds(c, dom)

        c.save()
        c.concat(toWorld[dom])
        val sr = res(dom)
        rect.set(0f, 0f, sr.sky.width * sr.sample, sr.sky.height * sr.sample)
        c.drawBitmap(sr.sky, null, rect, maskPaint)
        c.restore()
        c.restoreToCount(layer)
    }

    /** Wisps that pass in front of the castle, unmasked, softer than the sky clouds. */
    private fun drawFrontClouds(c: Canvas) {
        if (frontClouds.isEmpty()) return
        val far = if (def.farMask) res(env.dominant).far else null
        val layer = if (far != null) c.saveLayer(vis.left, 0f, vis.right, WORLD_H, null) else -1
        for (cl in frontClouds) {
            val bmp = clouds[cl.kind]
            rect.set(cl.x, cl.y, cl.x + bmp.width * cl.scale, cl.y + bmp.height * cl.scale * 0.7f)
            cloudPaint.alpha = (255 * cl.alpha).toInt()
            c.drawBitmap(bmp, null, rect, cloudPaint)
        }
        if (far != null) {
            // Keep the clouds over the mountains and town, behind the porch and lantern.
            val dom = env.dominant
            c.save()
            c.concat(toWorld[dom])
            val sr = res(dom)
            rect.set(0f, 0f, far.width * sr.sample, far.height * sr.sample)
            c.drawBitmap(far, null, rect, maskPaint)
            c.restore()
            c.restoreToCount(layer)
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
        val bands = def.fogBands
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
        // Summer brings more fireflies, and they come out at dusk as well.
        val summer = env.season == Env.SUMMER
        val dusk = if (summer) env.weight(Env.SUNSET) * 0.9f else 0f
        val show = max(env.weight(Env.NIGHT), dusk) * (if (env.rainy || env.sky == Sky.SNOW) 0f else 1f)
        val count = if (summer) fireflies.size else 9
        if (show < 0.05f) return
        val area = def.fireflies
        c.save()
        c.concat(toWorld[Env.NIGHT])
        for ((n, f) in fireflies.withIndex()) {
            if (n >= count) break
            val bx = area.left + f.u * area.width()
            val by = area.top + f.v * area.height()
            val x = bx + sin(t * f.f1 + f.phase) * 34f + sin(t * f.f2 * 2.3f) * 8f
            val y = by + cos(t * f.f2 + f.phase) * 22f
            val pulse = (0.5f + 0.5f * sin(t * 2.4f * f.f2 * 4f + f.phase)).pow(2)
            fireflyPaint.alpha = (60 * pulse * show).toInt()
            c.drawCircle(x, y, 6f, fireflyPaint)
            fireflyPaint.alpha = (230 * pulse * show).toInt()
            c.drawCircle(x, y, 1.8f, fireflyPaint)
        }
        c.restore()
    }

    private fun newPetal(fromEdge: Boolean): Petal {
        val size = 2.2f + rnd.nextFloat() * 3.5f
        val p = Petal(
            x = 0f, y = 0f, vx = 0f, vy = 0f,
            rot = rnd.nextFloat() * 360f, spin = (rnd.nextFloat() - 0.5f) * 500f,
            size = size, color = petalColors[rnd.nextInt(petalColors.size)], phase = rnd.nextFloat() * 6.28f,
            // Small petals are light and fast; big ones lazier.
            speedMul = 0.45f + rnd.nextFloat() * 0.9f + (5.7f - size) * 0.08f,
            fall = 8f + rnd.nextFloat() * 45f,
            flutterF = 1.2f + rnd.nextFloat() * 3.5f,
            flutterA = 15f + rnd.nextFloat() * 55f,
            flip = rnd.nextFloat() * 6.28f, flipSpeed = 2f + rnd.nextFloat() * 7f,
            nextSwirl = rnd.nextFloat() * 8f,
        )
        if (fromEdge) resetPetal(p) else {
            p.x = vis.left + rnd.nextFloat() * vis.width()
            p.y = vis.top + rnd.nextFloat() * vis.height()
        }
        p.vx = env.windKmh * 2.4f * p.speedMul
        return p
    }

    private fun resetPetal(p: Petal) {
        // Mostly in from the left (where the wisteria hangs), sometimes drifting down from above.
        if (rnd.nextFloat() < 0.7f) {
            p.x = vis.left - 10f - rnd.nextFloat() * 120f
            p.y = if (rnd.nextFloat() < 0.6f) rnd.nextFloat() * 1200f else rnd.nextFloat() * WORLD_H
        } else {
            p.x = vis.left + rnd.nextFloat() * vis.width() * 0.7f
            p.y = vis.top - 10f - rnd.nextFloat() * 60f
        }
        p.vx = env.windKmh * 1.5f * p.speedMul
        p.vy = p.fall
        p.swirl = 0f
    }

    private fun drawPetals(c: Canvas) {
        for (p in petals) {
            petalPaint.color = p.color
            petalPaint.alpha = 220
            c.save()
            c.rotate(p.rot, p.x, p.y)
            // Tumbling: the petal turns edge-on and back as it flips over.
            val w = p.size * (0.2f + 0.8f * abs(cos(p.flip)))
            rect.set(p.x - w, p.y - p.size * 0.5f, p.x + w, p.y + p.size * 0.5f)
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
        for (f in flakes) {
            snowPaint.alpha = (150 + f.r * 25).toInt().coerceAtMost(240)
            c.drawCircle(f.x, f.y, f.r, snowPaint)
        }
    }

    private val steamDot: Bitmap by lazy {
        val b = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(24f, 24f, 24f, intArrayOf(0xCCFFFFFF.toInt(), 0x55FFFFFF, 0x00FFFFFF), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        }
        Canvas(b).drawCircle(24f, 24f, 24f, p)
        b
    }
    private val steamPaint = Paint(Paint.FILTER_BITMAP_FLAG)

    /** Soft curls of steam rising from the coffee mug. */
    private fun drawSteam(c: Canvas) {
        val s = def.steam ?: return
        c.save()
        c.concat(toWorld[env.dominant])
        val wind = env.windKmh * 0.6f
        for (i in 0 until 14) {
            val period = 3.2f + (i % 3) * 0.5f
            val age = ((t + i * 0.37f) % period) / period          // 0 at the cup, 1 gone
            val y = s[1] - age * 85f
            val x = s[0] + sin(age * 7f + i * 1.7f + t * 0.8f) * (3f + age * 10f) + age * age * wind + ((i % 3) - 1) * 4f
            val r = 4f + age * 13f
            val fade = (if (age < 0.15f) age / 0.15f else 1f) * (1f - age)
            steamPaint.alpha = (110 * fade * (0.7f + 0.3f * (1f - env.dayness))).toInt()
            rect.set(x - r, y - r, x + r, y + r)
            c.drawBitmap(steamDot, null, rect, steamPaint)
        }
        c.restore()
    }

    // ---------------------------------------------------- little living details

    // Parts of the painting that sway in place (banners, cloth, boats, the parrot), bent with a mesh.
    private var wobFor = -1
    private val wobBmps = HashMap<Int, Bitmap>()
    private val wobPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val wobVerts = FloatArray((WOB_N + 1) * (WOB_N + 1) * 2)

    private fun wobBitmap(k: Int, i: Int, w: FloatArray): Bitmap? {
        if (wobFor != def.id) { wobFor = def.id; wobBmps.clear() }
        val key = k * 100 + i
        wobBmps[key]?.let { return it }
        return try {
            val r = res(k)
            val s = r.sample
            val x = (w[0] / s).toInt().coerceIn(0, r.bmp.width - 2)
            val y = (w[1] / s).toInt().coerceIn(0, r.bmp.height - 2)
            val ww = ((w[2] - w[0]) / s).toInt().coerceIn(1, r.bmp.width - x)
            val hh = ((w[3] - w[1]) / s).toInt().coerceIn(1, r.bmp.height - y)
            Bitmap.createBitmap(r.bmp, x, y, ww, hh).also { wobBmps[key] = it }
        } catch (e: Throwable) {
            null
        }
    }

    private fun drawWobble(c: Canvas) {
        if (def.wobble.isEmpty()) return
        c.save()
        c.concat(toWorld[env.dominant])
        for ((i, w) in def.wobble.withIndex()) {
            val x0 = w[0]; val y0 = w[1]; val x1 = w[2]; val y1 = w[3]
            val kind = w[4].toInt(); val amp = w[5]; val sp = w[6]
            val ph = i * 1.9f
            // a gust now and then makes things move a little more
            val gust = 1f + 0.25f * (env.windKmh / 30f).coerceIn(0f, 1f) + 0.35f * max(0f, sin(t * 0.21f + ph))
            var n = 0
            for (gy in 0..WOB_N) for (gx in 0..WOB_N) {
                val u = gx.toFloat() / WOB_N; val v = gy.toFloat() / WOB_N
                var x = x0 + (x1 - x0) * u
                var y = y0 + (y1 - y0) * v
                // the rim stays put so nothing tears away from the painting around it
                val edge = (min(min(u, 1f - u), min(v, 1f - v)) * 4f).coerceIn(0f, 1f)
                when (kind) {
                    0 -> {
                        val f = v.pow(1.3f)
                        x += amp * gust * f * sin(t * sp + v * 3.2f + u * 1.5f + ph)
                        y += amp * 0.3f * gust * f * sin(t * sp * 1.3f + u * 4f + ph)
                    }
                    1 -> {
                        val px = w[7]; val py = w[8]
                        var deg = amp * (0.7f * sin(t * sp + ph) + 0.3f * sin(t * sp * 2.3f))
                        val tick = t % 7f
                        if (tick < 0.5f) deg += amp * sin(tick / 0.5f * 6.2832f)   // a quick head tilt
                        val a = Math.toRadians((deg * edge).toDouble())
                        val ca = cos(a).toFloat(); val sa = sin(a).toFloat()
                        val dx = x - px; val dy = y - py
                        x = px + dx * ca - dy * sa
                        y = py + dx * sa + dy * ca
                    }
                    else -> {
                        y += amp * edge * sin(t * sp + ph)
                        x += amp * 0.4f * edge * sin(t * sp * 0.5f + ph) * (v - 0.5f)
                    }
                }
                wobVerts[n++] = x; wobVerts[n++] = y
            }
            wobBitmap(env.kfFrom, i, w)?.let {
                wobPaint.alpha = 255
                c.drawBitmapMesh(it, WOB_N, WOB_N, wobVerts, 0, null, 0, wobPaint)
            }
            if (env.kfTo != env.kfFrom && env.kfMix > 0.002f) wobBitmap(env.kfTo, i, w)?.let {
                wobPaint.alpha = (255 * env.kfMix).toInt()
                c.drawBitmapMesh(it, WOB_N, WOB_N, wobVerts, 0, null, 0, wobPaint)
            }
        }
        c.restore()
    }

    // Sparks drifting up from fires and braziers.
    private val emberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD) }

    private fun drawEmbers(c: Canvas) {
        val e = def.embers ?: return
        val lit = Keyframes.all[env.kfFrom].lit * (1f - env.kfMix) + Keyframes.all[env.kfTo].lit * env.kfMix
        val vis = 0.45f + 0.55f * lit
        c.save()
        c.concat(toWorld[env.dominant])
        val wind = env.windKmh * 0.8f
        var p = 0
        while (p + 2 < e.size) {
            val fx = e[p]; val fy = e[p + 1]; val spread = e[p + 2]
            val count = if (spread > 40f) 14 else 6
            for (i in 0 until count) {
                val seed = p * 31 + i * 7
                val period = 2.2f + hash(seed) * 2.5f
                val age = ((t + hash(seed + 1) * period) % period) / period
                val x0 = fx + (hash(seed + 2) - 0.5f) * spread
                val rise = if (spread > 40f) 260f else 70f + hash(seed + 3) * 40f
                val x = x0 + sin(age * 9f + i) * 4f + age * wind
                val y = fy - age * rise
                val tw = 0.6f + 0.4f * sin(t * 13f + i * 2.1f)
                val a = (if (age < 0.1f) age / 0.1f else 1f) * (1f - age) * tw * vis
                emberPaint.color = if (hash(seed + 4) < 0.5f) 0xFFFFB347.toInt() else 0xFFFF7A2E.toInt()
                emberPaint.alpha = (230 * a).toInt()
                c.drawCircle(x, y, 1.2f + 1.3f * (1f - age), emberPaint)
            }
            p += 3
        }
        c.restore()
    }

    /** Extras that live in front of the painting: the owl, sky lanterns, the wisp. */
    private fun drawFrontExtras(c: Canvas) {
        val night = env.weight(Env.NIGHT); val dusk = env.weight(Env.SUNSET)
        val evening = (night + dusk * 0.8f).coerceIn(0f, 1f)
        val owlOn = "owl" in extrasOn && def.id == Keyframes.GREEK_ID
        val lantOn = "lanterns" in extrasOn && (def.id == Keyframes.PIRATE_ID || def.id == Keyframes.NEON_ID)
        val wispOn = "wisp" in extrasOn && def.id == Keyframes.WASTELAND_ID
        if (!owlOn && !lantOn && !wispOn) return
        c.save()
        c.concat(toWorld[env.dominant])
        if (owlOn) extras.owl(c, t, ((evening - 0.15f) / 0.5f).coerceIn(0f, 1f))
        if (lantOn) {
            val vis = ((evening - 0.15f) / 0.5f).coerceIn(0f, 1f)
            if (def.id == Keyframes.PIRATE_ID) extras.lanterns(c, t, 380f, 900f, 860f, 260f, vis, env.windKmh)
            else extras.lanterns(c, t, 300f, 900f, 720f, 140f, vis, env.windKmh)
        }
        if (wispOn) extras.wisp(c, t, 0.45f + 0.55f * night)
        c.restore()
    }

    // A flock of birds crossing the sky now and then, behind the land.
    private val birdPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 2.2f; strokeCap = Paint.Cap.ROUND; color = 0xFF1A1420.toInt()
    }
    private val birdPath = Path()

    private fun drawBirds(c: Canvas, dom: Int) {
        val b = def.birds ?: return
        if ("birds" !in extrasOn) return
        val night = env.weight(Env.NIGHT)
        if (night > 0.7f) return
        val cycle = 55f
        val n = (t / cycle).toInt()
        val u = (t % cycle) / 22f            // crossing takes 22 s, then the sky is empty a while
        if (u > 1f) return
        val ltr = hash(n * 3 + def.id) < 0.5f
        val baseY = b[2] + (b[3] - b[2]) * hash(n * 5 + 1)
        val span = b[1] - b[0] + 160f
        val lead = if (ltr) b[0] - 80f + u * span else b[1] + 80f - u * span
        val flock = 4 + (hash(n * 7 + 2) * 5).toInt()
        c.save()
        c.concat(toWorld[dom])
        birdPaint.alpha = (200 * (1f - night / 0.7f)).toInt()
        for (i in 0 until flock) {
            // a loose V that keeps shifting a little
            val row = (i + 1) / 2
            val side = if (i % 2 == 0) 1f else -1f
            val bx = lead - (if (ltr) 1f else -1f) * row * 22f + sin(t * 0.7f + i) * 4f
            val by = baseY + side * row * 13f + sin(t * 0.9f + i * 1.3f) * 3f
            val flap = sin(t * 7f + i * 1.7f)
            val sz = 7f + hash(i + n) * 3f
            birdPath.reset()
            birdPath.moveTo(bx - sz, by - flap * sz * 0.6f)
            birdPath.quadTo(bx - sz * 0.4f, by - sz * 0.3f, bx, by)
            birdPath.quadTo(bx + sz * 0.4f, by - sz * 0.3f, bx + sz, by - flap * sz * 0.6f)
            c.drawPath(birdPath, birdPaint)
        }
        c.restore()
    }

    // Moving neon: light chases along signs, flickers, buzzing tubes, a glitchy hologram.
    private var fxFor = -1
    private var fxBmps: List<Bitmap?> = emptyList()
    private val fxAdd = Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD) }
    private val fxDark = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = android.graphics.PorterDuffColorFilter(Color.BLACK, PorterDuff.Mode.SRC_IN)
    }
    private val scanPaint = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD) }

    private fun fxSprites(): List<Bitmap?> {
        if (fxFor != def.id) {
            fxFor = def.id
            fxBmps = def.fx.indices.map { i ->
                try { loadAsset("${def.prefix}fx$i.png") } catch (e: Throwable) { null }
            }
        }
        return fxBmps
    }

    /** 0..1 that hashes whole steps of [x]: steady within a step, random between steps. */
    private fun hash(x: Int): Float {
        var h = x * 374761393 + 668265263
        h = (h xor (h ushr 13)) * 1274126177
        return ((h xor (h ushr 16)) and 0xFFFF) / 65535f
    }

    private fun drawNeonFx(c: Canvas) {
        if (def.fx.isEmpty()) return
        val bmps = fxSprites()
        val lit = Keyframes.all[env.kfFrom].lit * (1f - env.kfMix) + Keyframes.all[env.kfTo].lit * env.kfMix
        val glow = 0.35f + 0.65f * lit
        c.save()
        c.concat(toWorld[env.dominant])
        for ((i, r) in def.fx.withIndex()) {
            val b = bmps.getOrNull(i) ?: continue
            val x0 = r[0]; val y0 = r[1]; val x1 = r[2]; val y1 = r[3]
            rect.set(x0, y0, x1, y1)
            when (r[4].toInt()) {
                0, 2 -> {
                    // A soft band of light that runs along the sign, then a pause.
                    val down = r[4].toInt() == 0
                    val len = if (down) y1 - y0 else x1 - x0
                    val u = (t * (if (down) 0.28f else 0.22f) + i * 0.37f) % 1.5f   // > 1: resting
                    // The tubes rest a little dimmer, so the running light stands out.
                    fxDark.alpha = (255 * 0.42f * glow).toInt()
                    c.drawBitmap(b, null, rect, fxDark)
                    if (u < 1.15f) {
                        val p = (if (down) y0 else x0) + (u - 0.075f) * len
                        val half = len * (if (down) 0.11f else 0.08f)
                        for (s in 0 until 4) {
                            val h = half * (1f - s * 0.22f)
                            c.save()
                            if (down) c.clipRect(x0, p - h, x1, p + h) else c.clipRect(p - h, y0, p + h, y1)
                            fxAdd.alpha = (255 * glow * 0.3f).toInt()
                            c.drawBitmap(b, null, rect, fxAdd)
                            c.restore()
                        }
                    }
                }
                1 -> {
                    // Mostly steady, with a stutter now and then like a failing tube.
                    val step = (t * 14f).toInt()
                    val burst = hash(step / 50 + i * 97) < 0.35f && (step % 50) < 9
                    val off = burst && hash(step + i * 13) < 0.55f
                    if (off) {
                        fxDark.alpha = (255 * 0.7f).toInt()
                        c.drawBitmap(b, null, rect, fxDark)
                    } else {
                        fxAdd.alpha = (255 * glow * (0.12f + 0.08f * sin(t * 3.3f + i))).toInt()
                        c.drawBitmap(b, null, rect, fxAdd)
                    }
                }
                3 -> {
                    // A buzzing hum, and once in a while a quick dim.
                    val step = (t * 20f).toInt()
                    val dip = hash(step / 3 + i * 31) < 0.04f
                    if (dip) {
                        fxDark.alpha = (255 * 0.5f).toInt()
                        c.drawBitmap(b, null, rect, fxDark)
                    } else {
                        fxAdd.alpha = (255 * glow * (0.12f + 0.07f * sin(t * 37f + i) * sin(t * 1.3f))).toInt()
                        c.drawBitmap(b, null, rect, fxAdd)
                    }
                }
                4 -> {
                    // A scan line sweeps down; now and then the picture jumps sideways.
                    val step = (t * 12f).toInt()
                    val glitch = hash(step + 4001) < 0.05f
                    fxAdd.alpha = (255 * glow * (0.10f + 0.05f * sin(t * 5f))).toInt()
                    if (glitch) {
                        val dx = (hash(step + 77) - 0.5f) * 10f
                        val gy = y0 + hash(step + 5) * (y1 - y0) * 0.8f
                        c.save()
                        c.clipRect(x0, gy, x1, gy + (y1 - y0) * 0.2f)
                        rect.offset(dx, 0f)
                        fxAdd.alpha = (255 * glow * 0.5f).toInt()
                        c.drawBitmap(b, null, rect, fxAdd)
                        rect.offset(-dx, 0f)
                        c.restore()
                    } else {
                        c.drawBitmap(b, null, rect, fxAdd)
                    }
                    val sy = y0 + ((t * 0.3f) % 1.3f) * (y1 - y0)
                    if (sy < y1) {
                        scanPaint.shader = LinearGradient(0f, sy - 10f, 0f, sy + 2f,
                            intArrayOf(0x0000E5FF, 0x5500E5FF, 0x0000E5FF), floatArrayOf(0f, 0.8f, 1f), Shader.TileMode.CLAMP)
                        scanPaint.alpha = (255 * glow).toInt()
                        c.drawRect(x0 + 4f, sy - 10f, x1 - 4f, sy + 2f, scanPaint)
                    }
                }
            }
        }
        c.restore()
    }

    // A tail that swishes (the neon cat): the four time-of-day cut-outs, bent with a mesh.
    private var tailFor = -1
    private var tailBmps: List<Bitmap>? = null
    private val tailPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val tailVerts = FloatArray((TAIL_MX + 1) * (TAIL_MY + 1) * 2)

    private fun tailSprites(): List<Bitmap>? {
        if (tailFor != def.id) {
            tailFor = def.id
            tailBmps = try {
                val strip = loadAsset("${def.prefix}tail.png")
                val w = strip.width / 4
                List(4) { Bitmap.createBitmap(strip, it * w, 0, w, strip.height) }
            } catch (e: Throwable) {
                null
            }
        }
        return tailBmps
    }

    private fun drawTail(c: Canvas) {
        val tl = def.tail ?: return
        val bmps = tailSprites() ?: return
        val x0 = tl[0]; val y0 = tl[1]; val w = tl[2]; val h = tl[3]
        val px = tl[4]; val py = tl[5]; val amp = tl[6]
        // A lazy sway, and every few seconds a quick flick of the tip.
        var deg = amp * (0.6f * sin(t * 1.2f) + 0.4f * sin(t * 2.7f + 1.3f))
        val ph = t % 6.5f
        if (ph < 0.9f) deg += amp * 1.2f * sin(ph / 0.9f * 6.2832f)
        // How far the tip is from the root: the furthest corner of the sprite.
        var reach = 1f
        for (cx in floatArrayOf(x0, x0 + w)) for (cy in floatArrayOf(y0, y0 + h)) reach = max(reach, hypot(cx - px, cy - py))
        var i = 0
        for (gy in 0..TAIL_MY) for (gx in 0..TAIL_MX) {
            val x = x0 + w * gx / TAIL_MX
            val y = y0 + h * gy / TAIL_MY
            // The root stays on the body; the further along the tail, the more it bends.
            val f = (hypot(x - px, y - py) / reach).coerceIn(0f, 1f)
            val a = Math.toRadians((deg * f.pow(1.4f)).toDouble())
            val ca = cos(a).toFloat(); val sa = sin(a).toFloat()
            tailVerts[i++] = px + (x - px) * ca - (y - py) * sa
            tailVerts[i++] = py + (x - px) * sa + (y - py) * ca
        }
        c.save()
        c.concat(toWorld[env.dominant])
        tailPaint.alpha = 255
        c.drawBitmapMesh(bmps[env.kfFrom], TAIL_MX, TAIL_MY, tailVerts, 0, null, 0, tailPaint)
        if (env.kfTo != env.kfFrom && env.kfMix > 0.002f) {
            tailPaint.alpha = (255 * env.kfMix).toInt()
            c.drawBitmapMesh(bmps[env.kfTo], TAIL_MX, TAIL_MY, tailVerts, 0, null, 0, tailPaint)
        }
        c.restore()
    }

    // ------------------------------------------------------------ environment

    private fun applyEnv() {
        val e = env
        val d = e.dayness
        val tw = e.twilight

        // Drop paintings that are not showing, so only two are ever in memory.
        Cache.keep(def, e.kfFrom, e.kfTo)
        baseDirty = true

        // The paintings carry the time of day; bad weather greys and darkens them.
        val desat = when (e.sky) {
            Sky.PARTLY -> 0.05f; Sky.CLOUDY -> 0.25f; Sky.FOG -> 0.35f; Sky.DRIZZLE -> 0.25f
            Sky.RAIN -> 0.35f; Sky.SNOW -> 0.3f; Sky.STORM -> 0.45f; else -> 0f
        }
        val bright = when (e.sky) {
            Sky.CLOUDY -> 0.9f; Sky.DRIZZLE -> 0.88f; Sky.RAIN -> 0.8f; Sky.STORM -> 0.68f
            Sky.FOG -> 0.97f; Sky.SNOW -> 1.03f; else -> 1f
        }
        val cool = if (e.sky == Sky.SNOW) 10f else 0f
        // Temperature: cold cools and slightly greys the colours, heat warms them.
        val cold = e.cold; val hot = e.hot
        val cm = ColorMatrix().apply { setSaturation(1f - desat - cold * 0.1f) }
        val rK = bright * (1f - 0.07f * cold + 0.06f * hot)
        val gK = bright * (1f - 0.01f * cold + 0.02f * hot)
        val bK = bright * (1f + 0.06f * cold - 0.09f * hot)
        cm.postConcat(
            ColorMatrix(
                floatArrayOf(
                    rK, 0f, 0f, 0f, 0f,
                    0f, gK, 0f, 0f, cool * 0.5f,
                    0f, 0f, bK, 0f, cool,
                    0f, 0f, 0f, 1f, 0f,
                )
            )
        )
        bgPaint.colorFilter = ColorMatrixColorFilter(cm)

        // A grey wash over a daytime sky when it is overcast.
        dayTint.shader = LinearGradient(0f, 0f, 0f, 700f, 0xFF8E8FB0.toInt(), 0xFFCFC8DE.toInt(), Shader.TileMode.CLAMP)
        dayTint.alpha = (255 * d * when (e.sky) {
            Sky.CLOUDY, Sky.SNOW -> 0.45f; Sky.FOG, Sky.DRIZZLE -> 0.5f; Sky.RAIN -> 0.55f; Sky.STORM -> 0.6f; else -> 0f
        }).toInt()
        nightDim.color = 0xFF0A0920.toInt()
        nightDim.alpha = (255 * (1f - d) * when (e.sky) {
            Sky.STORM -> 0.35f; Sky.RAIN -> 0.22f; Sky.DRIZZLE -> 0.15f; Sky.CLOUDY -> 0.12f; else -> 0f
        }).toInt()

        // Clouds: moonlit lavender at night, white by day, warm at sunset, darker in storms.
        val night = 0xFF9C9CD8.toInt()
        val day = 0xFFF4F0FF.toInt()
        val warm = if (e.morning) 0xFFF5C0A8.toInt() else 0xFFF0A898.toInt()
        var tint = lerpColor(lerpColor(night, day, d), warm, tw * 0.6f)
        val shade = when (e.sky) { Sky.STORM -> 0.55f; Sky.RAIN -> 0.7f; Sky.DRIZZLE, Sky.CLOUDY -> 0.8f; else -> 1f }
        tint = scaleColor(tint, shade)
        cloudPaint.colorFilter = LightingColorFilter(tint, 0)
        fogPaint.colorFilter = LightingColorFilter(scaleColor(tint, 1.05f), 0)

        val (count, alpha) = when (e.sky) {
            Sky.CLEAR -> 0 to 0.35f; Sky.PARTLY -> 4 to 0.75f; Sky.CLOUDY -> 8 to 0.92f; Sky.FOG -> 5 to 0.55f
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
        // A few soft, quicker wisps cross in front of the castle and cliffs.
        val frontCount = if (!def.frontClouds) 0 else when (e.sky) {
            Sky.CLEAR -> 0; Sky.PARTLY -> 2; Sky.CLOUDY, Sky.DRIZZLE, Sky.SNOW -> 3; Sky.FOG, Sky.RAIN -> 4; Sky.STORM -> 4
        }
        val frontAlpha = if (e.sky == Sky.FOG) 0.5f else 0.66f
        if (frontClouds.size != frontCount) {
            frontClouds.clear()
            repeat(frontCount) { i ->
                val scale = (if (def.farMask) 0.8f else 1.3f) + rnd.nextFloat() * 0.9f
                frontClouds.add(
                    Cloud(
                        x = vis.left - 300f + rnd.nextFloat() * (vis.width() + 300f),
                        y = def.frontY0 + (i.toFloat() / max(1, frontCount)) * def.frontSpan + rnd.nextFloat() * 60f,
                        scale = scale, depth = 1.25f + rnd.nextFloat() * 0.4f,
                        kind = rnd.nextInt(clouds.size), alpha = frontAlpha * (0.7f + rnd.nextFloat() * 0.3f),
                    )
                )
            }
        }
        resetParticles()
    }

    private var particleKey = ""

    private fun resetParticles() {
        val key = "${env.sky}-${env.intensity}-${vis}"
        if (key == particleKey) return
        particleKey = key
        drops.clear(); flakes.clear(); ripples.clear()
        if (env.rainy) {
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
            repeat(10) { ripples.add(Ripple(rnd.nextInt(2), rnd.nextFloat(), rnd.nextFloat(), rnd.nextFloat() * 1.2f, 0.9f + rnd.nextFloat() * 0.5f)) }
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

    // ------------------------------------------------------------- sun & moon

    private val moonSprite = loadAsset("moon_sprite.png")
    private val moonShade = Bitmap.createBitmap(moonSprite.width, moonSprite.height, Bitmap.Config.ARGB_8888)
    private var shadePhase = -1.0
    private var shadeSouth = false
    private val sunPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val moonGlow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val twiPaint = Paint()
    private val moonPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

    /** Where the sun or moon is on its arc across the sky: 0 rising on the left, 1 setting on the right. */
    private fun arc(u: Float, out: FloatArray) {
        val a = (u - 0.5f) * PI.toFloat()
        out[0] = def.arcCx + def.arcW * sin(a)
        out[1] = def.arcHorizon - def.arcH * cos(a)
    }

    private fun cloudiness() = when (env.sky) {
        Sky.CLEAR -> 0f; Sky.PARTLY -> 0.25f; Sky.CLOUDY, Sky.FOG -> 0.75f; else -> 0.9f
    }

    private fun drawTwilight(c: Canvas) {
        // Pink dawn and purple-rose dusk low in the sky.
        val dawn = env.dawn
        val dusk = env.dusk
        if (dawn > 0.02f) {
            twiPaint.shader = LinearGradient(0f, 0f, 0f, def.skyRows, 0x003A3A90, 0xFFF6A99A.toInt(), Shader.TileMode.CLAMP)
            twiPaint.alpha = (255 * 0.5f * dawn).toInt()
            c.drawRect(0f, 0f, Keyframes.W, def.skyRows, twiPaint)
        }
        if (dusk > 0.02f) {
            twiPaint.shader = LinearGradient(0f, 0f, 0f, def.skyRows, 0xFF2E2470.toInt(), 0xFFE36E8E.toInt(), Shader.TileMode.CLAMP)
            twiPaint.alpha = (255 * 0.45f * dusk).toInt()
            c.drawRect(0f, 0f, Keyframes.W, def.skyRows, twiPaint)
        }
    }

    private fun drawSun(c: Canvas) {
        val u = env.sunU
        if (u < -0.06f || u > 1.06f) return
        arc(u, pts)
        val x = pts[0]; val y = pts[1]
        val high = sin(u.coerceIn(0f, 1f) * PI.toFloat())   // 0 at the horizon, 1 at midday
        val k = kotlin.math.sqrt(high)
        val core = lerpColor(0xFFFF9E50.toInt(), 0xFFFFF7DC.toInt(), k)
        val glow = lerpColor(0xFFFF7A3A.toInt(), 0xFFFFF0C0.toInt(), k)
        val hidden = 1f - 0.85f * cloudiness()
        // A wide warm glow, stronger when the sun is low.
        val gr = 170f + 130f * (1f - high)
        sunPaint.shader = RadialGradient(x, y, gr, intArrayOf(glow and 0x00FFFFFF or (0x99 shl 24), glow and 0x00FFFFFF), null, Shader.TileMode.CLAMP)
        sunPaint.alpha = (255 * hidden * (0.55f + 0.35f * (1f - high))).toInt()
        c.drawCircle(x, y, gr, sunPaint)
        sunPaint.shader = RadialGradient(x, y, 34f, intArrayOf(0xFFFFFFFF.toInt(), core, core and 0x00FFFFFF), floatArrayOf(0f, 0.75f, 1f), Shader.TileMode.CLAMP)
        sunPaint.alpha = (255 * hidden).toInt()
        c.drawCircle(x, y, 34f, sunPaint)
    }

    private val fixedShade = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(225, 6, 8, 26)
        maskFilter = BlurMaskFilter(4f, BlurMaskFilter.Blur.NORMAL)
    }

    /** A moon painted into the picture: it stays put and its dark side follows the real phase. */
    private fun drawFixedMoon(c: Canvas, m: FloatArray) {
        c.save()
        c.concat(toWorld[env.dominant])
        val path = phasePath(m[0], m[1], m[2] + 1.5f)
        fixedShade.alpha = (225 * (0.55f + 0.45f * (1f - env.dayness))).toInt()
        c.drawPath(path, fixedShade)
        c.restore()
    }

    /** The unlit part of a moon disc at ([cx], [cy]) for tonight's phase. */
    private fun phasePath(cx: Float, cy: Float, rad: Float): Path {
        var p = env.moon.phase
        var mirror = false
        if (p > 0.5) { p = 1.0 - p; mirror = true }
        if (env.southern) mirror = !mirror
        val e = (rad * cos(2 * PI * p)).toFloat()
        val path = Path()
        path.moveTo(cx, cy - rad)
        path.arcTo(RectF(cx - rad, cy - rad, cx + rad, cy + rad), 270f, -180f)
        val ae = abs(e).coerceAtLeast(0.5f)
        path.arcTo(RectF(cx - ae, cy - rad, cx + ae, cy + rad), 90f, if (e >= 0f) -180f else 180f)
        path.close()
        if (mirror) path.transform(Matrix().apply { setScale(-1f, 1f, cx, cy) })
        return path
    }

    private fun drawMoon(c: Canvas) {
        if (def.fixedMoon != null) return
        val u = env.moonU
        if (u < -0.06f || u > 1.06f) return
        if (abs(env.moon.phase - shadePhase) > 0.002 || env.southern != shadeSouth) rebuildMoonShade()
        arc(u, pts)
        val x = pts[0]; val y = pts[1]
        val r = def.moonR
        // Bright at night, a pale ghost by day.
        val strength = (0.4f + 0.6f * (1f - env.dayness)) * (1f - 0.7f * cloudiness())
        val illum = env.moon.illumination.toFloat()
        moonGlow.shader = RadialGradient(x, y, r * 2.3f, intArrayOf(0x66FFE8C0, 0x00FFE8C0), null, Shader.TileMode.CLAMP)
        moonGlow.alpha = (255 * strength * illum * (1f - env.dayness)).toInt()
        c.drawCircle(x, y, r * 2.3f, moonGlow)
        val half = r * moonSprite.width / (2f * MOON_SPRITE_R)
        rect.set(x - half, y - half, x + half, y + half)
        moonPaint.alpha = (255 * strength).toInt()
        // The shaded moon, its dark side solid black.
        c.drawBitmap(moonShade, null, rect, moonPaint)
    }

    private fun rebuildMoonShade() {
        val mask = moonSprite
        val phase = env.moon.phase
        shadePhase = phase
        shadeSouth = env.southern
        val bmp = moonShade
        bmp.eraseColor(Color.TRANSPARENT)
        val c = Canvas(bmp)
        val cx = mask.width / 2f
        val cy = mask.height / 2f
        val rad = MOON_SPRITE_R + 2f
        // Draw the dark part for a waxing moon (lit on the right), then mirror
        // it for a waning moon, and again for the southern hemisphere.
        var p = phase
        var mirror = false
        if (p > 0.5) { p = 1.0 - p; mirror = true }
        if (env.southern) mirror = !mirror
        val e = (rad * cos(2 * PI * p)).toFloat()
        val path = Path()
        path.moveTo(cx, cy - rad)
        path.arcTo(RectF(cx - rad, cy - rad, cx + rad, cy + rad), 270f, -180f)
        val ae = abs(e).coerceAtLeast(0.5f)
        path.arcTo(RectF(cx - ae, cy - rad, cx + ae, cy + rad), 90f, if (e >= 0f) -180f else 180f)
        path.close()
        if (mirror) path.transform(Matrix().apply { setScale(-1f, 1f, cx, cy) })
        c.drawBitmap(mask, 0f, 0f, null)
        // The unlit part is solid black inside the disc, with a soft terminator line.
        val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(255, 4, 3, 10)
            maskFilter = BlurMaskFilter(3f, BlurMaskFilter.Blur.NORMAL)
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
        }
        c.drawPath(path, shadow)
    }


    private fun pickStars(kf: Keyframe, r0: Res) {
        val sky = r0.sky
        val r = Random(11)
        var tries = 0
        while (stars.size < 46 && tries < 3000) {
            tries++
            val x = 100f + r.nextFloat() * (kf.w - 105f)
            val y = 15f + r.nextFloat() * (def.skyRows - 60f)
            val a = Color.alpha(sky.getPixel((x / r0.sample).toInt().coerceIn(0, sky.width - 1), (y / r0.sample).toInt().coerceIn(0, sky.height - 1)))
            if (a < 220) continue
            stars.add(Star(x, y, 1.5f + r.nextFloat() * 3.5f, 0.6f + r.nextFloat() * 1.8f, r.nextFloat() * 6.28f))
        }
    }

    private fun makeBolt() {
        bolt.reset()
        var x = vis.left + 150f + rnd.nextFloat() * (vis.width() - 250f)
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

    private fun loadAsset(name: String): Bitmap = Cache.load(ctx, name, 1)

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

    /** Pictures for one painting. [sample] is 2 when memory was short and they were loaded at half size. */
    class Res(val bmp: Bitmap, val sky: Bitmap, val lights: Bitmap?, val moonMask: Bitmap?, val sample: Float, val far: Bitmap? = null) {
        var moonShade: Bitmap? = null
        var shadePhase = -1.0
        var shadeSouth = false
    }

    /**
     * One shared copy of each painting for the whole app, so the home screen,
     * lock screen and wallpaper preview do not each load their own.
     */
    object Cache {
        /** Paintings by (scene id, time of day). */
        private val res = HashMap<Int, Res>()
        private val wanted = HashMap<Int, Long>()
        private var halfSize = false

        private fun key(d: SceneDef, k: Int) = d.id * 10 + k

        @Synchronized
        fun get(ctx: Context, d: SceneDef, k: Int): Res {
            val key = key(d, k)
            wanted[key] = SystemClock.elapsedRealtime()
            res[key]?.let { return it }
            val kf = Keyframes.all[k]
            val r = try {
                build(ctx, d, kf, if (halfSize) 2 else 1)
            } catch (e: OutOfMemoryError) {
                // Free what we can and try again at half size.
                trim(keep = setOf(key))
                halfSize = true
                System.gc()
                build(ctx, d, kf, 2)
            }
            res[key] = r
            return r
        }

        // The sky mask, lights and masks are the same for every time of day, so they are shared.
        private val shared = HashMap<String, Bitmap>()

        private fun sharedFile(ctx: Context, name: String, sample: Int): Bitmap =
            shared.getOrPut("$name@$sample") { load(ctx, name, sample) }

        private fun build(ctx: Context, d: SceneDef, kf: Keyframe, sample: Int) = Res(
            bmp = load(ctx, kf.file(d), sample),
            sky = sharedFile(ctx, "${d.prefix}sky.png", sample),
            lights = sharedFile(ctx, "${d.prefix}lights.png", sample),
            moonMask = null,
            sample = sample.toFloat(),
            far = if (d.farMask) sharedFile(ctx, "${d.prefix}far.png", sample) else null,
        )

        /** Forget paintings that no scene has asked for in the last few seconds. */
        @Synchronized
        fun keep(d: SceneDef, a: Int, b: Int) {
            val now = SystemClock.elapsedRealtime()
            wanted[key(d, a)] = now; wanted[key(d, b)] = now
            res.keys.filter { now - (wanted[it] ?: 0L) > 5000L }.forEach { res.remove(it) }
            // Drop the other painting's masks once none of its pictures are kept.
            val ids = res.keys.map { it / 10 }.toSet() + d.id
            val prefixes = ids.map { Keyframes.byId(it).prefix }
            val masks = listOf("sky.png@", "lights.png@", "far.png@")
            shared.keys.filter { k -> prefixes.none { p -> k.startsWith(p) && masks.any { m -> k.substring(p.length).startsWith(m) } } }.forEach { shared.remove(it) }
        }

        @Synchronized
        fun trim(keep: Set<Int> = emptySet()) {
            res.keys.filter { it !in keep }.forEach { res.remove(it) }
            if (res.isEmpty()) { shared.clear(); wanted.clear() }
        }

        fun load(ctx: Context, name: String, sample: Int): Bitmap =
            ctx.assets.open(name).use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply {
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                    inScaled = false
                    inSampleSize = sample
                }) ?: throw IllegalStateException("Could not read $name")
            }
    }

    companion object {
        const val WORLD_H = 1672f
        // The path the sun and moon take across the sky, in painting pixels.
        const val MOON_SPRITE_R = 138.5f
        const val CLOUD_W = 360f
        private const val TAIL_MX = 8
        private const val TAIL_MY = 4
        private const val WOB_N = 10
    }
}
