package com.liskovsoft.smartyoutubetv2.common.prefs;

import android.content.Context;

import androidx.annotation.Keep;

import com.google.gson.annotations.Expose;
import com.google.gson.annotations.SerializedName;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.sharedutils.prefs.GlobalPreferences;
import com.liskovsoft.sharedutils.storage.JsonStore;
import com.liskovsoft.sharedutils.storage.StoragePaths;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Keep
public class GeneralData {
    private static final String TAG = GeneralData.class.getSimpleName();
    private static final String SETTINGS_FILE = "general.json";
    public static final int EXIT_NONE = 0;
    public static final int EXIT_DOUBLE_BACK = 1;
    public static final int EXIT_SINGLE_BACK = 2;
    public static final int BACKGROUND_PLAYBACK_SHORTCUT_HOME = 0;
    public static final int BACKGROUND_PLAYBACK_SHORTCUT_HOME_BACK = 1;
    public static final int BACKGROUND_PLAYBACK_SHORTCUT_BACK = 2;
    public static final int HISTORY_AUTO = 0;
    public static final int HISTORY_ENABLED = 1;
    public static final int HISTORY_DISABLED = 2;
    public static final int ACTION_UNDEFINED = -1;
    public static final int ACTION_VOLUME_UP_DOWN = 0;
    public static final int ACTION_NEXT_PREVIOUS = 1;
    public static final int ACTION_LIKE_DISLIKE = 2;
    public static final int ACTION_SPEED_UP_DOWN = 3;
    public static final int ACTION_SPEED_DOWN_UP = 4;
    public static final int ACTION_SPEED_TOGGLE = 5;
    public static final int ACTION_FAST_FORWARD_REWIND = 6;
    public static final int ACTION_SEARCH = 7;
    private static GeneralData sInstance;
    private static final String SETTINGS_SCHEMA = "schema";
    private final File mFile;
    @Expose
    @SerializedName(SETTINGS_SCHEMA)
    private int mSchema = 1;
    @Expose
    @SerializedName("backupZipName")
    private String mBackupZipName;
    @Expose
    @SerializedName("appExitShortcut")
    private int mAppExitShortcut;
    @Expose
    @SerializedName("playerExitShortcut")
    private int mPlayerExitShortcut;
    @Expose
    @SerializedName("searchExitShortcut")
    private int mSearchExitShortcut;
    @Expose
    @SerializedName("returnToLauncherEnabled")
    private boolean mIsReturnToLauncherEnabled;
    @Expose
    @SerializedName("backgroundShortcut")
    private int mBackgroundShortcut;
    @Expose
    @SerializedName("hideShortsFromSubscriptionsEnabled")
    private boolean mIsHideShortsFromSubscriptionsEnabled;
    @Expose
    @SerializedName("hideUpcomingEnabled")
    private boolean mIsHideUpcomingEnabled;
    @Expose
    @SerializedName("proxyEnabled")
    private boolean mIsProxyEnabled;
    @Expose
    @SerializedName("bridgeCheckEnabled")
    private boolean mIsBridgeCheckEnabled;
    @Expose
    @SerializedName("okButtonLongPressDisabled")
    private boolean mIsOkButtonLongPressDisabled;
    @Expose
    @SerializedName("lastPlaylistId")
    private String mLastPlaylistId;
    @Expose
    @SerializedName("lastPlaylistTitle")
    private String mLastPlaylistTitle;
    @Expose
    @SerializedName("remapNumbersToSpeedEnabled")
    private boolean mIsRemapNumbersToSpeedEnabled;
    @Expose
    @SerializedName("remapPlayToOkEnabled")
    private boolean mIsRemapPlayToOKEnabled;
    @Expose
    @SerializedName("dpadUpDownAction")
    private int mDpadUpDownAction;
    @Expose
    @SerializedName("nextPreviousAction")
    private int mNextPreviousAction;
    @Expose
    @SerializedName("fastForwardRewindAction")
    private int mFastForwardRewindAction;
    @Expose
    @SerializedName("pageUpDownAction")
    private int mPageUpDownAction;
    @Expose
    @SerializedName("channelUpDownAction")
    private int mChannelUpDownAction;
    @Expose
    @SerializedName("hideShortsFromHomeEnabled")
    private boolean mIsHideShortsFromHomeEnabled;
    @Expose
    @SerializedName("hideShortsFromHistoryEnabled")
    private boolean mIsHideShortsFromHistoryEnabled;
    @Expose
    @SerializedName("vpnEnabled")
    private boolean mIsVPNEnabled;
    @Expose
    @SerializedName("globalClockEnabled")
    private boolean mIsGlobalClockEnabled;
    @Expose
    @SerializedName("settingsPassword")
    private String mSettingsPassword;
    @Expose
    @SerializedName("masterPassword")
    private String mMasterPassword;
    @Expose
    @SerializedName("childModeEnabled")
    private boolean mIsChildModeEnabled;
    @Expose
    @SerializedName("historyState")
    private int mHistoryState;
    @Expose
    @SerializedName("versionCode")
    private int mVersionCode;
    @Expose
    @SerializedName("selectChannelSectionEnabled")
    private boolean mIsSelectChannelSectionEnabled;
    @Expose
    @SerializedName("oldUpdateNotificationsEnabled")
    private boolean mIsOldUpdateNotificationsEnabled;
    @Expose
    @SerializedName("rememberSubscriptionsPositionEnabled")
    private boolean mIsRememberSubscriptionsPositionEnabled;
    @Expose
    @SerializedName("rememberPinnedPositionEnabled")
    private boolean mIsRememberPinnedPositionEnabled;
    @Expose
    @SerializedName("remapDpadLeftToVolumeEnabled")
    private boolean mIsRemapDpadLeftToVolumeEnabled;
    @Expose
    @SerializedName("hideWatchedFromNotificationsEnabled")
    private boolean mIsHideWatchedFromNotificationsEnabled;
    @Expose
    @SerializedName("changelog")
    private List<String> mChangelog;
    @Expose
    @SerializedName("playlistOrder")
    private Map<String, Integer> mPlaylistOrder;
    @Expose
    @SerializedName("pendingStreams")
    private List<Video> mPendingStreams;
    @Expose
    @SerializedName("fullscreenModeEnabled")
    private boolean mIsFullscreenModeEnabled;
    @Expose
    @SerializedName("selectedItems")
    private Map<Integer, Video> mSelectedItems;
    @Expose
    @SerializedName("firstUseTooltipEnabled")
    private boolean mIsFirstUseTooltipEnabled;
    @Expose
    @SerializedName("deviceSpecificBackupEnabled")
    private boolean mIsDeviceSpecificBackupEnabled;
    @Expose
    @SerializedName("gDriveBackupFreqDays")
    private int mGDriveBackupFreqDays;
    @Expose
    @SerializedName("localDriveBackupFreqDays")
    private int mLocalDriveBackupFreqDays;
    @Expose
    @SerializedName("remapSToSpeedToggleEnabled")
    private boolean mIsRemapSToSpeedToggleEnabled;
    private final Runnable mPersistStateInt = this::persistStateInt;

    private GeneralData(Context context) {
        mFile = StoragePaths.settingsFile(context, SETTINGS_FILE);
        restoreState();
    }

    public static GeneralData instance(Context context) {
        if (sInstance == null) {
            sInstance = new GeneralData(context);
        }

        return sInstance;
    }

    public String getBackupZipName() {
        return mBackupZipName;
    }

    public void setBackupZipName(String backupZipName) {
        mBackupZipName = backupZipName;
        persistState();
    }

    public int getAppExitShortcut() {
        return mAppExitShortcut;
    }

    public void setAppExitShortcut(int type) {
        mAppExitShortcut = type;
        persistState();
    }

    public int getPlayerExitShortcut() {
        return mPlayerExitShortcut;
    }

    public void setPlayerExitShortcut(int type) {
        mPlayerExitShortcut = type;
        persistState();
    }

    public int getSearchExitShortcut() {
        return mSearchExitShortcut;
    }

    public void setSearchExitShortcut(int type) {
        mSearchExitShortcut = type;
        persistState();
    }

    public boolean isReturnToLauncherEnabled() {
        return mIsReturnToLauncherEnabled;
    }

    public void setReturnToLauncherEnabled(boolean enable) {
        mIsReturnToLauncherEnabled = enable;
        persistState();
    }

    public int getBackgroundPlaybackShortcut() {
        return mBackgroundShortcut;
    }

    public void setBackgroundPlaybackShortcut(int type) {
        mBackgroundShortcut = type;
        persistState();
    }

    public boolean isRememberSubscriptionsPositionEnabled() {
        return mIsRememberSubscriptionsPositionEnabled;
    }

    public void setRememberSubscriptionsPositionEnabled(boolean enable) {
        mIsRememberSubscriptionsPositionEnabled = enable;
        persistState();
    }

    public boolean isRememberPinnedPositionEnabled() {
        return mIsRememberPinnedPositionEnabled;
    }

    public void setRememberPinnedPositionEnabled(boolean enable) {
        mIsRememberPinnedPositionEnabled = enable;
        persistState();
    }

    public boolean isHideWatchedFromNotificationsEnabled() {
        return mIsHideWatchedFromNotificationsEnabled;
    }

    public void setHideWatchedFromNotificationsEnabled(boolean enable) {
        mIsHideWatchedFromNotificationsEnabled = enable;
        persistState();
    }

    public boolean isRemapNumbersToSpeedEnabled() {
        return mIsRemapNumbersToSpeedEnabled;
    }

    public void setRemapNumbersToSpeedEnabled(boolean enable) {
        mIsRemapNumbersToSpeedEnabled = enable;
        persistState();
    }

    public boolean isRemapDpadLeftToVolumeEnabled() {
        return mIsRemapDpadLeftToVolumeEnabled;
    }

    public void setRemapDpadLeftToVolumeEnabled(boolean enable) {
        resetDpadLeftRightSettings();
        mIsRemapDpadLeftToVolumeEnabled = enable;
        persistState();
    }

    public void resetDpadLeftRightSettings() {
        mIsRemapDpadLeftToVolumeEnabled = false;
        persistState();
    }

    public boolean isRemapPlayToOKEnabled() {
        return mIsRemapPlayToOKEnabled;
    }

    public void setRemapPlayToOKEnabled(boolean enable) {
        mIsRemapPlayToOKEnabled = enable;
        persistState();
    }

    public boolean is24HourLocaleEnabled() {
        return GlobalPreferences.sInstance.is24HourLocaleEnabled();
    }

    public void set24HourLocaleEnabled(boolean enable) {
        GlobalPreferences.sInstance.set24HourLocaleEnabled(enable);
    }

    public boolean isProxyEnabled() {
        return mIsProxyEnabled;
    }

    public void setProxyEnabled(boolean enable) {
        mIsProxyEnabled = enable;
        persistState();
    }

    public boolean isVPNEnabled() {
        return mIsVPNEnabled;
    }

    public void setVPNEnabled(boolean enable) {
        mIsVPNEnabled = enable;
        persistState();
    }

    public boolean isBridgeCheckEnabled() {
        return mIsBridgeCheckEnabled;
    }

    public void setBridgeCheckEnabled(boolean enable) {
        mIsBridgeCheckEnabled = enable;
        persistState();
    }

    public boolean isOkButtonLongPressDisabled() {
        return mIsOkButtonLongPressDisabled;
    }

    public void setOkButtonLongPressDisabled(boolean enable) {
        mIsOkButtonLongPressDisabled = enable;
        persistState();
    }

    public String getLastPlaylistId() {
        return mLastPlaylistId;
    }

    public void setLastPlaylistId(String playlistId) {
        mLastPlaylistId = playlistId;
        persistState();
    }

    public String getLastPlaylistTitle() {
        return mLastPlaylistTitle;
    }

    public void setLastPlaylistTitle(String playlistTitle) {
        mLastPlaylistTitle = playlistTitle;
        persistState();
    }

    public int getPlaylistOrder(String playlistId) {
        Integer order = mPlaylistOrder.get(playlistId);
        return order != null ? order : -1; // default order unpredictable (depends on site prefs)
    }

    public void setPlaylistOrder(String playlistId, int playlistOrder) {
        if (playlistOrder == -1) {
            mPlaylistOrder.remove(playlistId);
        } else {
            mPlaylistOrder.put(playlistId, playlistOrder);
        }
        persistState();
    }

    public List<Video> getPendingStreams() {
        return Collections.unmodifiableList(mPendingStreams);
    }

    public boolean containsPendingStream(Video video) {
        if (video == null || video.videoId == null) {
            return false;
        }

        return Helpers.containsIf(mPendingStreams, item -> video.videoId.equals(item.videoId));
    }

    public void addPendingStream(Video video) {
        if (video == null || video.videoId == null || containsPendingStream(video)) {
            return;
        }

        mPendingStreams.add(video);
        persistState();
    }

    public void removePendingStream(Video video) {
        if (video == null || video.videoId == null || !containsPendingStream(video)) {
            return;
        }

        Helpers.removeIf(mPendingStreams, item -> video.videoId.equals(item.videoId));
        persistState();
    }

    public boolean isGlobalClockEnabled() {
        return mIsGlobalClockEnabled;
    }

    public void setGlobalClockEnabled(boolean enable) {
        mIsGlobalClockEnabled = enable;
        persistState();
    }

    public String getSettingsPassword() {
        return mSettingsPassword;
    }

    public void setSettingsPassword(String password) {
        mSettingsPassword = password;

        persistState();
    }

    public String getMasterPassword() {
        return mMasterPassword;
    }

    public void setMasterPassword(String password) {
        mMasterPassword = password;

        persistState();
    }

    public boolean isChildModeEnabled() {
        return mIsChildModeEnabled;
    }

    public void setChildModeEnabled(boolean enable) {
        mIsChildModeEnabled = enable;

        persistState();
    }

    public boolean isHistoryEnabled() {
        return mHistoryState == HISTORY_ENABLED;
    }

    public void setHistoryEnabled(boolean enabled) {
        setHistoryState(enabled ? HISTORY_ENABLED : HISTORY_AUTO);
    }

    public int getHistoryState() {
        return mHistoryState;
    }

    public void setHistoryState(int historyState) {
        mHistoryState = historyState;

        persistState();
    }

    public int getVersionCode() {
        return mVersionCode;
    }

    public void setVersionCode(int code) {
        mVersionCode = code;

        persistState();
    }

    public boolean isSelectChannelSectionEnabled() {
        return mIsSelectChannelSectionEnabled;
    }

    public void setSelectChannelSectionEnabled(boolean enabled) {
        mIsSelectChannelSectionEnabled = enabled;

        persistState();
    }

    public boolean isOldUpdateNotificationsEnabled() {
        return mIsOldUpdateNotificationsEnabled;
    }

    public void setOldUpdateNotificationsEnabled(boolean enable) {
        mIsOldUpdateNotificationsEnabled = enable;
        persistState();
    }

    public boolean isFullscreenModeEnabled() {
        return mIsFullscreenModeEnabled;
    }

    public void setFullscreenModeEnabled(boolean enable) {
        mIsFullscreenModeEnabled = enable;
        persistState();
    }

    public Video getSelectedItem(int sectionId) {
        return mSelectedItems.get(sectionId);
    }

    public void setSelectedItem(int sectionId, Video item) {
        if (item == null) {
            return;
        }

        mSelectedItems.put(sectionId, item);

        persistState();
    }

    public void removeSelectedItem(int sectionId) {
        mSelectedItems.remove(sectionId);
    }

    public List<String> getChangelog() {
        return mChangelog;
    }

    public void setChangelog(List<String> changelog) {
        mChangelog = changelog;
        persistState();
    }

    public boolean isFirstUseTooltipEnabled() {
        return mIsFirstUseTooltipEnabled;
    }

    public void setFirstUseTooltipEnabled(boolean enable) {
        mIsFirstUseTooltipEnabled = enable;
        persistState();
    }

    public boolean isDeviceSpecificBackupEnabled() {
        return mIsDeviceSpecificBackupEnabled;
    }

    public void setDeviceSpecificBackupEnabled(boolean enable) {
        mIsDeviceSpecificBackupEnabled = enable;
        persistState();
    }

    public int getGDriveBackupFreqDays() {
        return mGDriveBackupFreqDays;
    }

    public void setGDriveBackupFreqDays(int freqDays) {
        mGDriveBackupFreqDays = freqDays;
        persistState();
    }

    public int getLocalDriveBackupFreqDays() {
        return mLocalDriveBackupFreqDays;
    }

    public void setLocalDriveBackupFreqDays(int freqDays) {
        mLocalDriveBackupFreqDays = freqDays;
        persistState();
    }

    public boolean isRemapSToSpeedToggleEnabled() {
        return mIsRemapSToSpeedToggleEnabled;
    }

    public void setRemapSToSpeedToggleEnabled(boolean enable) {
        mIsRemapSToSpeedToggleEnabled = enable;
        persistState();
    }

    public int getDpadUpDownAction() {
        return mDpadUpDownAction;
    }

    public void setDpadUpDownAction(int action) {
        mDpadUpDownAction = action;
        persistState();
    }

    public int getNextPreviousAction() {
        return mNextPreviousAction;
    }

    public void setNextPreviousAction(int action) {
        mNextPreviousAction = action;
        persistState();
    }

    public int getFastForwardRewindAction() {
        return mFastForwardRewindAction;
    }

    public void setFastForwardRewindAction(int action) {
        mFastForwardRewindAction = action;
        persistState();
    }

    public int getPageUpDownAction() {
        return mPageUpDownAction;
    }

    public void setPageUpDownAction(int action) {
        mPageUpDownAction = action;
        persistState();
    }

    public int getChannelUpDownAction() {
        return mChannelUpDownAction;
    }

    public void setChannelUpDownAction(int action) {
        mChannelUpDownAction = action;
        persistState();
    }

    /**
     * Synchronized because persistStateInt() may run while settings are being changed.
     */
    private synchronized void restoreState() {
        loadDefaults();

        try {
            JsonStore.readInto(mFile, this);
        } catch (Exception | LinkageError e) {
            Log.e(TAG, "restoreState: cannot parse stored data, using defaults: %s", e);
            loadDefaults();
        }

        if (mPlaylistOrder == null) {
            mPlaylistOrder = new HashMap<>();
        }

        if (mPendingStreams == null) {
            mPendingStreams = new ArrayList<>();
        }

        if (mSelectedItems == null) {
            mSelectedItems = new HashMap<>();
        }

        if (mChangelog == null) {
            mChangelog = new ArrayList<>();
        }
    }

    private void loadDefaults() {
        mAppExitShortcut = EXIT_DOUBLE_BACK;
        mPlayerExitShortcut = EXIT_SINGLE_BACK;
        mSearchExitShortcut = EXIT_SINGLE_BACK;
        mIsReturnToLauncherEnabled = false;
        mBackgroundShortcut = BACKGROUND_PLAYBACK_SHORTCUT_HOME_BACK;
        mIsHideShortsFromSubscriptionsEnabled = false;
        mIsHideUpcomingEnabled = false;
        mIsProxyEnabled = false;
        mIsBridgeCheckEnabled = true;
        mIsOkButtonLongPressDisabled = false;
        mLastPlaylistId = null;
        mLastPlaylistTitle = null;
        mIsRemapNumbersToSpeedEnabled = false;
        mIsRemapPlayToOKEnabled = false;
        mDpadUpDownAction = ACTION_UNDEFINED;
        mNextPreviousAction = ACTION_UNDEFINED;
        mFastForwardRewindAction = ACTION_UNDEFINED;
        mPageUpDownAction = ACTION_UNDEFINED;
        mChannelUpDownAction = ACTION_UNDEFINED;
        mIsHideShortsFromHomeEnabled = false;
        mIsHideShortsFromHistoryEnabled = false;
        mIsVPNEnabled = false;
        mIsGlobalClockEnabled = true;
        mSettingsPassword = null;
        mMasterPassword = null;
        mIsChildModeEnabled = false;
        mHistoryState = HISTORY_AUTO;
        mVersionCode = -1;
        mIsSelectChannelSectionEnabled = true;
        mIsOldUpdateNotificationsEnabled = false;
        mIsRememberSubscriptionsPositionEnabled = false;
        mIsRememberPinnedPositionEnabled = false;
        mIsRemapDpadLeftToVolumeEnabled = false;
        mIsHideWatchedFromNotificationsEnabled = false;
        mChangelog = new ArrayList<>();
        mPlaylistOrder = new HashMap<>();
        mPendingStreams = new ArrayList<>();
        mIsFullscreenModeEnabled = true;
        mSelectedItems = new HashMap<>();
        mIsFirstUseTooltipEnabled = true;
        mIsDeviceSpecificBackupEnabled = false;
        mGDriveBackupFreqDays = -1;
        mLocalDriveBackupFreqDays = 1;
        mIsRemapSToSpeedToggleEnabled = true;
        mSchema = 1;
    }

    public void persistNow() {
        Utils.post(mPersistStateInt);
    }

    /** Synchronous write for backup flush. */
    public void persistNowSync() {
        persistStateInt();
    }

    private void persistState() {
        Utils.postDelayed(mPersistStateInt, 10_000);
    }

    private synchronized void persistStateInt() {
        JsonStore.writeJson(mFile, this);
    }
}
