package com.newtube.mobile.player;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.liskovsoft.youtubeapi.app.PlaybackIdentityBook;
import com.liskovsoft.youtubeapi.videoinfo.V2.sources.PlaybackWallMemory;
import com.newtube.mobile.ui.common.CacheDatabase;

/**
 * NEWTUBE(playback-identity): persists the playback identity re-roll budget and the kept identity
 * (PlaybackIdentityBook) - or, under {@link #KEY_WALLS}, the walls (PlaybackWallMemory: visitor
 * fingerprints, never the visitor) - across process restarts, so a cold start under the wall
 * neither re-rolls again inside the 6 h window nor asks a walled source first. One string per key,
 * validated by MediaServiceCore; stored in the disposable cache database (never backed up).
 */
public final class PlaybackIdentityPrefsStore implements PlaybackIdentityBook.Store,
        PlaybackWallMemory.Store {
    private static final String KEY_IDENTITY = "playback_identity";
    /** PlaybackWallMemory's snapshot. */
    public static final String KEY_WALLS = "playback_walls";

    private final Context mContext;
    private final String mKey;

    public PlaybackIdentityPrefsStore(@NonNull Context context) {
        this(context, KEY_IDENTITY);
    }

    public PlaybackIdentityPrefsStore(@NonNull Context context, @NonNull String key) {
        mContext = context.getApplicationContext();
        mKey = key;
    }

    @Nullable
    @Override
    public String load() {
        return CacheDatabase.instance(mContext).getValue(mKey);
    }

    @Override
    public void save(@Nullable String snapshot) {
        CacheDatabase db = CacheDatabase.instance(mContext);
        if (snapshot == null) {
            db.removeValueAsync(mKey);
        } else {
            db.putValueAsync(mKey, snapshot);
        }
    }
}
