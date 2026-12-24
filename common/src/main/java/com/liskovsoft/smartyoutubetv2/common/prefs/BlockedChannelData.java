package com.liskovsoft.smartyoutubetv2.common.prefs;

import android.annotation.SuppressLint;
import android.content.Context;
import android.util.Pair;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.sharedutils.storage.DatabaseRegistry;
import com.liskovsoft.sharedutils.storage.LibraryDatabase;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;

import java.util.ArrayList;
import java.util.List;

public class BlockedChannelData {
    private static final String TAG = BlockedChannelData.class.getSimpleName();
    private static final String BLOCKED_CHANNEL_DATA = "blocked_channel_data";
    @SuppressLint("StaticFieldLeak")
    private static BlockedChannelData sInstance;
    private final LibraryDatabase mDatabase;
    private List<Channel> mChannels;
    private final Runnable mPersistStateInt = this::persistStateAsync;
    private final List<BlockedChannelListener> mListeners = new ArrayList<>();

    private static class Channel {
        public String channelId;
        public String channelName;

        public Channel(String channelId, String channelName) {
            this.channelId = channelId;
            this.channelName = channelName;
        }

        @Override
        public boolean equals(@Nullable Object obj) {
            if (obj instanceof Channel) {
                Channel channel = (Channel) obj;

                if (channelName != null && channel.channelName != null) {
                    // The possible combinations:
                    // <author_name1> and <author_name2>
                    // <author_name1>, <author_name2>
                    // <author_name1> and more...
                    //return channelName.contains(channel.channelName) || channel.channelName.contains(channelName);
                    return Helpers.equals(channelName, channel.channelName);
                }

                if (channelId != null && channel.channelId != null) {
                    return Helpers.equals(channelId, channel.channelId);
                }
            }

            return super.equals(obj);
        }
    }

    public interface BlockedChannelListener {
        void onChanged();
    }

    private BlockedChannelData(Context context) {
        mDatabase = LibraryDatabase.instance(context.getApplicationContext());
        restoreState();
    }

    public static BlockedChannelData instance(Context context) {
        if (sInstance == null) {
            sInstance = new BlockedChannelData(context.getApplicationContext());
        }

        return sInstance;
    }

    /**
     * Add a channel to the block list
     */
    public void addChannel(String channelId, String channelName) {
        if (Helpers.allNulls(channelId, channelName)) {
            return;
        }

        Channel channel = new Channel(channelId, channelName);
        mChannels.remove(channel);
        mChannels.add(0, channel);

        persistState();
        notifyListeners();
    }

    /**
     * Remove a channel from the list
     */
    public void removeChannel(String channelId, String channelName) {
        if (Helpers.allNulls(channelId, channelName) || mChannels.isEmpty()) {
            return;
        }

        mChannels.remove(new Channel(channelId, channelName));

        persistState();
        notifyListeners();
    }

    /**
     * Check if a channel is blocked
     */
    public boolean containsChannel(String channelId, String channelName) {
        if (Helpers.allNulls(channelId, channelName) || mChannels.isEmpty()) {
            return false;
        }

        return mChannels.contains(new Channel(channelId, channelName));
    }

    /**
     * Get all blocked channels with their names
     *
     * @return List of channelId -> channel name
     */
    public List<Pair<String, String>> getChannelIdsWithNames() {
        List<Pair<String, String>> result = new ArrayList<>();

        for (Channel item : mChannels) {
            result.add(new Pair<>(item.channelId, item.channelName));
        }

        return result;
    }

    /**
     * Get the count of blacklisted channels
     *
     * @return Number of blacklisted channels
     */
    public int getChannelCount() {
        return mChannels.size();
    }

    public boolean isEmpty() {
        return mChannels.isEmpty();
    }

    /**
     * Clear all blacklisted channels
     */
    public void clear() {
        mChannels.clear();
        persistState();
    }

    private synchronized void restoreState() {
        mChannels = new ArrayList<>();

        for (String[] row : mDatabase.loadBlockedChannels()) {
            if (row == null) {
                continue;
            }
            mChannels.add(new Channel(row[0], row[1]));
        }
    }

    public void persistNow() {
        Utils.post(mPersistStateInt);
    }

    public void persistNowSync() {
        saveRows(snapshotRows());
    }

    private void persistState() {
        Utils.postDelayed(mPersistStateInt, 10_000);
    }

    private void persistStateAsync() {
        final List<String[]> rows = snapshotRows();
        DatabaseRegistry.executeDeferredWrite(() -> saveRows(rows));
    }

    private synchronized List<String[]> snapshotRows() {
        List<String[]> rows = new ArrayList<>(mChannels.size());
        for (Channel channel : mChannels) {
            rows.add(new String[]{channel.channelId, channel.channelName});
        }
        return rows;
    }

    private void saveRows(List<String[]> rows) {
        try {
            mDatabase.replaceBlockedChannels(rows);
        } catch (RuntimeException e) {
            Log.e(TAG, "saveRows: cannot save blocked channels: %s", e);
        }
    }

    public void addListener(BlockedChannelListener listener) {
        if (!mListeners.contains(listener)) {
            mListeners.add(listener);
        }
    }

    public void removeListener(BlockedChannelListener listener) {
        mListeners.remove(listener);
    }

    private void notifyListeners() {
        for (BlockedChannelListener listener : mListeners) {
            listener.onChanged();
        }
    }
}