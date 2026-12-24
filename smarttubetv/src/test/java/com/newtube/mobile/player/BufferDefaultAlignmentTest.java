package com.newtube.mobile.player;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.Application;

import com.liskovsoft.sharedutils.storage.JsonStore;
import com.liskovsoft.sharedutils.storage.StoragePaths;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.OptionCategory;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerData;
import com.liskovsoft.smartyoutubetv2.common.utils.AppDialogUtil;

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

/**
 * The one-time MEDIUM -> HIGH "Video buffer" default alignment (Media3PlayerInitializer): the v2
 * pass for installs the debounced v1 left on MEDIUM, the ordering that keeps a flag from outliving
 * its value, and the user-choice marker the settings radio records. The flags live in player.json
 * next to videoBufferType.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, manifest = Config.NONE, application = Application.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
public class BufferDefaultAlignmentTest {
    private Application app;
    private File settingsFile;
    private PlayerData playerData;

    @Before
    public void setUp() {
        app = RuntimeEnvironment.getApplication();
        settingsFile = StoragePaths.settingsFile(app, "player.json");
        //noinspection ResultOfMethodCallIgnored
        settingsFile.delete();
        resetSingleton();
        playerData = PlayerData.instance(app);
    }

    @After
    public void tearDown() {
        resetSingleton();
        //noinspection ResultOfMethodCallIgnored
        settingsFile.delete();
    }

    @Test
    public void installStuckOnMediumByTheV1DebounceIsAlignedOnceMore() {
        // The owner's Pixel 9: v1 flag written at first install, PlayerData still MEDIUM.
        writeAndReload("{\"videoBufferType\":" + PlayerData.BUFFER_MEDIUM
                + ",\"bufferDefaultAligned\":true}");

        new Media3PlayerInitializer(app);

        assertEquals(PlayerData.BUFFER_HIGH, playerData.getVideoBufferType());
        assertTrue(playerData.isBufferDefaultAligned());
        assertTrue(playerData.isBufferDefaultAlignedV2());

        // Done for good: a later MEDIUM (however it got there) is left alone.
        playerData.setVideoBufferType(PlayerData.BUFFER_MEDIUM);
        new Media3PlayerInitializer(app);
        assertEquals(PlayerData.BUFFER_MEDIUM, playerData.getVideoBufferType());
    }

    @Test
    public void flagIsOnlyWrittenAfterTheValueItVouchesForIsPersisted() {
        writeAndReload("{\"videoBufferType\":" + PlayerData.BUFFER_MEDIUM
                + ",\"bufferDefaultAligned\":true}");

        new Media3PlayerInitializer(app);

        // Re-read the document from disk: the aligned value and both flags are in it together.
        resetSingleton();
        PlayerData restored = PlayerData.instance(app);
        assertEquals(PlayerData.BUFFER_HIGH, restored.getVideoBufferType());
        assertTrue(restored.isBufferDefaultAligned());
        assertTrue(restored.isBufferDefaultAlignedV2());
    }

    @Test
    public void freshInstallSetsBothPassesAtOnce() {
        assertEquals(PlayerData.BUFFER_MEDIUM, playerData.getVideoBufferType());

        new Media3PlayerInitializer(app);

        assertEquals(PlayerData.BUFFER_HIGH, playerData.getVideoBufferType());
        assertTrue(playerData.isBufferDefaultAligned());
        assertTrue(playerData.isBufferDefaultAlignedV2());
    }

    @Test
    public void otherPresetsAreNeverTouched() {
        writeAndReload("{\"videoBufferType\":" + PlayerData.BUFFER_LOW
                + ",\"bufferDefaultAligned\":true}");

        new Media3PlayerInitializer(app);

        assertEquals(PlayerData.BUFFER_LOW, playerData.getVideoBufferType());
        assertTrue(playerData.isBufferDefaultAlignedV2());
    }

    @Test
    public void settingsPickOfMediumIsRememberedAndNeverOverridden() {
        // v2 has not run yet: the user opens Settings before the first video on this build.
        writeAndReload("{\"videoBufferType\":" + PlayerData.BUFFER_HIGH
                + ",\"bufferDefaultAligned\":true}");

        OptionCategory buffer = AppDialogUtil.createVideoBufferCategory(app);
        buffer.options.get(1).onSelect(true); // LOW, MEDIUM, HIGH, HIGHEST
        assertEquals(PlayerData.BUFFER_MEDIUM, playerData.getVideoBufferType());
        assertTrue(playerData.isBufferUserChosen());
        resetSingleton();
        PlayerData restored = PlayerData.instance(app);
        assertEquals(PlayerData.BUFFER_MEDIUM, restored.getVideoBufferType());
        assertTrue(restored.isBufferUserChosen());

        new Media3PlayerInitializer(app);

        assertEquals(PlayerData.BUFFER_MEDIUM, restored.getVideoBufferType());
        assertTrue(restored.isBufferDefaultAlignedV2());
    }

    @Test
    public void programmaticBufferChangesDoNotCountAsAUserChoice() {
        // The OOM fallbacks call the plain setter.
        playerData.setVideoBufferType(PlayerData.BUFFER_MEDIUM);
        assertFalse(playerData.isBufferUserChosen());
    }

    private void writeAndReload(String json) {
        JsonStore.write(settingsFile, json);
        resetSingleton();
        playerData = PlayerData.instance(app);
    }

    private static void resetSingleton() {
        ReflectionHelpers.setStaticField(PlayerData.class, "sInstance", null);
    }
}
