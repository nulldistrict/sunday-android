/*
 * Sun Day for Android
 * Copyright (C) 2026 Sun Day for Android contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.github.nulldistrict.sunday.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import com.github.nulldistrict.sunday.ManualEstimate
import com.github.nulldistrict.sunday.R
import com.github.nulldistrict.sunday.SunDayController
import com.github.nulldistrict.sunday.SunDayState
import com.github.nulldistrict.sunday.core.ClothingLevel
import com.github.nulldistrict.sunday.core.SkinType
import com.github.nulldistrict.sunday.core.SunscreenLevel
import com.github.nulldistrict.sunday.core.VitaminDModel
import com.github.nulldistrict.sunday.platform.HealthConnect
import com.github.nulldistrict.sunday.ui.theme.DaySky
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

private val White = Color.White
private val CardBg = Color.Black.copy(alpha = 0.2f)

@Composable
fun Sheets(sheet: SheetKind?, state: SunDayState, controller: SunDayController, onDismiss: () -> Unit) {
    when (sheet) {
        null -> Unit
        SheetKind.CLOTHING -> ClothingPicker(state.clothing, { controller.setClothing(it); onDismiss() }, onDismiss)
        SheetKind.SUNSCREEN -> SunscreenPicker(state.sunscreen, { controller.setSunscreen(it); onDismiss() }, onDismiss)
        SheetKind.SKIN -> SkinTypePicker(state.skinType, { controller.setSkinType(it); onDismiss() }, onDismiss)
        SheetKind.AGE -> AgePicker(state.age, { controller.setAge(it); onDismiss() }, onDismiss)
        SheetKind.INFO -> InfoSheet(state, controller, onDismiss)
        SheetKind.MANUAL -> ManualExposureSheet(state, controller, onDismiss)
        SheetKind.COMPLETE -> {
            val start = state.sessionStartMillis
            if (!state.isTracking || start == null) onDismiss() else SessionCompletionSheet(state, start, controller, onDismiss)
        }
    }
}

// region Pickers

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PickerSheet(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface) {
        Column(Modifier.navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.done)) }
            }
            Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 12.dp), content = content)
        }
    }
}

@Composable
private fun PickerRow(selected: Boolean, onClick: () -> Unit, content: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f)) { content() }
        if (selected) Icon(Icons.Filled.Check, null, tint = MaterialTheme.colorScheme.secondary)
    }
}

@Composable
private fun ClothingPicker(selected: ClothingLevel, onSelect: (ClothingLevel) -> Unit, onDismiss: () -> Unit) {
    PickerSheet(stringResource(R.string.title_clothing), onDismiss) {
        ClothingLevel.entries.forEach { level ->
            PickerRow(level == selected, { onSelect(level) }) { Text(stringResource(level.label)) }
        }
    }
}

@Composable
private fun SunscreenPicker(selected: SunscreenLevel, onSelect: (SunscreenLevel) -> Unit, onDismiss: () -> Unit) {
    PickerSheet(stringResource(R.string.title_sunscreen), onDismiss) {
        SunscreenLevel.entries.forEach { level ->
            PickerRow(level == selected, { onSelect(level) }) {
                Column {
                    Text(stringResource(level.label), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(level.detail), style = MaterialTheme.typography.bodyMedium, color = White.copy(alpha = 0.6f))
                }
            }
        }
    }
}

@Composable
private fun SkinTypePicker(selected: SkinType, onSelect: (SkinType) -> Unit, onDismiss: () -> Unit) {
    PickerSheet(stringResource(R.string.title_skin_type), onDismiss) {
        SkinType.entries.forEach { type ->
            PickerRow(type == selected, { onSelect(type) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(30.dp).clip(CircleShape).background(Color(type.swatch))
                            .border(1.dp, Color.Gray.copy(alpha = 0.3f), CircleShape),
                    )
                    Column(Modifier.padding(start = 16.dp)) {
                        Text(stringResource(R.string.skin_type_n, type.type), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(type.label), style = MaterialTheme.typography.bodyMedium, color = White.copy(alpha = 0.7f))
                        Text(stringResource(type.detail), style = MaterialTheme.typography.bodySmall, color = White.copy(alpha = 0.55f))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AgePicker(selected: Int?, onSelect: (Int?) -> Unit, onDismiss: () -> Unit) {
    val ages = (1..110).toList()
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = ((selected ?: 30) - 3).coerceAtLeast(0))
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface) {
        Column(Modifier.navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.title_age), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.done)) }
            }
            Text(
                stringResource(R.string.age_explanation),
                Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = White.copy(alpha = 0.6f),
            )
            PickerRow(selected == null, { onSelect(null) }) { Text(stringResource(R.string.age_not_set)) }
            HorizontalDivider()
            LazyColumn(Modifier.heightIn(max = 360.dp), state = listState) {
                items(ages) { age ->
                    PickerRow(age == selected, { onSelect(age) }) { Text(age.toString()) }
                }
            }
        }
    }
}

// endregion

// region Info

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InfoSheet(state: SunDayState, controller: SunDayController, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val hcLauncher = rememberLauncherForActivityResult(HealthConnect.permissionContract()) { granted ->
        controller.setHealthConnectEnabled(granted.containsAll(controller.healthConnect.writePermissions))
    }
    val open = { url: String ->
        context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.title_how_it_works), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.done)) }
            }
            Section(stringResource(R.string.info_about)) {
                InfoText(stringResource(R.string.info_about_1))
                InfoText(stringResource(R.string.info_about_2))
                InfoText(stringResource(R.string.info_about_3))
                Link(stringResource(R.string.info_methodology)) { open(METHODOLOGY_URL) }
            }
            Section(stringResource(R.string.info_current_factors)) {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(White.copy(alpha = 0.06f))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FactorRow(stringResource(R.string.factor_uv), times(VitaminDModel.uvFactor(state.currentUv), 2), stringResource(R.string.factor_uv_detail))
                    FactorRow(stringResource(R.string.factor_quality), percent(state.qualityFactor), stringResource(R.string.factor_quality_detail))
                    FactorRow(stringResource(R.string.label_clothing_title), percent(state.clothing.exposureFactor), stringResource(state.clothing.label))
                    FactorRow(stringResource(R.string.label_sunscreen_title), percent(state.sunscreen.uvTransmissionFactor), stringResource(state.sunscreen.label))
                    FactorRow(stringResource(R.string.label_skin_type_title), percent(state.skinType.vitaminDFactor), stringResource(state.skinType.label))
                    state.age?.let {
                        FactorRow(stringResource(R.string.factor_age), percent(VitaminDModel.ageFactor(it)), stringResource(R.string.factor_age_detail, it))
                    }
                    FactorRow(stringResource(R.string.factor_adaptation), times(state.adaptationFactor, 1), stringResource(R.string.factor_adaptation_detail))
                }
            }
            Section(stringResource(R.string.info_health_connect)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.hc_toggle), style = MaterialTheme.typography.bodyMedium)
                        InfoText(
                            stringResource(if (state.healthConnectAvailable) R.string.hc_explanation else R.string.hc_unavailable),
                        )
                    }
                    Switch(
                        checked = state.healthConnectEnabled,
                        enabled = state.healthConnectAvailable,
                        onCheckedChange = { on ->
                            if (!on) {
                                controller.setHealthConnectEnabled(false)
                            } else {
                                scope.launch {
                                    if (controller.healthConnect.hasPermission()) {
                                        controller.setHealthConnectEnabled(true)
                                    } else {
                                        hcLauncher.launch(controller.healthConnect.writePermissions)
                                    }
                                }
                            }
                        },
                    )
                }
            }
            Section(stringResource(R.string.info_data_sources)) {
                InfoText(stringResource(R.string.source_location))
                InfoText(stringResource(R.string.source_uv))
                Link(stringResource(R.string.source_open_meteo_link)) { open("https://open-meteo.com/") }
                InfoText(stringResource(R.string.source_moon))
                InfoText(stringResource(R.string.source_storage))
            }
            Section(stringResource(R.string.info_license)) {
                InfoText(stringResource(R.string.license_body))
                Link(stringResource(R.string.source_code_link)) { open(SOURCE_URL) }
                Link(stringResource(R.string.license_link)) { open("https://www.gnu.org/licenses/gpl-3.0.html") }
                Link(stringResource(R.string.original_link)) { open(ORIGINAL_URL) }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

private const val SOURCE_URL = "https://github.com/nulldistrict/sunday-android"
private const val ORIGINAL_URL = "https://github.com/jackjackbits/sunday"
private const val METHODOLOGY_URL = "https://github.com/jackjackbits/sunday/blob/main/METHODOLOGY.md"

private fun percent(v: Double) = String.format(Locale.getDefault(), "%.0f%%", v * 100)

private fun times(v: Double, digits: Int) = String.format(Locale.getDefault(), "%.${digits}f×", v)

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        content()
    }
}

@Composable
private fun InfoText(text: String) =
    Text(text, style = MaterialTheme.typography.bodySmall, color = White.copy(alpha = 0.65f))

@Composable
private fun Link(text: String, onClick: () -> Unit) =
    Text(
        text,
        Modifier.clickable(onClick = onClick).padding(vertical = 2.dp),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.secondary,
    )

@Composable
private fun FactorRow(label: String, value: String, detail: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
            Text(detail, style = MaterialTheme.typography.labelSmall, color = White.copy(alpha = 0.55f))
        }
        Text(value, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium)
    }
}

// endregion

// region Session and manual entry

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SkySheet(onDismiss: () -> Unit, title: String, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color.Transparent,
        dragHandle = null,
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(Brush.linearGradient(DaySky))
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Box(Modifier.width(32.dp).height(4.dp).clip(CircleShape).background(White.copy(alpha = 0.5f)))
            Text(title, color = White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Icon(Icons.Filled.WbSunny, null, tint = Color(0xFFFFEB3B), modifier = Modifier.size(60.dp))
            content()
        }
    }
}

@Composable
private fun Caption(text: String) =
    Text(text, color = White.copy(alpha = 0.6f), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)

@Composable
private fun SessionCompletionSheet(state: SunDayState, startMillis: Long, controller: SunDayController, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var endMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val now = state.nowMillis.coerceAtLeast(endMillis)
    val fraction = if (now > startMillis) (endMillis - startMillis).toDouble() / (now - startMillis) else 1.0
    val amount = state.sessionIu * fraction

    SkySheet(onDismiss, stringResource(R.string.title_session_complete)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Caption(stringResource(R.string.vitamin_d_synthesized))
            Text(stringResource(R.string.amount_iu, formatTotal(amount)), color = White, fontSize = 36.sp, fontWeight = FontWeight.Bold)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Caption(stringResource(R.string.session_duration))
            Text(formatSessionDuration(context, startMillis, endMillis), color = White, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
        }
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(CardBg).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Caption(stringResource(R.string.start_time))
            Text(formatTime(context, startMillis), color = White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        }
        TimeField(
            label = stringResource(R.string.end_time),
            millis = endMillis,
            minMillis = startMillis,
            maxMillis = System.currentTimeMillis(),
            onChange = { endMillis = it },
        )
        Spacer(Modifier.height(8.dp))
        SaveButton(stringResource(R.string.save), showHeart = state.healthConnectEnabled) {
            controller.finishSession(endMillis, save = true)
            onDismiss()
        }
        Column {
            PlainButton(stringResource(R.string.continue_tracking)) { onDismiss() }
            PlainButton(stringResource(R.string.end_without_saving), alpha = 0.7f) {
                controller.finishSession(endMillis, save = false)
                onDismiss()
            }
        }
    }
}

@Composable
private fun ManualExposureSheet(state: SunDayState, controller: SunDayController, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val startOfDay = remember { LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() }
    var end by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var start by remember { mutableLongStateOf((end - 3_600_000).coerceAtLeast(startOfDay)) }
    var clothing by remember { mutableStateOf(state.clothing) }
    var sunscreen by remember { mutableStateOf(state.sunscreen) }
    var choosing by remember { mutableStateOf<String?>(null) }
    var estimate by remember { mutableStateOf<ManualEstimate?>(null) }
    var calculating by remember { mutableStateOf(true) }

    LaunchedEffect(start, end, clothing, sunscreen, state.skinType, state.age) {
        calculating = true
        estimate = controller.estimateManual(start, end, clothing, sunscreen)
        calculating = false
    }

    SkySheet(onDismiss, stringResource(R.string.title_log_past)) {
        TimeField(stringResource(R.string.start_time), start, startOfDay, System.currentTimeMillis()) {
            start = it
            if (end <= it) end = minOf(it + 5 * 60_000, System.currentTimeMillis())
        }
        TimeField(stringResource(R.string.end_time), end, start, System.currentTimeMillis()) { end = it }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SmallSelector(Modifier.weight(1f), stringResource(R.string.label_clothing), stringResource(clothing.shortLabel)) { choosing = "clothing" }
            SmallSelector(Modifier.weight(1f), stringResource(R.string.label_sunscreen), stringResource(sunscreen.label)) { choosing = "sunscreen" }
        }

        val e = estimate
        when {
            calculating -> CircularProgressIndicator(color = White)
            e == null -> Text(
                stringResource(if (state.location == null) R.string.error_no_location else R.string.error_no_uv),
                color = Color(0xFFFFCDD2), fontSize = 13.sp,
            )
            else -> {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(CardBg).padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Caption(stringResource(R.string.uv_during_exposure))
                    e.points.forEach { (t, uv) ->
                        Row(Modifier.fillMaxWidth()) {
                            Text(formatTime(context, t), color = White.copy(alpha = 0.8f), fontSize = 12.sp, modifier = Modifier.weight(1f))
                            Text(stringResource(R.string.uv_value, formatOneDecimal(uv)), color = White, fontSize = 12.sp)
                        }
                    }
                    if (e.estimated) {
                        Text(stringResource(R.string.uv_estimated_note), color = White.copy(alpha = 0.6f), fontSize = 11.sp)
                    }
                }
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(CardBg).padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Caption(stringResource(R.string.vitamin_d_estimate))
                    Text(
                        if (e.iu > 0) stringResource(R.string.amount_iu, formatTotal(e.iu)) else "--",
                        color = White, fontSize = 28.sp, fontWeight = FontWeight.Bold,
                    )
                    SaveButton(stringResource(R.string.save), showHeart = state.healthConnectEnabled, enabled = e.iu > 0) {
                        controller.saveManual(start, end, e.iu, clothing, sunscreen)
                        onDismiss()
                    }
                }
            }
        }
        PlainButton(stringResource(R.string.cancel)) { onDismiss() }
    }

    when (choosing) {
        "clothing" -> ClothingPicker(clothing, { clothing = it; choosing = null }, { choosing = null })
        "sunscreen" -> SunscreenPicker(sunscreen, { sunscreen = it; choosing = null }, { choosing = null })
    }
}

@Composable
private fun SmallSelector(modifier: Modifier, label: String, value: String, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(15.dp)).background(CardBg).clickable(onClick = onClick).padding(vertical = 15.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Caption(label)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(value, color = White, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            Icon(Icons.Filled.KeyboardArrowDown, null, tint = White, modifier = Modifier.size(16.dp))
        }
    }
}

/** Today's time of day, restricted to [minMillis]…[maxMillis]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeField(label: String, millis: Long, minMillis: Long, maxMillis: Long, onChange: (Long) -> Unit) {
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(CardBg).clickable { open = true }.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Caption(label)
        Text(formatTime(context, millis), color = White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
    }
    if (open) {
        val zone = ZoneId.systemDefault()
        val local = Instant.ofEpochMilli(millis).atZone(zone)
        val pickerState = rememberTimePickerState(
            initialHour = local.hour,
            initialMinute = local.minute,
            is24Hour = android.text.format.DateFormat.is24HourFormat(context),
        )
        AlertDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = {
                    val day = Instant.ofEpochMilli(maxMillis).atZone(zone).toLocalDate()
                    val picked = day.atTime(pickerState.hour, pickerState.minute).atZone(zone).toInstant().toEpochMilli()
                    onChange(picked.coerceIn(minMillis, maxMillis))
                    open = false
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.cancel)) } },
            text = { TimePicker(pickerState) },
        )
    }
}

// endregion
