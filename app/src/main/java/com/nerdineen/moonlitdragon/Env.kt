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
    /** Sun's trip across the sky: 0 at sunrise, 1 at sunset. */
    val sunU: Float = 0.5f,
    /** Moon's trip across the sky: 0 at moonrise, 1 at moonset. */
    val moonU: Float = -1f,
    /** Pink dawn and rosy dusk glow strength, 0..1. */
    val dawn: Float = 0f,
    val dusk: Float = 0f,
    /** Air temperature in Fahrenheit. */
    val tempF: Float = 65f,
    /** 0 spring, 1 summer, 2 autumn, 3 winter. */
    val season: Int = WINTER,
) {
    /** 0..1: how cold it feels (frost). Winter nights get a touch even when mild. */
    val cold: Float get() {
        val c = ((45f - tempF) / 25f).coerceIn(0f, 1f)
        return if (season == WINTER) maxOf(c, 0.3f * (1f - dayness)) else c
    }
    /** 0..1: how hot it is (heat haze). */
    val hot: Float get() = ((tempF - 85f) / 25f).coerceIn(0f, 1f)

    /** How much of painting [k] is showing, 0..1. */
    fun weight(k: Int): Float = (if (kfFrom == k) 1f - kfMix else 0f) + (if (kfTo == k) kfMix else 0f)
    val dominant get() = if (kfMix < 0.5f) kfFrom else kfTo

    val rainy get() = sky == Sky.RAIN || sky == Sky.DRIZZLE || sky == Sky.STORM
    val overcast get() = sky != Sky.CLEAR && sky != Sky.PARTLY

    companion object {
        /** Preview choices offered in the app, so you can see each look on demand. */
        val TIME_CHOICES = listOf("Live", "Day", "Sunrise", "Sunset", "Night", "Fast day (whole day in 2 min)")
        val WIND_CHOICES = listOf("Live", "Calm", "Breezy", "Very windy")
        val TEMP_CHOICES = listOf("Live", "Freezing (25°F)", "Chilly (45°F)", "Mild (68°F)", "Hot (95°F)", "Scorching (110°F)")
        private val TEMP_VALUES = floatArrayOf(0f, 25f, 45f, 68f, 95f, 110f)
        val SEASON_CHOICES = listOf("Live", "Spring", "Summer", "Autumn", "Winter")
        const val SPRING = 0
        const val SUMMER = 1
        const val AUTUMN = 2
        const val WINTER = 3

        /** Season from the month, flipped for the southern half of the world. */
        fun seasonAt(nowMs: Long, southern: Boolean): Int {
            val cal = java.util.Calendar.getInstance().apply { timeInMillis = nowMs }
            val m = cal.get(java.util.Calendar.MONTH)   // 0 = January
            val north = when (m) { 2, 3, 4 -> SPRING; 5, 6, 7 -> SUMMER; 8, 9, 10 -> AUTUMN; else -> WINTER }
            return if (southern) (north + 2) % 4 else north
        }
        const val FAST_DAY = 5
        private const val FAST_DAY_MS = 120_000L

        fun compute(ctx: Context, nowMs: Long = System.currentTimeMillis(), timeOverride: Int? = null): Env {
            val prefs = WeatherRepo.prefs(ctx)
            val w = WeatherRepo.cached(ctx)
            val overrideSky = prefs.getInt("override_sky", -1)
            val overrideTime = timeOverride ?: prefs.getInt("override_time", 0)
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
            // When a preview time is picked, put the sun and sky where they would be then.
            val skyMin = when (overrideTime) {
                1 -> (sunrise + sunset) / 2f
                2 -> sunrise + 45f
                3 -> sunset - 20f
                4 -> sunset + 240f
                else -> nowMin
            }
            val sunU = (skyMin - sunrise) / (sunset - sunrise)
            // The moon crosses the sky about phase x 24 hours after the sun does.
            val moon = MoonPhase.at(nowMs)
            val noon = (sunrise + sunset) / 2f
            val moonRise = noon + moon.phase.toFloat() * 1440f - 360f
            var mm = (skyMin - moonRise) % 1440f
            if (mm < 0) mm += 1440f
            val moonU = mm / 720f
            val dawn = if (overrideTime == 2) 0.6f else bump2(skyMin - (sunrise - 10f), 60f)
            val dusk = if (overrideTime == 3) 0.5f else bump2(skyMin - (sunset + 20f), 65f)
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
            val overrideTemp = prefs.getInt("override_temp", 0)
            val overrideSeason = prefs.getInt("override_season", 0)
            val tempF = if (overrideTemp in 1..TEMP_VALUES.lastIndex) TEMP_VALUES[overrideTemp]
            else (w?.tempF ?: 65.0).toFloat()
            val season = if (overrideSeason in 1..4) overrideSeason - 1 else seasonAt(nowMs, lat < 0)
            return Env(
                dayness = dayness,
                twilight = twilight,
                morning = morning,
                sky = sky,
                intensity = intensity,
                windKmh = wind,
                fastDay = overrideTime == FAST_DAY,
                kfFrom = from, kfTo = to, kfMix = mix,
                sunU = sunU, moonU = moonU, dawn = dawn, dusk = dusk,
                moon = moon,
                southern = lat < 0,
                tempF = tempF,
                season = season,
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
                t < sr - 70f -> Triple(NIGHT, NIGHT, 0f)
                t < sr + 20f -> Triple(NIGHT, MORNING, fade(sr - 70f, sr + 20f))
                t < sr + 100f -> Triple(MORNING, MORNING, 0f)
                t < sr + 220f -> Triple(MORNING, MIDDAY, fade(sr + 100f, sr + 220f))
                t < ss - 200f -> Triple(MIDDAY, MIDDAY, 0f)
                t < ss - 40f -> Triple(MIDDAY, SUNSET, fade(ss - 200f, ss - 40f))
                t < ss + 10f -> Triple(SUNSET, SUNSET, 0f)
                t < ss + 80f -> Triple(SUNSET, NIGHT, fade(ss + 10f, ss + 80f))
                else -> Triple(NIGHT, NIGHT, 0f)
            }
        }

        private fun ramp(v: Float, a: Float, b: Float) = ((v - a) / (b - a)).coerceIn(0f, 1f)
        private fun bump(m: Float) = smooth((1f - abs(m) / 85f).coerceIn(0f, 1f))
        private fun bump2(m: Float, width: Float) = smooth((1f - abs(m) / width).coerceIn(0f, 1f))
        private fun smooth(x: Float) = x * x * (3f - 2f * x)
    }
}
