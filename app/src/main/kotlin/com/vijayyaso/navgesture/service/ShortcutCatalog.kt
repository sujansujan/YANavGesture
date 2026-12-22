// Copyright (C) 2026  Vijayyaso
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
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.util.Log

/** One shortcut of an app, ready to start. [iconRes] is 0 when it has none. */
data class ShortcutEntry(
    val packageName: String,
    val id: String,
    val label: String,
    val iconRes: Int,
    val intents: List<Intent>,
)

/** Whether this build can read the run-time shortcuts, and what is missing if not. */
enum class RuntimeAccess {
    /** The play build never reads them. */
    NOT_IN_BUILD,

    /** The one-time permission from a computer is missing. */
    NEEDS_GRANT,

    /** Granted, but Usage access is off, which the system also asks for. */
    NEEDS_USAGE_ACCESS,

    /** Granted, but the system's list could not be read; only fixed shortcuts are shown. */
    UNREADABLE,
    READY,
}

/** The run-time shortcuts by package, and whether they could be read at all. */
data class RuntimeRead(val access: RuntimeAccess, val byPackage: Map<String, List<ShortcutEntry>>)

/**
 * Every app shortcut NavGesture can offer: the fixed ones from [StaticShortcuts], then the
 * run-time ones from [RuntimeShortcuts] (github build, after a one-time grant) that the fixed
 * list does not already hold. A fixed shortcut wins a clash, since its data URI is exact.
 *
 * Starting one from the service is a background start, allowed for the same reason as
 * [AppSwitcher.launch]: the edge strips are visible at that moment.
 */
object ShortcutCatalog {

    /** Why the last [launch] failed, for the diagnostics panel. */
    @Volatile
    var lastFailure: String? = null
        private set

    private class CachedRuntime(
        val entries: List<ShortcutEntry>,
        val withRuntime: Boolean,
        val cachedAtNanos: Long,
    )

    private val staticCache = java.util.concurrent.ConcurrentHashMap<String, List<ShortcutEntry>>()
    private val runtimeCache = java.util.concurrent.ConcurrentHashMap<String, CachedRuntime>()

    /** Clears cached shortcuts for one package (for example after an app update or uninstall). */
    fun invalidatePackage(packageName: String) {
        staticCache.remove(packageName)
        runtimeCache.remove(packageName)
    }

    /** Clears all cached shortcuts. */
    fun clearCache() {
        staticCache.clear()
        runtimeCache.clear()
    }

    /** The picker's list for [packages], with one bulk static query and one runtime read for all. */
    fun forPackages(context: Context, packages: List<String>): Pair<RuntimeAccess, Map<String, List<ShortcutEntry>>> {
        val packageSet = packages.toSet()
        val staticByPackage = StaticShortcuts.forPackages(context, packageSet)
        val runtime = RuntimeShortcuts.readAll(context)
        val now = System.nanoTime()
        for (name in packageSet) {
            staticCache[name] = staticByPackage[name].orEmpty()
            if (runtime.access == RuntimeAccess.READY) {
                runtimeCache[name] = CachedRuntime(
                    entries = runtime.byPackage[name].orEmpty(),
                    withRuntime = true,
                    cachedAtNanos = now,
                )
            }
        }
        val merged = packages.associateWith { name ->
            merge(staticByPackage[name].orEmpty(), runtime.byPackage[name].orEmpty())
        }.filterValues { it.isNotEmpty() }
        return runtime.access to merged
    }

    /**
     * The shortcut a slot stored; null if gone. Uses the in-memory cache so gesture launches skip
     * `dumpsys shortcut` (100x+ faster), refreshing on [forceRefresh], permission change, or TTL.
     */
    fun find(
        context: Context,
        packageName: String,
        shortcutId: String,
        forceRefresh: Boolean = false,
    ): ShortcutEntry? {
        val fixed = if (forceRefresh) {
            StaticShortcuts.forPackage(context, packageName).also { staticCache[packageName] = it }
        } else {
            staticCache[packageName]
                ?: StaticShortcuts.forPackage(context, packageName).also { staticCache[packageName] = it }
        }
        fixed.firstOrNull { it.id == shortcutId }?.let { return it }

        val canReadRuntime = RuntimeShortcuts.canRead(context)
        val now = System.nanoTime()
        if (!forceRefresh) {
            val cached = runtimeCache[packageName]
            if (cached != null &&
                cached.withRuntime == canReadRuntime &&
                now - cached.cachedAtNanos < RUNTIME_CACHE_TTL_NANOS
            ) {
                return cached.entries.firstOrNull { it.id == shortcutId }
            }
        }
        val runtimeEntries = RuntimeShortcuts.forPackage(context, packageName)
        runtimeCache[packageName] = CachedRuntime(
            entries = runtimeEntries,
            withRuntime = canReadRuntime,
            cachedAtNanos = now,
        )
        return runtimeEntries.firstOrNull { it.id == shortcutId }
    }

    fun launch(context: Context, shortcut: ShortcutEntry): Boolean = runCatching {
        // A fresh copy, so the stored intents keep their flags for the next launch.
        // Drop TASK_ON_HOME (added by Android's shortcut service for home-screen launchers) so
        // shortcuts launched from an edge gesture stay above the currently running app.
        val intents = shortcut.intents.map { source ->
            Intent(source).apply { flags = stripHomeTaskFlag(flags) }
        }.toTypedArray()
        if (intents.size == 1) {
            context.startActivity(intents[0])
        } else {
            context.startActivities(intents)
        }
    }.onFailure { throwable ->
        lastFailure = "${shortcut.id}: ${throwable.javaClass.name}"
        Log.w(TAG, "starting shortcut ${shortcut.packageName}/${shortcut.id} threw", throwable)
    }.onSuccess {
        lastFailure = null
    }.isSuccess

    /** Clears [Intent.FLAG_ACTIVITY_TASK_ON_HOME] while keeping all other intent flags intact. */
    internal fun stripHomeTaskFlag(flags: Int): Int =
        flags and Intent.FLAG_ACTIVITY_TASK_ON_HOME.inv()

    /** The shortcut's own icon, for the picker; null when it has none. */
    fun icon(context: Context, shortcut: ShortcutEntry): Drawable? {
        if (shortcut.iconRes == 0) return null
        return runCatching {
            context.packageManager.getResourcesForApplication(shortcut.packageName)
                .getDrawable(shortcut.iconRes, null)
        }.getOrNull()
    }

    /**
     * Listed only if every intent reaches an exported, enabled activity of the app itself that
     * needs no permission. A launcher starts shortcuts as the app; NavGesture starts them as
     * itself, so anything it lists is something any app could already start.
     */
    fun usable(manager: PackageManager, shortcut: ShortcutEntry): Boolean =
        shortcut.intents.all { intent ->
            val info = activityFor(manager, intent) ?: return@all false
            info.exported && info.enabled && info.permission == null &&
                info.packageName == shortcut.packageName
        }

    private fun activityFor(manager: PackageManager, intent: Intent): ActivityInfo? {
        val component = intent.component
        return runCatching {
            if (component != null) {
                manager.getActivityInfo(component, 0)
            } else {
                manager.resolveActivity(intent, 0)?.activityInfo
            }
        }.getOrNull()
    }

    private fun merge(fixed: List<ShortcutEntry>, runtime: List<ShortcutEntry>): List<ShortcutEntry> {
        val ids = fixed.mapTo(HashSet()) { it.id }
        return fixed + runtime.filter { it.id !in ids }
    }

    private const val TAG = "NavGesture"
    private const val RUNTIME_CACHE_TTL_NANOS = 10L * 60L * 1_000_000_000L
}
