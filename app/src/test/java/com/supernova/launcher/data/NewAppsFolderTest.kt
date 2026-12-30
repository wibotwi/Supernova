package com.supernova.launcher.data

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class NewAppsFolderTest {

    private fun folder(id: String, label: String, holder: String? = null) = LauncherItem(
        id = id,
        itemType = ItemType.FOLDER,
        container = if (holder == null) ContainerType.WORKSPACE else ContainerType.FOLDER,
        folderId = holder,
        page = 0,
        cellX = 0,
        cellY = 0,
        label = label
    )

    private fun app(id: String, folderId: String, rank: Int, pkg: String = "p.$id") = LauncherItem(
        id = id,
        itemType = ItemType.APP,
        container = ContainerType.FOLDER,
        folderId = folderId,
        rank = rank,
        label = id,
        packageName = pkg,
        className = "Main"
    )

    private val model = LauncherModel(
        pageCount = 1,
        items = listOf(
            folder("system", "System"),
            folder("try", "To Try", holder = "system"),
            app("a", "system", 0),
            app("b", "try", 0),
            app("c", "try", 1)
        )
    )

    private val newApp = LaunchableApp(packageName = "p.new", className = "Main", label = "New")
    private val secondApp = LaunchableApp(packageName = "p.second", className = "Main", label = "Second")
    private val toAuto = LauncherPrefs(autoAddApps = false, newAppsToFolder = true, newAppsFolder = "")
    private val toTry = LauncherPrefs(autoAddApps = false, newAppsToFolder = true, newAppsFolder = "try")

    private fun add(
        current: LauncherModel,
        prefs: LauncherPrefs,
        app: LaunchableApp = newApp,
        known: Boolean = false
    ) = AutoAdd.added(current, AutoAdd.Install(app, "id-${app.packageName}", known), prefs)

    private fun LauncherModel.added(pkg: String = newApp.packageName) = items.single { it.packageName == pkg }

    @Test
    fun toggleOffLeavesExistingAutoAddBehaviorUnchanged() {
        val looseOn = LauncherPrefs(autoAddApps = true, newAppsToFolder = false, newAppsFolder = "try")
        assertEquals(ContainerType.WORKSPACE, add(model, looseOn).added().container)

        val bothOff = LauncherPrefs(autoAddApps = false, newAppsToFolder = false, newAppsFolder = "try")
        assertSame(model, add(model, bothOff))
    }

    @Test
    fun autoCreatesNewAppsFolderAndReusesItForSubsequentInstalls() {
        val first = add(model, toAuto)
        val autoFolder = first.items.single { it.id == AutoAdd.AUTO_HOME_FOLDER_ID }
        assertEquals(ItemType.FOLDER, autoFolder.itemType)
        assertEquals(AutoAdd.DEFAULT_FOLDER_NAME, autoFolder.label)
        assertEquals(AutoAdd.AUTO_HOME_FOLDER_ID, first.added().folderId)
        assertEquals(0, first.added().rank)

        val second = add(first, toAuto, secondApp)
        assertEquals(1, second.items.count { it.id == AutoAdd.AUTO_HOME_FOLDER_ID })
        assertEquals(AutoAdd.AUTO_HOME_FOLDER_ID, second.added(secondApp.packageName).folderId)
        assertEquals(1, second.added(secondApp.packageName).rank)
    }

    @Test
    fun autoNewAppsFolderStaysWithOneItemAndDisappearsWhenEmpty() {
        val one = add(model, toAuto)
        val two = add(one, toAuto, secondApp)

        // Removing one of two keeps the auto New Apps folder intact with 1 app.
        val downToOne = ItemRemoval.removed(two, two.added(secondApp.packageName).id)
        assertTrue(FolderPaths.isShown(downToOne.items, AutoAdd.AUTO_HOME_FOLDER_ID))
        assertEquals(AutoAdd.AUTO_HOME_FOLDER_ID, downToOne.added().folderId)

        // Removing the last app removes the empty auto New Apps folder cleanly.
        val empty = ItemRemoval.removed(downToOne, downToOne.added().id)
        assertFalse(FolderPaths.isShown(empty.items, AutoAdd.AUTO_HOME_FOLDER_ID))

        // Next install recreates it automatically.
        val recreated = add(empty, toAuto, secondApp)
        assertTrue(FolderPaths.isShown(recreated.items, AutoAdd.AUTO_HOME_FOLDER_ID))
        assertEquals(AutoAdd.AUTO_HOME_FOLDER_ID, recreated.added(secondApp.packageName).folderId)
    }

    @Test
    fun chosenUserFolderStaysWithOneItemAndDissolvesWhenEmpty() {
        // Removing one of two from the chosen "try" folder keeps it intact while protected.
        val downToOne = AutoAdd.keepingSingleFolder("try") {
            ItemRemoval.removed(model, "c")
        }
        assertTrue(FolderPaths.isShown(downToOne.items, "try"))
        assertEquals("try", downToOne.items.single { it.id == "b" }.folderId)

        // Removing its last app dissolves it, and the next install falls back to auto New Apps.
        val empty = AutoAdd.keepingSingleFolder("try") {
            ItemRemoval.removed(downToOne, "b")
        }
        assertFalse(FolderPaths.isShown(empty.items, "try"))
        val after = add(empty, toTry)
        assertEquals(AutoAdd.AUTO_HOME_FOLDER_ID, after.added().folderId)
    }

    @Test
    fun placesIntoChosenUserFolderIncludingNestedFolder() {
        val after = add(model, toTry)
        assertEquals("try", after.added().folderId)
        assertEquals(2, after.added().rank)
    }

    @Test
    fun fallsBackToAutoNewAppsFolderWhenChosenFolderIsGoneOrOrphaned() {
        val removed = model.copy(items = model.items.filterNot { it.id == "try" || it.folderId == "try" })
        val afterRemoved = add(removed, toTry)
        assertTrue(FolderPaths.isShown(afterRemoved.items, AutoAdd.AUTO_HOME_FOLDER_ID))
        assertEquals(AutoAdd.AUTO_HOME_FOLDER_ID, afterRemoved.added().folderId)

        val orphaned = model.copy(items = model.items.filterNot { it.id == "system" })
        val afterOrphaned = add(orphaned, toTry)
        assertEquals(AutoAdd.AUTO_HOME_FOLDER_ID, afterOrphaned.added().folderId)
    }

    @Test
    fun alreadyPlacedKnownAndOtherProfileBehaveCleanly() {
        val placed = app("x", "system", 5, pkg = "p.new")
        listOf(
            placed,
            placed.copy(folderId = "try"),
            placed.copy(container = ContainerType.DOCK, folderId = null),
            placed.copy(container = ContainerType.WORKSPACE, folderId = null)
        ).forEach { item ->
            val before = model.copy(items = model.items + item)
            assertSame(before, add(before, toTry))
        }

        assertSame(model, add(model, toTry, known = true))
        assertSame(model, add(model, toAuto, known = true))

        val work = app("x", "system", 5, pkg = "p.new").copy(userSerial = 10L)
        val after = add(model.copy(items = model.items + work), toTry)
        assertEquals(listOf(10L, 0L), after.items.filter { it.packageName == "p.new" }.map { it.userSerial })
    }

    @Test
    fun renamingOrMovingFolderAndBackupRoundTripKeepChoice() {
        val moved = model.copy(
            items = model.items.map {
                if (it.id == "try") it.copy(label = "Later", container = ContainerType.DOCK, folderId = null) else it
            }
        )
        assertEquals("try", add(moved, toTry).added().folderId)
        assertEquals("Later", FolderPaths.of(moved.items, "try", "Folder"))

        val json = Json { encodeDefaults = true }
        val raw = json.encodeToString(BackupPayload.serializer(), BackupPayload(1, 1L, model, toTry))
        val read = json.decodeFromString(BackupPayload.serializer(), raw)
        assertTrue(read.prefs.newAppsToFolder)
        assertEquals("System / To Try", FolderPaths.of(read.model.items, read.prefs.newAppsFolder, "Folder"))
        assertEquals("try", add(read.model, read.prefs).added().folderId)
    }

    @Test
    fun folderPathsListsVisibleFoldersSortedAndDropsOrphans() {
        val items = model.items + listOf(
            folder("games", "Games"),
            folder("try2", "To Try", "games"),
            folder("blank", " "),
            folder("lost", "Lost", "nowhere")
        )
        assertEquals(
            listOf("Folder", "Games", "Games / To Try", "System", "System / To Try"),
            FolderPaths.all(items, "Folder").map { it.path }
        )
        assertNull(FolderPaths.of(items, "lost", "Folder"))
        assertNull(FolderPaths.of(items, "a", "Folder"))
        assertTrue(FolderPaths.isShown(items, "try2"))
    }
}
