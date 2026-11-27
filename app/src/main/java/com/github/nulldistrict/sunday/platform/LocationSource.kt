/*
 * Sun Day for Android
 * Copyright (C) 2026 Sun Day for Android contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.github.nulldistrict.sunday.platform

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Location through the platform [LocationManager] only, so the app works on devices
 * without Google Play Services (LineageOS, GrapheneOS, /e/OS, …).
 */
class LocationSource(private val context: Context) {
    private val lm = context.getSystemService(LocationManager::class.java)
    private var listener: LocationListener? = null

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    private fun hasFine(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    /** Best provider available: platform fused (API 31+, AOSP), then network, then GPS. */
    private fun providers(): List<String> {
        val all = lm?.getProviders(true) ?: return emptyList()
        val order = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            if (hasFine()) add(LocationManager.GPS_PROVIDER)
        }
        return order.filter { it in all }
    }

    @SuppressLint("MissingPermission")
    fun lastKnown(): Location? {
        if (!hasPermission() || lm == null) return null
        val candidates = (providers() + LocationManager.PASSIVE_PROVIDER).mapNotNull {
            runCatching { lm.getLastKnownLocation(it) }.getOrNull()
        }
        return candidates.maxByOrNull { it.time }
    }

    /** A fresh fix, waiting at most [timeoutMs]; falls back to the last known one. */
    @SuppressLint("MissingPermission")
    suspend fun current(timeoutMs: Long = 20_000): Location? {
        if (!hasPermission() || lm == null) return null
        val provider = providers().firstOrNull() ?: return lastKnown()
        val fix = withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine { cont ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val signal = android.os.CancellationSignal()
                    cont.invokeOnCancellation { signal.cancel() }
                    lm.getCurrentLocation(provider, signal, ContextCompat.getMainExecutor(context)) {
                        if (cont.isActive) cont.resume(it)
                    }
                } else {
                    val l = object : LocationListener {
                        override fun onLocationChanged(location: Location) {
                            lm.removeUpdates(this)
                            if (cont.isActive) cont.resume(location)
                        }
                    }
                    cont.invokeOnCancellation { lm.removeUpdates(l) }
                    @Suppress("DEPRECATION")
                    lm.requestSingleUpdate(provider, l, Looper.getMainLooper())
                }
            }
        }
        return fix ?: lastKnown()
    }

    /** Low-power updates while the app is visible (every 10 min or 500 m). */
    @SuppressLint("MissingPermission")
    fun startUpdates(onLocation: (Location) -> Unit) {
        stopUpdates()
        if (!hasPermission() || lm == null) return
        val provider = providers().firstOrNull() ?: return
        val l = LocationListener { onLocation(it) }
        listener = l
        runCatching { lm.requestLocationUpdates(provider, 10 * 60_000L, 500f, l, Looper.getMainLooper()) }
    }

    fun stopUpdates() {
        listener?.let { runCatching { lm?.removeUpdates(it) } }
        listener = null
    }

    /**
     * Neighbourhood or city name. Uses the platform geocoder if the device has one; on
     * devices without a geocoder backend the name is simply left empty.
     */
    suspend fun placeName(location: Location): String {
        if (!Geocoder.isPresent()) return ""
        val geocoder = Geocoder(context, Locale.getDefault())
        val address = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            withTimeoutOrNull(10_000) {
                suspendCancellableCoroutine { cont ->
                    geocoder.getFromLocation(location.latitude, location.longitude, 1, object : Geocoder.GeocodeListener {
                        override fun onGeocode(addresses: MutableList<android.location.Address>) {
                            if (cont.isActive) cont.resume(addresses.firstOrNull())
                        }

                        override fun onError(errorMessage: String?) {
                            if (cont.isActive) cont.resume(null)
                        }
                    })
                }
            }
        } else {
            withContext(Dispatchers.IO) {
                @Suppress("DEPRECATION")
                runCatching { geocoder.getFromLocation(location.latitude, location.longitude, 1)?.firstOrNull() }
                    .getOrNull()
            }
        } ?: return ""
        return address.subLocality ?: address.locality ?: address.adminArea ?: ""
    }
}
