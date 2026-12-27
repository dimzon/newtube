package com.liskovsoft.youtubeapi.search

import com.liskovsoft.sharedutils.storage.LibraryDatabase
import com.liskovsoft.youtubeapi.app.AppService

/**
 * Search history tags. Stored in the shared library SQLite database (no profiles).
 */
internal object SearchTagStorage {
    private const val MAX_TAGS = 50

    private fun db(): LibraryDatabase = LibraryDatabase.instance(AppService.instance().context)

    @JvmStatic
    val tags: List<String>
        get() = db().loadSearchTags(MAX_TAGS)

    @JvmStatic
    fun saveTag(tag: String?) {
        if (tag == null) {
            return
        }

        val db = db()
        db.saveSearchTag(tag, System.currentTimeMillis())
        db.trimSearchTags(MAX_TAGS)
    }

    @JvmStatic
    fun removeTag(tag: String?) {
        if (tag == null) {
            return
        }

        db().deleteSearchTag(tag)
    }

    @JvmStatic
    fun clear() {
        db().clearSearchTags()
    }
}
