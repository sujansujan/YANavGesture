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

import android.view.accessibility.AccessibilityEvent
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NavGestureKeyboardSyncTest {

    private val self = "com.vijayyaso.navgesture"

    @Test
    fun `accepts window add, remove, bounds, and unspecified change masks`() {
        assertTrue(
            NavGestureAccessibilityService.shouldSyncKeyboard(
                AccessibilityEvent.TYPE_WINDOWS_CHANGED,
                AccessibilityEvent.WINDOWS_CHANGE_ADDED,
                null,
                self,
            ),
        )
        assertTrue(
            NavGestureAccessibilityService.shouldSyncKeyboard(
                AccessibilityEvent.TYPE_WINDOWS_CHANGED,
                AccessibilityEvent.WINDOWS_CHANGE_REMOVED,
                null,
                self,
            ),
        )
        assertTrue(
            NavGestureAccessibilityService.shouldSyncKeyboard(
                AccessibilityEvent.TYPE_WINDOWS_CHANGED,
                AccessibilityEvent.WINDOWS_CHANGE_BOUNDS,
                null,
                self,
            ),
        )
        assertTrue(
            NavGestureAccessibilityService.shouldSyncKeyboard(
                AccessibilityEvent.TYPE_WINDOWS_CHANGED,
                0,
                null,
                self,
            ),
        )
    }

    @Test
    fun `ignores non-geometry window change flags`() {
        val noisyFlags = listOf(
            AccessibilityEvent.WINDOWS_CHANGE_TITLE,
            AccessibilityEvent.WINDOWS_CHANGE_FOCUSED,
            AccessibilityEvent.WINDOWS_CHANGE_ACTIVE,
            AccessibilityEvent.WINDOWS_CHANGE_ACCESSIBILITY_FOCUSED,
            AccessibilityEvent.WINDOWS_CHANGE_LAYER,
        )
        for (flags in noisyFlags) {
            assertFalse(
                "flag $flags should not trigger keyboard sync",
                NavGestureAccessibilityService.shouldSyncKeyboard(
                    AccessibilityEvent.TYPE_WINDOWS_CHANGED,
                    flags,
                    null,
                    self,
                ),
            )
        }
    }

    @Test
    fun `ignores self-package window state changes and unrelated event types`() {
        assertFalse(
            NavGestureAccessibilityService.shouldSyncKeyboard(
                AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
                0,
                self,
                self,
            ),
        )
        assertTrue(
            NavGestureAccessibilityService.shouldSyncKeyboard(
                AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
                0,
                "com.example.other",
                self,
            ),
        )
        assertFalse(
            NavGestureAccessibilityService.shouldSyncKeyboard(
                AccessibilityEvent.TYPE_VIEW_SCROLLED,
                0,
                "com.example.other",
                self,
            ),
        )
    }
}
