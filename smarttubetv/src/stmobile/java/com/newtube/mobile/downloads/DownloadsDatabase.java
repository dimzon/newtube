package com.newtube.mobile.downloads;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import com.liskovsoft.sharedutils.storage.SqliteStore;
import com.liskovsoft.sharedutils.storage.StoragePaths;

import java.util.ArrayList;
import java.util.List;

/**
 * Downloads registry storage (SQLite). Lives next to the downloaded media files under
 * {@code files/downloads/} and is not part of the backup.
 */
final class DownloadsDatabase extends SqliteStore {
    private static final String FILE_NAME = "registry.db";
    private static final int VERSION = 1;
    private static final String TABLE = "downloads";

    DownloadsDatabase(Context context) {
        super(StoragePaths.downloadDbFile(context, FILE_NAME), VERSION);
    }

    @Override
    protected void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE " + TABLE + " ("
                + "id TEXT PRIMARY KEY NOT NULL, ord INTEGER NOT NULL, json TEXT NOT NULL)");
    }

    @Override
    protected void onRecreate(SQLiteDatabase db) {
        db.execSQL("DROP TABLE IF EXISTS " + TABLE);
    }

    synchronized List<String> loadAll() {
        List<String> result = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query(TABLE, new String[]{"json"},
                null, null, null, null, "ord ASC")) {
            while (c.moveToNext()) {
                result.add(c.getString(0));
            }
        }
        return result;
    }

    synchronized void replaceAll(List<String> ids, List<String> jsons) {
        if (ids == null || jsons == null || ids.size() != jsons.size()) {
            return;
        }
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete(TABLE, null, null);
            ContentValues values = new ContentValues();
            for (int i = 0; i < ids.size(); i++) {
                values.clear();
                values.put("id", ids.get(i));
                values.put("ord", i);
                values.put("json", jsons.get(i));
                db.insertWithOnConflict(TABLE, null, values, SQLiteDatabase.CONFLICT_REPLACE);
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }
}
