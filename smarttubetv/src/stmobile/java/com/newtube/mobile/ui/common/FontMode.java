package com.newtube.mobile.ui.common;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.Typeface;
import android.os.Build;
import android.text.TextPaint;
import android.text.style.MetricAffectingSpan;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.Keep;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.res.ResourcesCompat;

import com.google.gson.annotations.Expose;
import com.google.gson.annotations.SerializedName;
import com.liskovsoft.sharedutils.storage.JsonStore;
import com.liskovsoft.sharedutils.storage.JsonUtils;
import com.liskovsoft.sharedutils.storage.StoragePaths;
import com.liskovsoft.smartyoutubetv2.common.misc.NetPath;
import com.liskovsoft.smartyoutubetv2.tv.R;

import java.io.File;

/**
 * NEWTUBE(font): Settings > General > Font - System default / Play / PT Sans Narrow.
 *
 * <p>The bundled families live in {@code res/font} and are selected by applying a theme
 * overlay ({@code ThemeOverlay.NewTube.FontPlay} / {@code FontPtSansNarrow}) before a screen's
 * views are inflated. The overlay swaps the theme's font family attributes; layouts and
 * MaterialComponents text appearances read those attributes, and sheets/dialogs copy the
 * screen's theme - so the whole UI follows one choice. The player stays alive and is
 * re-typefaced in place ({@link MobilePlaybackActivity#onFontChanged()}).</p>
 *
 * <p>Before API 26 an XML {@code res/font} family cannot be referenced from a theme; there
 * the overlays are empty and the activity's view tree is re-typefaced from the bundled TTFs
 * loaded with {@link ResourcesCompat#getFont} (the same pass updates the player in place).</p>
 */
public final class FontMode {
    public static final int SYSTEM = 0;
    public static final int PLAY = 1;
    public static final int PT_SANS_NARROW = 2;

    private static final String SETTINGS_FILE = "font.json";

    @Keep
    private static final class State {
        @Expose @SerializedName("mode") int mode = SYSTEM;
    }

    private static volatile int sMode = SYSTEM;
    @Nullable private static volatile Context sAppContext;
    @Nullable private static volatile Typeface sRegular;
    @Nullable private static volatile Typeface sBold;
    @Nullable private static volatile Typeface sPreviousRegular;
    @Nullable private static volatile Typeface sPreviousBold;
    private static volatile int sLoadedMode = -1;

    private FontMode() {
    }

    /** Startup, before any screen exists. */
    public static void init(@NonNull Context context) {
        Context app = context.getApplicationContext();
        sAppContext = app;
        sMode = sanitize(loadState(app).mode);
        resetLoadedTypefaces();
    }

    public static int get() {
        return sMode;
    }

    public static int sanitize(int mode) {
        return mode == PLAY || mode == PT_SANS_NARROW ? mode : SYSTEM;
    }

    static String name(int mode) {
        return mode == PLAY ? "play" : mode == PT_SANS_NARROW ? "pt_sans_narrow" : "system";
    }

    /**
     * Applies the selected font overlay to a screen's theme, before anything inflates views
     * (the manifest theme and its runtime overlays are already in place).
     */
    public static void apply(@NonNull Context context) {
        int style = overlayStyle(sMode);
        if (style != 0) {
            context.getTheme().applyStyle(style, true);
        }
    }

    /** For {@link ThemeMode#buildTheme}: puts the overlay on a freshly rebuilt theme. */
    public static void applyOverlay(@NonNull Resources.Theme theme) {
        int style = overlayStyle(sMode);
        if (style != 0) {
            theme.applyStyle(style, true);
        }
    }

    private static int overlayStyle(int mode) {
        switch (sanitize(mode)) {
            case PLAY:
                return R.style.ThemeOverlay_NewTube_FontPlay;
            case PT_SANS_NARROW:
                return R.style.ThemeOverlay_NewTube_FontPtSansNarrow;
            default:
                return 0;
        }
    }

    /** Saves the choice and brings every live screen over to it. */
    public static void set(@NonNull Context context, int mode) {
        mode = sanitize(mode);
        if (mode == sMode) {
            return;
        }
        sMode = mode;
        Context app = context.getApplicationContext();
        if (sAppContext == null) {
            sAppContext = app;
        }
        State state = new State();
        state.mode = mode;
        JsonStore.writeJson(settingsFile(app), state);
        resetLoadedTypefaces();
        NetPath.log("font set mode=" + name(mode));
        ThemeMode.refreshAllScreensForFont();
    }

    /** True on versions where the theme overlay cannot carry res/font XML families. */
    public static boolean needsViewTreePass() {
        return Build.VERSION.SDK_INT < 26 && sMode != SYSTEM;
    }

    /** The regular face of the selected font (or the system face). */
    @NonNull
    public static Typeface regular(@Nullable Context context) {
        ensureLoaded(context);
        Typeface face = sRegular;
        return face != null ? face : Typeface.DEFAULT;
    }

    /** The heavier face used where the app asked for sans-serif-medium (or bold): Play Bold / PT Sans Narrow Bold. */
    @NonNull
    public static Typeface medium(@Nullable Context context) {
        if (sMode == SYSTEM) {
            return Typeface.create("sans-serif-medium", Typeface.NORMAL);
        }
        ensureLoaded(context);
        Typeface face = sBold;
        return face != null ? face : Typeface.DEFAULT_BOLD;
    }

    /** A span for handles/meta text that used to name {@code sans-serif-medium}. */
    public static MetricAffectingSpan mediumSpan() {
        return new MediumSpan();
    }

    /**
     * Re-typefaces an existing view tree in place (the player on a font switch, and the
     * pre-API-26 fallback). Monospace text (sign-in/pairing codes) is left alone, and the
     * existing weight/bold emphasis is preserved.
     */
    public static void applyToViewTree(@Nullable View root) {
        if (root == null || sMode == SYSTEM) {
            return;
        }
        if (root instanceof TextView) {
            applyTypeface((TextView) root);
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                applyToViewTree(group.getChildAt(i));
            }
        }
    }

    private static void applyTypeface(@NonNull TextView view) {
        Typeface current = view.getTypeface();
        if (current == Typeface.MONOSPACE) {
            return;
        }
        boolean heavy = isHeavy(current);
        Typeface target = heavy ? medium(view.getContext()) : regular(view.getContext());
        if (current != target) {
            view.setTypeface(target);
        }
    }

    /** Undoes a custom font on live views (the player when System is picked again). */
    public static void resetViewTreeToSystem(@Nullable View root) {
        if (root == null) {
            return;
        }
        if (root instanceof TextView) {
            TextView view = (TextView) root;
            Typeface current = view.getTypeface();
            if (current != null && isCustomFace(current)) {
                boolean heavy = current == sPreviousBold || current == sBold;
                Typeface target = Typeface.create(heavy ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL);
                view.setTypeface(target);
            }
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                resetViewTreeToSystem(group.getChildAt(i));
            }
        }
    }

    private static boolean isHeavy(@Nullable Typeface face) {
        if (face == null) {
            return false;
        }
        if (face == sBold || face == sPreviousBold) {
            return true;
        }
        if (face == sRegular || face == sPreviousRegular) {
            return false;
        }
        return (face.getStyle() & Typeface.BOLD) != 0
                || (Build.VERSION.SDK_INT >= 28 && face.getWeight() >= 500);
    }

    private static boolean isCustomFace(@NonNull Typeface face) {
        return face == sRegular || face == sBold || face == sPreviousRegular || face == sPreviousBold;
    }

    private static void ensureLoaded(@Nullable Context context) {
        int mode = sMode;
        if (mode == SYSTEM || (sLoadedMode == mode && sRegular != null && sBold != null)) {
            return;
        }
        synchronized (FontMode.class) {
            if (sLoadedMode == mode && sRegular != null && sBold != null) {
                return;
            }
            Context app = sAppContext;
            if (app == null && context != null) {
                app = context.getApplicationContext();
                sAppContext = app;
            }
            if (app == null) {
                return;
            }
            int regularId;
            int boldId;
            if (mode == PLAY) {
                regularId = R.font.play_regular;
                boldId = R.font.play_bold;
            } else {
                regularId = R.font.pt_sans_narrow_regular;
                boldId = R.font.pt_sans_narrow_bold;
            }
            try {
                sRegular = ResourcesCompat.getFont(app, regularId);
                sBold = ResourcesCompat.getFont(app, boldId);
                sLoadedMode = mode;
            } catch (RuntimeException e) {
                NetPath.log("font load failed mode=" + name(mode) + " " + e.getClass().getSimpleName());
            }
        }
    }

    private static void resetLoadedTypefaces() {
        synchronized (FontMode.class) {
            sPreviousRegular = sRegular;
            sPreviousBold = sBold;
            sRegular = null;
            sBold = null;
            sLoadedMode = -1;
        }
    }

    private static final class MediumSpan extends MetricAffectingSpan {
        @Override
        public void updateDrawState(TextPaint paint) {
            paint.setTypeface(medium(null));
        }

        @Override
        public void updateMeasureState(TextPaint paint) {
            paint.setTypeface(medium(null));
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
