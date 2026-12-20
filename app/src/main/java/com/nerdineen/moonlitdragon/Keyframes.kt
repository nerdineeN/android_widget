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
    val skyRows get() = Keyframes.SKY_ROWS
    val moon: MoonSpot? get() = if (hasMoon) Keyframes.MOON else null
    val lightsX0 get() = 130f
    val lightsY0 get() = 320f
    val hasLights get() = true
    val falls get() = Keyframes.FALLS
    val lanterns get() = Keyframes.LANTERNS
    val water get() = Keyframes.WATER
    val reflect get() = Keyframes.REFLECT
    val fireflyArea get() = Keyframes.FIREFLIES
}

class MoonSpot(val cx: Float, val cy: Float, val r: Float, val x0: Float, val y0: Float)

/**
 * The original moonlit castle painting, plus morning, midday and sunset versions
 * made from it (new light on the land and a new sky), in painting pixels.
 */
object Keyframes {
    const val W = 941f
    const val H = 1672f
    const val SKY_ROWS = 790f
    val MOON = MoonSpot(657f, 304f, 149f, 504f, 151f)
    val FALLS = listOf(RectF(334f, 748f, 388f, 888f), RectF(749f, 682f, 828f, 932f), RectF(670f, 962f, 778f, 1168f), RectF(646f, 1268f, 734f, 1328f))
    val LANTERNS = listOf(floatArrayOf(185f, 745f, 70f), floatArrayOf(408f, 1080f, 40f))
    val WATER = listOf(RectF(300f, 1360f, 730f, 1480f), RectF(560f, 1480f, 941f, 1665f))
    val REFLECT = RectF(610f, 1370f, 780f, 1660f)
    val FIREFLIES = RectF(130f, 1050f, 550f, 1470f)

    val all = listOf(
        Keyframe("night", lit = 1f, glintColor = 0xFFFFE2A6.toInt(), hasMoon = true),
        Keyframe("morning", lit = 0.35f, glintColor = 0xFFFFFFFF.toInt()),
        Keyframe("midday", lit = 0.2f, glintColor = 0xFFFFFFFF.toInt()),
        Keyframe("sunset", lit = 0.85f, glintColor = 0xFFFFC27A.toInt()),
    )
}
