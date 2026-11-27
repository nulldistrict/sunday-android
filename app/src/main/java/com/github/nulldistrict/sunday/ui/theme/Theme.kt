/*
 * Sun Day for Android
 * Copyright (C) 2026 Sun Day for Android contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.github.nulldistrict.sunday.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Sky gradients through the day, as in the iOS app. */
fun skyGradient(hour: Int, minute: Int): List<Color> {
    val t = hour + minute / 60.0
    val (a, b) = when {
        t < 5 || t > 22 -> 0xFF0F1C3D to 0xFF0A1228
        t < 6 -> 0xFF1E3A5F to 0xFF2D4A7C
        t < 6.5 -> 0xFF3D5A80 to 0xFF5C7CAE
        t < 7 -> 0xFF5C7CAE to 0xFFEE9B7A
        t < 8 -> 0xFFF4A261 to 0xFF87CEEB
        t < 10 -> 0xFF5CA9D6 to 0xFF87CEEB
        t < 16 -> 0xFF4A90E2 to 0xFF7BB7E5
        t < 17 -> 0xFF5CA9D6 to 0xFF87B8D4
        t < 18.5 -> 0xFFF4A261 to 0xFFE76F51
        t < 19.5 -> 0xFFE76F51 to 0xFFC44569
        t < 20.5 -> 0xFFC44569 to 0xFF6A4C93
        else -> 0xFF6A4C93 to 0xFF1E3A5F
    }
    return listOf(Color(a), Color(b))
}

val DaySky = listOf(Color(0xFF4A90E2), Color(0xFF7BB7E5))

private val colors = darkColorScheme(
    primary = Color(0xFFFFD54F),
    onPrimary = Color(0xFF3A2E00),
    secondary = Color(0xFF7BB7E5),
    surface = Color(0xFF15202B),
    surfaceContainerLow = Color(0xFF1A2633),
    surfaceContainer = Color(0xFF1E2B39),
    surfaceContainerHigh = Color(0xFF243242),
    background = Color(0xFF0F1C3D),
)

@Composable
fun SunDayTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, content = content)
}
