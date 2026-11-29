// Copyright (C) 2026  Sujan (YANavGesture) - 2026-11-29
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

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.util.Log
import androidx.core.net.toUri

/** Tasker availability and access state for the picker and runner. */
internal enum class TaskerStatus {
    NOT_INSTALLED,
    NO_PERMISSION,
    DISABLED,
    EXTERNAL_ACCESS_BLOCKED,
    OK,
}

/** One named task reported by Tasker's content provider. */
internal data class TaskerTaskEntry(val name: String, val project: String?)

/**
 * Lists and triggers Tasker tasks via Tasker's official external-access ContentProvider and
 * `ACTION_TASK` broadcast protocol.
 *
 * Requires:
 * - `<uses-permission android:name="net.dinglisch.android.tasker.PERMISSION_RUN_TASKS" />`
 *   (granted at runtime on Android 6+)
 * - `<queries>` entries for Tasker's package names on Android 11+
 * - "Allow External Access" enabled in Tasker › Preferences › Misc
 */
internal object TaskerBridge {

    private const val TAG = "NavGesture"

    const val PERMISSION_RUN_TASKS = "net.dinglisch.android.tasker.PERMISSION_RUN_TASKS"
    const val ACTION_TASK = "net.dinglisch.android.tasker.ACTION_TASK"
    const val EXTRA_TASK_NAME = "task_name"
    const val EXTRA_VERSION_NUMBER = "version_number"
    const val TASKER_INTENT_VERSION = "1.1"

    private const val PREFS_URI = "content://net.dinglisch.android.tasker/prefs"
    private const val TASKS_URI = "content://net.dinglisch.android.tasker/tasks"

    /** Play Store (`taskerm`), direct-purchase (`tasker`), and legacy (`taskercupcake`) builds. */
    val PACKAGES: List<String> = listOf(
        "net.dinglisch.android.taskerm",
        "net.dinglisch.android.tasker",
        "net.dinglisch.android.taskercupcake",
    )

    fun installedPackage(context: Context): String? {
        val pm = context.packageManager
        return PACKAGES.firstOrNull { pkg ->
            runCatching { pm.getPackageInfo(pkg, 0) }.isSuccess
        }
    }

    fun hasPermission(context: Context): Boolean =
        context.checkSelfPermission(PERMISSION_RUN_TASKS) == PackageManager.PERMISSION_GRANTED

    fun launchTaskerIntent(context: Context): Intent? {
        val pkg = installedPackage(context) ?: return null
        return context.packageManager.getLaunchIntentForPackage(pkg)
    }

    /** Queries Tasker's status; call off the main thread. */
    fun status(context: Context): TaskerStatus {
        if (installedPackage(context) == null) return TaskerStatus.NOT_INSTALLED
        if (!hasPermission(context)) return TaskerStatus.NO_PERMISSION
        return runCatching {
            context.contentResolver.query(PREFS_URI.toUri(), null, null, null, null)?.use { cursor ->
                if (!cursor.moveToFirst()) return@runCatching TaskerStatus.EXTERNAL_ACCESS_BLOCKED
                val enabled = cursor.booleanFlag("enabled")
                val extAccess = cursor.booleanFlag("ext_access")
                when {
                    enabled == false -> TaskerStatus.DISABLED
                    extAccess == false -> TaskerStatus.EXTERNAL_ACCESS_BLOCKED
                    else -> TaskerStatus.OK
                }
            } ?: TaskerStatus.EXTERNAL_ACCESS_BLOCKED
        }.getOrElse { error ->
            Log.w(TAG, "Tasker prefs query failed: ${error.javaClass.simpleName}: ${error.message}")
            TaskerStatus.EXTERNAL_ACCESS_BLOCKED
        }
    }

    /** Lists all named Tasker tasks; call off the main thread. */
    fun listTasks(context: Context): List<TaskerTaskEntry> {
        if (installedPackage(context) == null) return emptyList()
        return runCatching {
            context.contentResolver.query(TASKS_URI.toUri(), null, null, null, null)?.use { cursor ->
                val nameCol = cursor.getColumnIndex("name")
                if (nameCol < 0) return@use emptyList()
                val projCol = cursor.getColumnIndex("project_name")
                val seen = LinkedHashMap<String, TaskerTaskEntry>()
                while (cursor.moveToNext()) {
                    val name = cursor.getString(nameCol)?.trim().orEmpty()
                    if (name.isEmpty() || name in seen) continue
                    val project = if (projCol >= 0) cursor.getString(projCol)?.trim()?.takeIf { it.isNotEmpty() } else null
                    seen[name] = TaskerTaskEntry(name = name, project = project)
                }
                seen.values.sortedWith(
                    compareBy<TaskerTaskEntry>({ it.project?.lowercase().orEmpty() }, { it.name.lowercase() }),
                )
            }.orEmpty()
        }.getOrElse { error ->
            Log.w(TAG, "Tasker tasks query failed: ${error.javaClass.simpleName}: ${error.message}")
            emptyList()
        }
    }

    /** Builds the explicit Tasker broadcast intent for [taskName]. */
    internal fun buildTaskIntent(
        taskName: String,
        taskerPackage: String?,
        uniqueId: String = System.nanoTime().toString(),
    ): Intent = Intent(ACTION_TASK).apply {
        if (taskerPackage != null) setPackage(taskerPackage)
        data = "id:$uniqueId".toUri()
        putExtra(EXTRA_VERSION_NUMBER, TASKER_INTENT_VERSION)
        putExtra(EXTRA_TASK_NAME, taskName)
    }

    /**
     * Broadcasts a request to run [taskName] in Tasker. Returns `null` on success, or an error
     * description when Tasker is unavailable, unpermitted, or blocks external access.
     */
    fun runTask(context: Context, taskName: String): String? {
        val pkg = installedPackage(context) ?: return "Tasker is not installed"
        if (!hasPermission(context)) return "missing Tasker run-tasks permission"
        when (status(context)) {
            TaskerStatus.NOT_INSTALLED -> return "Tasker is not installed"
            TaskerStatus.NO_PERMISSION -> return "missing Tasker run-tasks permission"
            TaskerStatus.DISABLED -> return "Tasker is disabled"
            TaskerStatus.EXTERNAL_ACCESS_BLOCKED -> return "Tasker external access is off"
            TaskerStatus.OK -> Unit
        }
        return runCatching {
            context.sendBroadcast(buildTaskIntent(taskName, pkg))
            null
        }.getOrElse { error ->
            "broadcast failed: ${error.javaClass.simpleName}: ${error.message}"
        }
    }

    private fun Cursor.booleanFlag(column: String): Boolean? {
        val index = getColumnIndex(column)
        if (index < 0 || isNull(index)) return null
        val text = getString(index)?.trim() ?: return null
        return when {
            text.equals("true", ignoreCase = true) || text == "1" -> true
            text.equals("false", ignoreCase = true) || text == "0" -> false
            else -> null
        }
    }
}
