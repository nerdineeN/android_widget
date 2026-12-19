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
) {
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
            // The light builds slowly from first light to full day (about two
            // hours), golden hour glows warm, and dusk fades into night.
            var dayness = smooth(min(ramp(m1, -40f, 110f), ramp(-m2, -40f, 110f)))
            var twilight = maxOf(bump(m1 - 5f), bump(m2 + 5f))
            var morning = abs(m1) < abs(m2)
            when (overrideTime) {
                1 -> { dayness = 1f; twilight = 0f }
                2 -> { dayness = 0.4f; twilight = 1f; morning = true }
                3 -> { dayness = 0.4f; twilight = 1f; morning = false }
                4 -> { dayness = 0f; twilight = 0f }
            }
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
                moon = MoonPhase.at(nowMs),
                southern = lat < 0,
            )
        }

        private fun ramp(v: Float, a: Float, b: Float) = ((v - a) / (b - a)).coerceIn(0f, 1f)
        private fun bump(m: Float) = smooth((1f - abs(m) / 85f).coerceIn(0f, 1f))
        private fun smooth(x: Float) = x * x * (3f - 2f * x)
    }
}
