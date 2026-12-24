package com.newtube.mobile.casting;

import android.content.Context;
import android.text.TextUtils;

import androidx.annotation.Keep;

import com.google.gson.annotations.Expose;
import com.google.gson.annotations.SerializedName;
import com.liskovsoft.mediaserviceinterfaces.data.CastScreen;
import com.liskovsoft.sharedutils.storage.JsonStore;
import com.liskovsoft.sharedutils.storage.JsonUtils;
import com.liskovsoft.sharedutils.storage.StoragePaths;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Persistence for paired Lounge screens ("Link with TV code" + mdx-shim pairings), so they
 * reappear in the cast picker across sessions. DIAL-discovered TVs are NOT stored - they
 * rediscover themselves. The stored NAME matters beyond display: mdx pairings persist under the
 * mDNS device name, which is the key CastPickerSheet uses to merge a saved screen back into its
 * live Cast device's row.
 *
 * <p>Stored in {@code files/userdata/settings/cast.json} (part of the backup) as a Gson list;
 * each entry also remembers which receiver app the pairing belongs to.
 */
public final class CastPrefs {
    private static final String SETTINGS_FILE = "cast.json";

    @Keep
    private static final class State {
        @Expose @SerializedName("screens") List<StoredScreen> screens = new ArrayList<>();
    }

    @Keep
    private static final class StoredScreen {
        @Expose @SerializedName("screenId") String screenId;
        @Expose @SerializedName("name") String name;
        @Expose @SerializedName("receiverApp") String receiverApp;
    }

    private CastPrefs() {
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
            if (state == null) {
                return new State();
            }
            if (state.screens == null) {
                state.screens = new ArrayList<>();
            }
            return state;
        } catch (Exception | LinkageError e) {
            return new State();
        }
    }

    private static void save(Context context, State state) {
        JsonStore.writeJson(settingsFile(context), state);
    }

    /** All persisted screens, in the order they were paired. */
    public static List<CastScreen> getPairedScreens(Context context) {
        List<CastScreen> result = new ArrayList<>();
        for (StoredScreen screen : load(context).screens) {
            if (screen != null && !TextUtils.isEmpty(screen.screenId)) {
                result.add(new CastScreen(screen.screenId, screen.name != null ? screen.name : ""));
            }
        }
        return result;
    }

    /** Old pairings remain usable without guessing their app from a user-editable TV name. */
    public static List<CastTarget> getPairedTargets(Context context) {
        List<CastTarget> targets = new ArrayList<>();
        for (StoredScreen stored : load(context).screens) {
            if (stored == null || TextUtils.isEmpty(stored.screenId)) {
                continue;
            }
            CastTarget.ReceiverApp app;
            try {
                app = stored.receiverApp != null
                        ? CastTarget.ReceiverApp.valueOf(stored.receiverApp)
                        : CastTarget.ReceiverApp.UNKNOWN;
            } catch (IllegalArgumentException e) {
                app = CastTarget.ReceiverApp.UNKNOWN;
            }
            CastScreen screen = new CastScreen(stored.screenId, stored.name != null ? stored.name : "");
            targets.add(CastTarget.fromPairedScreen(screen, app));
        }
        return targets;
    }

    public static void addPairedScreen(Context context, CastScreen screen, CastTarget.ReceiverApp app) {
        if (screen == null || TextUtils.isEmpty(screen.getScreenId())) {
            return;
        }
        State state = load(context);
        StoredScreen existing = null;
        for (int i = state.screens.size() - 1; i >= 0; i--) {
            StoredScreen candidate = state.screens.get(i);
            if (candidate == null || screen.getScreenId().equals(candidate.screenId)) {
                if (candidate != null && existing == null) {
                    existing = candidate;
                }
                state.screens.remove(i);
            }
        }
        StoredScreen updated = new StoredScreen();
        updated.screenId = screen.getScreenId();
        updated.name = screen.getName() != null ? screen.getName() : "";
        if (app != null && app != CastTarget.ReceiverApp.UNKNOWN) {
            updated.receiverApp = app.name();
        } else if (existing != null && existing.receiverApp != null) {
            updated.receiverApp = existing.receiverApp;
        } else {
            updated.receiverApp = CastTarget.ReceiverApp.UNKNOWN.name();
        }
        state.screens.add(updated);
        save(context, state);
    }

    /** Add (or refresh the name of) a paired screen. */
    public static void addPairedScreen(Context context, CastScreen screen) {
        addPairedScreen(context, screen, CastTarget.ReceiverApp.UNKNOWN);
    }

    public static void removePairedScreen(Context context, String screenId) {
        if (TextUtils.isEmpty(screenId)) {
            return;
        }
        State state = load(context);
        for (int i = state.screens.size() - 1; i >= 0; i--) {
            StoredScreen stored = state.screens.get(i);
            if (stored == null || screenId.equals(stored.screenId)) {
                state.screens.remove(i);
            }
        }
        save(context, state);
    }
}
