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

package com.vijayyaso.navgesture.ui

import android.widget.Toast
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import com.vijayyaso.navgesture.BuildConfig
import com.vijayyaso.navgesture.R
import com.vijayyaso.navgesture.shizuku.ShizukuGrant
import com.vijayyaso.navgesture.shizuku.ShizukuGrantResult
import kotlinx.coroutines.launch

/**
 * One-tap button that grants the requested ADB permissions through Shizuku (github build only).
 */
@Composable
internal fun ShizukuGrantButton(
    permissions: List<String>,
    onGranted: () -> Unit,
    modifier: Modifier = Modifier,
    onMessage: ((String) -> Unit)? = null,
) {
    if (BuildConfig.IS_PLAY || permissions.isEmpty()) return
    val context = LocalContext.current
    val resources = LocalResources.current
    val grantedText = stringResource(R.string.shizuku_granted)
    val notRunningText = stringResource(R.string.shizuku_not_running)
    val deniedText = stringResource(R.string.shizuku_denied)
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }

    val notify: (String) -> Unit = { msg ->
        if (onMessage != null) {
            onMessage(msg)
        } else {
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
        }
    }

    FilledTonalButton(
        onClick = {
            if (busy) return@FilledTonalButton
            busy = true
            scope.launch {
                val result = ShizukuGrant.grant(context, permissions)
                busy = false
                when (result) {
                    ShizukuGrantResult.Granted -> {
                        notify(grantedText)
                        onGranted()
                    }
                    ShizukuGrantResult.NotRunning -> notify(notRunningText)
                    ShizukuGrantResult.Denied -> notify(deniedText)
                    is ShizukuGrantResult.Failed -> notify(resources.getString(R.string.shizuku_failed, result.reason))
                }
            }
        },
        enabled = !busy,
        modifier = modifier,
    ) {
        Text(stringResource(if (busy) R.string.action_granting_shizuku else R.string.action_grant_shizuku))
    }
}
