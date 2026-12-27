package com.liskovsoft.sharedutils.storage;

import com.liskovsoft.sharedutils.mylogger.Log;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * Registry of all SQLite stores. The backuper calls {@link #beginExclusiveAccess()},
 * {@link #closeAll()} before copying the {@code files/userdata} folder and
 * {@link #reopenAll()} + {@link #endExclusiveAccess()} afterwards.
 */
public final class DatabaseRegistry {
    private static final String TAG = DatabaseRegistry.class.getSimpleName();
    private static final Set<AppDatabase> sDatabases = new LinkedHashSet<>();
    private static final ExecutorService sWriteExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "DatabaseRegistryWriter");
        thread.setDaemon(true);
        return thread;
    });
    private static boolean sSuspended;

    private DatabaseRegistry() {
        // NOP
    }

    public static synchronized void register(AppDatabase db) {
        if (db != null) {
            sDatabases.add(db);
        }
    }

    public static synchronized void unregister(AppDatabase db) {
        sDatabases.remove(db);
    }

    /**
     * Queues a storage write on a single background thread so UI code never does SQLite I/O.
     */
    public static void executeDeferredWrite(Runnable action) {
        if (action == null) {
            return;
        }
        try {
            sWriteExecutor.execute(() -> {
                try {
                    action.run();
                } catch (Exception | LinkageError e) {
                    Log.w(TAG, "deferred write failed: %s", e);
                }
            });
        } catch (Exception e) {
            Log.w(TAG, "executeDeferredWrite: %s", e);
        }
    }

    /** Waits for all queued deferred writes (used before backup/restore). */
    public static void flushDeferredWrites() {
        if (Thread.currentThread().getName().equals("DatabaseRegistryWriter")) {
            return;
        }
        try {
            Future<?> barrier = sWriteExecutor.submit(() -> { });
            barrier.get(30, TimeUnit.SECONDS);
        } catch (Exception e) {
            Log.w(TAG, "flushDeferredWrites: %s", e);
        }
    }

    /** Blocks new SQLite opens while backup/restore is copying files. */
    public static synchronized void beginExclusiveAccess() {
        while (sSuspended) {
            try {
                DatabaseRegistry.class.wait();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
        sSuspended = true;
    }

    public static synchronized void endExclusiveAccess() {
        sSuspended = false;
        DatabaseRegistry.class.notifyAll();
    }

    public static synchronized void awaitAccessAllowed() {
        while (sSuspended) {
            try {
                DatabaseRegistry.class.wait();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    public static synchronized boolean isAccessSuspended() {
        return sSuspended;
    }

    public static void closeAll() {
        for (AppDatabase db : snapshot()) {
            try {
                if (db instanceof SqliteStore) {
                    ((SqliteStore) db).checkpoint();
                }
                db.closeForBackup();
            } catch (Exception e) {
                Log.w(TAG, "closeAll: %s", e.getMessage());
            }
        }
    }

    /** Flushes WAL files of all open stores (e.g. before Android's automatic backup). */
    public static void checkpointAll() {
        for (AppDatabase db : snapshot()) {
            try {
                if (db instanceof SqliteStore) {
                    ((SqliteStore) db).checkpoint();
                }
            } catch (Exception e) {
                Log.w(TAG, "checkpointAll: %s", e.getMessage());
            }
        }
    }

    public static void reopenAll() {
        for (AppDatabase db : snapshot()) {
            try {
                db.reopenAfterBackup();
            } catch (Exception e) {
                Log.w(TAG, "reopenAll: %s", e.getMessage());
            }
        }
    }

    public static synchronized void resetForTest() {
        sDatabases.clear();
    }

    private static synchronized List<AppDatabase> snapshot() {
        return new ArrayList<>(sDatabases);
    }
}
