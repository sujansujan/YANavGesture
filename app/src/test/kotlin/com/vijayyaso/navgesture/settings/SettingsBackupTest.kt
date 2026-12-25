// Copyright (C) 2026  Sujan (YANavGesture)
//
// This file is part of YANavGesture.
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

package com.vijayyaso.navgesture.settings

import com.vijayyaso.navgesture.gesture.AppListStyle
import com.vijayyaso.navgesture.gesture.BubbleColor
import com.vijayyaso.navgesture.gesture.GestureConfiguration
import com.vijayyaso.navgesture.gesture.HapticStyle
import com.vijayyaso.navgesture.gesture.ScreenEdge
import com.vijayyaso.navgesture.gesture.SlotId
import com.vijayyaso.navgesture.gesture.SwipeAction
import com.vijayyaso.navgesture.gesture.SwipeKind
import com.vijayyaso.navgesture.gesture.SwipeSlots
import com.vijayyaso.navgesture.gesture.SwipeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsBackupTest {

    @Test
    fun `full settings snapshot round trips through JSON without losing any field`() {
        val slots = SwipeSlots(leftSplit = true, rightSplit = false)
            .with(SlotId.Edge(ScreenEdge.LEFT, SwipeZone.TOP_HALF, SwipeKind.UP), SwipeAction.Assist)
            .with(
                SlotId.Edge(ScreenEdge.LEFT, SwipeZone.BOTTOM_HALF, SwipeKind.DOWN_WAIT),
                SwipeAction.AppActivity("com.sujan.pipe", "com.sujan.pipe.PipeOverlayActivity"),
            )
            .with(
                SlotId.Edge(ScreenEdge.RIGHT, SwipeZone.WHOLE, SwipeKind.UP),
                SwipeAction.TaskerTask("Quote \"Test\" \\ Slash"),
            )
            .with(
                SlotId.Edge(ScreenEdge.RIGHT, SwipeZone.WHOLE, SwipeKind.DOWN),
                SwipeAction.AppShortcut("com.sujan.pipe", "pipe_overlay_prompt"),
            )

        val original = SettingsSnapshot(
            configuration = GestureConfiguration(
                edgeWidthDp = 28f,
                leftSideHeightPercent = 60,
                leftSidePositionPercent = 0,
                rightSideHeightPercent = 50,
                rightSidePositionPercent = 20,
                sideMinimumSwipeDistanceDp = 32f,
                bottomMinimumSwipeDistanceDp = 14f,
                maximumArmDurationMs = 1500L,
                recentsLinePercent = 12f,
                offAxisToleranceRatio = 1.2f,
                edgeAppListEnabled = false,
                swapAppLists = true,
                appListStyle = AppListStyle.BOTH,
                switcherStepDp = 42f,
                switcherAdaptiveSpeed = false,
                leftCornerShortcut = SwipeAction.OpenApp("com.example.camera"),
                rightCornerShortcut = SwipeAction.Torch,
                slots = slots,
                longSwipeDp = 140f,
                waitMs = 420L,
                hapticFeedbackEnabled = true,
                hapticStyle = HapticStyle.STRONG,
                bubbleColor = BubbleColor.DYNAMIC,
                bubbleOpacity = 0.75f,
                bubbleShowLabel = true,
                keyboardAwareStrips = false,
                hideGestureBar = true,
                landscapeConfirmEnabled = false,
                circleToSearchEnabled = true,
                circleToSearchFollowsSystemTiming = false,
                circleToSearchHoldMs = 550L,
            ),
            favourites = listOf("com.sujan.pipe", "com.example.browser"),
            bankApps = listOf("com.example.bank"),
        )

        val encoded = SettingsBackup.encode(original)
        val decoded = SettingsBackup.decode(encoded).getOrThrow()
        assertEquals(original, decoded)
    }

    @Test
    fun `out-of-range values in a backup are safely clamped`() {
        val json = """
            {
              "formatVersion": 1,
              "configuration": {
                "edgeWidthDp": 999,
                "leftSideHeightPercent": 5,
                "leftSidePositionPercent": -10,
                "rightSideHeightPercent": 150,
                "rightSidePositionPercent": 200,
                "bubbleOpacity": 0.05,
                "waitMs": 10
              }
            }
        """.trimIndent()

        val restored = SettingsBackup.decode(json).getOrThrow()
        assertEquals(64f, restored.configuration.edgeWidthDp, 0f)
        assertEquals(20, restored.configuration.leftSideHeightPercent)
        assertEquals(0, restored.configuration.leftSidePositionPercent)
        assertEquals(100, restored.configuration.rightSideHeightPercent)
        assertEquals(100, restored.configuration.rightSidePositionPercent)
        assertEquals(0.3f, restored.configuration.bubbleOpacity, 0f)
        assertEquals(200L, restored.configuration.waitMs)
    }

    @Test
    fun `malformed or incomplete JSON fails cleanly`() {
        assertTrue(SettingsBackup.decode("not json").isFailure)
        assertTrue(SettingsBackup.decode("{}").isFailure)
        assertTrue(SettingsBackup.decode("[]").isFailure)
    }
}
