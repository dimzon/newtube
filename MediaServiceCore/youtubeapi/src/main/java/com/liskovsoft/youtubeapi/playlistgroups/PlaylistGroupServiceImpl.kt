package com.liskovsoft.youtubeapi.playlistgroups

import com.liskovsoft.mediaserviceinterfaces.data.ItemGroup
import com.liskovsoft.mediaserviceinterfaces.data.ItemGroup.Item
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem
import com.liskovsoft.sharedutils.helpers.Helpers
import com.liskovsoft.sharedutils.storage.DatabaseRegistry
import com.liskovsoft.sharedutils.storage.LibraryDatabase
import com.liskovsoft.youtubeapi.app.AppService
import com.liskovsoft.youtubeapi.channelgroups.models.GroupJson
import com.liskovsoft.youtubeapi.channelgroups.models.ItemGroupImpl

internal object PlaylistGroupServiceImpl {
    private const val GROUP_KIND = "playlist_groups"
    private lateinit var mPlaylists: MutableList<ItemGroup>
    @JvmField
    var cachedItem: MediaItem? = null

    init {
        restoreData()
    }

    @JvmStatic
    fun addPlaylistGroup(group: ItemGroup?) {
        if (group == null)
            return

        // Move to the top
        (group as ItemGroupImpl).onChange = { persistData() }
        mPlaylists.remove(group)
        mPlaylists.add(0, group)
        persistData()
    }

    @JvmStatic
    fun removePlaylistGroup(group: ItemGroup) {
        mPlaylists.remove(group)
        persistData()
    }

    @JvmStatic
    fun removePlaylistGroup(id: String?) {
        if (id == null)
            return

        val result = Helpers.removeIf(mPlaylists) { it.id == id }
        if (!result.isNullOrEmpty()) {
            persistData()
        }
    }

    @JvmStatic
    fun renamePlaylistGroup(itemGroup: ItemGroup, title: String) {
        addPlaylistGroup(ItemGroupImpl(itemGroup.id, title, itemGroup.iconUrl, itemGroup.items))
    }

    @JvmStatic
    fun createPlaylistGroup(title: String, iconUrl: String?, items: List<Item>): ItemGroup {
        return ItemGroupImpl(title = title, iconUrl = iconUrl, items = items.toMutableList())
    }

    @JvmStatic
    fun createPlaylistGroup(id: String, title: String, iconUrl: String?): ItemGroup {
        return ItemGroupImpl(id = id, title = title, iconUrl = iconUrl, items = mutableListOf())
    }

    @JvmStatic
    fun getPlaylistGroups(): List<ItemGroup> {
        return mPlaylists
    }

    @JvmStatic
    fun findPlaylistGroup(id: String?): ItemGroup? {
        if (id == null)
            return null

        return mPlaylists.firstOrNull { it.id == id }
    }

    private fun restoreData() {
        val rows = LibraryDatabase.instance(AppService.instance().context).loadGroups(GROUP_KIND)
        mPlaylists = rows.mapNotNull { GroupJson.fromRow(it) }.toMutableList()
        mPlaylists.forEach {
            it as ItemGroupImpl
            it.onChange = { persistData() }
        }
    }

    private fun persistData() {
        val rows = mPlaylists.map { GroupJson.toRow(it) }
        val context = AppService.instance().context
        DatabaseRegistry.executeDeferredWrite {
            LibraryDatabase.instance(context).replaceGroups(GROUP_KIND, rows)
        }
    }
}