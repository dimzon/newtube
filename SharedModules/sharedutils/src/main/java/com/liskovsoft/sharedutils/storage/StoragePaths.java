package com.liskovsoft.sharedutils.storage;

import android.content.Context;

import java.io.File;

/**
 * Storage layout for NewTube.
 *
 * <p>Everything the backuper needs lives under {@code files/userdata/} (settings JSON and SQLite
 * user data). Caches ({@code cacheDir}), downloads ({@code files/downloads}) and secrets
 * ({@code files/secure}) live outside that folder and are never backed up.
 *
 * <p>All names are new: legacy ad-hoc files ({@code app_prefs/*}, {@code global_prefs/*},
 * {@code databases/video_history.db}, {@code feed_snapshots/*}, {@code *.tsv}, etc.) are ignored.
 */
public final class StoragePaths {
    private static final String DIR_USERDATA = "userdata";
    private static final String DIR_SETTINGS = "settings";
    private static final String DIR_DB = "db";
    private static final String DIR_SECURE = "secure";
    private static final String DIR_DOWNLOADS = "downloads";

    private StoragePaths() {
        // NOP
    }

    public static File userDataDir(Context context) {
        return new File(appFilesDir(context), DIR_USERDATA);
    }

    public static File settingsDir(Context context) {
        return new File(userDataDir(context), DIR_SETTINGS);
    }

    public static File settingsFile(Context context, String name) {
        return new File(settingsDir(context), name);
    }

    public static File userDbDir(Context context) {
        return new File(userDataDir(context), DIR_DB);
    }

    public static File userDbFile(Context context, String name) {
        return new File(userDbDir(context), name);
    }

    public static File secureDir(Context context) {
        return new File(appFilesDir(context), DIR_SECURE);
    }

    public static File secureFile(Context context, String name) {
        return new File(secureDir(context), name);
    }

    public static File downloadsDir(Context context) {
        return new File(appFilesDir(context), DIR_DOWNLOADS);
    }

    public static File downloadDbFile(Context context, String name) {
        return new File(downloadsDir(context), name);
    }

    public static File cacheDbFile(Context context, String name) {
        return new File(appCacheDir(context), name);
    }

    private static File appFilesDir(Context context) {
        return context.getApplicationContext().getFilesDir();
    }

    private static File appCacheDir(Context context) {
        return context.getApplicationContext().getCacheDir();
    }
}
