package com.newtube.mobile.player;

import android.content.Context;
import android.provider.Settings;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.liskovsoft.youtubeapi.videoinfo.V2.VideoInfoService;
import com.newtube.mobile.ui.common.CacheDatabase;

/**
 * NEWTUBE(botwall): persists VideoInfoService's bot-wall book (the walled network attachments,
 * their probe backoff, and the account route's benches) across process restarts, within one boot.
 *
 * <p>Deliberately dumb: one string, validated on the way back in by
 * MediaServiceCore's {@code BotWallBook.restore} (another boot, a damaged or stale value restores
 * nothing). Stored in the disposable cache database (never backed up).
 */
public final class BotWallPrefsStore implements VideoInfoService.BotWallStore {
    private static final String KEY = "bot_wall";

    private final Context mContext;

    public BotWallPrefsStore(@NonNull Context context) {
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

    @Override
    public long bootCount() {
        try {
            return Settings.Global.getInt(mContext.getContentResolver(), Settings.Global.BOOT_COUNT);
        } catch (Settings.SettingNotFoundException | RuntimeException e) {
            return -1;
        }
    }
}
