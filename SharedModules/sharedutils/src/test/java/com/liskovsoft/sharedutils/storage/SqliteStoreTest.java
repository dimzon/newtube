package com.liskovsoft.sharedutils.storage;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.io.File;

@RunWith(RobolectricTestRunner.class)
public class SqliteStoreTest {
    private static final int VERSION = 1;

    private static class ItemsStore extends SqliteStore {
        ItemsStore(File file, int version) {
            super(file, version);
        }

        @Override
        protected void onCreate(SQLiteDatabase db) {
            db.execSQL("CREATE TABLE items (name TEXT PRIMARY KEY)");
        }

        @Override
        protected void onRecreate(SQLiteDatabase db) {
            db.execSQL("DROP TABLE IF EXISTS items");
        }

        void put(String name) {
            getWritableDatabase().execSQL("INSERT OR REPLACE INTO items(name) VALUES (?)", new Object[]{name});
        }

        String first() {
            try (Cursor c = getReadableDatabase().rawQuery("SELECT name FROM items ORDER BY name", null)) {
                return c.moveToFirst() ? c.getString(0) : null;
            }
        }

        boolean isOpen() {
            return getWritableDatabase().isOpen();
        }
    }

    private Context mContext;
    private File mFile;
    private ItemsStore mStore;

    @Before
    public void setUp() {
        DatabaseRegistry.resetForTest();
        mContext = RuntimeEnvironment.getApplication();
        mFile = StoragePaths.userDbFile(mContext, "sqlite_store_test.db");
        //noinspection ResultOfMethodCallIgnored
        mFile.delete();
        mStore = new ItemsStore(mFile, VERSION);
    }

    @After
    public void tearDown() {
        mStore.dispose();
        DatabaseRegistry.resetForTest();
        //noinspection ResultOfMethodCallIgnored
        mFile.delete();
    }

    @Test
    public void createsSchemaAndPersistsData() {
        mStore.put("alpha");

        assertEquals("alpha", mStore.first());
        assertTrue(mFile.exists());
    }

    @Test
    public void closeForBackupLeavesSingleDbFileAndReopensLazily() {
        mStore.put("alpha");

        mStore.closeForBackup();

        File wal = new File(mFile.getParentFile(), mFile.getName() + "-wal");
        File shm = new File(mFile.getParentFile(), mFile.getName() + "-shm");
        assertEquals(false, wal.exists());
        assertEquals(false, shm.exists());

        // A query after closeForBackup lazily reopens the database.
        assertEquals("alpha", mStore.first());
        assertTrue(mStore.isOpen());
    }

    @Test
    public void reopenAfterBackupReopens() {
        mStore.put("alpha");
        mStore.closeForBackup();

        mStore.reopenAfterBackup();

        assertTrue(mStore.isOpen());
        assertEquals("alpha", mStore.first());
    }

    @Test
    public void versionMismatchRecreatesSchema() {
        mStore.put("alpha");
        mStore.dispose();

        ItemsStore upgraded = new ItemsStore(mFile, VERSION + 1);
        try {
            // Old rows are dropped on schema mismatch (no migrations).
            assertEquals(null, upgraded.first());
            upgraded.put("beta");
            assertEquals("beta", upgraded.first());
        } finally {
            upgraded.dispose();
        }
    }

    @Test
    public void registersInDatabaseRegistry() {
        mStore.put("alpha");

        DatabaseRegistry.closeAll();
        DatabaseRegistry.reopenAll();

        assertEquals("alpha", mStore.first());
    }
}
