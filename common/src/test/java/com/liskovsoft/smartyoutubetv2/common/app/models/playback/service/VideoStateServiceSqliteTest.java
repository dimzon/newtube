package com.liskovsoft.smartyoutubetv2.common.app.models.playback.service;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.content.Context;

import com.liskovsoft.sharedutils.storage.DatabaseRegistry;
import com.liskovsoft.sharedutils.storage.StoragePaths;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.VideoStateService.State;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;
import org.robolectric.shadows.ShadowLooper;

import java.io.File;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, manifest = Config.NONE, application = Application.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
public class VideoStateServiceSqliteTest {
    private Context context;

    @Before
    public void setUp() {
        DatabaseRegistry.resetForTest();
        context = RuntimeEnvironment.getApplication();
        VideoStateService.resetForTest();
        dbFile().delete();
    }

    @After
    public void tearDown() {
        VideoStateService.resetForTest();
        dbFile().delete();
        DatabaseRegistry.resetForTest();
    }

    private File dbFile() {
        return StoragePaths.userDbFile(context, VideoStateDatabase.DB_NAME);
    }

    @Test
    public void savedStateSurvivesServiceRecreationThroughDatabase() {
        Video video = new Video();
        video.videoId = "saved-video";
        video.title = "Saved title";

        VideoStateService first = VideoStateService.instance(context);
        first.save(new State(video, 45_678, 600_000, 1.5f));
        first.setHistoryBroken(true);
        first.persistNow();
        ShadowLooper.idleMainLooper();

        VideoStateService.resetForTest();
        assertTrue(dbFile().exists());
        VideoStateService second = VideoStateService.instance(context);

        assertEquals(1, second.getStates().size());
        State restored = second.getByVideoId("saved-video");
        assertNotNull(restored);
        assertEquals("Saved title", restored.video.title);
        assertEquals(45_678, restored.positionMs);
        assertEquals(600_000, restored.durationMs);
        assertEquals(1.5f, restored.speed, 0.0001f);
        assertEquals(7.613f, restored.video.percentWatched, 0.001f);
        assertTrue(second.isHistoryBroken());
    }
}
