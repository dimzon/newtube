package com.liskovsoft.sharedutils.storage;

import androidx.annotation.Nullable;

import com.liskovsoft.sharedutils.helpers.FileHelpers;
import com.liskovsoft.sharedutils.mylogger.Log;

import java.io.File;

/**
 * Atomic JSON file read/write: the payload is written to {@code <name>.tmp} and renamed over the
 * target, so a crash never leaves a half-written file.
 */
public final class JsonStore {
    private static final String TAG = JsonStore.class.getSimpleName();

    private JsonStore() {
        // NOP
    }

    @Nullable
    public static String read(File file) {
        if (file == null || !file.exists()) {
            return null;
        }

        String data = FileHelpers.getFileContents(file);
        return data != null && !data.isEmpty() ? data : null;
    }

    /**
     * Reads JSON into an existing instance. Returns null when the file is missing/empty; parse
     * errors are thrown so the caller can fall back to defaults.
     */
    @Nullable
    public static <T> T readInto(File file, T existing) {
        String json = read(file);
        if (json == null) {
            return null;
        }

        return JsonUtils.fromJsonInto(json, existing);
    }

    public static synchronized boolean write(File file, String json) {
        if (file == null || json == null) {
            return false;
        }

        File parent = file.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs() && !parent.exists()) {
            Log.w(TAG, "Cannot create dir %s", parent.getAbsolutePath());
            return false;
        }

        File temp = new File(parent, file.getName() + ".tmp");
        try {
            FileHelpers.stringToFile(json, temp);

            if (!temp.exists()) {
                Log.w(TAG, "Temp file was not written: %s", temp.getAbsolutePath());
                return false;
            }

            if (temp.renameTo(file)) {
                return true;
            }

            // Some file systems refuse to rename over an existing file.
            if (file.exists() && !file.delete()) {
                Log.w(TAG, "Cannot replace %s", file.getAbsolutePath());
                return false;
            }

            return temp.renameTo(file);
        } catch (Exception e) {
            Log.w(TAG, "write %s failed: %s", file.getName(), e.getMessage());
            return false;
        } finally {
            if (temp.exists()) {
                //noinspection ResultOfMethodCallIgnored
                temp.delete();
            }
        }
    }

    public static boolean writeJson(File file, Object value) {
        return write(file, JsonUtils.toJson(value));
    }
}
