package com.supernova.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class DrawerNewAppsTest {

    private val appA = LaunchableApp(packageName = "p.a", className = "Main", label = "A")
    private val appB = LaunchableApp(packageName = "p.b", className = "Main", label = "B")
    private val keyA = DrawerNewApps.memberKey(appA)
    private val keyB = DrawerNewApps.memberKey(appB)

    @Test
    fun autoCreatesNewAppsDrawerFolderAndAppendsSubsequentApps() {
        val existingTab = DrawerGroup(
            name = "Games",
            type = DrawerGroupType.TAB,
            members = emptySet(),
            order = 0,
            id = "tab-1"
        )
        val first = DrawerNewApps.added(listOf(existingTab), listOf(keyA), "", "New Apps")
        val folder = first.single { it.id == DrawerNewApps.AUTO_DRAWER_FOLDER_ID }
        assertEquals("New Apps", folder.name)
        assertEquals(DrawerGroupType.FOLDER, folder.type)
        assertEquals(setOf(keyA), folder.members)
        assertEquals(1, folder.order)

        val second = DrawerNewApps.added(first, listOf(keyB), "", "New Apps")
        assertEquals(1, second.count { it.id == DrawerNewApps.AUTO_DRAWER_FOLDER_ID })
        assertEquals(setOf(keyA, keyB), second.single { it.id == DrawerNewApps.AUTO_DRAWER_FOLDER_ID }.members)

        // Adding an already-present key is a no-op.
        assertSame(second, DrawerNewApps.added(second, listOf(keyA), "", "New Apps"))
    }

    @Test
    fun addsIntoChosenDrawerFolderAndClearsSmartFlag() {
        val smartFolder = DrawerGroup(
            name = "Tools",
            type = DrawerGroupType.FOLDER,
            members = setOf("0/p.old/Main"),
            order = 0,
            smart = true,
            id = "tools"
        )
        val after = DrawerNewApps.added(listOf(smartFolder), listOf(keyA), "tools", "New Apps")
        val updated = after.single { it.id == "tools" }
        assertEquals(setOf("0/p.old/Main", keyA), updated.members)
        assertFalse(updated.smart)
    }

    @Test
    fun fallsBackToAutoNewAppsWhenChosenFolderIsDeletedOrConvertedToTab() {
        val tabNow = DrawerGroup(
            name = "Tools",
            type = DrawerGroupType.TAB,
            members = emptySet(),
            order = 0,
            id = "tools"
        )
        val afterConverted = DrawerNewApps.added(listOf(tabNow), listOf(keyA), "tools", "New Apps")
        assertTrue(afterConverted.single { it.id == "tools" }.members.isEmpty())
        assertEquals(
            setOf(keyA),
            afterConverted.single { it.id == DrawerNewApps.AUTO_DRAWER_FOLDER_ID }.members
        )

        val afterDeleted = DrawerNewApps.added(emptyList(), listOf(keyB), "missing", "New Apps")
        assertEquals(
            setOf(keyB),
            afterDeleted.single { it.id == DrawerNewApps.AUTO_DRAWER_FOLDER_ID }.members
        )
    }

    @Test
    fun pruneRemovedCleansAutoNewAppsWithoutTouchingUserFolders() {
        val userFolder = DrawerGroup(
            name = "Custom",
            type = DrawerGroupType.FOLDER,
            members = setOf(keyA),
            order = 0,
            id = "custom"
        )
        val withAuto = DrawerNewApps.added(listOf(userFolder), listOf(keyA, keyB), "", "New Apps")
        val pruned = DrawerNewApps.pruneRemoved(withAuto, appA.packageName, appA.userSerial)

        assertEquals(setOf(keyA), pruned.single { it.id == "custom" }.members)
        assertEquals(setOf(keyB), pruned.single { it.id == DrawerNewApps.AUTO_DRAWER_FOLDER_ID }.members)
    }
}
