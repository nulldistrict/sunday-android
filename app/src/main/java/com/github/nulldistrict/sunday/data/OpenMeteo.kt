/*
 * Sun Day for Android
 * Copyright (C) 2026 Sun Day for Android contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.github.nulldistrict.sunday.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/**
 * Client for the Open-Meteo forecast API (free, no key, open-source server; data CC BY 4.0).
 * Uses only the platform HTTP stack, no third-party networking library.
 */
object OpenMeteo {
    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    private data class Response(
        val daily: Daily,
        val hourly: Hourly? = null,
    )

    @Serializable
    private data class Daily(
        val time: List<Long>,
        @SerialName("uv_index_max") val uvIndexMax: List<Double?>,
        val sunrise: List<Long>,
        val sunset: List<Long>,
    )

    @Serializable
    private data class Hourly(
        val time: List<Long>,
        @SerialName("uv_index") val uvIndex: List<Double?>,
        @SerialName("cloud_cover") val cloudCover: List<Double?>? = null,
    )

    suspend fun fetch(latitude: Double, longitude: Double, altitude: Double?): UvForecast =
        withContext(Dispatchers.IO) {
            val url = buildString {
                append("https://api.open-meteo.com/v1/forecast")
                append(String.format(Locale.ROOT, "?latitude=%.4f&longitude=%.4f", latitude, longitude))
                // Without an altitude Open-Meteo uses its own terrain model, which is better than 0.
                if (altitude != null && altitude >= 0) append(String.format(Locale.ROOT, "&elevation=%.0f", altitude))
                append("&daily=uv_index_max,sunrise,sunset")
                append("&hourly=uv_index,cloud_cover")
                append("&timezone=auto&timeformat=unixtime")
                append("&past_days=1&forecast_days=2")
            }
            val conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = 15_000
            conn.readTimeout = 15_000
            conn.setRequestProperty("User-Agent", "SunDay-Android")
            try {
                val code = conn.responseCode
                if (code !in 200..299) error("Open-Meteo HTTP $code")
                val body = conn.inputStream.use { it.readBytes().decodeToString() }
                val r = json.decodeFromString<Response>(body)
                val hourly = r.hourly
                UvForecast(
                    latitude = latitude,
                    longitude = longitude,
                    fetchedAtMillis = System.currentTimeMillis(),
                    hourlyTime = hourly?.time ?: emptyList(),
                    hourlyUv = hourly?.uvIndex?.map { it ?: 0.0 } ?: emptyList(),
                    hourlyCloudCover = hourly?.cloudCover?.map { it ?: 0.0 } ?: emptyList(),
                    dailyTime = r.daily.time,
                    dailyMaxUv = r.daily.uvIndexMax.map { it ?: 0.0 },
                    sunrise = r.daily.sunrise,
                    sunset = r.daily.sunset,
                )
            } finally {
                conn.disconnect()
            }
        }
}

/** A day's summary within a forecast. Times are epoch seconds. */
data class DaySummary(val maxUv: Double, val sunrise: Long, val sunset: Long)

/** Linear interpolation of hourly UV at [epochSeconds]; null outside the data. */
fun UvForecast.uvAt(epochSeconds: Long): Double? {
    if (hourlyTime.isEmpty()) return null
    if (epochSeconds < hourlyTime.first() || epochSeconds > hourlyTime.last() + 3600) return null
    val i = hourlyTime.indexOfLast { it <= epochSeconds }.coerceAtLeast(0)
    val base = hourlyUv[i]
    if (i + 1 >= hourlyTime.size) return base
    val span = (hourlyTime[i + 1] - hourlyTime[i]).toDouble()
    val frac = ((epochSeconds - hourlyTime[i]) / span).coerceIn(0.0, 1.0)
    return base + (hourlyUv[i + 1] - base) * frac
}

fun UvForecast.cloudCoverAt(epochSeconds: Long): Double? {
    val i = hourlyTime.indexOfLast { it <= epochSeconds }
    return if (i < 0) null else hourlyCloudCover.getOrNull(i)
}

/** The day containing [epochSeconds] (offset 0) or a following one (offset 1). */
fun UvForecast.day(epochSeconds: Long, offset: Int = 0): DaySummary? {
    val i = dailyTime.indexOfLast { it <= epochSeconds }
    if (i < 0) return null
    val j = i + offset
    if (j !in dailyTime.indices) return null
    return DaySummary(dailyMaxUv[j], sunrise[j], sunset[j])
}
