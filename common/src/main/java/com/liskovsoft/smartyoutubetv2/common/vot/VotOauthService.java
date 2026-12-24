package com.liskovsoft.smartyoutubetv2.common.vot;

import androidx.annotation.Nullable;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * NEWTUBE(vot): Yandex OAuth implicit flow for the optional lively-voice token.
 *
 * <p>Mirrors VTube's {@code VotOauthService} (reverse-engineered from {@code ru.videos.vtube}
 * 32.80.264): the authorize page is opened in an in-app WebView, Yandex redirects back to
 * {@code https://oauth.yandex.ru/verification_code#access_token=...} and the token is read from
 * the query or fragment of that exact URL. The client id belongs to VTube's registered Yandex
 * OAuth application; no secret is involved in the implicit flow.</p>
 */
public final class VotOauthService {
    /** VTube's Yandex OAuth application id (implicit flow, no client secret). */
    public static final String CLIENT_ID = "b5c2bbbcfe6747b5873a93caf436f820";
    private static final String AUTHORIZE_URL = "https://oauth.yandex.ru/authorize";
    private static final String AUTHORIZE_ORIGIN = "yandex_auth_sdk_android_v3";
    private static final String CALLBACK_HOST = "oauth.yandex.ru";
    private static final String CALLBACK_PATH = "/verification_code";
    /** Yandex Auth SDK App Links callback for Android-platform OAuth clients. */
    private static final String SDK_CALLBACK_HOST = "yx" + CLIENT_ID + ".oauth.yandex.ru";
    private static final String SDK_CALLBACK_PATH = "/auth/finish";
    private static final String SDK_CALLBACK_SCHEME = "yx" + CLIENT_ID;
    private static final String SDK_CALLBACK_REDIRECT_URI =
            "https://" + SDK_CALLBACK_HOST + SDK_CALLBACK_PATH + "?platform=android";

    private VotOauthService() {
    }

    public static String buildAuthorizeUrl() {
        return buildAuthorizeUrl(java.util.UUID.randomUUID().toString());
    }

    /**
     * Same URL Yandex Auth SDK builds: implicit token flow with an explicit Android App Links
     * redirect_uri, a state and the SDK origin. Without redirect_uri + state Yandex stops at
     * its "app not installed" finish page instead of handing the token back to the WebView.
     */
    public static String buildAuthorizeUrl(@Nullable String state) {
        String safeState = state != null && !state.isEmpty()
                ? state : java.util.UUID.randomUUID().toString();
        return AUTHORIZE_URL
                + "?response_type=token"
                + "&client_id=" + CLIENT_ID
                + "&redirect_uri=" + urlEncode(SDK_CALLBACK_REDIRECT_URI)
                + "&state=" + urlEncode(safeState)
                + "&force_confirm=true"
                + "&origin=" + AUTHORIZE_ORIGIN;
    }

    private static String urlEncode(String value) {
        try {
            return java.net.URLEncoder.encode(value, "UTF-8");
        } catch (java.io.UnsupportedEncodingException e) {
            return value;
        }
    }

    /** True when the URL is the Yandex OAuth callback carrying either a token or an error. */
    public static boolean isOauthCallbackUrl(@Nullable String url) {
        return extractAccessToken(url) != null || extractErrorDescription(url) != null
                || hasCallbackParam(url, "error");
    }

    @Nullable
    public static String extractAccessToken(@Nullable String url) {
        return extractOauthParam(url, "access_token");
    }

    @Nullable
    public static String extractErrorDescription(@Nullable String url) {
        String description = extractOauthParam(url, "error_description");
        if (description != null && !description.isEmpty()) {
            return description;
        }
        String error = extractOauthParam(url, "error");
        if (error == null || error.isEmpty()) {
            return null;
        }
        return error.replace('_', ' ');
    }

    private static boolean hasCallbackParam(@Nullable String url, String name) {
        return extractOauthParam(url, name) != null;
    }

    @Nullable
    private static String extractOauthParam(@Nullable String url, String name) {
        if (url == null || name == null) {
            return null;
        }
        try {
            URI uri = new URI(url);
            if (!isCallbackUri(uri)) {
                return null;
            }
            String value = findRawParam(uri.getRawQuery(), name);
            if (value == null) {
                value = findRawParam(uri.getRawFragment(), name);
            }
            if (value == null || value.trim().isEmpty()) {
                return null;
            }
            return percentDecode(value);
        } catch (Exception e) {
            return null;
        }
    }

    /** Legacy implicit-flow callback and Yandex Auth SDK Android App Links callback. */
    private static boolean isCallbackUri(URI uri) {
        if (uri == null || uri.getRawUserInfo() != null
                || (uri.getPort() != -1 && uri.getPort() != 443)) {
            return false;
        }
        String scheme = uri.getScheme();
        String path = uri.getPath();
        if ("https".equalsIgnoreCase(scheme)) {
            String host = uri.getHost();
            if (host == null) {
                return false;
            }
            if (CALLBACK_HOST.equalsIgnoreCase(host) && CALLBACK_PATH.equals(path)) {
                return true;
            }
            return SDK_CALLBACK_HOST.equalsIgnoreCase(host) && SDK_CALLBACK_PATH.equals(path);
        }
        if (SDK_CALLBACK_SCHEME.equalsIgnoreCase(scheme)) {
            String host = uri.getHost();
            return (host == null || host.isEmpty()) && SDK_CALLBACK_PATH.equals(path);
        }
        return false;
    }

    @Nullable
    private static String findRawParam(@Nullable String encodedParams, String name) {
        if (encodedParams == null || encodedParams.isEmpty()) {
            return null;
        }
        for (String pair : encodedParams.split("&")) {
            int equals = pair.indexOf('=');
            String rawKey = equals >= 0 ? pair.substring(0, equals) : pair;
            if (name.equals(percentDecode(rawKey))) {
                return equals >= 0 ? pair.substring(equals + 1) : "";
            }
        }
        return null;
    }

    /** Percent-decodes UTF-8 without turning '+' into a space (tokens may contain '+'). */
    private static String percentDecode(String value) {
        if (value == null || value.indexOf('%') < 0) {
            return value;
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '%' && i + 2 < value.length()) {
                int hi = Character.digit(value.charAt(i + 1), 16);
                int lo = Character.digit(value.charAt(i + 2), 16);
                if (hi >= 0 && lo >= 0) {
                    out.write((hi << 4) | lo);
                    i += 2;
                    continue;
                }
            }
            byte[] bytes = String.valueOf(c).getBytes(StandardCharsets.UTF_8);
            out.write(bytes, 0, bytes.length);
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    /** True for the Yandex hosts the OAuth page itself needs (main-frame navigation guard). */
    public static boolean isYandexAuthHost(@Nullable String url) {
        if (url == null || url.isEmpty()) {
            return false;
        }
        try {
            URI uri = new URI(url);
            String scheme = uri.getScheme();
            if (!"https".equalsIgnoreCase(scheme) && !"http".equalsIgnoreCase(scheme)) {
                return false;
            }
            String host = uri.getHost();
            if (host == null) {
                return false;
            }
            String lower = host.toLowerCase(Locale.ROOT);
            return lower.equals("yandex.ru") || lower.endsWith(".yandex.ru")
                    || lower.equals("yandex.net") || lower.endsWith(".yandex.net")
                    || lower.equals("yandex.com") || lower.endsWith(".yandex.com")
                    || lower.equals("ya.ru") || lower.endsWith(".ya.ru");
        } catch (Exception e) {
            return false;
        }
    }
}
