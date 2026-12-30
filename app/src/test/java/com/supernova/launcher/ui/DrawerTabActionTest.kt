package com.supernova.launcher.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class DrawerTabActionTest {

    @Test
    fun decodeHandlesEmptyAndUnknownTokens() {
        assertEquals(emptySet<DrawerTabAction>(), DrawerTabAction.decode(""))
        assertEquals(emptySet<DrawerTabAction>(), DrawerTabAction.decode(" , UNKNOWN , "))
        assertEquals(
            setOf(DrawerTabAction.SEARCH, DrawerTabAction.MENU),
            DrawerTabAction.decode("MENU, bogus, SEARCH")
        )
    }

    @Test
    fun encodeUsesCanonicalOrder() {
        assertEquals(
            "SEARCH,STORE,MENU",
            DrawerTabAction.encode(listOf(DrawerTabAction.MENU, DrawerTabAction.SEARCH, DrawerTabAction.STORE))
        )
        assertEquals("", DrawerTabAction.encode(emptyList()))
    }

    @Test
    fun toggledAddsAndRemovesActionsDeterministically() {
        val withMenu = DrawerTabAction.toggled("", DrawerTabAction.MENU, true)
        assertEquals("MENU", withMenu)

        val withSearch = DrawerTabAction.toggled(withMenu, DrawerTabAction.SEARCH, true)
        assertEquals("SEARCH,MENU", withSearch)

        val withStore = DrawerTabAction.toggled(withSearch, DrawerTabAction.STORE, true)
        assertEquals("SEARCH,STORE,MENU", withStore)

        val withoutMenu = DrawerTabAction.toggled(withStore, DrawerTabAction.MENU, false)
        assertEquals("SEARCH,STORE", withoutMenu)
    }
}
