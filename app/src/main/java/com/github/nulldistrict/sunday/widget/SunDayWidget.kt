/*
 * Sun Day for Android
 * Copyright (C) 2026 Sun Day for Android contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.github.nulldistrict.sunday.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.github.nulldistrict.sunday.MainActivity
import com.github.nulldistrict.sunday.R
import com.github.nulldistrict.sunday.core.Astronomy
import com.github.nulldistrict.sunday.core.MoonInfo
import com.github.nulldistrict.sunday.data.Prefs
import com.github.nulldistrict.sunday.data.WidgetSnapshot
import com.github.nulldistrict.sunday.ui.formatOneDecimal
import com.github.nulldistrict.sunday.ui.formatTotal
import java.time.LocalTime

class SunDayWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(SMALL, MEDIUM))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshot = Prefs(context).widget
        val moon = Astronomy.moon()
        provideContent { Content(snapshot, moon) }
    }

    companion object {
        private val SMALL = DpSize(110.dp, 110.dp)
        private val MEDIUM = DpSize(250.dp, 110.dp)
    }
}

class SunDayWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SunDayWidget()
}

private fun white(alpha: Float = 1f) = ColorProvider(Color.White.copy(alpha = alpha))

private fun style(size: TextUnit, alpha: Float = 1f, bold: Boolean = false) =
    TextStyle(color = white(alpha), fontSize = size, fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium)

private fun background(): Int {
    val now = LocalTime.now()
    val t = now.hour + now.minute / 60.0
    return when {
        t < 5 || t > 22 -> R.drawable.widget_bg_night
        t < 8 -> R.drawable.widget_bg_dawn
        t < 10 -> R.drawable.widget_bg_morning
        t < 17 -> R.drawable.widget_bg_day
        t < 19 -> R.drawable.widget_bg_afternoon
        t < 20.5 -> R.drawable.widget_bg_sunset
        else -> R.drawable.widget_bg_dusk
    }
}

@Composable
private fun Content(s: WidgetSnapshot, moon: MoonInfo) {
    val context = LocalContext.current
    val open = Intent(context, MainActivity::class.java)
    val root = GlanceModifier
        .fillMaxSize()
        .background(ImageProvider(background()))
        .cornerRadius(20.dp)
        .padding(12.dp)
        .clickable(actionStartActivity(open))
    if (LocalSize.current.width < 200.dp) Small(s, root) else Medium(s, moon, root)
}

@Composable
private fun Small(s: WidgetSnapshot, modifier: GlanceModifier) {
    val context = LocalContext.current
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(context.getString(R.string.widget_uv), style = style(10.sp, 0.7f))
        Text(formatOneDecimal(s.uv), style = style(28.sp, bold = true))
        Spacer(GlanceModifier.height(4.dp))
        Text(context.getString(R.string.today), style = style(10.sp, 0.7f))
        Text("${formatTotal(s.todayTotal)} ${context.getString(R.string.iu)}", style = style(16.sp, bold = true))
        if (s.isTracking) {
            Image(
                ImageProvider(R.drawable.ic_sun), null,
                GlanceModifier.size(14.dp), colorFilter = ColorFilter.tint(ColorProvider(Color(0xFFFFEB3B))),
            )
        }
        Spacer(GlanceModifier.defaultWeight())
        if (s.locationName.isNotEmpty()) {
            Text(s.locationName, style = style(11.sp, 0.8f), maxLines = 1)
        }
    }
}

@Composable
private fun Medium(s: WidgetSnapshot, moon: MoonInfo, modifier: GlanceModifier) {
    val context = LocalContext.current
    Column(modifier) {
        Row(GlanceModifier.fillMaxWidth()) {
            Column {
                Text(context.getString(R.string.uv_index), style = style(10.sp, 0.7f))
                Text(formatOneDecimal(s.uv), style = style(44.sp, bold = true))
            }
            Spacer(GlanceModifier.width(16.dp))
            Column {
                Text(context.getString(R.string.today), style = style(10.sp, 0.7f))
                Text("${formatTotal(s.todayTotal)} ${context.getString(R.string.iu)}", style = style(18.sp, bold = true))
                if (s.uv > 0) {
                    Spacer(GlanceModifier.height(8.dp))
                    Text(
                        context.getString(if (s.isTracking) R.string.rate else R.string.potential),
                        style = style(10.sp, 0.7f),
                    )
                    Text(
                        "${(s.rateIuPerHour / 60).toInt()} ${context.getString(R.string.iu_per_min)}",
                        style = style(18.sp, bold = true),
                    )
                }
            }
            Spacer(GlanceModifier.defaultWeight())
            if (s.uv > 0 || s.isTracking) {
                val toggle = Intent(Intent.ACTION_VIEW, "sunday://toggle".toUri(), context, MainActivity::class.java)
                Column(
                    GlanceModifier.clickable(actionStartActivity(toggle)),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Image(
                        ImageProvider(if (s.isTracking) R.drawable.ic_stop else R.drawable.ic_sun), null,
                        GlanceModifier.size(40.dp), colorFilter = ColorFilter.tint(white()),
                    )
                    Text(context.getString(if (s.isTracking) R.string.end else R.string.begin), style = style(12.sp, 0.8f))
                }
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(moon.phase.emoji, style = TextStyle(fontSize = 34.sp))
                    Text(context.getString(R.string.night), style = style(12.sp, 0.6f))
                }
            }
        }
        Spacer(GlanceModifier.defaultWeight())
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (s.locationName.isNotEmpty()) {
                Text(s.locationName, style = style(11.sp, 0.8f), maxLines = 1, modifier = GlanceModifier.defaultWeight())
            } else {
                Spacer(GlanceModifier.defaultWeight())
            }
            if (s.altitude > 0) {
                Text(context.getString(R.string.altitude_m, s.altitude.toInt()), style = style(11.sp, 0.6f))
                Spacer(GlanceModifier.width(12.dp))
            }
            if (s.cloudCover > 0) {
                Text(context.getString(R.string.clouds_percent, s.cloudCover.toInt()), style = style(11.sp, 0.6f))
            }
        }
    }
}
