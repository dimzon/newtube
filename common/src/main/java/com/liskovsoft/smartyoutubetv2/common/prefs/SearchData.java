package com.liskovsoft.smartyoutubetv2.common.prefs;

import android.annotation.SuppressLint;
import android.content.Context;

import androidx.annotation.Keep;

import com.google.gson.annotations.Expose;
import com.google.gson.annotations.SerializedName;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.sharedutils.storage.JsonStore;
import com.liskovsoft.sharedutils.storage.StoragePaths;

import java.io.File;

@Keep
public class SearchData {
    public static final int SPEECH_RECOGNIZER_SYSTEM = 0;
    public static final int SPEECH_RECOGNIZER_INTENT = 1;
    public static final int SPEECH_RECOGNIZER_GOTEV = 2;
    private static final String TAG = SearchData.class.getSimpleName();
    private static final String SETTINGS_FILE = "search.json";
    @SuppressLint("StaticFieldLeak")
    private static SearchData sInstance;
    private final File mFile;
    @Expose
    @SerializedName("schema")
    private int mSchema = 1;
    @Expose
    @SerializedName("instantVoiceSearchEnabled")
    private boolean mIsInstantVoiceSearchEnabled;
    @Expose
    @SerializedName("searchOptions")
    private int mSearchOptions;
    @Expose
    @SerializedName("focusOnResultsEnabled")
    private boolean mIsFocusOnResultsEnabled;
    @Expose
    @SerializedName("keyboardAutoShowEnabled")
    private boolean mIsKeyboardAutoShowEnabled;
    @Expose
    @SerializedName("tempBackgroundModeEnabled")
    private boolean mIsTempBackgroundModeEnabled;
    @Expose
    @SerializedName("speechRecognizerType")
    private int mSpeechRecognizerType;
    private Class<?> mTempBackgroundModeClass;
    @Expose
    @SerializedName("trendingSearchesEnabled")
    private boolean mIsTrendingSearchesEnabled;
    @Expose
    @SerializedName("searchHistoryDisabled")
    private boolean mIsSearchHistoryDisabled;
    @Expose
    @SerializedName("popularSearchesDisabled")
    private boolean mIsPopularSearchesDisabled;
    @Expose
    @SerializedName("keyboardFixEnabled")
    private boolean mIsKeyboardFixEnabled;
    @Expose
    @SerializedName("typingCorrectionDisabled")
    private boolean mIsTypingCorrectionDisabled;

    private SearchData(Context context) {
        mFile = StoragePaths.settingsFile(context, SETTINGS_FILE);
        restoreData();
    }

    public static SearchData instance(Context context) {
        if (sInstance == null) {
            sInstance = new SearchData(context.getApplicationContext());
        }

        return sInstance;
    }

    public boolean isInstantVoiceSearchEnabled() {
        return mIsInstantVoiceSearchEnabled;
    }

    public void setInstantVoiceSearchEnabled(boolean enabled) {
        mIsInstantVoiceSearchEnabled = enabled;
        persistData();
    }

    public boolean isFocusOnResultsEnabled() {
        return mIsFocusOnResultsEnabled;
    }

    public void setFocusOnResultsEnabled(boolean enabled) {
        mIsFocusOnResultsEnabled = enabled;
        persistData();
    }

    public int getSearchOptions() {
        return mSearchOptions;
    }

    public void setSearchOptions(int searchOptions) {
        mSearchOptions = searchOptions;
        persistData();
    }

    public boolean isKeyboardAutoShowEnabled() {
        return mIsKeyboardAutoShowEnabled;
    }

    public void setKeyboardAutoShowEnabled(boolean enabled) {
        mIsKeyboardAutoShowEnabled = enabled;
        persistData();
    }

    public boolean isKeyboardFixEnabled() {
        return mIsKeyboardFixEnabled;
    }

    public void setKeyboardFixEnabled(boolean enabled) {
        mIsKeyboardFixEnabled = enabled;
        persistData();
    }

    public boolean isTypingCorrectionDisabled() {
        return mIsTypingCorrectionDisabled;
    }

    public void setTypingCorrectionDisabled(boolean disabled) {
        mIsTypingCorrectionDisabled = disabled;
        persistData();
    }

    public void setTrendingSearchesEnabled(boolean enabled) {
        mIsTrendingSearchesEnabled = enabled;
        persistData();
    }

    public boolean isTrendingSearchesEnabled() {
        return mIsTrendingSearchesEnabled;
    }

    public boolean isTempBackgroundModeEnabled() {
        return mIsTempBackgroundModeEnabled;
    }

    public void setTempBackgroundModeEnabled(boolean enabled) {
        mIsTempBackgroundModeEnabled = enabled;
        persistData();
    }

    public Class<?> getTempBackgroundModeClass() {
        return mTempBackgroundModeClass;
    }

    public void setTempBackgroundModeClass(Class<?> clazz) {
        mTempBackgroundModeClass = clazz;
    }

    public int getSpeechRecognizerType() {
        return mSpeechRecognizerType;
    }

    public void setSpeechRecognizerType(int type) {
        mSpeechRecognizerType = type;
        persistData();
    }

    public boolean isSearchHistoryDisabled() {
        return mIsSearchHistoryDisabled;
    }

    public void setSearchHistoryDisabled(boolean disabled) {
        mIsSearchHistoryDisabled = disabled;
        persistData();
    }

    public boolean isPopularSearchesDisabled() {
        return mIsPopularSearchesDisabled;
    }

    public void setPopularSearchesDisabled(boolean disabled) {
        mIsPopularSearchesDisabled = disabled;
        persistData();
    }

    public void persistNowSync() {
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
    }

    private void loadDefaults() {
        // WARN: Don't enable Instant Voice Search
        // Serious bug on Nvidia Shield. Can't type anything with soft keyboard.
        // Other devices probably affected too.
        mIsInstantVoiceSearchEnabled = false;
        mSearchOptions = 0;
        mIsFocusOnResultsEnabled = true;
        mIsKeyboardAutoShowEnabled = false;
        mIsTempBackgroundModeEnabled = false;
        mSpeechRecognizerType = SPEECH_RECOGNIZER_SYSTEM;
        mIsTrendingSearchesEnabled = true;
        mIsSearchHistoryDisabled = false;
        mIsPopularSearchesDisabled = false;
        mIsKeyboardFixEnabled = false;
        mIsTypingCorrectionDisabled = false;
        mSchema = 1;
    }

    private void persistData() {
        JsonStore.writeJson(mFile, this);
    }
}
