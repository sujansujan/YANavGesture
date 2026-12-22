// Copyright (C) 2026  Henrique Almeida <me@h3nc4.com>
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

import android.app.ActivityManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.util.Log
import com.vijayyaso.navgesture.gesture.RecentApps
import com.vijayyaso.navgesture.gesture.RecentHistory
import com.vijayyaso.navgesture.ui.hasUsageAccess
import java.util.concurrent.ConcurrentHashMap

/**
 * Walks the apps the user came from, which Android exposes to nobody: there is no global
 * action for it, so the order is read from usage events and the app is launched outright.
 *
 * Starting an activity from here is a background start, allowed only because the service
 * holds a visible accessibility overlay. Measured on HyperOS as
 * `BAL_ALLOW_NON_APP_VISIBLE_WINDOW`, so the edge strips are what make this legal.
 *
 * Needs the usage access the user grants in Settings, and reports [lastFailure] when it is
 * missing so the diagnostics panel can say so rather than the gesture looking broken.
 */
class AppSwitcher(internal val context: Context) {

    private val history = RecentHistory()
    private val launchableCache = ConcurrentHashMap<String, Boolean>()

    @Volatile
    private var cachedHomes: Set<String>? = null

    @Volatile
    private var cachedHomesAtNanos: Long = 0L

    /** Invalidates cached package visibility/home metadata after an app install, update, or removal. */
    fun invalidatePackageCache(packageName: String? = null) {
        cachedHomes = null
        if (packageName == null) {
            launchableCache.clear()
        } else {
            launchableCache.remove(packageName)
        }
    }

    /**
     * Launches a selected app and reports failures to the diagnostics panel. This is the only way
     * an app is started, so the practice backstop sits here.
     */
    fun launch(packageName: String): Boolean {
        if (PracticeSession.blocks("launch", packageName)) return false
        return runCatching {
            val intent = context.packageManager.getLaunchIntentForPackage(packageName)
            if (intent == null) {
                launchableCache[packageName] = false
                val message = "app switch: $packageName has no launcher entry"
                lastFailure = message
                Log.w(TAG, message)
                return false
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

            // HyperOS supplies the slide animation; an activity trampoline added 190ms.
            context.startActivity(intent)
        }.onFailure { throwable ->
            lastFailure = "app switch: starting $packageName threw ${throwable.javaClass.name}"
            Log.w(TAG, "startActivity($packageName) threw", throwable)
        }.onSuccess {
            lastFailure = null
            Log.i(TAG, "ACTION_PERFORMED launch $packageName")
        }.isSuccess
    }

    /**
     * Apps by when each was last in front, newest first, every package once. Our own package
     * is dropped, and so is anything with no launcher entry: the home screen resumes between
     * every pair of apps and advertises CATEGORY_HOME rather than CATEGORY_LAUNCHER, so
     * leaving it in makes a step land on a package that cannot be started.
     */
    fun recentApps(maxApps: Int = MAX_APPS): RecentList {
        if (!hasUsageAccess(context)) {
            synchronized(history) { history.clear() }
            return RecentList(emptyList(), false)
        }
        val usage = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return RecentList(emptyList(), false)
        val now = System.currentTimeMillis()
        // Apps the user can still return to: recent ones whose process is alive. Clearing the
        // system recents kills those processes, so the row empties with it.
        val alive = runningPackages()
        val homes = homePackages()
        synchronized(history) {
            val from = if (history.lastQueriedMs == 0L) {
                now - TRAIL_WINDOW_MS
            } else {
                maxOf(now - TRAIL_WINDOW_MS, history.lastQueriedMs - CURSOR_OVERLAP_MS)
            }
            if (!ingestUsageEvents(usage, from, now)) return RecentList(emptyList(), false)
            history.lastQueriedMs = now
            history.pruneOlderThan(now - WIDE_WINDOW_MS)
            val short = projectHistory(alive, homes, maxApps, windowMin = (now - from) / 60_000)
            if (!RecentApps.tooFew(short.packages, short.currentFirst) || history.loadedWide) {
                return short
            }
            // A long stay in one app leaves no resume in the short window; backfill once from the
            // 24-hour window so subsequent swipes remain incremental.
            if (ingestUsageEvents(usage, now - WIDE_WINDOW_MS, now)) {
                history.loadedWide = true
                history.pruneOlderThan(now - WIDE_WINDOW_MS)
                return projectHistory(alive, homes, maxApps, windowMin = WIDE_WINDOW_MS / 60_000)
            }
            return short
        }
    }

    private fun ingestUsageEvents(usage: UsageStatsManager, from: Long, now: Long): Boolean {
        if (now <= from) return true
        val events = runCatching { usage.queryEvents(from, now) }.getOrNull() ?: return false
        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType != UsageEvents.Event.ACTIVITY_RESUMED) continue
            val pkg = event.packageName ?: continue
            history.record(pkg, event.timeStamp)
        }
        return true
    }

    private fun projectHistory(
        alive: Set<String>,
        homes: Set<String>,
        maxApps: Int,
        windowMin: Long,
    ): RecentList {
        val resumed = history.oldestFirst()
        val recent = if (alive.isEmpty()) resumed else resumed.filter { it in alive }
        Log.i(
            TAG,
            "SWITCHER_POOL window=${windowMin}min usage=${resumed.size} " +
                "running=${alive.size} kept=${recent.size}",
        )
        val ordered = RecentApps.order(
            resumedOldestFirst = recent.filterNot { it in HOUSEKEEPING },
            self = context.packageName,
            homes = homes,
            limit = maxApps,
            launchable = ::isLaunchable,
        )
        // The raw newest event, before any filter: when it was dropped the user is in an app
        // the list hides, and the first listed app is not the current one.
        return RecentList(ordered, RecentApps.currentIsFirst(resumed, ordered))
    }

    internal fun isLaunchable(packageName: String): Boolean =
        launchableCache.computeIfAbsent(packageName) { pkg ->
            context.packageManager.getLaunchIntentForPackage(pkg) != null
        }

    /** [packages] newest first; [currentFirst] says the first one is the app in front now. */
    data class RecentList(val packages: List<String>, val currentFirst: Boolean)

    /**
     * Packages with a live process. Android hides other apps' processes from ordinary
     * callers on newer releases; an unusable answer (only ourselves) is treated as unknown.
     */
    @Suppress("DEPRECATION")
    private fun runningPackages(): Set<String> = runCatching {
        val manager = context.getSystemService(ActivityManager::class.java) ?: return emptySet()
        val packages = manager.runningAppProcesses.orEmpty()
            .flatMap { it.pkgList?.toList().orEmpty() }
            .toSet()
        if (packages.size <= 1) emptySet() else packages
    }.getOrDefault(emptySet())

    internal fun homePackages(): Set<String> {
        val now = System.nanoTime()
        val cached = cachedHomes
        if (cached != null && now - cachedHomesAtNanos < HOMES_CACHE_TTL_NANOS) return cached
        val loaded = context.packageManager.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
            0,
        ).mapNotNull { it.activityInfo?.packageName }.toSet()
        cachedHomes = loaded
        cachedHomesAtNanos = now
        return loaded
    }

    companion object {
        private const val TAG = "NavGesture"
        private const val TRAIL_WINDOW_MS = 30L * 60L * 1000L

        /** Small overlap so events at the exact previous millisecond boundary are never missed. */
        private const val CURSOR_OVERLAP_MS = 1_000L

        /** Read only once when the short window gives too few apps; heavier, so never first. */
        private const val WIDE_WINDOW_MS = 24L * 60L * 60L * 1000L

        /** A row, not a list: the panel shows six, so anything past eight is unreachable. */
        private const val MAX_APPS = 8

        private const val HOMES_CACHE_TTL_NANOS = 60L * 1_000_000_000L

        /**
         * MIUI starts these itself, for scans and installs, so they would sit in the row
         * permanently without the user ever opening them.
         */
        private val HOUSEKEEPING = setOf(
            "com.miui.securitycenter",
            "com.miui.securityadd",
            "com.miui.securitycore",
            "com.lbe.security.miui",
        )

        @Volatile
        var lastFailure: String? = null
            private set
    }
}
