package com.supernova.launcher.ui

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.view.Gravity
import android.view.View
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import com.supernova.launcher.R
import com.supernova.launcher.SettingsActivity
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.databinding.ActivityLauncherBinding

// Optional quick-action icons pinned to the trailing edge of the drawer tab bar
// (Search, App store, overflow Menu), letting users hide the full search bar
// row and keep tabs + search on a single line.
enum class DrawerTabAction {
    SEARCH,
    STORE,
    MENU;

    companion object {
        fun decode(raw: String): Set<DrawerTabAction> =
            raw.split(',')
                .mapNotNull { token -> entries.firstOrNull { it.name == token.trim() } }
                .toSet()

        fun encode(actions: Collection<DrawerTabAction>): String =
            entries.filter { it in actions }.joinToString(",") { it.name }

        fun toggled(raw: String, action: DrawerTabAction, enabled: Boolean): String {
            val next = decode(raw).toMutableSet()
            if (enabled) next.add(action) else next.remove(action)
            return encode(next)
        }
    }
}

internal object DrawerTabActions {

    private const val PREVIEW_ICON_DP = 32
    private const val PREVIEW_PAD_DP = 7

    fun wire(
        binding: ActivityLauncherBinding,
        prefs: () -> LauncherPrefs,
        onSearch: () -> Unit
    ) {
        binding.drawerTabSearch.setOnClickListener { onSearch() }
        binding.drawerTabStore.setOnClickListener { anchor ->
            AppStores.open(anchor, prefs())
        }
        binding.drawerTabMenu.setOnClickListener { anchor ->
            showOverflow(anchor, prefs(), onSearch)
        }
    }

    fun apply(binding: ActivityLauncherBinding, prefs: LauncherPrefs, tintColor: Int) {
        val actions = DrawerTabAction.decode(prefs.drawerTabActions)
        val tint = ColorStateList.valueOf(tintColor)
        bindButton(binding.drawerTabSearch, DrawerTabAction.SEARCH in actions, tint)
        bindButton(binding.drawerTabStore, DrawerTabAction.STORE in actions, tint)
        bindButton(binding.drawerTabMenu, DrawerTabAction.MENU in actions, tint)
    }

    fun previewRow(context: Context, tabs: View, prefs: LauncherPrefs, tintColor: Int): View {
        val actions = DrawerTabAction.decode(prefs.drawerTabActions)
        if (actions.isEmpty()) return tabs
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row.addView(tabs, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val size = context.dp(PREVIEW_ICON_DP)
        val pad = context.dp(PREVIEW_PAD_DP)
        val tint = ColorStateList.valueOf(tintColor)
        DrawerTabAction.entries.filter { it in actions }.forEach { action ->
            val iconRes = when (action) {
                DrawerTabAction.SEARCH -> R.drawable.ic_search
                DrawerTabAction.STORE -> R.drawable.ic_play_store
                DrawerTabAction.MENU -> R.drawable.ic_more_vert
            }
            row.addView(
                ImageView(context).apply {
                    setImageResource(iconRes)
                    imageTintList = tint
                    setPadding(pad, pad, pad, pad)
                    scaleType = ImageView.ScaleType.FIT_CENTER
                },
                LinearLayout.LayoutParams(size, size)
            )
        }
        return row
    }

    private fun bindButton(button: ImageButton, visible: Boolean, tint: ColorStateList) {
        button.visibility = if (visible) View.VISIBLE else View.GONE
        button.imageTintList = tint
    }

    private fun showOverflow(anchor: View, prefs: LauncherPrefs, onSearch: () -> Unit) {
        val context = anchor.context
        val items = buildList {
            add(
                ChoiceMenu.Action(
                    context.getString(R.string.drawer_tab_action_search),
                    MenuIcon.Glyph(R.drawable.ic_search)
                ) { onSearch() }
            )
            if (AppStores.installed(context).isNotEmpty()) {
                add(
                    ChoiceMenu.Action(
                        context.getString(R.string.drawer_tab_action_store),
                        MenuIcon.Glyph(R.drawable.ic_play_store)
                    ) { AppStores.open(anchor, prefs) }
                )
            }
            add(
                ChoiceMenu.Action(
                    context.getString(R.string.settings_launcher_label),
                    MenuIcon.Glyph(R.drawable.ic_menu_settings)
                ) { context.startActivity(Intent(context, SettingsActivity::class.java)) }
            )
            add(
                ChoiceMenu.Action(
                    context.getString(R.string.drawer_tab_bar_settings),
                    MenuIcon.Glyph(R.drawable.ic_tab_settings)
                ) {
                    context.startActivity(
                        Intent(context, SettingsActivity::class.java)
                            .putExtra(SettingsActivity.EXTRA_SECTION_TITLE_RES, R.string.drawer_tab_bar_page)
                    )
                }
            )
        }
        ChoiceMenu.showActions(anchor, prefs, items)
    }
}
