/*
 * Sun Day for Android
 * Copyright (C) 2026 Sun Day for Android contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.github.nulldistrict.sunday.core

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

enum class MoonPhase(val emoji: String) {
    NEW("🌑"),
    WAXING_CRESCENT("🌒"),
    FIRST_QUARTER("🌓"),
    WAXING_GIBBOUS("🌔"),
    FULL("🌕"),
    WANING_GIBBOUS("🌖"),
    LAST_QUARTER("🌗"),
    WANING_CRESCENT("🌘"),
}

data class MoonInfo(
    /** 0 = new, 0.5 = full, → 1 = next new. */
    val phaseFraction: Double,
    /** Illuminated fraction of the disc, 0–1. */
    val illumination: Double,
    val phase: MoonPhase,
)

/**
 * Offline astronomy. The iOS app called a remote (plain HTTP) moon-phase API; computing it
 * on the device removes a network dependency and a privacy leak.
 */
object Astronomy {
    private const val SYNODIC_MONTH_DAYS = 29.530588853

    /** A known new moon: 2000-01-06 18:14 UTC. */
    private val REFERENCE_NEW_MOON: Instant = Instant.parse("2000-01-06T18:14:00Z")

    fun moon(at: Instant = Instant.now()): MoonInfo {
        val days = (at.epochSecond - REFERENCE_NEW_MOON.epochSecond) / 86_400.0
        val cycles = days / SYNODIC_MONTH_DAYS
        val fraction = cycles - floor(cycles)
        val illumination = (1 - cos(2 * PI * fraction)) / 2
        // Eight equal segments centred on the principal phases.
        val index = floor(fraction * 8 + 0.5).toInt() % 8
        return MoonInfo(fraction, illumination, MoonPhase.entries[index])
    }

    /**
     * Simplified solar elevation in degrees, as in the iOS app's manual-entry fallback
     * (but computed in UTC). Good to a few degrees, enough for a rough UV estimate.
     */
    fun solarElevationDegrees(time: ZonedDateTime, latitude: Double, longitude: Double): Double {
        val utc = time.withZoneSameInstant(ZoneId.of("UTC"))
        val dayOfYear = utc.dayOfYear
        val declination = 23.45 * sin(Math.toRadians(360.0 * (dayOfYear - 81) / 365.0))
        val hourUtc = utc.hour + utc.minute / 60.0
        val solarNoonUtc = 12.0 - longitude / 15.0
        val hourAngle = 15.0 * (hourUtc - solarNoonUtc)
        val lat = Math.toRadians(latitude)
        val dec = Math.toRadians(declination)
        val ha = Math.toRadians(hourAngle)
        return Math.toDegrees(asin(sin(lat) * sin(dec) + cos(lat) * cos(dec) * cos(ha)))
    }
}
