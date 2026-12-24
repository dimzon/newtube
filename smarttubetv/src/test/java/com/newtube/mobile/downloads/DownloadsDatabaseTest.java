package com.newtube.mobile.downloads;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.content.Context;

import com.liskovsoft.sharedutils.storage.DatabaseRegistry;
import com.liskovsoft.sharedutils.storage.JsonUtils;
import com.liskovsoft.sharedutils.storage.StoragePaths;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, manifest = Config.NONE, application = Application.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
public class DownloadsDatabaseTest {
    private DownloadsDatabase mDb;

    @Before
    public void setUp() {
        DatabaseRegistry.resetForTest();
        Context context = RuntimeEnvironment.getApplication();
        //noinspection ResultOfMethodCallIgnored
        StoragePaths.downloadDbFile(context, "registry.db").delete();
        mDb = new DownloadsDatabase(context);
    }

    @After
    public void tearDown() {
        mDb.dispose();
    }

    @Test
    public void itemsRoundTripThroughSqliteAndJson() {
        DownloadItem item = new DownloadItem("id1", "vid1", "Title", "Author",
                "http://thumb", DownloadOption.KIND_VIDEO, "720p", "22", null, 1234L);
        item.state = DownloadItem.STATE_DONE;
        item.outputUri = "content://out";
        item.fileName = "video.mp4";
        item.bytesDone = 100;
        item.bytesTotal = 200;
        String json = JsonUtils.toJson(item);

        mDb.replaceAll(Collections.singletonList(item.id), Collections.singletonList(json));

        List<String> loaded = mDb.loadAll();
        assertEquals(1, loaded.size());
        DownloadItem restored = JsonUtils.fromJson(loaded.get(0), DownloadItem.class);
        assertEquals("id1", restored.id);
        assertEquals("vid1", restored.videoId);
        assertEquals("Title", restored.title);
        assertEquals("Author", restored.author);
        assertEquals(DownloadOption.KIND_VIDEO, restored.kind);
        assertEquals("720p", restored.qualityLabel);
        assertEquals(DownloadItem.STATE_DONE, restored.state);
        assertEquals("content://out", restored.outputUri);
        assertEquals(1234L, restored.createdAt);

        mDb.replaceAll(Arrays.asList("a", "b"), Arrays.asList("{\"id\":\"a\"}", "{\"id\":\"b\"}"));
        assertEquals(Arrays.asList("{\"id\":\"a\"}", "{\"id\":\"b\"}"), mDb.loadAll());
    }

    @Test
    public void registryDbLivesInDownloadsFolder() {
        Context context = RuntimeEnvironment.getApplication();
        assertTrue(StoragePaths.downloadDbFile(context, "registry.db").getParentFile()
                .getName().equals("downloads"));
    }
}
