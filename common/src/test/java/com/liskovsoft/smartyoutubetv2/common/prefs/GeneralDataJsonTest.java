package com.liskovsoft.smartyoutubetv2.common.prefs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.content.Context;

import com.liskovsoft.sharedutils.storage.JsonStore;
import com.liskovsoft.sharedutils.storage.StoragePaths;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;
import org.robolectric.util.ReflectionHelpers;

import java.io.File;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, manifest = Config.NONE, application = Application.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
public class GeneralDataJsonTest {
    private Context mContext;
    private File mSettingsFile;

    @Before
    public void setUp() {
        mContext = RuntimeEnvironment.getApplication();
        mSettingsFile = StoragePaths.settingsFile(mContext, "general.json");
        //noinspection ResultOfMethodCallIgnored
        mSettingsFile.delete();
        resetSingleton();
    }

    @After
    public void tearDown() {
        resetSingleton();
        //noinspection ResultOfMethodCallIgnored
        mSettingsFile.delete();
    }

    private static void resetSingleton() {
        ReflectionHelpers.setStaticField(GeneralData.class, "sInstance", null);
    }

    @Test
    public void defaultsWhenNoFile() {
        GeneralData data = GeneralData.instance(mContext);

        assertEquals(GeneralData.EXIT_DOUBLE_BACK, data.getAppExitShortcut());
        assertEquals(GeneralData.EXIT_SINGLE_BACK, data.getPlayerExitShortcut());
        assertEquals(GeneralData.EXIT_SINGLE_BACK, data.getSearchExitShortcut());
        assertTrue(data.isBridgeCheckEnabled());
        assertTrue(data.isFullscreenModeEnabled());
        assertTrue(data.isRemapSToSpeedToggleEnabled());
        assertTrue(data.isFirstUseTooltipEnabled());
        assertEquals(1, data.getLocalDriveBackupFreqDays());
        assertEquals(-1, data.getGDriveBackupFreqDays());
        assertEquals(-1, data.getPlaylistOrder("any"));
        assertTrue(data.getPendingStreams().isEmpty());
        assertNull(data.getSelectedItem(1));
        assertFalse(mSettingsFile.exists());
    }

    @Test
    public void savedSettingsSurviveReload() {
        GeneralData first = GeneralData.instance(mContext);
        first.setAppExitShortcut(GeneralData.EXIT_NONE);
        first.setPlayerExitShortcut(GeneralData.EXIT_DOUBLE_BACK);
        first.setBridgeCheckEnabled(false);
        first.setVersionCode(123);
        first.setPlaylistOrder("pl-1", 4);
        first.setSelectedItem(7, video("sel", "Selected title", "http://img"));
        first.addPendingStream(video("live", "Live title", null));
        first.persistNowSync();

        resetSingleton();
        GeneralData restored = GeneralData.instance(mContext);

        assertEquals(GeneralData.EXIT_NONE, restored.getAppExitShortcut());
        assertEquals(GeneralData.EXIT_DOUBLE_BACK, restored.getPlayerExitShortcut());
        assertFalse(restored.isBridgeCheckEnabled());
        assertEquals(123, restored.getVersionCode());
        assertEquals(4, restored.getPlaylistOrder("pl-1"));

        Video selected = restored.getSelectedItem(7);
        assertEquals("sel", selected.videoId);
        assertEquals("Selected title", selected.title);
        assertEquals("http://img", selected.cardImageUrl);

        assertEquals(1, restored.getPendingStreams().size());
        Video live = restored.getPendingStreams().get(0);
        assertEquals("live", live.videoId);
        assertEquals("Live title", live.title);
    }

    @Test
    public void videoFieldsSurviveJsonRoundTrip() {
        Video video = new Video();
        video.videoId = "v1";
        video.title = "Title";
        video.secondTitle = "Second";
        video.channelId = "channel";
        video.playlistId = "playlist";
        video.badge = "LIVE";
        video.isLive = true;
        video.percentWatched = 42.5f;
        video.sectionId = 5;
        video.setMetadataTitle("Meta title");
        video.setMetadataSecondTitle("Meta second");

        GeneralData first = GeneralData.instance(mContext);
        first.addPendingStream(video);
        first.persistNowSync();

        resetSingleton();
        Video restored = GeneralData.instance(mContext).getPendingStreams().get(0);

        assertEquals("v1", restored.videoId);
        assertEquals("Title", restored.title);
        assertEquals("Second", restored.secondTitle.toString());
        assertEquals("channel", restored.channelId);
        assertEquals("playlist", restored.playlistId);
        assertEquals("LIVE", restored.badge);
        assertTrue(restored.isLive);
        assertEquals(42.5f, restored.percentWatched, 0.001f);
        assertEquals(5, restored.sectionId);
        assertEquals("Meta title", restored.getMetadataTitle());
        assertEquals("Meta second", restored.getMetadataSecondTitle().toString());
    }

    @Test
    public void missingFieldsKeepDefaultsInPartialJson() {
        // Simulates an older/partial settings document.
        JsonStore.write(mSettingsFile, "{\"appExitShortcut\":2,\"playlistOrder\":{\"p\":3}}");

        GeneralData data = GeneralData.instance(mContext);

        assertEquals(2, data.getAppExitShortcut());
        assertEquals(3, data.getPlaylistOrder("p"));
        // Absent fields keep loadDefaults() values.
        assertEquals(GeneralData.EXIT_SINGLE_BACK, data.getPlayerExitShortcut());
        assertTrue(data.isBridgeCheckEnabled());
        assertTrue(data.isFullscreenModeEnabled());
    }

    @Test
    public void brokenJsonFallsBackToDefaults() {
        JsonStore.write(mSettingsFile, "{ definitely not json");

        GeneralData data = GeneralData.instance(mContext);

        assertEquals(GeneralData.EXIT_DOUBLE_BACK, data.getAppExitShortcut());
        assertTrue(data.isBridgeCheckEnabled());
        assertTrue(data.getPendingStreams().isEmpty());
    }

    @Test
    public void nullCollectionsAreReplacedAfterRestore() {
        JsonStore.write(mSettingsFile,
                "{\"playlistOrder\":null,\"pendingStreams\":null,\"selectedItems\":null,\"changelog\":null}");

        GeneralData data = GeneralData.instance(mContext);

        assertEquals(-1, data.getPlaylistOrder("p"));
        assertTrue(data.getPendingStreams().isEmpty());
        assertNull(data.getSelectedItem(1));
        assertTrue(data.getChangelog().isEmpty());
    }

    private static Video video(String videoId, String title, String cardImageUrl) {
        Video video = new Video();
        video.videoId = videoId;
        video.title = title;
        video.cardImageUrl = cardImageUrl;
        return video;
    }
}
