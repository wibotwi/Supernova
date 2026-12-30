package com.supernova.launcher.data

// Where new installs land on Home/Dock: either into a folder (a user-picked
// Home/Dock folder, falling back to an auto-created "New Apps" folder when
// unset or dissolved), or loose on the first free cell when "Add new apps to
// Home screen" is on.
object AutoAdd {

    const val AUTO_HOME_FOLDER_ID = "auto_new_apps"
    const val DEFAULT_FOLDER_NAME = "New Apps"

    private val singleItemFolderIds = ThreadLocal<String?>()

    internal fun <T> keepingSingleFolder(folderId: String?, block: () -> T): T {
        val previous = singleItemFolderIds.get()
        singleItemFolderIds.set(folderId?.takeIf { it.isNotEmpty() })
        return try {
            block()
        } finally {
            singleItemFolderIds.set(previous)
        }
    }

    internal fun keepsSingleFolder(folderId: String): Boolean =
        folderId == AUTO_HOME_FOLDER_ID || folderId == singleItemFolderIds.get()

    data class Install(val app: LaunchableApp, val itemId: String, val known: Boolean = false)

    fun added(
        current: LauncherModel,
        install: Install,
        prefs: LauncherPrefs,
        defaultFolderName: String = DEFAULT_FOLDER_NAME
    ): LauncherModel = when {
        prefs.newAppsToFolder ->
            if (install.known) {
                current
            } else {
                intoConfiguredFolder(current, install.app, install.itemId, prefs, defaultFolderName)
            }
        prefs.autoAddApps -> place(current, install.app, install.itemId, prefs.gridCols, prefs.gridRows)
        else -> current
    }

    fun intoConfiguredFolder(
        current: LauncherModel,
        app: LaunchableApp,
        itemId: String,
        prefs: LauncherPrefs,
        defaultFolderName: String = DEFAULT_FOLDER_NAME
    ): LauncherModel {
        if (isPlaced(current, app)) return current
        val chosen = prefs.newAppsFolder
        val targetId = when {
            chosen.isNotEmpty() && FolderPaths.isShown(current.items, chosen) -> chosen
            FolderPaths.isShown(current.items, AUTO_HOME_FOLDER_ID) -> AUTO_HOME_FOLDER_ID
            else -> null
        }
        return if (targetId != null) {
            intoFolder(current, app, itemId, targetId)
        } else {
            createAutoFolderWith(current, app, itemId, defaultFolderName, prefs)
        }
    }

    fun intoFolder(current: LauncherModel, app: LaunchableApp, itemId: String, folderId: String): LauncherModel {
        if (isPlaced(current, app) || !FolderPaths.isShown(current.items, folderId)) return current
        val nextRank = (NestedFolders.members(current.items, folderId).maxOfOrNull { it.rank } ?: -1) + 1
        val item = LauncherItem(
            id = itemId,
            itemType = ItemType.APP,
            container = ContainerType.FOLDER,
            folderId = folderId,
            rank = nextRank,
            label = app.label,
            packageName = app.packageName,
            className = app.className,
            userSerial = app.userSerial
        )
        return current.copy(items = current.items + item)
    }

    fun place(current: LauncherModel, app: LaunchableApp, itemId: String, cols: Int, rows: Int): LauncherModel {
        val spot = if (isPlaced(current, app)) null else spotFor(current, cols, rows)
        return if (spot == null) {
            current
        } else {
            val (page, cell) = spot
            val item = LauncherItem(
                id = itemId,
                itemType = ItemType.APP,
                container = ContainerType.WORKSPACE,
                page = page,
                cellX = cell.first,
                cellY = cell.second,
                label = app.label,
                packageName = app.packageName,
                className = app.className,
                userSerial = app.userSerial
            )
            current.copy(items = current.items + item, pageCount = maxOf(current.pageCount, page + 1))
        }
    }

    private fun createAutoFolderWith(
        current: LauncherModel,
        app: LaunchableApp,
        itemId: String,
        folderName: String,
        prefs: LauncherPrefs
    ): LauncherModel {
        val spot = spotFor(current, prefs.gridCols, prefs.gridRows) ?: return current
        val (page, cell) = spot
        val folder = LauncherItem(
            id = AUTO_HOME_FOLDER_ID,
            itemType = ItemType.FOLDER,
            container = ContainerType.WORKSPACE,
            page = page,
            cellX = cell.first,
            cellY = cell.second,
            label = folderName
        )
        val item = LauncherItem(
            id = itemId,
            itemType = ItemType.APP,
            container = ContainerType.FOLDER,
            folderId = AUTO_HOME_FOLDER_ID,
            rank = 0,
            label = app.label,
            packageName = app.packageName,
            className = app.className,
            userSerial = app.userSerial
        )
        return current.copy(
            items = current.items + folder + item,
            pageCount = maxOf(current.pageCount, page + 1)
        )
    }

    private fun isPlaced(current: LauncherModel, app: LaunchableApp): Boolean =
        current.items.any {
            it.itemType == ItemType.APP && it.packageName == app.packageName && it.userSerial == app.userSerial
        }

    private fun spotFor(current: LauncherModel, cols: Int, rows: Int): Pair<Int, Pair<Int, Int>>? {
        // The pager shows a page for every item, whatever pageCount says.
        val shown = maxOf(
            1,
            current.pageCount,
            (current.items.filter { it.container == ContainerType.WORKSPACE }.maxOfOrNull { it.page } ?: -1) + 1
        )
        return (0 until shown).firstNotNullOfOrNull { page ->
            WorkspaceGeometry.findFreeCell(current, page, 1, 1, cols, rows)?.let { page to it }
        } ?: (shown to (0 to 0)).takeIf { shown < LauncherRepository.MAX_PAGES }
    }
}
