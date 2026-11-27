/*
 * Sun Day for Android
 * Copyright (C) 2026 Sun Day for Android contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.github.nulldistrict.sunday.platform

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Tracks whether the device has a validated internet connection. */
class NetworkWatcher(context: Context) {
    private val cm = context.getSystemService(ConnectivityManager::class.java)
    private val _connected = MutableStateFlow(isConnectedNow())
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    init {
        cm?.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                _connected.value = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            }

            override fun onLost(network: Network) {
                _connected.value = false
            }
        })
    }

    private fun isConnectedNow(): Boolean {
        val caps = cm?.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
