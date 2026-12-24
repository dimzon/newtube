package com.newtube.mobile.ui.common;

/**
 * NEWTUBE(accent): one user-picked hue, expanded into the small accent palette the app uses.
 *
 * <p>The user only chooses a hue (0..355, 5-degree steps, default 285 = lilac). Saturation is
 * fixed and value/brightness, the on-accent ink (white or near-black, WCAG contrast >= 4.5), a
 * contrast-safe accent for text/icons on the page or a surface ({@link #accentText}, also >= 4.5
 * against the page/surface) and the lighter progress tail are derived here. The exact same formula
 * generates the theme-overlay color resources in {@code values/colors_accents.xml} +
 * {@code values-night/colors_accents.xml} and the overlays in {@code values/styles_accents.xml}
 * (see {@code tools/gen_accent_palettes.py}); keep the two in sync. The generated overlays are
 * what views actually resolve via theme attributes; this class is used for live preview and
 * tests.</p>
 */
public final class AccentPalette {
    public static final int DEFAULT_HUE = 285;
    public static final int HUE_STEP = 5;
    private static final double SATURATION = 0.62;
    private static final double LIGHT_VALUE = 0.72;
    private static final double DARK_VALUE = 0.78;
    private static final double MIN_CONTRAST = 4.5;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int NEAR_BLACK = 0xFF0F0F0F;
    /** values-night/colors_mobile.xml's raised surface (#1E1E1E), the worst dark backdrop. */
    private static final int NIGHT_SURFACE = 0xFF1E1E1E;

    public final int hue;
    public final int accent;
    public final int accentDark;
    public final int onAccent;
    public final int progress;
    public final int progressTail;
    /** Accent for text/icons on the page or a surface: same hue, >= 4.5 contrast against it. */
    public final int accentText;

    private AccentPalette(int hue, int accent, int accentDark, int onAccent,
                          int progress, int progressTail, int accentText) {
        this.hue = hue;
        this.accent = accent;
        this.accentDark = accentDark;
        this.onAccent = onAccent;
        this.progress = progress;
        this.progressTail = progressTail;
        this.accentText = accentText;
    }

    public static int snapHue(int hue) {
        int h = Math.floorMod(hue, 360);
        int snapped = ((h + HUE_STEP / 2) / HUE_STEP) * HUE_STEP;
        return snapped % 360;
    }

    public static AccentPalette of(int hue, boolean night) {
        int snapped = snapHue(hue);
        double s = SATURATION;
        double v = night ? DARK_VALUE : LIGHT_VALUE;
        int accent = hsv(snapped, s, v);
        int onAccent = -1;
        for (int i = 0; i < 40; i++) {
            accent = hsv(snapped, s, v);
            double whiteContrast = contrast(accent, WHITE);
            double blackContrast = contrast(accent, NEAR_BLACK);
            if (whiteContrast >= MIN_CONTRAST) {
                onAccent = WHITE;
                break;
            }
            if (blackContrast >= MIN_CONTRAST) {
                onAccent = NEAR_BLACK;
                break;
            }
            if (whiteContrast >= blackContrast) {
                v = Math.max(0.2, v - 0.02);
            } else {
                v = Math.min(1.0, v + 0.02);
            }
        }
        if (onAccent == -1) {
            onAccent = contrast(accent, WHITE) >= contrast(accent, NEAR_BLACK) ? WHITE : NEAR_BLACK;
        }
        int accentDark = hsv(snapped, Math.min(1.0, s + 0.08), Math.max(0.2, v * 0.80));
        int tailHue = Math.floorMod(snapped - 15, 360);
        int tail = hsv(tailHue, Math.max(0.3, s * 0.62), Math.min(1.0, v + 0.22));
        int accentText = accentText(snapped, s, v, night);
        return new AccentPalette(snapped, accent, accentDark, onAccent, accent, tail, accentText);
    }

    private static int accentText(int hue, double s, double v, boolean night) {
        int target = night ? NIGHT_SURFACE : WHITE;
        double delta = night ? 0.02 : -0.02;
        int color = hsv(hue, s, v);
        for (int i = 0; i < 80; i++) {
            if (contrast(color, target) >= MIN_CONTRAST) {
                return color;
            }
            v = Math.max(0.0, Math.min(1.0, v + delta));
            color = hsv(hue, s, v);
        }
        // Saturated blue at full brightness still misses on the dark surface: desaturate it.
        for (int i = 0; i < 80; i++) {
            if (contrast(color, target) >= MIN_CONTRAST) {
                return color;
            }
            s = Math.max(0.0, s - 0.02);
            color = hsv(hue, s, v);
        }
        return color;
    }

    /** sRGB relative luminance contrast (WCAG 2.x), ignoring alpha. */
    static double contrast(int a, int b) {
        double la = luminance(a);
        double lb = luminance(b);
        double hi = Math.max(la, lb);
        double lo = Math.min(la, lb);
        return (hi + 0.05) / (lo + 0.05);
    }

    private static double luminance(int color) {
        double r = linear(((color >> 16) & 0xFF) / 255.0);
        double g = linear(((color >> 8) & 0xFF) / 255.0);
        double b = linear((color & 0xFF) / 255.0);
        return 0.2126 * r + 0.7152 * g + 0.0722 * b;
    }

    private static double linear(double c) {
        return c <= 0.03928 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }

    private static int hsv(int hue, double s, double v) {
        double h = Math.floorMod(hue, 360) / 360.0;
        int i = (int) (h * 6.0);
        double f = h * 6.0 - i;
        double p = v * (1.0 - s);
        double q = v * (1.0 - s * f);
        double t = v * (1.0 - s * (1.0 - f));
        double r;
        double g;
        double b;
        switch (i % 6) {
            case 0: r = v; g = t; b = p; break;
            case 1: r = q; g = v; b = p; break;
            case 2: r = p; g = v; b = t; break;
            case 3: r = p; g = q; b = v; break;
            case 4: r = t; g = p; b = v; break;
            default: r = v; g = p; b = q; break;
        }
        int ri = (int) Math.floor(r * 255.0 + 0.5);
        int gi = (int) Math.floor(g * 255.0 + 0.5);
        int bi = (int) Math.floor(b * 255.0 + 0.5);
        return 0xFF000000 | (ri << 16) | (gi << 8) | bi;
    }
}
