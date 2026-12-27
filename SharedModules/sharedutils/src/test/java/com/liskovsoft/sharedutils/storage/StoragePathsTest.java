package com.liskovsoft.sharedutils.storage;

import static org.junit.Assert.assertEquals;

import android.content.Context;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.io.File;

@RunWith(RobolectricTestRunner.class)
public class StoragePathsTest {
    @Test
    public void layoutPlacesBackupDataUnderUserData() {
        Context context = RuntimeEnvironment.getApplication();
        File filesDir = context.getFilesDir();
        File cacheDir = context.getCacheDir();

        assertPath(new File(filesDir, "userdata"), StoragePaths.userDataDir(context));
        assertPath(new File(filesDir, "userdata/settings"), StoragePaths.settingsDir(context));
        assertPath(new File(filesDir, "userdata/settings/general.json"),
                StoragePaths.settingsFile(context, "general.json"));
        assertPath(new File(filesDir, "userdata/db"), StoragePaths.userDbDir(context));
        assertPath(new File(filesDir, "userdata/db/history.db"),
                StoragePaths.userDbFile(context, "history.db"));
        assertPath(new File(filesDir, "secure"), StoragePaths.secureDir(context));
        assertPath(new File(filesDir, "secure/accounts.json"),
                StoragePaths.secureFile(context, "accounts.json"));
        assertPath(new File(filesDir, "downloads"), StoragePaths.downloadsDir(context));
        assertPath(new File(filesDir, "downloads/registry.db"),
                StoragePaths.downloadDbFile(context, "registry.db"));
        assertPath(new File(cacheDir, "cache.db"), StoragePaths.cacheDbFile(context, "cache.db"));
    }

    private static void assertPath(File expected, File actual) {
        assertEquals(expected.getAbsolutePath(), actual.getAbsolutePath());
    }
}
