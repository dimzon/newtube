package com.liskovsoft.smartyoutubetv2.common.prefs;

import android.annotation.SuppressLint;
import android.content.Context;
import android.os.Build.VERSION;

import androidx.annotation.Keep;

import com.google.gson.annotations.Expose;
import com.google.gson.annotations.SerializedName;
import com.liskovsoft.mediaserviceinterfaces.data.SponsorSegment;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.sharedutils.prefs.GlobalPreferences;
import com.liskovsoft.sharedutils.storage.JsonStore;
import com.liskovsoft.sharedutils.storage.StoragePaths;
import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.SponsorBlockController.SegmentAction;

import java.io.File;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

@Keep
public class SponsorBlockData {
    private static final String TAG = SponsorBlockData.class.getSimpleName();
    private static final String SETTINGS_FILE = "sponsor_block.json";
    public static final int ACTION_UNDEFINED = -1;
    public static final int ACTION_SKIP_ONLY = 0;
    public static final int ACTION_SKIP_WITH_TOAST = 1;
    public static final int ACTION_SHOW_DIALOG = 2;
    public static final int ACTION_DO_NOTHING = 3;
    @SuppressLint("StaticFieldLeak")
    private static SponsorBlockData sInstance;
    private final Context mContext;
    private final File mFile;
    @Expose
    @SerializedName("schema")
    private int mSchema = 1;
    @Expose
    @SerializedName("sponsorBlockEnabled")
    private boolean mIsSponsorBlockEnabled;
    @Expose
    @SerializedName("colorCategories")
    private Set<String> mColorCategories;
    @Expose
    @SerializedName("actions")
    private Set<SegmentAction> mActions;
    @Expose
    @SerializedName("excludedChannels")
    private Set<String> mExcludedChannels;
    @Expose
    @SerializedName("dontSkipSegmentAgainEnabled")
    private boolean mIsDontSkipSegmentAgainEnabled;
    @Expose
    @SerializedName("paidContentNotificationEnabled")
    private boolean mIsPaidContentNotificationEnabled;
    @Expose
    @SerializedName("ignoredDurationMs")
    private long mIgnoredDurationMs;
    private Map<String, Integer> mSegmentLocalizedMapping;
    private Map<String, Integer> mSegmentColorMapping;
    private Set<String> mAllCategories;

    private SponsorBlockData(Context context) {
        mContext = context.getApplicationContext();
        mFile = StoragePaths.settingsFile(mContext, SETTINGS_FILE);
        initLocalizedMapping();
        initColorMapping();
        initAllCategories();
        restoreState();
    }

    public static SponsorBlockData instance(Context context) {
        if (sInstance == null) {
            sInstance = new SponsorBlockData(context.getApplicationContext());
        }

        return sInstance;
    }

    private void initLocalizedMapping() {
        mSegmentLocalizedMapping = new HashMap<>();
        mSegmentLocalizedMapping.put(SponsorSegment.CATEGORY_SPONSOR, R.string.content_block_sponsor);
        mSegmentLocalizedMapping.put(SponsorSegment.CATEGORY_INTRO, R.string.content_block_intro);
        mSegmentLocalizedMapping.put(SponsorSegment.CATEGORY_OUTRO, R.string.content_block_outro);
        mSegmentLocalizedMapping.put(SponsorSegment.CATEGORY_SELF_PROMO, R.string.content_block_self_promo);
        mSegmentLocalizedMapping.put(SponsorSegment.CATEGORY_INTERACTION, R.string.content_block_interaction);
        mSegmentLocalizedMapping.put(SponsorSegment.CATEGORY_MUSIC_OFF_TOPIC, R.string.content_block_music_off_topic);
        mSegmentLocalizedMapping.put(SponsorSegment.CATEGORY_PREVIEW_RECAP, R.string.content_block_preview_recap);
        mSegmentLocalizedMapping.put(SponsorSegment.CATEGORY_POI_HIGHLIGHT, R.string.content_block_highlight);
        mSegmentLocalizedMapping.put(SponsorSegment.CATEGORY_FILLER, R.string.content_block_filler);
    }

    private void initColorMapping() {
        mSegmentColorMapping = new HashMap<>();
        mSegmentColorMapping.put(SponsorSegment.CATEGORY_SPONSOR, R.color.green);
        mSegmentColorMapping.put(SponsorSegment.CATEGORY_INTRO, R.color.cyan);
        mSegmentColorMapping.put(SponsorSegment.CATEGORY_OUTRO, R.color.blue);
        mSegmentColorMapping.put(SponsorSegment.CATEGORY_SELF_PROMO, R.color.yellow);
        mSegmentColorMapping.put(SponsorSegment.CATEGORY_INTERACTION, R.color.magenta);
        mSegmentColorMapping.put(SponsorSegment.CATEGORY_MUSIC_OFF_TOPIC, R.color.orange_peel);
        mSegmentColorMapping.put(SponsorSegment.CATEGORY_PREVIEW_RECAP, R.color.light_blue);
        mSegmentColorMapping.put(SponsorSegment.CATEGORY_POI_HIGHLIGHT, R.color.light_pink);
        mSegmentColorMapping.put(SponsorSegment.CATEGORY_FILLER, R.color.electric_violet);
    }

    private void initAllCategories() {
        mAllCategories = new LinkedHashSet<>();
        mAllCategories.add(SponsorSegment.CATEGORY_SPONSOR);
        mAllCategories.add(SponsorSegment.CATEGORY_INTRO);
        mAllCategories.add(SponsorSegment.CATEGORY_OUTRO);
        mAllCategories.add(SponsorSegment.CATEGORY_INTERACTION);
        mAllCategories.add(SponsorSegment.CATEGORY_SELF_PROMO);
        mAllCategories.add(SponsorSegment.CATEGORY_MUSIC_OFF_TOPIC);
        mAllCategories.add(SponsorSegment.CATEGORY_PREVIEW_RECAP);
        mAllCategories.add(SponsorSegment.CATEGORY_POI_HIGHLIGHT);
        mAllCategories.add(SponsorSegment.CATEGORY_FILLER);
    }

    public Integer getLocalizedRes(String segmentCategory) {
        return mSegmentLocalizedMapping.get(segmentCategory);
    }

    public Integer getColorRes(String segmentCategory) {
        return mSegmentColorMapping.get(segmentCategory);
    }

    public Set<String> getAllCategories() {
        return Collections.unmodifiableSet(mAllCategories);
    }

    public Set<String> getEnabledCategories() {
        Set<String> enabledCategories = new HashSet<>();

        for (SegmentAction action : mActions) {
            if (action.actionType != ACTION_DO_NOTHING) {
                enabledCategories.add(action.segmentCategory);
            }
        }

        enabledCategories.addAll(mColorCategories);

        return Collections.unmodifiableSet(enabledCategories);
    }

    public void enableColorMarker(String segmentCategory) {
        mColorCategories.add(segmentCategory);
        persistState();
    }

    public void disableColorMarker(String segmentCategory) {
        mColorCategories.remove(segmentCategory);
        persistState();
    }

    public boolean isColorMarkerEnabled(String segmentCategory) {
        return mColorCategories.contains(segmentCategory);
    }

    public boolean isColorMarkersEnabled() {
        return !mColorCategories.isEmpty();
    }

    public void excludeChannel(String channelId) {
        mExcludedChannels.add(channelId);
        persistState();
    }

    public void stopExcludingChannel(String channelId) {
        mExcludedChannels.remove(channelId);
        persistState();
    }

    public boolean isChannelExcluded(String channelId) {
        return mExcludedChannels.contains(channelId);
    }

    public void toggleExcludeChannel(String channelId) {
        if (channelId == null) {
            return;
        }

        if (isChannelExcluded(channelId)) {
            stopExcludingChannel(channelId);
        } else {
            excludeChannel(channelId);
        }
    }

    public Set<SegmentAction> getActions() {
        return Collections.unmodifiableSet(mActions);
    }

    public int getAction(String segmentCategory) {
        for (SegmentAction action : mActions) {
            if (Helpers.equals(action.segmentCategory, segmentCategory)) {
                return action.actionType;
            }
        }

        return ACTION_UNDEFINED;
    }

    public void setAction(String segmentCategory, int actionType) {
        for (SegmentAction action : mActions) {
            if (Helpers.equals(action.segmentCategory, segmentCategory)) {
                action.actionType = actionType;
                break;
            }
        }

        persistState();
    }

    public boolean isSponsorBlockEnabled() {
        return mIsSponsorBlockEnabled;
    }

    public void setSponsorBlockEnabled(boolean enabled) {
        mIsSponsorBlockEnabled = enabled;
        persistState();
    }

    public boolean isActionsEnabled() {
        for (SegmentAction action : mActions) {
            if (action.actionType != ACTION_DO_NOTHING) {
                return true;
            }
        }

        return false;
    }

    public boolean isDontSkipSegmentAgainEnabled() {
        return mIsDontSkipSegmentAgainEnabled;
    }

    public void setDontSkipSegmentAgainEnabled(boolean enabled) {
        mIsDontSkipSegmentAgainEnabled = enabled;
        persistState();
    }

    public boolean isPaidContentNotificationEnabled() {
        return mIsPaidContentNotificationEnabled;
    }

    public void setPaidContentNotificationEnabled(boolean enabled) {
        mIsPaidContentNotificationEnabled = enabled;
        persistState();
    }

    public long getIgnoredDurationMs() {
        return mIgnoredDurationMs;
    }

    public void setIgnoredDurationMs(long durationMs) {
        mIgnoredDurationMs = durationMs;
        persistState();
    }

    public boolean isAltServerEnabled() {
        return GlobalPreferences.instance(mContext).isContentBlockAltServerEnabled();
    }

    public void enableAltServer(boolean enabled) {
        GlobalPreferences.instance(mContext).setContentBlockAltServerEnabled(enabled);
    }

    public void persistNowSync() {
        persistState();
    }

    private synchronized void restoreState() {
        loadDefaults();

        try {
            JsonStore.readInto(mFile, this);
        } catch (Exception | LinkageError e) {
            Log.e(TAG, "restoreState: cannot parse stored data, using defaults: %s", e);
            loadDefaults();
        }

        if (mColorCategories == null) {
            mColorCategories = new LinkedHashSet<>(mAllCategories);
        }

        if (mExcludedChannels == null) {
            mExcludedChannels = new LinkedHashSet<>();
        }

        if (mActions == null) {
            mActions = new LinkedHashSet<>();
        }

        // Easy add new segments
        for (String segmentCategory : mAllCategories) {
            if (getAction(segmentCategory) == ACTION_UNDEFINED) {
                // Disable filler category by default
                // This category is very extreme and is recommended to be disabled by default because of that.
                if (SponsorSegment.CATEGORY_FILLER.equals(segmentCategory)) {
                    mActions.add(SegmentAction.from(segmentCategory, ACTION_DO_NOTHING));
                } else {
                    mActions.add(SegmentAction.from(segmentCategory, ACTION_SKIP_WITH_TOAST));
                }
            }
        }
    }

    private void loadDefaults() {
        mIsSponsorBlockEnabled = VERSION.SDK_INT > 19; // Android 4 may have memory problems
        mColorCategories = new LinkedHashSet<>(mAllCategories);
        mActions = new LinkedHashSet<>();
        mExcludedChannels = new LinkedHashSet<>();
        mIsDontSkipSegmentAgainEnabled = false;
        mIsPaidContentNotificationEnabled = false;
        mIgnoredDurationMs = 5_000;
        mSchema = 1;
    }

    private synchronized void persistState() {
        JsonStore.writeJson(mFile, this);
    }
}
