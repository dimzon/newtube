package com.liskovsoft.sharedutils.storage;

import android.database.sqlite.SQLiteDatabase;

import java.io.File;

/**
 * SQLite database stored at an explicit path.
 *
 * <p>Android's {@code SQLiteOpenHelper} always writes under {@code databases/}, which is outside
 * the single backup folder; this store opens a file by path (e.g. {@code files/userdata/db/} or a
 * cache dir) and manages the schema version in {@code PRAGMA user_version}. Like
 * {@code SQLiteOpenHelper} it has no migrations: a schema version mismatch calls
 * {@link #onRecreate(SQLiteDatabase)} (drop tables) and then {@link #onCreate(SQLiteDatabase)}.
 *
 * <p>Registered in {@link DatabaseRegistry} on creation; after {@link #closeForBackup()} any
 * query lazily reopens the file.
 */
public abstract class SqliteStore implements AppDatabase {
    private final File mFile;
    private final int mVersion;
    private SQLiteDatabase mDb;

    protected SqliteStore(File file, int version) {
        mFile = file;
        mVersion = version;
        DatabaseRegistry.register(this);
    }

    public File getFile() {
        return mFile;
    }

    public SQLiteDatabase getWritableDatabase() {
        DatabaseRegistry.awaitAccessAllowed();
        synchronized (this) {
            return openLocked();
        }
    }

    public SQLiteDatabase getReadableDatabase() {
        DatabaseRegistry.awaitAccessAllowed();
        synchronized (this) {
            return openLocked();
        }
    }

    private SQLiteDatabase openLocked() {
        if (mDb != null && mDb.isOpen()) {
            return mDb;
        }

        File parent = mFile.getParentFile();
        if (parent != null && !parent.exists()) {
            //noinspection ResultOfMethodCallIgnored
            parent.mkdirs();
        }

        SQLiteDatabase db = SQLiteDatabase.openDatabase(mFile.getPath(), null,
                SQLiteDatabase.OPEN_READWRITE | SQLiteDatabase.CREATE_IF_NECESSARY);

        try {
            int version = db.getVersion();

            if (version != mVersion) {
                db.beginTransaction();
                try {
                    if (version != 0) {
                        onRecreate(db);
                    }

                    onCreate(db);
                    db.setVersion(mVersion);
                    db.setTransactionSuccessful();
                } finally {
                    db.endTransaction();
                }
            }
        } catch (RuntimeException e) {
            // Don't leak the open handle on a failed open.
            try {
                db.close();
            } catch (Exception ignored) {
                // NOP
            }
            throw e;
        }

        mDb = db;
        return db;
    }

    protected abstract void onCreate(SQLiteDatabase db);

    /**
     * Drops all tables of an outdated schema (no migrations); {@link #onCreate(SQLiteDatabase)}
     * runs right after.
     */
    protected void onRecreate(SQLiteDatabase db) {
        // NOP
    }

    /** Merges the WAL into the main database file so a file copy sees all committed rows. */
    public synchronized void checkpoint() {
        if (mDb != null && mDb.isOpen()) {
            try {
                mDb.execSQL("PRAGMA wal_checkpoint(TRUNCATE)");
            } catch (Exception ignored) {
                // NOP
            }
        }
    }

    @Override
    public synchronized void closeForBackup() {
        if (mDb != null) {
            try {
                if (mDb.isOpen()) {
                    try {
                        mDb.execSQL("PRAGMA wal_checkpoint(TRUNCATE)");
                    } catch (Exception ignored) {
                        // NOP
                    }
                    mDb.close();
                }
            } catch (Exception ignored) {
                // NOP
            }
            mDb = null;
        }
    }

    @Override
    public synchronized void reopenAfterBackup() {
        if (mDb == null || !mDb.isOpen()) {
            openLocked();
        }
    }

    /** Closes the store and removes it from the backup registry (for tests/disposal). */
    public synchronized void dispose() {
        closeForBackup();
        DatabaseRegistry.unregister(this);
    }
}
