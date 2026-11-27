/*
 * Sun Day for Android
 * Copyright (C) 2026 Sun Day for Android contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.github.nulldistrict.sunday.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.Dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos

/** Draws the moon as currently lit. [phaseFraction]: 0 new, 0.5 full. */
@Composable
fun MoonIcon(
    phaseFraction: Double,
    size: Dp,
    modifier: Modifier = Modifier,
    litColor: Color = Color.White,
    dark: Color = Color.White.copy(alpha = 0.18f),
) {
    Canvas(modifier.size(size)) {
        val r = this.size.minDimension / 2
        val c = center
        drawCircle(dark, r, c)
        val waxing = phaseFraction < 0.5
        val k = cos(2 * PI * phaseFraction).toFloat() // 1 = new, -1 = full
        val crescent = k > 0
        val halfWidth = abs(k) * r
        // Lit region: the outer limb (a half circle) closed by the terminator (a half ellipse).
        // Lit on the right while waxing, on the left while waning (northern hemisphere view).
        val lit = Path().apply {
            moveTo(c.x, c.y - r)
            arcTo(Rect(c.x - r, c.y - r, c.x + r, c.y + r), -90f, if (waxing) 180f else -180f, false)
            arcTo(
                Rect(c.x - halfWidth, c.y - r, c.x + halfWidth, c.y + r),
                90f,
                if (waxing == crescent) -180f else 180f,
                false,
            )
            close()
        }
        drawPath(lit, litColor)
    }
}
