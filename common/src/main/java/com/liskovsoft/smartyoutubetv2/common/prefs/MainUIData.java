package com.liskovsoft.smartyoutubetv2.common.prefs;

import android.annotation.SuppressLint;
import android.content.Context;
import android.os.Build;

import androidx.annotation.Keep;

import com.google.gson.annotations.Expose;
import com.google.gson.annotations.SerializedName;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.sharedutils.storage.JsonStore;
import com.liskovsoft.sharedutils.storage.StoragePaths;
import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.dialogs.menu.providers.ContextMenuManager;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.dialogs.menu.providers.ContextMenuProvider;
import com.liskovsoft.smartyoutubetv2.common.prefs.common.DataChangeBase;
import com.liskovsoft.smartyoutubetv2.common.utils.ClickbaitRemover;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Keep
public class MainUIData extends DataChangeBase {
    private static final String TAG = MainUIData.class.getSimpleName();
    private static final String SETTINGS_FILE = "main_ui.json";
    public static final int CARD_PREVIEW_DISABLED = 0;
    public static final int CARD_PREVIEW_MUTED = 1;
    public static final int CARD_PREVIEW_FULL = 2;
    public static final int CHANNEL_SORTING_NEW_CONTENT = 0;
    public static final int CHANNEL_SORTING_NAME = 1;
    public static final int CHANNEL_SORTING_DEFAULT = 2;
    public static final int CHANNEL_SORTING_LAST_VIEWED = 3;
    public static final int CHANNEL_SORTING_NAME2 = 4;
    public static final int PLAYLISTS_STYLE_GRID = 0;
    public static final int PLAYLISTS_STYLE_ROWS = 1;
    public static final long MENU_ITEM_RECENT_PLAYLIST = 1;
    public static final long MENU_ITEM_ADD_TO_QUEUE = 1 << 1;
    public static final long MENU_ITEM_PIN_TO_SIDEBAR = 1 << 2;
    public static final long MENU_ITEM_SHARE_LINK = 1 << 3;
    public static final long MENU_ITEM_SELECT_ACCOUNT = 1 << 4;
    public static final long MENU_ITEM_NOT_INTERESTED = 1 << 5;
    public static final long MENU_ITEM_REMOVE_FROM_HISTORY = 1 << 6;
    public static final long MENU_ITEM_MOVE_SECTION_UP = 1 << 7;
    public static final long MENU_ITEM_MOVE_SECTION_DOWN = 1 << 8;
    public static final long MENU_ITEM_OPEN_DESCRIPTION = 1 << 9;
    public static final long MENU_ITEM_RENAME_SECTION = 1 << 10;
    public static final long MENU_ITEM_PLAY_VIDEO = 1 << 11;
    public static final long MENU_ITEM_SAVE_REMOVE_PLAYLIST = 1 << 12;
    public static final long MENU_ITEM_ADD_TO_PLAYLIST = 1 << 13;
    public static final long MENU_ITEM_SUBSCRIBE = 1 << 14;
    public static final long MENU_ITEM_CREATE_PLAYLIST = 1 << 15;
    public static final long MENU_ITEM_STREAM_REMINDER = 1 << 16;
    public static final long MENU_ITEM_ADD_TO_NEW_PLAYLIST = 1 << 17;
    public static final long MENU_ITEM_SHARE_EMBED_LINK = 1 << 18;
    public static final long MENU_ITEM_SHOW_QUEUE = 1 << 19;
    public static final long MENU_ITEM_PLAYLIST_ORDER = 1 << 20;
    public static final long MENU_ITEM_TOGGLE_HISTORY = 1 << 21;
    public static final long MENU_ITEM_CLEAR_HISTORY = 1 << 22;
    public static final long MENU_ITEM_UPDATE_CHECK = 1 << 23;
    public static final long MENU_ITEM_OPEN_CHANNEL = 1 << 24;
    public static final long MENU_ITEM_REMOVE_FROM_SUBSCRIPTIONS = 1 << 25;
    public static final long MENU_ITEM_PLAY_VIDEO_INCOGNITO = 1 << 26;
    public static final long MENU_ITEM_MARK_AS_WATCHED = 1 << 27;
    public static final long MENU_ITEM_EXCLUDE_FROM_CONTENT_BLOCK = 1 << 28;
    public static final long MENU_ITEM_OPEN_PLAYLIST = 1 << 29;
    public static final long MENU_ITEM_EXIT_FROM_PIP = 1 << 30;
    public static final long MENU_ITEM_OPEN_COMMENTS = 1L << 31;
    public static final long MENU_ITEM_SHARE_QR_LINK = 1L << 32;
    public static final long MENU_ITEM_PLAY_NEXT = 1L << 33;
    public static final long MENU_ITEM_RENAME_PLAYLIST = 1L << 34;
    public static final long MENU_ITEM_NOT_RECOMMEND_CHANNEL = 1L << 35;
    public static final long MENU_ITEM_PLAY_FROM_START = 1L << 36;
    public static final long MENU_ITEM_BLOCK_CHANNEL = 1L << 37;
    public static final long MENU_ITEM_ADD_TO_WATCH_LATER = 1L << 38;
    public static final long MENU_ITEM_DOWNLOAD = 1L << 39;
    public static final int TOP_BUTTON_BROWSE_ACCOUNTS = 1;
    public static final int TOP_BUTTON_CHANGE_LANGUAGE = 1 << 1;
    public static final int TOP_BUTTON_SEARCH = 1 << 2;
    public static final int TOP_BUTTON_DEFAULT = TOP_BUTTON_SEARCH | TOP_BUTTON_BROWSE_ACCOUNTS;
    public static final long UI_TWEAK_ROUNDED_CORNERS = 1;
    public static final long MENU_ITEM_DEFAULT = MENU_ITEM_PIN_TO_SIDEBAR | MENU_ITEM_NOT_INTERESTED | MENU_ITEM_NOT_RECOMMEND_CHANNEL
            | MENU_ITEM_REMOVE_FROM_HISTORY | MENU_ITEM_BLOCK_CHANNEL | MENU_ITEM_MOVE_SECTION_UP | MENU_ITEM_MOVE_SECTION_DOWN
            | MENU_ITEM_RENAME_SECTION | MENU_ITEM_SAVE_REMOVE_PLAYLIST | MENU_ITEM_ADD_TO_PLAYLIST | MENU_ITEM_CREATE_PLAYLIST
            | MENU_ITEM_RENAME_PLAYLIST | MENU_ITEM_ADD_TO_NEW_PLAYLIST | MENU_ITEM_STREAM_REMINDER | MENU_ITEM_PLAYLIST_ORDER
            | MENU_ITEM_OPEN_CHANNEL | MENU_ITEM_REMOVE_FROM_SUBSCRIPTIONS | MENU_ITEM_PLAY_NEXT | MENU_ITEM_OPEN_PLAYLIST
            | MENU_ITEM_SUBSCRIBE | MENU_ITEM_CLEAR_HISTORY
            // NEWTUBE(mobile): YouTube puts "Save to Watch later" on every card menu. Existing
            // installs get it through the one-shot migration in MobileMainApplication.
            | MENU_ITEM_ADD_TO_WATCH_LATER
            // NEWTUBE(downloads): offered only while the phone installs a download handler.
            | MENU_ITEM_DOWNLOAD;
    private static final Long[] MENU_ITEM_DEFAULT_ORDER = {
            MENU_ITEM_EXIT_FROM_PIP, MENU_ITEM_PLAY_VIDEO, MENU_ITEM_PLAY_VIDEO_INCOGNITO, MENU_ITEM_PLAY_FROM_START, MENU_ITEM_REMOVE_FROM_HISTORY,
            MENU_ITEM_STREAM_REMINDER, MENU_ITEM_RECENT_PLAYLIST, MENU_ITEM_ADD_TO_WATCH_LATER, MENU_ITEM_ADD_TO_PLAYLIST, MENU_ITEM_CREATE_PLAYLIST,
            MENU_ITEM_RENAME_PLAYLIST, MENU_ITEM_ADD_TO_NEW_PLAYLIST, MENU_ITEM_DOWNLOAD, MENU_ITEM_NOT_INTERESTED, MENU_ITEM_NOT_RECOMMEND_CHANNEL, MENU_ITEM_BLOCK_CHANNEL,
            MENU_ITEM_REMOVE_FROM_SUBSCRIPTIONS, MENU_ITEM_MARK_AS_WATCHED, MENU_ITEM_PLAYLIST_ORDER, MENU_ITEM_PLAY_NEXT, MENU_ITEM_ADD_TO_QUEUE,
            MENU_ITEM_SHOW_QUEUE, MENU_ITEM_OPEN_CHANNEL, MENU_ITEM_OPEN_PLAYLIST, MENU_ITEM_SUBSCRIBE, MENU_ITEM_EXCLUDE_FROM_CONTENT_BLOCK,
            MENU_ITEM_PIN_TO_SIDEBAR, MENU_ITEM_SAVE_REMOVE_PLAYLIST, MENU_ITEM_OPEN_DESCRIPTION, MENU_ITEM_OPEN_COMMENTS, MENU_ITEM_SHARE_LINK,
            MENU_ITEM_SHARE_EMBED_LINK, MENU_ITEM_SHARE_QR_LINK, MENU_ITEM_SELECT_ACCOUNT, MENU_ITEM_TOGGLE_HISTORY, MENU_ITEM_CLEAR_HISTORY,
            MENU_ITEM_MOVE_SECTION_UP, MENU_ITEM_MOVE_SECTION_DOWN, MENU_ITEM_RENAME_SECTION, MENU_ITEM_UPDATE_CHECK
    };
    public static final long UI_TWEAK_DEFAULT = UI_TWEAK_ROUNDED_CORNERS;
    @SuppressLint("StaticFieldLeak")
    private static MainUIData sInstance;
    private final Context mContext;
    private final File mFile;
    @Expose
    @SerializedName("schema")
    private int mSchema = 1;
    @Expose
    @SerializedName("cardMultilineTitleEnabled")
    private boolean mIsCardMultilineTitleEnabled;
    @Expose
    @SerializedName("cardMultilineSubtitleEnabled")
    private boolean mIsCardMultilineSubtitleEnabled;
    @Expose
    @SerializedName("cardTextAutoScrollEnabled")
    private boolean mIsCardTextAutoScrollEnabled;
    @Expose
    @SerializedName("cardTitleLinesNum")
    private int mCardTitleLinesNum;
    @Expose
    @SerializedName("uiScale")
    private float mUIScale;
    @Expose
    @SerializedName("videoGridScale")
    private float mVideoGridScale;
    private final List<ColorScheme> mColorSchemes = new ArrayList<>();
    @Expose
    @SerializedName("colorSchemeIndex")
    private int mColorSchemeIndex;
    @Expose
    @SerializedName("channelCategorySorting")
    private int mChannelCategorySorting;
    @Expose
    @SerializedName("playlistsStyle")
    private int mPlaylistsStyle;
    @Expose
    @SerializedName("uploadsOldLookEnabled")
    private boolean mIsUploadsOldLookEnabled;
    @Expose
    @SerializedName("uploadsAutoLoadEnabled")
    private boolean mIsUploadsAutoLoadEnabled;
    @Expose
    @SerializedName("cardTextScrollSpeed")
    private float mCardTextScrollSpeed;
    @Expose
    @SerializedName("menuItems")
    private long mMenuItems;
    @Expose
    @SerializedName("topButtons")
    private int mTopButtons;
    @Expose
    @SerializedName("thumbQuality")
    private int mThumbQuality;
    @Expose
    @SerializedName("menuItemsOrdered")
    private List<Long> mMenuItemsOrdered;
    @Expose
    @SerializedName("channelsFilterEnabled")
    private boolean mIsChannelsFilterEnabled;
    @Expose
    @SerializedName("channelSearchBarEnabled")
    private boolean mIsChannelSearchBarEnabled;
    @Expose
    @SerializedName("pinnedChannelRowsEnabled")
    private boolean mIsPinnedChannelRowsEnabled;
    @Expose
    @SerializedName("cardPreviewType")
    private int mCardPreviewType;
    private final Runnable mPersistStateInt = this::persistStateInt;
    @Expose
    @SerializedName("unlocalizedTitlesEnabled")
    private boolean mIsUnlocalizedTitlesEnabled;
    @Expose
    @SerializedName("uiTweaks")
    private long mUiTweaks;

    private MainUIData(Context context) {
        mContext = context;
        mFile = StoragePaths.settingsFile(mContext, SETTINGS_FILE);
        initColorSchemes();
        restoreState();
    }

    public static MainUIData instance(Context context) {
        if (sInstance == null) {
            sInstance = new MainUIData(context.getApplicationContext());
        }

        return sInstance;
    }

    public boolean isCardMultilineTitleEnabled() {
        return mIsCardMultilineTitleEnabled;
    }

    public void setCardMultilineTitleEnabled(boolean enable) {
        mIsCardMultilineTitleEnabled = enable;
        persistState();
    }

    public boolean isCardMultilineSubtitleEnabled() {
        return mIsCardMultilineSubtitleEnabled;
    }

    public void setCardMultilineSubtitleEnabled(boolean enable) {
        mIsCardMultilineSubtitleEnabled = enable;
        persistState();
    }

    public boolean isCardTextAutoScrollEnabled() {
        return mIsCardTextAutoScrollEnabled;
    }

    public void setCardTextAutoScrollEnabled(boolean enable) {
        mIsCardTextAutoScrollEnabled = enable;
        persistState();
    }

    public int getCardTitleLinesNum() {
        return mCardTitleLinesNum;
    }

    public void setCartTitleLinesNum(int lines) {
        mCardTitleLinesNum = lines;
        persistState();
    }

    public int getThumbQuality() {
        return mThumbQuality;
    }

    public void setThumbQuality(int quality) {
        mThumbQuality = quality;
        persistState();
    }

    public float getVideoGridScale() {
        // Fixing the bug with chaotic cards positioning on Android 4.4 devices.
        return Build.VERSION.SDK_INT <= 19 ? 1.2f : mVideoGridScale;
    }

    public void setVideoGridScale(float scale) {
        mVideoGridScale = scale;

        persistState();
    }

    public float getUIScale() {
        return mUIScale;
    }

    public void setUIScale(float scale) {
        mUIScale = scale;

        persistState();
    }

    public List<ColorScheme> getColorSchemes() {
        return mColorSchemes;
    }

    public ColorScheme getColorScheme() {
        return mColorSchemes.get(mColorSchemeIndex);
    }

    public void setColorScheme(ColorScheme scheme) {
        mColorSchemeIndex = mColorSchemes.indexOf(scheme);
        persistState();
    }

    public int getChannelCategorySorting() {
        return mChannelCategorySorting;
    }

    public void setChannelCategorySorting(int type) {
        mChannelCategorySorting = type;
        persistState();
    }

    public int getPlaylistsStyle() {
        return mPlaylistsStyle;
    }

    public void setPlaylistsStyle(int type) {
        mPlaylistsStyle = type;
        persistState();
    }

    public boolean isUploadsOldLookEnabled() {
        return mIsUploadsOldLookEnabled;
    }

    public void setUploadsOldLookEnabled(boolean enable) {
        mIsUploadsOldLookEnabled = enable;
        persistState();
    }

    public boolean isChannelsFilterEnabled() {
        return mIsChannelsFilterEnabled;
    }

    public void setChannelsFilterEnabled(boolean enable) {
        mIsChannelsFilterEnabled = enable;
        persistState();
    }

    public boolean isPinnedChannelRowsEnabled() {
        return mIsPinnedChannelRowsEnabled;
    }

    public void setPinnedChannelRowsEnabled(boolean enable) {
        mIsPinnedChannelRowsEnabled = enable;
        persistState();
    }

    public boolean isChannelSearchBarEnabled() {
        return mIsChannelSearchBarEnabled;
    }

    public void setChannelSearchBarEnabled(boolean enable) {
        mIsChannelSearchBarEnabled = enable;
        persistState();
    }

    public boolean isUploadsAutoLoadEnabled() {
        return mIsUploadsAutoLoadEnabled;
    }

    public void setUploadsAutoLoadEnabled(boolean enable) {
        mIsUploadsAutoLoadEnabled = enable;
        persistState();
    }

    public float getCardTextScrollSpeed() {
        return mCardTextScrollSpeed;
    }

    public void setCardTextScrollSpeed(float factor) {
        mCardTextScrollSpeed = factor;

        setCardTextAutoScrollEnabled(true);

        persistState();
    }

    public boolean isMenuItemEnabled(long menuItems) {
        return (mMenuItems & menuItems) == menuItems;
    }

    public void setMenuItemEnabled(long menuItems) {
        mMenuItems |= menuItems;
        persistState();
    }

    public void setMenuItemDisabled(long menuItems) {
        mMenuItems &= ~menuItems;
        persistState();
    }

    public List<Long> getMenuItemsOrdered() {
        return Collections.unmodifiableList(mMenuItemsOrdered);
    }

    /**
     * NEWTUBE(menu): true while the card menu is exactly as shipped - no item enabled, disabled or
     * moved by the user - so a one-shot app migration may reshape it without overriding a choice.
     */
    public boolean isMenuConfigDefault() {
        if (mMenuItems != MENU_ITEM_DEFAULT) {
            return false;
        }
        List<Long> stock = java.util.Arrays.asList(MENU_ITEM_DEFAULT_ORDER);
        // Context-menu providers are appended after the stock items; only the stock part is ours.
        return mMenuItemsOrdered.size() >= stock.size()
                && mMenuItemsOrdered.subList(0, stock.size()).equals(stock);
    }

    /** NEWTUBE(settings): the card menu's stock order, for the phone Settings' "Usual order" row. */
    public List<Long> getDefaultMenuItemsOrder() {
        return new ArrayList<>(java.util.Arrays.asList(MENU_ITEM_DEFAULT_ORDER));
    }

    /**
     * NEWTUBE(settings): puts the menu items in {@code order}; items it leaves out (context-menu
     * providers) keep their place after it. The phone Settings have no per-item position picker.
     */
    public void setMenuItemsOrder(List<Long> order) {
        List<Long> result = new ArrayList<>(order);
        for (Long item : mMenuItemsOrdered) {
            if (!result.contains(item)) {
                result.add(item);
            }
        }
        mMenuItemsOrdered = result;
        persistState();
    }

    public int getMenuItemIndex(long menuItem) {
        return mMenuItemsOrdered.indexOf(menuItem);
    }

    public void setMenuItemIndex(int index, Long menuItem) {
        //int currentIndex = getMenuItemIndex(menuItem);
        //index = currentIndex < index ? index - 1 : index;

        mMenuItemsOrdered.remove(menuItem);

        if (index <= mMenuItemsOrdered.size()) {
            mMenuItemsOrdered.add(index, menuItem);
        } else {
            mMenuItemsOrdered.add(menuItem);
        }

        persistState();
    }

    public boolean isTopButtonEnabled(int button) {
        return (mTopButtons & button) == button;
    }

    public void setTopButtonEnabled(int button) {
        mTopButtons |= button;
        persistState();
    }

    public void setTopButtonDisabled(int button) {
        mTopButtons &= ~button;
        persistState();
    }

    public int getCardPreviewType() {
        return mCardPreviewType;
    }

    public void setCardPreviewType(int type) {
        mCardPreviewType = type;
        persistState();
    }

    public boolean isUnlocalizedTitlesEnabled() {
        return mIsUnlocalizedTitlesEnabled;
    }

    public void setUnlocalizedTitlesEnabled(boolean enabled) {
        mIsUnlocalizedTitlesEnabled = enabled;
        persistState();
    }

    public boolean isUiTweakEnabled(long uiTweaks) {
        return (mUiTweaks & uiTweaks) == uiTweaks;
    }

    public void setUiTweakEnabled(long uiTweaks) {
        mUiTweaks |= uiTweaks;
        persistState();
    }

    public void setUiTweakDisabled(long uiTweaks) {
        mUiTweaks &= ~uiTweaks;
        persistState();
    }

    private void initColorSchemes() {
        mColorSchemes.add(new ColorScheme(
                R.string.color_scheme_teal,
                null,
                null,
                null,
                mContext));
        mColorSchemes.add(new ColorScheme(
                R.string.color_scheme_dark_grey,
                "App.Theme.DarkGrey.Player",
                "App.Theme.DarkGrey.Browse",
                "App.Theme.DarkGrey.Preferences",
                mContext));
        mColorSchemes.add(new ColorScheme(
                R.string.color_scheme_red,
                "App.Theme.Red.Player",
                "App.Theme.Red.Browse",
                "App.Theme.Red.Preferences",
                mContext));
        mColorSchemes.add(new ColorScheme(
                R.string.color_scheme_dark_grey_oled,
                "App.Theme.DarkGrey.OLED.Player",
                "App.Theme.DarkGrey.OLED.Browse",
                "App.Theme.DarkGrey.Preferences",
                mContext));
        mColorSchemes.add(new ColorScheme(
                R.string.color_scheme_teal_oled,
                "App.Theme.Leanback.OLED.Player",
                "App.Theme.Leanback.OLED.Browse",
                null,
                mContext));
        mColorSchemes.add(new ColorScheme(
                R.string.color_scheme_dark_grey_monochrome,
                "App.Theme.DarkGrey2.OLED.Player",
                "App.Theme.DarkGrey2.OLED.Browse",
                "App.Theme.DarkGrey.Preferences",
                mContext));
        mColorSchemes.add(new ColorScheme(
                R.string.color_scheme_dark_blue,
                "App.Theme.Leanback.Blue.Player",
                "App.Theme.Leanback.Blue.Browse",
                "App.Theme.Leanback.Blue.Preferences",
                mContext));
        mColorSchemes.add(new ColorScheme(
                R.string.color_scheme_dark_blue_oled,
                "App.Theme.Leanback.Blue.OLED.Player",
                "App.Theme.Leanback.Blue.OLED.Browse",
                "App.Theme.Leanback.Blue.Preferences",
                mContext));
    }

    private void restoreState() {
        loadDefaults();

        try {
            JsonStore.readInto(mFile, this);
        } catch (Exception | LinkageError e) {
            Log.e(TAG, "restoreState: cannot parse stored data, using defaults: %s", e);
            loadDefaults();
        }

        if (mMenuItemsOrdered == null) {
            mMenuItemsOrdered = new ArrayList<>();
        }

        int idx = -1;
        for (Long menuItem : MENU_ITEM_DEFAULT_ORDER) {
            idx++;
            if (!mMenuItemsOrdered.contains(menuItem)) {
                if (idx < mMenuItemsOrdered.size()) {
                    mMenuItemsOrdered.add(idx, menuItem);
                } else {
                    mMenuItemsOrdered.add(menuItem);
                }

                boolean isEnabled = (MENU_ITEM_DEFAULT & menuItem) == menuItem;
                if (isEnabled) {
                    mMenuItems |= menuItem;
                }
            }
        }

        for (ContextMenuProvider provider : new ContextMenuManager(mContext).getProviders()) {
            if (!mMenuItemsOrdered.contains(provider.getId())) {
                mMenuItemsOrdered.add(provider.getId());
            }
        }

        if (mColorSchemes.size() <= mColorSchemeIndex) {
            mColorSchemeIndex = mColorSchemes.size() - 1;
        }

        updateDefaultValues();
    }

    private void loadDefaults() {
        mVideoGridScale = 1.0f; // 4 cards in a row
        mUIScale = 1.0f;
        mColorSchemeIndex = 1;
        mIsCardMultilineTitleEnabled = true;
        mChannelCategorySorting = CHANNEL_SORTING_LAST_VIEWED;
        mPlaylistsStyle = PLAYLISTS_STYLE_GRID;
        mCardTitleLinesNum = 1;
        mIsCardTextAutoScrollEnabled = true;
        mIsUploadsOldLookEnabled = false;
        mIsUploadsAutoLoadEnabled = true;
        mCardTextScrollSpeed = 2;
        mMenuItems = MENU_ITEM_DEFAULT;
        mTopButtons = TOP_BUTTON_DEFAULT;
        mThumbQuality = ClickbaitRemover.THUMB_QUALITY_DEFAULT;
        mIsCardMultilineSubtitleEnabled = true;
        mMenuItemsOrdered = new ArrayList<>();
        mIsChannelsFilterEnabled = true;
        mIsChannelSearchBarEnabled = true;
        mIsPinnedChannelRowsEnabled = true;
        mCardPreviewType = CARD_PREVIEW_DISABLED;
        mIsUnlocalizedTitlesEnabled = false;
        mUiTweaks = UI_TWEAK_DEFAULT;
        mSchema = 1;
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

    public static class ColorScheme {
        public final int nameResId;
        public final int playerThemeResId;
        public final int browseThemeResId;
        public final int settingsThemeResId;

        public ColorScheme(int nameResId,
                           String playerTheme,
                           String browseTheme,
                           String settingsTheme,
                           Context context) {
            this.nameResId = nameResId;
            this.playerThemeResId = Helpers.getResourceId(playerTheme, "style", context);
            this.browseThemeResId = Helpers.getResourceId(browseTheme, "style", context);
            this.settingsThemeResId = Helpers.getResourceId(settingsTheme, "style", context);
        }
    }

    private void updateDefaultValues() {
        // Enable only certain items (not all, like it was)
        if (mMenuItems >>> 30 == 0b1) { // check leftmost bit (old format)
            int bits = 32 - 27;
            mMenuItems = mMenuItems << bits >>> bits; // remove auto enabled bits
        }

        if (mChannelCategorySorting == CHANNEL_SORTING_NAME2) {
            mChannelCategorySorting = CHANNEL_SORTING_NAME;
        }

        if (mChannelCategorySorting == CHANNEL_SORTING_DEFAULT) {
            mChannelCategorySorting = CHANNEL_SORTING_LAST_VIEWED;
        }
    }
}
