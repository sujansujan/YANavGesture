// Copyright (C) 2026  Vijayyaso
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
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.vijayyaso.navgesture.R
import com.vijayyaso.navgesture.service.ActivityCatalog
import com.vijayyaso.navgesture.service.ActivityEntry
import com.vijayyaso.navgesture.service.AppSwitcher
import com.vijayyaso.navgesture.service.ShortcutCatalog
import com.vijayyaso.navgesture.service.ShortcutEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/** Result of resolving a single package's display name without scanning all installed apps. */
internal sealed interface AppLabelState {
    data object Loading : AppLabelState
    data object Missing : AppLabelState
    data class Found(val label: String) : AppLabelState
}

/**
 * Shared in-memory cache of installed app metadata and lazily decoded icons.
 *
 * Keeps the sorted launchable app list in memory without rasterizing every app's icon upfront,
 * decodes icons on demand only for visible rows, and resolves single-package labels in O(1)
 * instead of scanning every app on the device.
 */
internal object AppCatalog {

    private const val MISSING_SENTINEL = "\u0000"
    private const val LIST_TTL_NANOS = 60L * 1_000_000_000L

    private val iconCache = LruCache<String, ImageBitmap>(192)
    private val labelCache = ConcurrentHashMap<String, String>()

    @Volatile
    private var cachedApps: List<LaunchableApp>? = null

    @Volatile
    private var cachedAtNanos: Long = 0L

    fun invalidate(packageName: String? = null) {
        cachedApps = null
        cachedAtNanos = 0L
        if (packageName == null) {
            labelCache.clear()
            iconCache.evictAll()
        } else {
            labelCache.remove(packageName)
            iconCache.remove(appIconKey(packageName))
        }
    }

    /** Returns the cached list synchronously if still fresh, avoiding any loading flicker. */
    fun peekLaunchableApps(): List<LaunchableApp>? {
        val list = cachedApps ?: return null
        return if (System.nanoTime() - cachedAtNanos < LIST_TTL_NANOS) list else null
    }

    /** Every app with a launcher entry, minus home screens and NavGesture itself. Labels only; icons load lazily. */
    fun launchableApps(context: Context): List<LaunchableApp> {
        peekLaunchableApps()?.let { return it }
        val appContext = context.applicationContext
        val manager = appContext.packageManager
        val home = AppSwitcher(appContext).homePackages()
        val loaded = manager.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),
            0,
        ).asSequence()
            .mapNotNull { it.activityInfo }
            .filterNot { it.packageName == appContext.packageName || it.packageName in home }
            // Deduplicate before resolving labels for apps with multiple launcher activities.
            .distinctBy { it.packageName }
            .map { info ->
                val label = manager.getApplicationLabel(info.applicationInfo).toString()
                labelCache[info.packageName] = label
                LaunchableApp(info.packageName, label, icon = null)
            }
            .sortedBy { it.label.lowercase() }
            .toList()
        cachedApps = loaded
        cachedAtNanos = System.nanoTime()
        return loaded
    }

    fun peekLabel(packageName: String): AppLabelState? {
        val value = labelCache[packageName] ?: return null
        return if (value == MISSING_SENTINEL) AppLabelState.Missing else AppLabelState.Found(value)
    }

    /** Resolves one package's launcher label directly (~0.2 ms) instead of scanning every app. */
    fun resolveLabel(context: Context, packageName: String): AppLabelState {
        peekLabel(packageName)?.let { return it }
        val pm = context.applicationContext.packageManager
        val launchable = runCatching { pm.getLaunchIntentForPackage(packageName) != null }.getOrDefault(false)
        if (!launchable) {
            labelCache[packageName] = MISSING_SENTINEL
            return AppLabelState.Missing
        }
        val label = runCatching {
            pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
        }.getOrNull()
        if (label == null) {
            labelCache[packageName] = MISSING_SENTINEL
            return AppLabelState.Missing
        }
        labelCache[packageName] = label
        return AppLabelState.Found(label)
    }

    fun peekAppIcon(packageName: String): ImageBitmap? = iconCache.get(appIconKey(packageName))

    fun loadAppIcon(context: Context, packageName: String, sizePx: Int): ImageBitmap? {
        val key = appIconKey(packageName)
        iconCache.get(key)?.let { return it }
        val bmp = runCatching {
            context.applicationContext.packageManager.getApplicationIcon(packageName).toIconBitmap(sizePx)
        }.getOrNull() ?: return null
        iconCache.put(key, bmp)
        return bmp
    }

    fun peekShortcutIcon(packageName: String, shortcutId: String): ImageBitmap? =
        iconCache.get(shortcutIconKey(packageName, shortcutId))

    fun loadShortcutIcon(context: Context, shortcut: ShortcutEntry, sizePx: Int): ImageBitmap? {
        if (shortcut.iconRes == 0) return null
        val key = shortcutIconKey(shortcut.packageName, shortcut.id)
        iconCache.get(key)?.let { return it }
        val bmp = runCatching {
            ShortcutCatalog.icon(context.applicationContext, shortcut)?.toIconBitmap(sizePx)
        }.getOrNull() ?: return null
        iconCache.put(key, bmp)
        return bmp
    }

    fun peekActivityIcon(packageName: String, className: String): ImageBitmap? =
        iconCache.get(activityIconKey(packageName, className))

    fun loadActivityIcon(context: Context, packageName: String, className: String, sizePx: Int): ImageBitmap? {
        val key = activityIconKey(packageName, className)
        iconCache.get(key)?.let { return it }
        val bmp = runCatching {
            ActivityCatalog.icon(context.applicationContext, packageName, className)?.toIconBitmap(sizePx)
        }.getOrNull() ?: return null
        iconCache.put(key, bmp)
        return bmp
    }

    private fun appIconKey(packageName: String) = "p:$packageName"
    private fun shortcutIconKey(packageName: String, shortcutId: String) = "s:$packageName/$shortcutId"
    private fun activityIconKey(packageName: String, className: String) = "a:$packageName/$className"
}

/** Resolves a single app's display label off the main thread without loading all installed apps. */
@Composable
internal fun rememberAppLabel(packageName: String): State<AppLabelState> {
    val context = LocalContext.current
    val initial = remember(packageName) { AppCatalog.peekLabel(packageName) ?: AppLabelState.Loading }
    return produceState(initialValue = initial, packageName) {
        if (value is AppLabelState.Loading) {
            value = withContext(Dispatchers.IO) { AppCatalog.resolveLabel(context, packageName) }
        }
    }
}

/**
 * The installed apps, loaded off the main thread from [AppCatalog]; null while loading.
 * A picker's long list is handed over only once its screen has arrived; cached lists appear at once.
 */
@Composable
internal fun rememberLaunchableApps(waitForScreen: Boolean = true): State<List<LaunchableApp>?> {
    val context = LocalContext.current
    val settled = LocalScreenSettled.current
    val initial = remember { AppCatalog.peekLaunchableApps() }
    return produceState<List<LaunchableApp>?>(initialValue = initial) {
        if (value != null) return@produceState
        val loaded = withContext(Dispatchers.IO) { AppCatalog.launchableApps(context) }
        if (waitForScreen) snapshotFlow { settled() }.first { it }
        value = loaded
    }
}

/**
 * A search box, then the All apps card: every installed app with a tick box. The search only
 * hides rows, never what is picked; [onToggle] gets the package that was tapped.
 */
@Composable
internal fun AppChecklist(apps: List<LaunchableApp>?, chosen: List<String>, onToggle: (String) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val chosenSet = remember(chosen) { chosen.toHashSet() }
    SearchField(query, stringResource(R.string.corner_search_apps), TestTags.APP_SEARCH) { query = it }
    SettingsGroup(title = stringResource(R.string.section_all_apps)) {
        if (apps == null) {
            FootNote(stringResource(R.string.switcher_loading))
            return@SettingsGroup
        }
        val shown = remember(apps, query) { filterApps(apps, query) }
        if (shown.isEmpty() && query.isNotBlank()) FootNote(stringResource(R.string.apps_no_match))
        shown.forEach { app ->
            key(app.packageName) {
                ListItem(
                    leadingContent = { LazyAppIcon(app.packageName, app.icon) },
                    headlineContent = { Text(app.label) },
                    trailingContent = {
                        Checkbox(
                            checked = app.packageName in chosenSet,
                            onCheckedChange = null,
                            modifier = Modifier.padding(end = 8.dp),
                        )
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable { onToggle(app.packageName) },
                )
            }
        }
    }
}

/** Lazy-rendered version of [AppChecklist] for [androidx.compose.foundation.lazy.LazyColumn] screens. */
internal fun LazyListScope.lazyAppChecklist(
    apps: List<LaunchableApp>?,
    shown: List<LaunchableApp>,
    query: String,
    chosenSet: Set<String>,
    onQueryChange: (String) -> Unit,
    onToggle: (String) -> Unit,
) {
    item(key = "app_search_field") {
        SearchField(query, stringResource(R.string.corner_search_apps), TestTags.APP_SEARCH, onQueryChange)
    }
    item(key = "all_apps_header") {
        SectionHeader(stringResource(R.string.section_all_apps))
    }
    if (apps == null) {
        item(key = "all_apps_loading") {
            LazyCardSlot(first = true, last = true) {
                FootNote(stringResource(R.string.switcher_loading))
            }
        }
    } else if (shown.isEmpty()) {
        if (query.isNotBlank()) {
            item(key = "all_apps_empty") {
                LazyCardSlot(first = true, last = true) {
                    FootNote(stringResource(R.string.apps_no_match))
                }
            }
        }
    } else {
        itemsIndexed(shown, key = { _, app -> "all_app_${app.packageName}" }) { index, app ->
            LazyCardSlot(first = index == 0, last = index == shown.lastIndex) {
                ListItem(
                    leadingContent = { LazyAppIcon(app.packageName, app.icon) },
                    headlineContent = { Text(app.label) },
                    trailingContent = {
                        Checkbox(
                            checked = app.packageName in chosenSet,
                            onCheckedChange = null,
                            modifier = Modifier.padding(end = 8.dp),
                        )
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable { onToggle(app.packageName) },
                )
            }
        }
    }
}

/** The pickers' search rule: the label or package name holds the trimmed query, in any case. */
internal fun appMatches(label: String, packageName: String, query: String): Boolean {
    val needle = query.trim()
    return needle.isEmpty() ||
        label.contains(needle, ignoreCase = true) ||
        packageName.contains(needle, ignoreCase = true)
}

/** The apps a search shows, in their list order. */
internal fun filterApps(apps: List<LaunchableApp>, query: String): List<LaunchableApp> =
    apps.filter { appMatches(it.label, it.packageName, query) }

internal data class LaunchableApp(
    val packageName: String,
    val label: String,
    val icon: ImageBitmap? = null,
)

/** A 40 dp icon slot, blank when the package manager gave nothing usable. */
@Composable
internal fun AppIconImage(icon: ImageBitmap?) {
    if (icon == null) {
        Spacer(Modifier.size(40.dp))
        return
    }
    Image(bitmap = icon, contentDescription = null, modifier = Modifier.size(40.dp))
}

/** Decodes an app's icon lazily on [Dispatchers.IO] only when its row enters composition. */
@Composable
internal fun LazyAppIcon(packageName: String, preloaded: ImageBitmap? = null) {
    val context = LocalContext.current
    val sizePx = with(LocalDensity.current) { 40.dp.roundToPx().coerceAtLeast(1) }
    val cached = remember(packageName, preloaded) { preloaded ?: AppCatalog.peekAppIcon(packageName) }
    val bitmap by produceState(initialValue = cached, packageName, sizePx) {
        if (value == null) {
            value = withContext(Dispatchers.IO) { AppCatalog.loadAppIcon(context, packageName, sizePx) }
        }
    }
    AppIconImage(bitmap)
}

/** Decodes a shortcut's icon lazily only when its expanded row is composed, falling back to the app icon. */
@Composable
internal fun LazyShortcutIcon(shortcut: ShortcutEntry) {
    if (shortcut.iconRes == 0) {
        LazyAppIcon(shortcut.packageName)
        return
    }
    val context = LocalContext.current
    val sizePx = with(LocalDensity.current) { 40.dp.roundToPx().coerceAtLeast(1) }
    val initial = remember(shortcut.packageName, shortcut.id) {
        AppCatalog.peekShortcutIcon(shortcut.packageName, shortcut.id)
            ?: AppCatalog.peekAppIcon(shortcut.packageName)
    }
    val bitmap by produceState(initialValue = initial, shortcut.packageName, shortcut.id, sizePx) {
        val loaded = withContext(Dispatchers.IO) {
            AppCatalog.loadShortcutIcon(context, shortcut, sizePx)
                ?: AppCatalog.loadAppIcon(context, shortcut.packageName, sizePx)
        }
        if (loaded != null) value = loaded
    }
    AppIconImage(bitmap)
}

/** Reuses the owning app's icon directly when an activity defines no icon of its own. */
@Composable
internal fun LazyActivityIcon(entry: ActivityEntry) {
    if (!entry.hasOwnIcon) {
        LazyAppIcon(entry.packageName)
        return
    }
    val context = LocalContext.current
    val sizePx = with(LocalDensity.current) { 40.dp.roundToPx().coerceAtLeast(1) }
    val initial = remember(entry.packageName, entry.className) {
        AppCatalog.peekActivityIcon(entry.packageName, entry.className)
            ?: AppCatalog.peekAppIcon(entry.packageName)
    }
    val bitmap by produceState(initialValue = initial, entry.packageName, entry.className, sizePx) {
        val loaded = withContext(Dispatchers.IO) {
            AppCatalog.loadActivityIcon(context, entry.packageName, entry.className, sizePx)
                ?: AppCatalog.loadAppIcon(context, entry.packageName, sizePx)
        }
        if (loaded != null) value = loaded
    }
    AppIconImage(bitmap)
}

/** Draws an app icon into a square bitmap; adaptive icons draw fine this way. */
internal fun Drawable.toIconBitmap(sizePx: Int): ImageBitmap {
    val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    setBounds(0, 0, sizePx, sizePx)
    draw(Canvas(bitmap))
    return bitmap.asImageBitmap()
}
