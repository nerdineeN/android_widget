package com.nerdineen.moonlitdragon

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executors

enum class Sky(val label: String) {
    CLEAR("Clear"),
    PARTLY("Partly cloudy"),
    CLOUDY("Cloudy"),
    FOG("Foggy"),
    DRIZZLE("Drizzle"),
    RAIN("Rain"),
    SNOW("Snow"),
    STORM("Thunderstorm"),
}

data class WeatherInfo(
    val sky: Sky,
    val intensity: Float,
    val cloudCover: Int,
    val tempF: Double,
    val windKmh: Double,
    /** Sunrise and sunset as minutes after local midnight, at the weather's location. */
    val sunriseMin: Int,
    val sunsetMin: Int,
    val utcOffsetSec: Int,
    val fetchedAt: Long,
) {
    fun toJson(): String = JSONObject().apply {
        put("sky", sky.name); put("intensity", intensity.toDouble()); put("cloud", cloudCover)
        put("temp", tempF); put("wind", windKmh); put("sunrise", sunriseMin); put("sunset", sunsetMin)
        put("offset", utcOffsetSec); put("at", fetchedAt)
    }.toString()

    companion object {
        fun fromJson(s: String): WeatherInfo? = try {
            val j = JSONObject(s)
            WeatherInfo(
                Sky.valueOf(j.getString("sky")), j.getDouble("intensity").toFloat(), j.getInt("cloud"),
                j.getDouble("temp"), j.getDouble("wind"), j.getInt("sunrise"), j.getInt("sunset"),
                j.getInt("offset"), j.getLong("at"),
            )
        } catch (e: Exception) {
            null
        }

        /** WMO weather codes, as Open-Meteo sends them. */
        fun classify(code: Int, cloudCover: Int): Pair<Sky, Float> = when (code) {
            0 -> Sky.CLEAR to 0f
            1 -> (if (cloudCover > 30) Sky.PARTLY else Sky.CLEAR) to 0f
            2 -> Sky.PARTLY to 0f
            3 -> Sky.CLOUDY to 0f
            45, 48 -> Sky.FOG to 1f
            51, 53, 55, 56, 57 -> Sky.DRIZZLE to 0.35f
            61, 80 -> Sky.RAIN to 0.5f
            63, 66, 81 -> Sky.RAIN to 0.75f
            65, 67, 82 -> Sky.RAIN to 1f
            71, 77, 85 -> Sky.SNOW to 0.45f
            73 -> Sky.SNOW to 0.7f
            75, 86 -> Sky.SNOW to 1f
            95, 96, 99 -> Sky.STORM to 1f
            else -> Sky.PARTLY to 0f
        }
    }
}

object WeatherRepo {
    // Paradise / Las Vegas, NV: used until the phone shares its location.
    const val DEFAULT_LAT = 36.0972
    const val DEFAULT_LON = -115.1467
    private const val STALE_MS = 30 * 60 * 1000L

    private val executor = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    fun prefs(ctx: Context): SharedPreferences =
        ctx.applicationContext.getSharedPreferences("moonlit", Context.MODE_PRIVATE)

    fun cached(ctx: Context): WeatherInfo? = prefs(ctx).getString("weather", null)?.let(WeatherInfo::fromJson)

    fun hasLocationPermission(ctx: Context): Boolean =
        ctx.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun savedLocation(ctx: Context): Pair<Double, Double>? {
        val p = prefs(ctx)
        if (!p.contains("lat")) return null
        return p.getFloat("lat", 0f).toDouble() to p.getFloat("lon", 0f).toDouble()
    }

    fun saveLocation(ctx: Context, loc: Location) {
        prefs(ctx).edit()
            .putFloat("lat", loc.latitude.toFloat())
            .putFloat("lon", loc.longitude.toFloat())
            .putLong("loc_time", loc.time)
            .apply()
    }

    /** The newest location the phone already knows, without switching on GPS. */
    @SuppressLint("MissingPermission")
    fun lastKnown(ctx: Context): Location? {
        if (!hasLocationPermission(ctx)) return null
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        return try {
            lm.getProviders(true).mapNotNull { p ->
                try { lm.getLastKnownLocation(p) } catch (e: Exception) { null }
            }.maxByOrNull { it.time }
        } catch (e: Exception) {
            null
        }
    }

    private fun updateLocationFromSystem(ctx: Context) {
        val loc = lastKnown(ctx) ?: return
        val savedTime = prefs(ctx).getLong("loc_time", 0L)
        if (loc.time >= savedTime) saveLocation(ctx, loc)
    }

    fun isStale(ctx: Context): Boolean {
        val w = cached(ctx) ?: return true
        return System.currentTimeMillis() - w.fetchedAt > STALE_MS
    }

    /** Fetches the weather on a background thread, then calls [done] on the main thread. */
    fun refreshAsync(ctx: Context, force: Boolean, done: ((WeatherInfo?) -> Unit)? = null) {
        val app = ctx.applicationContext
        executor.execute {
            updateLocationFromSystem(app)
            val result = if (!force && !isStale(app)) cached(app) else (fetch(app) ?: cached(app))
            main.post { done?.invoke(result) }
        }
    }

    private fun fetch(ctx: Context): WeatherInfo? {
        val (lat, lon) = savedLocation(ctx) ?: (DEFAULT_LAT to DEFAULT_LON)
        val url = URL(
            String.format(
                Locale.US,
                "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f" +
                    "&current=temperature_2m,weather_code,is_day,cloud_cover,wind_speed_10m" +
                    "&daily=sunrise,sunset&temperature_unit=fahrenheit&timezone=auto" +
                    "&timeformat=unixtime&forecast_days=1",
                lat, lon,
            )
        )
        var conn: HttpURLConnection? = null
        return try {
            conn = url.openConnection() as HttpURLConnection
            conn.connectTimeout = 10_000
            conn.readTimeout = 10_000
            if (conn.responseCode != 200) return null
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val j = JSONObject(body)
            val offset = j.optInt("utc_offset_seconds", 0)
            val cur = j.getJSONObject("current")
            val daily = j.getJSONObject("daily")
            val cloud = cur.optInt("cloud_cover", 0)
            val (sky, intensity) = WeatherInfo.classify(cur.optInt("weather_code", 0), cloud)
            fun minuteOfDay(unix: Long): Int = ((((unix + offset) % 86400) + 86400) % 86400 / 60).toInt()
            val info = WeatherInfo(
                sky = sky,
                intensity = intensity,
                cloudCover = cloud,
                tempF = cur.optDouble("temperature_2m", 0.0),
                windKmh = cur.optDouble("wind_speed_10m", 0.0),
                sunriseMin = minuteOfDay(daily.getJSONArray("sunrise").getLong(0)),
                sunsetMin = minuteOfDay(daily.getJSONArray("sunset").getLong(0)),
                utcOffsetSec = offset,
                fetchedAt = System.currentTimeMillis(),
            )
            prefs(ctx).edit().putString("weather", info.toJson()).apply()
            info
        } catch (e: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }
}
