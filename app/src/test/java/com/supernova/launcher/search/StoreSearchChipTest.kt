package com.supernova.launcher.search

import androidx.datastore.preferences.core.mutablePreferencesOf
import com.supernova.launcher.data.BackupPayload
import com.supernova.launcher.data.LauncherModel
import com.supernova.launcher.data.LauncherPreferences
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.ui.SearchMarks
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StoreSearchChipTest {
    private val fdroid = StoreSearchChip("org.fdroid.fdroid", "F-Droid")
    private val galaxy = StoreSearchChip(
        "com.sec.android.app.samsungapps",
        "Galaxy Store",
        "samsungapps://SearchResult/%s"
    )

    @Test
    fun storeChipUrlsAndTargetPackagesAreEncodedCleanly() {
        assertEquals("org.fdroid.fdroid", fdroid.targetPackage)
        assertEquals("market://search?q=file+manager", fdroid.url("file manager"))
        assertNull(fdroid.fallbackUrl("file manager"))

        assertEquals("com.sec.android.app.samsungapps", galaxy.targetPackage)
        assertEquals("samsungapps://SearchResult/file%20manager", galaxy.url("file manager"))

        val fdroidWeb = StoreSearchChip("org.fdroid.fdroid", "F-Droid", "https://search.f-droid.org/?q=%s")
        assertNull(fdroidWeb.targetPackage)
        assertEquals("https://search.f-droid.org/?q=file%20manager", fdroidWeb.url("file manager"))

        assertEquals("com.android.vending", SearchChip.PLAY_STORE.targetPackage)
        assertNull(SearchChip.MAPS.targetPackage)
    }

    @Test
    fun encodeAndDecodeDeduplicateAndTrimPackages() {
        val raw = StoreSearchChip.encode(
            listOf(" org.fdroid.fdroid ", "", "com.sec.android.app.samsungapps", "org.fdroid.fdroid")
        )
        assertEquals("org.fdroid.fdroid,com.sec.android.app.samsungapps", raw)
        assertEquals(listOf("org.fdroid.fdroid", "com.sec.android.app.samsungapps"), StoreSearchChip.decode(raw))
        assertTrue(StoreSearchChip.decode("").isEmpty())
        assertEquals("", StoreSearchChip.encode(emptyList()))
    }

    @Test
    fun configuredPlacesExtraStoresRightAfterPlayStoreOrFirstWithoutPlayStore() {
        val withPlay = SearchTarget.configured(
            LauncherPrefs(searchChips = "PLAY_STORE,MAPS"),
            listOf(fdroid, galaxy)
        )
        assertEquals(listOf(SearchChip.PLAY_STORE, fdroid, galaxy, SearchChip.MAPS), withPlay)

        val withoutPlay = SearchTarget.configured(
            LauncherPrefs(searchChips = "MAPS"),
            listOf(fdroid, galaxy)
        )
        assertEquals(listOf(fdroid, galaxy, SearchChip.MAPS), withoutPlay)
    }

    @Test
    fun storeChipsSurviveBackupAndEnableProviderRowWhenPresetsAreOff() {
        val encoded = StoreSearchChip.encode(listOf(fdroid.packageName, galaxy.packageName))
        val prefs = LauncherPrefs(
            searchChips = SearchChip.NONE_TOKEN,
            searchWebProvider = WebProvider.BING,
            searchStoreChips = encoded
        )
        val backup = BackupPayload(exportedAtEpochMs = 1, model = LauncherModel(), prefs = prefs)
        val restored = Json.decodeFromString<BackupPayload>(Json.encodeToString(backup))
        val store = mutablePreferencesOf()
        LauncherPreferences.writeAll(store, restored.prefs)
        val read = LauncherPreferences.decode(store)

        assertEquals(listOf(fdroid.packageName, galaxy.packageName), StoreSearchChip.decode(read.searchStoreChips))
        assertTrue(SearchMarks.hasProviders(read))
        assertEquals(listOf(fdroid, galaxy), SearchMarks.chipsFor(read, listOf(fdroid, galaxy)))
        assertFalse(SearchMarks.hasProviders(read.copy(searchStoreChips = "")))
    }
}
