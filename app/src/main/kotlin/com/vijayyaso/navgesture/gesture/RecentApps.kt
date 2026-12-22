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

package com.vijayyaso.navgesture.gesture

/** Orders resumed packages for app switching, excluding packages that cannot be selected. */
object RecentApps {
    fun order(
        resumedOldestFirst: List<String>,
        self: String,
        homes: Set<String>,
        launchable: (String) -> Boolean,
    ): List<String> = order(resumedOldestFirst, self, homes, Int.MAX_VALUE, launchable)

    fun order(
        resumedOldestFirst: List<String>,
        self: String,
        homes: Set<String>,
        limit: Int,
        launchable: (String) -> Boolean,
    ): List<String> {
        if (limit <= 0 || resumedOldestFirst.isEmpty()) return emptyList()
        val seen = HashSet<String>()
        val result = ArrayList<String>(minOf(limit, 16))
        for (i in resumedOldestFirst.lastIndex downTo 0) {
            val packageName = resumedOldestFirst[i]
            if (packageName == self || packageName in homes || !seen.add(packageName)) continue
            if (launchable(packageName)) {
                result.add(packageName)
                if (result.size >= limit) break
            }
        }
        return result
    }

    /**
     * True when the newest resumed package is the first of [ordered], that is, the app the user
     * is in is part of the list. False when the newest one was dropped (a home screen, the
     * phone's Settings, our own app), because then the first listed app is a different app.
     */
    fun currentIsFirst(resumedOldestFirst: List<String>, ordered: List<String>): Boolean {
        val newest = resumedOldestFirst.lastOrNull() ?: return false
        return newest == ordered.firstOrNull()
    }

    /**
     * True when [ordered] leaves fewer than [MIN_OTHERS] apps to switch to once the app in
     * front is left out. A long stay in one app (a video) empties a short window, so the
     * caller reads a longer one; that only adds older apps after the short list's.
     */
    fun tooFew(ordered: List<String>, currentFirst: Boolean): Boolean {
        val others = ordered.size - if (currentFirst && ordered.isNotEmpty()) 1 else 0
        return others < MIN_OTHERS
    }

    /** The app before the one in front: the second entry when the first is the app in front. */
    fun previous(ordered: List<String>, currentFirst: Boolean): String? =
        ordered.getOrNull(if (currentFirst) 1 else 0)

    /** Fewer apps than this to switch to and the list is too thin to be useful. */
    const val MIN_OTHERS = 2
}

/**
 * Incremental MRU cache of `ACTIVITY_RESUMED` events so callers only query UsageStatsManager for
 * events since the previous watermark instead of re-reading 30 minutes or 24 hours on every swipe.
 */
internal class RecentHistory(private val maxEntries: Int = 64) {

    private val timestamps = HashMap<String, Long>()
    private var orderedCache: List<String>? = null

    var lastQueriedMs: Long = 0L
    var loadedWide: Boolean = false

    fun record(packageName: String, timestampMs: Long) {
        val existing = timestamps[packageName]
        if (existing != null && existing >= timestampMs) return
        timestamps[packageName] = timestampMs
        orderedCache = null
    }

    fun pruneOlderThan(cutoffMs: Long) {
        if (timestamps.isEmpty()) return
        val iterator = timestamps.entries.iterator()
        var changed = false
        while (iterator.hasNext()) {
            if (iterator.next().value < cutoffMs) {
                iterator.remove()
                changed = true
            }
        }
        if (timestamps.size > maxEntries) {
            val keep = timestamps.entries.sortedBy { it.value }.takeLast(maxEntries)
            timestamps.clear()
            keep.forEach { timestamps[it.key] = it.value }
            changed = true
        }
        if (changed) orderedCache = null
    }

    /** Packages ordered oldest-resumed first, newest last. */
    fun oldestFirst(): List<String> {
        orderedCache?.let { return it }
        val sorted = timestamps.entries.sortedBy { it.value }.map { it.key }
        orderedCache = sorted
        return sorted
    }

    fun isEmpty(): Boolean = timestamps.isEmpty()

    fun clear() {
        timestamps.clear()
        orderedCache = null
        lastQueriedMs = 0L
        loadedWide = false
    }
}
