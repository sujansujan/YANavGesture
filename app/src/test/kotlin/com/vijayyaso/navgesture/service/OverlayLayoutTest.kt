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

package com.vijayyaso.navgesture.service

import org.junit.Assert.assertEquals
import org.junit.Test

class OverlayLayoutTest {

    private val layout = OverlayLayout(sideLengthPercent = 80, bottomLengthPercent = 90)

    @Test
    fun `with no keyboard the side strip is centered vertically`() {
        val (top, height) = layout.sideVerticalSpan(screenHeightPx = 2400, imeBottomPx = 0)
        assertEquals(240, top)
        assertEquals(1920, height)
    }

    @Test
    fun `with a keyboard open the side strip stops cleanly above the keyboard`() {
        val (top, height) = layout.sideVerticalSpan(screenHeightPx = 2400, imeBottomPx = 900, minHeightPx = 200)
        assertEquals(240, top)
        assertEquals(1260, height)
        assertEquals(1500, top + height)
    }

    @Test
    fun `with a very tall keyboard the strip shifts up to keep a usable band above it`() {
        val (top, height) = layout.sideVerticalSpan(screenHeightPx = 1000, imeBottomPx = 800, minHeightPx = 180)
        assertEquals(20, top)
        assertEquals(180, height)
        assertEquals(200, top + height)
    }

    @Test
    fun `bottom-anchored 60 percent covers the bottom 60 percent of the screen`() {
        val (top, height) = layout.sideVerticalSpan(
            screenHeightPx = 2400,
            imeBottomPx = 0,
            lengthPercent = 60,
            positionPercent = 0,
        )
        assertEquals(960, top)
        assertEquals(1440, height)
        assertEquals(2400, top + height)
    }

    @Test
    fun `bottom-anchored 50 percent covers the bottom half and stops above the keyboard`() {
        val (top, height) = layout.sideVerticalSpan(
            screenHeightPx = 2400,
            imeBottomPx = 0,
            lengthPercent = 50,
            positionPercent = 0,
        )
        assertEquals(1200, top)
        assertEquals(1200, height)

        val (imeTop, imeHeight) = layout.sideVerticalSpan(
            screenHeightPx = 2400,
            imeBottomPx = 900,
            minHeightPx = 200,
            lengthPercent = 50,
            positionPercent = 0,
        )
        assertEquals(1200, imeTop)
        assertEquals(300, imeHeight)
        assertEquals(1500, imeTop + imeHeight)
    }

    @Test
    fun `top-anchored 50 percent sits at top and is untouched by a keyboard below it`() {
        val (top, height) = layout.sideVerticalSpan(
            screenHeightPx = 2400,
            imeBottomPx = 900,
            minHeightPx = 200,
            lengthPercent = 50,
            positionPercent = 100,
        )
        assertEquals(0, top)
        assertEquals(1200, height)
    }

    @Test
    fun `intermediate vertical position slides smoothly between bottom and top`() {
        // 50% tall (1200px), 1200px slack: position=25% up from bottom -> top = 1200 * 0.75 = 900.
        val (top, height) = layout.sideVerticalSpan(
            screenHeightPx = 2400,
            imeBottomPx = 0,
            lengthPercent = 50,
            positionPercent = 25,
        )
        assertEquals(900, top)
        assertEquals(1200, height)
    }

    @Test
    fun `out-of-range length and position percentages are safely clamped`() {
        val (topLow, heightLow) = layout.sideVerticalSpan(
            screenHeightPx = 1000,
            imeBottomPx = 0,
            lengthPercent = 5,
            positionPercent = -20,
        )
        assertEquals(200, heightLow)
        assertEquals(800, topLow)

        val (topHigh, heightHigh) = layout.sideVerticalSpan(
            screenHeightPx = 1000,
            imeBottomPx = 0,
            lengthPercent = 150,
            positionPercent = 200,
        )
        assertEquals(1000, heightHigh)
        assertEquals(0, topHigh)
    }

    @Test
    fun `split edge uses the configured strip midpoint rather than screen midpoint`() {
        // 60% from bottom on a 2400px screen: strip is y=960..2400, midpoint is y=1680.
        val slots = com.vijayyaso.navgesture.gesture.SwipeSlots(rightSplit = true)
            .with(
                com.vijayyaso.navgesture.gesture.SlotId.Edge(
                    com.vijayyaso.navgesture.gesture.ScreenEdge.RIGHT,
                    com.vijayyaso.navgesture.gesture.SwipeZone.TOP_HALF,
                    com.vijayyaso.navgesture.gesture.SwipeKind.SHORT,
                ),
                com.vijayyaso.navgesture.gesture.SwipeAction.Notifications,
            )
            .with(
                com.vijayyaso.navgesture.gesture.SlotId.Edge(
                    com.vijayyaso.navgesture.gesture.ScreenEdge.RIGHT,
                    com.vijayyaso.navgesture.gesture.SwipeZone.BOTTOM_HALF,
                    com.vijayyaso.navgesture.gesture.SwipeKind.SHORT,
                ),
                com.vijayyaso.navgesture.gesture.SwipeAction.Back,
            )
        val config = com.vijayyaso.navgesture.gesture.GestureConfiguration(
            rightSideHeightPercent = 60,
            rightSidePositionPercent = 0,
            slots = slots,
        )
        val (top, height) = layout.sideVerticalSpan(2400, 0, lengthPercent = 60, positionPercent = 0)
        val tracker = com.vijayyaso.navgesture.gesture.GestureTracker(
            edge = com.vijayyaso.navgesture.gesture.ScreenEdge.RIGHT,
            configuration = config,
            density = 1f,
            screenHeightPx = 2400f,
            sideMidYPx = top + height / 2f,
        )
        // y=1400 is below screen midpoint (1200) but in the TOP HALF of the 60%-from-bottom strip (960..1680).
        tracker.onDown(com.vijayyaso.navgesture.gesture.TouchSample(1080f, 1400f, 0L))
        val armedTop = tracker.onMove(com.vijayyaso.navgesture.gesture.TouchSample(1020f, 1400f, 50L))
        assertEquals(
            com.vijayyaso.navgesture.gesture.TrackerAction.Armed(null, com.vijayyaso.navgesture.gesture.SwipeAction.Notifications),
            armedTop,
        )
        // y=2000 is in the BOTTOM HALF of the strip (1680..2400).
        tracker.onDown(com.vijayyaso.navgesture.gesture.TouchSample(1080f, 2000f, 100L))
        val armedBottom = tracker.onMove(com.vijayyaso.navgesture.gesture.TouchSample(1020f, 2000f, 150L))
        assertEquals(
            com.vijayyaso.navgesture.gesture.TrackerAction.Armed(null, com.vijayyaso.navgesture.gesture.SwipeAction.Back),
            armedBottom,
        )
    }

    @Test
    fun `compactClassName strips the package prefix cleanly`() {
        assertEquals(
            "PipeOverlayActivity",
            ActivityCatalog.compactClassName("com.sujan.pipe", "com.sujan.pipe.PipeOverlayActivity"),
        )
        assertEquals(
            "ui.SearchActivity",
            ActivityCatalog.compactClassName("com.example.app", "com.example.app.ui.SearchActivity"),
        )
    }
}
