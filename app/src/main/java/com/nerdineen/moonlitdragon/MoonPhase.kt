package com.nerdineen.moonlitdragon

import kotlin.math.PI
import kotlin.math.cos

/** Moon phase worked out on the phone, no internet needed. */
data class MoonInfo(
    /** 0 = new moon, 0.25 = first quarter, 0.5 = full, 0.75 = last quarter. */
    val phase: Double,
    /** Fraction of the disc that is lit, 0..1. */
    val illumination: Double,
    val name: String,
)

object MoonPhase {
    private const val SYNODIC_DAYS = 29.530588853
    // A known new moon: 6 January 2000, 18:14 UTC (Julian day).
    private const val REF_NEW_MOON_JD = 2451550.2597

    fun at(epochMillis: Long): MoonInfo {
        val jd = epochMillis / 86_400_000.0 + 2440587.5
        var p = ((jd - REF_NEW_MOON_JD) / SYNODIC_DAYS) % 1.0
        if (p < 0) p += 1.0
        val illumination = (1 - cos(2 * PI * p)) / 2
        return MoonInfo(p, illumination, nameFor(p))
    }

    fun nameFor(p: Double): String = when {
        p < 0.0339 -> "New Moon"
        p < 0.216 -> "Waxing Crescent"
        p < 0.284 -> "First Quarter"
        p < 0.466 -> "Waxing Gibbous"
        p < 0.534 -> "Full Moon"
        p < 0.716 -> "Waning Gibbous"
        p < 0.784 -> "Last Quarter"
        p < 0.966 -> "Waning Crescent"
        else -> "New Moon"
    }
}
