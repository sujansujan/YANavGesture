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

package com.vijayyaso.navgesture.service

import android.content.Context
import android.view.WindowInsets
import android.view.WindowManager
import com.vijayyaso.navgesture.gesture.GestureConfiguration

/**
 * Read from `currentWindowMetrics`, never `resources.displayMetrics`: the latter can
 * report only the app-usable area, while the `rawX/rawY` the recognizer compares against
 * are full-display coordinates, and mixing the two breaks bottom-edge detection.
 */
internal data class ScreenGeometry(
    val widthPx: Int,
    val heightPx: Int,
    val density: Float,
    val navLeftPx: Int,
    val navRightPx: Int,
    val navBottomPx: Int,
) {

    /** From the window bounds, which swap on every rotation the display goes through. */
    val landscape: Boolean get() = widthPx > heightPx

    companion object {
        fun current(context: Context, windowManager: WindowManager): ScreenGeometry {
            val metrics = windowManager.currentWindowMetrics
            val nav = metrics.windowInsets.getInsets(WindowInsets.Type.navigationBars())
            return ScreenGeometry(
                widthPx = metrics.bounds.width(),
                heightPx = metrics.bounds.height(),
                density = context.resources.displayMetrics.density,
                navLeftPx = nav.left,
                navRightPx = nav.right,
                navBottomPx = nav.bottom,
            )
        }
    }
}

/**
 * Strips stop short of each edge's full length so the status bar, app bar controls and
 * the bottom corners stay natively touchable. Side strips can also be sized and anchored
 * anywhere along the edge (e.g. 60% from bottom, 50% centered, etc.).
 */
internal data class OverlayLayout(
    val sideLengthPercent: Int = GestureConfiguration.DEFAULT_SIDE_HEIGHT_PERCENT,
    val bottomLengthPercent: Int = 90,
) {
    /**
     * Vertical `(topPx, heightPx)` for a side strip. [positionPercent] runs from `0` (flush with
     * the bottom edge) through `50` (vertically centered) to `100` (flush with the top edge).
     * When [imeBottomPx] is positive (soft keyboard visible), the strip stops above the keyboard
     * so edge typing never misfires a gesture.
     */
    fun sideVerticalSpan(
        screenHeightPx: Int,
        imeBottomPx: Int,
        minHeightPx: Int = 0,
        lengthPercent: Int = sideLengthPercent,
        positionPercent: Int = GestureConfiguration.DEFAULT_SIDE_POSITION_PERCENT,
    ): Pair<Int, Int> {
        val clampedLength = lengthPercent.coerceIn(
            GestureConfiguration.MIN_SIDE_HEIGHT_PERCENT,
            GestureConfiguration.MAX_SIDE_HEIGHT_PERCENT,
        )
        val clampedPosition = positionPercent.coerceIn(
            GestureConfiguration.MIN_SIDE_POSITION_PERCENT,
            GestureConfiguration.MAX_SIDE_POSITION_PERCENT,
        )
        val fullHeight = (screenHeightPx * clampedLength / 100).coerceAtLeast(1)
        val slack = (screenHeightPx - fullHeight).coerceAtLeast(0)
        val defaultTop = (slack * (100 - clampedPosition) / 100).coerceIn(0, slack)
        if (imeBottomPx <= 0) return defaultTop to fullHeight
        val imeTop = (screenHeightPx - imeBottomPx).coerceAtLeast(0)
        val defaultBottom = defaultTop + fullHeight
        if (imeTop >= defaultBottom) return defaultTop to fullHeight
        if (imeTop <= 1) return 0 to 1
        val top = if (imeTop - defaultTop < minHeightPx) {
            (imeTop - minHeightPx).coerceAtLeast(0)
        } else {
            defaultTop
        }
        return top to (imeTop - top).coerceAtLeast(1)
    }
}
