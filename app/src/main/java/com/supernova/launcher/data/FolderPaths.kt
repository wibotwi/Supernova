package com.supernova.launcher.data

// Home and dock folders by their path, "System / To Try" for a folder inside
// another. A folder whose chain of holders does not reach the workspace or
// the dock is orphaned and left out.
internal object FolderPaths {

    data class Entry(val id: String, val path: String)

    fun all(items: List<LauncherItem>, unnamed: String): List<Entry> {
        val collator = java.text.Collator.getInstance()
        return items.asSequence()
            .filter { it.itemType == ItemType.FOLDER }
            .mapNotNull { folder -> of(items, folder.id, unnamed)?.let { Entry(folder.id, it) } }
            .sortedWith(compareBy(collator) { it.path })
            .toList()
    }

    fun of(items: List<LauncherItem>, folderId: String, unnamed: String): String? {
        val folder = folderId.takeIf { it.isNotEmpty() }
            ?.let { id -> items.firstOrNull { it.id == id && it.itemType == ItemType.FOLDER } }
        return folder?.let {
            val chain = listOf(it) + NestedFolders.holders(items, folderId)
            chain.asReversed().joinToString(" / ") { item -> item.label.ifBlank { unnamed } }
                .takeIf { chain.last().container != ContainerType.FOLDER }
        }
    }

    fun isShown(items: List<LauncherItem>, folderId: String): Boolean = of(items, folderId, "") != null
}
