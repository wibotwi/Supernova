package com.supernova.launcher.ui.settings

import android.content.Context
import com.supernova.launcher.R
import com.supernova.launcher.data.AutoAdd
import com.supernova.launcher.data.DrawerNewApps
import com.supernova.launcher.data.FolderPaths
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.data.Pref
import com.supernova.launcher.ui.LauncherViewModel

// Independent "Put new apps in a folder" rows for Home screen / Dock and for
// the App drawer. Each defaults to an auto-created "New Apps" folder, lets
// the user pick any existing folder, and falls back to "New Apps" if a chosen
// folder is later dissolved or removed.
internal class NewAppsFolderRows(
    private val context: Context,
    private val viewModel: LauncherViewModel,
    private val actions: SettingsCatalogue.Actions
) {
    private val defaultName get() = context.getString(R.string.new_apps_folder_default)
    private val unnamed get() = context.getString(R.string.folder)

    fun homeRows(): List<SettingItem> = listOf(
        SettingItem.Toggle(
            R.string.new_apps_to_folder,
            get = { it.newAppsToFolder },
            set = { viewModel.set(Pref.newAppsToFolder, it) }
        ),
        SettingItem.Row(
            R.string.new_apps_folder,
            subtitle = ::homeSubtitle,
            onClick = ::pickHome
        ).hiddenWhen { prefs ->
            SettingItem.HiddenBy(R.string.new_apps_to_folder, SettingItem.HiddenBy.Needs.ON)
                .takeIf { !prefs.newAppsToFolder }
        }.nested()
    )

    fun drawerRows(): List<SettingItem> = listOf(
        SettingItem.Toggle(
            R.string.drawer_new_apps_to_folder,
            get = { it.drawerNewAppsToFolder },
            set = { viewModel.set(Pref.drawerNewAppsToFolder, it) }
        ),
        SettingItem.Row(
            R.string.drawer_new_apps_folder,
            subtitle = ::drawerSubtitle,
            onClick = ::pickDrawer
        ).hiddenWhen { prefs ->
            SettingItem.HiddenBy(R.string.drawer_new_apps_to_folder, SettingItem.HiddenBy.Needs.ON)
                .takeIf { !prefs.drawerNewAppsToFolder }
        }.nested()
    )

    private fun homeSubtitle(prefs: LauncherPrefs): CharSequence? {
        val state = viewModel.state.value
        if (!state.loaded) return null
        val items = state.model.items
        val chosen = prefs.newAppsFolder
        return chosen.takeIf { it.isNotEmpty() }?.let { FolderPaths.of(items, it, unnamed) }
            ?: FolderPaths.of(items, AutoAdd.AUTO_HOME_FOLDER_ID, defaultName)
            ?: defaultName
    }

    private fun pickHome() {
        val state = viewModel.state.value
        val items = state.model.items
        val autoLabel = FolderPaths.of(items, AutoAdd.AUTO_HOME_FOLDER_ID, defaultName) ?: defaultName
        val others = FolderPaths.all(items, unnamed).filterNot { it.id == AutoAdd.AUTO_HOME_FOLDER_ID }
        val ids = listOf("") + others.map { it.id }
        val selected = ids.indexOf(state.prefs.newAppsFolder).coerceAtLeast(0)
        actions.pickChoice(
            Choice(
                R.string.new_apps_folder,
                labels = listOf(autoLabel) + others.map { it.path },
                selected = selected,
                onPick = { viewModel.set(Pref.newAppsFolder, ids[it]) }
            )
        )
    }

    private fun drawerSubtitle(prefs: LauncherPrefs): CharSequence {
        val folders = viewModel.drawerFolderGroups()
        return DrawerNewApps.resolveFolder(folders, prefs.drawerNewAppsFolder)?.name ?: defaultName
    }

    private fun pickDrawer() {
        val folders = viewModel.drawerFolderGroups()
        val autoLabel = folders.firstOrNull { it.id == DrawerNewApps.AUTO_DRAWER_FOLDER_ID }?.name ?: defaultName
        val others = folders.filterNot { it.id == DrawerNewApps.AUTO_DRAWER_FOLDER_ID }
        val ids = listOf("") + others.map { it.id }
        val selected = ids.indexOf(viewModel.state.value.prefs.drawerNewAppsFolder).coerceAtLeast(0)
        actions.pickChoice(
            Choice(
                R.string.drawer_new_apps_folder,
                labels = listOf(autoLabel) + others.map { it.name },
                selected = selected,
                onPick = { viewModel.set(Pref.drawerNewAppsFolder, ids[it]) }
            )
        )
    }
}
