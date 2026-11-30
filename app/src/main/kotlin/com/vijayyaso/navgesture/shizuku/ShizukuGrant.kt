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

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import com.vijayyaso.navgesture.BuildConfig
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku

/** Outcome of a one-tap Shizuku permission grant attempt. */
sealed interface ShizukuGrantResult {
    data object Granted : ShizukuGrantResult
    data object NotRunning : ShizukuGrantResult
    data object Denied : ShizukuGrantResult
    data class Failed(val reason: String) : ShizukuGrantResult
}

/**
 * Grants YANavGesture's ADB-only permissions (`WRITE_SECURE_SETTINGS`, `DUMP`,
 * `PACKAGE_USAGE_STATS`) via Shizuku's official UserService API when Shizuku is running.
 */
object ShizukuGrant {

    private const val REQUEST_CODE = 4091
    private const val PERMISSION_TIMEOUT_MS = 30_000L
    private const val BIND_TIMEOUT_MS = 10_000L

    fun isRunning(): Boolean = runCatching { Shizuku.pingBinder() }.getOrDefault(false)

    suspend fun grant(context: Context, permissions: List<String>): ShizukuGrantResult {
        if (permissions.isEmpty()) return ShizukuGrantResult.Granted
        if (!isRunning()) return ShizukuGrantResult.NotRunning
        if (!ensureAuthorized()) return ShizukuGrantResult.Denied

        val args = Shizuku.UserServiceArgs(
            ComponentName(context.packageName, ShizukuGrantService::class.java.name),
        )
            .daemon(false)
            .processNameSuffix("shizuku_grant")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)

        val bound = CompletableDeferred<IShizukuGrantService?>()
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                val service = binder?.takeIf { it.isBinderAlive }
                    ?.let { IShizukuGrantService.Stub.asInterface(it) }
                bound.complete(service)
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                if (!bound.isCompleted) bound.complete(null)
            }
        }

        return try {
            withContext(Dispatchers.Main) {
                Shizuku.bindUserService(args, connection)
            }
            val service = withTimeoutOrNull(BIND_TIMEOUT_MS) { bound.await() }
                ?: return ShizukuGrantResult.Failed("Shizuku service did not connect")

            withContext(Dispatchers.IO) {
                for (permission in permissions) {
                    val error = runCatching { service.grantPermission(context.packageName, permission) }
                        .getOrElse { it.message ?: it.javaClass.simpleName }
                    if (error.isNotEmpty()) {
                        return@withContext ShizukuGrantResult.Failed(error)
                    }
                }
                ShizukuGrantResult.Granted
            }
        } catch (t: Throwable) {
            ShizukuGrantResult.Failed(t.message ?: t.javaClass.simpleName)
        } finally {
            runCatching { Shizuku.unbindUserService(args, connection, true) }
        }
    }

    private suspend fun ensureAuthorized(): Boolean {
        val current = runCatching { Shizuku.checkSelfPermission() }.getOrDefault(PackageManager.PERMISSION_DENIED)
        if (current == PackageManager.PERMISSION_GRANTED) return true
        val decision = CompletableDeferred<Boolean>()
        val listener = Shizuku.OnRequestPermissionResultListener { code, grantResult ->
            if (code == REQUEST_CODE) {
                decision.complete(grantResult == PackageManager.PERMISSION_GRANTED)
            }
        }
        return try {
            withContext(Dispatchers.Main) {
                Shizuku.addRequestPermissionResultListener(listener)
                Shizuku.requestPermission(REQUEST_CODE)
            }
            withTimeoutOrNull(PERMISSION_TIMEOUT_MS) { decision.await() } == true
        } catch (_: Throwable) {
            false
        } finally {
            runCatching { Shizuku.removeRequestPermissionResultListener(listener) }
        }
    }
}
