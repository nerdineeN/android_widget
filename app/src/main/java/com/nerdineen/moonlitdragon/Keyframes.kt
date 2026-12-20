package com.nerdineen.moonlitdragon

import android.graphics.RectF

/** One time-of-day version of the painting. All four share the same layout. */
class Keyframe(
    val name: String,
    /** How brightly the windows and lanterns glow, 0..1. */
    val lit: Float,
    val glintColor: Int,
    val hasMoon: Boolean = false,
) {
    private val d get() = Keyframes.def
    val w get() = Keyframes.W
    val h get() = Keyframes.H
    val skyRows get() = d.skyRows
    val moon: MoonSpot? get() = null
    val lightsX0 get() = d.lightsX0
    val lightsY0 get() = d.lightsY0
    val hasLights get() = true
    val falls get() = d.falls
    val lanterns get() = d.lanterns
    val water get() = d.water
    val reflect get() = d.reflect
    val fireflyArea get() = d.fireflies
    /** Asset file names for this painting in the chosen scene. */
    val file get() = "${d.prefix}kf_$name.jpg"
}

class MoonSpot(val cx: Float, val cy: Float, val r: Float, val x0: Float, val y0: Float)

/**
 * One painting the wallpaper can show, with where its sky, lights and water are,
 * in its own pixels. Both paintings are 941 x 1672.
 */
class SceneDef(
    val id: Int,
    val prefix: String,
    val skyRows: Float,
    val lightsX0: Float,
    val lightsY0: Float,
    val falls: List<RectF>,
    val lanterns: List<FloatArray>,
    val water: List<RectF>,
    val reflect: RectF?,
    val fireflies: RectF,
    /** The sun and moon's path: centre x, half width, horizon y, height. */
    val arcCx: Float, val arcW: Float, val arcHorizon: Float, val arcH: Float,
    val moonR: Float,
    val hasDragon: Boolean,
    /** Soft clouds that drift in front of the land (fine over cliffs, odd under a porch roof). */
    val frontClouds: Boolean,
    /** For front clouds: a mask of the faraway land they may cross (null = cross everything). */
    val farMask: Boolean,
    /** Where the front clouds drift: top y and how far down they spread. */
    val frontY0: Float, val frontSpan: Float,
    val fogBands: FloatArray,
    /** Where butterflies like to land, x/y pairs. */
    val flowers: FloatArray,
    /** Where steam rises from a hot drink, or null. */
    val steam: FloatArray?,
)

/**
 * The paintings and their four time-of-day versions (night, morning, midday, sunset).
 */
object Keyframes {
    const val W = 941f
    const val H = 1672f

    const val CASTLE_ID = 0
    const val PORCH_ID = 1

    val CASTLE = SceneDef(
        id = CASTLE_ID, prefix = "", skyRows = 790f, lightsX0 = 130f, lightsY0 = 320f,
        falls = listOf(RectF(334f, 748f, 388f, 888f), RectF(749f, 682f, 828f, 932f), RectF(670f, 962f, 778f, 1168f), RectF(646f, 1268f, 734f, 1328f)),
        lanterns = listOf(floatArrayOf(185f, 745f, 70f), floatArrayOf(408f, 1080f, 40f)),
        water = listOf(RectF(300f, 1360f, 730f, 1480f), RectF(560f, 1480f, 941f, 1665f)),
        reflect = RectF(610f, 1370f, 780f, 1660f),
        fireflies = RectF(130f, 1050f, 550f, 1470f),
        arcCx = 490f, arcW = 330f, arcHorizon = 660f, arcH = 500f, moonR = 118f,
        hasDragon = true, frontClouds = true, farMask = false, frontY0 = 200f, frontSpan = 700f,
        fogBands = floatArrayOf(700f, 1000f, 1300f, 1580f),
        flowers = floatArrayOf(90f, 1100f, 160f, 1300f, 230f, 1450f, 300f, 1420f, 120f, 1560f, 330f, 1520f, 380f, 1250f, 260f, 1050f),
        steam = null,
    )

    /** Melissa's western porch at sunset: lanterns, the town, mountains, a sleeping dog. */
    val PORCH = SceneDef(
        id = PORCH_ID, prefix = "porch_", skyRows = 700f, lightsX0 = 9f, lightsY0 = 350f,
        falls = emptyList(),
        lanterns = listOf(floatArrayOf(308f, 480f, 95f), floatArrayOf(778f, 1100f, 85f), floatArrayOf(70f, 640f, 120f)),
        water = emptyList(), reflect = null,
        fireflies = RectF(250f, 790f, 720f, 1000f),
        arcCx = 600f, arcW = 330f, arcHorizon = 610f, arcH = 430f, moonR = 74f,
        hasDragon = false, frontClouds = true, farMask = true, frontY0 = 400f, frontSpan = 170f,
        fogBands = floatArrayOf(640f, 770f),
        flowers = floatArrayOf(60f, 1090f, 120f, 1180f, 170f, 1260f, 40f, 1300f, 110f, 1340f, 905f, 1080f, 920f, 1130f, 200f, 1320f),
        steam = floatArrayOf(652f, 1112f),
    )

    @Volatile var def: SceneDef = CASTLE

    const val TAKE_TURNS = 2
    /** How long each painting shows when they take turns. */
    const val TURN_MS = 3 * 3600_000L

    fun byId(id: Int) = if (id == PORCH_ID) PORCH else CASTLE

    /** Which painting's turn it is right now when they take turns. */
    fun turnNow(nowMs: Long = System.currentTimeMillis()) = ((nowMs / TURN_MS) % 2).toInt()

    val all = listOf(
        Keyframe("night", lit = 1f, glintColor = 0xFFFFE2A6.toInt()),
        Keyframe("morning", lit = 0.35f, glintColor = 0xFFFFFFFF.toInt()),
        Keyframe("midday", lit = 0.2f, glintColor = 0xFFFFFFFF.toInt()),
        Keyframe("sunset", lit = 0.85f, glintColor = 0xFFFFC27A.toInt()),
    )
}
