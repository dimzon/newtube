package com.newtube.mobile.ui.common;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import com.liskovsoft.sharedutils.storage.SqliteStore;
import com.liskovsoft.sharedutils.storage.StoragePaths;

import java.util.ArrayList;
import java.util.List;

/**
 * Disposable cache database: feed snapshots, channel avatar mappings and small device-local
 * key/value state (learned network measurements, route verdicts, bot-wall/identity snapshots).
 * Lives in the app's cache dir (never backed up).
 */
public final class CacheDatabase extends SqliteStore {
    private static final String FILE_NAME = "cache.db";
    private static final int VERSION = 2;

    private static final String TABLE_FEED = "feed_snapshots";
    private static final String TABLE_AVATARS = "channel_avatars";
    private static final String TABLE_VIDEO_CHANNELS = "video_channels";
    private static final String TABLE_KV = "kv_state";

    private static volatile CacheDatabase sInstance;

    public static CacheDatabase instance(Context context) {
        if (sInstance == null) {
            synchronized (CacheDatabase.class) {
                if (sInstance == null) {
                    sInstance = new CacheDatabase(context.getApplicationContext());
                }
            }
        }
        return sInstance;
    }

    static synchronized void resetForTest() {
        if (sInstance != null) {
            sInstance.dispose();
            sInstance = null;
        }
    }

    private CacheDatabase(Context context) {
        super(StoragePaths.cacheDbFile(context, FILE_NAME), VERSION);
    }

    @Override
    protected void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE " + TABLE_FEED + " ("
                + "section_id INTEGER PRIMARY KEY NOT NULL, json TEXT NOT NULL, updated_at INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE " + TABLE_AVATARS + " ("
                + "channel_id TEXT PRIMARY KEY NOT NULL, avatar_url TEXT, saved_at INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE " + TABLE_VIDEO_CHANNELS + " ("
                + "video_id TEXT PRIMARY KEY NOT NULL, channel_id TEXT NOT NULL)");
        db.execSQL("CREATE TABLE " + TABLE_KV + " ("
                + "state_key TEXT PRIMARY KEY NOT NULL, state_value TEXT)");
    }

    @Override
    protected void onRecreate(SQLiteDatabase db) {
        db.execSQL("DROP TABLE IF EXISTS " + TABLE_FEED);
        db.execSQL("DROP TABLE IF EXISTS " + TABLE_AVATARS);
        db.execSQL("DROP TABLE IF EXISTS " + TABLE_VIDEO_CHANNELS);
        db.execSQL("DROP TABLE IF EXISTS " + TABLE_KV);
    }

    public synchronized String getValue(String key) {
        if (key == null) {
            return null;
        }
        try (Cursor c = getReadableDatabase().query(TABLE_KV, new String[]{"state_value"},
                "state_key=?", new String[]{key}, null, null, null)) {
            return c.moveToFirst() ? c.getString(0) : null;
        }
    }

    public synchronized long getLongValue(String key, long defaultValue) {
        String value = getValue(key);
        if (value == null) {
            return defaultValue;
        }
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    public synchronized void putValue(String key, String value) {
        if (key == null) {
            return;
        }
        ContentValues values = new ContentValues();
        values.put("state_key", key);
        values.put("state_value", value);
        getWritableDatabase().insertWithOnConflict(TABLE_KV, null, values, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public synchronized void putLongValue(String key, long value) {
        putValue(key, String.valueOf(value));
    }

    public synchronized void removeValue(String key) {
        if (key == null) {
            return;
        }
        getWritableDatabase().delete(TABLE_KV, "state_key=?", new String[]{key});
    }

    synchronized void saveFeedSnapshot(int sectionId, String json) {
        ContentValues values = new ContentValues();
        values.put("section_id", sectionId);
        values.put("json", json);
        values.put("updated_at", System.currentTimeMillis());
        getWritableDatabase().insertWithOnConflict(TABLE_FEED, null, values, SQLiteDatabase.CONFLICT_REPLACE);
    }

    synchronized String loadFeedSnapshot(int sectionId) {
        try (Cursor c = getReadableDatabase().query(TABLE_FEED, new String[]{"json"},
                "section_id=?", new String[]{String.valueOf(sectionId)}, null, null, null)) {
            return c.moveToFirst() ? c.getString(0) : null;
        }
    }

    synchronized void clearFeedSnapshots() {
        getWritableDatabase().delete(TABLE_FEED, null, null);
    }

    synchronized List<String[]> loadChannelAvatars() {
        List<String[]> result = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query(TABLE_AVATARS,
                new String[]{"channel_id", "avatar_url", "saved_at"}, null, null, null, null, "rowid ASC")) {
            while (c.moveToNext()) {
                result.add(new String[]{c.getString(0), c.getString(1), c.getString(2)});
            }
        }
        return result;
    }

    synchronized List<String[]> loadVideoChannels() {
        List<String[]> result = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query(TABLE_VIDEO_CHANNELS,
                new String[]{"video_id", "channel_id"}, null, null, null, null, "rowid ASC")) {
            while (c.moveToNext()) {
                result.add(new String[]{c.getString(0), c.getString(1)});
            }
        }
        return result;
    }

    synchronized void replaceChannelAvatars(List<String[]> avatars, List<String[]> videos) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete(TABLE_AVATARS, null, null);
            db.delete(TABLE_VIDEO_CHANNELS, null, null);

            if (avatars != null) {
                ContentValues values = new ContentValues();
                for (String[] row : avatars) {
                    if (row == null || row[0] == null) {
                        continue;
                    }
                    values.clear();
                    values.put("channel_id", row[0]);
                    values.put("avatar_url", row[1]);
                    values.put("saved_at", parseLong(row[2]));
                    db.insertWithOnConflict(TABLE_AVATARS, null, values, SQLiteDatabase.CONFLICT_REPLACE);
                }
            }

            if (videos != null) {
                ContentValues values = new ContentValues();
                for (String[] row : videos) {
                    if (row == null || row[0] == null) {
                        continue;
                    }
                    values.clear();
                    values.put("video_id", row[0]);
                    values.put("channel_id", row[1] != null ? row[1] : "");
                    db.insertWithOnConflict(TABLE_VIDEO_CHANNELS, null, values, SQLiteDatabase.CONFLICT_REPLACE);
                }
            }

            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    private static long parseLong(String value) {
        try {
            return value != null ? Long.parseLong(value) : 0;
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
