package com.liskovsoft.smartyoutubetv2.common.prefs;

import android.annotation.SuppressLint;
import android.content.Context;

import androidx.annotation.Keep;

import com.google.gson.annotations.Expose;
import com.google.gson.annotations.SerializedName;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.sharedutils.prefs.GlobalPreferences;
import com.liskovsoft.sharedutils.storage.JsonStore;
import com.liskovsoft.sharedutils.storage.StoragePaths;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;
import com.liskovsoft.youtubeapi.service.internal.MediaServiceData;

import java.io.File;

@Keep
public class PlayerTweaksData {
    private static final String TAG = PlayerTweaksData.class.getSimpleName();
    private static final String SETTINGS_FILE = "player_tweaks.json";
    public static final int PLAYER_DATA_SOURCE_DEFAULT = 0;
    public static final int PLAYER_DATA_SOURCE_OKHTTP = 1;
    public static final int PLAYER_DATA_SOURCE_CRONET = 2;
    public static final int PLAYER_BUTTON_VIDEO_ZOOM = 1;
    public static final int PLAYER_BUTTON_SEARCH = 1 << 1;
    public static final int PLAYER_BUTTON_PIP = 1 << 2;
    //public static final int PLAYER_BUTTON_SCREEN_OFF = 1 << 3;
    public static final int PLAYER_BUTTON_PLAYBACK_QUEUE = 1 << 4;
    public static final int PLAYER_BUTTON_VIDEO_SPEED = 1 << 5;
    public static final int PLAYER_BUTTON_VIDEO_STATS = 1 << 6;
    public static final int PLAYER_BUTTON_OPEN_CHANNEL = 1 << 7;
    public static final int PLAYER_BUTTON_SUBTITLES = 1 << 8;
    public static final int PLAYER_BUTTON_SUBSCRIBE = 1 << 9;
    public static final int PLAYER_BUTTON_LIKE = 1 << 10;
    public static final int PLAYER_BUTTON_DISLIKE = 1 << 11;
    public static final int PLAYER_BUTTON_ADD_TO_PLAYLIST = 1 << 12;
    public static final int PLAYER_BUTTON_PLAY_PAUSE = 1 << 13;
    public static final int PLAYER_BUTTON_REPEAT_MODE = 1 << 14;
    public static final int PLAYER_BUTTON_NEXT = 1 << 15;
    public static final int PLAYER_BUTTON_PREVIOUS = 1 << 16;
    public static final int PLAYER_BUTTON_HIGH_QUALITY = 1 << 17;
    public static final int PLAYER_BUTTON_VIDEO_INFO = 1 << 18;
    public static final int PLAYER_BUTTON_SHARE = 1 << 19;
    public static final int PLAYER_BUTTON_SEEK_INTERVAL = 1 << 20;
    public static final int PLAYER_BUTTON_CONTENT_BLOCK = 1 << 21;
    public static final int PLAYER_BUTTON_CHAT = 1 << 22;
    public static final int PLAYER_BUTTON_VIDEO_ROTATE = 1 << 23;
    public static final int PLAYER_BUTTON_SCREEN_DIMMING = 1 << 24;
    public static final int PLAYER_BUTTON_SOUND_OFF = 1 << 25;
    public static final int PLAYER_BUTTON_AFR = 1 << 26;
    public static final int PLAYER_BUTTON_VIDEO_FLIP = 1 << 27;
    public static final int PLAYER_BUTTON_DEFAULT = PLAYER_BUTTON_SEARCH | PLAYER_BUTTON_PIP | PLAYER_BUTTON_SCREEN_DIMMING | PLAYER_BUTTON_VIDEO_SPEED |
            PLAYER_BUTTON_VIDEO_STATS | PLAYER_BUTTON_OPEN_CHANNEL | PLAYER_BUTTON_SUBTITLES | PLAYER_BUTTON_SUBSCRIBE |
            PLAYER_BUTTON_LIKE | PLAYER_BUTTON_DISLIKE | PLAYER_BUTTON_ADD_TO_PLAYLIST | PLAYER_BUTTON_PLAY_PAUSE |
            PLAYER_BUTTON_REPEAT_MODE | PLAYER_BUTTON_NEXT | PLAYER_BUTTON_PREVIOUS | PLAYER_BUTTON_HIGH_QUALITY |
            PLAYER_BUTTON_VIDEO_INFO | PLAYER_BUTTON_CHAT;
    @SuppressLint("StaticFieldLeak")
    private static PlayerTweaksData sInstance;
    private final Context mContext;
    private final File mFile;
    @Expose
    @SerializedName("schema")
    private int mSchema = 1;
    @Expose @SerializedName("amlogicFixEnabled") private boolean mIsAmlogicFixEnabled;
    @Expose @SerializedName("amazonFrameDropFixEnabled") private boolean mIsAmazonFrameDropFixEnabled;
    @Expose @SerializedName("sonyFrameDropFixEnabled") private boolean mIsSonyFrameDropFixEnabled;
    @Expose @SerializedName("snapToVsyncDisabled") private boolean mIsSnapToVsyncDisabled;
    @Expose @SerializedName("profileLevelCheckSkipped") private boolean mIsProfileLevelCheckSkipped;
    @Expose @SerializedName("swDecoderForced") private boolean mIsSWDecoderForced;
    @Expose @SerializedName("textureViewEnabled") private boolean mIsTextureViewEnabled;
    @Expose @SerializedName("setOutputSurfaceWorkaroundEnabled") private boolean mIsSetOutputSurfaceWorkaroundEnabled;
    @Expose @SerializedName("audioSyncFixEnabled") private boolean mIsAudioSyncFixEnabled;
    @Expose @SerializedName("keepFinishedActivityEnabled") private boolean mIsKeepFinishedActivityEnabled;
    @Expose @SerializedName("hlsStreamsForced") private boolean mIsHlsStreamsForced;
    @Expose @SerializedName("dashUrlStreamsForced") private boolean mIsDashUrlStreamsForced;
    @Expose @SerializedName("playbackNotificationsDisabled") private boolean mIsPlaybackNotificationsDisabled;
    @Expose @SerializedName("tunneledPlaybackEnabled") private boolean mIsTunneledPlaybackEnabled;
    @Expose @SerializedName("playerButtons") private int mPlayerButtons;
    @Expose @SerializedName("altPresetsEnabled") private boolean mIsAltPresetsEnabled;
    @Expose @SerializedName("rememberPositionOfShortVideosEnabled") private boolean mIsRememberPositionOfShortVideosEnabled;
    @Expose @SerializedName("rememberPositionOfLiveVideosEnabled") private boolean mIsRememberPositionOfLiveVideosEnabled;
    @Expose @SerializedName("suggestionsDisabled") private boolean mIsSuggestionsDisabled;
    @Expose @SerializedName("avcOverVp9Preferred") private boolean mIsAvcOverVp9Preferred;
    @Expose @SerializedName("chatPlacedLeft") private boolean mIsChatPlacedLeft;
    @Expose @SerializedName("commentsPlacedLeft") private boolean mIsCommentsPlacedLeft;
    @Expose @SerializedName("realChannelIconEnabled") private boolean mIsRealChannelIconEnabled;
    @Expose @SerializedName("pixelRatio") private float mPixelRatio;
    @Expose @SerializedName("qualityInfoBitrateEnabled") private boolean mIsQualityInfoBitrateEnabled;
    @Expose @SerializedName("audioTimeStretchingEnabled") private boolean mIsAudioTimeStretchingEnabled;
    @Expose @SerializedName("speedButtonOldBehaviorEnabled") private boolean mIsSpeedButtonOldBehaviorEnabled;
    @Expose @SerializedName("buttonLongClickEnabled") private boolean mIsButtonLongClickEnabled;
    @Expose @SerializedName("longSpeedListEnabled") private boolean mIsLongSpeedListEnabled;
    @Expose @SerializedName("extraLongSpeedListEnabled") private boolean mIsExtraLongSpeedListEnabled;
    @Expose @SerializedName("playerDataSource") private int mPlayerDataSource;
    @Expose @SerializedName("unlockAllFormats") private boolean mUnlockAllFormats;
    @Expose @SerializedName("bufferOnStreamsDisabled") private boolean mIsBufferOnStreamsDisabled;
    @Expose @SerializedName("sectionPlaylistEnabled") private boolean mIsSectionPlaylistEnabled;
    @Expose @SerializedName("uiAnimationsEnabled") private boolean mIsUIAnimationsEnabled;
    @Expose @SerializedName("likesCounterEnabled") private boolean mIsLikesCounterEnabled;
    // NEWTUBE(ryd-opt-in): Return YouTube Dislike is a third-party host that learns every video
    // you open, so asking it is opt-in (off by default); the likes counter above stays on.
    @Expose @SerializedName("returnYouTubeDislikeEnabled") private boolean mIsReturnYouTubeDislikeEnabled;
    @Expose @SerializedName("chapterNotificationEnabled") private boolean mIsChapterNotificationEnabled;
    @Expose @SerializedName("playerUiOnNextEnabled") private boolean mIsPlayerUiOnNextEnabled;
    @Expose @SerializedName("playerAutoVolumeEnabled") private boolean mIsPlayerAutoVolumeEnabled;
    @Expose @SerializedName("syncRowButtonIndexEnabled") private boolean mIsSyncRowButtonIndexEnabled;
    @Expose @SerializedName("unsafeAudioFormatsEnabled") private boolean mIsUnsafeAudioFormatsEnabled;
    @Expose @SerializedName("loopShortsEnabled") private boolean mIsLoopShortsEnabled;
    @Expose @SerializedName("quickSkipShortsEnabled") private boolean mIsQuickSkipShortsEnabled;
    @Expose @SerializedName("quickSkipShortsAltEnabled") private boolean mIsQuickSkipShortsAltEnabled;
    @Expose @SerializedName("quickSkipVideosEnabled") private boolean mIsQuickSkipVideosEnabled;
    @Expose @SerializedName("quickSkipVideosAltEnabled") private boolean mIsQuickSkipVideosAltEnabled;
    @Expose @SerializedName("oculusQuestFixEnabled") private boolean mIsOculusQuestFixEnabled;
    @Expose @SerializedName("audioFocusEnabled") private boolean mIsAudioFocusEnabled;
    @Expose @SerializedName("networkErrorFixingDisabled") private boolean mIsNetworkErrorFixingDisabled;
    @Expose @SerializedName("dontResizeVideoToFitDialogEnabled") private boolean mIsDontResizeVideoToFitDialogEnabled;
    @Expose @SerializedName("suggestionsHorizontallyScrolled") private boolean mIsSuggestionsHorizontallyScrolled;
    @Expose @SerializedName("queueRespectsPlaybackMode") private boolean mIsQueueRespectsPlaybackMode;
    private final Runnable mPersistDataInt = this::persistDataInt;

    private PlayerTweaksData(Context context) {
        mContext = context.getApplicationContext();
        mFile = StoragePaths.settingsFile(mContext, SETTINGS_FILE);
        restoreData();
    }

    public static PlayerTweaksData instance(Context context) {
        if (sInstance == null) {
            sInstance = new PlayerTweaksData(context.getApplicationContext());
        }

        return sInstance;
    }

    public boolean isAmlogicFixEnabled() {
        return mIsAmlogicFixEnabled;
    }

    public void setAmlogicFixEnabled(boolean enable) {
        mIsAmlogicFixEnabled = enable;
        persistData();
    }

    public boolean isAmazonFrameDropFixEnabled() {
        return mIsAmazonFrameDropFixEnabled;
    }

    public void setAmazonFrameDropFixEnabled(boolean enable) {
        mIsAmazonFrameDropFixEnabled = enable;
        persistData();
    }

    public boolean isSonyFrameDropFixEnabled() {
        return mIsSonyFrameDropFixEnabled;
    }

    public void setSonyFrameDropFixEnabled(boolean enable) {
        mIsSonyFrameDropFixEnabled = enable;
        persistData();
    }

    public boolean isSnappingToVsyncDisabled() {
        return mIsSnapToVsyncDisabled;
    }

    public void setSnappingToVsyncDisabled(boolean disable) {
        mIsSnapToVsyncDisabled = disable;
        persistData();
    }

    public boolean isProfileLevelCheckSkipped() {
        return mIsProfileLevelCheckSkipped;
    }

    public void setProfileLevelCheckSkipped(boolean enable) {
        mIsProfileLevelCheckSkipped = enable;
        persistData();
    }

    public boolean isSWDecoderForced() {
        return mIsSWDecoderForced;
    }

    public void setSWDecoderForced(boolean force) {
        mIsSWDecoderForced = force;
        persistData();
    }

    public boolean isTextureViewEnabled() {
        return mIsTextureViewEnabled;
    }

    public void setTextureViewEnabled(boolean enable) {
        mIsTextureViewEnabled = enable;
        persistData();
    }

    public boolean isSetOutputSurfaceWorkaroundEnabled() {
        return mIsSetOutputSurfaceWorkaroundEnabled;
    }

    /**
     * Need to be enabled on older version of ExoPlayer (e.g. 2.10.6).<br/>
     * It's because there's no tweaks for modern devices.
     */
    public void setSetOutputSurfaceWorkaroundEnabled(boolean enable) {
        mIsSetOutputSurfaceWorkaroundEnabled = enable;
        persistData();
    }

    public boolean isAudioSyncFixEnabled() {
        return mIsAudioSyncFixEnabled;
    }

    public void setAudioSyncFixEnabled(boolean enable) {
        mIsAudioSyncFixEnabled = enable;
        persistData();
    }

    /**
     * Fix crashes on chinese projectors
     */
    public boolean isKeepFinishedActivityEnabled() {
        return mIsKeepFinishedActivityEnabled;
    }

    /**
     * Fix crashes on chinese projectors
     */
    public void setKeepFinishedActivityEnabled(boolean enable) {
        mIsKeepFinishedActivityEnabled = enable;
        persistData();
    }

    public boolean isHlsStreamsForced() {
        return mIsHlsStreamsForced;
    }

    public void setHlsStreamsForced(boolean enable) {
        mIsHlsStreamsForced = enable;
        mIsDashUrlStreamsForced = false;
        persistData();
    }

    public boolean isDashUrlStreamsForced() {
        return mIsDashUrlStreamsForced;
    }

    public void setDashUrlStreamsForced(boolean enable) {
        mIsDashUrlStreamsForced = enable;
        mIsHlsStreamsForced = false;
        persistData();
    }

    public boolean isPlaybackNotificationsDisabled() {
        return mIsPlaybackNotificationsDisabled;
    }

    public void setPlaybackNotificationsDisabled(boolean disable) {
        mIsPlaybackNotificationsDisabled = disable;
        persistData();
    }

    public boolean isTunneledPlaybackEnabled() {
        return mIsTunneledPlaybackEnabled;
    }

    public void setTunneledPlaybackEnabled(boolean enable) {
        mIsTunneledPlaybackEnabled = enable;
        persistData();
    }

    public boolean isUnsafeAudioFormatsEnabled() {
        return mIsUnsafeAudioFormatsEnabled;
    }

    public void setUnsafeAudioFormatsEnabled(boolean enable) {
        mIsUnsafeAudioFormatsEnabled = enable;
        persistData();
    }

    public boolean isPlayerButtonEnabled(int menuItems) {
        return (mPlayerButtons & menuItems) == menuItems;
    }

    public void setPlayerButtonEnabled(int playerButtons) {
        mPlayerButtons |= playerButtons;
        persistData();
    }

    public void setPlayerButtonDisabled(int playerButtons) {
        mPlayerButtons &= ~playerButtons;
        persistData();
    }

    public int getPlayerDataSource() {
        return mPlayerDataSource;
    }

    public void setPlayerDataSource(int dataSource) {
        mPlayerDataSource = dataSource;
        persistData();
    }

    public boolean isAltPresetsEnabled() {
        return mIsAltPresetsEnabled;
    }

    public void setAltPresetsEnabled(boolean enable) {
        mIsAltPresetsEnabled = enable;
        persistData();
    }

    public boolean isAvcOverVp9Preferred() {
        return mIsAvcOverVp9Preferred;
    }

    public void setAvcOverVp9Preferred(boolean prefer) {
        mIsAvcOverVp9Preferred = prefer;
        persistData();
    }

    public boolean isRememberPositionOfShortVideosEnabled() {
        return mIsRememberPositionOfShortVideosEnabled;
    }

    public void setRememberPositionOfShortVideosEnabled(boolean enable) {
        mIsRememberPositionOfShortVideosEnabled = enable;
        persistData();
    }

    public boolean isRememberPositionOfLiveVideosEnabled() {
        return mIsRememberPositionOfLiveVideosEnabled;
    }

    public void setRememberPositionOfLiveVideosEnabled(boolean enable) {
        mIsRememberPositionOfLiveVideosEnabled = enable;
        persistData();
    }

    public boolean isSuggestionsDisabled() {
        return mIsSuggestionsDisabled;
    }

    public void setSuggestionsDisabled(boolean disable) {
        mIsSuggestionsDisabled = disable;
        persistData();
    }

    public boolean isChatPlacedLeft() {
        return mIsChatPlacedLeft;
    }

    public void setChatPlacedLeft(boolean left) {
        mIsChatPlacedLeft = left;
        persistData();
    }

    public boolean isCommentsPlacedLeft() {
        return mIsCommentsPlacedLeft;
    }

    public void setCommentsPlacedLeft(boolean left) {
        mIsCommentsPlacedLeft = left;
        persistData();
    }

    public boolean isRealChannelIconEnabled() {
        return mIsRealChannelIconEnabled;
    }

    public void setRealChannelIconEnabled(boolean enable) {
        mIsRealChannelIconEnabled = enable;
        persistData();
    }

    public float getPixelRatio() {
        return mPixelRatio;
    }

    public void setPixelRatio(float pixelRatio) {
        mPixelRatio = pixelRatio;
        persistData();
    }

    public boolean isQualityInfoBitrateEnabled() {
        return mIsQualityInfoBitrateEnabled;
    }

    public void setQualityInfoBitrateEnabled(boolean enable) {
        mIsQualityInfoBitrateEnabled = enable;
        persistData();
    }

    public boolean isAudioTimeStretchingEnabled() {
        return mIsAudioTimeStretchingEnabled;
    }

    public void setAudioTimeStretchingEnabled(boolean enable) {
        mIsAudioTimeStretchingEnabled = enable;
        persistData();
    }

    public boolean isSpeedButtonOldBehaviorEnabled() {
        return mIsSpeedButtonOldBehaviorEnabled;
    }

    public void setSpeedButtonOldBehaviorEnabled(boolean enable) {
        mIsSpeedButtonOldBehaviorEnabled = enable;
        persistData();
    }

    public boolean isOculusQuestFixEnabled() {
        return mIsOculusQuestFixEnabled;
    }

    public void setOculusQuestFixEnabled(boolean enable) {
        mIsOculusQuestFixEnabled = enable;
        persistData();
    }

    public boolean isButtonLongClickEnabled() {
        return mIsButtonLongClickEnabled;
    }

    public void setButtonLongClickEnabled(boolean enable) {
        mIsButtonLongClickEnabled = enable;
        persistData();
    }

    public boolean isLongSpeedListEnabled() {
        return mIsLongSpeedListEnabled;
    }

    public void setLongSpeedListEnabled(boolean enable) {
        mIsExtraLongSpeedListEnabled = false;
        mIsLongSpeedListEnabled = enable;
        persistData();
    }

    public boolean isExtraLongSpeedListEnabled() {
        return mIsExtraLongSpeedListEnabled;
    }

    public void setExtraLongSpeedListEnabled(boolean enable) {
        mIsLongSpeedListEnabled = false;
        mIsExtraLongSpeedListEnabled = enable;
        persistData();
    }

    public boolean isAllFormatsUnlocked() {
        return mUnlockAllFormats;
    }

    public void setAllFormatsUnlocked(boolean unlock) {
        mUnlockAllFormats = unlock;
        persistData();
    }

    public boolean isBufferOnStreamsDisabled() {
        return mIsBufferOnStreamsDisabled;
    }

    public void setBufferOnStreamsDisabled(boolean disable) {
        mIsBufferOnStreamsDisabled = disable;
        persistData();
    }

    public boolean isSectionPlaylistEnabled() {
        return mIsSectionPlaylistEnabled;
    }

    public void setSectionPlaylistEnabled(boolean enable) {
        mIsSectionPlaylistEnabled = enable;
        persistData();
    }

    public boolean isUIAnimationsEnabled() {
        return mIsUIAnimationsEnabled;
    }

    public void setUIAnimationsEnabled(boolean enable) {
        mIsUIAnimationsEnabled = enable;
        persistData();
    }

    public boolean isLikesCounterEnabled() {
        return mIsLikesCounterEnabled;
    }

    public void setLikesCounterEnabled(boolean enable) {
        mIsLikesCounterEnabled = enable;
        persistData();
    }

    public boolean isReturnYouTubeDislikeEnabled() {
        return mIsReturnYouTubeDislikeEnabled;
    }

    public void setReturnYouTubeDislikeEnabled(boolean enable) {
        mIsReturnYouTubeDislikeEnabled = enable;
        persistData();
    }

    public boolean isChapterNotificationEnabled() {
        return mIsChapterNotificationEnabled;
    }

    public void setChapterNotificationEnabled(boolean enable) {
        mIsChapterNotificationEnabled = enable;
        persistData();
    }

    public boolean isPlayerUiOnNextEnabled() {
        return mIsPlayerUiOnNextEnabled;
    }

    public void setPlayerUiOnNextEnabled(boolean enable) {
        mIsPlayerUiOnNextEnabled = enable;
        persistData();
    }

    public boolean isPlayerAutoVolumeEnabled() {
        return mIsPlayerAutoVolumeEnabled;
    }

    public void setPlayerAutoVolumeEnabled(boolean enable) {
        mIsPlayerAutoVolumeEnabled = enable;
        persistData();
    }

    public boolean isAudioFocusEnabled() {
        return mIsAudioFocusEnabled;
    }

    public void setAudioFocusEnabled(boolean enable) {
        mIsAudioFocusEnabled = enable;
        persistData();
    }

    public boolean isSyncRowButtonIndexEnabled() {
        return mIsSyncRowButtonIndexEnabled;
    }

    public void setSyncRowButtonIndexEnabled(boolean enable) {
        mIsSyncRowButtonIndexEnabled = enable;
        persistData();
    }

    public boolean isLoopShortsEnabled() {
        return mIsLoopShortsEnabled;
    }

    public void setLoopShortsEnabled(boolean enable) {
        mIsLoopShortsEnabled = enable;
        persistData();
    }

    public boolean isQuickSkipShortsEnabled() {
        return mIsQuickSkipShortsEnabled;
    }

    public void setQuickSkipShortsEnabled(boolean enable) {
        resetSkipShortsSettings();
        mIsQuickSkipShortsEnabled = enable;
        persistData();
    }

    public boolean isQuickSkipShortsAltEnabled() {
        return mIsQuickSkipShortsAltEnabled;
    }

    public void setQuickSkipShortsAltEnabled(boolean enable) {
        resetSkipShortsSettings();
        mIsQuickSkipShortsAltEnabled = enable;
        persistData();
    }

    private void resetSkipShortsSettings() {
        mIsQuickSkipShortsEnabled = false;
        mIsQuickSkipShortsAltEnabled = false;
    }

    public boolean isQuickSkipVideosEnabled() {
        return mIsQuickSkipVideosEnabled;
    }

    public void setQuickSkipVideosEnabled(boolean enable) {
        resetQuickSkipVideosSettings();
        mIsQuickSkipVideosEnabled = enable;
        persistData();
    }

    public boolean isQuickSkipVideosAltEnabled() {
        return mIsQuickSkipVideosAltEnabled;
    }

    public void setQuickSkipVideosAltEnabled(boolean enable) {
        resetQuickSkipVideosSettings();
        mIsQuickSkipVideosAltEnabled = enable;
        persistData();
    }

    private void resetQuickSkipVideosSettings() {
        mIsQuickSkipVideosEnabled = false;
        mIsQuickSkipVideosAltEnabled = false;
    }

    public void resetDpadLeftRightSettings() {
        mIsQuickSkipShortsEnabled = false;
        mIsQuickSkipVideosEnabled = false;
        persistData();
    }

    public void resetDpadUpDownSettings() {
        mIsQuickSkipShortsAltEnabled = false;
        mIsQuickSkipVideosAltEnabled = false;
        persistData();
    }

    public boolean isHighBitrateFormatsEnabled() {
        return MediaServiceData.instance().isFormatEnabled(MediaServiceData.FORMATS_EXTENDED_HLS);
    }

    public void setHighBitrateFormatsEnabled(boolean enable) {
        MediaServiceData.instance().setFormatEnabled(MediaServiceData.FORMATS_EXTENDED_HLS, enable);
    }

    public boolean isFakeSniEnabled() {
        return GlobalPreferences.instance(mContext).isFakeSniEnabled();
    }

    public void setFakeSniEnabled(boolean enable) {
        GlobalPreferences.instance(mContext).setFakeSniEnabled(enable);
    }

    public boolean isNetworkErrorFixingDisabled() {
        return mIsNetworkErrorFixingDisabled;
    }

    public void setNetworkErrorFixingDisabled(boolean disabled) {
        mIsNetworkErrorFixingDisabled = disabled;
        persistData();
    }

    public boolean isDontResizeVideoToFitDialogEnabled() {
        return mIsDontResizeVideoToFitDialogEnabled;
    }

    public void setDontResizeVideoToFitDialogEnabled(boolean enable) {
        mIsDontResizeVideoToFitDialogEnabled = enable;
        persistData();
    }

    public boolean isSuggestionsHorizontallyScrolled() {
        return mIsSuggestionsHorizontallyScrolled;
    }

    public void setSuggestionsHorizontallyScrolled(boolean enable) {
        mIsSuggestionsHorizontallyScrolled = enable;
        persistData();
    }

    public boolean isQueueRespectsPlaybackMode() {
        return mIsQueueRespectsPlaybackMode;
    }

    public void setQueueRespectsPlaybackMode(boolean enable) {
        mIsQueueRespectsPlaybackMode = enable;
        persistData();
    }

    private void restoreData() {
        loadDefaults();

        try {
            JsonStore.readInto(mFile, this);
        } catch (Exception | LinkageError e) {
            Log.e(TAG, "restoreData: cannot parse stored data, using defaults: %s", e);
            loadDefaults();
        }

        updateDefaultValues();
    }

    private void loadDefaults() {
        mIsAmlogicFixEnabled = false;
        mIsAmazonFrameDropFixEnabled = false;
        mIsSnapToVsyncDisabled = false;
        mIsProfileLevelCheckSkipped = false;
        mIsSWDecoderForced = false;
        mIsTextureViewEnabled = false;
        // Need to be enabled (?) on older version of ExoPlayer (e.g. 2.10.6).
        // It's because there's no tweaks for modern devices.
        mIsSetOutputSurfaceWorkaroundEnabled = true;
        mIsAudioSyncFixEnabled = false;
        mIsKeepFinishedActivityEnabled = false;
        mIsHlsStreamsForced = false;
        mIsPlaybackNotificationsDisabled = false;
        mIsTunneledPlaybackEnabled = false;
        mPlayerButtons = PLAYER_BUTTON_DEFAULT;
        mIsAltPresetsEnabled = false;
        mIsRememberPositionOfShortVideosEnabled = false;
        mIsSuggestionsDisabled = false;
        mIsAvcOverVp9Preferred = false;
        mIsChatPlacedLeft = false;
        mIsRealChannelIconEnabled = true;
        mPixelRatio = 1.0f;
        mIsQualityInfoBitrateEnabled = false;
        mIsSpeedButtonOldBehaviorEnabled = false;
        mIsButtonLongClickEnabled = true;
        mIsLongSpeedListEnabled = true;
        mPlayerDataSource = Utils.skipCronet() ? PLAYER_DATA_SOURCE_DEFAULT : PLAYER_DATA_SOURCE_CRONET;
        mUnlockAllFormats = false;
        mIsDashUrlStreamsForced = false;
        mIsSonyFrameDropFixEnabled = false;
        mIsBufferOnStreamsDisabled = false;
        mIsSectionPlaylistEnabled = Utils.isEnoughRam(); // Cause severe garbage collector stuttering
        mIsUIAnimationsEnabled = false;
        mIsLikesCounterEnabled = true;
        mIsChapterNotificationEnabled = false;
        mIsPlayerUiOnNextEnabled = false;
        mIsPlayerAutoVolumeEnabled = true;
        mIsSyncRowButtonIndexEnabled = true;
        mIsUnsafeAudioFormatsEnabled = true;
        mIsLoopShortsEnabled = true;
        mIsQuickSkipShortsEnabled = true;
        mIsRememberPositionOfLiveVideosEnabled = true;
        mIsOculusQuestFixEnabled = Utils.isOculusQuest();
        mIsExtraLongSpeedListEnabled = false;
        mIsQuickSkipVideosEnabled = false;
        mIsNetworkErrorFixingDisabled = false;
        mIsCommentsPlacedLeft = false;
        mIsAudioFocusEnabled = true;
        mIsDontResizeVideoToFitDialogEnabled = false;
        mIsSuggestionsHorizontallyScrolled = false;
        mIsQuickSkipShortsAltEnabled = false;
        mIsQuickSkipVideosAltEnabled = false;
        mIsAudioTimeStretchingEnabled = true;
        mIsQueueRespectsPlaybackMode = false;
        mIsReturnYouTubeDislikeEnabled = false;
        mSchema = 1;
    }

    public void persistNow() {
        Utils.post(mPersistDataInt);
    }

    public void persistNowSync() {
        persistDataInt();
    }

    private void persistData() {
        Utils.postDelayed(mPersistDataInt, 10_000);
    }

    private synchronized void persistDataInt() {
        JsonStore.writeJson(mFile, this);
    }

    private void updateDefaultValues() {
        // Enable only certain buttons (not all, like it was)
        if (mPlayerButtons >>> 30 == 0b1) { // check leftmost bit (old format)
            int bits = 32 - 24;
            mPlayerButtons = mPlayerButtons << bits >>> bits; // remove auto enabled bits
        }
    }
}
