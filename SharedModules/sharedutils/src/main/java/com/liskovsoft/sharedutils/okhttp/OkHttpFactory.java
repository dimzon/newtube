package com.liskovsoft.sharedutils.okhttp;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import okhttp3.Interceptor;
import okhttp3.OkHttpClient;

/**
 * The single entry point for constructing every OkHttp client in NewTube.
 *
 * <p>All production {@link OkHttpClient.Builder} instances start here: {@link #newBuilder(Profile)}
 * creates a new standalone client builder and {@link #derive(OkHttpClient)} starts a builder that
 * copies an existing client (same connection pool, proxy, DNS, TLS and interceptors).</p>
 *
 * <p>Attach custom hooks or interceptors in one place with {@link #addHook(BuilderHook)},
 * {@link #addInterceptor(Interceptor)} or {@link #addNetworkInterceptor(Interceptor)}. Hooks run
 * for every new standalone builder, with the {@link Profile} telling them what the client is for
 * (shared API/streaming base, isolated media transport, network probe, Lounge cast or the proxy
 * dialog test). Clients derived from a base copy the base's hooks/interceptors through
 * {@link OkHttpClient#newBuilder()}, so a hook registered before the app builds its first client
 * reaches every client without being attached twice.</p>
 *
 * <p>Hooks run after the profile's built-in setup and before the caller's own builder calls.
 * The {@link #SHARED} profile applies the full common configuration from {@link OkHttpCommons}
 * (proxy, DNS, TLS, timeouts, pool, decompression, debug logging); the other profiles deliberately
 * keep OkHttp's stock TLS/timeouts so isolated clients stay isolated, and their callers configure
 * the profile they need.</p>
 */
public final class OkHttpFactory {
    /** What a new client is used for; a {@link BuilderHook} may branch on it. */
    public enum Profile {
        /** Shared base client plus every client derived from it (API, streaming, downloads, DIAL, probes). */
        SHARED,
        /** Standalone media transport client (stock TLS, media pool/proxy sharing). */
        MEDIA,
        /** Isolated one-off connectivity probe (own pool, proxy and DNS). */
        PROBE,
        /** Cast/Lounge command and streaming clients. */
        LOUNGE,
        /** Isolated DNS-over-HTTPS bootstrap client (own DNS/TLS/protocols). */
        DOH,
        /** Reserved for a future isolated test profile. */
        TEST
    }

    /** A builder hook run once for every new standalone client built by the factory. */
    @FunctionalInterface
    public interface BuilderHook {
        void onBuilder(@NonNull Profile profile, @NonNull OkHttpClient.Builder builder);
    }

    private static final List<BuilderHook> sHooks = new CopyOnWriteArrayList<>();

    private OkHttpFactory() {
    }

    /**
     * Registers a hook for all clients built through {@link #newBuilder(Profile)} after this call.
     * Register at app startup (before the first client is built); derived clients inherit it from
     * their base client.
     */
    public static void addHook(@NonNull BuilderHook hook) {
        sHooks.add(hook);
    }

    /** Unregisters a hook previously added with {@link #addHook(BuilderHook)}. */
    public static boolean removeHook(@Nullable BuilderHook hook) {
        return hook != null && sHooks.remove(hook);
    }

    /**
     * Convenience hook: adds an application interceptor to every new standalone client.
     *
     * @return the registered hook handle, for {@link #removeHook(BuilderHook)}
     */
    @NonNull
    public static BuilderHook addInterceptor(@NonNull Interceptor interceptor) {
        BuilderHook hook = (profile, builder) -> builder.addInterceptor(interceptor);
        addHook(hook);
        return hook;
    }

    /**
     * Convenience hook: adds a network interceptor to every new standalone client.
     *
     * @return the registered hook handle, for {@link #removeHook(BuilderHook)}
     */
    @NonNull
    public static BuilderHook addNetworkInterceptor(@NonNull Interceptor interceptor) {
        BuilderHook hook = (profile, builder) -> builder.addNetworkInterceptor(interceptor);
        addHook(hook);
        return hook;
    }

    /** Removes every registered hook (a full reset; tests and clean reconfiguration). */
    public static void clearHooks() {
        sHooks.clear();
    }

    /**
     * Starts a new standalone client builder for {@code profile}. Only {@link Profile#SHARED}
     * applies {@link OkHttpCommons#setupBuilder(OkHttpClient.Builder)}; the other profiles begin
     * with stock OkHttp defaults. Registered hooks run last.
     */
    @NonNull
    public static OkHttpClient.Builder newBuilder(@NonNull Profile profile) {
        OkHttpClient.Builder builder = new OkHttpClient.Builder();
        if (profile == Profile.SHARED) {
            OkHttpCommons.setupBuilder(builder);
        }
        for (BuilderHook hook : sHooks) {
            hook.onBuilder(profile, builder);
        }
        return builder;
    }

    /**
     * Starts a builder derived from an existing client, preserving its pool, proxy, DNS, TLS,
     * protocols, event listener and interceptors (including hooks registered when it was built).
     */
    @NonNull
    public static OkHttpClient.Builder derive(@NonNull OkHttpClient base) {
        return base.newBuilder();
    }
}
