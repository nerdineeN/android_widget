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
    val w get() = Keyframes.W
    val h get() = Keyframes.H
    val moon: MoonSpot? get() = null
    /** Asset file name for this time of day in painting [d]. */
    fun file(d: SceneDef) = "${d.prefix}kf_$name.jpg"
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
    /** A moon painted into the picture (x, y, radius) that stays put and gets the real phase, or null for a moving moon. */
    val fixedMoon: FloatArray? = null,
    /**
     * A tail that swishes: sprite box x, y, width, height in painting pixels, then the pivot x, y
     * where it joins the body and the swing in degrees. Its picture is "<prefix>tail.png", the four
     * times of day side by side; the keyframes have the tail painted out.
     */
    val tail: FloatArray? = null,
    /**
     * Neon signs that move: x0, y0, x1, y1 in painting pixels and a mode (0 light runs down,
     * 1 flicker, 2 light runs across, 3 buzz, 4 hologram glitch). Region i's tubes are "<prefix>fx<i>.png".
     */
    val fx: List<FloatArray> = emptyList(),
    /** Sparks rising from fires: x, y, spread triples in painting pixels. */
    val embers: FloatArray? = null,
    /** Where a flock of birds now and then crosses the sky: x0, x1, y0, y1 (they pass behind the land). */
    val birds: FloatArray? = null,
    /**
     * Parts of the painting that sway in place: x0, y0, x1, y1, kind (0 flutters from its top edge,
     * 1 nods about a pivot, 2 bobs up and down), size (pixels, or degrees for a nod), speed, pivot x, pivot y.
     */
    val wobble: List<FloatArray> = emptyList(),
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
        hasDragon = true, frontClouds = true, farMask = true, frontY0 = 200f, frontSpan = 700f,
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
        tail = floatArrayOf(546f, 788f, 46f, 134f, 562f, 799f, 7f),   // the horse swishes its tail
        birds = f(150f, 941f, 120f, 520f),
    )

    const val TAKE_TURNS = 2
    const val NILE_ID = 3
    const val GREEK_ID = 4
    const val NEON_ID = 5
    const val PIRATE_ID = 6
    const val WASTELAND_ID = 7

    private fun r(a: Float, b: Float, c: Float, d: Float) = RectF(a, b, c, d)
    private fun f(vararg v: Float) = v

    /** Temple on the Nile with the black cat, pyramids at dusk. */
    val NILE = SceneDef(
        id = NILE_ID, prefix = "nile_", skyRows = 650f, lightsX0 = 0f, lightsY0 = 8f,
        falls = emptyList(),
        lanterns = listOf(f(25f, 800f, 60f), f(425f, 825f, 75f), f(719f, 988f, 50f)),
        water = listOf(r(650f, 785f, 941f, 1060f)), reflect = r(660f, 800f, 941f, 1050f),
        fireflies = r(380f, 880f, 941f, 1150f),
        arcCx = 700f, arcW = 230f, arcHorizon = 610f, arcH = 500f, moonR = 62f,
        hasDragon = false, frontClouds = false, farMask = false, frontY0 = 0f, frontSpan = 0f,
        fogBands = f(720f, 900f),
        flowers = f(430f, 1050f, 600f, 1150f, 300f, 900f, 150f, 1250f, 560f, 950f, 800f, 1150f),
        steam = null,
        embers = f(420f, 812f, 12f, 28f, 800f, 7f, 718f, 983f, 9f, 292f, 1192f, 7f),
        birds = f(450f, 941f, 170f, 520f),
        wobble = listOf(f(8f, 350f, 100f, 700f, 0f, 2.5f, 1.6f), f(750f, 770f, 860f, 870f, 2f, 1.6f, 1.1f)),
    )

    /** Greek hillside temple, waterfalls into the sea. */
    val GREEK = SceneDef(
        id = GREEK_ID, prefix = "greek_", skyRows = 690f, lightsX0 = 0f, lightsY0 = 19f,
        falls = listOf(r(640f, 565f, 675f, 700f), r(590f, 750f, 640f, 925f), r(725f, 740f, 750f, 812f)),
        lanterns = listOf(f(162f, 625f, 75f), f(481f, 862f, 75f)),
        water = listOf(r(700f, 800f, 941f, 975f)), reflect = r(840f, 800f, 941f, 975f),
        fireflies = r(300f, 700f, 700f, 950f),
        arcCx = 680f, arcW = 260f, arcHorizon = 630f, arcH = 520f, moonR = 80f,
        hasDragon = false, frontClouds = false, farMask = false, frontY0 = 0f, frontSpan = 0f,
        fogBands = f(700f, 880f),
        flowers = f(900f, 1000f, 850f, 1050f, 560f, 850f, 600f, 900f, 180f, 300f, 300f, 200f),
        steam = null,
        embers = f(162f, 612f, 10f, 481f, 842f, 11f),
        birds = f(380f, 941f, 140f, 600f),
        wobble = listOf(f(130f, 0f, 520f, 260f, 0f, 2f, 1.2f), f(820f, 960f, 941f, 1160f, 0f, 2f, 1.4f), f(796f, 858f, 872f, 918f, 2f, 1.5f, 1.1f)),
    )

    /** Neon city balcony at night: lantern, waterfall, the cat on the railing (its tail swishes). */
    val NEON = SceneDef(
        id = NEON_ID, prefix = "neon_", skyRows = 640f, lightsX0 = 0f, lightsY0 = 0f,
        falls = listOf(r(698f, 722f, 800f, 915f)),
        lanterns = listOf(f(238f, 372f, 95f), f(84f, 922f, 60f)),
        water = emptyList(), reflect = null,
        fireflies = r(250f, 950f, 700f, 1150f),
        arcCx = 620f, arcW = 290f, arcHorizon = 420f, arcH = 360f, moonR = 80f,
        hasDragon = false, frontClouds = false, farMask = false, frontY0 = 0f, frontSpan = 0f,
        fogBands = f(700f, 880f),
        flowers = f(150f, 1000f, 300f, 1100f, 100f, 200f, 300f, 250f),
        steam = f(664f, 1088f),
        tail = f(262f, 896f, 54f, 40f, 309f, 927f, 14f),
        fx = listOf(
            f(55f, 375f, 175f, 720f, 0f),     // dragon sign: light runs down the dragon
            f(848f, 252f, 938f, 302f, 1f),    // tower signs flicker
            f(240f, 600f, 560f, 690f, 2f),    // bridge lights run across
            f(745f, 1238f, 772f, 1338f, 3f),  // tubes on the cabinet buzz
            f(825f, 1290f, 941f, 1352f, 3f),
            f(748f, 368f, 882f, 578f, 4f),    // hologram: scan line and glitches
        ),
    )

    /** Pirate dock at sunset: the ship, the island fort, the parrot. */
    val PIRATE = SceneDef(
        id = PIRATE_ID, prefix = "pirate_", skyRows = 870f, lightsX0 = 10f, lightsY0 = 46f,
        falls = listOf(r(770f, 540f, 795f, 600f), r(475f, 705f, 505f, 810f)),
        lanterns = listOf(f(331f, 400f, 95f), f(75f, 700f, 120f)),
        water = listOf(r(230f, 870f, 941f, 1075f)), reflect = r(300f, 870f, 560f, 1075f),
        fireflies = r(420f, 640f, 760f, 860f),
        arcCx = 620f, arcW = 300f, arcHorizon = 880f, arcH = 640f, moonR = 60f,
        hasDragon = false, frontClouds = false, farMask = false, frontY0 = 0f, frontSpan = 0f,
        fogBands = f(830f, 960f),
        flowers = f(60f, 1000f, 100f, 1100f, 40f, 300f, 130f, 80f, 200f, 1200f),
        steam = null,
        birds = f(250f, 941f, 380f, 620f),
        wobble = listOf(
            f(420f, 110f, 941f, 350f, 0f, 3f, 1.4f),               // the torn canvas overhead
            f(0f, 330f, 190f, 510f, 0f, 1.5f, 1.7f),               // skull flag
            f(250f, 668f, 315f, 728f, 1f, 5f, 0.9f, 272f, 726f),   // the parrot nods
            f(700f, 540f, 941f, 900f, 2f, 1.2f, 0.8f),             // the ship rides the swell
        ),
    )

    /** The red ruined city: spires, bridges, waterfalls, the cat. */
    val WASTELAND = SceneDef(
        id = WASTELAND_ID, prefix = "wasteland_", skyRows = 720f, lightsX0 = 15f, lightsY0 = 74f,
        falls = listOf(r(640f, 730f, 735f, 950f), r(600f, 950f, 700f, 1075f)),
        lanterns = listOf(f(56f, 1000f, 70f)),
        water = emptyList(), reflect = null,
        fireflies = r(250f, 850f, 700f, 1050f),
        arcCx = 600f, arcW = 320f, arcHorizon = 640f, arcH = 540f, moonR = 90f,
        hasDragon = false, frontClouds = false, farMask = false, frontY0 = 0f, frontSpan = 0f,
        fogBands = f(800f, 950f, 1100f),
        flowers = f(100f, 200f, 200f, 500f, 300f, 900f, 150f, 700f),
        steam = null,
        embers = f(300f, 1120f, 140f, 680f, 1000f, 160f),
        birds = f(500f, 941f, 120f, 560f),
        fx = listOf(f(368f, 1143f, 447f, 1217f, 4f)),               // the tablet's hologram glitches
        wobble = listOf(f(15f, 240f, 205f, 730f, 0f, 2.5f, 1.3f), f(548f, 755f, 602f, 845f, 0f, 1.5f, 1.6f), f(805f, 950f, 855f, 1065f, 0f, 1.5f, 1.5f)),
    )

    /** Every painting, in the order the app lists them. */
    val SCENES = listOf(CASTLE, PORCH, NILE, GREEK, NEON, PIRATE, WASTELAND)

    /** Which screen a wallpaper is showing on. */
    const val SCREEN_BOTH = 0
    const val SCREEN_HOME = 1
    const val SCREEN_LOCK = 2
    /** How long each painting shows when they take turns. */
    const val TURN_MS = 3 * 3600_000L

    fun byId(id: Int) = SCENES.firstOrNull { it.id == id } ?: CASTLE

    /** Which painting's turn it is right now when they take turns. */
    fun turnNow(nowMs: Long = System.currentTimeMillis()) = SCENES[((nowMs / TURN_MS) % SCENES.size).toInt()].id

    val all = listOf(
        Keyframe("night", lit = 1f, glintColor = 0xFFFFE2A6.toInt()),
        Keyframe("morning", lit = 0.35f, glintColor = 0xFFFFFFFF.toInt()),
        Keyframe("midday", lit = 0.2f, glintColor = 0xFFFFFFFF.toInt()),
        Keyframe("sunset", lit = 0.85f, glintColor = 0xFFFFC27A.toInt()),
    )
}
