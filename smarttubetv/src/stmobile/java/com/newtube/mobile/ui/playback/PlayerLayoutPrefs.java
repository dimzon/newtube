package com.newtube.mobile.ui.playback;

import android.content.Context;

import androidx.annotation.Keep;

import com.google.gson.annotations.Expose;
import com.google.gson.annotations.SerializedName;
import com.liskovsoft.sharedutils.storage.JsonStore;
import com.liskovsoft.sharedutils.storage.JsonUtils;
import com.liskovsoft.sharedutils.storage.StoragePaths;

import java.io.File;

/**
 * NEWTUBE(player-landscape): how the video player behaves when the device is held / mounted in
 * landscape. On by default: landscape means immersive fullscreen (the original phone behaviour).
 * Turned off (e.g. a car head unit that is always landscape): the player shows an ordinary watch
 * page in landscape - the video on the left, title/actions/channel/description and Up next in a
 * scrollable column on the right. The fullscreen button still enters fullscreen manually.
 *
 * <p>Stored in {@code files/userdata/settings/player_layout.json} (part of the backup), read when
 * the player is created and when it changes orientation/shape.</p>
 */
public final class PlayerLayoutPrefs {
    private static final String SETTINGS_FILE = "player_layout.json";

    @Keep
    private static final class State {
        @Expose @SerializedName("autoFullscreenInLandscape") boolean autoFullscreenInLandscape = true;
    }

    private PlayerLayoutPrefs() {
    }

    private static File settingsFile(Context context) {
        return StoragePaths.settingsFile(context.getApplicationContext(), SETTINGS_FILE);
    }

    private static State load(Context context) {
        String json = JsonStore.read(settingsFile(context));
        if (json == null) {
            return new State();
        }
        try {
            State state = JsonUtils.fromJson(json, State.class);
            return state != null ? state : new State();
        } catch (Exception | LinkageError e) {
            return new State();
        }
    }

    /** Whether landscape automatically fills the screen with the video. */
    public static boolean isAutoFullscreenInLandscapeEnabled(Context context) {
        return load(context).autoFullscreenInLandscape;
    }

    public static void setAutoFullscreenInLandscapeEnabled(Context context, boolean on) {
        State state = load(context);
        state.autoFullscreenInLandscape = on;
        JsonStore.writeJson(settingsFile(context), state);
    }
}
