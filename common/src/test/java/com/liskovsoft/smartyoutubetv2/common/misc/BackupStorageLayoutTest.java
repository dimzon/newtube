package com.liskovsoft.smartyoutubetv2.common.misc;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.content.Context;

import com.liskovsoft.sharedutils.prefs.GlobalPreferences;
import com.liskovsoft.sharedutils.storage.JsonStore;
import com.liskovsoft.sharedutils.storage.StoragePaths;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;

import java.io.File;

/**
 * The manual backup copies only files/userdata/ (settings JSON + user databases) and the archive
 * root is "userdata/". Secrets, downloads, caches and shared_prefs stay out.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, manifest = Config.NONE, application = Application.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
public class BackupStorageLayoutTest {
    private Context mContext;
    private File mTargetDir;
    private File mZipFile;

    @Before
    public void setUp() {
        mContext = RuntimeEnvironment.getApplication();
        GlobalPreferences.instance(mContext);
        mTargetDir = new File(mContext.getFilesDir(), "backup-layout-target");
        mZipFile = new File(mContext.getCacheDir(), "backup-layout.zip");
        delete(mTargetDir);
        delete(mZipFile);
    }

    @After
    public void tearDown() {
        delete(mTargetDir);
        delete(mZipFile);
    }

    @Test
    public void backupToDirCopiesOnlyUserdata() {
        File settings = StoragePaths.settingsFile(mContext, "backup-layout.json");
        assertTrue(JsonStore.write(settings, "{\"schema\":1}"));
        assertTrue(JsonStore.write(StoragePaths.secureFile(mContext, "accounts.json"), "{}"));
        assertTrue(JsonStore.write(StoragePaths.downloadDbFile(mContext, "registry.db"), "db"));
        mContext.getSharedPreferences("newtube_migrations", Context.MODE_PRIVATE)
                .edit().putBoolean("flag", true).commit();

        BackupAndRestoreManager manager = new BackupAndRestoreManager(mContext);
        manager.backupToDir(mTargetDir);

        assertTrue(new File(mTargetDir, "userdata/settings/backup-layout.json").isFile());
        assertFalse(new File(mTargetDir, "secure").exists());
        assertFalse(new File(mTargetDir, "downloads").exists());
        assertFalse(new File(mTargetDir, "shared_prefs").exists());
    }

    @Test
    public void archiveRootIsUserdata() {
        File settings = StoragePaths.settingsFile(mContext, "backup-layout.json");
        assertTrue(JsonStore.write(settings, "{\"schema\":1}"));

        ZipHelper2.zipDirectory(StoragePaths.userDataDir(mContext), mZipFile);

        assertTrue(ZipHelper2.hasRootDir(mZipFile, "userdata"));
    }

    private static void delete(File file) {
        if (file == null || !file.exists()) {
            return;
        }
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) {
                delete(child);
            }
        }
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }
}
