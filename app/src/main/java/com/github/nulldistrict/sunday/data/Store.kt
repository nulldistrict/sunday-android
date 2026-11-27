/*
 * Sun Day for Android
 * Copyright (C) 2026 Sun Day for Android contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.github.nulldistrict.sunday.data

import android.content.Context
import android.util.AtomicFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import kotlin.math.abs

/** One block of sun exposure: a tracked session or a manually logged one. */
@Serializable
data class ExposureEntry(
    val startMillis: Long,
    val endMillis: Long,
    val iu: Double,
    val manual: Boolean,
    val clothing: Int,
    val sunscreen: Int,
    val skinType: Int,
    val savedToHealthConnect: Boolean = false,
)

/** One Open-Meteo forecast response, reduced to what the app needs. Times are epoch seconds. */
@Serializable
data class UvForecast(
    val latitude: Double,
    val longitude: Double,
    val fetchedAtMillis: Long,
    val hourlyTime: List<Long>,
    val hourlyUv: List<Double>,
    val hourlyCloudCover: List<Double>,
    val dailyTime: List<Long>,
    val dailyMaxUv: List<Double>,
    val sunrise: List<Long>,
    val sunset: List<Long>,
) {
    fun isNear(lat: Double, lon: Double): Boolean =
        abs(latitude - lat) <= NEAR_DEGREES && abs(longitude - lon) <= NEAR_DEGREES

    companion object {
        /** ~5 km. UV barely changes over that distance. */
        const val NEAR_DEGREES = 0.05
    }
}

@Serializable
private data class StoreFile(
    val entries: List<ExposureEntry> = emptyList(),
    val forecasts: List<UvForecast> = emptyList(),
)

/**
 * A tiny JSON file database. The data set is small (a few entries a day, a handful of
 * cached forecasts), so a single atomically-written file is simpler than SQLite.
 */
class Store(context: Context) {
    private val file = AtomicFile(File(context.filesDir, "sunday.json"))
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()
    private var cache: StoreFile? = null

    private suspend fun load(): StoreFile {
        cache?.let { return it }
        val loaded = withContext(Dispatchers.IO) {
            runCatching { json.decodeFromString<StoreFile>(file.readFully().decodeToString()) }
                .getOrDefault(StoreFile())
        }
        cache = loaded
        return loaded
    }

    private suspend fun save(data: StoreFile) {
        cache = data
        withContext(Dispatchers.IO) {
            val out = file.startWrite()
            try {
                out.write(json.encodeToString(StoreFile.serializer(), data).encodeToByteArray())
                file.finishWrite(out)
            } catch (e: Exception) {
                file.failWrite(out)
                throw e
            }
        }
    }

    suspend fun entries(): List<ExposureEntry> = mutex.withLock { load().entries }

    suspend fun addEntry(entry: ExposureEntry) = mutex.withLock {
        val d = load()
        save(d.copy(entries = d.entries + entry))
    }

    suspend fun markSavedToHealthConnect(entry: ExposureEntry) = mutex.withLock {
        val d = load()
        save(d.copy(entries = d.entries.map { if (it == entry) it.copy(savedToHealthConnect = true) else it }))
    }

    /** Sum of IU for entries whose start lies in [fromMillis, toMillis). */
    suspend fun totalBetween(fromMillis: Long, toMillis: Long): Double =
        entries().filter { it.startMillis in fromMillis until toMillis }.sumOf { it.iu }

    suspend fun putForecast(f: UvForecast) = mutex.withLock {
        val d = load()
        val cutoff = System.currentTimeMillis() - 7L * 24 * 3600 * 1000
        val kept = d.forecasts.filter { it.fetchedAtMillis >= cutoff && !it.isNear(f.latitude, f.longitude) }
        // One forecast per place, with older hours of the same place merged in.
        val previousHere = d.forecasts.filter { it.isNear(f.latitude, f.longitude) && it.fetchedAtMillis >= cutoff }
        save(d.copy(forecasts = kept + mergeHistory(previousHere, f)))
    }

    /** The most recent forecast for a place, or null. */
    suspend fun forecastNear(lat: Double, lon: Double): UvForecast? = mutex.withLock {
        load().forecasts.filter { it.isNear(lat, lon) }.maxByOrNull { it.fetchedAtMillis }
    }

    /**
     * Fold the hourly values of earlier forecasts into the new one so that past hours of
     * today stay available for manual logging after a refresh.
     */
    private fun mergeHistory(previous: List<UvForecast>, latest: UvForecast): UvForecast {
        if (previous.isEmpty()) return latest
        val byTime = sortedMapOf<Long, Pair<Double, Double>>()
        previous.sortedBy { it.fetchedAtMillis }.forEach { p ->
            p.hourlyTime.forEachIndexed { i, t -> byTime[t] = p.hourlyUv[i] to p.hourlyCloudCover.getOrElse(i) { 0.0 } }
        }
        latest.hourlyTime.forEachIndexed { i, t -> byTime[t] = latest.hourlyUv[i] to latest.hourlyCloudCover.getOrElse(i) { 0.0 } }
        val days = sortedMapOf<Long, Triple<Double, Long, Long>>()
        (previous.sortedBy { it.fetchedAtMillis } + latest).forEach { p ->
            p.dailyTime.forEachIndexed { i, t ->
                days[t] = Triple(p.dailyMaxUv.getOrElse(i) { 0.0 }, p.sunrise.getOrElse(i) { 0 }, p.sunset.getOrElse(i) { 0 })
            }
        }
        val cutoffSeconds = latest.fetchedAtMillis / 1000 - 8L * 24 * 3600
        val hours = byTime.filterKeys { it >= cutoffSeconds }
        val dayRows = days.filterKeys { it >= cutoffSeconds }
        return latest.copy(
            hourlyTime = hours.keys.toList(),
            hourlyUv = hours.values.map { it.first },
            hourlyCloudCover = hours.values.map { it.second },
            dailyTime = dayRows.keys.toList(),
            dailyMaxUv = dayRows.values.map { it.first },
            sunrise = dayRows.values.map { it.second },
            sunset = dayRows.values.map { it.third },
        )
    }
}
