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
