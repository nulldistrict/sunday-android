/*
 * Sun Day for Android
 * Copyright (C) 2026 Sun Day for Android contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * The model is ported from the public-domain iOS app "Sun Day"
 * (https://github.com/jackjackbits/sunday); see its METHODOLOGY.md.
 */
package com.github.nulldistrict.sunday.core

import java.time.LocalTime
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/**
 * Pure functions of the vitamin D synthesis model. No Android dependencies, so it
 * can be unit-tested on the JVM.
 */
object VitaminDModel {
    /** IU/hour for skin type III with minimal clothing (~80 % exposure). */
    const val BASE_RATE = 21_000.0
    private const val UV_HALF_MAX = 4.0
    private const val UV_MAX_FACTOR = 3.0

    /** Michaelis–Menten-like saturation: UV 0 → 0×, UV 4 → 1.5×, UV ∞ → 3×. */
    fun uvFactor(uv: Double): Double = (uv * UV_MAX_FACTOR) / (UV_HALF_MAX + uv)

    /** ~1 % less synthesis per year after 20, floored at 25 % (age 70+). Unknown age → 1. */
    fun ageFactor(age: Int?): Double = when {
        age == null -> 1.0
        age <= 20 -> 1.0
        age >= 70 -> 0.25
        else -> max(0.25, 1.0 - (age - 20) * 0.01)
    }

    /** UV-B effectiveness by time of day, peaking at ~13:00. */
    fun uvQualityFactor(time: LocalTime): Double {
        val t = time.hour + time.minute / 60.0
        val hoursFromNoon = abs(t - 13.0)
        return max(0.1, min(1.0, exp(-hoursFromNoon * 0.2)))
    }

    /**
     * Adaptation from the average daily intake over the last 7 days:
     * < 1 000 IU/day → 0.8×, ≥ 10 000 IU/day → 1.2×, linear in between.
     */
    fun adaptationFactor(totalLast7Days: Double): Double {
        val avg = totalLast7Days / 7.0
        return when {
            avg < 1000 -> 0.8
            avg >= 10_000 -> 1.2
            else -> 0.8 + (avg - 1000) / 9000 * 0.4
        }
    }

    /** IU per hour for the given conditions. */
    fun hourlyRate(
        uv: Double,
        clothing: ClothingLevel,
        sunscreen: SunscreenLevel,
        skin: SkinType,
        age: Int?,
        qualityFactor: Double,
        adaptationFactor: Double,
    ): Double = BASE_RATE * uvFactor(uv) * clothing.exposureFactor * sunscreen.uvTransmissionFactor *
        skin.vitaminDFactor * ageFactor(age) * qualityFactor * adaptationFactor

    /**
     * IU for a past exposure of [minutes] at [uv]. Like the iOS app, the time-of-day
     * quality factor is not applied here.
     */
    fun amountFor(
        uv: Double,
        minutes: Double,
        clothing: ClothingLevel,
        sunscreen: SunscreenLevel,
        skin: SkinType,
        age: Int?,
        adaptationFactor: Double,
    ): Double = hourlyRate(uv, clothing, sunscreen, skin, age, 1.0, adaptationFactor) * (minutes / 60.0)

    /** Minutes until a full MED (sunburn) at [uv]. */
    fun burnMinutes(skin: SkinType, uv: Double): Int =
        max(1, (skin.medMinutesAtUv1 / max(uv, 0.1)).toInt())

    /** Fraction of one MED accumulated per second at [uv]. */
    fun medFractionPerSecond(skin: SkinType, uv: Double): Double =
        if (uv <= 0) 0.0 else 1.0 / ((skin.medMinutesAtUv1 / uv) * 60.0)

    /** Vitamin D winter: little or no UV-B synthesis. */
    fun isVitaminDWinter(absLatitude: Double, month: Int, maxUv: Double): Boolean =
        if (absLatitude > 35) {
            when (month) {
                11, 12, 1, 2 -> true
                3, 10 -> maxUv < 3.0
                else -> false
            }
        } else {
            maxUv < 3.0
        }

    /** 1 IU of vitamin D = 0.025 µg. */
    fun iuToMicrograms(iu: Double): Double = iu * 0.025
}
