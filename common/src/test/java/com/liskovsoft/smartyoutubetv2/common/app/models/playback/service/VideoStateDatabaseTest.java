package com.liskovsoft.smartyoutubetv2.common.app.models.playback.service;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.content.Context;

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

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, manifest = Config.NONE, application = Application.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
public class VideoStateDatabaseTest {
    private Context context;
    private VideoStateDatabase database;

    @Before
    public void setUp() {
        context = RuntimeEnvironment.getApplication();
        context.deleteDatabase(VideoStateDatabase.DB_NAME);
        database = new VideoStateDatabase(context);
    }

    @After
    public void tearDown() {
        database.close();
        context.deleteDatabase(VideoStateDatabase.DB_NAME);
    }

    @Test
    public void roundTripsStateFieldsAndHistoryFlag() {
        Video video = new Video();
        video.id = 42;
        video.category = "category";
        video.title = "Title";
        video.secondTitle = "Second title";
        video.videoId = "video-id";
        video.playlistId = "playlist-id";
        video.channelId = "channel-id";
        video.bgImageUrl = "bg-url";
        video.cardImageUrl = "card-url";
        video.playlistParams = "playlist-params";
        video.sectionId = 3;
        video.reloadPageKey = "reload-key";
        video.itemType = 7;
        video.previewUrl = "preview-url";
        video.setMetadataTitle("metadata-title");
        video.setMetadataSecondTitle("metadata-second-title");
        video.badge = "Mix";
        video.isLive = true;
        video.channelGroupId = "channel-group";
        video.searchQuery = "query";

        database.save("alice", Collections.singletonList(
                new State(video, 12_345, 100_000, 1.25f, 777L)), true);

        database.close();
        database = new VideoStateDatabase(context);

        List<State> loaded = database.loadStates("alice");
        assertEquals(1, loaded.size());
        State state = loaded.get(0);
        assertEquals(12_345, state.positionMs);
        assertEquals(100_000, state.durationMs);
        assertEquals(1.25f, state.speed, 0.0001f);
        assertEquals(777L, state.timestamp);
        assertEquals(12.345f, state.video.percentWatched, 0.001f);

        Video restored = state.video;
        assertEquals(42, restored.id);
        assertEquals("category", restored.category);
        assertEquals("Title", restored.title);
        assertEquals("Second title", restored.secondTitle);
        assertEquals("video-id", restored.videoId);
        assertEquals("playlist-id", restored.playlistId);
        assertEquals("channel-id", restored.channelId);
        assertEquals("bg-url", restored.bgImageUrl);
        assertEquals("card-url", restored.cardImageUrl);
        assertEquals("playlist-params", restored.playlistParams);
        assertEquals(3, restored.sectionId);
        assertEquals("reload-key", restored.reloadPageKey);
        assertEquals(7, restored.itemType);
        assertEquals("preview-url", restored.previewUrl);
        assertEquals("metadata-title", restored.getMetadataTitle());
        assertEquals("metadata-second-title", restored.getMetadataSecondTitle().toString());
        assertEquals("Mix", restored.badge);
        assertTrue(restored.isLive);
        assertEquals("channel-group", restored.channelGroupId);
        assertEquals("query", restored.searchQuery);
        assertTrue(database.loadHistoryBroken("alice"));
    }

    @Test
    public void profilesAreIsolatedAndSnapshotsReplacePreviousRows() {
        Video a = video("a");
        Video b = video("b");
        Video c = video("c");

        database.save("alice", Arrays.asList(new State(a, 100), new State(b, 200)), true);
        database.save("bob", Collections.singletonList(new State(c, 300)), false);

        List<State> alice = database.loadStates("alice");
        assertEquals(2, alice.size());
        assertEquals("a", alice.get(0).video.videoId);
        assertEquals("b", alice.get(1).video.videoId);

        database.save("alice", Collections.singletonList(new State(b, 250)), false);

        alice = database.loadStates("alice");
        assertEquals(1, alice.size());
        assertEquals("b", alice.get(0).video.videoId);
        assertEquals(250, alice.get(0).positionMs);
        assertFalse(database.loadHistoryBroken("alice"));

        List<State> bob = database.loadStates("bob");
        assertEquals(1, bob.size());
        assertEquals("c", bob.get(0).video.videoId);
        assertEquals(300, bob.get(0).positionMs);
        assertFalse(database.loadHistoryBroken("bob"));
    }

    @Test
    public void loadingUnknownProfileReturnsEmptyHistoryAndMissingValues() {
        assertTrue(database.loadStates("nobody").isEmpty());
        assertFalse(database.loadHistoryBroken("nobody"));
    }

    private static Video video(String id) {
        Video video = new Video();
        video.videoId = id;
        return video;
    }
}
