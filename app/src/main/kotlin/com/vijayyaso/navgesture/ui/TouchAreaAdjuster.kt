// Copyright (C) 2026  Vijayyaso
// Modified (C) 2026  Sujan (YANavGesture) - 2026-12-25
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

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.vijayyaso.navgesture.R
import com.vijayyaso.navgesture.gesture.GestureConfiguration
import com.vijayyaso.navgesture.gesture.ScreenEdge
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class AdjustMode { WIDTH, HEIGHT, POSITION }

/**
 * Full-screen adjuster for the edge touch area. Every strip is drawn on the real screen at its
 * exact dp width, height percentage, and vertical position, matching what the accessibility
 * service installs. Side strips can be dragged horizontally for width or vertically for position,
 * and the floating pill adjusts width, side height, or vertical position directly.
 */
@Composable
internal fun TouchAreaAdjuster(
    configuration: GestureConfiguration,
    range: ClosedFloatingPointRange<Float>,
    independentSides: Boolean,
    onCommit: (GestureConfiguration) -> Unit,
    onDismiss: () -> Unit,
) {
    var dragging by remember { mutableStateOf(false) }
    var localWidth by remember { mutableFloatStateOf(configuration.edgeWidthDp) }
    var leftHeight by remember { mutableIntStateOf(configuration.leftSideHeightPercent) }
    var leftPos by remember { mutableFloatStateOf(configuration.leftSidePositionPercent.toFloat()) }
    var rightHeight by remember { mutableIntStateOf(configuration.rightSideHeightPercent) }
    var rightPos by remember { mutableFloatStateOf(configuration.rightSidePositionPercent.toFloat()) }
    var mode by remember { mutableStateOf(AdjustMode.WIDTH) }
    var activeSide by remember { mutableStateOf(ScreenEdge.RIGHT) }

    LaunchedEffect(
        configuration.edgeWidthDp,
        configuration.leftSideHeightPercent,
        configuration.leftSidePositionPercent,
        configuration.rightSideHeightPercent,
        configuration.rightSidePositionPercent,
    ) {
        if (!dragging) {
            localWidth = configuration.edgeWidthDp
            leftHeight = configuration.leftSideHeightPercent
            leftPos = configuration.leftSidePositionPercent.toFloat()
            rightHeight = configuration.rightSideHeightPercent
            rightPos = configuration.rightSidePositionPercent.toFloat()
        }
    }

    fun clampHeight(value: Int): Int =
        value.coerceIn(GestureConfiguration.MIN_SIDE_HEIGHT_PERCENT, GestureConfiguration.MAX_SIDE_HEIGHT_PERCENT)

    fun clampPosFloat(value: Float): Float =
        value.coerceIn(
            GestureConfiguration.MIN_SIDE_POSITION_PERCENT.toFloat(),
            GestureConfiguration.MAX_SIDE_POSITION_PERCENT.toFloat(),
        )

    fun commitNow() {
        dragging = false
        val lPos = clampPosFloat(leftPos).roundToInt()
        val rPos = clampPosFloat(if (independentSides) rightPos else leftPos).roundToInt()
        leftPos = lPos.toFloat()
        rightPos = rPos.toFloat()
        onCommit(
            configuration.copy(
                edgeWidthDp = localWidth.coerceIn(range).roundToInt().toFloat(),
                leftSideHeightPercent = clampHeight(leftHeight),
                leftSidePositionPercent = lPos,
                rightSideHeightPercent = clampHeight(if (independentSides) rightHeight else leftHeight),
                rightSidePositionPercent = rPos,
            ),
        )
    }

    fun updateSideHeight(edge: ScreenEdge, value: Int) {
        val clamped = clampHeight(value)
        if (!independentSides) {
            leftHeight = clamped
            rightHeight = clamped
        } else if (edge == ScreenEdge.LEFT) {
            leftHeight = clamped
        } else {
            rightHeight = clamped
        }
    }

    fun updateSidePosition(edge: ScreenEdge, value: Float) {
        val clamped = clampPosFloat(value)
        if (!independentSides) {
            leftPos = clamped
            rightPos = clamped
        } else if (edge == ScreenEdge.LEFT) {
            leftPos = clamped
        } else {
            rightPos = clamped
        }
    }

    fun currentHeight(): Int = if (independentSides && activeSide == ScreenEdge.LEFT) leftHeight else rightHeight
    fun currentPosition(): Int = (if (independentSides && activeSide == ScreenEdge.LEFT) leftPos else rightPos).roundToInt()

    Dialog(
        // Leaving always commits what is on screen so the preview and saved values stay in sync.
        onDismissRequest = {
            commitNow()
            onDismiss()
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(SCRIM)
                .testTag(TestTags.EDGE_AREA_OVERLAY),
        ) {
            val band = localWidth.dp
            val screenHeight = maxHeight
            val bottomLength = maxWidth * BOTTOM_LENGTH_FRACTION
            val leftLength = screenHeight * (leftHeight / 100f)
            val leftSlack = (screenHeight - leftLength).coerceAtLeast(0.dp)
            val leftTop = leftSlack * ((100f - leftPos) / 100f)

            val effRightHeight = if (independentSides) rightHeight else leftHeight
            val effRightPos = if (independentSides) rightPos else leftPos
            val rightLength = screenHeight * (effRightHeight / 100f)
            val rightSlack = (screenHeight - rightLength).coerceAtLeast(0.dp)
            val rightTop = rightSlack * ((100f - effRightPos) / 100f)

            // A side with no strip has no band.
            val leftLabel = sideName(configuration.slots, ScreenEdge.LEFT)
            val rightLabel = sideName(configuration.slots, ScreenEdge.RIGHT)
            val description = stringResource(R.string.edge_area_preview_desc, localWidth.roundToInt())

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .semantics {
                        contentDescription = description
                        progressBarRangeInfo = ProgressBarRangeInfo(localWidth, range)
                        setProgress { target ->
                            localWidth = target.coerceIn(range)
                            commitNow()
                            true
                        }
                    },
            ) {
                if (leftLabel != null) {
                    SideEdgeBand(
                        edge = ScreenEdge.LEFT,
                        thickness = band,
                        length = leftLength,
                        topOffset = leftTop,
                        split = configuration.slots.leftSplit,
                        dragging = dragging,
                        onDragStart = {
                            dragging = true
                            activeSide = ScreenEdge.LEFT
                        },
                        onDragEnd = { commitNow() },
                        onWidthDelta = { localWidth = (localWidth + it).coerceIn(range) },
                        onVerticalDeltaDp = { deltaDp ->
                            val slackDp = (screenHeight * ((100 - leftHeight) / 100f)).value
                            if (slackDp > 1f) {
                                updateSidePosition(ScreenEdge.LEFT, leftPos - deltaDp / slackDp * 100f)
                            }
                        },
                        modifier = Modifier.align(Alignment.TopStart),
                    )
                    OverlayLabel(
                        text = "$leftLabel · $leftHeight%",
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .offset(y = (leftTop + leftLength / 2 - 10.dp).coerceIn(0.dp, screenHeight - 24.dp))
                            .padding(start = band + HIT_EXPAND + 10.dp),
                    )
                }
                if (rightLabel != null) {
                    SideEdgeBand(
                        edge = ScreenEdge.RIGHT,
                        thickness = band,
                        length = rightLength,
                        topOffset = rightTop,
                        split = configuration.slots.rightSplit,
                        dragging = dragging,
                        onDragStart = {
                            dragging = true
                            activeSide = ScreenEdge.RIGHT
                        },
                        onDragEnd = { commitNow() },
                        onWidthDelta = { localWidth = (localWidth + it).coerceIn(range) },
                        onVerticalDeltaDp = { deltaDp ->
                            val curHeight = if (independentSides) rightHeight else leftHeight
                            val curPos = if (independentSides) rightPos else leftPos
                            val slackDp = (screenHeight * ((100 - curHeight) / 100f)).value
                            if (slackDp > 1f) {
                                updateSidePosition(ScreenEdge.RIGHT, curPos - deltaDp / slackDp * 100f)
                            }
                        },
                        modifier = Modifier.align(Alignment.TopEnd),
                    )
                    OverlayLabel(
                        text = "$rightLabel · $effRightHeight%",
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(y = (rightTop + rightLength / 2 - 10.dp).coerceIn(0.dp, screenHeight - 24.dp))
                            .padding(end = band + HIT_EXPAND + 10.dp),
                    )
                }
                BottomEdgeBand(
                    thickness = band,
                    length = bottomLength,
                    dragging = dragging,
                    onDragStart = { dragging = true },
                    onDragEnd = { commitNow() },
                    onDelta = { localWidth = (localWidth + it).coerceIn(range) },
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
                OverlayLabel(
                    text = stringResource(
                        if (configuration.edgeAppListEnabled) {
                            R.string.gesture_home_app_list_name
                        } else {
                            R.string.gesture_home_recents_name
                        },
                    ),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = band + 16.dp),
                )
            }

            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 12.dp, start = 16.dp, end = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 3.dp,
                    shadowElevation = 8.dp,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FilterChip(
                                selected = mode == AdjustMode.WIDTH,
                                onClick = { mode = AdjustMode.WIDTH },
                                label = { Text(stringResource(R.string.edge_area_mode_width)) },
                            )
                            FilterChip(
                                selected = mode == AdjustMode.HEIGHT,
                                onClick = { mode = AdjustMode.HEIGHT },
                                label = { Text(stringResource(R.string.edge_area_mode_height)) },
                            )
                            FilterChip(
                                selected = mode == AdjustMode.POSITION,
                                onClick = { mode = AdjustMode.POSITION },
                                label = { Text(stringResource(R.string.edge_area_mode_position)) },
                            )
                        }
                        if (independentSides && mode != AdjustMode.WIDTH) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                FilterChip(
                                    selected = activeSide == ScreenEdge.LEFT,
                                    onClick = { activeSide = ScreenEdge.LEFT },
                                    label = { Text(stringResource(R.string.label_left_edge_back)) },
                                )
                                FilterChip(
                                    selected = activeSide == ScreenEdge.RIGHT,
                                    onClick = { activeSide = ScreenEdge.RIGHT },
                                    label = { Text(stringResource(R.string.label_right_edge_back)) },
                                )
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton(
                                onClick = {
                                    when (mode) {
                                        AdjustMode.WIDTH -> localWidth = (localWidth - STEP).coerceIn(range)
                                        AdjustMode.HEIGHT -> updateSideHeight(activeSide, currentHeight() - HEIGHT_STEP)
                                        AdjustMode.POSITION -> updateSidePosition(activeSide, (currentPosition() - POS_STEP).toFloat())
                                    }
                                    commitNow()
                                },
                            ) {
                                Text(
                                    text = "−",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            val valueLabel = when (mode) {
                                AdjustMode.WIDTH -> stringResource(R.string.value_dp, localWidth.roundToInt())
                                AdjustMode.HEIGHT -> stringResource(R.string.value_percent, currentHeight())
                                AdjustMode.POSITION -> when (val p = currentPosition()) {
                                    0 -> stringResource(R.string.side_pos_bottom)
                                    50 -> stringResource(R.string.side_pos_center)
                                    100 -> stringResource(R.string.side_pos_top)
                                    else -> stringResource(R.string.value_percent, p)
                                }
                            }
                            Text(
                                text = valueLabel,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .widthIn(min = 72.dp)
                                    .testTag(TestTags.EDGE_AREA_VALUE),
                            )
                            TextButton(
                                onClick = {
                                    when (mode) {
                                        AdjustMode.WIDTH -> localWidth = (localWidth + STEP).coerceIn(range)
                                        AdjustMode.HEIGHT -> updateSideHeight(activeSide, currentHeight() + HEIGHT_STEP)
                                        AdjustMode.POSITION -> updateSidePosition(activeSide, (currentPosition() + POS_STEP).toFloat())
                                    }
                                    commitNow()
                                },
                            ) {
                                Text(
                                    text = "+",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            TextButton(
                                onClick = {
                                    commitNow()
                                    onDismiss()
                                },
                            ) {
                                Text(stringResource(R.string.action_done))
                            }
                        }
                        if (mode == AdjustMode.HEIGHT) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                listOf(50, 60, 80, 100).forEach { preset ->
                                    FilterChip(
                                        selected = currentHeight() == preset,
                                        onClick = {
                                            updateSideHeight(activeSide, preset)
                                            commitNow()
                                        },
                                        label = { Text(stringResource(R.string.value_percent, preset)) },
                                    )
                                }
                            }
                        } else if (mode == AdjustMode.POSITION) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(
                                    0 to R.string.side_pos_bottom,
                                    50 to R.string.side_pos_center,
                                    100 to R.string.side_pos_top,
                                ).forEach { (preset, labelRes) ->
                                    FilterChip(
                                        selected = currentPosition() == preset,
                                        onClick = {
                                            updateSidePosition(activeSide, preset.toFloat())
                                            commitNow()
                                        },
                                        label = { Text(stringResource(labelRes)) },
                                    )
                                }
                            }
                        }
                    }
                }
                Text(
                    text = stringResource(R.string.edge_area_overlay_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.78f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 8.dp, start = 16.dp, end = 16.dp),
                )
            }
        }
    }
}

@Composable
private fun OverlayLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = Color.White.copy(alpha = 0.9f),
        modifier = modifier,
    )
}

/** Real-size side strip supporting smooth horizontal drag (width) and vertical drag (position). */
@Composable
private fun SideEdgeBand(
    edge: ScreenEdge,
    thickness: Dp,
    length: Dp,
    topOffset: Dp,
    split: Boolean,
    dragging: Boolean,
    onDragStart: () -> Unit,
    onDragEnd: () -> Unit,
    onWidthDelta: (Float) -> Unit,
    onVerticalDeltaDp: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(
        topStart = if (edge == ScreenEdge.LEFT) 12.dp else 4.dp,
        bottomStart = if (edge == ScreenEdge.LEFT) 12.dp else 4.dp,
        topEnd = if (edge == ScreenEdge.RIGHT) 12.dp else 4.dp,
        bottomEnd = if (edge == ScreenEdge.RIGHT) 12.dp else 4.dp,
    )
    val held = tween<Float>(if (dragging) PRESS_IN_MS else PRESS_OUT_MS, easing = EaseOutStrong)
    val fillAlpha by animateFloatAsState(if (dragging) 0.38f else 0.22f, held, label = "band fill")
    val strokeAlpha by animateFloatAsState(if (dragging) 1f else 0.7f, held, label = "band stroke")
    val fill = BAND_FILL.copy(alpha = fillAlpha)
    val stroke = BAND_STROKE.copy(alpha = strokeAlpha)

    val currentTop by rememberUpdatedState(topOffset)
    val currentLength by rememberUpdatedState(length)
    val currentDragStart by rememberUpdatedState(onDragStart)
    val currentDragEnd by rememberUpdatedState(onDragEnd)
    val currentWidthDelta by rememberUpdatedState(onWidthDelta)
    val currentVerticalDelta by rememberUpdatedState(onVerticalDeltaDp)

    // Stationary full-height touch track so moving the rendered strip never feeds back into dragAmount.y.
    Box(
        modifier = modifier
            .fillMaxHeight()
            .width(thickness + HIT_EXPAND)
            .pointerInput(edge) {
                var hit = false
                var axis = 0 // 0 = undecided, 1 = horizontal (width), 2 = vertical (position)
                var accumX = 0f
                var accumY = 0f
                detectDragGestures(
                    onDragStart = { start ->
                        val marginPx = 16.dp.toPx()
                        val topPx = currentTop.toPx()
                        val bottomPx = topPx + currentLength.toPx()
                        hit = start.y in (topPx - marginPx)..(bottomPx + marginPx)
                        axis = 0
                        accumX = 0f
                        accumY = 0f
                        if (hit) currentDragStart()
                    },
                    onDragEnd = { if (hit) currentDragEnd() },
                    onDragCancel = { if (hit) currentDragEnd() },
                ) { change, dragAmount ->
                    if (!hit) return@detectDragGestures
                    change.consume()
                    if (axis == 0) {
                        accumX += dragAmount.x
                        accumY += dragAmount.y
                        if (abs(accumX) + abs(accumY) >= 6f * density) {
                            axis = if (abs(accumX) >= abs(accumY)) 1 else 2
                        }
                    }
                    when (axis) {
                        1 -> {
                            val dp = dragAmount.x / density
                            currentWidthDelta(if (edge == ScreenEdge.LEFT) dp else -dp)
                        }
                        2 -> currentVerticalDelta(dragAmount.y / density)
                    }
                }
            },
        contentAlignment = if (edge == ScreenEdge.LEFT) Alignment.TopStart else Alignment.TopEnd,
    ) {
        Box(
            modifier = Modifier
                .offset(y = topOffset)
                .size(width = thickness, height = length)
                .clip(shape)
                .background(fill, shape)
                .border(1.5.dp, stroke, shape),
            contentAlignment = if (edge == ScreenEdge.LEFT) Alignment.CenterEnd else Alignment.CenterStart,
        ) {
            if (split) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .fillMaxWidth()
                        .height(1.5.dp)
                        .background(BAND_STROKE.copy(alpha = 0.85f)),
                )
            }
            Box(
                modifier = Modifier
                    .padding(
                        end = if (edge == ScreenEdge.LEFT) 4.dp else 0.dp,
                        start = if (edge == ScreenEdge.RIGHT) 4.dp else 0.dp,
                    )
                    .size(width = 3.dp, height = 36.dp)
                    .clip(RoundedCornerShape(50))
                    .background(BAND_STROKE),
            )
        }
    }
}

/** Real-size bottom strip supporting vertical drag for width. */
@Composable
private fun BottomEdgeBand(
    thickness: Dp,
    length: Dp,
    dragging: Boolean,
    onDragStart: () -> Unit,
    onDragEnd: () -> Unit,
    onDelta: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(4.dp)
    val held = tween<Float>(if (dragging) PRESS_IN_MS else PRESS_OUT_MS, easing = EaseOutStrong)
    val fillAlpha by animateFloatAsState(if (dragging) 0.38f else 0.22f, held, label = "band fill")
    val strokeAlpha by animateFloatAsState(if (dragging) 1f else 0.7f, held, label = "band stroke")
    val fill = BAND_FILL.copy(alpha = fillAlpha)
    val stroke = BAND_STROKE.copy(alpha = strokeAlpha)

    Box(
        modifier = modifier
            .size(width = length, height = thickness + BOTTOM_GRAB)
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { onDragStart() },
                    onDragEnd = onDragEnd,
                    onDragCancel = onDragEnd,
                ) { change, dragAmount ->
                    change.consume()
                    onDelta(-dragAmount / density)
                }
            },
        contentAlignment = Alignment.BottomCenter,
    ) {
        Box(
            modifier = Modifier
                .size(width = length, height = thickness)
                .clip(shape)
                .background(fill, shape)
                .border(1.5.dp, stroke, shape),
            contentAlignment = Alignment.TopCenter,
        ) {
            Box(
                modifier = Modifier
                    .padding(top = 4.dp)
                    .size(width = 36.dp, height = 3.dp)
                    .clip(RoundedCornerShape(50))
                    .background(BAND_STROKE),
            )
        }
    }
}

private val SCRIM = Color(0xE6000000)
private val BAND_FILL = Color(0xFF8FB4F0)
private val BAND_STROKE = Color(0xFFCFE0FF)

/** Grab room inside a side strip, clear of the system back gesture on the edge. */
private val HIT_EXPAND = 32.dp

/** The system Home swipe owns the last ~30 dp, so the bottom strip must be grabbed higher up. */
private val BOTTOM_GRAB = 96.dp

/** One press of - or + in Width mode (dp). */
private const val STEP = 4f

/** One press of - or + in Height mode (%). */
private const val HEIGHT_STEP = 5

/** One press of - or + in Position mode (%). */
private const val POS_STEP = 10

/** The bottom strip spans 90% of the screen width, centered. */
private const val BOTTOM_LENGTH_FRACTION = 0.9f
