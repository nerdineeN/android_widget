package com.nerdineen.moonlitdragon

import android.content.Context
import kotlin.math.abs
import kotlin.math.min

/** Everything the scene needs to know about the world right now. */
data class Env(
    /** 0 = night, 1 = full daylight. */
    val dayness: Float,
    /** 0..1, strongest right at sunrise or sunset. */
    val twilight: Float,
    val morning: Boolean,
    val sky: Sky,
    val intensity: Float,
    val windKmh: Float,
    val moon: MoonInfo,
    val southern: Boolean,
    val fastDay: Boolean = false,
    /** Which paintings show: [kfFrom] fading into [kfTo] by [kfMix]. 0 night, 1 morning, 2 midday, 3 sunset. */
    val kfFrom: Int = 0,
    val kfTo: Int = 0,
    val kfMix: Float = 0f,
) {
    /** How much of painting [k] is showing, 0..1. */
    fun weight(k: Int): Float = (if (kfFrom == k) 1f - kfMix else 0f) + (if (kfTo == k) kfMix else 0f)
    val dominant get() = if (kfMix < 0.5f) kfFrom else kfTo

    val rainy get() = sky == Sky.RAIN || sky == Sky.DRIZZLE || sky == Sky.STORM
    val overcast get() = sky != Sky.CLEAR && sky != Sky.PARTLY

    companion object {
        /** Preview choices offered in the app, so you can see each look on demand. */
        val TIME_CHOICES = listOf("Live", "Day", "Sunrise", "Sunset", "Night", "Fast day (whole day in 2 min)")
        val WIND_CHOICES = listOf("Live", "Calm", "Breezy", "Very windy")
        const val FAST_DAY = 5
        private const val FAST_DAY_MS = 120_000L

        fun compute(ctx: Context, nowMs: Long = System.currentTimeMillis()): Env {
            val prefs = WeatherRepo.prefs(ctx)
            val w = WeatherRepo.cached(ctx)
            val overrideSky = prefs.getInt("override_sky", -1)
            val overrideTime = prefs.getInt("override_time", 0)
            val overrideWind = prefs.getInt("override_wind", 0)

            var sky = w?.sky ?: Sky.CLEAR
            var intensity = w?.intensity ?: 0f
            if (overrideSky in Sky.values().indices) {
                sky = Sky.values()[overrideSky]
                intensity = when (sky) {
                    Sky.DRIZZLE -> 0.35f
                    Sky.RAIN -> 0.75f
                    Sky.SNOW -> 0.7f
                    Sky.STORM, Sky.FOG -> 1f
                    else -> 0f
                }
            }

            val offsetSec = w?.utcOffsetSec ?: (java.util.TimeZone.getDefault().getOffset(nowMs) / 1000)
            val nowMin = if (overrideTime == FAST_DAY) (nowMs % FAST_DAY_MS) / FAST_DAY_MS.toFloat() * 1440f
            else ((((nowMs / 1000 + offsetSec) % 86400) + 86400) % 86400) / 60f
            val sunrise = (w?.sunriseMin ?: 390).toFloat()
            val sunset = (w?.sunsetMin ?: 1020).toFloat()
            val m1 = nowMin - sunrise
            val m2 = nowMin - sunset
            // The four paintings take turns through the day: night, a soft
            // morning, bright midday and sunset, each fading into the next.
            val (from, to, mix) = when (overrideTime) {
                1 -> Triple(MIDDAY, MIDDAY, 0f)
                2 -> Triple(MORNING, MORNING, 0f)
                3 -> Triple(SUNSET, SUNSET, 0f)
                4 -> Triple(NIGHT, NIGHT, 0f)
                else -> paintingsAt(nowMin, sunrise, sunset)
            }
            fun blend(v: FloatArray) = v[from] + (v[to] - v[from]) * mix
            val dayness = blend(DAY)
            val twilight = blend(TWI)
            val morning = from == MORNING || to == MORNING || (abs(m1) < abs(m2) && from == NIGHT && to == NIGHT)
            val wind = when (overrideWind) {
                1 -> 2f
                2 -> 28f
                3 -> 65f
                else -> (w?.windKmh ?: 6.0).toFloat()
            }

            val lat = WeatherRepo.savedLocation(ctx)?.first ?: WeatherRepo.DEFAULT_LAT
            return Env(
                dayness = dayness,
                twilight = twilight,
                morning = morning,
                sky = sky,
                intensity = intensity,
                windKmh = wind,
                fastDay = overrideTime == FAST_DAY,
                kfFrom = from, kfTo = to, kfMix = mix,
                moon = MoonPhase.at(nowMs),
                southern = lat < 0,
            )
        }

        const val NIGHT = 0
        const val MORNING = 1
        const val MIDDAY = 2
        const val SUNSET = 3
        private val DAY = floatArrayOf(0f, 0.75f, 1f, 0.35f)
        private val TWI = floatArrayOf(0f, 0.5f, 0f, 1f)

        /** Minutes are minutes after local midnight. */
        fun paintingsAt(t: Float, sr: Float, ss: Float): Triple<Int, Int, Float> {
            fun fade(a: Float, b: Float) = smooth(((t - a) / (b - a)).coerceIn(0f, 1f))
            return when {
                t < sr - 50f -> Triple(NIGHT, NIGHT, 0f)
                t < sr + 5f -> Triple(NIGHT, MORNING, fade(sr - 50f, sr + 5f))
                t < sr + 150f -> Triple(MORNING, MORNING, 0f)
                t < sr + 210f -> Triple(MORNING, MIDDAY, fade(sr + 150f, sr + 210f))
                t < ss - 120f -> Triple(MIDDAY, MIDDAY, 0f)
                t < ss - 55f -> Triple(MIDDAY, SUNSET, fade(ss - 120f, ss - 55f))
                t < ss + 15f -> Triple(SUNSET, SUNSET, 0f)
                t < ss + 65f -> Triple(SUNSET, NIGHT, fade(ss + 15f, ss + 65f))
                else -> Triple(NIGHT, NIGHT, 0f)
            }
        }

        private fun ramp(v: Float, a: Float, b: Float) = ((v - a) / (b - a)).coerceIn(0f, 1f)
        private fun bump(m: Float) = smooth((1f - abs(m) / 85f).coerceIn(0f, 1f))
        private fun smooth(x: Float) = x * x * (3f - 2f * x)
    }
}
