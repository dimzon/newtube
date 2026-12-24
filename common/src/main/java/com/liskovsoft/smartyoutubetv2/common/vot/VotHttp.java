package com.liskovsoft.smartyoutubetv2.common.vot;

import androidx.annotation.Nullable;

import com.liskovsoft.sharedutils.okhttp.OkHttpFactory;
import com.liskovsoft.sharedutils.okhttp.OkHttpManager;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import okhttp3.Call;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * HTTP transport of the Yandex VOT API.
 *
 * <p>Production clients derive from the app's shared OkHttp client (same pool, proxy, DNS and
 * TLS setup as the rest of the app); no separate raw client is created. The Yandex host is not in
 * the Fake-SNI host list, so it keeps its real SNI and fails gracefully on its own.</p>
 */
public class VotHttp {
    public interface Factory {
        VotHttp create();
    }

    public static final Factory DEFAULT_FACTORY = VotHttp::new;

    private static final MediaType PROTOBUF = MediaType.parse("application/x-protobuf");
    private static final MediaType JSON = MediaType.parse("application/json");
    private static final String PATH_SESSION = "/session/create";
    private static final String PATH_TRANSLATE = "/video-translation/translate";
    private static final String PATH_AUDIO = "/video-translation/audio";
    private static final String PATH_FAIL_AUDIO = "/video-translation/fail-audio-js";

    private final String mBaseUrl;
    private final OkHttpClient mClient;
    private volatile Call mActiveCall;
    private volatile boolean mCancelled;

    /** Production transport: derives from the shared client and keeps the fork's media timeouts. */
    public VotHttp() {
        this("https://" + VotConfig.HOST, createDefaultClient());
    }

    /** Test constructor against a local server. */
    VotHttp(String baseUrl) {
        this(baseUrl, new OkHttpClient.Builder()
                .connectTimeout(5, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .writeTimeout(10, TimeUnit.SECONDS)
                .build());
    }

    VotHttp(String baseUrl, OkHttpClient client) {
        mBaseUrl = baseUrl;
        mClient = client;
    }

    private static OkHttpClient createDefaultClient() {
        // The streaming client is the shared client without the 45 s whole-call bound (audio
        // chunks can legitimately take longer on a slow mobile link); pool/DNS/TLS stay shared.
        return OkHttpFactory.derive(OkHttpManager.instance().getStreamingClient())
                .connectTimeout(30, TimeUnit.SECONDS)
                .readTimeout(120, TimeUnit.SECONDS)
                .writeTimeout(120, TimeUnit.SECONDS)
                .build();
    }

    public static final class HttpFailure extends IOException {
        public final int statusCode;
        public final byte[] responseBody;

        HttpFailure(int statusCode, byte[] responseBody) {
            super("Yandex HTTP " + statusCode);
            this.statusCode = statusCode;
            this.responseBody = responseBody;
        }
    }

    public void cancel() {
        mCancelled = true;
        Call active = mActiveCall;
        if (active != null) {
            active.cancel();
        }
    }

    public byte[] postSession(byte[] body, Map<String, String> headers) throws IOException {
        return execute(PATH_SESSION, "POST", RequestBody.create(PROTOBUF, body), headers, 0);
    }

    public byte[] postTranslate(byte[] body, Map<String, String> headers) throws IOException {
        return execute(PATH_TRANSLATE, "POST", RequestBody.create(PROTOBUF, body), headers, 0);
    }

    public byte[] putAudio(byte[] body, Map<String, String> headers, int timeoutSeconds) throws IOException {
        return execute(PATH_AUDIO, "PUT", RequestBody.create(PROTOBUF, body), headers, timeoutSeconds);
    }

    public byte[] putFailAudio(String json, Map<String, String> headers) throws IOException {
        return execute(PATH_FAIL_AUDIO, "PUT",
                RequestBody.create(JSON, json.getBytes(StandardCharsets.UTF_8)), headers, 0);
    }

    @Nullable
    private byte[] execute(String path, String method, RequestBody requestBody, Map<String, String> headers,
                           int timeoutSeconds) throws IOException {
        String contentType = requestBody.contentType() != null
                ? requestBody.contentType().toString() : "application/x-protobuf";
        Request.Builder builder = new Request.Builder()
                .url(mBaseUrl + path)
                .method(method, requestBody)
                .header("Accept", "application/x-protobuf")
                .header("Accept-Language", "en")
                .header("Content-Type", contentType)
                .header("User-Agent", VotConfig.USER_AGENT)
                .header("Pragma", "no-cache")
                .header("Cache-Control", "no-cache");

        if (headers != null) {
            for (Map.Entry<String, String> entry : headers.entrySet()) {
                builder.header(entry.getKey(), entry.getValue());
            }
        }

        Call call = mClient.newCall(builder.build());
        if (timeoutSeconds > 0) {
            call.timeout().timeout(timeoutSeconds, TimeUnit.SECONDS);
        }
        mActiveCall = call;
        if (mCancelled) {
            call.cancel();
        }
        try (Response response = call.execute()) {
            if (!response.isSuccessful()) {
                byte[] errorBody = response.body() != null
                        ? response.peekBody(64 * 1024).bytes() : new byte[0];
                throw new HttpFailure(response.code(), errorBody);
            }
            if (response.body() == null) {
                return null;
            }
            return response.body().bytes();
        } finally {
            mActiveCall = null;
        }
    }
}
