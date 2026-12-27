package com.liskovsoft.youtubeapi.channelgroups

import android.net.Uri
import com.liskovsoft.googleapi.youtubedata3.YouTubeDataServiceInt
import com.liskovsoft.mediaserviceinterfaces.ChannelGroupService
import com.liskovsoft.mediaserviceinterfaces.data.ItemGroup
import com.liskovsoft.mediaserviceinterfaces.data.ItemGroup.Item
import com.liskovsoft.sharedutils.helpers.Helpers
import com.liskovsoft.sharedutils.rx.RxHelper
import com.liskovsoft.youtubeapi.channelgroups.importing.grayjay.GrayJayService
import com.liskovsoft.youtubeapi.channelgroups.importing.newpipe.NewPipeService
import com.liskovsoft.youtubeapi.channelgroups.importing.pockettube.PocketTubeService
import com.liskovsoft.youtubeapi.channelgroups.models.GroupJson
import com.liskovsoft.youtubeapi.channelgroups.models.ItemGroupImpl
import com.liskovsoft.youtubeapi.channelgroups.models.ItemImpl
import com.liskovsoft.youtubeapi.app.AppService
import com.liskovsoft.sharedutils.storage.DatabaseRegistry
import com.liskovsoft.sharedutils.storage.LibraryDatabase
import io.reactivex.rxjava3.core.Observable
import java.io.File

internal object ChannelGroupServiceImpl: ChannelGroupService {
    private const val SUBSCRIPTIONS_GROUP_ID: String = "1000"
    private const val SUBSCRIPTIONS_GROUP_NAME: String = "Subscriptions"
    private const val NOTIFICATIONS_GROUP_ID: String = "1001"
    private const val NOTIFICATIONS_GROUP_NAME: String = "Notifications"
    private const val GROUP_KIND = "channel_groups"
    private val mImportServices = listOf(PocketTubeService, GrayJayService, NewPipeService)
    private lateinit var mChannelGroups: MutableList<ItemGroup>
    var cachedChannel: Item? = null

    init {
        restoreData()
    }

    override fun getChannelGroups(): List<ItemGroup> {
        return mChannelGroups.filter { it.id != SUBSCRIPTIONS_GROUP_ID && it.id != NOTIFICATIONS_GROUP_ID }
    }

    override fun addChannelGroup(group: ItemGroup) {
        // Move to the top
        mChannelGroups.remove(group)
        mChannelGroups.add(0, group)
        persistData()
    }

    override fun removeChannelGroup(group: ItemGroup?) {
        if (mChannelGroups.contains(group)) {
            mChannelGroups.remove(group)
            persistData()
        }
    }

    override fun findChannelGroupById(channelGroupId: String?): ItemGroup? {
        if (channelGroupId == null) {
            return null
        }

        for (group in mChannelGroups) {
            if (group.id == channelGroupId) {
                return group
            }
        }

        return null
    }

    override fun findChannelGroupByTitle(title: String): ItemGroup? {
        for (group in mChannelGroups) {
            if (group.title == title) {
                return group
            }
        }

        return null
    }

    //fun backupSubscribedChannels(subscribedChannels: MediaGroup) {
    //    val items = subscribedChannels.mediaItems?.map {
    //        ItemImpl(it.channelId, it.title, it.cardImageUrl, it.videoId, it.secondTitle)
    //    } ?: return
    //    val group = ItemGroupImpl(SUBSCRIPTION_GROUP_ID, SUBSCRIPTION_GROUP_NAME, null, items.toMutableList())
    //    addChannelGroup(group)
    //}

    fun getSubscribedChannelGroup(): ItemGroup {
        return findOrInitGroup(SUBSCRIPTIONS_GROUP_ID, SUBSCRIPTIONS_GROUP_NAME)
    }

    fun getSubscribedChannelIds(): Array<String>? {
        return findChannelIdsForGroup(SUBSCRIPTIONS_GROUP_ID)
    }

    fun getNotificationChannelGroup(): ItemGroup {
        return findOrInitGroup(NOTIFICATIONS_GROUP_ID, NOTIFICATIONS_GROUP_NAME)
    }

    fun getNotificationChannelIds(): Array<String>? {
        return findChannelIdsForGroup(NOTIFICATIONS_GROUP_ID)
    }

    override fun findChannelIdsForGroup(channelGroupId: String?): Array<String>? {
        if (channelGroupId == null) {
            return null
        }

        val result: MutableList<String> = ArrayList()

        var itemGroup: ItemGroup? = null

        for (group in mChannelGroups) {
            if (group.id == channelGroupId) {
                itemGroup = group
                break
            }
        }

        itemGroup?.let {
            for (channel in it.items) {
                channel.channelId?.let { result.add(it) }
            }
        }

        return result.toTypedArray().ifEmpty { null }
    }

    override fun isEmpty(): Boolean {
        return mChannelGroups.isEmpty()
    }

    override fun importGroupsObserve(uri: Uri): Observable<List<ItemGroup>> {
        return RxHelper.fromCallable { importGroupsReal(uri) }
    }

    override fun importGroupsObserve(file: File): Observable<List<ItemGroup>> {
        return RxHelper.fromCallable { importGroupsReal(file) }
    }

    override fun createChannelGroup(title: String, iconUrl: String?, items: List<Item>): ItemGroup {
        return ItemGroupImpl(title = title, iconUrl = iconUrl, items = items.toMutableList())
    }

    override fun renameChannelGroup(itemGroup: ItemGroup, title: String) {
        addChannelGroup(ItemGroupImpl(itemGroup.id, title, itemGroup.iconUrl, itemGroup.items))
    }

    override fun createChannel(channelId: String, title: String?, iconUrl: String?): Item {
        return ItemImpl(channelId = channelId, title = title, iconUrl = iconUrl)
    }

    private fun importGroupsReal(uri: Uri): List<ItemGroup>? {
        val groups = mImportServices.firstNotNullOfOrNull { it.importGroups(uri) } ?: return null
        return persistGroups(groups)
    }

    private fun importGroupsReal(file: File): List<ItemGroup>? {
        val groups = mImportServices.firstNotNullOfOrNull {
            val result = it.importGroups(file)
            if (it is NewPipeService && result != null) {
                // NewPipe can export only subscribed channels
                result.firstOrNull()?.items?.let {
                    getSubscribedChannelGroup().addAll(it)
                }
                emptyList()
            } else
                result
        } ?: return null
        return persistGroups(groups)
    }

    private fun persistGroups(groups: List<ItemGroup>): List<ItemGroup> {
        val result = mutableListOf<ItemGroup>()

        groups.forEach {
            //val idx = mChannelGroups?.indexOf(it) ?: -1
            val contains = Helpers.containsIf(mChannelGroups) { item -> item.title == it.title }
            if (contains) { // already exists
                //mChannelGroups?.add(ChannelGroupImpl(title = "${it.title} 2", iconUrl = it.iconUrl, channels = it.channels))
                return@forEach
            }

            mChannelGroups.add(it)
            result.add(it)
        }

        if (result.isNotEmpty()) {
            persistData()
        }

        return result
    }

    override fun exportData(data: String?) {
        // Legacy old-blob import is intentionally dropped (no migrations).
    }

    @JvmStatic
    fun subscribe(subscribe: Boolean, channelId: String, title: String?, iconUrl: String?) {
        val group: ItemGroup = getSubscribedChannelGroup()

        if (subscribe) {
            val realCachedChannel = cachedChannel
            val newChannel = if (channelId == realCachedChannel?.channelId)
                realCachedChannel
            else if (title == null || iconUrl == null) {
                val channelMetadata = YouTubeDataServiceInt.getChannelMetadata(channelId)
                val metadata = channelMetadata?.firstOrNull()
                ItemImpl(channelId, metadata?.title ?: title, metadata?.cardImageUrl ?: iconUrl)
            } else
                ItemImpl(channelId, title, iconUrl)
            group.add(newChannel)
        } else {
            group.remove(channelId)
        }
    }

    fun isSubscribed(channelId: String): Boolean {
        val group: ItemGroup? = findChannelGroupById(SUBSCRIPTIONS_GROUP_ID)

        return group?.contains(channelId) ?: false
    }

    private fun restoreData() {
        val rows = LibraryDatabase.instance(AppService.instance().context).loadGroups(GROUP_KIND)
        mChannelGroups = rows.mapNotNull { GroupJson.fromRow(it) }.toMutableList()
    }

    fun persistData() {
        val rows = mChannelGroups.map { GroupJson.toRow(it) }
        val context = AppService.instance().context
        DatabaseRegistry.executeDeferredWrite {
            LibraryDatabase.instance(context).replaceGroups(GROUP_KIND, rows)
        }
    }

    private fun findOrInitGroup(id: String, title: String): ItemGroup {
        return findChannelGroupById(id) ?: initGroup(id, title)
    }

    private fun initGroup(id: String, title: String): ItemGroup {
        val group = ItemGroupImpl(id, title, null, mutableListOf())
        addChannelGroup(group)

        return group
    }
}