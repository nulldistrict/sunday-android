/*
 * Sun Day for Android
 * Copyright (C) 2026 Sun Day for Android contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.github.nulldistrict.sunday.core

import com.github.nulldistrict.sunday.data.UvForecast
import com.github.nulldistrict.sunday.data.day
import com.github.nulldistrict.sunday.data.uvAt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class ModelTest {
    @Test
    fun uvFactorMatchesIosCurve() {
        assertEquals(0.0, VitaminDModel.uvFactor(0.0), 1e-9)
        assertEquals(1.5, VitaminDModel.uvFactor(4.0), 1e-9)
        assertEquals(2.25, VitaminDModel.uvFactor(12.0), 1e-9)
    }

    @Test
    fun hourlyRateReferenceCase() {
        // Type III, minimal clothing, no sunscreen, UV 4, 13:00, no age, neutral adaptation.
        val rate = VitaminDModel.hourlyRate(
            4.0, ClothingLevel.MINIMAL, SunscreenLevel.NONE, SkinType.TYPE3, null,
            VitaminDModel.uvQualityFactor(LocalTime.of(13, 0)), 1.0,
        )
        assertEquals(21_000 * 1.5 * 0.8, rate, 1e-6)
    }

    @Test
    fun ageFactorBounds() {
        assertEquals(1.0, VitaminDModel.ageFactor(null), 0.0)
        assertEquals(1.0, VitaminDModel.ageFactor(18), 0.0)
        assertEquals(0.7, VitaminDModel.ageFactor(50), 1e-9)
        assertEquals(0.25, VitaminDModel.ageFactor(80), 0.0)
    }

    @Test
    fun adaptationFactorInterpolates() {
        assertEquals(0.8, VitaminDModel.adaptationFactor(0.0), 1e-9)
        assertEquals(1.0, VitaminDModel.adaptationFactor(5500.0 * 7), 1e-9)
        assertEquals(1.2, VitaminDModel.adaptationFactor(20_000.0 * 7), 1e-9)
    }

    @Test
    fun burnMinutesForTypeIIIAtUv5() {
        assertEquals(85, VitaminDModel.burnMinutes(SkinType.TYPE3, 5.0))
    }

    @Test
    fun vitaminDWinter() {
        assertTrue(VitaminDModel.isVitaminDWinter(41.0, 12, 2.0))
        assertTrue(!VitaminDModel.isVitaminDWinter(41.0, 6, 9.0))
        assertTrue(VitaminDModel.isVitaminDWinter(41.0, 3, 2.5))
    }

    @Test
    fun moonPhaseKnownDates() {
        // Full moon 2024-01-25 17:54 UTC, new moon 2024-02-09 22:59 UTC.
        assertEquals(MoonPhase.FULL, Astronomy.moon(Instant.parse("2024-01-25T18:00:00Z")).phase)
        assertEquals(MoonPhase.NEW, Astronomy.moon(Instant.parse("2024-02-09T23:00:00Z")).phase)
        assertTrue(Astronomy.moon(Instant.parse("2024-01-25T18:00:00Z")).illumination > 0.99)
    }

    @Test
    fun solarElevationAtNoonEquinox() {
        // Greenwich, March equinox noon: elevation ≈ 90° − 51.5° ≈ 38.5°.
        val t = ZonedDateTime.of(2024, 3, 20, 12, 0, 0, 0, ZoneId.of("UTC"))
        val e = Astronomy.solarElevationDegrees(t, 51.48, 0.0)
        assertEquals(38.5, e, 2.0)
    }

    @Test
    fun forecastInterpolationAndDays() {
        val f = UvForecast(
            latitude = 0.0, longitude = 0.0, fetchedAtMillis = 0,
            hourlyTime = listOf(0L, 3600L, 7200L),
            hourlyUv = listOf(0.0, 4.0, 2.0),
            hourlyCloudCover = listOf(0.0, 0.0, 0.0),
            dailyTime = listOf(0L, 86_400L),
            dailyMaxUv = listOf(4.0, 6.0),
            sunrise = listOf(100L, 86_500L),
            sunset = listOf(5000L, 91_000L),
        )
        assertEquals(2.0, f.uvAt(1800)!!, 1e-9)
        assertEquals(3.0, f.uvAt(5400)!!, 1e-9)
        assertEquals(4.0, f.day(10)!!.maxUv, 0.0)
        assertEquals(6.0, f.day(10, 1)!!.maxUv, 0.0)
    }
}
