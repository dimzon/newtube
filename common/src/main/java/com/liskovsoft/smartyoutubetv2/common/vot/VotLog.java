package com.liskovsoft.smartyoutubetv2.common.vot;

import java.util.Locale;

import androidx.annotation.Nullable;

/**
 * Logging seam of the VOT client. The phone controller installs a sink that forwards to the
 * app logger; unit tests leave it empty so no Android runtime is needed.
 */
public final class VotLog {
    public interface Sink {
        void log(String level, String message);
    }

    @Nullable
    private static volatile Sink sSink;

    private VotLog() {
    }

    public static void setSink(@Nullable Sink sink) {
        sSink = sink;
    }

    static void d(String message, Object... args) {
        log("D", message, args);
    }

    static void i(String message, Object... args) {
        log("I", message, args);
    }

    static void w(String message, Object... args) {
        log("W", message, args);
    }

    static void e(String message, Object... args) {
        log("E", message, args);
    }

    private static void log(String level, String message, Object... args) {
        Sink sink = sSink;
        if (sink == null) {
            return;
        }
        sink.log(level, format(message, args));
    }

    private static String format(String message, Object... args) {
        if (message == null) {
            return "";
        }
        if (args == null || args.length == 0) {
            return message;
        }
        try {
            return String.format(Locale.ROOT, message, args);
        } catch (RuntimeException e) {
            return message;
        }
    }
}
