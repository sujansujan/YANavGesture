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

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.Log

/** One exported, permission-free activity of an installed app that can be launched directly. */
data class ActivityEntry(
    val packageName: String,
    val className: String,
    val label: String,
    val shortName: String,
    val hasOwnIcon: Boolean = false,
)

/**
 * Lists and launches exported activities of installed apps. Only activities that are exported,
 * enabled, and require no permission are offered (matching [ShortcutCatalog.usable]).
 */
object ActivityCatalog {

    @Volatile
    var lastFailure: String? = null
        private set

    fun forPackage(context: Context, packageName: String): List<ActivityEntry> {
        val pm = context.packageManager
        val info = packageInfo(pm, packageName) ?: return emptyList()
        val activities = info.activities ?: return emptyList()
        val appLabel = runCatching {
            val appInfo = info.applicationInfo ?: pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(appInfo).toString()
        }.getOrDefault(packageName)
        return activities
            .filter { it.exported && it.enabled && it.permission == null }
            .distinctBy { it.name }
            .map { activity ->
                val shortName = compactClassName(packageName, activity.name)
                val rawLabel = runCatching { activity.loadLabel(pm).toString() }.getOrNull()
                val label = when {
                    rawLabel.isNullOrBlank() || rawLabel == appLabel || rawLabel == activity.name -> shortName
                    else -> rawLabel
                }
                ActivityEntry(
                    packageName = packageName,
                    className = activity.name,
                    label = label,
                    shortName = shortName,
                    hasOwnIcon = activity.icon != 0,
                )
            }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
    }

    /** Launches [packageName]/[className] without TASK_ON_HOME so overlays stay above the running app. */
    fun launch(context: Context, packageName: String, className: String): Boolean = runCatching {
        val intent = Intent()
            .setComponent(ComponentName(packageName, className))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }.onFailure { throwable ->
        lastFailure = "$packageName/$className: ${throwable.javaClass.name}"
        Log.w(TAG, "starting activity $packageName/$className threw", throwable)
    }.onSuccess {
        lastFailure = null
    }.isSuccess

    /** Returns the activity's icon, falling back to its owning app's icon. */
    fun icon(context: Context, packageName: String, className: String): Drawable? {
        val pm = context.packageManager
        return runCatching { pm.getActivityIcon(ComponentName(packageName, className)) }.getOrNull()
            ?: runCatching { pm.getApplicationIcon(packageName) }.getOrNull()
    }

    /** Returns (appLabel, activityLabel) if the activity is still installed and launchable, else null. */
    fun describe(context: Context, packageName: String, className: String): Pair<String, String>? {
        val pm = context.packageManager
        val info: ActivityInfo = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getActivityInfo(ComponentName(packageName, className), PackageManager.ComponentInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getActivityInfo(ComponentName(packageName, className), 0)
            }
        }.getOrNull() ?: return null
        if (!info.exported || !info.enabled || info.permission != null) return null
        val appLabel = runCatching {
            pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
        }.getOrDefault(packageName)
        val shortName = compactClassName(packageName, className)
        val rawLabel = runCatching { info.loadLabel(pm).toString() }.getOrNull()
        val label = when {
            rawLabel.isNullOrBlank() || rawLabel == appLabel || rawLabel == className -> shortName
            else -> rawLabel
        }
        return appLabel to label
    }

    /** Turns `com.foo.bar.ui.SearchActivity` into `SearchActivity` or `ui.SearchActivity`. */
    internal fun compactClassName(packageName: String, className: String): String {
        val stripped = className.removePrefix(packageName).trimStart('.')
        if (stripped.isNotBlank()) return stripped
        return className.substringAfterLast('.').ifBlank { className }
    }

    private fun packageInfo(pm: PackageManager, packageName: String): PackageInfo? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(
                packageName,
                PackageManager.PackageInfoFlags.of(PackageManager.GET_ACTIVITIES.toLong()),
            )
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(packageName, PackageManager.GET_ACTIVITIES)
        }
    }.getOrNull()

    private const val TAG = "NavGesture"
}
