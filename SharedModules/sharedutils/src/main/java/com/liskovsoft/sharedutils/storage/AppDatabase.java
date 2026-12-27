package com.liskovsoft.sharedutils.storage;

/**
 * SQLite store that can be closed around a backup/restore and reopened afterwards.
 */
public interface AppDatabase {
    /** Closes the database handle (checkpointing WAL) so files on disk are complete. */
    void closeForBackup();

    /** Reopens the database (may also happen lazily on the next query). */
    void reopenAfterBackup();
}
