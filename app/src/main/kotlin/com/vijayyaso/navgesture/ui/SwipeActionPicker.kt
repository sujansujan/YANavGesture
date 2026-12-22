// Copyright (C) 2026  Henrique Almeida <me@h3nc4.com>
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


package com.vijayyaso.navgesture.ui

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.vijayyaso.navgesture.BuildConfig
import com.vijayyaso.navgesture.R
import com.vijayyaso.navgesture.service.NavGestureAccessibilityService
import com.vijayyaso.navgesture.gesture.AppListStyle
import com.vijayyaso.navgesture.gesture.SlotId
import com.vijayyaso.navgesture.gesture.SwipeAction
import com.vijayyaso.navgesture.service.ActivityCatalog
import com.vijayyaso.navgesture.service.ActivityEntry
import com.vijayyaso.navgesture.service.RuntimeAccess
import com.vijayyaso.navgesture.service.ShortcutCatalog
import com.vijayyaso.navgesture.service.ShortcutEntry
import com.vijayyaso.navgesture.service.TaskerBridge
import com.vijayyaso.navgesture.service.TaskerStatus
import com.vijayyaso.navgesture.service.TaskerTaskEntry
import com.vijayyaso.navgesture.ui.theme.IconTint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One radio row per list style. */
@Composable
internal fun AppListStyleChoice(selected: AppListStyle, onChange: (AppListStyle) -> Unit) {
    AppListStyle.entries.forEach { style ->
        val (title, body) = when (style) {
            AppListStyle.DRAG -> R.string.list_style_drag to R.string.list_style_drag_body
            AppListStyle.TAP -> R.string.list_style_tap to R.string.list_style_tap_body
            AppListStyle.BOTH -> R.string.list_style_both to R.string.list_style_both_body
        }
        ListItem(
            leadingContent = { RadioButton(selected = style == selected, onClick = null) },
            headlineContent = { Text(stringResource(title)) },
            supportingContent = { SupportingText(stringResource(body)) },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            modifier = Modifier
                .testTag(TestTags.listStyle(style))
                .selectable(selected = style == selected, role = Role.RadioButton) { onChange(style) },
        )
    }
}

/** A slot's row: shows its action and opens the picker page. */
@Composable
internal fun SwipeActionRow(
    title: String,
    action: SwipeAction,
    tag: String,
    onOpen: () -> Unit,
) {
    NavigationRow(
        title = title,
        supporting = shortcutLabel(action),
        tag = tag,
        onClick = onOpen,
    )
}

/** The name a shortcut is shown by; an app or app shortcut shows its own name once loaded. */
@Composable
internal fun shortcutLabel(shortcut: SwipeAction): String = when (shortcut) {
    SwipeAction.None -> stringResource(R.string.corner_none)
    SwipeAction.RecentsList -> stringResource(R.string.corner_recents_list)
    SwipeAction.FavouritesList -> stringResource(R.string.corner_favourites_list)
    SwipeAction.Notifications -> stringResource(R.string.corner_notifications)
    SwipeAction.QuickSettings -> stringResource(R.string.corner_quick_settings)
    SwipeAction.Screenshot -> stringResource(R.string.corner_screenshot)
    SwipeAction.LockScreen -> stringResource(R.string.corner_lock_screen)
    SwipeAction.PowerMenu -> stringResource(R.string.corner_power_menu)
    SwipeAction.SplitScreen -> stringResource(R.string.corner_split_screen)
    SwipeAction.Back -> stringResource(R.string.gesture_back_name)
    SwipeAction.Home -> stringResource(R.string.corner_home)
    SwipeAction.Recents -> stringResource(R.string.corner_recents)
    SwipeAction.PreviousApp -> stringResource(R.string.corner_previous_app)
    is SwipeAction.OpenApp -> {
        val labelState by rememberAppLabel(shortcut.packageName)
        when (val state = labelState) {
            AppLabelState.Loading -> stringResource(R.string.corner_open_named_app, shortcut.packageName)
            AppLabelState.Missing -> stringResource(R.string.corner_app_missing)
            is AppLabelState.Found -> stringResource(R.string.corner_open_named_app, state.label)
        }
    }
    is SwipeAction.AppShortcut -> appShortcutLabel(shortcut)
    is SwipeAction.AppActivity -> appActivityLabel(shortcut)
    is SwipeAction.TaskerTask -> stringResource(R.string.tasker_named_task, shortcut.taskName)
    SwipeAction.Torch -> stringResource(R.string.corner_torch)
    SwipeAction.Assist -> stringResource(R.string.corner_assist)
}

/** "App: Activity", read off the main thread; says so when the activity is gone. */
@Composable
private fun appActivityLabel(activity: SwipeAction.AppActivity): String {
    val context = LocalContext.current
    val names by produceState<List<String>?>(initialValue = null, activity.id) {
        value = withContext(Dispatchers.IO) {
            val described = ActivityCatalog.describe(context, activity.packageName, activity.className)
            if (described == null) emptyList() else listOf(described.first, described.second)
        }
    }
    val loaded = names ?: return stringResource(R.string.switcher_loading)
    if (loaded.isEmpty()) return stringResource(R.string.corner_app_activity_missing)
    return stringResource(R.string.corner_app_activity_named, loaded[0], loaded[1])
}

/** "App: Shortcut", read off the main thread; says so when the app no longer offers it. */
@Composable
private fun appShortcutLabel(shortcut: SwipeAction.AppShortcut): String {
    val context = LocalContext.current
    // Null while loading; an empty list when the app no longer offers the shortcut.
    val names by produceState<List<String>?>(initialValue = null, shortcut.id) {
        value = withContext(Dispatchers.IO) {
            val found = ShortcutCatalog.find(context, shortcut.packageName, shortcut.shortcutId)
            if (found == null) emptyList() else listOf(appLabel(context, shortcut.packageName), found.label)
        }
    }
    val loaded = names ?: return stringResource(R.string.switcher_loading)
    if (loaded.isEmpty()) return stringResource(R.string.corner_app_shortcut_missing)
    return stringResource(R.string.corner_app_shortcut_named, loaded[0], loaded[1])
}

private fun appLabel(context: Context, packageName: String): String =
    (AppCatalog.resolveLabel(context, packageName) as? AppLabelState.Found)?.label
        ?: runCatching {
            val manager = context.packageManager
            manager.getApplicationLabel(manager.getApplicationInfo(packageName, 0)).toString()
        }.getOrDefault(packageName)

/**
 * The picker page for one slot, a corner or a swipe: the fixed choices, then a search box over
 * the apps' own shortcuts and the apps themselves. Picking saves at once and goes back.
 */
@Composable
internal fun SwipeActionPickerScreen(slot: SlotId, model: AppModel, onDone: () -> Unit) {
    val context = LocalContext.current
    val current = model.configuration.actionFor(slot)
    val pick: (SwipeAction) -> Unit = remember(model, slot, onDone) {
        { picked ->
            model.update { it.withAction(slot, picked) }
            onDone()
        }
    }

    // The fixed choices keep the order of SwipeAction.fixed, split into three cards.
    val unsupported by NavGestureAccessibilityService.unsupported.collectAsState()
    val fixed = remember(unsupported, current) {
        SwipeAction.offered(unsupported, current).groupBy(::fixedSection)
    }

    var query by rememberSaveable { mutableStateOf("") }
    val trimmedQuery = query.trim()

    val apps by rememberLaunchableApps()

    // Bumped on each return to the app, so access given in Settings or from a computer shows.
    var shortcutReturns by remember { mutableIntStateOf(0) }
    val openingShortcuts = remember { booleanArrayOf(true) }
    LifecycleResumeEffect(Unit) {
        if (openingShortcuts[0]) openingShortcuts[0] = false else shortcutReturns++
        onPauseOrDispose { }
    }
    val shortcutPage by produceState<ShortcutPage?>(initialValue = null, apps, shortcutReturns) {
        val loaded = apps ?: return@produceState
        value = withContext(Dispatchers.IO) {
            val (access, byPackage) = ShortcutCatalog.forPackages(context, loaded.map { it.packageName })
            val entries = loaded.mapNotNull { app ->
                val shortcuts = byPackage[app.packageName] ?: return@mapNotNull null
                AppShortcuts(app, shortcuts)
            }
            ShortcutPage(access, entries)
        }
    }

    val chosenShortcutPkg = (current as? SwipeAction.AppShortcut)?.packageName
    var openShortcuts by remember(chosenShortcutPkg) { mutableStateOf(setOfNotNull(chosenShortcutPkg)) }
    var closedShortcutsInSearch by remember { mutableStateOf(emptySet<String>()) }

    val chosenActivityPkg = (current as? SwipeAction.AppActivity)?.packageName
    var openActivities by remember(chosenActivityPkg) { mutableStateOf(setOfNotNull(chosenActivityPkg)) }

    val filteredShortcutApps = remember(shortcutPage, trimmedQuery) {
        val loaded = shortcutPage ?: return@remember emptyList<AppShortcuts>()
        loaded.apps.mapNotNull { entry ->
            val appMatches = entry.app.label.contains(trimmedQuery, ignoreCase = true)
            val shown = if (trimmedQuery.isEmpty() || appMatches) {
                entry.shortcuts
            } else {
                entry.shortcuts.filter { it.label.contains(trimmedQuery, ignoreCase = true) }
            }
            if (shown.isEmpty()) null else AppShortcuts(entry.app, shown)
        }
    }
    val filteredActivityApps = remember(apps, trimmedQuery) {
        apps?.filter {
            trimmedQuery.isEmpty() ||
                it.label.contains(trimmedQuery, ignoreCase = true) ||
                it.packageName.contains(trimmedQuery, ignoreCase = true)
        }.orEmpty()
    }
    val filteredOpenApps = remember(apps, trimmedQuery) {
        apps?.filter {
            trimmedQuery.isEmpty() || it.label.contains(trimmedQuery, ignoreCase = true)
        }.orEmpty()
    }

    val hasShortcutHint = shortcutPage != null && !BuildConfig.IS_PLAY &&
        (shortcutPage!!.access == RuntimeAccess.NEEDS_GRANT || shortcutPage!!.access == RuntimeAccess.NEEDS_USAGE_ACCESS)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        item(key = "fixed_groups") {
            Column {
                FixedGroup(null, fixed[FixedSection.NOTHING].orEmpty(), current, pick)
                FixedGroup(stringResource(R.string.corner_section_app_lists), fixed[FixedSection.LISTS].orEmpty(), current, pick)
                FixedGroup(stringResource(R.string.corner_section_phone_actions), fixed[FixedSection.ACTIONS].orEmpty(), current, pick)
                // Previous app reads the recent apps, so it says what it needs while access is missing.
                AnimatedVisibility(visible = !model.usageAccess, enter = BlockEnter, exit = BlockExit) {
                    SettingsGroup(title = stringResource(R.string.corner_previous_app)) {
                        InfoRow(
                            title = stringResource(R.string.label_usage_access),
                            supporting = stringResource(R.string.feature_needs_usage_access),
                            supportingTag = TestTags.USAGE_ACCESS,
                            trailing = {
                                FilledTonalButton(onClick = { openUsageAccess(context) }) {
                                    Text(stringResource(R.string.action_grant_usage_access))
                                }
                            },
                        )
                    }
                }
            }
        }
        item(key = "picker_search") {
            SearchField(query, stringResource(R.string.corner_search_apps)) { query = it }
        }
        item(key = "tasker_group") {
            TaskerGroup(trimmedQuery, current, pick)
        }

        // --- App shortcuts ---
        item(key = "shortcuts_header") {
            SectionHeader(stringResource(R.string.corner_section_app_shortcuts))
        }
        val loadedShortcuts = shortcutPage
        if (loadedShortcuts == null) {
            item(key = "shortcuts_loading") {
                LazyCardSlot(first = true, last = true) {
                    FootNote(stringResource(R.string.switcher_loading))
                }
            }
        } else {
            if (hasShortcutHint) {
                item(key = "shortcuts_hint") {
                    LazyCardSlot(first = true, last = filteredShortcutApps.isEmpty()) {
                        RuntimeShortcutsHint(loadedShortcuts.access, onGranted = { shortcutReturns++ })
                    }
                }
            }
            itemsIndexed(
                filteredShortcutApps,
                key = { _, entry -> "shortcut_app_${entry.app.packageName}" },
            ) { index, entry ->
                val name = entry.app.packageName
                val searching = trimmedQuery.isNotEmpty()
                val expanded = if (searching) name !in closedShortcutsInSearch else name in openShortcuts
                LazyCardSlot(
                    first = !hasShortcutHint && index == 0,
                    last = index == filteredShortcutApps.lastIndex,
                ) {
                    Column {
                        AppHeaderRow(entry.app, expanded, TestTags.cornerApp(name)) {
                            if (searching) {
                                closedShortcutsInSearch = if (name in closedShortcutsInSearch) {
                                    closedShortcutsInSearch - name
                                } else {
                                    closedShortcutsInSearch + name
                                }
                            } else {
                                openShortcuts = if (name in openShortcuts) openShortcuts - name else openShortcuts + name
                            }
                        }
                        AnimatedVisibility(visible = expanded, enter = BlockEnter, exit = BlockExit) {
                            Column {
                                entry.shortcuts.forEach { shortcut ->
                                    PickRow(
                                        title = shortcut.label,
                                        selected = current == SwipeAction.AppShortcut(shortcut.packageName, shortcut.id),
                                        modifier = Modifier
                                            .padding(start = 40.dp)
                                            .testTag(TestTags.cornerShortcut(shortcut.packageName, shortcut.id)),
                                        leading = { LazyShortcutIcon(shortcut) },
                                    ) { pick(SwipeAction.AppShortcut(shortcut.packageName, shortcut.id)) }
                                }
                            }
                        }
                    }
                }
            }
        }
        item(key = "shortcuts_footer") {
            SectionFooter(stringResource(R.string.corner_app_shortcuts_body))
        }

        // --- App activities ---
        item(key = "activities_header") {
            SectionHeader(stringResource(R.string.corner_section_app_activities))
        }
        if (apps == null) {
            item(key = "activities_loading") {
                LazyCardSlot(first = true, last = true) {
                    FootNote(stringResource(R.string.switcher_loading))
                }
            }
        } else if (filteredActivityApps.isEmpty()) {
            item(key = "activities_empty") {
                LazyCardSlot(first = true, last = true) {
                    FootNote(stringResource(R.string.apps_no_match))
                }
            }
        } else {
            itemsIndexed(
                filteredActivityApps,
                key = { _, app -> "activity_app_${app.packageName}" },
            ) { index, app ->
                val name = app.packageName
                val expanded = name in openActivities
                LazyCardSlot(first = index == 0, last = index == filteredActivityApps.lastIndex) {
                    Column {
                        AppHeaderRow(app, expanded, tag = "activity_app_$name") {
                            openActivities = if (name in openActivities) openActivities - name else openActivities + name
                        }
                        AnimatedVisibility(visible = expanded, enter = BlockEnter, exit = BlockExit) {
                            ExpandedAppActivities(app, current, pick)
                        }
                    }
                }
            }
        }
        item(key = "activities_footer") {
            SectionFooter(stringResource(R.string.corner_app_activities_body))
        }

        // --- Open app ---
        item(key = "open_app_header") {
            SectionHeader(stringResource(R.string.corner_open_app))
        }
        if (apps == null) {
            item(key = "open_app_loading") {
                LazyCardSlot(first = true, last = true) {
                    FootNote(stringResource(R.string.switcher_loading))
                }
            }
        } else {
            itemsIndexed(
                filteredOpenApps,
                key = { _, app -> "open_app_${app.packageName}" },
            ) { index, app ->
                LazyCardSlot(first = index == 0, last = index == filteredOpenApps.lastIndex) {
                    PickRow(
                        title = app.label,
                        selected = current == SwipeAction.OpenApp(app.packageName),
                        leading = { LazyAppIcon(app.packageName, app.icon) },
                    ) { pick(SwipeAction.OpenApp(app.packageName)) }
                }
            }
        }
    }
}

private enum class FixedSection { NOTHING, LISTS, ACTIONS }

private fun fixedSection(shortcut: SwipeAction): FixedSection = when (shortcut) {
    SwipeAction.None -> FixedSection.NOTHING
    SwipeAction.RecentsList, SwipeAction.FavouritesList -> FixedSection.LISTS
    else -> FixedSection.ACTIONS
}

@Composable
private fun FixedGroup(
    title: String?,
    choices: List<SwipeAction>,
    current: SwipeAction,
    pick: (SwipeAction) -> Unit,
) {
    if (choices.isEmpty()) return
    SettingsGroup(title = title) {
        choices.forEach { choice ->
            PickRow(
                title = shortcutLabel(choice),
                selected = choice == current,
                leading = { fixedIcon(choice)?.let { IconBadge(it) } },
            ) { pick(choice) }
        }
    }
}

internal fun fixedIcon(shortcut: SwipeAction): GroupIcon? = when (shortcut) {
    SwipeAction.None -> GroupIcon(Icons.Filled.Clear, IconTint.GREY)
    SwipeAction.RecentsList -> GroupIcon(Icons.AutoMirrored.Filled.List, IconTint.BLUE)
    SwipeAction.FavouritesList -> GroupIcon(Icons.Filled.Star, IconTint.ORANGE)
    SwipeAction.Notifications -> GroupIcon(Icons.Filled.Notifications, IconTint.RED)
    SwipeAction.QuickSettings -> GroupIcon(Icons.Filled.Settings, IconTint.GREY)
    SwipeAction.Screenshot -> GroupIcon(ScreenshotGlyph, IconTint.TEAL)
    SwipeAction.LockScreen -> GroupIcon(Icons.Filled.Lock, IconTint.GREY)
    SwipeAction.PowerMenu -> GroupIcon(PowerGlyph, IconTint.RED)
    SwipeAction.SplitScreen -> GroupIcon(SplitScreenGlyph, IconTint.PURPLE)
    SwipeAction.Back -> GroupIcon(Icons.AutoMirrored.Filled.ArrowBack, IconTint.BLUE)
    SwipeAction.Home -> GroupIcon(Icons.Filled.Home, IconTint.BLUE)
    SwipeAction.Recents -> GroupIcon(RecentsGlyph, IconTint.BLUE)
    SwipeAction.PreviousApp -> GroupIcon(Icons.Filled.Refresh, IconTint.BLUE)
    SwipeAction.Torch -> GroupIcon(TorchGlyph, IconTint.ORANGE)
    SwipeAction.Assist -> GroupIcon(Icons.Filled.Search, IconTint.PURPLE)
    is SwipeAction.TaskerTask -> GroupIcon(TaskerGlyph, IconTint.ORANGE)
    is SwipeAction.OpenApp, is SwipeAction.AppShortcut, is SwipeAction.AppActivity -> null
}

/** A row that picks: a check mark marks the current choice, and it reads as a radio button. */
@Composable
private fun PickRow(
    title: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    leading: @Composable () -> Unit,
    onClick: () -> Unit,
) {
    ListItem(
        leadingContent = leading,
        headlineContent = { Text(title) },
        supportingContent = supporting?.let { { SupportingText(it) } },
        trailingContent = if (selected) {
            { Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
        } else {
            null
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = modifier.selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
    )
}

/** Snapshot of Tasker status and tasks, loaded off the main thread. */
private class TaskerPage(val status: TaskerStatus, val tasks: List<TaskerTaskEntry>)

@Composable
private fun TaskerGroup(
    query: String,
    current: SwipeAction,
    pick: (SwipeAction) -> Unit,
) {
    val context = LocalContext.current
    var reload by remember { mutableIntStateOf(0) }
    val opening = remember { booleanArrayOf(true) }
    LifecycleResumeEffect(Unit) {
        if (opening[0]) opening[0] = false else reload++
        onPauseOrDispose { }
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { reload++ }

    val page by produceState<TaskerPage?>(initialValue = null, reload) {
        value = withContext(Dispatchers.IO) {
            val status = TaskerBridge.status(context)
            val tasks = if (status == TaskerStatus.OK) TaskerBridge.listTasks(context) else emptyList()
            TaskerPage(status, tasks)
        }
    }
    val loaded = page ?: return
    if (loaded.status == TaskerStatus.NOT_INSTALLED && current !is SwipeAction.TaskerTask) return

    SettingsGroup(
        title = stringResource(R.string.tasker_section),
        footer = stringResource(R.string.tasker_section_body),
    ) {
        when (loaded.status) {
            TaskerStatus.NOT_INSTALLED -> {
                if (current is SwipeAction.TaskerTask) {
                    PickRow(
                        title = current.taskName,
                        supporting = stringResource(R.string.tasker_not_installed),
                        selected = true,
                        leading = { IconBadge(GroupIcon(TaskerGlyph, IconTint.ORANGE)) },
                    ) { pick(current) }
                }
            }
            TaskerStatus.NO_PERMISSION -> {
                InfoRow(
                    title = stringResource(R.string.tasker_needs_permission_title),
                    supporting = stringResource(R.string.tasker_needs_permission_body),
                    trailing = {
                        FilledTonalButton(
                            onClick = { permissionLauncher.launch(TaskerBridge.PERMISSION_RUN_TASKS) },
                        ) {
                            Text(stringResource(R.string.action_allow))
                        }
                    },
                )
            }
            TaskerStatus.DISABLED -> {
                InfoRow(
                    title = stringResource(R.string.tasker_disabled_title),
                    supporting = stringResource(R.string.tasker_disabled_body),
                    trailing = {
                        FilledTonalButton(
                            onClick = { TaskerBridge.launchTaskerIntent(context)?.let(context::startFirst) },
                        ) {
                            Text(stringResource(R.string.tasker_open_app))
                        }
                    },
                )
            }
            TaskerStatus.EXTERNAL_ACCESS_BLOCKED -> {
                InfoRow(
                    title = stringResource(R.string.tasker_external_access_title),
                    supporting = stringResource(R.string.tasker_external_access_body),
                    trailing = {
                        FilledTonalButton(
                            onClick = { TaskerBridge.launchTaskerIntent(context)?.let(context::startFirst) },
                        ) {
                            Text(stringResource(R.string.tasker_open_app))
                        }
                    },
                )
            }
            TaskerStatus.OK -> {
                val shown = remember(loaded.tasks, query) {
                    loaded.tasks.filter { task ->
                        query.isEmpty() ||
                            task.name.contains(query, ignoreCase = true) ||
                            task.project?.contains(query, ignoreCase = true) == true
                    }
                }
                if (loaded.tasks.isEmpty()) {
                    FootNote(stringResource(R.string.tasker_empty))
                } else if (shown.isEmpty()) {
                    FootNote(stringResource(R.string.apps_no_match))
                } else {
                    shown.forEach { task ->
                        val action = SwipeAction.TaskerTask(task.name)
                        PickRow(
                            title = task.name,
                            supporting = task.project,
                            selected = current == action,
                            leading = { IconBadge(GroupIcon(TaskerGlyph, IconTint.ORANGE)) },
                        ) { pick(action) }
                    }
                }
            }
        }
    }
}

/** An app with its usable shortcuts; shortcut icons load lazily only when expanded. */
private class AppShortcuts(val app: LaunchableApp, val shortcuts: List<ShortcutEntry>)

/** Every app's shortcuts, and whether the run-time ones could be read (github build). */
private class ShortcutPage(val access: RuntimeAccess, val apps: List<AppShortcuts>)

/** Opens or closes an app's shortcut list; it picks nothing itself. */
@Composable
private fun AppHeaderRow(app: LaunchableApp, expanded: Boolean, tag: String, onToggle: () -> Unit) {
    val state = stringResource(if (expanded) R.string.corner_expanded else R.string.corner_collapsed)
    // One arrow that turns to point down. It points to the end side, so right-to-left turns it
    // the other way round.
    val down = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -90f else 90f
    val turn by animateFloatAsState(if (expanded) down else 0f, tween(EXPAND_MS, easing = EaseOutStrong))
    ListItem(
        leadingContent = { LazyAppIcon(app.packageName, app.icon) },
        headlineContent = { Text(app.label) },
        trailingContent = {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.outline,
                modifier = Modifier.rotate(turn),
            )
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier
            .testTag(tag)
            .clickable(role = Role.Button, onClick = onToggle)
            .semantics { stateDescription = state },
    )
}

@Composable
private fun ExpandedAppActivities(
    app: LaunchableApp,
    current: SwipeAction,
    pick: (SwipeAction) -> Unit,
) {
    val context = LocalContext.current
    val loaded by produceState<List<ActivityEntry>?>(
        initialValue = null,
        app.packageName,
    ) {
        value = withContext(Dispatchers.IO) {
            ActivityCatalog.forPackage(context, app.packageName)
        }
    }
    Column {
        val entries = loaded
        if (entries == null) {
            FootNote(stringResource(R.string.switcher_loading), Modifier.padding(start = 40.dp))
        } else if (entries.isEmpty()) {
            FootNote(stringResource(R.string.corner_app_activities_empty), Modifier.padding(start = 40.dp))
        } else {
            entries.forEach { entry ->
                val action = SwipeAction.AppActivity(entry.packageName, entry.className)
                PickRow(
                    title = entry.label,
                    supporting = entry.shortName.takeIf { it != entry.label },
                    selected = current == action,
                    modifier = Modifier.padding(start = 40.dp),
                    leading = { LazyActivityIcon(entry) },
                ) { pick(action) }
            }
        }
    }
}

// material-icons-core has no screenshot, power, split-screen or recents glyph, so these four are
// drawn here on the same 24-unit grid. Icon() tints them like any other glyph.

private val ScreenshotGlyph: ImageVector = ImageVector.Builder(
    name = "Screenshot",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
).apply {
    // Four corner brackets around the screen.
    path(fill = SolidColor(Color.Black)) {
        moveTo(3f, 3f); horizontalLineTo(10f); verticalLineTo(5f); horizontalLineTo(5f)
        verticalLineTo(10f); horizontalLineTo(3f); close()
        moveTo(21f, 3f); verticalLineTo(10f); horizontalLineTo(19f); verticalLineTo(5f)
        horizontalLineTo(14f); verticalLineTo(3f); close()
        moveTo(3f, 21f); verticalLineTo(14f); horizontalLineTo(5f); verticalLineTo(19f)
        horizontalLineTo(10f); verticalLineTo(21f); close()
        moveTo(21f, 21f); horizontalLineTo(14f); verticalLineTo(19f); horizontalLineTo(19f)
        verticalLineTo(14f); horizontalLineTo(21f); close()
    }
}.build()

private val PowerGlyph: ImageVector = ImageVector.Builder(
    name = "Power",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
).apply {
    // The stem, then a ring open at the top around it.
    path(stroke = SolidColor(Color.Black), strokeLineWidth = 2.2f, strokeLineCap = StrokeCap.Round) {
        moveTo(12f, 3.5f)
        verticalLineTo(11.5f)
        moveTo(7.05f, 7.55f)
        arcTo(7f, 7f, 0f, isMoreThanHalf = true, isPositiveArc = false, x1 = 16.95f, y1 = 7.55f)
    }
}.build()

private val SplitScreenGlyph: ImageVector = ImageVector.Builder(
    name = "SplitScreen",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
).apply {
    // Two windows, one above the other.
    path(fill = SolidColor(Color.Black)) {
        moveTo(5f, 3f); horizontalLineTo(19f); verticalLineTo(11f); horizontalLineTo(5f); close()
        moveTo(5f, 13f); horizontalLineTo(19f); verticalLineTo(21f); horizontalLineTo(5f); close()
    }
}.build()

private val TorchGlyph: ImageVector = ImageVector.Builder(
    name = "Torch",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
).apply {
    // A hand torch: a wide head over a narrow handle.
    path(fill = SolidColor(Color.Black)) {
        moveTo(6f, 2f); horizontalLineTo(18f); verticalLineTo(5f); horizontalLineTo(6f); close()
        moveTo(6f, 6.5f); horizontalLineTo(18f); lineTo(15f, 10.5f); verticalLineTo(22f)
        horizontalLineTo(9f); verticalLineTo(10.5f); close()
    }
}.build()

private val RecentsGlyph: ImageVector = ImageVector.Builder(
    name = "Recents",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
).apply {
    // Two cards, one behind the other, as the phone's Recents button draws them.
    path(fill = SolidColor(Color.Black)) {
        moveTo(8f, 7f); horizontalLineTo(20f); verticalLineTo(21f); horizontalLineTo(8f); close()
        moveTo(4f, 3f); horizontalLineTo(16f); verticalLineTo(5f); horizontalLineTo(6f)
        verticalLineTo(17f); horizontalLineTo(4f); close()
    }
}.build()

private val TaskerGlyph: ImageVector = ImageVector.Builder(
    name = "Tasker",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
).apply {
    // Lightning bolt, representing Tasker automation tasks.
    path(fill = SolidColor(Color.Black)) {
        moveTo(13f, 2f); lineTo(4f, 14f); horizontalLineTo(11f); lineTo(10f, 22f)
        lineTo(20f, 10f); horizontalLineTo(13f); close()
    }
}.build()
