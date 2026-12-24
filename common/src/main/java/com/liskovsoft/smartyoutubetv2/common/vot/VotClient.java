package com.liskovsoft.smartyoutubetv2.common.vot;

import androidx.annotation.Nullable;

import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.reactivex.rxjava3.core.Observable;
import io.reactivex.rxjava3.core.ObservableEmitter;
import io.reactivex.rxjava3.schedulers.Schedulers;

/**
 * Yandex VOT client: session creation, translation request, status polling and the audio upload
 * handshake ({@code AUDIO_REQUESTED}).
 *
 * <p>Ported from the MIT-licensed SmartTube VOT patch, decoupled from preferences and Android
 * runtime classes so it can be unit-tested with a scripted local server. Callers pass the OAuth
 * token and voice mode in {@link Request}; the controller owns the settings.</p>
 */
public class VotClient {
    private static final String TAG = VotClient.class.getSimpleName();
    private static final int MAX_POLL_ATTEMPTS = 180;
    private static final int DEFAULT_MIN_POLL_SEC = 3;
    private static final int DEFAULT_MAX_POLL_SEC = 20;
    private static final int REQUEST_RETRIES = 3;
    private static final int UPLOAD_CHUNK_RETRIES = 6;
    private static final String SESSION_MODULE = "video-translation";

    /** Optional source of the original audio (SABR downloader / stream) for AUDIO_REQUESTED. */
    public interface AudioSource {
        @Nullable
        InputStream open() throws IOException;
    }

    /** Sleeping seam so polling/retry tests do not wait on wall-clock time. */
    public interface Sleeper {
        void sleepSeconds(int seconds) throws InterruptedException;
    }

    /** Immutable description of one translation request. */
    public static final class Request {
        public final String youtubeUrl;
        public final double durationSec;
        public final String videoTitle;
        public final String sourceLang;
        public final String targetLang;
        public final boolean lively;
        @Nullable
        public final String oauthToken;
        @Nullable
        public final AudioSource audioSource;

        public Request(String youtubeUrl, double durationSec, @Nullable String videoTitle,
                       @Nullable String sourceLang, @Nullable String targetLang, boolean lively,
                       @Nullable String oauthToken, @Nullable AudioSource audioSource) {
            this.youtubeUrl = youtubeUrl;
            this.durationSec = durationSec;
            this.videoTitle = videoTitle;
            this.sourceLang = sourceLang == null || sourceLang.isEmpty()
                    ? VotConfig.REQUEST_LANG : sourceLang;
            this.targetLang = targetLang == null || targetLang.isEmpty()
                    ? VotConfig.RESPONSE_LANG : targetLang;
            this.lively = lively;
            this.oauthToken = oauthToken;
            this.audioSource = audioSource;
        }

        public Request withAudioSource(@Nullable AudioSource source) {
            return new Request(youtubeUrl, durationSec, videoTitle, sourceLang, targetLang, lively,
                    oauthToken, source);
        }
    }

    /** Thrown internally when the subscription was cancelled; never delivered as an error event. */
    private static final class VotCancelled extends IOException {
        VotCancelled() {
            super("Translation cancelled");
        }
    }

    private final VotHttp.Factory mHttpFactory;
    private final Sleeper mSleeper;
    private final int mMinPollSec;
    private final int mMaxPollSec;
    private final int mMaxPollAttempts;

    public VotClient() {
        this(VotHttp.DEFAULT_FACTORY, seconds -> {
            if (seconds > 0) {
                Thread.sleep(seconds * 1000L);
            }
        }, DEFAULT_MIN_POLL_SEC, DEFAULT_MAX_POLL_SEC, MAX_POLL_ATTEMPTS);
    }

    /** Test seam: point the client at a local server. */
    VotClient(VotHttp.Factory httpFactory) {
        this(httpFactory, seconds -> { }, 0, 0, 64);
    }

    VotClient(VotHttp.Factory httpFactory, Sleeper sleeper, int minPollSec, int maxPollSec,
              int maxPollAttempts) {
        mHttpFactory = httpFactory;
        mSleeper = sleeper;
        mMinPollSec = Math.max(0, minPollSec);
        mMaxPollSec = Math.max(mMinPollSec, maxPollSec);
        mMaxPollAttempts = Math.max(1, maxPollAttempts);
    }

    /**
     * Starts a translation as an RxJava stream of {@link VotProgress} events (waiting / ready /
     * failed). Runs on the IO scheduler; disposing cancels the active HTTP call and upload.
     */
    public Observable<VotProgress> observeTranslation(Request request) {
        return Observable.<VotProgress>create(emitter -> {
            // Each subscription owns its HTTP transport, session and upload so cancelling one run
            // cannot touch another.
            Run run = new Run(request, mHttpFactory.create(), mSleeper, mMinPollSec, mMaxPollSec,
                    mMaxPollAttempts, emitter);
            emitter.setCancellable(run::cancel);
            run.execute();
        }).subscribeOn(Schedulers.io());
    }

    private static final class Run {
        private final Request mRequest;
        private final VotHttp mHttp;
        private final Sleeper mSleeper;
        private final int mMinPollSec;
        private final int mMaxPollSec;
        private final int mMaxPollAttempts;
        private final ObservableEmitter<VotProgress> mEmitter;
        private volatile boolean mCancelled;
        @Nullable
        private VotSession mSession;
        private boolean mSessionResetOnce;
        private boolean mLively;
        private int mPollAttempts;

        Run(Request request, VotHttp http, Sleeper sleeper, int minPollSec, int maxPollSec,
            int maxPollAttempts, ObservableEmitter<VotProgress> emitter) {
            mRequest = request;
            mHttp = http;
            mSleeper = sleeper;
            mMinPollSec = minPollSec;
            mMaxPollSec = maxPollSec;
            mMaxPollAttempts = maxPollAttempts;
            mEmitter = emitter;
        }

        void cancel() {
            mCancelled = true;
            mHttp.cancel();
        }

        void execute() {
            try {
                if (isInactive()) {
                    return;
                }
                // Live voices run on a registered Yandex session; without a token the API answers
                // SESSION_REQUIRED, so ask for the standard voice right away.
                mLively = mRequest.lively && hasOAuthToken();
                VotTranslationResponse response = requestTranslation();
                boolean allowAudioFallback = true;
                while (true) {
                    logResponse(response);
                    if (isInactive()) {
                        return;
                    }
                    if (mLively && shouldFallbackFromLively(response)) {
                        VotLog.w(TAG, "lively voice unavailable (%s); retrying with standard voice",
                                response.message);
                        mLively = false;
                        response = requestTranslation();
                        continue;
                    }
                    if (response.status == VotTranslationResponse.STATUS_SESSION_REQUIRED) {
                        if (mLively) {
                            // The API asks for an authorized session for live voices: retry with
                            // the standard voice instead of failing the translation.
                            VotLog.w(TAG, "lively voice requires an authorized session; retrying standard voice");
                            mLively = false;
                            mSession = null;
                            response = requestTranslation();
                            continue;
                        }
                        if (mSessionResetOnce) {
                            throw new VotException("auth required", VotErrorKind.AUTH);
                        }
                        mSessionResetOnce = true;
                        mSession = null;
                        response = requestTranslation();
                        continue;
                    }
                    if (response.status == VotTranslationResponse.STATUS_AUDIO_REQUESTED && allowAudioFallback) {
                        emit(VotProgress.waiting(0, response.status));
                        allowAudioFallback = false;
                        handleAudioRequested(response.translationId);
                        response = requestTranslation();
                        continue;
                    }
                    if (response.isReady() && response.url != null && !response.url.isEmpty()) {
                        emit(VotProgress.ready(response.url, response.isLivelyVoice));
                        return;
                    }
                    if (response.status == VotTranslationResponse.STATUS_FAILED) {
                        String message = response.message != null ? response.message : "Translation failed";
                        emit(VotProgress.failed(message, classifyFailureMessage(message)));
                        return;
                    }
                    if (response.isWaiting() || response.status == VotTranslationResponse.STATUS_AUDIO_REQUESTED) {
                        emit(VotProgress.waiting(response.remainingTimeSec, response.status));
                        if (mPollAttempts >= mMaxPollAttempts) {
                            emit(VotProgress.failed("Translation timeout", VotErrorKind.TIMEOUT));
                            return;
                        }
                        mPollAttempts++;
                        sleep(pollWaitSec(response.remainingTimeSec));
                        checkActive();
                        response = requestTranslation();
                        continue;
                    }
                    emit(VotProgress.failed("Unexpected translation status: " + response.status,
                            VotErrorKind.PROTOCOL));
                    return;
                }
            } catch (VotCancelled e) {
                // Subscription cancelled: no event.
            } catch (VotException e) {
                emit(VotProgress.failed(e.getMessage(), e.getKind()));
            } catch (IOException e) {
                if (!isInactive()) {
                    emit(VotProgress.failed(e.getMessage(), classifyIo(e)));
                }
            } catch (RuntimeException e) {
                VotLog.e(TAG, "VOT client error: %s", e.toString());
                emit(VotProgress.failed(e.getMessage(), VotErrorKind.UNKNOWN));
            } finally {
                if (!mEmitter.isDisposed()) {
                    mEmitter.onComplete();
                }
            }
        }

        private static void logResponse(VotTranslationResponse response) {
            if (response == null) {
                VotLog.w(TAG, "translate response: null");
                return;
            }
            VotLog.d(TAG, "translate response: status=%s remaining=%s hasUrl=%s lively=%s id=%s msg=%s",
                    response.status, response.remainingTimeSec,
                    response.url != null && !response.url.isEmpty(), response.isLivelyVoice,
                    response.translationId != null && !response.translationId.isEmpty(),
                    response.message);
        }

        private VotTranslationResponse requestTranslation() throws IOException, VotException {
            byte[] body = VotProtobuf.encodeTranslationRequest(
                    mRequest.youtubeUrl,
                    mRequest.durationSec,
                    mRequest.sourceLang,
                    mRequest.targetLang,
                    true, // Match current vot.js: polling keeps the firstRequest API flag enabled.
                    mLively,
                    mRequest.videoTitle
            );
            IOException lastIo = null;
            VotException lastVot = null;
            for (int attempt = 1; attempt <= REQUEST_RETRIES; attempt++) {
                checkActive();
                try {
                    ensureSession();
                    Map<String, String> headers = translateHeaders(body);
                    byte[] raw = mHttp.postTranslate(body, headers);
                    if (raw == null || raw.length == 0) {
                        throw new IOException("Empty translation response");
                    }
                    try {
                        return VotProtobuf.decodeTranslationResponse(raw);
                    } catch (IllegalArgumentException e) {
                        throw new VotException("Bad translation response", VotErrorKind.PROTOCOL, e);
                    }
                } catch (VotHttp.HttpFailure e) {
                    if (e.statusCode == 400) {
                        // Some API edges return a typed failed-voice protobuf with HTTP 400.
                        // Retain its reason so the lively-to-standard fallback can act.
                        try {
                            VotTranslationResponse failure =
                                    VotProtobuf.decodeTranslationResponse(e.responseBody);
                            if (failure.status == VotTranslationResponse.STATUS_FAILED
                                    && failure.message != null) {
                                return failure;
                            }
                        } catch (IllegalArgumentException ignored) {
                        }
                    }
                    VotErrorKind kind = classifyHttpStatus(e.statusCode);
                    if (kind == VotErrorKind.SERVER && attempt < REQUEST_RETRIES) {
                        lastVot = new VotException(e.getMessage(), kind, e);
                        sleep(attempt);
                        continue;
                    }
                    throw new VotException(e.getMessage(), kind, e);
                } catch (IOException e) {
                    if (isInactive()) {
                        throw new VotCancelled();
                    }
                    lastIo = e;
                    if (attempt < REQUEST_RETRIES) {
                        sleep(attempt);
                        continue;
                    }
                }
            }
            if (lastVot != null) {
                throw lastVot;
            }
            if (lastIo != null) {
                throw lastIo;
            }
            throw new VotException("Translation request failed", VotErrorKind.NETWORK);
        }

        private boolean hasOAuthToken() {
            return mRequest.oauthToken != null && !mRequest.oauthToken.isEmpty();
        }

        private Map<String, String> translateHeaders(byte[] body) throws IOException, VotException {
            Map<String, String> headers = VotHeaders.sessionTranslate(mSession, body, "/video-translation/translate");
            if (mLively && hasOAuthToken()) {
                headers = VotHeaders.merge(headers, VotHeaders.oauthHeader(mRequest.oauthToken));
            }
            return headers;
        }

        private void handleAudioRequested(@Nullable String translationId) throws IOException, VotException {
            String id = translationId;
            if (id == null || id.isEmpty()) {
                VotTranslationResponse response = requestTranslation();
                id = response.translationId;
            }
            if (id == null || id.isEmpty()) {
                throw new VotException("Missing translationId for audio upload", VotErrorKind.PROTOCOL);
            }
            if (mRequest.audioSource != null && tryUploadAudioSource(id)) {
                return;
            }
            requestFailAudio();
            uploadEmptyAudio(id);
        }

        /** @return true when the whole audio source was uploaded (and acknowledged). */
        private boolean tryUploadAudioSource(String translationId) throws IOException {
            InputStream input = null;
            try {
                checkActive();
                input = mRequest.audioSource != null ? mRequest.audioSource.open() : null;
                if (input == null) {
                    return false;
                }
                final InputStream source = input;
                final String fileId = "random-web_sabr-" + UUID.randomUUID();
                VotAudioChunks.upload(source, VotAudioChunks.CHUNK_SIZE, () -> mCancelled,
                        (bytes, index, total) -> uploadChunk(translationId, fileId, bytes, index, total));
                return true;
            } catch (IOException e) {
                if (isInactive()) {
                    throw new VotCancelled();
                }
                VotLog.w(TAG, "audio upload failed; trying server fallback: %s", e.getMessage());
                return false;
            } finally {
                if (input != null) {
                    try {
                        input.close();
                    } catch (IOException ignored) {
                    }
                }
            }
        }

        private void uploadChunk(String translationId, String fileId, byte[] bytes, int index, int total)
                throws IOException {
            byte[] body = VotProtobuf.encodeAudioChunkRequest(
                    mRequest.youtubeUrl, translationId, fileId, bytes, index, total);
            IOException last = null;
            for (int attempt = 1; attempt <= UPLOAD_CHUNK_RETRIES; attempt++) {
                checkActive();
                try {
                    ensureSession();
                    Map<String, String> headers = VotHeaders.sessionTranslate(mSession, body, "/video-translation/audio");
                    byte[] response = mHttp.putAudio(body, headers,
                            attempt == 1 ? 15 : attempt == 2 ? 20 : 30);
                    int status = response != null ? VotProtobuf.decodeAudioUploadStatus(response) : 0;
                    if (status != 1 && status != 2) {
                        throw new IOException("Yandex rejected audio chunk: " + status);
                    }
                    VotLog.d(TAG, "SABR uploaded chunk=%s bytes=%s total=%s ack=%s",
                            index, bytes.length, total, status);
                    return;
                } catch (VotException e) {
                    throw new IOException(e.getMessage(), e);
                } catch (IOException e) {
                    if (isInactive()) {
                        throw new VotCancelled();
                    }
                    last = e;
                }
                if (attempt < UPLOAD_CHUNK_RETRIES) {
                    sleep(attempt);
                }
            }
            if (last != null) {
                throw last;
            }
            throw new IOException("Audio chunk upload failed");
        }

        private void requestFailAudio() throws IOException, VotException {
            String json = "{\"video_url\":\"" + mRequest.youtubeUrl.replace("\"", "\\\"") + "\"}";
            byte[] raw = mHttp.putFailAudio(json,
                    VotHeaders.simpleTranslate(json.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
            if (raw == null) {
                throw new VotException("fail-audio-js: empty response", VotErrorKind.PROTOCOL);
            }
            int status = parseJsonStatus(new String(raw, java.nio.charset.StandardCharsets.UTF_8));
            if (status != 1) {
                String body = new String(raw, java.nio.charset.StandardCharsets.UTF_8);
                if (body.length() > 80) {
                    body = body.substring(0, 80);
                }
                throw new VotException("fail-audio-js failed: status=" + status + " body=" + body,
                        VotErrorKind.PROTOCOL);
            }
        }

        private void uploadEmptyAudio(String translationId) throws IOException, VotException {
            ensureSession();
            byte[] body = VotProtobuf.encodeTranslationAudioRequest(
                    mRequest.youtubeUrl, translationId,
                    "fallback-empty-audio:video-translation:" + videoIdOf(mRequest.youtubeUrl));
            mHttp.putAudio(body, VotHeaders.sessionTranslate(mSession, body, "/video-translation/audio"), 0);
        }

        private void ensureSession() throws IOException, VotException {
            VotSession current = mSession;
            if (current != null && System.currentTimeMillis() - current.createdAtMs < current.expiresSec * 1000L) {
                return;
            }
            String uuid = VotSignature.randomToken();
            byte[] body = VotProtobuf.encodeSessionRequest(uuid, SESSION_MODULE);
            Map<String, String> headers = java.util.Collections.singletonMap(
                    "Vtrans-Signature", VotSignature.sign(body));
            IOException lastIo = null;
            for (int attempt = 1; attempt <= 2; attempt++) {
                checkActive();
                try {
                    byte[] raw = mHttp.postSession(body, headers);
                    if (raw == null || raw.length == 0) {
                        throw new IOException("Empty session response");
                    }
                    VotSession decoded;
                    try {
                        decoded = VotProtobuf.decodeSessionResponse(raw);
                    } catch (IllegalArgumentException e) {
                        throw new VotException("Bad session response", VotErrorKind.PROTOCOL, e);
                    }
                    if (decoded.secretKey == null || decoded.secretKey.isEmpty()) {
                        throw new VotException("Invalid Yandex upload session", VotErrorKind.PROTOCOL);
                    }
                    decoded.uuid = uuid;
                    decoded.createdAtMs = System.currentTimeMillis();
                    mSession = decoded;
                    return;
                } catch (VotHttp.HttpFailure e) {
                    VotErrorKind kind = classifyHttpStatus(e.statusCode);
                    if (kind == VotErrorKind.SERVER && attempt < 2) {
                        sleep(attempt);
                        continue;
                    }
                    throw new VotException(e.getMessage(), kind, e);
                } catch (IOException e) {
                    if (isInactive()) {
                        throw new VotCancelled();
                    }
                    lastIo = e;
                    if (attempt < 2) {
                        sleep(attempt);
                        continue;
                    }
                }
            }
            if (lastIo != null) {
                throw lastIo;
            }
            throw new IOException("Session creation failed");
        }

        private int pollWaitSec(int remainingTimeSec) {
            int sec = remainingTimeSec > 0 ? remainingTimeSec : 5;
            return Math.min(mMaxPollSec, Math.max(mMinPollSec, sec));
        }

        private void sleep(int seconds) throws IOException {
            if (seconds <= 0) {
                return;
            }
            try {
                mSleeper.sleepSeconds(seconds);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("Interrupted", e);
            }
        }

        private void checkActive() throws VotCancelled {
            if (isInactive()) {
                throw new VotCancelled();
            }
        }

        private boolean isInactive() {
            return mCancelled || mEmitter.isDisposed() || Thread.currentThread().isInterrupted();
        }

        private void emit(VotProgress progress) {
            if (!isInactive()) {
                mEmitter.onNext(progress);
            }
        }
    }

    /**
     * A failed live-voice request retries once with the standard voice. Auth/token refusals are
     * terminal (the standard voice would fail the same way); any other reason (unavailable live
     * voices, generic server failure, rate limit of the live engine) falls back to standard.
     */
    private static boolean shouldFallbackFromLively(VotTranslationResponse response) {
        if (response == null || response.status != VotTranslationResponse.STATUS_FAILED) {
            return false;
        }
        if (response.message == null) {
            return true;
        }
        String message = response.message.toLowerCase(Locale.ROOT);
        return !(message.contains("auth") || message.contains("token")
                || message.contains("авториз") || message.contains("токен"));
    }

    private static VotErrorKind classifyFailureMessage(String message) {
        if (message == null) {
            return VotErrorKind.UNKNOWN;
        }
        String lower = message.toLowerCase(Locale.ROOT);
        if (lower.contains("auth") || lower.contains("unauthorized") || lower.contains("token")) {
            return VotErrorKind.AUTH;
        }
        if (lower.contains("live") || lower.contains("unsupported") || lower.contains("недоступ")
                || lower.contains("cannot translate")) {
            return VotErrorKind.UNSUPPORTED;
        }
        if (lower.contains("limit") || lower.contains("many requests") || lower.contains("квот")) {
            return VotErrorKind.RATE_LIMITED;
        }
        return VotErrorKind.UNKNOWN;
    }

    private static VotErrorKind classifyIo(IOException e) {
        if (e instanceof VotHttp.HttpFailure) {
            return classifyHttpStatus(((VotHttp.HttpFailure) e).statusCode);
        }
        String message = e.getMessage();
        if (message != null && message.toLowerCase(Locale.ROOT).contains("timeout")) {
            return VotErrorKind.TIMEOUT;
        }
        return VotErrorKind.NETWORK;
    }

    private static VotErrorKind classifyHttpStatus(int statusCode) {
        if (statusCode == 401 || statusCode == 403) {
            return VotErrorKind.AUTH;
        }
        if (statusCode == 429) {
            return VotErrorKind.RATE_LIMITED;
        }
        if (statusCode >= 500 && statusCode <= 599) {
            return VotErrorKind.SERVER;
        }
        if (statusCode == 408 || statusCode == 504) {
            return VotErrorKind.TIMEOUT;
        }
        if (statusCode == 404) {
            return VotErrorKind.UNSUPPORTED;
        }
        return VotErrorKind.PROTOCOL;
    }

    /** Minimal status extraction from {"status":N} without depending on Android's org.json. */
    private static int parseJsonStatus(String json) {
        if (json == null) {
            return -1;
        }
        Matcher matcher = Pattern.compile("\"status\"\\s*:\\s*(-?\\d+)").matcher(json);
        if (!matcher.find()) {
            return -1;
        }
        try {
            return Integer.parseInt(matcher.group(1));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    @Nullable
    private static String videoIdOf(String youtubeUrl) {
        if (youtubeUrl == null) {
            return null;
        }
        int query = youtubeUrl.indexOf('?');
        if (query < 0) {
            return null;
        }
        String[] parts = youtubeUrl.substring(query + 1).split("&");
        for (String part : parts) {
            if (part.startsWith("v=")) {
                return part.substring(2);
            }
        }
        return null;
    }
}
