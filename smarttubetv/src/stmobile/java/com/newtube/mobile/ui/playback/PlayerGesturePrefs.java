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
 * NEWTUBE(gestures): the switches for the player's optional swipes (issue #12), both on by default:
 * up and down on the sides of the fullscreen video set the brightness (left) and the volume
 * (right), and sideways anywhere on the video seeks. The fullscreen swipes (up into it, down out
 * of it) and swipe down to minimize are YouTube's own and always on.
 *
 * <p>Stored in {@code files/userdata/settings/gestures.json} (part of the backup). The player
 * reads the switches when a swipe starts, so a change applies to the next swipe without a restart.
 */
public final class PlayerGesturePrefs {
    private static final String SETTINGS_FILE = "gestures.json";

    @Keep
    private static final class State {
        @Expose @SerializedName("levelSwipesOn") boolean levelSwipesOn = true;
        @Expose @SerializedName("seekSwipeOn") boolean seekSwipeOn = true;
    }

    private PlayerGesturePrefs() {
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

    /** Swipe up and down on the left (brightness) and right (volume) of the fullscreen video. */
    public static boolean isLevelSwipesOn(Context context) {
        return load(context).levelSwipesOn;
    }

    public static void setLevelSwipesOn(Context context, boolean on) {
        State state = load(context);
        state.levelSwipesOn = on;
        JsonStore.writeJson(settingsFile(context), state);
    }

    /** Swipe sideways on the video to seek. */
    public static boolean isSeekSwipeOn(Context context) {
        return load(context).seekSwipeOn;
    }

    public static void setSeekSwipeOn(Context context, boolean on) {
        State state = load(context);
        state.seekSwipeOn = on;
        JsonStore.writeJson(settingsFile(context), state);
    }
}
