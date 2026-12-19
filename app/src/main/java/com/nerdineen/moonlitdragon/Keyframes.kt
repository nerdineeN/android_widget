package com.nerdineen.moonlitdragon

import android.graphics.RectF

/** Where things are in one painting, in that painting's own pixels. */
class Keyframe(
    val name: String,
    val w: Float,
    val h: Float,
    /** Rows of sky in the sky mask (the mask starts at the top of the painting). */
    val skyRows: Float,
    val moon: MoonSpot? = null,
    val lightsX0: Float = 0f,
    val lightsY0: Float = 0f,
    val hasLights: Boolean = false,
    /** How brightly the lanterns glow, 0..1. */
    val lit: Float,
    val falls: List<RectF>,
    val lanterns: List<FloatArray>,
    val water: List<RectF>,
    /** Where the moon or sun shines on the water, so glints gather there. */
    val reflect: RectF,
    val glintColor: Int,
    val fireflyArea: RectF,
)

class MoonSpot(val cx: Float, val cy: Float, val r: Float, val x0: Float, val y0: Float)

object Keyframes {
    val all = listOf(
        Keyframe(
            name = "night", w = 843f, h = 1866f, skyRows = 561f,
            moon = MoonSpot(589f, 317f, 107f, 478f, 206f),
            lightsX0 = 0f, lightsY0 = 226f, hasLights = true, lit = 1f,
            falls = listOf(RectF(302f, 682f, 354f, 806f), RectF(656f, 602f, 736f, 790f), RectF(602f, 862f, 690f, 1098f), RectF(548f, 1200f, 598f, 1290f)),
            lanterns = listOf(floatArrayOf(150f, 752f, 66f), floatArrayOf(356f, 1012f, 32f), floatArrayOf(680f, 1340f, 50f)),
            water = listOf(RectF(210f, 1410f, 843f, 1580f), RectF(520f, 1580f, 843f, 1860f)),
            reflect = RectF(560f, 1420f, 720f, 1860f),
            glintColor = 0xFFFFE2A6.toInt(),
            fireflyArea = RectF(130f, 1060f, 520f, 1480f),
        ),
        Keyframe(
            name = "morning", w = 941f, h = 1672f, skyRows = 491f, lit = 0.25f,
            falls = listOf(RectF(336f, 742f, 394f, 880f), RectF(746f, 672f, 830f, 900f), RectF(666f, 962f, 770f, 1200f)),
            lanterns = listOf(floatArrayOf(185f, 737f, 60f)),
            water = listOf(RectF(260f, 1330f, 941f, 1480f), RectF(560f, 1480f, 941f, 1665f)),
            reflect = RectF(640f, 1330f, 860f, 1660f),
            glintColor = 0xFFFFFFFF.toInt(),
            fireflyArea = RectF(130f, 1000f, 500f, 1400f),
        ),
        Keyframe(
            name = "midday", w = 941f, h = 1672f, skyRows = 524f, lit = 0f,
            falls = listOf(RectF(332f, 702f, 400f, 850f), RectF(750f, 642f, 830f, 880f), RectF(666f, 912f, 752f, 1120f)),
            lanterns = emptyList(),
            water = listOf(RectF(250f, 1250f, 941f, 1480f), RectF(560f, 1480f, 941f, 1665f)),
            reflect = RectF(400f, 1260f, 800f, 1660f),
            glintColor = 0xFFFFFFFF.toInt(),
            fireflyArea = RectF(130f, 1000f, 500f, 1400f),
        ),
        Keyframe(
            name = "sunset", w = 853f, h = 1844f, skyRows = 662f,
            lightsX0 = 0f, lightsY0 = 250f, hasLights = true, lit = 0.85f,
            falls = listOf(RectF(318f, 752f, 360f, 860f), RectF(692f, 670f, 750f, 850f), RectF(602f, 932f, 700f, 1108f)),
            lanterns = listOf(floatArrayOf(160f, 742f, 66f), floatArrayOf(362f, 1032f, 32f), floatArrayOf(720f, 1310f, 50f)),
            water = listOf(RectF(150f, 1370f, 853f, 1600f), RectF(420f, 1600f, 853f, 1840f)),
            reflect = RectF(370f, 1370f, 500f, 1700f),
            glintColor = 0xFFFFC27A.toInt(),
            fireflyArea = RectF(130f, 1060f, 520f, 1480f),
        ),
    )
}
