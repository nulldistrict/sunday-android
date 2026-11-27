/*
 * Sun Day for Android
 * Copyright (C) 2026 Sun Day for Android contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.github.nulldistrict.sunday.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.LocationOff
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.nulldistrict.sunday.LocationStatus
import com.github.nulldistrict.sunday.R
import com.github.nulldistrict.sunday.SunDayController
import com.github.nulldistrict.sunday.SunDayState
import com.github.nulldistrict.sunday.ui.theme.skyGradient
import java.time.Instant
import java.time.ZoneId

private val White = Color.White
private val CardBg = Color.Black.copy(alpha = 0.2f)

enum class SheetKind { CLOTHING, SUNSCREEN, SKIN, AGE, INFO, MANUAL, COMPLETE }

@Composable
fun SunDayScreen(controller: SunDayController) {
    val state by controller.state.collectAsStateWithLifecycle()
    val completionRequested by controller.completionRequested.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = LocalActivity.current
    var sheet by rememberSaveable { mutableStateOf<SheetKind?>(null) }

    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val locationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val canAskAgain = activity != null &&
            ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.ACCESS_COARSE_LOCATION)
        controller.onLocationPermissionResult(canAskAgain)
        if (Build.VERSION.SDK_INT >= 33) notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    val askLocation = {
        locationLauncher.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION))
    }
    val openAppSettings = {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
    // Asks on first launch, and again whenever a one-time grant has expired.
    LaunchedEffect(state.locationStatus) {
        if (state.locationStatus == LocationStatus.UNKNOWN) askLocation()
    }
    val openLocationSettings = {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
        Unit
    }
    val enableLocation = {
        if (state.locationStatus == LocationStatus.BLOCKED) openAppSettings() else askLocation()
    }
    LaunchedEffect(completionRequested) {
        if (completionRequested) {
            sheet = SheetKind.COMPLETE
            controller.completionRequested.value = false
        }
    }

    val local = Instant.ofEpochMilli(state.nowMillis).atZone(ZoneId.systemDefault())
    val gradient = skyGradient(local.hour, local.minute)
    val top by animateColorAsState(gradient[0], tween(1000), label = "skyTop")
    val bottom by animateColorAsState(gradient[1], tween(1000), label = "skyBottom")

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.linearGradient(listOf(top, bottom))),
    ) {
        if (state.hasNoData) {
            NoDataView(
                state = state,
                onEnableLocation = enableLocation,
                onRetry = controller::retry,
            )
        } else {
            Column(
                Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 20.dp)
                    .padding(bottom = if (state.isOffline) 40.dp else 0.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    stringResource(R.string.app_title),
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { sheet = SheetKind.INFO }
                        .padding(horizontal = 8.dp),
                    color = White,
                    fontSize = 40.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp,
                )
                if (state.locationStatus == LocationStatus.DENIED || state.locationStatus == LocationStatus.BLOCKED) {
                    LocationWarning(state, enableLocation)
                } else if (state.locationStatus == LocationStatus.GRANTED && !state.locationEnabled) {
                    LocationWarning(state, openLocationSettings)
                }
                UvCard(state = state, onEnableLocation = enableLocation)
                VitaminDCard(state)
                ExposureButtons(
                    state = state,
                    onToggle = {
                        if (state.isTracking) {
                            if (state.sessionIu > 0) {
                                sheet = SheetKind.COMPLETE
                            } else {
                                controller.finishSession(System.currentTimeMillis(), save = false)
                            }
                        } else {
                            controller.startSession()
                        }
                    },
                    onManual = { sheet = SheetKind.MANUAL },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SelectorCard(stringResource(R.string.label_clothing), stringResource(state.clothing.shortLabel)) {
                        sheet = SheetKind.CLOTHING
                    }
                    SelectorCard(stringResource(R.string.label_sunscreen), stringResource(state.sunscreen.label)) {
                        sheet = SheetKind.SUNSCREEN
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SelectorCard(stringResource(R.string.label_skin_type), stringResource(state.skinType.label)) {
                        sheet = SheetKind.SKIN
                    }
                    SelectorCard(
                        stringResource(R.string.label_age),
                        state.age?.toString() ?: stringResource(R.string.age_not_set),
                    ) { sheet = SheetKind.AGE }
                }
            }
        }

        AnimatedVisibility(
            visible = state.isOffline && !state.hasNoData,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically { it },
            exit = slideOutVertically { it },
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Color(0xE6FF9800))
                    .navigationBarsPadding()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.WifiOff, null, tint = White, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(7.dp))
                val last = state.lastSuccessfulUpdateMillis
                Text(
                    if (last != null) {
                        stringResource(R.string.offline_cached, formatTimeAgo(context, last, state.nowMillis))
                    } else {
                        stringResource(R.string.offline_no_cache)
                    },
                    color = White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }

    Sheets(
        sheet = sheet,
        state = state,
        controller = controller,
        onDismiss = { sheet = null },
    )
}

@Composable
private fun NoDataView(state: SunDayState, onEnableLocation: () -> Unit, onRetry: () -> Unit) {
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Filled.WifiOff, null, tint = White.copy(alpha = 0.6f), modifier = Modifier.size(60.dp))
        Text(stringResource(R.string.no_data_title), color = White, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
        if (state.locationStatus == LocationStatus.DENIED || state.locationStatus == LocationStatus.BLOCKED) {
            Text(
                stringResource(R.string.no_data_location),
                color = White.copy(alpha = 0.8f), fontSize = 16.sp, textAlign = TextAlign.Center,
            )
            PillButton(
                stringResource(
                    if (state.locationStatus == LocationStatus.BLOCKED) R.string.open_settings else R.string.allow_location,
                ),
                onEnableLocation,
            )
        } else {
            Text(
                stringResource(R.string.no_data_internet),
                color = White.copy(alpha = 0.8f), fontSize = 16.sp, textAlign = TextAlign.Center,
            )
            if (state.location != null) {
                if (state.isLoading) CircularProgressIndicator(color = White) else PillButton(stringResource(R.string.retry), onRetry)
            }
        }
    }
}

/** Shown while location is refused, so the user knows why UV may be missing or stale. */
@Composable
private fun LocationWarning(state: SunDayState, onAction: () -> Unit) {
    // Permission is granted but the device-wide switch is off.
    val switchedOff = state.locationStatus == LocationStatus.GRANTED
    val title = if (switchedOff) R.string.location_off_title else R.string.location_denied_title
    val body = when {
        state.location != null -> R.string.location_denied_cached
        switchedOff -> R.string.location_off_body
        else -> R.string.location_denied_body
    }
    val action = when {
        switchedOff -> R.string.turn_on
        state.locationStatus == LocationStatus.BLOCKED -> R.string.open_settings
        else -> R.string.allow_location
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFFB3261E).copy(alpha = 0.55f))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Icons.Filled.LocationOff, null, tint = White, modifier = Modifier.size(22.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(title), color = White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(
                stringResource(body),
                color = White.copy(alpha = 0.85f), fontSize = 12.sp,
            )
        }
        TextButton(onClick = onAction) {
            Text(
                stringResource(action),
                color = White, fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun PillButton(text: String, onClick: () -> Unit) {
    Text(
        text,
        Modifier
            .clip(RoundedCornerShape(25.dp))
            .background(White.copy(alpha = 0.2f))
            .clickable(onClick = onClick)
            .padding(horizontal = 30.dp, vertical = 12.dp),
        color = White,
        fontSize = 16.sp,
        fontWeight = FontWeight.Medium,
    )
}

@Composable
private fun Card(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(CardBg)
            .padding(vertical = 20.dp, horizontal = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content,
    )
}

@Composable
private fun Caption(text: String, size: TextUnit = 10.sp, alpha: Float = 0.6f) {
    Text(
        text,
        color = White.copy(alpha = alpha),
        fontSize = size,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.4.sp,
    )
}

@Composable
private fun UvCard(state: SunDayState, onEnableLocation: () -> Unit) {
    val context = LocalContext.current
    Card {
        if (state.locationStatus != LocationStatus.GRANTED && state.location == null) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Filled.LocationOff, null, tint = White.copy(alpha = 0.7f), modifier = Modifier.size(40.dp))
                Caption(stringResource(R.string.location_required), size = 12.sp, alpha = 0.7f)
                Text(
                    stringResource(R.string.enable_location),
                    Modifier.clip(RoundedCornerShape(20.dp)).background(White.copy(alpha = 0.2f))
                        .clickable(onClick = onEnableLocation).padding(horizontal = 20.dp, vertical = 8.dp),
                    color = White, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                )
            }
        } else {
            Caption(stringResource(R.string.uv_index), size = 12.sp, alpha = 0.7f)
            Box(contentAlignment = Alignment.Center) {
                Text(
                    formatOneDecimal(state.currentUv),
                    color = White, fontSize = 72.sp, fontWeight = FontWeight.Bold,
                )
                if ((state.isLoading || state.isLocating) && state.today == null) CircularProgressIndicator(color = White)
            }
            if (state.isLocating && state.location == null) {
                Text(
                    stringResource(R.string.locating_hint),
                    color = White.copy(alpha = 0.8f), fontSize = 12.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Stat(
                stringResource(R.string.burn_limit),
                if (state.currentUv <= 0) "---" else formatMinutesShort(context, state.burnMinutes),
            )
            Stat(
                stringResource(if (state.showTomorrow) R.string.max_tomorrow else R.string.max_uv),
                formatOneDecimal(state.displayMaxUv),
            )
            Stat(
                stringResource(R.string.sunrise),
                formatTime(context, state.displaySunrise?.times(1000)),
                if (state.showTomorrow) stringResource(R.string.tomorrow) else null,
            )
            Stat(
                stringResource(R.string.sunset),
                formatTime(context, state.displaySunset?.times(1000)),
                if (state.showTomorrow) stringResource(R.string.tomorrow) else null,
            )
        }

        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(15.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (state.currentUv <= 0 && state.cloudCover < 70) {
                    MoonIcon(state.moon.phaseFraction, 11.dp)
                } else {
                    val icon = when {
                        state.currentUv <= 0 -> Icons.Filled.Cloud
                        state.cloudCover <= 0 -> Icons.Outlined.WbSunny
                        state.cloudCover > 50 -> Icons.Filled.Cloud
                        else -> Icons.Outlined.Cloud
                    }
                    SmallIcon(icon)
                }
                Spacer(Modifier.width(5.dp))
                SmallText(stringResource(R.string.clouds_percent, state.cloudCover.toInt()))
            }
            val altitude = state.location?.altitude
            if (altitude != null && altitude > 100) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SmallIcon(Icons.Filled.Terrain)
                    Spacer(Modifier.width(5.dp))
                    SmallText(stringResource(R.string.altitude_m, altitude.toInt()))
                }
            }
        }
        val name = state.location?.name.orEmpty()
        if (name.isNotEmpty()) {
            Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                SmallIcon(Icons.Filled.LocationOn)
                Spacer(Modifier.width(5.dp))
                SmallText(name)
            }
        }

        if (state.isVitaminDWinter) {
            Row(
                Modifier.padding(top = 10.dp).clip(RoundedCornerShape(10.dp))
                    .background(Color.Yellow.copy(alpha = 0.2f)).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Warning, null, tint = Color.Yellow, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(stringResource(R.string.winter_title), color = Color.Yellow, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        stringResource(R.string.winter_body, kotlin.math.abs(state.location?.latitude ?: 0.0).toInt()),
                        color = White.copy(alpha = 0.8f), fontSize = 11.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun SmallIcon(icon: ImageVector) =
    Icon(icon, null, tint = White.copy(alpha = 0.6f), modifier = Modifier.size(11.dp))

@Composable
private fun SmallText(text: String) =
    Text(text, color = White.copy(alpha = 0.6f), fontSize = 11.sp, fontWeight = FontWeight.Medium)

@Composable
private fun RowScope.Stat(label: String, value: String, note: String? = null) {
    Column(
        Modifier.weight(1f),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(label, color = White.copy(alpha = 0.6f), fontSize = 9.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        BasicText(
            value,
            style = TextStyle(color = White, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = 20.sp),
        )
        Text(note ?: " ", color = White.copy(alpha = 0.5f), fontSize = 8.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun VitaminDCard(state: SunDayState) {
    val context = LocalContext.current
    Card {
        Row(horizontalArrangement = Arrangement.spacedBy(15.dp), verticalAlignment = Alignment.Top) {
            VitaminDColumn(
                label = stringResource(if (state.isTracking) R.string.rate else R.string.potential),
                value = formatVitaminD(state.rateIuPerHour / 60.0),
                unit = stringResource(R.string.iu_per_min),
            )
            VitaminDColumn(
                label = stringResource(R.string.session),
                value = formatVitaminD(state.sessionIu),
                unit = if (state.isTracking && state.sessionStartMillis != null) {
                    formatSessionDuration(context, state.sessionStartMillis, state.nowMillis)
                } else {
                    stringResource(R.string.not_tracking)
                },
                unitAlpha = if (state.isTracking) 0.6f else 0.4f,
            )
            VitaminDColumn(
                label = stringResource(R.string.today),
                value = formatTotal(state.todayTotal),
                unit = stringResource(R.string.iu_total),
            )
        }
    }
}

@Composable
private fun RowScope.VitaminDColumn(label: String, value: String, unit: String, unitAlpha: Float = 0.6f) {
    Column(
        Modifier.weight(1f).widthIn(min = 90.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Caption(label)
        Text(value, color = White, fontSize = 26.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(unit, color = White.copy(alpha = unitAlpha), fontSize = 12.sp, maxLines = 1)
    }
}

@Composable
private fun ExposureButtons(state: SunDayState, onToggle: () -> Unit, onManual: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val canStart = state.currentUv > 0
    val enabled = state.isTracking || canStart
    val pulse = rememberInfiniteTransition(label = "pulse")
    val pulseAlpha by pulse.animateFloat(
        initialValue = 1f, targetValue = 0.4f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "pulseAlpha",
    )
    val bg by animateColorAsState(if (state.isTracking) Color.Yellow.copy(alpha = 0.3f) else CardBg, label = "toggleBg")

    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            Modifier
                .weight(1f)
                .clip(RoundedCornerShape(15.dp))
                .background(bg)
                .clickable(enabled = enabled) {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onToggle()
                }
                .alpha(if (enabled) 1f else 0.6f)
                .padding(vertical = 20.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when {
                state.isTracking -> Icon(
                    Icons.Filled.WbSunny, null, tint = White,
                    modifier = Modifier.size(24.dp).alpha(pulseAlpha),
                )
                !canStart -> MoonIcon(state.moon.phaseFraction, 22.dp)
                else -> Icon(Icons.Outlined.WbSunny, null, tint = White, modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.width(8.dp))
            Text(
                stringResource(
                    when {
                        state.isTracking -> R.string.end
                        !canStart -> R.string.no_uv
                        else -> R.string.begin
                    },
                ),
                color = White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
            )
        }
        Box(
            Modifier
                .clip(RoundedCornerShape(15.dp))
                .background(CardBg)
                .clickable(enabled = !state.isTracking) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onManual()
                }
                .alpha(if (state.isTracking) 0.4f else 1f)
                .padding(vertical = 20.dp)
                .width(60.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.History, stringResource(R.string.log_past_exposure), tint = White, modifier = Modifier.size(24.dp))
        }
    }
}

@Composable
private fun RowScope.SelectorCard(label: String, value: String, onClick: () -> Unit) {
    Column(
        Modifier
            .weight(1f)
            .clip(RoundedCornerShape(15.dp))
            .background(CardBg)
            .clickable(onClick = onClick)
            .padding(vertical = 15.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Caption(label, alpha = 0.7f)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(value, color = White, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            Icon(Icons.Filled.KeyboardArrowDown, null, tint = White, modifier = Modifier.size(16.dp))
        }
    }
}

/** Shared by the sheets: save button, with a heart when Health Connect export is on. */
@Composable
internal fun SaveButton(text: String, showHeart: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .background(White.copy(alpha = 0.2f))
            .clickable(enabled = enabled, onClick = onClick)
            .alpha(if (enabled) 1f else 0.5f)
            .padding(vertical = 16.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showHeart) {
            Icon(Icons.Filled.Favorite, null, tint = White, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, color = White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun PlainButton(text: String, alpha: Float = 1f, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Text(text, color = White.copy(alpha = alpha), fontSize = 16.sp, fontWeight = FontWeight.Medium)
    }
}
