package com.liskovsoft.smartyoutubetv2.common.prefs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.content.Context;

import com.liskovsoft.sharedutils.prefs.GlobalPreferences;
import com.liskovsoft.sharedutils.storage.JsonStore;
import com.liskovsoft.sharedutils.storage.StoragePaths;
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager;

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
 * Round-trip checks for the migrated JSON settings files: every store lives under
 * files/userdata/settings/, survives a reload with its fields, and falls back on broken JSON.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, manifest = Config.NONE, application = Application.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
public class JsonPrefsRoundTripTest {
    private static final String[] SETTINGS_FILES = {
            "global.json", "search.json", "main_ui.json", "player_tweaks.json", "player.json",
            "sponsor_block.json", "dearrow.json", "vot.json"
    };

    private Context mContext;

    @Before
    public void setUp() {
        mContext = RuntimeEnvironment.getApplication();
        resetSingletons();
        for (String name : SETTINGS_FILES) {
            //noinspection ResultOfMethodCallIgnored
            StoragePaths.settingsFile(mContext, name).delete();
        }
        //noinspection ResultOfMethodCallIgnored
        StoragePaths.secureFile(mContext, "accounts.json").delete();
    }

    @After
    public void tearDown() {
        resetSingletons();
    }

    @Test
    public void searchDataRoundTrip() {
        SearchData data = SearchData.instance(mContext);
        data.setSearchHistoryDisabled(true);
        data.setTrendingSearchesEnabled(false);
        data.setSpeechRecognizerType(SearchData.SPEECH_RECOGNIZER_GOTEV);

        resetSingleton(SearchData.class);
        SearchData restored = SearchData.instance(mContext);

        assertTrue(restored.isSearchHistoryDisabled());
        assertFalse(restored.isTrendingSearchesEnabled());
        assertEquals(SearchData.SPEECH_RECOGNIZER_GOTEV, restored.getSpeechRecognizerType());
        assertTrue(StoragePaths.settingsFile(mContext, "search.json").exists());
    }

    @Test
    public void mainUiDataRoundTrip() {
        MainUIData data = MainUIData.instance(mContext);
        data.setCardMultilineTitleEnabled(true);
        data.setThumbQuality(3);
        data.setChannelCategorySorting(MainUIData.CHANNEL_SORTING_NAME);
        data.persistNowSync();

        resetSingleton(MainUIData.class);
        MainUIData restored = MainUIData.instance(mContext);

        assertTrue(restored.isCardMultilineTitleEnabled());
        assertEquals(3, restored.getThumbQuality());
        assertEquals(MainUIData.CHANNEL_SORTING_NAME, restored.getChannelCategorySorting());
    }

    @Test
    public void playerTweaksDataRoundTrip() {
        PlayerTweaksData data = PlayerTweaksData.instance(mContext);
        data.setAmlogicFixEnabled(true);
        data.setTextureViewEnabled(true);
        data.setSWDecoderForced(true);
        data.persistNowSync();

        resetSingleton(PlayerTweaksData.class);
        PlayerTweaksData restored = PlayerTweaksData.instance(mContext);

        assertTrue(restored.isAmlogicFixEnabled());
        assertTrue(restored.isTextureViewEnabled());
        assertTrue(restored.isSWDecoderForced());
    }

    @Test
    public void playerDataRoundTrip() {
        PlayerData data = PlayerData.instance(mContext);
        data.setVideoBufferType(PlayerData.BUFFER_LOW);
        data.setVideoBufferTypeByUser(mContext, PlayerData.BUFFER_HIGH);
        data.setUiHideTimeoutSec(7);
        data.persistNowSync();

        resetSingleton(PlayerData.class);
        PlayerData restored = PlayerData.instance(mContext);

        assertEquals(PlayerData.BUFFER_HIGH, restored.getVideoBufferType());
        assertTrue(restored.isBufferUserChosen());
        assertEquals(7, restored.getUiHideTimeoutSec());
    }

    @Test
    public void playerDataBrokenJsonResetsBufferFlags() {
        JsonStore.write(StoragePaths.settingsFile(mContext, "player.json"),
                "{\"bufferDefaultAligned\":true,\"bufferDefaultAlignedV2\":true,\"bufferUserChosen\":true, broken");

        PlayerData data = PlayerData.instance(mContext);

        assertFalse(data.isBufferDefaultAligned());
        assertFalse(data.isBufferDefaultAlignedV2());
        assertFalse(data.isBufferUserChosen());
        assertEquals(PlayerData.BUFFER_MEDIUM, data.getVideoBufferType());
    }

    @Test
    public void sponsorBlockDataRoundTrip() {
        SponsorBlockData data = SponsorBlockData.instance(mContext);
        data.setSponsorBlockEnabled(false);
        data.setDontSkipSegmentAgainEnabled(true);
        data.setAction("sponsor", 3);
        data.persistNowSync();

        resetSingleton(SponsorBlockData.class);
        SponsorBlockData restored = SponsorBlockData.instance(mContext);

        assertFalse(restored.isSponsorBlockEnabled());
        assertTrue(restored.isDontSkipSegmentAgainEnabled());
        assertEquals(3, restored.getAction("sponsor"));
    }

    @Test
    public void deArrowDataRoundTrip() {
        DeArrowData data = DeArrowData.instance(mContext);
        data.setDeArrowEnabled(true);
        data.setReplaceTitlesEnabled(true);
        data.setReplaceThumbnailsEnabled(false);
        data.persistNowSync();

        resetSingleton(DeArrowData.class);
        DeArrowData restored = DeArrowData.instance(mContext);

        assertTrue(restored.isDeArrowEnabled());
        assertTrue(restored.isReplaceTitlesEnabled());
        assertFalse(restored.isReplaceThumbnailsEnabled());
        assertTrue(StoragePaths.settingsFile(mContext, "dearrow.json").exists());
    }

    @Test
    public void globalPreferencesRoundTrip() {
        GlobalPreferences prefs = GlobalPreferences.instance(mContext);
        prefs.setPreferredLanguage("ru");
        prefs.setPreferredCountry("RU");
        prefs.setFakeSniEnabled(false);
        prefs.setContentBlockAltServerEnabled(true);
        prefs.set24HourLocaleEnabled(true);
        prefs.setChannelsServiceEnabled(false);
        prefs.setWinnerSourceHint("ANDROID_VR");

        ReflectionHelpers.setStaticField(GlobalPreferences.class, "sInstance", null);
        GlobalPreferences restored = GlobalPreferences.instance(mContext);

        assertEquals("ru", restored.getPreferredLanguage());
        assertEquals("RU", restored.getPreferredCountry());
        assertFalse(restored.isFakeSniEnabled());
        assertTrue(restored.isContentBlockAltServerEnabled());
        assertTrue(restored.is24HourLocaleEnabled());
        assertFalse(restored.isChannelsServiceEnabled());
        assertEquals("ANDROID_VR", restored.getWinnerSourceHint());
        assertTrue(StoragePaths.settingsFile(mContext, "global.json").exists());
    }

    @Test
    public void brokenGlobalPreferencesFallBackToDefaults() {
        JsonStore.write(StoragePaths.settingsFile(mContext, "global.json"), "{ not json");

        GlobalPreferences prefs = GlobalPreferences.instance(mContext);

        assertTrue(prefs.isFakeSniEnabled());
        assertTrue(prefs.isChannelsServiceEnabled());
        assertEquals(GlobalPreferences.PLAYLIST_TYPE_RECOMMENDATIONS, prefs.getRecommendedPlaylistType());
    }

    @Test
    public void accountsDataUsesSecureEnvelopeAndReloads() {
        AccountsData data = AccountsData.instance(mContext);
        assertFalse(data.isSelectAccountOnBootEnabled());
        data.selectAccountOnBoot(true);

        File file = StoragePaths.secureFile(mContext, "accounts.json");
        String raw = JsonStore.read(file);
        assertTrue(raw.contains("\"is_encrypted\":false"));
        assertTrue(raw.contains("\"selectAccountOnBoot\":true"));

        resetSingleton(AccountsData.class);
        AccountsData restored = AccountsData.instance(mContext);
        assertTrue(restored.isSelectAccountOnBootEnabled());
    }

    @Test
    public void votDataKeepsSettingsAndTokenSeparated() {
        VotData data = VotData.instance(mContext);
        data.setAutoTranslateEnabled(true);
        data.setOriginalVolumePercent(15);
        data.setTranslationVolumePercent(120);
        data.setOAuthToken(" token-123 ");
        data.setOAuthAccountIfTokenMatches("token-123", "id-1", "Yandex User");

        resetSingleton(VotData.class);
        VotData restored = VotData.instance(mContext);

        assertTrue(restored.isAutoTranslateEnabled());
        assertEquals(15, restored.getOriginalVolumePercent());
        assertEquals(120, restored.getTranslationVolumePercent());
        assertEquals("token-123", restored.getOAuthToken());
        assertEquals("id-1", restored.getOAuthAccountId());
        assertEquals("Yandex User", restored.getOAuthAccountName());

        String settingsRaw = JsonStore.read(StoragePaths.settingsFile(mContext, "vot.json"));
        assertFalse(settingsRaw.contains("token-123"));
        String secureRaw = JsonStore.read(StoragePaths.secureFile(mContext, "accounts.json"));
        assertTrue(secureRaw.contains("\"is_encrypted\":false"));
        assertTrue(secureRaw.contains("\"token-123\""));
        assertTrue(secureRaw.contains("\"vot\""));
    }

    private void resetSingletons() {
        resetSingleton(SearchData.class);
        resetSingleton(MainUIData.class);
        resetSingleton(PlayerTweaksData.class);
        resetSingleton(PlayerData.class);
        resetSingleton(SponsorBlockData.class);
        resetSingleton(DeArrowData.class);
        resetSingleton(AccountsData.class);
        resetSingleton(VotData.class);
        ReflectionHelpers.setStaticField(GlobalPreferences.class, "sInstance", null);
        ReflectionHelpers.setStaticField(MediaServiceManager.class, "sInstance", null);
    }

    private static void resetSingleton(Class<?> clazz) {
        ReflectionHelpers.setStaticField(clazz, "sInstance", null);
    }
}
