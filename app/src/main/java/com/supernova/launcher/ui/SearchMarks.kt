package com.supernova.launcher.ui

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.widget.LinearLayout
import android.widget.Toast
import androidx.core.net.toUri
import com.supernova.launcher.R
import com.supernova.launcher.data.IconRenderer
import com.supernova.launcher.data.IconShape
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.search.CustomSearchChip
import com.supernova.launcher.search.SearchChip
import com.supernova.launcher.search.SearchTarget
import com.supernova.launcher.search.StoreSearchChip
import com.supernova.launcher.search.WebProvider
import com.supernova.launcher.ui.settings.EnumLabels

// The "Search with" row both search surfaces show when a query matches nothing
// locally: the configured providers as brand marks. Shared so the app drawer
// and the global overlay answer an empty search identically.
object SearchMarks {

    fun label(context: Context, chip: SearchTarget): String = when (chip) {
        is SearchChip -> context.getString(EnumLabels.of(chip))
        is CustomSearchChip -> chip.name
        is StoreSearchChip -> chip.label
    }

    // Installed non-Play-Store app stores enabled in prefs, matched against the
    // cached searchable-store list so uninstalled stores drop out cleanly.
    fun storesFor(context: Context, prefs: LauncherPrefs?): List<StoreSearchChip> {
        val enabled = StoreSearchChip.decode(prefs?.searchStoreChips.orEmpty()).toSet()
        if (enabled.isEmpty()) return emptyList()
        return searchableStores(context)
            .filter { it.packageName != AppStores.PLAY_STORE && it.packageName in enabled }
            .map { StoreSearchChip(it.packageName, it.label.toString(), it.template) }
    }

    fun targetsFor(context: Context, prefs: LauncherPrefs?): List<SearchTarget> =
        SearchTarget.configured(prefs, storesFor(context, prefs))

    // False with every provider unticked: there is no "Search with" to show.
    fun hasProviders(prefs: LauncherPrefs?, context: Context? = null): Boolean {
        val stores = context?.let { storesFor(it, prefs) }.orEmpty()
        return SearchTarget.configured(prefs, stores).isNotEmpty() ||
            (context == null && StoreSearchChip.decode(prefs?.searchStoreChips.orEmpty()).isNotEmpty())
    }

    // The web engine leads, so a web search stays reachable even when Google is
    // not one of the chips.
    fun chipsFor(
        prefs: LauncherPrefs?,
        stores: List<StoreSearchChip> = emptyList()
    ): List<SearchTarget> {
        val configured = SearchTarget.configured(prefs, stores)
        val engine = when (prefs?.searchWebProvider ?: WebProvider.GOOGLE) {
            WebProvider.GOOGLE -> SearchChip.GOOGLE
            else -> null
        }
        return (listOfNotNull(engine) + configured).distinct()
    }

    fun entries(
        context: Context,
        prefs: LauncherPrefs?,
        renderer: IconRenderer,
        accentColor: Int,
        onTap: (SearchTarget) -> Unit
    ): List<FrequentAppsRowView.Entry> = chipsFor(prefs, storesFor(context, prefs)).map { chip ->
        val label = label(context, chip)
        val pkg = when (chip) {
            is SearchChip -> chip.iconPackage
            is StoreSearchChip -> chip.packageName
            is CustomSearchChip -> null
        }
        val installed = pkg?.let { markForPackage(context, it, renderer) }
        val icon = installed ?: MonogramDrawable(
            label.substring(0, label.offsetByCodePoints(0, 1)).uppercase(),
            (0x33 shl 24) or (accentColor and 0xFFFFFF),
            accentColor.takeIf { it != 0 } ?: context.getColor(R.color.textPrimary)
        )
        FrequentAppsRowView.Entry(label, icon) { onTap(chip) }
    }

    // Rendered marks, by package and the renderer's look: the row rebinds on
    // every keystroke, and loading and rendering each provider's icon again
    // was most of a keystroke's main-thread time. A null value is a provider
    // that isn't installed. Cleared when apps change (forget).
    private val rendered = HashMap<String, Drawable.ConstantState?>()
    private var cachedStores: List<AppStores.SearchableStore>? = null

    fun forget() = synchronized(rendered) {
        rendered.clear()
        cachedStores = null
    }

    private fun searchableStores(context: Context): List<AppStores.SearchableStore> =
        synchronized(rendered) { cachedStores } ?: AppStores.searchable(context).also { stores ->
            synchronized(rendered) { cachedStores = stores }
        }

    private fun markForPackage(
        context: Context,
        packageName: String,
        renderer: IconRenderer
    ): Drawable? {
        val key = "$packageName|${renderer.iconSizePx}|${renderer.shadow}|${renderer.glass}|" +
            "${renderer.reshapeLegacy}|${renderer.normalizeSize}"
        val known = synchronized(rendered) { key in rendered }
        return if (known) {
            synchronized(rendered) { rendered[key] }?.newDrawable(context.resources)
        } else {
            renderInstalled(context, packageName, renderer).also { mark ->
                // A mark that can't be copied is rendered again next time.
                val state = mark?.constantState
                if (mark == null || state != null) synchronized(rendered) { rendered[key] = state }
            }
        }
    }

    // Circles regardless of the icon-shape pref: these read as buttons in a
    // row of their own, not as launcher icons.
    private fun renderInstalled(context: Context, packageName: String, renderer: IconRenderer): Drawable? =
        runCatching { context.packageManager.getApplicationIcon(packageName) }.getOrNull()
            ?.let { renderer.render(it, shape = IconShape.CIRCLE) }
}

// The same icon rows as before, wrapping instead of dropping providers beyond the first row.
internal class SearchMarksView(context: Context) : LinearLayout(context) {
    init {
        orientation = VERTICAL
    }

    fun bindProviders(entries: List<FrequentAppsRowView.Entry>, alignment: SearchGridAlignment? = null) {
        removeAllViews()
        entries.chunked(FrequentAppsRowView.MAX_ITEMS).forEach { row ->
            addView(FrequentAppsRowView(context).apply { bindProviders(row, alignment) })
        }
    }
}

internal fun openSearchTarget(context: Context, target: SearchTarget, query: String): Boolean {
    val uri = target.url(query)
    val fallback = target.fallbackUrl(query)
    val targetPackage = target.targetPackage
    fun launch(link: String, pkg: String? = null) = runCatching {
        val intent = Intent(Intent.ACTION_VIEW, link.toUri())
        if (pkg != null) intent.setPackage(pkg)
        if (context !is android.app.Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }.isSuccess
    val opened = (targetPackage != null && launch(uri, targetPackage)) ||
        launch(uri) ||
        (fallback != null && launch(fallback))
    if (!opened) Toast.makeText(context, R.string.launch_failed, Toast.LENGTH_SHORT).show()
    return opened
}
