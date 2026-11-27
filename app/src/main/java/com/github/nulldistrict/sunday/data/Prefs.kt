/*
 * Sun Day for Android
 * Copyright (C) 2026 Sun Day for Android contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.github.nulldistrict.sunday.data

import android.content.Context
import androidx.core.content.edit
import com.github.nulldistrict.sunday.core.ClothingLevel
import com.github.nulldistrict.sunday.core.SkinType
import com.github.nulldistrict.sunday.core.SunscreenLevel

data class SavedLocation(
    val latitude: Double,
    val longitude: Double,
    /** Metres above sea level, or null when the fix had no altitude. */
    val altitude: Double?,
    val name: String,
)

data class ActiveSession(
    val startMillis: Long,
    val iu: Double,
    val medFraction: Double,
    val lastUv: Double,
    val lastUpdateMillis: Long,
    val burnWarned: Boolean,
)

/** Values the home-screen widget shows. Written by the app, read by the widget. */
data class WidgetSnapshot(
    val uv: Double,
    val todayTotal: Double,
    val isTracking: Boolean,
    val rateIuPerHour: Double,
    val locationName: String,
    val altitude: Double,
    val cloudCover: Double,
)

/** Small key/value settings. Everything stays on the device. */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("sunday", Context.MODE_PRIVATE)

    var clothing: ClothingLevel
        get() = ClothingLevel.fromValue(sp.getInt("clothing", ClothingLevel.LIGHT.value))
        set(v) = sp.edit { putInt("clothing", v.value) }

    var sunscreen: SunscreenLevel
        get() = SunscreenLevel.fromSpf(sp.getInt("sunscreen", 0))
        set(v) = sp.edit { putInt("sunscreen", v.spf) }

    var skinType: SkinType
        get() = SkinType.fromType(sp.getInt("skin_type", 3))
        set(v) = sp.edit { putInt("skin_type", v.type) }

    /** Optional; the age factor is skipped when unknown. */
    var age: Int?
        get() = if (sp.contains("age")) sp.getInt("age", 30) else null
        set(v) = sp.edit { if (v == null) remove("age") else putInt("age", v) }

    /** Whether the location permission dialog has been shown at least once. */
    var locationAsked: Boolean
        get() = sp.getBoolean("location_asked", false)
        set(v) = sp.edit { putBoolean("location_asked", v) }

    /**
     * Whether location was granted the last time we looked. A one-time ("Only this time")
     * grant expires after the app leaves the screen; this lets us ask again instead of
     * treating the expiry as a refusal.
     */
    var locationWasGranted: Boolean
        get() = sp.getBoolean("location_was_granted", false)
        set(v) = sp.edit { putBoolean("location_was_granted", v) }

    /** The user refused with "don't ask again" (or twice); only app settings can grant it now. */
    var locationBlocked: Boolean
        get() = sp.getBoolean("location_blocked", false)
        set(v) = sp.edit { putBoolean("location_blocked", v) }

    var healthConnectEnabled: Boolean
        get() = sp.getBoolean("health_connect", false)
        set(v) = sp.edit { putBoolean("health_connect", v) }

    var lastLocation: SavedLocation?
        get() {
            if (!sp.contains("loc_lat")) return null
            return SavedLocation(
                latitude = sp.getFloat("loc_lat", 0f).toDouble(),
                longitude = sp.getFloat("loc_lon", 0f).toDouble(),
                altitude = if (sp.contains("loc_alt")) sp.getFloat("loc_alt", 0f).toDouble() else null,
                name = sp.getString("loc_name", "") ?: "",
            )
        }
        set(v) = sp.edit {
            if (v == null) {
                remove("loc_lat"); remove("loc_lon"); remove("loc_alt"); remove("loc_name")
            } else {
                putFloat("loc_lat", v.latitude.toFloat())
                putFloat("loc_lon", v.longitude.toFloat())
                if (v.altitude == null) remove("loc_alt") else putFloat("loc_alt", v.altitude.toFloat())
                putString("loc_name", v.name)
            }
        }

    var activeSession: ActiveSession?
        get() {
            if (!sp.contains("session_start")) return null
            return ActiveSession(
                startMillis = sp.getLong("session_start", 0),
                iu = java.lang.Double.longBitsToDouble(sp.getLong("session_iu", 0)),
                medFraction = java.lang.Double.longBitsToDouble(sp.getLong("session_med", 0)),
                lastUv = java.lang.Double.longBitsToDouble(sp.getLong("session_uv", 0)),
                lastUpdateMillis = sp.getLong("session_updated", 0),
                burnWarned = sp.getBoolean("session_burn_warned", false),
            )
        }
        set(v) = sp.edit {
            if (v == null) {
                listOf("session_start", "session_iu", "session_med", "session_uv", "session_updated", "session_burn_warned")
                    .forEach { remove(it) }
            } else {
                putLong("session_start", v.startMillis)
                putLong("session_iu", v.iu.toRawBits())
                putLong("session_med", v.medFraction.toRawBits())
                putLong("session_uv", v.lastUv.toRawBits())
                putLong("session_updated", v.lastUpdateMillis)
                putBoolean("session_burn_warned", v.burnWarned)
            }
        }

    /** ISO date (yyyy-MM-dd) on which sun-event notifications were last scheduled. */
    var sunNotificationsScheduledFor: String?
        get() = sp.getString("sun_notif_date", null)
        set(v) = sp.edit { putString("sun_notif_date", v) }

    var widget: WidgetSnapshot
        get() = WidgetSnapshot(
            uv = sp.getFloat("w_uv", 0f).toDouble(),
            todayTotal = sp.getFloat("w_today", 0f).toDouble(),
            isTracking = sp.getBoolean("w_tracking", false),
            rateIuPerHour = sp.getFloat("w_rate", 0f).toDouble(),
            locationName = sp.getString("w_location", "") ?: "",
            altitude = sp.getFloat("w_alt", 0f).toDouble(),
            cloudCover = sp.getFloat("w_cloud", 0f).toDouble(),
        )
        set(v) = sp.edit {
            putFloat("w_uv", v.uv.toFloat())
            putFloat("w_today", v.todayTotal.toFloat())
            putBoolean("w_tracking", v.isTracking)
            putFloat("w_rate", v.rateIuPerHour.toFloat())
            putString("w_location", v.locationName)
            putFloat("w_alt", v.altitude.toFloat())
            putFloat("w_cloud", v.cloudCover.toFloat())
        }
}
