/*
 * Sun Day for Android
 * Copyright (C) 2026 Sun Day for Android contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.github.nulldistrict.sunday.ui

import android.content.Context
import android.text.format.DateFormat
import com.github.nulldistrict.sunday.R
import java.text.NumberFormat
import java.util.Date
import java.util.Locale

private val grouped: NumberFormat
    get() = NumberFormat.getIntegerInstance(Locale.getDefault())

fun formatOneDecimal(v: Double): String = String.format(Locale.getDefault(), "%.1f", v)

/** Rates and session amounts: more precision for small numbers. */
fun formatVitaminD(v: Double): String = when {
    v < 1 -> String.format(Locale.getDefault(), "%.2f", v)
    v < 10 -> String.format(Locale.getDefault(), "%.1f", v)
    v < 1000 -> v.toInt().toString()
    v < 100_000 -> grouped.format(v.toLong())
    else -> String.format(Locale.getDefault(), "%.0fK", v / 1000)
}

/** Totals: whole numbers only. */
fun formatTotal(v: Double): String = when {
    v < 1000 -> v.toInt().toString()
    v < 100_000 -> grouped.format(v.toLong())
    else -> String.format(Locale.getDefault(), "%.0fK", v / 1000)
}

fun formatTime(context: Context, epochMillis: Long?): String =
    if (epochMillis == null) "--:--" else DateFormat.getTimeFormat(context).format(Date(epochMillis))

/** "45 min", "2 hr", "1 hr 20 min". */
fun formatMinutes(context: Context, minutes: Int): String {
    if (minutes < 60) return context.getString(R.string.fmt_minutes, minutes)
    val h = minutes / 60
    val m = minutes % 60
    return if (m == 0) context.getString(R.string.fmt_hours, h) else context.getString(R.string.fmt_hours_minutes, h, m)
}

/** Compact form for tight spaces: "45 min", "2h", "4h 27m". */
fun formatMinutesShort(context: Context, minutes: Int): String {
    if (minutes < 60) return context.getString(R.string.fmt_minutes, minutes)
    val h = minutes / 60
    val m = minutes % 60
    return if (m == 0) context.getString(R.string.fmt_hours_short, h) else context.getString(R.string.fmt_hours_minutes_short, h, m)
}

fun formatSessionDuration(context: Context, startMillis: Long, nowMillis: Long): String {
    val minutes = ((nowMillis - startMillis) / 60_000).toInt()
    return if (minutes < 1) context.getString(R.string.fmt_less_than_minute) else formatMinutes(context, minutes)
}

fun formatTimeAgo(context: Context, thenMillis: Long, nowMillis: Long): String {
    val minutes = ((nowMillis - thenMillis) / 60_000).toInt()
    val hours = minutes / 60
    return when {
        minutes < 1 -> context.getString(R.string.fmt_just_now)
        minutes < 60 -> context.getString(R.string.fmt_minutes_ago, minutes)
        hours < 24 -> context.getString(R.string.fmt_hours_ago, hours)
        else -> context.getString(R.string.fmt_days_ago, hours / 24)
    }
}
