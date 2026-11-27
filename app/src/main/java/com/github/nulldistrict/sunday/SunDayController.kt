/*
 * Sun Day for Android
 * Copyright (C) 2026 Sun Day for Android contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.github.nulldistrict.sunday

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import androidx.glance.appwidget.updateAll
import com.github.nulldistrict.sunday.core.Astronomy
import com.github.nulldistrict.sunday.core.ClothingLevel
import com.github.nulldistrict.sunday.core.MoonInfo
import com.github.nulldistrict.sunday.core.SkinType
import com.github.nulldistrict.sunday.core.SunscreenLevel
import com.github.nulldistrict.sunday.core.VitaminDModel
import com.github.nulldistrict.sunday.data.ActiveSession
import com.github.nulldistrict.sunday.data.DaySummary
import com.github.nulldistrict.sunday.data.ExposureEntry
import com.github.nulldistrict.sunday.data.OpenMeteo
import com.github.nulldistrict.sunday.data.Prefs
import com.github.nulldistrict.sunday.data.SavedLocation
import com.github.nulldistrict.sunday.data.Store
import com.github.nulldistrict.sunday.data.UvForecast
import com.github.nulldistrict.sunday.data.WidgetSnapshot
import com.github.nulldistrict.sunday.data.cloudCoverAt
import com.github.nulldistrict.sunday.data.day
import com.github.nulldistrict.sunday.data.uvAt
import com.github.nulldistrict.sunday.platform.HealthConnect
import com.github.nulldistrict.sunday.platform.LocationSource
import com.github.nulldistrict.sunday.platform.NetworkWatcher
import com.github.nulldistrict.sunday.platform.Notifier
import com.github.nulldistrict.sunday.widget.SunDayWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * UNKNOWN: we may show the system dialog (never asked, or a one-time grant expired).
 * DENIED: refused, but the dialog can still be shown again.
 * BLOCKED: refused permanently; only the app's system settings can grant it.
 */
enum class LocationStatus { UNKNOWN, GRANTED, DENIED, BLOCKED }

data class SunDayState(
    val locationStatus: LocationStatus = LocationStatus.UNKNOWN,
    val location: SavedLocation? = null,
    /** The device-wide location switch; off means no provider works even with permission. */
    val locationEnabled: Boolean = true,
    /** Waiting for the first fix (a cold GPS start can take minutes). */
    val isLocating: Boolean = false,
    val currentUv: Double = 0.0,
    val today: DaySummary? = null,
    val tomorrow: DaySummary? = null,
    val cloudCover: Double = 0.0,
    val isLoading: Boolean = false,
    val isOffline: Boolean = false,
    val hasNoData: Boolean = false,
    val lastSuccessfulUpdateMillis: Long? = null,
    val moon: MoonInfo = Astronomy.moon(),
    val clothing: ClothingLevel = ClothingLevel.LIGHT,
    val sunscreen: SunscreenLevel = SunscreenLevel.NONE,
    val skinType: SkinType = SkinType.TYPE3,
    val age: Int? = null,
    val isTracking: Boolean = false,
    val sessionStartMillis: Long? = null,
    val sessionIu: Double = 0.0,
    val medFraction: Double = 0.0,
    val rateIuPerHour: Double = 0.0,
    val qualityFactor: Double = 1.0,
    val adaptationFactor: Double = 1.0,
    /** IU from saved entries today (excludes the running session). */
    val todayBase: Double = 0.0,
    val healthConnectAvailable: Boolean = false,
    val healthConnectEnabled: Boolean = false,
    val nowMillis: Long = System.currentTimeMillis(),
) {
    val burnMinutes: Int get() = VitaminDModel.burnMinutes(skinType, currentUv)
    val showTomorrow: Boolean get() = today != null && nowMillis / 1000 > today.sunset
    private val displayDay: DaySummary? get() = if (showTomorrow) tomorrow else today
    val displayMaxUv: Double get() = displayDay?.maxUv ?: 0.0
    val displaySunrise: Long? get() = displayDay?.sunrise
    val displaySunset: Long? get() = displayDay?.sunset
    val todayTotal: Double get() = todayBase + sessionIu
    val isVitaminDWinter: Boolean
        get() = today != null && location != null && VitaminDModel.isVitaminDWinter(
            kotlin.math.abs(location.latitude), LocalDate.now().monthValue, today.maxUv,
        )
}

data class ManualEstimate(
    val points: List<Pair<Long, Double>>,
    val iu: Double,
    /** True when no forecast data covered the period and UV was estimated from the sun's height. */
    val estimated: Boolean,
)

/**
 * Application-wide state and logic: location → UV forecast → vitamin D rate → session.
 * Lives as long as the process; the UI only observes [state] and calls the actions.
 */
class SunDayController(private val app: Context) {
    val prefs = Prefs(app)
    private val store = Store(app)
    private val locationSource = LocationSource(app)
    private val network = NetworkWatcher(app)
    private val notifier = Notifier(app)
    val healthConnect = HealthConnect(app)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(SunDayState())
    val state: StateFlow<SunDayState> = _state.asStateFlow()

    /** Set when the widget's toggle asks to end a session; the UI shows the summary sheet. */
    val completionRequested = MutableStateFlow(false)

    private var forecast: UvForecast? = null
    private var lastUv = 0.0
    private var lastUpdateMillis = 0L
    private var burnWarned = false
    private var lastSessionSave = 0L
    private var lastBurnSchedule = 0L
    private var lastWidgetUpdate = 0L
    private var lastFetchAttempt = 0L
    private var tickerJob: Job? = null
    private var locateJob: Job? = null

    init {
        notifier.createChannels()
        _state.update {
            it.copy(
                clothing = prefs.clothing,
                sunscreen = prefs.sunscreen,
                skinType = prefs.skinType,
                age = prefs.age,
                location = prefs.lastLocation,
                locationStatus = currentLocationStatus(),
                locationEnabled = locationSource.isLocationEnabled(),
                healthConnectAvailable = healthConnect.isAvailable(),
                healthConnectEnabled = prefs.healthConnectEnabled,
            )
        }
        restoreSession()
        scope.launch {
            prefs.lastLocation?.let { loc ->
                store.forecastNear(loc.latitude, loc.longitude)?.let { applyForecast(it) }
            }
            refreshTotals()
            recomputeRate()
        }
        scope.launch {
            network.connected.collect { connected ->
                if (connected && (_state.value.isOffline || _state.value.hasNoData)) fetchUv(force = true)
            }
        }
    }

    // region Lifecycle

    fun onForeground() {
        _state.update {
            it.copy(
                locationStatus = currentLocationStatus(),
                locationEnabled = locationSource.isLocationEnabled(),
                healthConnectAvailable = healthConnect.isAvailable(),
            )
        }
        registerLocationSwitchReceiver()
        startLocating()
        startTicker()
        scope.launch {
            refreshTotals()
            if (prefs.healthConnectEnabled && !healthConnect.hasPermission()) setHealthConnectEnabled(false)
        }
    }

    fun onBackground() {
        unregisterLocationSwitchReceiver()
        locationSource.stopUpdates()
        locateJob?.cancel()
        _state.update { it.copy(isLocating = false) }
        tickerJob?.cancel()
        tickerJob = null
        if (_state.value.isTracking) {
            accumulate(System.currentTimeMillis())
            persistSession()
            scheduleBurnWarning()
        }
        updateWidget(force = true)
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (isActive) {
                tick()
                delay(if (_state.value.isTracking) 1_000 else 30_000)
            }
        }
    }

    private fun tick() {
        val now = System.currentTimeMillis()
        forecast?.let { applyForecast(it, now) }
        _state.update { it.copy(nowMillis = now, moon = Astronomy.moon()) }
        recomputeRate()
        if (_state.value.isTracking) {
            accumulate(now)
            if (now - lastSessionSave >= 10_000) persistSession()
            if (now - lastBurnSchedule >= 60_000) scheduleBurnWarning()
        }
        if (now - lastFetchAttempt >= 5 * 60_000) fetchUv(force = false)
        updateWidget(force = false)
    }

    // endregion

    // region Location and UV

    /**
     * Location is only used while the app is on screen, so "While using the app" and
     * "Only this time" are both enough; background location is never requested.
     */
    private fun currentLocationStatus(): LocationStatus {
        if (locationSource.hasPermission()) {
            prefs.locationWasGranted = true
            prefs.locationBlocked = false
            return LocationStatus.GRANTED
        }
        return when {
            // A one-time grant ran out (or "Ask every time" is set): just ask again.
            prefs.locationWasGranted || !prefs.locationAsked -> LocationStatus.UNKNOWN
            prefs.locationBlocked -> LocationStatus.BLOCKED
            else -> LocationStatus.DENIED
        }
    }

    /** [canAskAgain] is the activity's shouldShowRequestPermissionRationale after the dialog. */
    fun onLocationPermissionResult(canAskAgain: Boolean) {
        prefs.locationAsked = true
        if (!locationSource.hasPermission()) {
            prefs.locationWasGranted = false
            prefs.locationBlocked = !canAskAgain
        }
        _state.update { it.copy(locationStatus = currentLocationStatus()) }
        startLocating()
    }

    private fun startLocating() {
        locateJob?.cancel()
        if (!locationSource.hasPermission() || !locationSource.isLocationEnabled()) {
            locationSource.stopUpdates()
            _state.update { it.copy(isLocating = false) }
            return
        }
        locateJob = scope.launch {
            // Show something right away, then refine.
            if (_state.value.location == null) locationSource.lastKnown()?.let { onNewLocation(it) }
            locationSource.startUpdates { scope.launch { onNewLocation(it) } }
            _state.update { it.copy(isLocating = it.location == null) }
            try {
                locationSource.current()?.let { onNewLocation(it) }
            } finally {
                _state.update { it.copy(isLocating = false) }
            }
        }
    }

    private var locationSwitchReceiver: BroadcastReceiver? = null

    /** Follows the quick-settings location switch while the app is visible. */
    private fun registerLocationSwitchReceiver() {
        if (locationSwitchReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                val enabled = locationSource.isLocationEnabled()
                if (enabled == _state.value.locationEnabled) return
                _state.update { it.copy(locationEnabled = enabled) }
                startLocating()
            }
        }
        val filter = IntentFilter().apply {
            addAction(LocationManager.MODE_CHANGED_ACTION)
            addAction(LocationManager.PROVIDERS_CHANGED_ACTION)
        }
        ContextCompat.registerReceiver(app, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        locationSwitchReceiver = receiver
    }

    private fun unregisterLocationSwitchReceiver() {
        locationSwitchReceiver?.let { runCatching { app.unregisterReceiver(it) } }
        locationSwitchReceiver = null
    }

    private suspend fun onNewLocation(l: Location) {
        val previous = _state.value.location
        val altitude = if (l.hasAltitude()) l.altitude else previous?.altitude
        val moved = previous == null || distanceMeters(previous, l) > 1000
        val loc = SavedLocation(l.latitude, l.longitude, altitude, if (moved) "" else previous?.name ?: "")
        prefs.lastLocation = loc
        _state.update { it.copy(location = loc) }
        if (moved || forecast == null) {
            store.forecastNear(loc.latitude, loc.longitude)?.let { applyForecast(it) }
            fetchUv(force = true)
        }
        if (loc.name.isEmpty()) {
            val name = locationSource.placeName(l)
            if (name.isNotEmpty()) {
                val named = loc.copy(name = name)
                prefs.lastLocation = named
                _state.update { it.copy(location = named) }
                updateWidget(force = true)
            }
        }
    }

    private fun distanceMeters(a: SavedLocation, b: Location): Float {
        val out = FloatArray(1)
        Location.distanceBetween(a.latitude, a.longitude, b.latitude, b.longitude, out)
        return out[0]
    }

    fun retry() = fetchUv(force = true)

    private fun fetchUv(force: Boolean) {
        val loc = _state.value.location ?: return
        val now = System.currentTimeMillis()
        if (!force && now - lastFetchAttempt < 5 * 60_000) return
        if (_state.value.isLoading) return
        lastFetchAttempt = now
        _state.update { it.copy(isLoading = true) }
        scope.launch {
            try {
                val fresh = OpenMeteo.fetch(loc.latitude, loc.longitude, loc.altitude)
                store.putForecast(fresh)
                val merged = store.forecastNear(loc.latitude, loc.longitude) ?: fresh
                applyForecast(merged)
                _state.update { it.copy(isOffline = false, hasNoData = false, isLoading = false) }
                scheduleSunNotifications()
            } catch (e: Exception) {
                val cached = store.forecastNear(loc.latitude, loc.longitude)
                if (cached != null && cached.day(now / 1000) != null) {
                    applyForecast(cached)
                    _state.update { it.copy(isOffline = true, hasNoData = false, isLoading = false) }
                } else {
                    _state.update { it.copy(isOffline = true, hasNoData = true, isLoading = false) }
                }
            }
            recomputeRate()
            updateWidget(force = true)
        }
    }

    private fun applyForecast(f: UvForecast, nowMillis: Long = System.currentTimeMillis()) {
        forecast = f
        val now = nowMillis / 1000
        _state.update {
            it.copy(
                currentUv = f.uvAt(now) ?: 0.0,
                cloudCover = f.cloudCoverAt(now) ?: 0.0,
                today = f.day(now),
                tomorrow = f.day(now, 1),
                lastSuccessfulUpdateMillis = f.fetchedAtMillis,
            )
        }
    }

    // endregion

    // region Settings

    fun setClothing(v: ClothingLevel) {
        prefs.clothing = v; _state.update { it.copy(clothing = v) }; recomputeRate()
    }

    fun setSunscreen(v: SunscreenLevel) {
        prefs.sunscreen = v; _state.update { it.copy(sunscreen = v) }; recomputeRate()
    }

    fun setSkinType(v: SkinType) {
        prefs.skinType = v; _state.update { it.copy(skinType = v) }; recomputeRate()
    }

    fun setAge(v: Int?) {
        prefs.age = v; _state.update { it.copy(age = v) }; recomputeRate()
    }

    fun setHealthConnectEnabled(enabled: Boolean) {
        prefs.healthConnectEnabled = enabled
        _state.update { it.copy(healthConnectEnabled = enabled) }
    }

    // endregion

    // region Vitamin D

    private fun rateAt(uv: Double, atMillis: Long): Double {
        val s = _state.value
        val quality = VitaminDModel.uvQualityFactor(
            Instant.ofEpochMilli(atMillis).atZone(ZoneId.systemDefault()).toLocalTime(),
        )
        return VitaminDModel.hourlyRate(uv, s.clothing, s.sunscreen, s.skinType, s.age, quality, s.adaptationFactor)
    }

    private fun recomputeRate() {
        val s = _state.value
        val quality = VitaminDModel.uvQualityFactor(LocalTime.now())
        val rate = VitaminDModel.hourlyRate(s.currentUv, s.clothing, s.sunscreen, s.skinType, s.age, quality, s.adaptationFactor)
        _state.update { it.copy(rateIuPerHour = rate, qualityFactor = quality) }
    }

    private suspend fun refreshTotals() {
        val zone = ZoneId.systemDefault()
        val startOfDay = LocalDate.now().atStartOfDay(zone).toInstant().toEpochMilli()
        val endOfDay = LocalDate.now().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val now = System.currentTimeMillis()
        val today = store.totalBetween(startOfDay, endOfDay)
        val week = store.totalBetween(now - 7L * 24 * 3600 * 1000, now + 1)
        _state.update { it.copy(todayBase = today, adaptationFactor = VitaminDModel.adaptationFactor(week)) }
        recomputeRate()
    }

    /**
     * Adds vitamin D and MED from [lastUpdateMillis] to [now]. Gaps (app in background)
     * are integrated minute by minute over the hourly forecast rather than at a single UV.
     */
    private fun accumulate(now: Long) {
        if (lastUpdateMillis == 0L || now <= lastUpdateMillis) {
            lastUpdateMillis = now
            return
        }
        val s = _state.value
        var t = lastUpdateMillis
        var iu = s.sessionIu
        var med = s.medFraction
        while (t < now) {
            val step = min(60_000L, now - t)
            val uv = forecast?.uvAt((t + step / 2) / 1000) ?: s.currentUv
            val seconds = step / 1000.0
            iu += rateAt(uv, t + step / 2) * seconds / 3600.0
            med += VitaminDModel.medFractionPerSecond(s.skinType, uv) * seconds
            t += step
        }
        lastUpdateMillis = now
        lastUv = s.currentUv
        _state.update { it.copy(sessionIu = iu, medFraction = med) }
        burnWarned = burnWarned || prefs.activeSession?.burnWarned == true
        if (med >= 0.8 && !burnWarned) {
            burnWarned = true
            notifier.cancel(Notifier.Kind.BURN_WARNING)
            notifier.post(
                Notifier.Kind.BURN_WARNING,
                app.getString(R.string.notif_burn_title),
                app.getString(R.string.notif_burn_body),
            )
            persistSession()
        }
    }

    fun startSession() {
        val s = _state.value
        if (s.isTracking || s.currentUv <= 0) return
        val now = System.currentTimeMillis()
        lastUpdateMillis = now
        lastUv = s.currentUv
        burnWarned = false
        _state.update { it.copy(isTracking = true, sessionStartMillis = now, sessionIu = 0.0, medFraction = 0.0) }
        persistSession()
        scheduleBurnWarning()
        startTicker()
        updateWidget(force = true)
    }

    /**
     * Ends the running session. With [save], stores it (and exports it to Health Connect if
     * enabled). If [endMillis] is earlier than now, the amount is scaled to that duration.
     */
    fun finishSession(endMillis: Long, save: Boolean) {
        if (!_state.value.isTracking) return
        val now = System.currentTimeMillis()
        accumulate(now)
        val s = _state.value
        val start = s.sessionStartMillis ?: now
        val end = endMillis.coerceIn(start, now)
        val fraction = if (now > start) (end - start).toDouble() / (now - start) else 1.0
        val amount = s.sessionIu * fraction

        notifier.cancel(Notifier.Kind.BURN_WARNING)
        prefs.activeSession = null
        lastUpdateMillis = 0
        _state.update { it.copy(isTracking = false, sessionStartMillis = null, sessionIu = 0.0, medFraction = 0.0) }
        startTicker()

        scope.launch {
            if (save && amount > 0) {
                saveEntry(
                    ExposureEntry(
                        startMillis = start, endMillis = end, iu = amount, manual = false,
                        clothing = s.clothing.value, sunscreen = s.sunscreen.spf, skinType = s.skinType.type,
                    ),
                )
            }
            refreshTotals()
            updateWidget(force = true)
        }
    }

    private suspend fun saveEntry(entry: ExposureEntry) {
        store.addEntry(entry)
        if (prefs.healthConnectEnabled &&
            healthConnect.writeVitaminD(entry.iu, entry.startMillis, entry.endMillis, entry.manual)
        ) {
            store.markSavedToHealthConnect(entry)
        }
    }

    /** Estimate for a past exposure today, using cached hourly UV where available. */
    suspend fun estimateManual(
        startMillis: Long,
        endMillis: Long,
        clothing: ClothingLevel,
        sunscreen: SunscreenLevel,
    ): ManualEstimate? {
        if (endMillis <= startMillis) return null
        val s = _state.value
        val loc = s.location ?: return null
        val f = forecast ?: store.forecastNear(loc.latitude, loc.longitude)
        val times = buildList {
            add(startMillis)
            var h = (startMillis / 3_600_000 + 1) * 3_600_000
            while (h < endMillis) {
                add(h); h += 3_600_000
            }
            add(endMillis)
        }
        var estimated = false
        val points = times.map { t ->
            val uv = f?.uvAt(t / 1000) ?: run {
                estimated = true
                val elevation = Astronomy.solarElevationDegrees(
                    Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()), loc.latitude, loc.longitude,
                )
                val peak = max(s.today?.maxUv ?: 0.0, max(s.currentUv, 5.0))
                if (elevation <= 0) 0.0 else peak * sin(Math.toRadians(elevation))
            }
            t to uv
        }
        var total = 0.0
        for (i in 0 until points.size - 1) {
            val minutes = (points[i + 1].first - points[i].first) / 60_000.0
            total += VitaminDModel.amountFor(
                points[i].second, minutes, clothing, sunscreen, s.skinType, s.age, s.adaptationFactor,
            )
        }
        return ManualEstimate(points, total, estimated)
    }

    fun saveManual(startMillis: Long, endMillis: Long, iu: Double, clothing: ClothingLevel, sunscreen: SunscreenLevel) {
        if (iu <= 0) return
        val s = _state.value
        scope.launch {
            saveEntry(
                ExposureEntry(
                    startMillis = startMillis, endMillis = endMillis, iu = iu, manual = true,
                    clothing = clothing.value, sunscreen = sunscreen.spf, skinType = s.skinType.type,
                ),
            )
            refreshTotals()
            updateWidget(force = true)
        }
    }

    /** Called from the widget deep link. */
    fun toggleFromWidget() {
        val s = _state.value
        if (s.isTracking) {
            if (s.sessionIu > 0) completionRequested.value = true else finishSession(System.currentTimeMillis(), save = false)
        } else {
            startSession()
        }
    }

    private fun restoreSession() {
        val saved = prefs.activeSession ?: return
        val zone = ZoneId.systemDefault()
        val startDate = Instant.ofEpochMilli(saved.startMillis).atZone(zone).toLocalDate()
        if (startDate != LocalDate.now(zone)) {
            prefs.activeSession = null
            return
        }
        lastUv = saved.lastUv
        lastUpdateMillis = saved.lastUpdateMillis
        burnWarned = saved.burnWarned
        _state.update {
            it.copy(
                isTracking = true,
                sessionStartMillis = saved.startMillis,
                sessionIu = saved.iu,
                medFraction = saved.medFraction,
            )
        }
    }

    private fun persistSession() {
        val s = _state.value
        lastSessionSave = System.currentTimeMillis()
        if (!s.isTracking) {
            prefs.activeSession = null
            return
        }
        prefs.activeSession = ActiveSession(
            startMillis = s.sessionStartMillis ?: lastSessionSave,
            iu = s.sessionIu,
            medFraction = s.medFraction,
            lastUv = lastUv,
            lastUpdateMillis = lastUpdateMillis,
            burnWarned = burnWarned || prefs.activeSession?.burnWarned == true,
        )
    }

    /** Schedules the 80 %-of-MED warning so it also arrives while the app is closed. */
    private fun scheduleBurnWarning() {
        lastBurnSchedule = System.currentTimeMillis()
        val s = _state.value
        val perSecond = VitaminDModel.medFractionPerSecond(s.skinType, s.currentUv)
        if (!s.isTracking || burnWarned || perSecond <= 0) {
            notifier.cancel(Notifier.Kind.BURN_WARNING)
            return
        }
        val seconds = ((0.8 - s.medFraction) / perSecond).coerceAtLeast(1.0)
        notifier.schedule(
            Notifier.Kind.BURN_WARNING,
            System.currentTimeMillis() + (seconds * 1000).toLong(),
            app.getString(R.string.notif_burn_title),
            app.getString(R.string.notif_burn_body),
        )
    }

    private fun scheduleSunNotifications() {
        val today = _state.value.today ?: return
        val todayIso = LocalDate.now().toString()
        if (prefs.sunNotificationsScheduledFor == todayIso) return
        val maxUv = today.maxUv.toInt()
        notifier.schedule(
            Notifier.Kind.SUNRISE, today.sunrise * 1000,
            app.getString(R.string.notif_sunrise_title), app.getString(R.string.notif_sunrise_body, maxUv),
        )
        val noon = (today.sunrise + today.sunset) / 2 * 1000
        notifier.schedule(
            Notifier.Kind.SOLAR_NOON, noon - 30 * 60_000,
            app.getString(R.string.notif_noon_title), app.getString(R.string.notif_noon_body, maxUv),
        )
        notifier.schedule(
            Notifier.Kind.SUNSET, today.sunset * 1000,
            app.getString(R.string.notif_sunset_title), app.getString(R.string.notif_sunset_body),
        )
        prefs.sunNotificationsScheduledFor = todayIso
    }

    // endregion

    private fun updateWidget(force: Boolean) {
        val now = System.currentTimeMillis()
        val s = _state.value
        prefs.widget = WidgetSnapshot(
            uv = s.currentUv,
            todayTotal = s.todayTotal,
            isTracking = s.isTracking,
            rateIuPerHour = s.rateIuPerHour,
            locationName = s.location?.name ?: "",
            altitude = s.location?.altitude ?: 0.0,
            cloudCover = s.cloudCover,
        )
        if (force || now - lastWidgetUpdate >= 60_000) {
            lastWidgetUpdate = now
            scope.launch { runCatching { SunDayWidget().updateAll(app) } }
        }
    }
}
