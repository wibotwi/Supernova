package com.supernova.launcher.data

// App drawer "Put new apps in a folder": independent of Home/Dock placement.
// Targets a user-chosen drawer folder, falling back to an auto-created
// "New Apps" drawer folder when unset or when the chosen folder is gone.
// Empty drawer folders already stay hidden until an app is added.
internal object DrawerNewApps {

    const val AUTO_DRAWER_FOLDER_ID = "auto_new_apps"

    fun memberKey(app: LaunchableApp): String = "${app.userSerial}/${app.packageName}/${app.className}"

    fun added(
        groups: List<DrawerGroup>,
        memberKeys: Collection<String>,
        folderId: String,
        defaultName: String
    ): List<DrawerGroup> {
        if (memberKeys.isEmpty()) return groups
        val target = resolveFolder(groups, folderId)
        return if (target != null) {
            if (memberKeys.all { it in target.members }) {
                groups
            } else {
                groups.map {
                    if (it.id == target.id) it.copy(members = it.members + memberKeys, smart = false) else it
                }
            }
        } else {
            val nextOrder = (groups.maxOfOrNull { it.order } ?: -1) + 1
            groups + DrawerGroup(
                name = defaultName,
                type = DrawerGroupType.FOLDER,
                members = memberKeys.toSet(),
                order = nextOrder,
                id = AUTO_DRAWER_FOLDER_ID
            )
        }
    }

    // Remove an uninstalled package from the auto "New Apps" folder so a later
    // reinstall while the setting is off won't silently reappear inside it.
    fun pruneRemoved(groups: List<DrawerGroup>, packageName: String, userSerial: Long): List<DrawerGroup> {
        val prefix = "$userSerial/$packageName/"
        val existing = groups.firstOrNull { it.id == AUTO_DRAWER_FOLDER_ID }
        val filtered = existing?.members?.filterNotTo(linkedSetOf()) { it.startsWith(prefix) }
        return if (existing == null || filtered == null || filtered.size == existing.members.size) {
            groups
        } else {
            groups.map { if (it.id == AUTO_DRAWER_FOLDER_ID) it.copy(members = filtered) else it }
        }
    }

    fun resolveFolder(groups: List<DrawerGroup>, folderId: String): DrawerGroup? =
        folderId.takeIf { it.isNotEmpty() }
            ?.let { id -> groups.firstOrNull { it.id == id && it.type == DrawerGroupType.FOLDER } }
            ?: groups.firstOrNull { it.id == AUTO_DRAWER_FOLDER_ID && it.type == DrawerGroupType.FOLDER }
}
