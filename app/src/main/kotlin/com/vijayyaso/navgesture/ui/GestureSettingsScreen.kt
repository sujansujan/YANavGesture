// Copyright (C) 2026  Henrique Almeida <me@h3nc4.com>
// Modified (C) 2026  Sujan (YANavGesture) - 2026-11-30
//
// This file is part of HyperGesture.
//
// This program is free software: you can redistribute it and/or modify
// it under the terms of the GNU General Public License as published by
// the Free Software Foundation, either version 3 of the License, or
// (at your option) any later version.
//
// This program is distributed in the hope that it will be useful,
// but WITHOUT ANY WARRANTY; without even the implied warranty of
// MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
// GNU General Public License for more details.
//
// You should have received a copy of the GNU General Public License
// along with this program.  If not, see <https://www.gnu.org/licenses/>.

package com.vijayyaso.navgesture.ui

import android.Manifest
import android.content.pm.PackageManager
import android.view.HapticFeedbackConstants
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.vijayyaso.navgesture.BuildConfig
import com.vijayyaso.navgesture.R
import com.vijayyaso.navgesture.gesture.BubbleColor
import com.vijayyaso.navgesture.gesture.GestureConfiguration
import com.vijayyaso.navgesture.gesture.HapticStyle
import com.vijayyaso.navgesture.gesture.SwipeKind
import com.vijayyaso.navgesture.gesture.SwipeWarning
import com.vijayyaso.navgesture.gesture.swipeWarnings
import com.vijayyaso.navgesture.navigation.GestureBarHider
import com.vijayyaso.navgesture.navigation.GestureBarHider.BarState
import com.vijayyaso.navgesture.settings.PackageListStore
import com.vijayyaso.navgesture.settings.SettingsBackup
import com.vijayyaso.navgesture.settings.SettingsSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import kotlin.math.roundToLong

@Composable
internal fun GestureSettingsScreen(model: AppModel, onOpen: (Screen) -> Unit) {
    val configuration = model.configuration
    var adjustOpen by rememberSaveable { mutableStateOf(false) }
    var independentSides by rememberSaveable { mutableStateOf(configuration.hasIndependentSideZones) }
    var selectedSide by rememberSaveable { mutableStateOf(com.vijayyaso.navgesture.gesture.ScreenEdge.RIGHT) }
    if (configuration.hasIndependentSideZones && !independentSides) {
        independentSides = true
    }

    SettingsGroup(title = stringResource(R.string.section_edges)) {
        // One child, so no line cuts through the touch-area block.
        Column(modifier = Modifier.padding(vertical = 12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            ) {
                Text(
                    text = stringResource(R.string.label_edge_width),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = stringResource(R.string.value_dp, configuration.edgeWidthDp.roundToInt()),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Text(
                text = stringResource(R.string.label_edge_width_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
            )
            FilledTonalButton(
                onClick = { adjustOpen = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 8.dp)
                    .testTag(TestTags.EDGE_AREA_ADJUST),
            ) {
                Text(stringResource(R.string.edge_area_adjust))
            }
            Text(
                text = stringResource(R.string.edge_area_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp),
            )
        }
        SideTriggerZoneControls(
            configuration = configuration,
            independentSides = independentSides,
            selectedSide = selectedSide,
            onSelectSide = { selectedSide = it },
            onUpdate = { height, position ->
                model.update { current ->
                    if (!independentSides) {
                        current.copy(
                            leftSideHeightPercent = height,
                            leftSidePositionPercent = position,
                            rightSideHeightPercent = height,
                            rightSidePositionPercent = position,
                        )
                    } else if (selectedSide == com.vijayyaso.navgesture.gesture.ScreenEdge.LEFT) {
                        current.copy(
                            leftSideHeightPercent = height,
                            leftSidePositionPercent = position,
                        )
                    } else {
                        current.copy(
                            rightSideHeightPercent = height,
                            rightSidePositionPercent = position,
                        )
                    }
                }
            },
        )
        ToggleRow(
            label = stringResource(R.string.label_independent_sides),
            checked = independentSides,
            supporting = stringResource(R.string.label_independent_sides_body),
            tag = TestTags.SWITCH_INDEPENDENT_SIDES,
        ) { separate ->
            independentSides = separate
            if (!separate) {
                val h = configuration.sideHeightPercent(selectedSide)
                val p = configuration.sidePositionPercent(selectedSide)
                model.update {
                    it.copy(
                        leftSideHeightPercent = h,
                        leftSidePositionPercent = p,
                        rightSideHeightPercent = h,
                        rightSidePositionPercent = p,
                    )
                }
            }
        }
        ToggleRow(
            label = stringResource(R.string.label_landscape_confirm),
            checked = configuration.landscapeConfirmEnabled,
            supporting = stringResource(R.string.label_landscape_confirm_body),
            tag = TestTags.SWITCH_LANDSCAPE_CONFIRM,
        ) { updated -> model.update { it.copy(landscapeConfirmEnabled = updated) } }
        ToggleRow(
            label = stringResource(R.string.label_keyboard_aware),
            checked = configuration.keyboardAwareStrips,
            supporting = stringResource(R.string.label_keyboard_aware_body),
        ) { updated -> model.update { it.copy(keyboardAwareStrips = updated) } }
    }
    if (adjustOpen) {
        TouchAreaAdjuster(
            configuration = configuration,
            range = EDGE_WIDTH_RANGE,
            independentSides = independentSides,
            onCommit = { updated ->
                model.update {
                    it.copy(
                        edgeWidthDp = updated.edgeWidthDp,
                        leftSideHeightPercent = updated.leftSideHeightPercent,
                        leftSidePositionPercent = updated.leftSidePositionPercent,
                        rightSideHeightPercent = updated.rightSideHeightPercent,
                        rightSidePositionPercent = updated.rightSidePositionPercent,
                    )
                }
            },
            onDismiss = { adjustOpen = false },
        )
    }

    // A side set to Nothing has no touch area, so the app underneath gets those touches.
    SettingsGroup(title = stringResource(R.string.section_swipes)) {
        EDGE_ROWS.forEach { row ->
            NavigationRow(
                title = stringResource(row.title),
                supporting = edgeSummary(row.edge, configuration.slots),
                tag = row.tag,
            ) { onOpen(row.page) }
        }
    }
    SwipeWarnings(configuration)

    // Here, not on App switching: a corner runs any action, even with the app list off.
    SettingsGroup(
        title = stringResource(R.string.section_corner_shortcuts),
        footer = stringResource(R.string.corner_shortcuts_body),
    ) {
        SwipeActionRow(
            title = stringResource(R.string.label_left_corner),
            action = configuration.leftCornerShortcut,
            tag = TestTags.ROW_LEFT_CORNER,
        ) { onOpen(Screen.LEFT_CORNER) }
        SwipeActionRow(
            title = stringResource(R.string.label_right_corner),
            action = configuration.rightCornerShortcut,
            tag = TestTags.ROW_RIGHT_CORNER,
        ) { onOpen(Screen.RIGHT_CORNER) }
    }

    SettingsGroup(title = stringResource(R.string.section_distance_and_timing)) {
        ThresholdSlider(
            label = stringResource(R.string.label_side_distance),
            value = configuration.sideMinimumSwipeDistanceDp,
            range = 8f..80f,
            formatter = { stringResource(R.string.value_dp, it) },
            supporting = stringResource(R.string.label_side_distance_body),
        ) { updated -> model.update { it.copy(sideMinimumSwipeDistanceDp = updated) } }
        // Only while a long swipe a touch can reach has an action, so the default page stays as it was.
        AnimatedVisibility(
            visible = configuration.slots.anySet(SwipeKind.LONG),
            enter = BlockEnter,
            exit = BlockExit,
        ) {
            ThresholdSlider(
                label = stringResource(R.string.label_long_distance),
                value = configuration.longSwipeDp,
                range = LONG_SWIPE_RANGE,
                formatter = { stringResource(R.string.value_dp, it) },
                supporting = stringResource(R.string.label_long_distance_body),
                tag = TestTags.SLIDER_LONG_SWIPE,
            ) { updated -> model.update { it.copy(longSwipeDp = updated) } }
        }
        // The same rule for the wait: shown only while a reachable wait/hold swipe has an action.
        AnimatedVisibility(
            visible = configuration.slots.anyWaitSet(),
            enter = BlockEnter,
            exit = BlockExit,
        ) {
            ThresholdSlider(
                label = stringResource(R.string.label_wait_time),
                value = configuration.waitMs.toFloat(),
                range = WAIT_RANGE,
                formatter = { stringResource(R.string.value_ms, it) },
                supporting = stringResource(R.string.label_wait_time_body),
                tag = TestTags.SLIDER_WAIT,
            ) { updated -> model.update { it.copy(waitMs = updated.roundToLong()) } }
        }
        ThresholdSlider(
            label = stringResource(R.string.label_bottom_distance),
            value = configuration.bottomMinimumSwipeDistanceDp,
            range = 4f..60f,
            formatter = { stringResource(R.string.value_dp, it) },
            supporting = stringResource(R.string.label_bottom_distance_body),
        ) { updated -> model.update { it.copy(bottomMinimumSwipeDistanceDp = updated) } }
        ThresholdSlider(
            label = stringResource(R.string.label_recents_line),
            value = configuration.recentsLinePercent,
            range = 5f..30f,
            formatter = { stringResource(R.string.value_percent, it) },
            supporting = stringResource(R.string.label_recents_line_body),
        ) { updated -> model.update { it.copy(recentsLinePercent = updated) } }
        ThresholdSlider(
            label = stringResource(R.string.label_maximum_duration),
            value = configuration.maximumArmDurationMs.toFloat(),
            range = 300f..3000f,
            formatter = { stringResource(R.string.value_seconds, it / 1000f) },
            supporting = stringResource(R.string.label_maximum_duration_body),
        ) { updated -> model.update { it.copy(maximumArmDurationMs = updated.toLong()) } }
    }

    // AppModel reads this again on every return, so a grant made from a computer shows at once.
    // The bar settings exist only on HyperOS. The Play build never shows an adb instruction, so
    // there the switch appears only once the grant is in place, or to say a bar it hid is stuck.
    val bar = model.gestureBar
    if (bar != BarState.NONE) GestureBarSection(configuration, bar, model)

    SettingsGroup(title = stringResource(R.string.section_feedback)) {
        val view = LocalView.current
        ToggleRow(
            label = stringResource(R.string.label_haptics),
            checked = configuration.hapticFeedbackEnabled,
        ) { updated -> model.update { it.copy(hapticFeedbackEnabled = updated) } }
        AnimatedVisibility(visible = configuration.hapticFeedbackEnabled, enter = BlockEnter, exit = BlockExit) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(
                    text = stringResource(R.string.label_haptic_style),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    HapticStyle.entries.forEach { style ->
                        FilterChip(
                            selected = configuration.hapticStyle == style,
                            onClick = {
                                model.update { it.copy(hapticStyle = style) }
                                val preview = when (style) {
                                    HapticStyle.LIGHT -> HapticFeedbackConstants.CLOCK_TICK
                                    HapticStyle.DEFAULT -> HapticFeedbackConstants.GESTURE_START
                                    HapticStyle.STRONG -> HapticFeedbackConstants.LONG_PRESS
                                }
                                view.performHapticFeedback(preview)
                            },
                            label = { Text(stringResource(hapticStyleLabel(style))) },
                        )
                    }
                }
            }
        }
    }

    SettingsGroup(title = stringResource(R.string.section_bubble)) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(
                text = stringResource(R.string.label_bubble_color),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                BubbleColor.entries.forEach { color ->
                    val swatch = bubbleColorSwatch(color)
                    FilterChip(
                        selected = configuration.bubbleColor == color,
                        onClick = { model.update { it.copy(bubbleColor = color) } },
                        leadingIcon = {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(swatch)
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                            )
                        },
                        label = { Text(stringResource(bubbleColorLabel(color))) },
                    )
                }
            }
        }
        ThresholdSlider(
            label = stringResource(R.string.label_bubble_opacity),
            value = configuration.bubbleOpacity * 100f,
            range = 30f..100f,
            formatter = { stringResource(R.string.value_percent, it) },
            supporting = stringResource(R.string.label_bubble_opacity_body),
        ) { updated -> model.update { it.copy(bubbleOpacity = (updated / 100f).coerceIn(0.3f, 1.0f)) } }
        ToggleRow(
            label = stringResource(R.string.label_bubble_show_label),
            checked = configuration.bubbleShowLabel,
            supporting = stringResource(R.string.label_bubble_show_label_body),
        ) { updated -> model.update { it.copy(bubbleShowLabel = updated) } }
    }

    if (!BuildConfig.IS_PLAY) ShizukuPermissionsSection(model)

    BackupRestoreSection(model)

    val resetMessage = stringResource(R.string.snackbar_reset)
    val undo = stringResource(R.string.action_undo)
    TextButton(
        onClick = { model.resetGestureSettings(resetMessage, undo) },
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
    ) {
        Text(stringResource(R.string.action_reset_defaults))
    }
}

@StringRes
private fun hapticStyleLabel(style: HapticStyle): Int = when (style) {
    HapticStyle.LIGHT -> R.string.haptic_style_light
    HapticStyle.DEFAULT -> R.string.haptic_style_default
    HapticStyle.STRONG -> R.string.haptic_style_strong
}

@StringRes
private fun bubbleColorLabel(color: BubbleColor): Int = when (color) {
    BubbleColor.BLACK -> R.string.bubble_color_black
    BubbleColor.DYNAMIC -> R.string.bubble_color_dynamic
    BubbleColor.BLUE -> R.string.bubble_color_blue
    BubbleColor.PURPLE -> R.string.bubble_color_purple
    BubbleColor.TEAL -> R.string.bubble_color_teal
    BubbleColor.WHITE -> R.string.bubble_color_white
}

@Composable
private fun bubbleColorSwatch(color: BubbleColor): Color = when (color) {
    BubbleColor.BLACK -> Color(0xFF000000)
    BubbleColor.DYNAMIC -> MaterialTheme.colorScheme.primary
    BubbleColor.BLUE -> Color(0xFF2563EB)
    BubbleColor.PURPLE -> Color(0xFF7C3AED)
    BubbleColor.TEAL -> Color(0xFF0D9488)
    BubbleColor.WHITE -> Color(0xFFF8FAFC)
}

@Composable
private fun ShizukuPermissionsSection(model: AppModel) {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        tick++
        onPauseOrDispose { }
    }
    val allPermissions = remember {
        listOf(
            Manifest.permission.WRITE_SECURE_SETTINGS,
            Manifest.permission.DUMP,
            Manifest.permission.PACKAGE_USAGE_STATS,
        )
    }
    val missing = remember(tick, model.gestureBar) {
        allPermissions.filter { perm ->
            context.checkSelfPermission(perm) != PackageManager.PERMISSION_GRANTED
        }
    }
    val grantedCount = allPermissions.size - missing.size
    SettingsGroup(title = stringResource(R.string.section_shizuku)) {
        InfoRow(
            title = stringResource(R.string.shizuku_title),
            supporting = if (missing.isEmpty()) {
                stringResource(R.string.shizuku_status_all_granted)
            } else {
                stringResource(R.string.shizuku_status_missing, grantedCount, allPermissions.size)
            },
            actions = if (missing.isEmpty()) {
                null
            } else {
                {
                    ShizukuGrantButton(
                        permissions = missing,
                        onGranted = {
                            tick++
                            model.refresh()
                        },
                        onMessage = model::showMessage,
                    )
                }
            },
        )
    }
}

@Composable
private fun BackupRestoreSection(model: AppModel) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val exportSuccessText = stringResource(R.string.backup_export_success)
    val exportFailedText = stringResource(R.string.backup_export_failed)
    val importSuccessText = stringResource(R.string.backup_import_success)
    val scope = rememberCoroutineScope()
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val snapshot = SettingsSnapshot(
                        configuration = model.configuration,
                        favourites = PackageListStore.favourites(context).packages.first(),
                        bankApps = PackageListStore.bankApps(context).packages.first(),
                    )
                    val encoded = SettingsBackup.encode(snapshot)
                    context.contentResolver.openOutputStream(uri)?.use { stream ->
                        stream.write(encoded.toByteArray(Charsets.UTF_8))
                    } ?: error("could not open file")
                }.isSuccess
            }
            model.showMessage(if (ok) exportSuccessText else exportFailedText)
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val raw = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)
                        ?.use { it.readText() }
                        ?: error("could not read file")
                    SettingsBackup.decode(raw).getOrThrow()
                }
            }
            result.onSuccess { snapshot ->
                model.update { snapshot.configuration }
                withContext(Dispatchers.IO) {
                    PackageListStore.favourites(context).set(snapshot.favourites)
                    PackageListStore.bankApps(context).set(snapshot.bankApps)
                }
                model.showMessage(importSuccessText)
            }.onFailure { error ->
                model.showMessage(
                    resources.getString(
                        R.string.backup_import_failed,
                        error.message ?: error.javaClass.simpleName,
                    ),
                )
            }
        }
    }
    SettingsGroup(
        title = stringResource(R.string.section_backup),
        footer = stringResource(R.string.backup_body),
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            FilledTonalButton(
                onClick = { exportLauncher.launch(SettingsBackup.DEFAULT_FILE_NAME) },
            ) {
                Text(stringResource(R.string.action_export_backup))
            }
            OutlinedButton(
                onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
            ) {
                Text(stringResource(R.string.action_import_backup))
            }
        }
    }
}

/** Home's tile line: a warning while one applies, else the three distances. */
@Composable
internal fun gestureSettingsSummary(configuration: GestureConfiguration): String {
    val warning = configuration.swipeWarnings().firstOrNull()
    if (warning != null) return stringResource(warningTitle(warning))
    return distancesSummary(configuration)
}

@Composable
private fun distancesSummary(configuration: GestureConfiguration): String = stringResource(
    R.string.gesture_settings_summary,
    configuration.edgeWidthDp.roundToInt(),
    configuration.sideMinimumSwipeDistanceDp.roundToInt(),
    configuration.bottomMinimumSwipeDistanceDp.roundToInt(),
)

/**
 * Shown only while no swipe or corner goes Home, or none goes Back. It never blocks a choice;
 * it names the tile that turns gestures off and brings the phone's own bar back.
 */
@Composable
private fun SwipeWarnings(configuration: GestureConfiguration) {
    val warnings = configuration.swipeWarnings()
    // A block folding away keeps its last rows rather than shrinking to nothing first.
    val shown = rememberLastShown(warnings, warnings.isNotEmpty())
    AnimatedVisibility(visible = warnings.isNotEmpty(), enter = BlockEnter, exit = BlockExit) {
        SettingsGroup {
            shown.forEach { warning ->
                InfoRow(
                    title = stringResource(warningTitle(warning)),
                    supporting = stringResource(R.string.swipe_warning_way_out),
                    supportingTag = when (warning) {
                        SwipeWarning.NO_HOME -> TestTags.WARNING_NO_HOME
                        SwipeWarning.NO_BACK -> TestTags.WARNING_NO_BACK
                    },
                )
            }
        }
    }
}

@StringRes
internal fun warningTitle(warning: SwipeWarning): Int = when (warning) {
    SwipeWarning.NO_HOME -> R.string.swipe_warning_no_home
    SwipeWarning.NO_BACK -> R.string.swipe_warning_no_back
}

/** The same 8 to 64 dp the touch strips have always offered. */
private val EDGE_WIDTH_RANGE = 8f..64f

/** Far swipe distance, around its 120 dp default; it stays well past most back swipe distances. */
private val LONG_SWIPE_RANGE = 80f..240f

/** Wait time in ms, around its 350 ms default: long enough that a hesitating Back stays Back. */
private val WAIT_RANGE = 200f..800f

@Composable
private fun GestureBarSection(configuration: GestureConfiguration, bar: BarState, model: AppModel) {
    var failure by remember { mutableStateOf<String?>(null) }
    val openNavigation = { failure = model.openNavigationSettings() }
    SettingsGroup(title = stringResource(R.string.section_gesture_bar)) {
        when (bar) {
            BarState.CAN_HIDE -> ToggleRow(
                label = stringResource(R.string.label_hide_gesture_bar),
                checked = configuration.hideGestureBar,
                supporting = stringResource(R.string.hide_gesture_bar_body),
            ) { updated -> model.update { it.copy(hideGestureBar = updated) } }
            BarState.NEEDS_GRANT -> ToggleRow(
                label = stringResource(R.string.label_hide_gesture_bar),
                checked = false,
                supporting = stringResource(R.string.hide_gesture_bar_needs_grant, GestureBarHider.GRANT_COMMAND),
                actions = {
                    ShizukuGrantButton(
                        permissions = listOf(Manifest.permission.WRITE_SECURE_SETTINGS),
                        onGranted = model::refresh,
                        onMessage = model::showMessage,
                    )
                    CopyGrantButton()
                },
            ) {}
            BarState.STUCK_HIDDEN -> {
                // It really is hidden, so the switch says on; only the phone's own screen can undo it.
                ToggleRow(
                    label = stringResource(R.string.label_hide_gesture_bar),
                    checked = true,
                    supporting = stringResource(R.string.hide_gesture_bar_stuck),
                ) { openNavigation() }
                InfoRow(
                    title = stringResource(R.string.gesture_bar_stuck_title),
                    supporting = listOfNotNull(
                        stringResource(R.string.gesture_bar_stuck_body),
                        stringResource(R.string.gesture_bar_stuck_grant, GestureBarHider.GRANT_COMMAND)
                            .takeUnless { BuildConfig.IS_PLAY },
                        failure?.let { stringResource(R.string.outcome_failed, it) },
                    ).joinToString("\n"),
                    supportingTag = TestTags.GESTURE_BAR_STUCK,
                    actions = {
                        FilledTonalButton(
                            onClick = openNavigation,
                            modifier = Modifier.testTag(TestTags.GESTURE_BAR_OPEN_NAVIGATION),
                        ) {
                            Text(stringResource(R.string.action_open_navigation_settings))
                        }
                        // Shown with the grant line above, so never in the Play build.
                        if (!BuildConfig.IS_PLAY) CopyGrantButton()
                    },
                )
            }
            BarState.NONE -> Unit
        }
    }
}

/** Copies the one-time computer command; the Play build never shows it (see barState). */
@Composable
internal fun CopyGrantButton(tag: String = TestTags.GESTURE_BAR_COPY) {
    CopyButton(GestureBarHider.GRANT_COMMAND, stringResource(R.string.action_copy_command), tag = tag)
}

@Composable
private fun SideTriggerZoneControls(
    configuration: GestureConfiguration,
    independentSides: Boolean,
    selectedSide: com.vijayyaso.navgesture.gesture.ScreenEdge,
    onSelectSide: (com.vijayyaso.navgesture.gesture.ScreenEdge) -> Unit,
    onUpdate: (heightPercent: Int, positionPercent: Int) -> Unit,
) {
    val activeEdge = if (independentSides) selectedSide else com.vijayyaso.navgesture.gesture.ScreenEdge.LEFT
    val height = configuration.sideHeightPercent(activeEdge)
    val position = configuration.sidePositionPercent(activeEdge)

    Column(modifier = Modifier.padding(bottom = 12.dp)) {
        AnimatedVisibility(visible = independentSides, enter = BlockEnter, exit = BlockExit) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
            ) {
                listOf(
                    com.vijayyaso.navgesture.gesture.ScreenEdge.LEFT to R.string.label_left_edge_back,
                    com.vijayyaso.navgesture.gesture.ScreenEdge.RIGHT to R.string.label_right_edge_back,
                ).forEach { (edge, labelRes) ->
                    FilterChip(
                        selected = selectedSide == edge,
                        onClick = { onSelectSide(edge) },
                        label = { Text(stringResource(labelRes)) },
                    )
                }
            }
        }
        ThresholdSlider(
            label = stringResource(R.string.label_side_height),
            value = height.toFloat(),
            range = SIDE_HEIGHT_RANGE,
            formatter = { stringResource(R.string.value_percent, it) },
            supporting = stringResource(R.string.label_side_height_body),
            tag = TestTags.SLIDER_SIDE_HEIGHT,
        ) { updated -> onUpdate(updated.roundToInt(), position) }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 16.dp),
        ) {
            SIDE_HEIGHT_PRESETS.forEach { preset ->
                FilterChip(
                    selected = height == preset,
                    onClick = { onUpdate(preset, position) },
                    label = { Text(stringResource(R.string.value_percent, preset)) },
                )
            }
        }
        AnimatedVisibility(
            visible = height < GestureConfiguration.MAX_SIDE_HEIGHT_PERCENT,
            enter = BlockEnter,
            exit = BlockExit,
        ) {
            Column {
                val positionSummary = when (position) {
                    0 -> stringResource(R.string.side_pos_summary_bottom, height)
                    50 -> stringResource(R.string.side_pos_summary_center, height)
                    100 -> stringResource(R.string.side_pos_summary_top, height)
                    else -> stringResource(R.string.side_pos_summary_custom, height, position)
                }
                ThresholdSlider(
                    label = stringResource(R.string.label_side_position),
                    value = position.toFloat(),
                    range = SIDE_POSITION_RANGE,
                    formatter = { pct ->
                        when (pct) {
                            0 -> stringResource(R.string.side_pos_bottom)
                            50 -> stringResource(R.string.side_pos_center)
                            100 -> stringResource(R.string.side_pos_top)
                            else -> stringResource(R.string.value_percent, pct)
                        }
                    },
                    supporting = positionSummary,
                    tag = TestTags.SLIDER_SIDE_POSITION,
                ) { updated -> onUpdate(height, updated.roundToInt()) }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = 16.dp),
                ) {
                    listOf(
                        0 to R.string.side_pos_bottom,
                        50 to R.string.side_pos_center,
                        100 to R.string.side_pos_top,
                    ).forEach { (preset, labelRes) ->
                        FilterChip(
                            selected = position == preset,
                            onClick = { onUpdate(height, preset) },
                            label = { Text(stringResource(labelRes)) },
                        )
                    }
                }
            }
        }
    }
}

private val SIDE_HEIGHT_RANGE =
    GestureConfiguration.MIN_SIDE_HEIGHT_PERCENT.toFloat()..GestureConfiguration.MAX_SIDE_HEIGHT_PERCENT.toFloat()
private val SIDE_POSITION_RANGE =
    GestureConfiguration.MIN_SIDE_POSITION_PERCENT.toFloat()..GestureConfiguration.MAX_SIDE_POSITION_PERCENT.toFloat()
private val SIDE_HEIGHT_PRESETS = listOf(40, 50, 60, 80, 100)

