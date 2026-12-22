// Copyright (C) 2026  Henrique Almeida <me@h3nc4.com>
// Copyright (C) 2026  Victor Eduardo (@victoresidoro)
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

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import com.vijayyaso.navgesture.R
import com.vijayyaso.navgesture.gesture.GestureAction
import com.vijayyaso.navgesture.gesture.RecentApps
import com.vijayyaso.navgesture.gesture.SwipeAction
import com.vijayyaso.navgesture.navigation.NavigationIntegrationFactory
import com.vijayyaso.navgesture.ui.hasUsageAccess

/**
 * MIUI/HyperOS occasionally returns `false` from
 * [AccessibilityService.performGlobalAction] for no clear reason, so failures are
 * recorded for the diagnostics panel instead of looking like a recognizer bug.
 */
class GestureActionPerformer(private val service: AccessibilityService) {

    val switcher = AppSwitcher(service)

    // Listens to the camera service from start() to stop(); a failure goes to lastFailure.
    internal val torch = Torch(
        cameras = AndroidTorchCameras(service),
        record = { lastFailure = it },
        log = { Log.i(TAG, it) },
    )

    /** One at a time, so two quick corner swipes start their shortcuts in order. */
    private val shortcutThread = java.util.concurrent.Executors.newSingleThreadExecutor { task ->
        Thread(task, "NavGesture-shortcut").apply { isDaemon = true }
    }

    // Set when the service goes away, so a shortcut still queued then starts nothing.
    @Volatile
    private var closed = false

    private val mainHandler = Handler(Looper.getMainLooper())

    private val assistantTag: String? by lazy {
        NavigationIntegrationFactory.create(service).assistantAttributionTag
    }

    /** Runs an action. The two app-list actions are the overlay's, not this. */
    fun perform(action: SwipeAction): Boolean {
        if (action is SwipeAction.AppShortcut) return appShortcut(action)
        if (action is SwipeAction.AppActivity) return appActivity(action)
        if (action is SwipeAction.TaskerTask) return taskerTask(action)
        val globalAction = when (action) {
            SwipeAction.Back -> return global("Back", AccessibilityService.GLOBAL_ACTION_BACK)
            SwipeAction.Home -> return global("Home", AccessibilityService.GLOBAL_ACTION_HOME)
            SwipeAction.Recents -> return global("Recents", AccessibilityService.GLOBAL_ACTION_RECENTS)
            SwipeAction.Notifications -> AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS
            SwipeAction.QuickSettings -> AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS
            SwipeAction.Screenshot -> AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT
            SwipeAction.LockScreen -> AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN
            SwipeAction.PowerMenu -> AccessibilityService.GLOBAL_ACTION_POWER_DIALOG
            SwipeAction.SplitScreen -> AccessibilityService.GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN
            is SwipeAction.OpenApp -> {
                val launched = switcher.launch(action.packageName)
                if (!launched) lastFailure = "${action.id}: ${AppSwitcher.lastFailure}"
                return launched
            }
            SwipeAction.PreviousApp -> return previousApp()
            SwipeAction.Torch -> {
                Log.i(TAG, "SWIPE_ACTION ${action.id}")
                val toggled = torch.toggle()
                if (toggled) Log.i(TAG, "ACTION_PERFORMED torch")
                return toggled
            }
            SwipeAction.Assist -> return assist()
            SwipeAction.None, SwipeAction.RecentsList, SwipeAction.FavouritesList,
            is SwipeAction.AppShortcut, is SwipeAction.AppActivity, is SwipeAction.TaskerTask,
            -> return false
        }
        Log.i(TAG, "SWIPE_ACTION ${action.id}")
        return global(action.id, globalAction)
    }

    /** Launches the default digital assistant / search overlay without pulling Home behind it. */
    private fun assist(): Boolean {
        Log.i(TAG, "SWIPE_ACTION ${SwipeAction.Assist.id}")
        val actions = listOf(
            Intent.ACTION_ASSIST,
            Intent.ACTION_SEARCH_LONG_PRESS,
            Intent.ACTION_VOICE_COMMAND,
        )
        for (intentAction in actions) {
            val intent = Intent(intentAction).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val started = runCatching { service.startActivity(intent) }.isSuccess
            if (started) {
                lastFailure = null
                Log.i(TAG, "ACTION_PERFORMED assist ($intentAction)")
                return true
            }
        }
        lastFailure = "assist: no assistant or search overlay found"
        Log.w(TAG, lastFailure.orEmpty())
        return false
    }

    /** Starts a specific exported activity directly. */
    private fun appActivity(activity: SwipeAction.AppActivity): Boolean {
        Log.i(TAG, "SWIPE_ACTION ${activity.id}")
        val launched = ActivityCatalog.launch(service, activity.packageName, activity.className)
        if (launched) {
            Log.i(TAG, "ACTION_PERFORMED ${activity.id}")
        } else {
            lastFailure = "${activity.id}: ${ActivityCatalog.lastFailure}"
        }
        return launched
    }

    /** Runs a named Tasker task off the touch thread via Tasker's external-access broadcast. */
    private fun taskerTask(task: SwipeAction.TaskerTask): Boolean {
        Log.i(TAG, "SWIPE_ACTION ${task.id}")
        runCatching {
            shortcutThread.execute {
                if (closed || PracticeSession.blocks("tasker", task.id)) return@execute
                val error = TaskerBridge.runTask(service, task.taskName)
                if (error == null) {
                    Log.i(TAG, "ACTION_PERFORMED ${task.id}")
                } else {
                    lastFailure = "${task.id}: $error"
                    Log.w(TAG, lastFailure.orEmpty())
                }
            }
        }.onFailure { Log.w(TAG, "${task.id}: dropped, the service is stopping") }
        return true
    }

    /**
     * Resolves from [ShortcutCatalog]'s cache so repeated triggers launch in <1 ms instead of
     * running `dumpsys shortcut` every time. If launch fails (for instance after an app update
     * moved the shortcut), refreshes once from the system and retries.
     */
    private fun appShortcut(shortcut: SwipeAction.AppShortcut): Boolean {
        Log.i(TAG, "SWIPE_ACTION ${shortcut.id}")
        // A swipe racing the service's end finds the thread shut; that must not throw here.
        runCatching {
            shortcutThread.execute {
                if (closed) return@execute
                val found = ShortcutCatalog.find(service, shortcut.packageName, shortcut.shortcutId)
                if (found == null) {
                    lastFailure = "${shortcut.id}: shortcut not found"
                    Log.w(TAG, lastFailure.orEmpty())
                    return@execute
                }
                // A cold lookup can take seconds, so the practice gate is read after it.
                if (closed || PracticeSession.blocks("shortcut", shortcut.id)) return@execute
                if (ShortcutCatalog.launch(service, found)) {
                    Log.i(TAG, "ACTION_PERFORMED ${shortcut.id}")
                    return@execute
                }
                val refreshed = ShortcutCatalog.find(
                    service,
                    shortcut.packageName,
                    shortcut.shortcutId,
                    forceRefresh = true,
                )
                if (refreshed != null &&
                    !closed &&
                    !PracticeSession.blocks("shortcut", shortcut.id) &&
                    ShortcutCatalog.launch(service, refreshed)
                ) {
                    Log.i(TAG, "ACTION_PERFORMED ${shortcut.id}")
                } else {
                    lastFailure = "${shortcut.id}: ${ShortcutCatalog.lastFailure ?: "shortcut not found"}"
                }
            }
        }.onFailure { Log.w(TAG, "${shortcut.id}: dropped, the service is stopping") }
        return true
    }

    /**
     * Reads the recent apps on [shortcutThread], since the usage query is slow. With no usage
     * access, or no other app, it opens Recents instead. Returns true once the work is queued.
     */
    private fun previousApp(): Boolean {
        Log.i(TAG, "SWIPE_ACTION ${SwipeAction.PreviousApp.id}")
        runCatching {
            shortcutThread.execute {
                if (closed) return@execute
                val recent = switcher.recentApps(maxApps = 2)
                val previous = RecentApps.previous(recent.packages, recent.currentFirst)
                // Both exits below run something real, so the practice gate is read once for both.
                if (closed || PracticeSession.blocks("previous", SwipeAction.PreviousApp.id)) return@execute
                if (previous == null) {
                    if (!hasUsageAccess(service)) {
                        lastFailure = "previous app: needs Usage access"
                        Log.w(TAG, "PREVIOUS_APP missing usage access, opening Recents")
                        mainHandler.post {
                            runCatching {
                                Toast.makeText(service, R.string.toast_previous_app_needs_usage, Toast.LENGTH_LONG)
                                    .show()
                            }
                        }
                    } else {
                        Log.i(TAG, "PREVIOUS_APP none, opening Recents")
                    }
                    global("Recents", AccessibilityService.GLOBAL_ACTION_RECENTS)
                    return@execute
                }
                Log.i(TAG, "PREVIOUS_APP $previous")
                if (!switcher.launch(previous)) lastFailure = "previous app: ${AppSwitcher.lastFailure}"
            }
        }.onFailure { Log.w(TAG, "previous app: dropped, the service is stopping") }
        return true
    }

    /** The service is going away: the thread ends once the lookup in flight, if any, returns. */
    fun close() {
        closed = true
        shortcutThread.shutdown()
    }

    private fun global(name: String, globalAction: Int): Boolean {

        // performGlobalAction throws instead of returning false once the service has been
        // unbound; uncaught that kills the process and flags the service "malfunctioning".
        val performed = runCatching { service.performGlobalAction(globalAction) }
            .getOrElse { throwable ->
                lastFailure = "$name: performGlobalAction threw ${throwable.javaClass.name}"
                Log.w(TAG, "performGlobalAction($name) threw", throwable)
                return false
            }
        if (performed) {
            Log.i(TAG, "ACTION_PERFORMED $name")
        } else {
            // No retry: a repeated global action can double-navigate.
            lastFailure = "$name: performGlobalAction returned false"
            Log.w(TAG, "performGlobalAction($name) returned false")
        }
        return performed
    }

    // A missing default assistant is invisible from a gesture, so it is said on screen too.
    fun circleToSearch(): Boolean {
        val problem = CircleToSearchLauncher.launch(service, assistantTag)
        if (problem == null) {
            Log.i(TAG, "ACTION_PERFORMED ${GestureAction.CircleToSearch.id}")
            return true
        }
        lastCircleToSearchFailure = problem
        Log.w(TAG, "CIRCLE_TO_SEARCH_FAILED $problem")
        runCatching {
            Toast.makeText(service, R.string.toast_circle_to_search_failed, Toast.LENGTH_LONG)
                .show()
        }
        return false
    }

    companion object {
        private const val TAG = "NavGesture"

        @Volatile
        var lastCircleToSearchFailure: String? = null
            private set

        @Volatile
        var lastFailure: String? = null
            private set
    }
}
