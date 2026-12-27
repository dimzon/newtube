package com.liskovsoft.youtubeapi.common.helpers;

import android.net.Uri;

import com.liskovsoft.sharedutils.mylogger.Log;

/**
 * Mobile TTFF: lets the app warm the per-video media host before the first real media request.
 * The network stack is OkHttp-only; the app installs a {@link RouteAdvisor} that uses the shared
 * OkHttp media client, so the DNS + TCP/TLS handshake is already paid for when media starts.
 *
 * <p>The host lives in the raw streaming URL and is NOT affected by deciphering - descrambling
 * only rewrites the {@code n} and {@code sig} query params - so the pre-transform URL is a valid
 * source for it.</p>
 *
 * <p>Off by default so the TV path stays unchanged; the mobile flavor enables it at startup.</p>
 */
public final class MediaHostPreconnect {
    private static final String TAG = MediaHostPreconnect.class.getSimpleName();

    private static volatile boolean sEnabled;
    private static volatile boolean sEarlyEnabled = true;
    private static volatile RouteAdvisor sRouteAdvisor;

    private MediaHostPreconnect() {
    }

    /** The app's OkHttp media warmer. All work stays on the caller's thread. */
    public interface RouteAdvisor {
        /** Warm {@code host}; best effort, never throws. */
        void warm(String host);
    }

    public static void setRouteAdvisor(RouteAdvisor advisor) {
        sRouteAdvisor = advisor;
    }

    public static void setEnabled(boolean enabled) {
        sEnabled = enabled;
    }

    /** Debug-playground hook: disables the early (pre-transform) warm. */
    public static void setEarlyEnabled(boolean enabled) {
        sEarlyEnabled = enabled;
    }

    /** Pre-transform warm: a no-op when the early path is disabled for measurement. */
    public static void warmUrlEarly(String url) {
        if (sEarlyEnabled) {
            warmUrl(url);
        }
    }

    /** Warms the host of {@code url} through the installed advisor; failures are swallowed. */
    public static void warmUrl(String url) {
        if (!sEnabled || url == null) {
            return;
        }

        try {
            String host = Uri.parse(url).getHost();
            RouteAdvisor advisor = sRouteAdvisor;
            if (host != null && advisor != null) {
                advisor.warm(host);
            }
        } catch (Throwable e) {
            Log.d(TAG, "media host preconnect skipped: %s", e.getClass().getSimpleName());
        }
    }
}
