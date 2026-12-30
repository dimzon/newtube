package com.newtube.mobile.ui.common;

import android.app.Activity;
import android.content.Context;
import android.content.pm.ActivityInfo;

import androidx.annotation.Keep;
import androidx.annotation.NonNull;

import com.google.gson.annotations.Expose;
import com.google.gson.annotations.SerializedName;
import com.liskovsoft.sharedutils.storage.JsonStore;
import com.liskovsoft.sharedutils.storage.JsonUtils;
import com.liskovsoft.sharedutils.storage.StoragePaths;

import java.io.File;

/**
 * NEWTUBE(orientation): Settings > General > Screen orientation. Same scheme as YLight
 * (Grammofon): one global mode stored in {@code orientation.json} and applied to every mobile
 * screen via {@code setRequestedOrientation()} in {@link MobileActivity}. The video player keeps
 * its own fullscreen rotation logic and is excluded (see MobilePlaybackActivity).
 */
public final class OrientationMode {
    public static final int AUTO = 0;
    public static final int PORTRAIT = 1;
    public static final int LANDSCAPE = 2;
    public static final int REVERSE_PORTRAIT = 3;
    public static final int REVERSE_LANDSCAPE = 4;
    public static final int SENSOR = 5;
    public static final int SENSOR_PORTRAIT = 6;
    public static final int SENSOR_LANDSCAPE = 7;
    public static final int FULL_SENSOR = 8;
    public static final int USER = 9;
    public static final int LOCKED = 10;

    private static final String SETTINGS_FILE = "orientation.json";

    @Keep
    private static final class State {
        @Expose @SerializedName("mode") int mode = AUTO;
    }

    private static volatile int sMode = AUTO;

    private OrientationMode() {
    }

    /** Startup, before any screen exists. */
    public static void init(@NonNull Context context) {
        sMode = sanitize(loadState(context).mode);
    }

    public static int get() {
        return sMode;
    }

    public static int sanitize(int mode) {
        return mode >= AUTO && mode <= LOCKED ? mode : AUTO;
    }

    public static void set(@NonNull Context context, int mode) {
        mode = sanitize(mode);
        if (mode == sMode) {
            return;
        }
        sMode = mode;
        State state = new State();
        state.mode = mode;
        JsonStore.writeJson(settingsFile(context), state);
    }

    /**
     * Applies the chosen mode to an activity window. AUTO leaves the activity's manifest value
     * ({@code unspecified}, or {@code user} for the player) alone.
     */
    public static void apply(Activity activity) {
        if (activity == null) {
            return;
        }
        int mode = sMode;
        if (mode == AUTO) {
            return;
        }
        int constant = constantFor(mode);
        if (constant != ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                && activity.getRequestedOrientation() != constant) {
            activity.setRequestedOrientation(constant);
        }
    }

    /** ActivityInfo constant for a mode; {@code UNSPECIFIED} for {@link #AUTO}. */
    public static int constantFor(int mode) {
        switch (sanitize(mode)) {
            case PORTRAIT:
                return ActivityInfo.SCREEN_ORIENTATION_PORTRAIT;
            case LANDSCAPE:
                return ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE;
            case REVERSE_PORTRAIT:
                return ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT;
            case REVERSE_LANDSCAPE:
                return ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE;
            case SENSOR:
                return ActivityInfo.SCREEN_ORIENTATION_SENSOR;
            case SENSOR_PORTRAIT:
                return ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT;
            case SENSOR_LANDSCAPE:
                return ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE;
            case FULL_SENSOR:
                return ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR;
            case USER:
                return ActivityInfo.SCREEN_ORIENTATION_USER;
            case LOCKED:
                return ActivityInfo.SCREEN_ORIENTATION_LOCKED;
            default:
                return ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED;
        }
    }

    private static File settingsFile(@NonNull Context context) {
        return StoragePaths.settingsFile(context.getApplicationContext(), SETTINGS_FILE);
    }

    private static State loadState(@NonNull Context context) {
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
}
