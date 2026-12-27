package com.liskovsoft.sharedutils.storage;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import java.util.ArrayList;
import java.util.List;

/**
 * User library storage: channel/playlist groups, blocked channels, search tags.
 * File: {@code files/userdata/db/library.db} (device-wide, no profiles).
 */
public class LibraryDatabase extends SqliteStore {
    public static final String DB_NAME = "library.db";
    private static final int DB_VERSION = 1;
    /**
     * Name-only blocks have no channelId. The legacy table key is channel_id NOT NULL, so they
     * are stored under a synthetic key and mapped back to null on load.
     */
    private static final String NAME_ONLY_PREFIX = "name-only:";

    private static final String TABLE_SEARCH_TAGS = "search_tags";
    private static final String TABLE_BLOCKED_CHANNELS = "blocked_channels";
    private static final String TABLE_GROUPS = "groups";

    private static volatile LibraryDatabase sInstance;

    public static final class GroupRow {
        public String id;
        public String title;
        public String iconUrl;
        public String badge;
        public String itemsJson;
    }

    public static LibraryDatabase instance(Context context) {
        if (sInstance == null) {
            synchronized (LibraryDatabase.class) {
                if (sInstance == null) {
                    sInstance = new LibraryDatabase(context.getApplicationContext());
                }
            }
        }

        return sInstance;
    }

    public static synchronized void resetForTest() {
        if (sInstance != null) {
            sInstance.dispose();
            sInstance = null;
        }
    }

    public LibraryDatabase(Context context) {
        super(StoragePaths.userDbFile(context, DB_NAME), DB_VERSION);
    }

    @Override
    protected void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE " + TABLE_SEARCH_TAGS + " ("
                + "tag TEXT PRIMARY KEY NOT NULL, used_at INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE " + TABLE_BLOCKED_CHANNELS + " ("
                + "channel_id TEXT PRIMARY KEY NOT NULL, channel_name TEXT, added_at INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE " + TABLE_GROUPS + " ("
                + "kind TEXT NOT NULL, id TEXT NOT NULL, title TEXT, icon_url TEXT, badge TEXT, "
                + "ord INTEGER NOT NULL, items_json TEXT, PRIMARY KEY (kind, id))");
    }

    @Override
    protected void onRecreate(SQLiteDatabase db) {
        db.execSQL("DROP TABLE IF EXISTS " + TABLE_SEARCH_TAGS);
        db.execSQL("DROP TABLE IF EXISTS " + TABLE_BLOCKED_CHANNELS);
        db.execSQL("DROP TABLE IF EXISTS " + TABLE_GROUPS);
    }

    // ---- search tags ----

    public synchronized List<String> loadSearchTags(int limit) {
        List<String> result = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query(TABLE_SEARCH_TAGS, new String[]{"tag"},
                null, null, null, null, "used_at DESC", limit > 0 ? String.valueOf(limit) : null)) {
            while (c.moveToNext()) {
                result.add(c.getString(0));
            }
        }
        return result;
    }

    public synchronized void saveSearchTag(String tag, long usedAt) {
        if (tag == null) {
            return;
        }
        ContentValues values = new ContentValues();
        values.put("tag", tag);
        values.put("used_at", usedAt);
        getWritableDatabase().insertWithOnConflict(TABLE_SEARCH_TAGS, null, values,
                SQLiteDatabase.CONFLICT_REPLACE);
    }

    public synchronized void deleteSearchTag(String tag) {
        if (tag == null) {
            return;
        }
        getWritableDatabase().delete(TABLE_SEARCH_TAGS, "tag=?", new String[]{tag});
    }

    public synchronized void clearSearchTags() {
        getWritableDatabase().delete(TABLE_SEARCH_TAGS, null, null);
    }

    public synchronized void trimSearchTags(int maxEntries) {
        if (maxEntries <= 0) {
            clearSearchTags();
            return;
        }
        getWritableDatabase().execSQL("DELETE FROM " + TABLE_SEARCH_TAGS + " WHERE tag NOT IN ("
                + "SELECT tag FROM " + TABLE_SEARCH_TAGS + " ORDER BY used_at DESC LIMIT ?)",
                new Object[]{maxEntries});
    }

    // ---- blocked channels ----

    public synchronized List<String[]> loadBlockedChannels() {
        List<String[]> result = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query(TABLE_BLOCKED_CHANNELS,
                new String[]{"channel_id", "channel_name"}, null, null, null, null, "added_at DESC")) {
            while (c.moveToNext()) {
                String key = c.getString(0);
                String channelId = key != null && key.startsWith(NAME_ONLY_PREFIX) ? null : key;
                result.add(new String[]{channelId, c.getString(1)});
            }
        }
        return result;
    }

    public synchronized void addBlockedChannel(String channelId, String channelName, long addedAt) {
        if (channelId == null && channelName == null) {
            return;
        }
        ContentValues values = new ContentValues();
        values.put("channel_id", blockedChannelKey(channelId, channelName));
        values.put("channel_name", channelName);
        values.put("added_at", addedAt);
        getWritableDatabase().insertWithOnConflict(TABLE_BLOCKED_CHANNELS, null, values,
                SQLiteDatabase.CONFLICT_REPLACE);
    }

    public synchronized void removeBlockedChannel(String channelId, String channelName) {
        if (channelId != null) {
            getWritableDatabase().delete(TABLE_BLOCKED_CHANNELS, "channel_id=?", new String[]{channelId});
        }
        if (channelName != null) {
            getWritableDatabase().delete(TABLE_BLOCKED_CHANNELS, "channel_name=?", new String[]{channelName});
        }
    }

    public synchronized void replaceBlockedChannels(List<String[]> channels) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete(TABLE_BLOCKED_CHANNELS, null, null);
            if (channels != null) {
                long now = System.currentTimeMillis();
                ContentValues values = new ContentValues();
                int index = 0;
                for (String[] channel : channels) {
                    if (channel == null || (channel[0] == null && channel[1] == null)) {
                        continue;
                    }
                    values.clear();
                    values.put("channel_id", blockedChannelKey(channel[0], channel[1]));
                    values.put("channel_name", channel[1]);
                    values.put("added_at", now - index++);
                    db.insertWithOnConflict(TABLE_BLOCKED_CHANNELS, null, values,
                            SQLiteDatabase.CONFLICT_REPLACE);
                }
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public synchronized void clearBlockedChannels() {
        getWritableDatabase().delete(TABLE_BLOCKED_CHANNELS, null, null);
    }

    private static String blockedChannelKey(String channelId, String channelName) {
        if (channelId != null && !channelId.isEmpty()) {
            return channelId;
        }
        return NAME_ONLY_PREFIX + (channelName != null ? channelName : "");
    }

    // ---- groups (channel groups / playlist groups) ----

    public synchronized List<GroupRow> loadGroups(String kind) {
        List<GroupRow> result = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query(TABLE_GROUPS,
                new String[]{"id", "title", "icon_url", "badge", "items_json"},
                "kind=?", new String[]{kind}, null, null, "ord ASC")) {
            while (c.moveToNext()) {
                GroupRow row = new GroupRow();
                row.id = c.getString(0);
                row.title = c.getString(1);
                row.iconUrl = c.getString(2);
                row.badge = c.getString(3);
                row.itemsJson = c.getString(4);
                result.add(row);
            }
        }
        return result;
    }

    public synchronized void replaceGroups(String kind, List<GroupRow> rows) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete(TABLE_GROUPS, "kind=?", new String[]{kind});
            if (rows != null) {
                ContentValues values = new ContentValues();
                int ord = 0;
                for (GroupRow row : rows) {
                    if (row == null || row.id == null) {
                        continue;
                    }
                    values.clear();
                    values.put("kind", kind);
                    values.put("id", row.id);
                    values.put("title", row.title);
                    values.put("icon_url", row.iconUrl);
                    values.put("badge", row.badge);
                    values.put("ord", ord++);
                    values.put("items_json", row.itemsJson);
                    db.insertWithOnConflict(TABLE_GROUPS, null, values, SQLiteDatabase.CONFLICT_REPLACE);
                }
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }
}
