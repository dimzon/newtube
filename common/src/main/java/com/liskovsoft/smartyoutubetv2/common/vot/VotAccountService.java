package com.liskovsoft.smartyoutubetv2.common.vot;

import androidx.annotation.Nullable;

import com.liskovsoft.sharedutils.okhttp.OkHttpFactory;
import com.liskovsoft.sharedutils.okhttp.OkHttpManager;

import java.io.IOException;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * NEWTUBE(vot): verifies a Yandex OAuth token and reads the account display name, mirroring
 * VTube's {@code VotAccountService} ({@code https://login.yandex.ru/info?format=json} with
 * {@code Authorization: OAuth <token>}). Used on a background thread after the in-app login;
 * a 401 from Yandex means the token is no longer valid.
 */
public final class VotAccountService {
    private static final String DEFAULT_INFO_URL = "https://login.yandex.ru/info?format=json";
    private static final Pattern ID = Pattern.compile("\"id\"\\s*:\\s*\"?([^\",}\\s]+)");
    private static final Pattern DISPLAY_NAME = Pattern.compile("\"display_name\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"");
    private static final Pattern LOGIN = Pattern.compile("\"login\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"");
    private static final Pattern REAL_NAME = Pattern.compile("\"real_name\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"");

    private final String mInfoUrl;
    private volatile OkHttpClient mClient;

    public static final class Profile {
        public final int code;
        @Nullable
        public final String id;
        @Nullable
        public final String name;

        Profile(int code, @Nullable String id, @Nullable String name) {
            this.code = code;
            this.id = id;
            this.name = name;
        }
    }

    public VotAccountService() {
        this(DEFAULT_INFO_URL, null);
    }

    /** Test seam: a local endpoint and a plain client (no Android OkHttp setup). */
    VotAccountService(String infoUrl, @Nullable OkHttpClient client) {
        mInfoUrl = infoUrl;
        mClient = client;
    }

    /**
     * Blocking call; run off the main thread. Returns HTTP 401 for an invalid token; other HTTP
     * statuses are returned with empty profile fields. Throws IOException on network failure.
     */
    public Profile fetchProfile(String token) throws IOException {
        String cleanToken = token != null ? token.trim() : "";
        Request request = new Request.Builder()
                .url(mInfoUrl)
                .header("Authorization", "OAuth " + cleanToken)
                .header("Accept", "application/json")
                .get()
                .build();
        try (Response response = client().newCall(request).execute()) {
            int code = response.code();
            if (code != 200 || response.body() == null) {
                return new Profile(code, null, null);
            }
            String json = response.body().string();
            String id = emptyToNull(extract(ID, json));
            String name = emptyToNull(extract(DISPLAY_NAME, json));
            if (name == null) {
                name = emptyToNull(extract(LOGIN, json));
            }
            if (name == null) {
                name = emptyToNull(extract(REAL_NAME, json));
            }
            if (name == null && id != null) {
                name = "ID " + id;
            }
            return new Profile(200, id, name);
        }
    }

    private OkHttpClient client() {
        OkHttpClient client = mClient;
        if (client == null) {
            synchronized (this) {
                client = mClient;
                if (client == null) {
                    // Same shared pool/proxy/TLS as the rest of the app's API traffic (no Fake-SNI
                    // host list addition: login.yandex.ru keeps its real SNI).
                    client = OkHttpFactory.derive(OkHttpManager.instance().getClient())
                            .connectTimeout(10, TimeUnit.SECONDS)
                            .readTimeout(10, TimeUnit.SECONDS)
                            .callTimeout(15, TimeUnit.SECONDS)
                            .build();
                    mClient = client;
                }
            }
        }
        return client;
    }

    @Nullable
    private static String extract(Pattern pattern, String json) {
        Matcher matcher = pattern.matcher(json);
        if (!matcher.find()) {
            return null;
        }
        return unescapeJsonString(matcher.group(1));
    }

    @Nullable
    private static String emptyToNull(@Nullable String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String unescapeJsonString(String raw) {
        if (raw == null || raw.indexOf('\\') < 0) {
            return raw;
        }
        StringBuilder out = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c != '\\' || i + 1 >= raw.length()) {
                out.append(c);
                continue;
            }
            char esc = raw.charAt(++i);
            switch (esc) {
                case '"':
                case '\\':
                case '/':
                    out.append(esc);
                    break;
                case 'b':
                    out.append('\b');
                    break;
                case 'f':
                    out.append('\f');
                    break;
                case 'n':
                    out.append('\n');
                    break;
                case 'r':
                    out.append('\r');
                    break;
                case 't':
                    out.append('\t');
                    break;
                case 'u':
                    if (i + 4 < raw.length()) {
                        try {
                            out.append((char) Integer.parseInt(raw.substring(i + 1, i + 5), 16));
                            i += 4;
                        } catch (NumberFormatException e) {
                            out.append("\\u");
                        }
                    } else {
                        out.append("\\u");
                    }
                    break;
                default:
                    out.append(esc);
                    break;
            }
        }
        return out.toString();
    }
}
