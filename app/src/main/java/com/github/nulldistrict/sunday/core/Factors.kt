/*
 * Sun Day for Android
 * Copyright (C) 2026 Sun Day for Android contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.github.nulldistrict.sunday.core

import androidx.annotation.StringRes
import com.github.nulldistrict.sunday.R

/** Clothing coverage. [value] matches the iOS app's raw values so saved data stays comparable. */
enum class ClothingLevel(
    val value: Int,
    val exposureFactor: Double,
    @StringRes val label: Int,
    @StringRes val shortLabel: Int,
) {
    NONE(-1, 1.0, R.string.clothing_none, R.string.clothing_none_short),
    MINIMAL(0, 0.80, R.string.clothing_minimal, R.string.clothing_minimal_short),
    LIGHT(1, 0.50, R.string.clothing_light, R.string.clothing_light_short),
    MODERATE(2, 0.30, R.string.clothing_moderate, R.string.clothing_moderate_short),
    HEAVY(3, 0.10, R.string.clothing_heavy, R.string.clothing_heavy_short);

    companion object {
        fun fromValue(v: Int): ClothingLevel = entries.firstOrNull { it.value == v } ?: LIGHT
    }
}

enum class SunscreenLevel(
    val spf: Int,
    /** Fraction of UV that passes through. */
    val uvTransmissionFactor: Double,
    @StringRes val label: Int,
    @StringRes val detail: Int,
) {
    NONE(0, 1.0, R.string.sunscreen_none, R.string.sunscreen_none_detail),
    SPF15(15, 0.07, R.string.sunscreen_spf15, R.string.sunscreen_spf15_detail),
    SPF30(30, 0.03, R.string.sunscreen_spf30, R.string.sunscreen_spf30_detail),
    SPF50(50, 0.02, R.string.sunscreen_spf50, R.string.sunscreen_spf50_detail),
    SPF100(100, 0.01, R.string.sunscreen_spf100, R.string.sunscreen_spf100_detail);

    companion object {
        fun fromSpf(v: Int): SunscreenLevel = entries.firstOrNull { it.spf == v } ?: NONE
    }
}

/** Fitzpatrick skin type I–VI. */
enum class SkinType(
    val type: Int,
    val vitaminDFactor: Double,
    /** Minutes to one Minimal Erythema Dose at UV index 1 (real-world values). */
    val medMinutesAtUv1: Double,
    @StringRes val label: Int,
    @StringRes val detail: Int,
    /** Swatch colour, ARGB. */
    val swatch: Long,
) {
    TYPE1(1, 1.25, 150.0, R.string.skin_1, R.string.skin_1_detail, 0xFFFFEBD6),
    TYPE2(2, 1.1, 250.0, R.string.skin_2, R.string.skin_2_detail, 0xFFFADEBA),
    TYPE3(3, 1.0, 425.0, R.string.skin_3, R.string.skin_3_detail, 0xFFF0C7A1),
    TYPE4(4, 0.7, 600.0, R.string.skin_4, R.string.skin_4_detail, 0xFFD1A17A),
    TYPE5(5, 0.4, 850.0, R.string.skin_5, R.string.skin_5_detail, 0xFFA1785C),
    TYPE6(6, 0.2, 1100.0, R.string.skin_6, R.string.skin_6_detail, 0xFF66422E);

    companion object {
        fun fromType(v: Int): SkinType = entries.firstOrNull { it.type == v } ?: TYPE3
    }
}
