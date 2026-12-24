package com.newtube.mobile.ui.common;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.content.Context;

import com.liskovsoft.sharedutils.storage.JsonStore;
import com.liskovsoft.sharedutils.storage.StoragePaths;
import com.newtube.mobile.ui.playback.PlayerGesturePrefs;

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
public class MobileJsonSettingsTest {
    private Context mContext;

    @Before
    public void setUp() {
        mContext = RuntimeEnvironment.getApplication();
        for (String name : new String[]{"font.json", "gestures.json", "theme.json"}) {
            //noinspection ResultOfMethodCallIgnored
            StoragePaths.settingsFile(mContext, name).delete();
        }
    }

    @After
    public void tearDown() {
        FontMode.set(mContext, FontMode.SYSTEM);
        PlayerGesturePrefs.setLevelSwipesOn(mContext, true);
        PlayerGesturePrefs.setSeekSwipeOn(mContext, true);
        ThemeMode.setPureBlack(mContext, false);
        ThemeMode.setAccentHue(mContext, AccentPalette.DEFAULT_HUE);
    }

    @Test
    public void fontModeRoundTrip() {
        FontMode.init(mContext);
        assertEquals(FontMode.SYSTEM, FontMode.get());

        FontMode.set(mContext, FontMode.PLAY);
        File file = StoragePaths.settingsFile(mContext, "font.json");
        assertTrue(file.isFile());
        assertTrue(JsonStore.read(file).contains("\"mode\":1"));

        ReflectionHelpers.setStaticField(FontMode.class, "sMode", FontMode.SYSTEM);
        FontMode.init(mContext);
        assertEquals(FontMode.PLAY, FontMode.get());
    }

    @Test
    public void gesturePrefsDefaultOnAndPersist() {
        assertTrue(PlayerGesturePrefs.isLevelSwipesOn(mContext));
        assertTrue(PlayerGesturePrefs.isSeekSwipeOn(mContext));

        PlayerGesturePrefs.setLevelSwipesOn(mContext, false);
        PlayerGesturePrefs.setSeekSwipeOn(mContext, false);

        assertFalse(PlayerGesturePrefs.isLevelSwipesOn(mContext));
        assertFalse(PlayerGesturePrefs.isSeekSwipeOn(mContext));
        assertTrue(StoragePaths.settingsFile(mContext, "gestures.json").isFile());
    }

    @Test
    public void themeModePersistsModePureBlackAndAccent() {
        ReflectionHelpers.setStaticField(ThemeMode.class, "sMode", ThemeMode.SYSTEM);
        ReflectionHelpers.setStaticField(ThemeMode.class, "sPureBlack", false);
        ReflectionHelpers.setStaticField(ThemeMode.class, "sAccentHue", AccentPalette.DEFAULT_HUE);

        ThemeMode.init((Application) mContext, true); // existing install without file -> DARK
        assertEquals(ThemeMode.DARK, ThemeMode.get());
        File file = StoragePaths.settingsFile(mContext, "theme.json");
        assertTrue(file.isFile());

        ThemeMode.set(mContext, ThemeMode.LIGHT);
        ThemeMode.setPureBlack(mContext, true);
        ThemeMode.setAccentHue(mContext, 220);
        String raw = JsonStore.read(file);
        assertTrue(raw.contains("\"mode\":1"));
        assertTrue(raw.contains("\"pureBlack\":true"));
        assertTrue(raw.contains("\"accentHue\":220"));

        ReflectionHelpers.setStaticField(ThemeMode.class, "sMode", ThemeMode.SYSTEM);
        ReflectionHelpers.setStaticField(ThemeMode.class, "sPureBlack", false);
        ReflectionHelpers.setStaticField(ThemeMode.class, "sAccentHue", AccentPalette.DEFAULT_HUE);
        ThemeMode.init((Application) mContext, false);
        assertEquals(ThemeMode.LIGHT, ThemeMode.get());
        assertTrue(ThemeMode.isPureBlack());
        assertEquals(220, ThemeMode.getAccentHue());
    }
}
