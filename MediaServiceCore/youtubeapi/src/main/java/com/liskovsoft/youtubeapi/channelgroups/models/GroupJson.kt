package com.liskovsoft.youtubeapi.channelgroups.models

import androidx.annotation.Keep
import com.google.gson.annotations.Expose
import com.google.gson.annotations.SerializedName
import com.liskovsoft.mediaserviceinterfaces.data.ItemGroup
import com.liskovsoft.sharedutils.storage.JsonUtils
import com.liskovsoft.sharedutils.storage.LibraryDatabase

@Keep
internal data class StoredGroup(
    @field:Expose @field:SerializedName("id") var id: String? = null,
    @field:Expose @field:SerializedName("title") var title: String? = null,
    @field:Expose @field:SerializedName("icon_url") var iconUrl: String? = null,
    @field:Expose @field:SerializedName("badge") var badge: String? = null,
    @field:Expose @field:SerializedName("items") var items: List<StoredItem>? = null
)

@Keep
internal data class StoredItem(
    @field:Expose @field:SerializedName("channel_id") var channelId: String? = null,
    @field:Expose @field:SerializedName("title") var title: String? = null,
    @field:Expose @field:SerializedName("icon_url") var iconUrl: String? = null,
    @field:Expose @field:SerializedName("video_id") var videoId: String? = null,
    @field:Expose @field:SerializedName("subtitle") var subtitle: String? = null,
    @field:Expose @field:SerializedName("badge") var badge: String? = null,
    @field:Expose @field:SerializedName("like_count") var likeCount: Int = -1
)

internal object GroupJson {
    fun toRow(group: ItemGroup): LibraryDatabase.GroupRow {
        val row = LibraryDatabase.GroupRow()
        row.id = group.id
        row.title = group.title
        row.iconUrl = group.iconUrl
        row.badge = group.badge
        val items = group.items?.map { toStored(it) } ?: emptyList()
        row.itemsJson = JsonUtils.toJson(items)
        return row
    }

    fun fromRow(row: LibraryDatabase.GroupRow): ItemGroupImpl? {
        val id = row.id ?: return null
        val title = row.title ?: return null

        val items = mutableListOf<ItemGroup.Item>()
        if (!row.itemsJson.isNullOrEmpty()) {
            val stored = JsonUtils.fromJson(row.itemsJson, Array<StoredItem>::class.java)
            stored?.forEach { item ->
                val converted = toItem(item)
                if (converted != null) {
                    items.add(converted)
                }
            }
        }

        return ItemGroupImpl(id, title, row.iconUrl, items, row.badge)
    }

    private fun toStored(item: ItemGroup.Item): StoredItem {
        return StoredItem(
            channelId = item.channelId,
            title = item.title,
            iconUrl = item.iconUrl,
            videoId = item.videoId,
            subtitle = item.subtitle?.toString(),
            badge = item.badge,
            likeCount = item.likeCount
        )
    }

    private fun toItem(stored: StoredItem): ItemGroup.Item? {
        if (stored.channelId == null && stored.videoId == null) {
            return null
        }

        return ItemImpl(
            stored.channelId,
            stored.title,
            stored.iconUrl,
            stored.videoId,
            stored.subtitle,
            stored.badge,
            stored.likeCount
        )
    }
}
