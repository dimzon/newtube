package com.liskovsoft.sharedutils.prefs;

import android.annotation.SuppressLint;
import android.content.Context;

import androidx.annotation.Keep;
import androidx.annotation.Nullable;

import com.google.gson.annotations.Expose;
import com.google.gson.annotations.SerializedName;
import com.liskovsoft.sharedutils.helpers.DateHelper;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.sharedutils.storage.JsonStore;
import com.liskovsoft.sharedutils.storage.StoragePaths;

import java.io.File;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Device-wide preferences shared between modules. Persisted as
 * {@code files/userdata/settings/global.json} (part of the backup).
 */
@Keep
final public class GlobalPreferences {
    private static final String TAG = GlobalPreferences.class.getSimpleName();
    private static final String SETTINGS_FILE = "global.json";
    public static final String PLAYLIST_TYPE_RECOMMENDATIONS = "playlist_type_recommendations";
    public static final String PLAYLIST_TYPE_SUBSCRIPTIONS = "playlist_type_subscriptions";
    public static final String PLAYLIST_TYPE_HISTORY = "playlist_type_history";
    @SuppressLint("StaticFieldLeak")
    public static GlobalPreferences sInstance;
    private static final List<Runnable> sCallbacks = new CopyOnWriteArrayList<>(); // fix ConcurrentModificationException
    private final Context mContext;
    private final File mFile;

    @Expose
    @SerializedName("recommendedPlaylistType")
    private String mRecommendedPlaylistType;
    @Expose
    @SerializedName("preferredLanguage")
    private String mPreferredLanguage;
    @Expose
    @SerializedName("preferredCountry")
    private String mPreferredCountry;
    @Expose
    @SerializedName("channelsServiceEnabled")
    private boolean mChannelsServiceEnabled;
    @Expose
    @SerializedName("fakeSniEnabled")
    private boolean mFakeSniEnabled;
    @Expose
    @SerializedName("contentBlockAltServerEnabled")
    private boolean mContentBlockAltServerEnabled;
    @Expose
    @SerializedName("is24HourLocaleEnabled")
    @Nullable
    private Boolean mIs24HourLocaleEnabled;
    @Expose
    @SerializedName("winnerSourceHint")
    private String mWinnerSourceHint;

    private GlobalPreferences(Context context) {
        mContext = context.getApplicationContext();
        mFile = StoragePaths.settingsFile(mContext, SETTINGS_FILE);
        restoreData();
    }

    public static GlobalPreferences instance(Context context) {
        if (sInstance == null) {
            sInstance = new GlobalPreferences(context);

            for (Runnable callback : sCallbacks) {
                new Thread(callback).start(); // fix network on main thread exception
            }

            // make callbacks garbage collected
            sCallbacks.clear();
        }

        return sInstance;
    }

    public static void setOnInit(Runnable callback) {
        // Fix lost account after reboot bug
        if (sInstance == null) {
            sCallbacks.add(callback);
        } else {
            new Thread(callback).start(); // fix network on main thread exception
        }
    }

    public static boolean isInitialized() {
        return sInstance != null && sInstance.getContext() != null;
    }

    @Nullable
    public static Context context() {
        return sInstance != null ? sInstance.getContext() : null;
    }

    @Nullable
    public Context getContext() {
        return mContext;
    }

    public String getRecommendedPlaylistType() {
        return mRecommendedPlaylistType;
    }

    public void setRecommendedPlaylistType(String type) {
        mRecommendedPlaylistType = type;
        persistData();
    }

    public String getPreferredLanguage() {
        return mPreferredLanguage;
    }

    public void setPreferredLanguage(String langData) {
        mPreferredLanguage = langData;
        persistData();
    }

    public String getPreferredCountry() {
        return mPreferredCountry;
    }

    public void setPreferredCountry(String countryData) {
        mPreferredCountry = countryData;
        persistData();
    }

    public boolean isChannelsServiceEnabled() {
        return mChannelsServiceEnabled;
    }

    public void setChannelsServiceEnabled(boolean enable) {
        mChannelsServiceEnabled = enable;
        persistData();
    }

    /** Fake-SNI (DPI bypass) mode; on by default. */
    public boolean isFakeSniEnabled() {
        return mFakeSniEnabled;
    }

    public void setFakeSniEnabled(boolean enable) {
        mFakeSniEnabled = enable;
        persistData();
    }

    public boolean isContentBlockAltServerEnabled() {
        return mContentBlockAltServerEnabled;
    }

    public void setContentBlockAltServerEnabled(boolean enable) {
        mContentBlockAltServerEnabled = enable;
        persistData();
    }

    public boolean is24HourLocaleEnabled() {
        return mIs24HourLocaleEnabled != null ? mIs24HourLocaleEnabled : DateHelper.is24HourLocale();
    }

    public void set24HourLocaleEnabled(boolean enable) {
        mIs24HourLocaleEnabled = enable;
        persistData();
    }

    public String getWinnerSourceHint() {
        return mWinnerSourceHint;
    }

    public void setWinnerSourceHint(String id) {
        mWinnerSourceHint = id;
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
        mRecommendedPlaylistType = PLAYLIST_TYPE_RECOMMENDATIONS;
        mPreferredLanguage = null;
        mPreferredCountry = null;
        mChannelsServiceEnabled = true;
        mFakeSniEnabled = true;
        mContentBlockAltServerEnabled = false;
        mIs24HourLocaleEnabled = null;
        mWinnerSourceHint = null;
    }

    private synchronized void persistData() {
        JsonStore.writeJson(mFile, this);
    }
}
