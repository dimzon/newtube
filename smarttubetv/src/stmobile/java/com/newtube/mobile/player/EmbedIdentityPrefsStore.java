package com.newtube.mobile.player;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.liskovsoft.youtubeapi.innertube.ytcfg.EmbedIdentityPersistence;
import com.newtube.mobile.ui.common.CacheDatabase;

/**
 * NEWTUBE(embed-persist): persists WEB_EMBED's embed identity (the page's encryptedHostFlags, the
 * visitor they are bound to, and the fetch time its 6 h TTL counts from) across process restarts.
 *
 * <p>Deliberately dumb, like {@link BotWallPrefsStore}: one string, validated on the way back in by
 * MediaServiceCore's {@code EmbedIdentityPersistence}. Stored in the disposable cache database
 * (never backed up).
 */
public final class EmbedIdentityPrefsStore implements EmbedIdentityPersistence.Store {
    private static final String KEY = "embed_identity";

    private final Context mContext;

    public EmbedIdentityPrefsStore(@NonNull Context context) {
        mContext = context.getApplicationContext();
    }

    @Nullable
    @Override
    public String load() {
        return CacheDatabase.instance(mContext).getValue(KEY);
    }

    @Override
    public void save(@Nullable String snapshot) {
        CacheDatabase db = CacheDatabase.instance(mContext);
        if (snapshot == null) {
            db.removeValueAsync(KEY);
        } else {
            db.putValueAsync(KEY, snapshot);
        }
    }
}
