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
import android.location.LocationRequest
import android.os.Build
import android.os.CancellationSignal
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

/**
 * Location through the platform [LocationManager] only, so the app works on devices
 * without Google Play Services (LineageOS, GrapheneOS, /e/OS, …).
 *
 * De-Googled phones often have no network (Wi-Fi/cell) location unless microG or another
 * backend is installed, and the platform fused provider may then return nothing for a
 * low-power request. So every usable provider is asked at the same time and the first
 * fix wins; GPS alone is enough.
 */
class LocationSource(private val context: Context) {
    private val lm = context.getSystemService(LocationManager::class.java)
    private val listeners = mutableListOf<LocationListener>()

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    private fun hasFine(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    /** The system-wide location switch (quick settings). Permission alone is not enough. */
    fun isLocationEnabled(): Boolean = lm != null && LocationManagerCompat.isLocationEnabled(lm)

    /**
     * All enabled providers this app may use: the platform fused provider (API 31+, AOSP,
     * not Google's), network (only present with a backend such as microG/UnifiedNlp) and
     * GPS (needs precise location).
     */
    private fun providers(): List<String> {
        val enabled = runCatching { lm?.getProviders(true) }.getOrNull() ?: return emptyList()
        val wanted = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            if (hasFine()) add(LocationManager.GPS_PROVIDER)
        }
        return wanted.filter { it in enabled }
    }

    /** No Wi-Fi/cell location backend: the fused provider has to use GPS to get anything. */
    private fun needsHighAccuracy(): Boolean =
        runCatching { lm?.getProviders(true)?.contains(LocationManager.NETWORK_PROVIDER) != true }.getOrDefault(true)

    @SuppressLint("MissingPermission")
    fun lastKnown(): Location? {
        if (!hasPermission() || lm == null) return null
        val candidates = (providers() + LocationManager.PASSIVE_PROVIDER).mapNotNull {
            runCatching { lm.getLastKnownLocation(it) }.getOrNull()
        }
        return candidates.maxByOrNull { it.time }
    }

    /**
     * A fresh fix from whichever provider answers first, waiting at most [timeoutMs]
     * (a cold GPS start outdoors can take a minute or more); falls back to the last
     * known one.
     */
    @SuppressLint("MissingPermission")
    suspend fun current(timeoutMs: Long = 120_000): Location? {
        if (!hasPermission() || lm == null) return null
        val ps = providers()
        if (ps.isEmpty()) return lastKnown()
        val fix = withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine { cont ->
                val done = AtomicBoolean(false)
                val cleanups = mutableListOf<() -> Unit>()
                fun cleanup() = synchronized(cleanups) { cleanups.forEach { runCatching { it() } }; cleanups.clear() }
                val deliver: (Location?) -> Unit = { l ->
                    if (l != null && done.compareAndSet(false, true)) {
                        cleanup()
                        if (cont.isActive) cont.resume(l)
                    }
                }
                cont.invokeOnCancellation { cleanup() }
                for (p in ps) {
                    val stop = runCatching { requestSingle(p, timeoutMs, deliver) }.getOrNull() ?: continue
                    synchronized(cleanups) { cleanups += stop }
                }
            }
        }
        return fix ?: lastKnown()
    }

    /** Starts a one-shot request on [provider]; returns a function that cancels it. */
    @SuppressLint("MissingPermission")
    private fun requestSingle(provider: String, timeoutMs: Long, onFix: (Location?) -> Unit): () -> Unit {
        val lm = lm!!
        val executor = ContextCompat.getMainExecutor(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val signal = CancellationSignal()
            val request = LocationRequest.Builder(0)
                .setQuality(LocationRequest.QUALITY_HIGH_ACCURACY)
                .setDurationMillis(timeoutMs)
                .build()
            lm.getCurrentLocation(provider, request, signal, executor) { onFix(it) }
            return { signal.cancel() }
        }
        // Before API 31 getCurrentLocation gives up after 30 s, too short for a cold GPS
        // start, so listen for the first update instead.
        val l = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                lm.removeUpdates(this)
                onFix(location)
            }

            override fun onProviderDisabled(provider: String) = Unit
            override fun onProviderEnabled(provider: String) = Unit
        }
        lm.requestLocationUpdates(provider, 0L, 0f, l, Looper.getMainLooper())
        return { lm.removeUpdates(l) }
    }

    /** Low-power updates while the app is visible (every 10 min or 500 m), from every provider. */
    @SuppressLint("MissingPermission")
    fun startUpdates(onLocation: (Location) -> Unit) {
        stopUpdates()
        if (!hasPermission() || lm == null) return
        val highAccuracy = needsHighAccuracy()
        for (p in providers()) {
            val l = object : LocationListener {
                override fun onLocationChanged(location: Location) = onLocation(location)
                override fun onProviderDisabled(provider: String) = Unit
                override fun onProviderEnabled(provider: String) = Unit
            }
            val ok = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val request = LocationRequest.Builder(10 * 60_000L)
                        .setMinUpdateDistanceMeters(500f)
                        .setQuality(
                            if (highAccuracy) LocationRequest.QUALITY_HIGH_ACCURACY
                            else LocationRequest.QUALITY_BALANCED_POWER_ACCURACY,
                        )
                        .build()
                    lm.requestLocationUpdates(p, request, ContextCompat.getMainExecutor(context), l)
                } else {
                    lm.requestLocationUpdates(p, 10 * 60_000L, 500f, l, Looper.getMainLooper())
                }
            }.isSuccess
            if (ok) listeners += l
        }
    }

    fun stopUpdates() {
        listeners.forEach { runCatching { lm?.removeUpdates(it) } }
        listeners.clear()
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
