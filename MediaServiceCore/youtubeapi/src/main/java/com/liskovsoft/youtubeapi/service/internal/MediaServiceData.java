package com.liskovsoft.youtubeapi.service.internal;

import android.content.Context;

import androidx.annotation.Keep;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.gson.annotations.Expose;
import com.google.gson.annotations.SerializedName;
import com.liskovsoft.sharedutils.helpers.AppInfoHelpers;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.sharedutils.prefs.GlobalPreferences;
import com.liskovsoft.sharedutils.rx.RxHelper;
import com.liskovsoft.sharedutils.storage.JsonStore;
import com.liskovsoft.sharedutils.storage.StoragePaths;
import com.liskovsoft.youtubeapi.app.PoTokenGate;
import com.liskovsoft.youtubeapi.app.models.cached.AppInfoCached;
import com.liskovsoft.youtubeapi.app.models.cached.ClientDataCached;
import com.liskovsoft.youtubeapi.app.models.cached.PlayerDataCached;
import com.liskovsoft.youtubeapi.app.playerdata.NSigData;
import com.liskovsoft.youtubeapi.app.playerdata.PlayerExtractorCache;
import com.liskovsoft.youtubeapi.app.potokencloud.PoTokenResponse;
import com.liskovsoft.youtubeapi.service.YouTubeMediaItemService;

import java.io.File;
import java.util.UUID;

import io.reactivex.rxjava3.disposables.Disposable;
import kotlin.Triple;

@Keep
public class MediaServiceData {
    private static final String TAG = MediaServiceData.class.getSimpleName();
    private static final String SETTINGS_FILE = "media_service.json";
    public static final int FORMATS_NONE = 0;
    public static final int FORMATS_ALL = Integer.MAX_VALUE;
    public static final int FORMATS_DASH = 1;
    public static final int FORMATS_URL = 1 << 1;
    public static final int FORMATS_EXTENDED_HLS = 1 << 2;
    public static final int CONTENT_NONE = 0;
    public static final int CONTENT_MIXES = 1;
    public static final int CONTENT_WATCHED_HOME = 1 << 1;
    public static final int CONTENT_WATCHED_SUBSCRIPTIONS = 1 << 2;
    public static final int CONTENT_SHORTS_HOME = 1 << 3;
    public static final int CONTENT_SHORTS_SEARCH = 1 << 4;
    public static final int CONTENT_WATCHED_WATCH_LATER = 1 << 5;
    public static final int CONTENT_SHORTS_SUBSCRIPTIONS = 1 << 6;
    public static final int CONTENT_SHORTS_HISTORY = 1 << 7;
    public static final int CONTENT_UPCOMING_CHANNEL = 1 << 8;
    public static final int CONTENT_UPCOMING_HOME = 1 << 9;
    public static final int CONTENT_SHORTS_TRENDING = 1 << 10;
    public static final int CONTENT_UPCOMING_SUBSCRIPTIONS = 1 << 11;
    public static final int CONTENT_STREAMS_SUBSCRIPTIONS = 1 << 12;
    public static final int CONTENT_SHORTS_CHANNEL = 1 << 13;
    public static final int CONTENT_SHORTS_ALL = CONTENT_SHORTS_HOME | CONTENT_SHORTS_SEARCH
            | CONTENT_SHORTS_SUBSCRIPTIONS | CONTENT_SHORTS_HISTORY
            | CONTENT_SHORTS_TRENDING | CONTENT_SHORTS_CHANNEL;
    private static MediaServiceData sInstance;
    @Expose @SerializedName("schema") private int mSchema = 1;
    @Expose @SerializedName("screenId") private String mScreenId;
    @Expose @SerializedName("deviceId") private String mDeviceId;
    @Expose @SerializedName("oldAppVersion") private String mOldAppVersion;
    @Expose @SerializedName("videoInfoType") private int mVideoInfoType;
    @Expose @SerializedName("visitorCookie") private String mVisitorCookie;
    @Expose @SerializedName("enabledFormats") private int mEnabledFormats;
    @Expose @SerializedName("hiddenContent") private int mHiddenContent;
    private Disposable mPersistAction;
    private File mFile;
    private GlobalPreferences mGlobalPrefs;
    @Expose @SerializedName("poToken") private PoTokenResponse mPoToken;
    @Expose @SerializedName("appInfo") private AppInfoCached mAppInfo;
    @Expose @SerializedName("failedAppInfo") private AppInfoCached mFailedAppInfo;
    @Expose @SerializedName("playerData") private PlayerDataCached mPlayerData;
    @Expose @SerializedName("playerExtractorCache") private PlayerExtractorCache mPlayerExtractorCache;
    @Expose @SerializedName("clientData") private ClientDataCached mClientData;
    @Expose @SerializedName("nSigData") private NSigData mNSigData;
    @Expose @SerializedName("sigData") private NSigData mSigData;
    @Expose @SerializedName("moreSubtitlesUnlocked") private boolean mIsMoreSubtitlesUnlocked;
    @Expose @SerializedName("legacyUIEnabled") private boolean mIsLegacyUIEnabled;

    private MediaServiceData() {
        if (Helpers.isJUnitTest()) {
            Log.d(TAG, "JUnit test is running. Skipping data restore...");
            mEnabledFormats = FORMATS_ALL; // Debug
            mVideoInfoType = -1; // Required for testing
            return;
        }

        mGlobalPrefs = GlobalPreferences.sInstance;
        mFile = StoragePaths.settingsFile(mGlobalPrefs.getContext(), SETTINGS_FILE);

        restoreData();
    }

    @NonNull
    public static MediaServiceData instance() {
        if (sInstance == null) {
            if (GlobalPreferences.sInstance == null && !Helpers.isJUnitTest()) {
                throw new IllegalStateException("Can't init MediaServiceData. GlobalPreferences isn't initialized yet.");
            }
            sInstance = new MediaServiceData();
        }

        return sInstance;
    }

    public String getScreenId() {
        return mScreenId;
    }

    public void setScreenId(String screenId) {
        mScreenId = screenId;
        persistData();
    }

    /**
     * Unique per app instance
     */
    public String getDeviceId() {
        if (mDeviceId == null) {
            mDeviceId = UUID.randomUUID().toString();
            persistData();
        }

        return mDeviceId;
    }

    public void setDeviceId(String deviceId) {
        mDeviceId = deviceId;
        persistData();
    }
    
    public int getVideoInfoType() {
        return mVideoInfoType;
    }

    public void setVideoInfoType(int videoInfoType) {
        mVideoInfoType = videoInfoType;
        persistData();
    }

    public Triple<NSigData, NSigData, PlayerDataCached> getPlayerExtractorData() {
        return new Triple<>(mNSigData, mSigData, mPlayerData);
    }

    public void setPlayerExtractorData(NSigData nSigData, NSigData sigData, PlayerDataCached playerData) {
        mNSigData = nSigData;
        mSigData = sigData;
        mPlayerData = playerData;
        persistData();
    }

    @Nullable
    public PlayerExtractorCache getPlayerExtractorCache() {
        return mPlayerExtractorCache;
    }

    public void setPlayerExtractorCache(PlayerExtractorCache playerCache) {
        mPlayerExtractorCache = playerCache;
        persistData();
    }

    public String getVisitorCookie() {
        return mVisitorCookie;
    }

    public void setVisitorCookie(String visitorCookie) {
        mVisitorCookie = visitorCookie;
        persistData();
    }

    public boolean isFormatEnabled(int formats) {
        if (mEnabledFormats == FORMATS_NONE) {
            setFormatEnabled(FORMATS_DASH | FORMATS_URL, true);
        }

        return (mEnabledFormats & formats) == formats;
    }

    public void setFormatEnabled(int formats, boolean enable) {
        if (enable) {
            mEnabledFormats |= formats;
        } else {
            mEnabledFormats &= ~formats;
        }

        persistData();

        YouTubeMediaItemService.instance().invalidateCache(); // Remove current cached video
    }

    public boolean isContentHidden(int content) {
        return (mHiddenContent & content) == content;
    }

    public void setContentHidden(int content, boolean hide) {
        if (hide) {
            mHiddenContent |= content;
        } else {
            mHiddenContent &= ~content;
        }

        persistData();
    }

    public PoTokenResponse getPoToken() {
        return mPoToken;
    }

    public void setPoToken(PoTokenResponse poToken) {
        mPoToken = poToken;

        persistData();
    }

    public AppInfoCached getAppInfo() {
        return mAppInfo;
    }

    public void setAppInfo(AppInfoCached appInfo) {
        if (Helpers.equals(mAppInfo, appInfo)) {
            return;
        }

        mAppInfo = appInfo;

        persistData();
    }

    public AppInfoCached getFailedAppInfo() {
        return mFailedAppInfo;
    }

    public void setFailedAppInfo(AppInfoCached appInfo) {
        if (Helpers.equals(mFailedAppInfo, appInfo)) {
            return;
        }

        mFailedAppInfo = appInfo;

        persistData();
    }

    public ClientDataCached getClientData() {
        return mClientData;
    }

    public void setClientData(ClientDataCached clientData) {
        mClientData = clientData;

        persistData();
    }

    public boolean isMoreSubtitlesUnlocked() {
        return mIsMoreSubtitlesUnlocked;
    }

    public void setMoreSubtitlesUnlocked(boolean unlock) {
        mIsMoreSubtitlesUnlocked = unlock;
        persistData();

        YouTubeMediaItemService.instance().invalidateCache(); // Remove current cached video
    }

    public boolean isPotSupported() {
        return PoTokenGate.isWebPotSupported();
    }

    public boolean isLegacyUIEnabled() {
        return mIsLegacyUIEnabled;
    }

    public void setLegacyUIEnabled(boolean enable) {
        mIsLegacyUIEnabled = enable;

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

        String appVersion = AppInfoHelpers.getAppVersionName(mGlobalPrefs.getContext());

        boolean isAppUpdated = mOldAppVersion != null && !Helpers.equals(mOldAppVersion, appVersion);

        if (isAppUpdated) {
            resetSensitiveData();
        }

        mOldAppVersion = appVersion;
    }

    private void loadDefaults() {
        mSchema = 1;
        mScreenId = null;
        mDeviceId = null;
        mOldAppVersion = null;
        mVideoInfoType = -1;
        mVisitorCookie = null;
        mEnabledFormats = FORMATS_DASH | FORMATS_URL;
        mHiddenContent = CONTENT_SHORTS_SUBSCRIPTIONS | CONTENT_SHORTS_HISTORY | CONTENT_UPCOMING_HOME;
        mPoToken = null;
        mAppInfo = null;
        mFailedAppInfo = null;
        mPlayerData = null;
        mPlayerExtractorCache = null;
        mClientData = null;
        mNSigData = null;
        mSigData = null;
        mIsMoreSubtitlesUnlocked = false;
        mIsLegacyUIEnabled = false;
    }

    private synchronized void persistDataInt() {
        if (mFile == null) {
            return;
        }

        JsonStore.writeJson(mFile, this);
    }

    public void persistNow() {
        RxHelper.disposeActions(mPersistAction);

        mPersistAction = RxHelper.runAsync(this::persistDataInt);
    }

    /** Synchronous flush for backup (runs on the backup worker thread). */
    public void persistNowSync() {
        persistDataInt();
    }

    private void persistData() {
        RxHelper.disposeActions(mPersistAction);

        // Improve memory usage by merging multiple persist requests
        mPersistAction = RxHelper.runAsync(this::persistDataInt, 5_000);
    }

    private void resetSensitiveData() {
        mVideoInfoType = -1;
        mFailedAppInfo = null;
    }
}
