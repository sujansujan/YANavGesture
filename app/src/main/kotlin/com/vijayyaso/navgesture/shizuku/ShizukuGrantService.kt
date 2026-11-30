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

package com.vijayyaso.navgesture.shizuku

import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

/**
 * Runs inside Shizuku's privileged shell process (UID 2000) to execute `pm grant` on behalf of
 * YANavGesture without requiring a PC or manual command copy-paste.
 */
class ShizukuGrantService : IShizukuGrantService.Stub() {

    override fun destroy() {
        exitProcess(0)
    }

    override fun grantPermission(packageName: String, permission: String): String {
        if (!ALLOWED_PERMISSIONS.contains(permission)) {
            return "permission not allowed"
        }
        return runCatching {
            val process = ProcessBuilder("pm", "grant", packageName, permission)
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText().trim() }
            if (!process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                process.destroy()
                return@runCatching "timed out"
            }
            if (process.exitValue() == 0) "" else output.ifEmpty { "exit ${process.exitValue()}" }
        }.getOrElse { throwable ->
            throwable.message ?: throwable.javaClass.simpleName
        }
    }

    private companion object {
        const val TIMEOUT_SECONDS = 10L
        val ALLOWED_PERMISSIONS = setOf(
            "android.permission.WRITE_SECURE_SETTINGS",
            "android.permission.DUMP",
            "android.permission.PACKAGE_USAGE_STATS",
        )
    }
}
