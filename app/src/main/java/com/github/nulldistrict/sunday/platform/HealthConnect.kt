/*
 * Sun Day for Android
 * Copyright (C) 2026 Sun Day for Android contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.github.nulldistrict.sunday.platform

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.NutritionRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.units.Mass
import com.github.nulldistrict.sunday.core.VitaminDModel
import java.time.Instant
import java.time.ZoneId

/**
 * Optional export to Health Connect. Off by default: the app keeps its own history on
 * the device and works fully without it. On Android 14+ Health Connect is part of AOSP;
 * on older versions it is a separate app that may not be installed.
 */
class HealthConnect(private val context: Context) {
    val writePermissions: Set<String> = setOf(HealthPermission.getWritePermission(NutritionRecord::class))

    fun isAvailable(): Boolean =
        HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE

    private fun client(): HealthConnectClient? =
        if (isAvailable()) runCatching { HealthConnectClient.getOrCreate(context) }.getOrNull() else null

    suspend fun hasPermission(): Boolean {
        val c = client() ?: return false
        return runCatching { c.permissionController.getGrantedPermissions().containsAll(writePermissions) }
            .getOrDefault(false)
    }

    /** Writes a vitamin D amount as a nutrition record. Returns true on success. */
    suspend fun writeVitaminD(iu: Double, startMillis: Long, endMillis: Long, manual: Boolean): Boolean {
        val c = client() ?: return false
        if (!hasPermission()) return false
        val start = Instant.ofEpochMilli(startMillis)
        // Health Connect requires end > start.
        val end = Instant.ofEpochMilli(maxOf(endMillis, startMillis + 1000))
        val zone = ZoneId.systemDefault().rules
        val record = NutritionRecord(
            startTime = start,
            startZoneOffset = zone.getOffset(start),
            endTime = end,
            endZoneOffset = zone.getOffset(end),
            vitaminD = Mass.micrograms(VitaminDModel.iuToMicrograms(iu)),
            name = "Sun exposure",
            metadata = if (manual) Metadata.manualEntry() else Metadata.unknownRecordingMethod(),
        )
        return runCatching { c.insertRecords(listOf(record)) }.isSuccess
    }

    companion object {
        fun permissionContract() = PermissionController.createRequestPermissionResultContract()
    }
}
