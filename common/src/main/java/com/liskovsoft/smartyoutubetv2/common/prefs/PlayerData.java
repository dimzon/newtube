package com.liskovsoft.smartyoutubetv2.common.prefs;

import android.annotation.SuppressLint;
import android.content.Context;
import android.os.Build;
import android.os.Build.VERSION;

import androidx.annotation.Keep;
import androidx.annotation.NonNull;

import com.google.gson.annotations.Expose;
import com.google.gson.annotations.SerializedName;
import com.liskovsoft.sharedutils.helpers.DeviceHelpers;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.sharedutils.locale.LocaleUtility;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.sharedutils.storage.JsonStore;
import com.liskovsoft.sharedutils.storage.StoragePaths;
import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.QueuePlaybackMode;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.manager.PlayerEngine;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.manager.PlayerConstants;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.other.SubtitleStyle;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.selector.ExoFormatItem;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.selector.FormatItem;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.selector.track.MediaTrack;
import com.liskovsoft.smartyoutubetv2.common.prefs.common.DataChangeBase;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Keep
public class PlayerData extends DataChangeBase implements PlayerConstants {
    private static final String TAG = PlayerData.class.getSimpleName();
    private static final String SETTINGS_FILE = "player.json";
    public static final int OK_ONLY_UI = 0;
    public static final int OK_UI_AND_PAUSE = 1;
    public static final int OK_ONLY_PAUSE = 2;
    public static final int OK_TOGGLE_SPEED = 3;
    public static final int AUTO_HIDE_NEVER = 0;
    public static final int SEEK_PREVIEW_NONE = 0;
    public static final int SEEK_PREVIEW_SINGLE = 1;
    public static final int SEEK_PREVIEW_CAROUSEL_SLOW = 2;
    public static final int SEEK_PREVIEW_CAROUSEL_FAST = 3;
    @SuppressLint("StaticFieldLeak")
    private static PlayerData sInstance;
    // NEWTUBE(mobile-ttff): mobile-only cap on the DEFAULT video quality. When the touch flavor turns
    // this on (see MobileMainApplication), getDefaultVideoFormat() caps its ceiling at 1080p instead of
    // the fixed ~4K rung, so the first media segment + decode is <=1080p (a 4K VP9 first frame dominates
    // click-to-play time) and never 1440p/2160p. In SmartTube the DEFAULT is a *preset* whose resolution
    // acts as a strict upper bound in VideoTrack.inBoundsPreset / TrackSelectorManager.findBestMatch
    // (that IS the real selection path - RestoreTrackSelector.selectVideoTrack always uses the app's own
    // single-track Definition, so ExoPlayer's native ABR / maxVideoSize params never run for video).
    // TV never sets this -> TV keeps its original fixed default byte-for-byte. Only affects the DEFAULT
    // (unset) value; a resolution the user explicitly picks is still persisted and honored.
    private static boolean sDefaultVideoFormatMax1080;
    private final Context mContext;
    private final File mFile;
    @Expose @SerializedName("schema") private int mSchema = 1;
    @Expose @SerializedName("okButtonBehavior") private int mOKButtonBehavior;
    @Expose @SerializedName("uiHideTimeoutSec") private int mUiHideTimeoutSec;
    @Expose @SerializedName("seekConfirmPauseEnabled") private boolean mIsSeekConfirmPauseEnabled;
    @Expose @SerializedName("clockEnabled") private boolean mIsClockEnabled;
    @Expose @SerializedName("globalClockEnabled") private boolean mIsGlobalClockEnabled;
    @Expose @SerializedName("remainingTimeEnabled") private boolean mIsRemainingTimeEnabled;
    @Expose @SerializedName("backgroundMode") private int mBackgroundMode;
    @Expose @SerializedName("videoFormat") private FormatItem mVideoFormat;
    private FormatItem mTempVideoFormat;
    @Expose @SerializedName("audioFormat") private FormatItem mAudioFormat;
    // NEWTUBE(pin-rescue): session-scoped audio override, mirrors mTempVideoFormat (never persisted).
    private FormatItem mTempAudioFormat;
    private FormatItem mVideoAudioFormat;
    private String mVideoAudioFormatVideoId;
    @Expose @SerializedName("subtitleFormat") private FormatItem mSubtitleFormat;
    @Expose @SerializedName("videoBufferType") private int mVideoBufferType;
    /** NEWTUBE(buffer-knob): one-time MEDIUM->HIGH alignment passes already applied (mobile). */
    @Expose @SerializedName("bufferDefaultAligned") private boolean mBufferDefaultAligned;
    @Expose @SerializedName("bufferDefaultAlignedV2") private boolean mBufferDefaultAlignedV2;
    /** NEWTUBE(buffer-knob): set once the user picks a "Video buffer" value; see {@link #setVideoBufferTypeByUser}. */
    @Expose @SerializedName("bufferUserChosen") private boolean mBufferUserChosen;
    private final List<SubtitleStyle> mSubtitleStyles = new ArrayList<>();
    private final Map<String, FormatItem> mDefaultVideoFormats = new HashMap<>();
    @Expose @SerializedName("subtitleStyleIndex") private int mSubtitleStyleIndex;
    @Expose @SerializedName("resizeMode") private int mResizeMode;
    @Expose @SerializedName("zoomPercents") private int mZoomPercents;
    @Expose @SerializedName("aspectRatio") private float mAspectRatio;
    @Expose @SerializedName("rotationAngle") private int mRotationAngle;
    @Expose @SerializedName("videoFlipEnabled") private boolean mIsVideoFlipEnabled;
    @Expose @SerializedName("seekPreviewMode") private int mSeekPreviewMode;
    @Expose @SerializedName("speed") private float mSpeed;
    @Expose @SerializedName("lastSpeed") private float mLastSpeed;
    @Expose @SerializedName("audioDelayMs") private int mAudioDelayMs;
    @Expose @SerializedName("audioLanguage") private String mAudioLanguage;
    @Expose @SerializedName("subtitleLanguage") private String mSubtitleLanguage;
    @Expose @SerializedName("allSpeedEnabled") private boolean mIsAllSpeedEnabled;
    @Expose @SerializedName("playbackMode") private int mPlaybackMode;
    @Expose @SerializedName("sleepTimerHours") private float mSleepTimerHours;
    @Expose @SerializedName("qualityInfoEnabled") private boolean mIsQualityInfoEnabled;
    @Expose @SerializedName("speedPerVideoEnabled") private boolean mIsSpeedPerVideoEnabled;
    @Expose @SerializedName("timeCorrectionEnabled") private boolean mIsTimeCorrectionEnabled;
    @Expose @SerializedName("globalEndingTimeEnabled") private boolean mIsGlobalEndingTimeEnabled;
    @Expose @SerializedName("endingTimeEnabled") private boolean mIsEndingTimeEnabled;
    @Expose @SerializedName("seekConfirmPlayEnabled") private boolean mIsSeekConfirmPlayEnabled;
    @Expose @SerializedName("seekIncrementMs") private int mSeekIncrementMs;
    @Expose @SerializedName("subtitleScale") private float mSubtitleScale;
    @Expose @SerializedName("playerVolume") private float mPlayerVolume;
    @Expose @SerializedName("tooltipsEnabled") private boolean mIsTooltipsEnabled;
    @Expose @SerializedName("subtitlePosition") private float mSubtitlePosition;
    @Expose @SerializedName("numberKeySeekEnabled") private boolean mIsNumberKeySeekEnabled;
    @Expose @SerializedName("skipShortsEnabled") private boolean mIsSkipShortsEnabled;
    @Expose @SerializedName("liveChatEnabled") private boolean mIsLiveChatEnabled;
    @Expose @SerializedName("lastSubtitleFormats") private List<FormatItem> mLastSubtitleFormats;
    @Expose @SerializedName("enabledSubtitlesPerChannel") private List<String> mEnabledSubtitlesPerChannel;
    @Expose @SerializedName("subtitlesPerChannelEnabled") private boolean mIsSubtitlesPerChannelEnabled;
    @Expose @SerializedName("speedPerChannelEnabled") private boolean mIsSpeedPerChannelEnabled;
    @Expose @SerializedName("speeds") private Map<String, SpeedItem> mSpeeds;
    @Expose @SerializedName("pitch") private float mPitch;
    @Expose @SerializedName("lastAudioLanguages") private List<String> mLastAudioLanguages;
    private final Runnable mPersistStateInt = this::persistStateInt;
    @Expose @SerializedName("legacyCodecsForced") private boolean mIsLegacyCodecsForced;
    @Expose @SerializedName("audioDelayEnabled") private boolean mIsAudioDelayEnabled;

    @Keep
    private static class SpeedItem {
        @Expose
        @SerializedName("channelId")
        public String channelId;
        @Expose
        @SerializedName("speed")
        public float speed;

        public SpeedItem() {
            // Gson
        }

        public SpeedItem(String channelId, float speed) {
            this.channelId = channelId;
            this.speed = speed;
        }
    }

    private PlayerData(Context context) {
        mContext = context.getApplicationContext();
        mFile = StoragePaths.settingsFile(mContext, SETTINGS_FILE);
        initSubtitleStyles();
        initDefaultFormats();
        restoreState();
    }

    public static PlayerData instance(Context context) {
        if (sInstance == null) {
            sInstance = new PlayerData(context.getApplicationContext());
        }

        return sInstance;
    }

    public int getOKButtonBehavior() {
        return mOKButtonBehavior;
    }

    public void setOKButtonBehavior(int option) {
        mOKButtonBehavior = option;
        persistState();
    }

    public int getUiHideTimeoutSec() {
        return mUiHideTimeoutSec;
    }

    public void setUiHideTimeoutSec(int timeoutSec) {
        mUiHideTimeoutSec = timeoutSec;
        persistState();
    }

    public int getSeekPreviewMode() {
        return mSeekPreviewMode;
    }

    public void setSeekPreviewMode(int mode) {
        mSeekPreviewMode = mode;
        persistState();
    }

    public boolean isSeekConfirmPauseEnabled() {
        return mIsSeekConfirmPauseEnabled;
    }

    public void setSeekConfirmPauseEnabled(boolean enable) {
        mIsSeekConfirmPauseEnabled = enable;
        persistState();
    }

    public boolean isSeekConfirmPlayEnabled() {
        return mIsSeekConfirmPlayEnabled;
    }

    public void setSeekConfirmPlayEnabled(boolean enable) {
        mIsSeekConfirmPlayEnabled = enable;
        persistState();
    }

    public boolean isClockEnabled() {
        return mIsClockEnabled;
    }

    public void setClockEnabled(boolean enable) {
        mIsClockEnabled = enable;
        persistState();
    }

    public boolean isGlobalClockEnabled() {
        return mIsGlobalClockEnabled;
    }

    public void setGlobalClockEnabled(boolean enable) {
        mIsGlobalClockEnabled = enable;
        persistState();
    }

    public boolean isGlobalEndingTimeEnabled() {
        return mIsGlobalEndingTimeEnabled;
    }

    public void setGlobalEndingTimeEnabled(boolean enable) {
        mIsGlobalEndingTimeEnabled = enable;
        persistState();
    }

    public boolean isRemainingTimeEnabled() {
        return mIsRemainingTimeEnabled;
    }

    public void setRemainingTimeEnabled(boolean enable) {
        mIsRemainingTimeEnabled = enable;
        persistState();
    }

    public boolean isEndingTimeEnabled() {
        return mIsEndingTimeEnabled;
    }

    public void setEndingTimeEnabled(boolean enable) {
        mIsEndingTimeEnabled = enable;
        persistState();
    }

    public boolean isQualityInfoEnabled() {
        return mIsQualityInfoEnabled;
    }

    public void setQualityInfoEnabled(boolean enable) {
        mIsQualityInfoEnabled = enable;
        persistState();
    }

    public void setBackgroundMode(int type) {
        mBackgroundMode = type;
        persistState();
    }

    public int getBackgroundMode() {
        return mBackgroundMode;
    }

    /**
     * Stating a repeat mode outright also drops any queue-scoped shuffle
     * ({@link QueuePlaybackMode}) - otherwise the override would keep winning over the choice the
     * user just made. Done here rather than at each UI site so no picker can forget it.
     */
    public void setPlaybackMode(int mode) {
        mPlaybackMode = mode;
        QueuePlaybackMode.clear();
        persistState();
    }

    public int getPlaybackMode() {
        return mPlaybackMode;
    }

    public boolean isAllSpeedEnabled() {
        return mIsAllSpeedEnabled;
    }

    public void setAllSpeedEnabled(boolean enable) {
        mIsAllSpeedEnabled = enable;
        mIsSpeedPerVideoEnabled = false;
        mIsSpeedPerChannelEnabled = false;
        persistState();
    }

    public boolean isSpeedPerVideoEnabled() {
        return mIsSpeedPerVideoEnabled;
    }

    public void setSpeedPerVideoEnabled(boolean enable) {
        mIsSpeedPerVideoEnabled = enable;
        mIsAllSpeedEnabled = false;
        mIsSpeedPerChannelEnabled = false;
        persistState();
    }

    public boolean isLegacyCodecsForced() {
        return mIsLegacyCodecsForced;
    }

    public void setLegacyCodecsForced(boolean forced) {
        mIsLegacyCodecsForced = forced;
        persistState();
    }

    public boolean isTooltipsEnabled() {
        return mIsTooltipsEnabled;
    }

    public void setTooltipsEnabled(boolean enable) {
        mIsTooltipsEnabled = enable;
        persistState();
    }

    public boolean isNumberKeySeekEnabled() {
        return mIsNumberKeySeekEnabled;
    }

    public void setNumberKeySeekEnabled(boolean enable) {
        mIsNumberKeySeekEnabled = enable;
        persistState();
    }

    public FormatItem getFormat(int type) {
        FormatItem format = null;

        switch (type) {
            case FormatItem.TYPE_VIDEO:
                format = mVideoFormat;
                break;
            case FormatItem.TYPE_AUDIO:
                format = mAudioFormat;
                break;
            case FormatItem.TYPE_SUBTITLE:
                format = mSubtitleFormat;
                break;
        }

        MediaTrack track = FormatItem.toMediaTrack(format);
        if (track != null) {
            track.isSaved = true;
        }

        return FormatItem.checkFormat(format, type);
    }

    public void setFormat(FormatItem format) {
        //if (format == null || Helpers.equalsAny(format, mVideoFormat, mAudioFormat, mSubtitleFormat)) {
        if (format == null) {
            return;
        }

        switch (format.getType()) {
            case FormatItem.TYPE_VIDEO:
                mVideoFormat = format;
                break;
            case FormatItem.TYPE_AUDIO:
                mAudioFormat = format;
                break;
            case FormatItem.TYPE_SUBTITLE:
                setLastSubtitleFormat(format);
                mSubtitleFormat = format;
                break;
        }
        
        persistState();
    }

    public void setTempVideoFormat(FormatItem format) {
        mTempVideoFormat = format;
    }

    public FormatItem getTempVideoFormat() {
        return mTempVideoFormat;
    }

    // NEWTUBE(pin-rescue): session-scoped audio override, mirrors the video pair above.
    public void setTempAudioFormat(FormatItem format) {
        mTempAudioFormat = format;
    }

    public FormatItem getTempAudioFormat() {
        return mTempAudioFormat;
    }

    /**
     * NEWTUBE(issues #52/#53): a manual Audio track pick belongs to the video it was made on. It is
     * kept in memory for that video id only (so a reload of the same video keeps it) and never
     * persisted: the next video starts on its own original track again, like YouTube.
     */
    public void setVideoAudioFormat(String videoId, FormatItem format) {
        mVideoAudioFormatVideoId = format != null ? videoId : null;
        mVideoAudioFormat = videoId != null ? format : null;
    }

    /** The manual audio pick made on {@code videoId}, or null (another video's pick never applies). */
    public FormatItem getVideoAudioFormat(String videoId) {
        return videoId != null && videoId.equals(mVideoAudioFormatVideoId) ? mVideoAudioFormat : null;
    }

    /**
     * NEWTUBE(issues #52/#53): the persisted audio format as it may apply to ANY video: a codec
     * preference only. A concrete track stored by older versions (a language pick from the gear
     * sheet, saved app-wide) is replaced by the default preset, so it no longer drags every later
     * dubbed video onto that language.
     */
    public FormatItem getStoredAudioPreference() {
        FormatItem format = getFormat(FormatItem.TYPE_AUDIO);
        return isConcreteAudioTrack(format) ? getDefaultAudioFormat() : format;
    }

    private static boolean isConcreteAudioTrack(FormatItem format) {
        if (format == null || format.isPreset() || FormatItem.NO_AUDIO.equals(format)) {
            return false;
        }
        MediaTrack track = format.getTrack();
        return track != null && track.format != null && track.format.id != null;
    }

    public FormatItem getLastSubtitleFormat() {
        return !mLastSubtitleFormats.isEmpty() ? mLastSubtitleFormats.get(0) : FormatItem.SUBTITLE_NONE;
    }

    public List<FormatItem> getLastSubtitleFormats() {
        return mLastSubtitleFormats;
    }

    private void setLastSubtitleFormat(FormatItem format) {
        if (format != null && !format.isDefault()) {
            mLastSubtitleFormats.remove(format);
            mLastSubtitleFormats.add(0, format);
        } else if (mSubtitleFormat != null && !mSubtitleFormat.isDefault()) {
            mLastSubtitleFormats.remove(mSubtitleFormat);
            mLastSubtitleFormats.add(0, mSubtitleFormat);
        }
    }

    public void enableSubtitlesPerChannel(String channelId) {
        mEnabledSubtitlesPerChannel.add(channelId);
        persistState();
    }

    public void disableSubtitlesPerChannel(String channelId) {
        mEnabledSubtitlesPerChannel.remove(channelId);
        persistState();
    }

    public boolean isSubtitlesPerChannelEnabled(String channelId) {
        if (channelId == null) {
            return false;
        }

        return mEnabledSubtitlesPerChannel.contains(channelId);
    }

    public boolean isSubtitlesPerChannelEnabled() {
        return mIsSubtitlesPerChannelEnabled;
    }

    public void setSubtitlesPerChannelEnabled(boolean enable) {
        mIsSubtitlesPerChannelEnabled = enable;
        persistState();
    }

    public void setVideoBufferType(int type) {
        mVideoBufferType = type;
        persistState();
    }

    /**
     * NEWTUBE(buffer-knob): an explicit pick on the "Video buffer" radio (Settings and the in-player
     * sheet). Also records the user-choice marker in the same JSON document, so the mobile
     * player's one-time MEDIUM->HIGH default alignment never overrides a deliberate MEDIUM. The
     * value and the marker are persisted together in one synchronous write. Programmatic changes
     * (the OOM fallbacks) keep using {@link #setVideoBufferType}.
     */
    public void setVideoBufferTypeByUser(Context context, int type) {
        setVideoBufferType(type);
        mBufferUserChosen = true;
        persistNowSync();
    }

    public int getVideoBufferType() {
        return mVideoBufferType;
    }

    public boolean isBufferDefaultAligned() {
        return mBufferDefaultAligned;
    }

    public boolean isBufferDefaultAlignedV2() {
        return mBufferDefaultAlignedV2;
    }

    public boolean isBufferUserChosen() {
        return mBufferUserChosen;
    }

    /** Records both alignment passes and writes the current state (including the aligned value). */
    public void markBufferDefaultAligned() {
        mBufferDefaultAligned = true;
        mBufferDefaultAlignedV2 = true;
        persistNowSync();
    }

    public List<SubtitleStyle> getSubtitleStyles() {
        return mSubtitleStyles;
    }

    public SubtitleStyle getSubtitleStyle() {
        return mSubtitleStyles.get(mSubtitleStyleIndex);
    }

    public void setSubtitleStyle(SubtitleStyle subtitleStyle) {
        mSubtitleStyleIndex = mSubtitleStyles.indexOf(subtitleStyle);
        persistState();
    }

    public float getSubtitleScale() {
        return mSubtitleScale;
    }

    public void setSubtitleScale(float scale) {
        mSubtitleScale = scale;
        persistState();
    }

    public float getSubtitlePosition() {
        return mSubtitlePosition;
    }

    public void setSubtitlePosition(float position) {
        mSubtitlePosition = position;
        persistState();
    }

    public float getPlayerVolume() {
        return mPlayerVolume;
    }

    public void setPlayerVolume(float scale) {
        mPlayerVolume = scale;
        persistState();
    }

    public int getResizeMode() {
        return mResizeMode;
    }

    public void setResizeMode(int mode) {
        mResizeMode = mode;
        persistState();
    }

    public int getZoomPercents() {
        return mZoomPercents;
    }

    public void setZoomPercents(int percents) {
        mZoomPercents = percents;
        persistState();
    }

    public float getAspectRatio() {
        return mAspectRatio;
    }

    public void setAspectRatio(float ratio) {
        mAspectRatio = ratio;
        persistState();
    }

    public int getRotationAngle() {
        return mRotationAngle;
    }

    public void setRotationAngle(int angle) {
        mRotationAngle = angle;
        persistState();
    }

    public boolean isVideoFlipEnabled() {
        return mIsVideoFlipEnabled;
    }

    public void setVideoFlipEnabled(boolean enabled) {
        mIsVideoFlipEnabled = enabled;
        persistState();
    }

    public float getSpeed() {
        return getSpeed(null);
    }

    public void setSpeed(float speed) {
        setSpeed(null, speed);
    }

    public float getSpeed(String channelId) {
        SpeedItem speed = null;

        if (isSpeedPerChannelEnabled() && channelId != null) {
            speed = mSpeeds.get(channelId);
            mSpeed = 1.0f; // reset speed if the channel not found
        }

        if (speed != null) {
            mSpeed = speed.speed;
        }

        return mSpeed;
    }

    public void setSpeed(String channelId, float speed) {
        if (mSpeed == speed && channelId == null) {
            return;
        }

        if (isSpeedPerChannelEnabled() && channelId != null) {
            if (Helpers.floatEquals(speed, 1.0f)) {
                mSpeeds.remove(channelId);
            } else {
                mSpeeds.put(channelId, new SpeedItem(channelId, speed));
            }
        }
        setLastSpeed(speed);
        mSpeed = speed;
        persistState();
    }

    public float getLastSpeed() {
        return mLastSpeed;
    }

    public void setLastSpeed(float speed) {
        if (speed > 0 && !Helpers.floatEquals(speed, 1.0f)) {
            mLastSpeed = speed;
        } else if (mSpeed > 0 && !Helpers.floatEquals(mSpeed, 1.0f)) {
            mLastSpeed = mSpeed;
        }
    }

    public boolean isSpeedPerChannelEnabled() {
        return mIsSpeedPerChannelEnabled;
    }

    public void setSpeedPerChannelEnabled(boolean enable) {
        mIsSpeedPerChannelEnabled = enable;
        mIsSpeedPerVideoEnabled = false;
        mIsAllSpeedEnabled = false;
        persistState();
    }

    public boolean isAudioDelayEnabled() {
        return mIsAudioDelayEnabled;
    }

    public void setAudioDelayEnabled(boolean enabled) {
        mIsAudioDelayEnabled = enabled;
        persistState();
    }

    public int getAudioDelayMs() {
        return mAudioDelayMs;
    }

    public void setAudioDelayMs(int delayMs) {
        mAudioDelayMs = delayMs;
        persistState();
    }

    public float getPitch() {
        return mPitch;
    }

    public void setPitch(float pitch) {
        mPitch = pitch;
        persistState();
    }

    public String getAudioLanguage() {
        return mAudioLanguage;
    }

    public void setAudioLanguage(String language) {
        mAudioLanguage = language;
        setLastAudioLanguage(language);
        persistState();
    }

    public List<String> getLastAudioLanguages() {
        return mLastAudioLanguages;
    }

    private void setLastAudioLanguage(String language) {
        mLastAudioLanguages.remove(language);
        mLastAudioLanguages.add(0, language);
    }

    public String getSubtitleLanguage() {
        return mSubtitleLanguage;
    }

    public void setSubtitleLanguage(String language) {
        mSubtitleLanguage = language;
        persistState();
    }

    public float getSleepTimerHours() {
        return mSleepTimerHours;
    }

    public void setSleepTimerHours(float hours) {
        mSleepTimerHours = hours;
        persistState();
    }

    public boolean isTimeCorrectionEnabled() {
        return mIsTimeCorrectionEnabled;
    }

    public void setTimeCorrectionEnabled(boolean enable) {
        mIsTimeCorrectionEnabled = enable;
        persistState();
    }

    public boolean isSkipShortsEnabled() {
        return mIsSkipShortsEnabled;
    }

    public void setSkipShortsEnabled(boolean enable) {
        mIsSkipShortsEnabled = enable;
        persistState();
    }

    public boolean isLiveChatEnabled() {
        return mIsLiveChatEnabled;
    }

    public void setLiveChatEnabled(boolean enable) {
        mIsLiveChatEnabled = enable;
        persistState();
    }

    public FormatItem getDefaultAudioFormat() {
        // Android 4 (probably some others) doesn't support opus (ac3 will be reverted to opus)
        // Note, 5.1 mp4a doesn't work in 5.1 mode
        // Use opus (ac3 fallback) on modern devices. vp9 and opus should be supported at the same time?
        return DeviceHelpers.isVP9ResolutionSupported(2160) ? FormatItem.AUDIO_51_AC3 : FormatItem.AUDIO_HQ_MP4A;
    }

    /**
     * NEWTUBE(mobile-ttff): let the mobile flavor cap the DEFAULT video quality at 1080p.
     * TV never calls this, so its default stays unchanged.
     */
    public static void setDefaultVideoFormatMax1080(boolean enable) {
        sDefaultVideoFormatMax1080 = enable;
    }

    public FormatItem getDefaultVideoFormat() {
        FormatItem formatItem = mDefaultVideoFormats.get(Build.MODEL);

        if (formatItem == null) {
            if (VERSION.SDK_INT <= 19) { // Android 4 playback crash fix (memory leak?)
                formatItem = FormatItem.VIDEO_SD_AVC_30;
            } else if (VERSION.SDK_INT <= 23 && DeviceHelpers.isVP9ResolutionSupported(1080)) {
                formatItem = FormatItem.VIDEO_FHD_VP9_60;
            } else if (DeviceHelpers.isVP9ResolutionSupported(2160)) {
                formatItem = FormatItem.VIDEO_4K_VP9_60;
            } else if (DeviceHelpers.isVP9ResolutionSupported(1080)) {
                formatItem = FormatItem.VIDEO_FHD_VP9_60;
            }
        }

        FormatItem result = formatItem != null ? formatItem : FormatItem.VIDEO_HD_AVC_30;

        // NEWTUBE(mobile-ttff): cap the mobile DEFAULT ceiling at 1080p (see setDefaultVideoFormatMax1080).
        // Only downgrades a 4K/2160p default to a 1080p60 preset; everything <=1080p is left untouched, so
        // the per-device / codec logic above is preserved. TV never sets the flag -> TV default unchanged.
        if (sDefaultVideoFormatMax1080 && result.getHeight() > 1080) {
            result = FormatItem.VIDEO_FHD_VP9_60;
        }

        return result;
    }

    public FormatItem getDefaultSubtitleFormat() {
        return FormatItem.SUBTITLE_NONE;
    }

    public int getSeekIncrementMs() {
        return mSeekIncrementMs;
    }

    public void setSeekIncrementMs(int seekIncrementMs) {
        mSeekIncrementMs = seekIncrementMs;
        persistState();
    }

    // CaptionStyleCompat.EDGE_TYPE_* values (identical ints in exoplayer2 and media3;
    // Media3SubtitleManager feeds them straight into androidx.media3.ui.CaptionStyleCompat).
    private static final int EDGE_TYPE_OUTLINE = 1;
    private static final int EDGE_TYPE_DROP_SHADOW = 2;

    private void initSubtitleStyles() {
        mSubtitleStyles.add(new SubtitleStyle(R.string.subtitle_white_transparent, R.color.light_grey, R.color.transparent, EDGE_TYPE_DROP_SHADOW));
        mSubtitleStyles.add(new SubtitleStyle(R.string.subtitle_white_semi_transparent, R.color.light_grey, R.color.semi_transparent, EDGE_TYPE_OUTLINE));
        mSubtitleStyles.add(new SubtitleStyle(R.string.subtitle_white_black, R.color.light_grey, R.color.black, EDGE_TYPE_OUTLINE));
        mSubtitleStyles.add(new SubtitleStyle(R.string.subtitle_yellow_transparent, R.color.yellow, R.color.transparent, EDGE_TYPE_DROP_SHADOW));
        mSubtitleStyles.add(new SubtitleStyle(R.string.subtitle_yellow_semi_transparent, R.color.yellow, R.color.semi_transparent, EDGE_TYPE_OUTLINE));
        mSubtitleStyles.add(new SubtitleStyle(R.string.subtitle_yellow_black, R.color.yellow, R.color.black, EDGE_TYPE_OUTLINE));

        if (VERSION.SDK_INT >= 19) {
            mSubtitleStyles.add(new SubtitleStyle(R.string.subtitle_system));
        }
    }

    /**
     * Overrides for auto detected values
     */
    private void initDefaultFormats() {
        mDefaultVideoFormats.put("SHIELD Android TV", FormatItem.VIDEO_4K_VP9_60);
        mDefaultVideoFormats.put("AFTMM", FormatItem.VIDEO_4K_VP9_60); // Stick 4K 2018
        mDefaultVideoFormats.put("AFTKA", FormatItem.VIDEO_4K_VP9_60); // Stick 4K Max 2021
        mDefaultVideoFormats.put("P1", FormatItem.VIDEO_FHD_AVC_60); // Chinese projector (see annoying emails)
    }

    private void restoreState() {
        loadDefaults();

        try {
            JsonStore.readInto(mFile, this);
        } catch (Exception | LinkageError e) {
            Log.e(TAG, "restoreState: cannot parse stored data, using defaults: %s", e);
            loadDefaults();
        }

        if (mVideoFormat == null) {
            mVideoFormat = getDefaultVideoFormat();
        }
        if (mAudioFormat == null) {
            mAudioFormat = getDefaultAudioFormat();
        }
        if (mSubtitleFormat == null) {
            mSubtitleFormat = getDefaultSubtitleFormat();
        }
        if (mLastSubtitleFormats == null) {
            mLastSubtitleFormats = new ArrayList<>();
        }
        if (mEnabledSubtitlesPerChannel == null) {
            mEnabledSubtitlesPerChannel = new ArrayList<>();
        }
        if (mSpeeds == null) {
            mSpeeds = new HashMap<>();
        }
        if (mLastAudioLanguages == null) {
            mLastAudioLanguages = new ArrayList<>();
        }

        if (!mIsAllSpeedEnabled) {
            mSpeed = 1.0f;
        }

        if (mSubtitleStyleIndex < 0 || mSubtitleStyleIndex >= mSubtitleStyles.size()) {
            mSubtitleStyleIndex = 1;
        }
    }

    private void loadDefaults() {
        // NEWTUBE: default caption look = white on semi-transparent scrim (initSubtitleStyles
        // index 1), matching the official mobile app. The TV default was yellow-on-semi (4).
        int whiteOnSemiBgSubIdx = 1;
        mOKButtonBehavior = OK_ONLY_UI;
        mUiHideTimeoutSec = 3;
        mSeekPreviewMode = SEEK_PREVIEW_SINGLE;
        mIsSeekConfirmPauseEnabled = false;
        mIsClockEnabled = true;
        mIsRemainingTimeEnabled = true;
        mBackgroundMode = PlayerEngine.BACKGROUND_MODE_DEFAULT;
        mVideoFormat = getDefaultVideoFormat();
        mAudioFormat = getDefaultAudioFormat();
        mSubtitleFormat = getDefaultSubtitleFormat();
        mVideoBufferType = PlayerEngine.BUFFER_MEDIUM;
        mSubtitleStyleIndex = whiteOnSemiBgSubIdx;
        mResizeMode = PlayerEngine.RESIZE_MODE_DEFAULT;
        mSpeed = 1.0f;
        mAudioDelayMs = 0;
        mIsAllSpeedEnabled = false;
        mIsLegacyCodecsForced = false;
        mSleepTimerHours = 0;
        mIsQualityInfoEnabled = true;
        mIsSpeedPerVideoEnabled = false;
        mAspectRatio = PlayerEngine.ASPECT_RATIO_DEFAULT;
        mIsGlobalClockEnabled = false;
        mIsTimeCorrectionEnabled = true;
        mIsGlobalEndingTimeEnabled = false;
        mIsEndingTimeEnabled = false;
        mIsSeekConfirmPlayEnabled = false;
        mSeekIncrementMs = 10_000;
        mSubtitleScale = 1.0f;
        mPlayerVolume = 1.0f;
        mIsTooltipsEnabled = true;
        mSubtitlePosition = 0.1f;
        mIsNumberKeySeekEnabled = true;
        mIsLiveChatEnabled = false;
        mLastSubtitleFormats = new ArrayList<>();
        mLastSpeed = 1.0f;
        mRotationAngle = 0;
        mZoomPercents = -1;
        mPlaybackMode = PlayerConstants.PLAYBACK_MODE_ALL;
        mAudioLanguage = LocaleUtility.getCurrentLanguage(mContext);
        mSubtitleLanguage = LocaleUtility.getCurrentLanguage(mContext);
        mEnabledSubtitlesPerChannel = new ArrayList<>();
        mIsSubtitlesPerChannelEnabled = true;
        mIsSpeedPerChannelEnabled = true;
        mSpeeds = new HashMap<>();
        mPitch = 1.0f;
        mIsSkipShortsEnabled = false;
        mLastAudioLanguages = new ArrayList<>();
        mIsVideoFlipEnabled = false;
        mIsAudioDelayEnabled = false;
        mSchema = 1;
        mBufferDefaultAligned = false;
        mBufferDefaultAlignedV2 = false;
        mBufferUserChosen = false;
    }

    public void persistNow() {
        Utils.post(mPersistStateInt);
    }

    public void persistNowSync() {
        persistStateInt();
    }

    private void persistState() {
        onDataChange();
        Utils.postDelayed(mPersistStateInt, 10_000);
    }

    private synchronized void persistStateInt() {
        JsonStore.writeJson(mFile, this);
    }
}
