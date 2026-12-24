package com.liskovsoft.smartyoutubetv2.common.prefs;

import android.annotation.SuppressLint;
import android.content.Context;
import android.text.TextUtils;

import androidx.annotation.Keep;
import androidx.annotation.Nullable;

import com.google.gson.annotations.Expose;
import com.google.gson.annotations.SerializedName;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.sharedutils.storage.JsonStore;
import com.liskovsoft.sharedutils.storage.SecureJson;
import com.liskovsoft.sharedutils.storage.StoragePaths;

import java.io.File;

/**
 * Phone settings of the Yandex voice-over translation (ported from the MIT SmartTube VOT patch,
 * plus the adaptive ducking switch of the NewTube port).
 *
 * <p>User-visible settings live in {@code files/userdata/settings/vot.json} (part of the backup);
 * the Yandex OAuth token and account identity live in the secure accounts file
 * ({@code files/secure/accounts.json}, section {@code vot}).
 */
@Keep
public class VotData {
    private static final String SETTINGS_FILE = "vot.json";
    private static final String SECURE_FILE = "accounts.json";
    private static final String SECURE_SECTION = "vot";
    private static final String TAG = VotData.class.getSimpleName();
    private static final int DEFAULT_ORIGINAL_VOLUME_PERCENT = 5;
    private static final int DEFAULT_TRANSLATION_VOLUME_PERCENT = 100;
    public static final int MAX_TRANSLATION_VOLUME_PERCENT = 150;

    @SuppressLint("StaticFieldLeak")
    private static VotData sInstance;

    private final File mFile;
    private final File mSecureFile;
    @Expose @SerializedName("livelyVoiceEnabled") private boolean mLivelyVoiceEnabled = true;
    @Expose @SerializedName("originalVolumePercent") private int mOriginalVolumePercent = DEFAULT_ORIGINAL_VOLUME_PERCENT;
    @Expose @SerializedName("translationVolumePercent") private int mTranslationVolumePercent = DEFAULT_TRANSLATION_VOLUME_PERCENT;
    @Expose @SerializedName("autoTranslateEnabled") private boolean mAutoTranslateEnabled;
    @Expose @SerializedName("preferYoutubeAutoDub") private boolean mPreferYoutubeAutoDub;
    @Expose @SerializedName("commentTranslateEnabled") private boolean mCommentTranslateEnabled = true;
    @Expose @SerializedName("adaptiveDuckingEnabled") private boolean mAdaptiveDuckingEnabled = true;

    private final TokenState mToken = new TokenState();

    @Keep
    private static final class TokenState {
        @Expose @SerializedName("accessToken") String accessToken = "";
        @Expose @SerializedName("accountId") String accountId = "";
        @Expose @SerializedName("accountName") String accountName = "";
    }

    private VotData(Context context) {
        Context app = context.getApplicationContext();
        mFile = StoragePaths.settingsFile(app, SETTINGS_FILE);
        mSecureFile = StoragePaths.secureFile(app, SECURE_FILE);
        restoreSettings();
        restoreToken();
    }

    public static VotData instance(Context context) {
        if (sInstance == null) {
            sInstance = new VotData(context);
        }
        return sInstance;
    }

    public String getOAuthToken() {
        return mToken.accessToken != null ? mToken.accessToken : "";
    }

    public void setOAuthToken(String token) {
        String normalized = normalizeToken(token);
        if (!normalized.equals(getOAuthToken())) {
            // A different account's token invalidates the cached Yandex profile name.
            mToken.accountId = "";
            mToken.accountName = "";
        }
        mToken.accessToken = normalized;
        persistToken();
    }

    public void clearOAuthToken() {
        mToken.accessToken = "";
        mToken.accountId = "";
        mToken.accountName = "";
        persistToken();
    }

    public boolean hasOAuthToken() {
        return !TextUtils.isEmpty(getOAuthToken());
    }

    @Nullable
    public String getOAuthAccountName() {
        String name = mToken.accountName;
        return TextUtils.isEmpty(name) ? null : name;
    }

    @Nullable
    public String getOAuthAccountId() {
        String id = mToken.accountId;
        return TextUtils.isEmpty(id) ? null : id;
    }

    /** Stores the verified Yandex profile if the token did not change meanwhile. */
    public boolean setOAuthAccountIfTokenMatches(String token, String id, String name) {
        String normalized = normalizeToken(token);
        if (normalized.isEmpty() || !normalized.equals(getOAuthToken())) {
            return false;
        }
        mToken.accountId = id != null ? id : "";
        mToken.accountName = name != null ? name : "";
        persistToken();
        return true;
    }

    /** Clears a token Yandex rejected (401) only if it is still the active one. */
    public boolean clearOAuthTokenIfMatches(String token) {
        String normalized = normalizeToken(token);
        if (normalized.isEmpty() || !normalized.equals(getOAuthToken())) {
            return false;
        }
        clearOAuthToken();
        return true;
    }

    public boolean isLivelyVoiceEnabled() {
        // The user's opt-in for lively voices; VotClient only sends lively when a token exists.
        return mLivelyVoiceEnabled;
    }

    public void setLivelyVoiceEnabled(boolean enabled) {
        mLivelyVoiceEnabled = enabled;
        persistSettings();
    }

    /** YouTube/original track level while translation plays (0–100%). */
    public int getOriginalVolumePercent() {
        return clampPercent(mOriginalVolumePercent);
    }

    public void setOriginalVolumePercent(int percent) {
        mOriginalVolumePercent = clampPercent(percent);
        persistSettings();
    }

    /** Russian voice-over level (0–150%). */
    public int getTranslationVolumePercent() {
        return clampTranslationVolume(mTranslationVolumePercent);
    }

    public void setTranslationVolumePercent(int percent) {
        mTranslationVolumePercent = clampTranslationVolume(percent);
        persistSettings();
    }

    public boolean isAutoTranslateEnabled() {
        return mAutoTranslateEnabled;
    }

    public void setAutoTranslateEnabled(boolean enabled) {
        mAutoTranslateEnabled = enabled;
        persistSettings();
    }

    public boolean isPreferYoutubeAutoDub() {
        return mPreferYoutubeAutoDub;
    }

    public void setPreferYoutubeAutoDub(boolean enabled) {
        mPreferYoutubeAutoDub = enabled;
        persistSettings();
    }

    public boolean isCommentTranslateEnabled() {
        return mCommentTranslateEnabled;
    }

    public void setCommentTranslateEnabled(boolean enabled) {
        mCommentTranslateEnabled = enabled;
        persistSettings();
    }

    public boolean isAdaptiveDuckingEnabled() {
        return mAdaptiveDuckingEnabled;
    }

    public void setAdaptiveDuckingEnabled(boolean enabled) {
        mAdaptiveDuckingEnabled = enabled;
        persistSettings();
    }

    public float getOriginalVolumeMultiplier() {
        return getOriginalVolumePercent() / 100f;
    }

    public float getTranslationVolumeMultiplier() {
        return getTranslationVolumePercent() / 100f;
    }

    public String getTokenPreview() {
        String token = getOAuthToken();
        if (TextUtils.isEmpty(token)) {
            return "";
        }
        if (token.length() <= 12) {
            return token.substring(0, 4) + "…";
        }
        return token.substring(0, 6) + "…" + token.substring(token.length() - 4);
    }

    private void restoreSettings() {
        loadDefaults();
        try {
            JsonStore.readInto(mFile, this);
        } catch (Exception | LinkageError e) {
            Log.e(TAG, "restoreSettings: cannot parse stored data, using defaults: %s", e);
            loadDefaults();
        }
    }

    private void loadDefaults() {
        mLivelyVoiceEnabled = true;
        mOriginalVolumePercent = DEFAULT_ORIGINAL_VOLUME_PERCENT;
        mTranslationVolumePercent = DEFAULT_TRANSLATION_VOLUME_PERCENT;
        mAutoTranslateEnabled = false;
        mPreferYoutubeAutoDub = false;
        mCommentTranslateEnabled = true;
        mAdaptiveDuckingEnabled = true;
    }

    private void restoreToken() {
        try {
            TokenState restored = SecureJson.readSectionInto(mSecureFile, SECURE_SECTION, new TokenState());
            if (restored != null) {
                mToken.accessToken = restored.accessToken;
                mToken.accountId = restored.accountId;
                mToken.accountName = restored.accountName;
            }
        } catch (Exception | LinkageError e) {
            Log.e(TAG, "restoreToken: cannot parse stored data: %s", e);
        }
        if (mToken.accessToken == null) {
            mToken.accessToken = "";
        }
        if (mToken.accountId == null) {
            mToken.accountId = "";
        }
        if (mToken.accountName == null) {
            mToken.accountName = "";
        }
    }

    private synchronized void persistSettings() {
        JsonStore.writeJson(mFile, this);
    }

    private synchronized void persistToken() {
        SecureJson.writeSection(mSecureFile, SECURE_SECTION, mToken);
    }

    private static String normalizeToken(String token) {
        if (token == null) {
            return "";
        }
        return token.trim().replaceAll("\\s+", "");
    }

    private static int clampPercent(int percent) {
        return Math.max(0, Math.min(100, percent));
    }

    private static int clampTranslationVolume(int percent) {
        return Math.max(0, Math.min(MAX_TRANSLATION_VOLUME_PERCENT, percent));
    }
}
