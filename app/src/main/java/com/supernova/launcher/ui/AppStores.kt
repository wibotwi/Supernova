package com.supernova.launcher.ui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.view.View
import androidx.core.net.toUri
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.runLogged

// The app stores on the device: every app that opens a market:// details
// link and can be launched (Play Store, F-Droid, Galaxy Store, Aurora and
// the like). The Play Store comes first, the rest by name.
object AppStores {

    class Store(val packageName: String, val label: CharSequence, val launch: Intent)

    class SearchableStore(val packageName: String, val label: CharSequence, val template: String)

    const val PLAY_STORE = "com.android.vending"
    private const val MARKET_SEARCH_PROBE = "market://search?q=a"
    private const val SAMSUNG_SEARCH_PROBE = "samsungapps://SearchResult/a"
    private const val MARKET_SEARCH_TEMPLATE = "market://search?q=%s"
    private const val SAMSUNG_SEARCH_TEMPLATE = "samsungapps://SearchResult/%s"
    private const val FDROID_WEB_SEARCH_TEMPLATE = "https://search.f-droid.org/?q=%s"
    private val WEB_SEARCH_FALLBACKS = mapOf(
        "org.fdroid.fdroid" to FDROID_WEB_SEARCH_TEMPLATE,
        "org.fdroid.basic" to FDROID_WEB_SEARCH_TEMPLATE
    )

    fun installed(context: Context): List<Store> {
        val pm = context.packageManager
        val probe = Intent(Intent.ACTION_VIEW, "market://details?id=${context.packageName}".toUri())
        val packages = pm.queryIntentActivities(probe, PackageManager.MATCH_DEFAULT_ONLY)
            .map { it.activityInfo.packageName }
            .distinct()
        return packages.mapNotNull { pkg ->
            val launch = pm.getLaunchIntentForPackage(pkg) ?: return@mapNotNull null
            val label = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)) }.getOrNull() ?: pkg
            Store(pkg, label, launch)
        }.sortedWith(
            compareBy<Store> { it.packageName != PLAY_STORE }
                .thenBy(java.text.Collator.getInstance()) { it.label.toString() }
        )
    }

    // Installed stores that handle app search queries (Play Store, F-Droid,
    // Galaxy Store, Aurora, etc.), Play Store first then alphabetically.
    // Stores that dropped in-app search intents (F-Droid 2.x) fall back to
    // their web search page and switch back to market://search if supported.
    fun searchable(context: Context): List<SearchableStore> {
        val pm = context.packageManager
        val byPackage = LinkedHashMap<String, String>()
        for ((probeUri, template) in listOf(
            MARKET_SEARCH_PROBE to MARKET_SEARCH_TEMPLATE,
            SAMSUNG_SEARCH_PROBE to SAMSUNG_SEARCH_TEMPLATE
        )) {
            val probe = Intent(Intent.ACTION_VIEW, probeUri.toUri())
            pm.queryIntentActivities(probe, PackageManager.MATCH_DEFAULT_ONLY)
                .map { it.activityInfo.packageName }
                .distinct()
                .forEach { pkg -> byPackage.putIfAbsent(pkg, template) }
        }
        for (store in installed(context)) {
            val fallback = WEB_SEARCH_FALLBACKS[store.packageName] ?: continue
            byPackage.putIfAbsent(store.packageName, fallback)
        }
        return byPackage.entries.mapNotNull { (pkg, template) ->
            if (pm.getLaunchIntentForPackage(pkg) == null) return@mapNotNull null
            val label = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)) }.getOrNull() ?: pkg
            SearchableStore(pkg, label, template)
        }.sortedWith(
            compareBy<SearchableStore> { it.packageName != PLAY_STORE }
                .thenBy(java.text.Collator.getInstance()) { it.label.toString() }
        )
    }

    // Show in store: the app's page in the store that installed it (#497),
    // so an F-Droid or Aurora app opens there rather than in the Play Store.
    // A store without market:// pages (Obtainium) is opened as itself. An
    // app the system installer put on (a downloaded APK) or adb did keeps
    // the market:// link any store may take. False when nothing opened.
    fun showApp(context: Context, packageName: String): Boolean {
        val details = "market://details?id=$packageName".toUri()
        val installer = installerOf(context, packageName)
        val attempts = listOfNotNull(
            installer?.let { Intent(Intent.ACTION_VIEW, details).setPackage(it) },
            installer?.let(context.packageManager::getLaunchIntentForPackage),
            Intent(Intent.ACTION_VIEW, details)
        )
        return attempts.any { intent ->
            runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
        }
    }

    // The installing package rather than the initiating one: a downloaded
    // APK is initiated by the file manager that opened it.
    private fun installerOf(context: Context, packageName: String): String? {
        val pm = context.packageManager
        val installer = runCatching {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                pm.getInstallSourceInfo(packageName).installingPackageName
            } else {
                @Suppress("DEPRECATION")
                pm.getInstallerPackageName(packageName)
            }
        }.getOrNull()
        return installer?.takeUnless {
            it in NOT_STORES || it.endsWith(".packageinstaller") || it == context.packageName
        }
    }

    private val NOT_STORES = setOf("com.android.shell", "android")

    // The store button: opens the only store installed, or a menu of them
    // when there are several. Without prefs to style the menu, the first.
    fun open(anchor: View, prefs: LauncherPrefs?) {
        val context = anchor.context
        val stores = installed(context)
        val direct = stores.singleOrNull() ?: stores.firstOrNull().takeIf { prefs == null }
        when {
            direct != null -> runLogged("open app store") { context.startActivity(direct.launch) }
            prefs != null && stores.isNotEmpty() ->
                ChoiceMenu.showActions(anchor, prefs, stores.map { store ->
                    val icon = context.packageManager.getActivityIcon(store.launch)
                    ChoiceMenu.Action(store.label, MenuIcon.Art(icon)) {
                        runLogged("open app store") { context.startActivity(store.launch) }
                    }
                })
        }
    }
}
