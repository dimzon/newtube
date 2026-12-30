package com.newtube.mobile.ui.browse;

import android.content.Context;

import androidx.annotation.Keep;

import com.google.gson.annotations.Expose;
import com.google.gson.annotations.SerializedName;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.sharedutils.storage.JsonStore;
import com.liskovsoft.sharedutils.storage.JsonUtils;
import com.liskovsoft.sharedutils.storage.StoragePaths;

import java.io.File;

/**
 * NEWTUBE(nav-slot): the fourth slot of the bottom navigation bar / landscape rail. It used to be
 * Downloads; now it is the user's choice of Channels or Playlists (Downloads stays in the You
 * panel). Stored in {@code files/userdata/settings/nav_slot.json} (part of the backup). The
 * default is Channels.
 */
public final class NavSlotPrefs {
    public static final int DEFAULT_SECTION = MediaGroup.TYPE_CHANNEL_UPLOADS;
    private static final String SETTINGS_FILE = "nav_slot.json";

    @Keep
    private static final class State {
        @Expose @SerializedName("sectionId") int sectionId = DEFAULT_SECTION;
    }

    private NavSlotPrefs() {
    }

    public static int get(Context context) {
        return sanitize(load(context).sectionId);
    }

    public static int sanitize(int sectionId) {
        return sectionId == MediaGroup.TYPE_USER_PLAYLISTS
                ? MediaGroup.TYPE_USER_PLAYLISTS : MediaGroup.TYPE_CHANNEL_UPLOADS;
    }

    public static void set(Context context, int sectionId) {
        State state = load(context);
        state.sectionId = sanitize(sectionId);
        JsonStore.writeJson(settingsFile(context), state);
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
}
