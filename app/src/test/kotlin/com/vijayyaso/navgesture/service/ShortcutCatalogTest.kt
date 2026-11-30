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

import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Test

class ShortcutCatalogTest {

    @Test
    fun `stripHomeTaskFlag removes TASK_ON_HOME while keeping NEW_TASK and CLEAR_TASK`() {
        val shortcutFlags = Intent.FLAG_ACTIVITY_NEW_TASK or
            Intent.FLAG_ACTIVITY_CLEAR_TASK or
            Intent.FLAG_ACTIVITY_TASK_ON_HOME
        val stripped = ShortcutCatalog.stripHomeTaskFlag(shortcutFlags)
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK, stripped)
    }

    @Test
    fun `stripHomeTaskFlag leaves intents without TASK_ON_HOME unchanged`() {
        val flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        assertEquals(flags, ShortcutCatalog.stripHomeTaskFlag(flags))
    }
}
