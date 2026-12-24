package com.liskovsoft.smartyoutubetv2.common.vot;

import org.junit.Test;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import io.reactivex.rxjava3.observers.TestObserver;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;


public class VotClientTest {
    private static final String URL = "https://www.youtube.com/watch?v=dQw4w9WgXcQ";
    private static final byte[] SESSION = VotTestWire.sessionResponse("secret-key", 3600);

    private static VotClient.Request request(boolean lively, String token, VotClient.AudioSource audioSource) {
        return new VotClient.Request(URL, 120, "Test video", "en", "ru", lively, token, audioSource);
    }

    @Test
    public void happyPathPollsUntilReady() throws Exception {
        AtomicInteger translateCalls = new AtomicInteger();
        try (VotTestServer server = new VotTestServer(request -> {
            if (request.path.equals("/session/create")) {
                return VotTestServer.Response.ok(SESSION);
            }
            if (request.path.equals("/video-translation/translate")) {
                int call = translateCalls.incrementAndGet();
                return call == 1
                        ? VotTestServer.Response.ok(VotTestWire.translationResponse(null,
                        VotTranslationResponse.STATUS_WAITING, 7, null, null, false))
                        : VotTestServer.Response.ok(VotTestWire.translationResponse(
                        "https://cdn.example/audio.mp3", VotTranslationResponse.STATUS_FINISHED, 0,
                        null, null, true));
            }
            return VotTestServer.Response.status(404, new byte[0]);
        })) {
            VotClient.Request request = request(false, null, null);
            List<VotProgress> events = server.client().observeTranslation(request)
                    .test().await().assertComplete().assertNoErrors().values();

            assertEquals(2, events.size());
            assertEquals(VotProgress.TYPE_WAITING, events.get(0).type);
            assertEquals(7, events.get(0).remainingTimeSec);
            assertEquals(VotProgress.TYPE_READY, events.get(1).type);
            assertEquals("https://cdn.example/audio.mp3", events.get(1).audioUrl);
            assertTrue(events.get(1).livelyVoice);

            // One session request + two translate polls.
            assertEquals(1, server.requests("POST", "/session/create").size());
            List<VotTestServer.Request> translates = server.requests("POST", "/video-translation/translate");
            assertEquals(2, translates.size());
            VotTestServer.Request first = translates.get(0);
            assertEquals("secret-key", first.headers.get("Sec-Vtrans-Sk"));
            assertTrue(first.headers.get("Vtrans-Signature").matches("[0-9a-f]{64}"));
            String secToken = first.headers.get("Sec-Vtrans-Token");
            assertTrue(secToken, secToken.matches("[0-9a-f]{64}:.*"));
            assertTrue(secToken.endsWith(":/video-translation/translate:" + VotConfig.COMPONENT_VERSION));
            assertFalse(first.headers.containsKey("Authorization"));

            Map<Integer, Object> body = VotTestWire.fields(first.body);
            assertEquals(URL, VotTestWire.stringField(body, 3));
            assertEquals("en", VotTestWire.stringField(body, 8));
            assertEquals("ru", VotTestWire.stringField(body, 14));
            assertEquals("Test video", VotTestWire.stringField(body, 19));
            assertEquals(0, VotTestWire.intField(body, 18)); // not lively
            assertEquals(1, VotTestWire.intField(body, 5)); // firstRequest = true
        }
    }

    @Test
    public void livelyRequestCarriesOAuthHeaderAndFlag() throws Exception {
        try (VotTestServer server = new VotTestServer(request -> {
            if (request.path.equals("/session/create")) {
                return VotTestServer.Response.ok(SESSION);
            }
            return VotTestServer.Response.ok(VotTestWire.translationResponse(
                    "https://cdn.example/live.mp3", VotTranslationResponse.STATUS_FINISHED, 0, null, null, true));
        })) {
            List<VotProgress> events = server.client().observeTranslation(request(true, "oauth-token-value", null))
                    .test().await().assertComplete().values();
            assertEquals(1, events.size());
            assertEquals(VotProgress.TYPE_READY, events.get(0).type);

            VotTestServer.Request translate = server.requests("POST", "/video-translation/translate").get(0);
            assertEquals("OAuth oauth-token-value", translate.headers.get("Authorization"));
            Map<Integer, Object> body = VotTestWire.fields(translate.body);
            assertEquals(1, VotTestWire.intField(body, 18));
        }
    }

    @Test
    public void livelyUnavailableFallsBackToStandardVoice() throws Exception {
        AtomicInteger translateCalls = new AtomicInteger();
        try (VotTestServer server = new VotTestServer(request -> {
            if (request.path.equals("/session/create")) {
                return VotTestServer.Response.ok(SESSION);
            }
            int call = translateCalls.incrementAndGet();
            if (call == 1) {
                return VotTestServer.Response.ok(VotTestWire.translationResponse(
                        null, VotTranslationResponse.STATUS_FAILED, 0, null, "Доступна обычная озвучка", false));
            }
            return VotTestServer.Response.ok(VotTestWire.translationResponse(
                    "https://cdn.example/standard.mp3", VotTranslationResponse.STATUS_FINISHED, 0, null, null, false));
        })) {
            List<VotProgress> events = server.client().observeTranslation(request(true, "token", null))
                    .test().await().assertComplete().assertNoErrors().values();
            assertEquals(1, events.size());
            assertEquals(VotProgress.TYPE_READY, events.get(0).type);

            List<VotTestServer.Request> translates = server.requests("POST", "/video-translation/translate");
            assertEquals(2, translates.size());
            assertEquals(1, VotTestWire.intField(VotTestWire.fields(translates.get(0).body), 18));
            assertEquals(0, VotTestWire.intField(VotTestWire.fields(translates.get(1).body), 18));
            assertFalse(translates.get(1).headers.containsKey("Authorization"));
        }
    }

    @Test
    public void genericLivelyFailureFallsBackToStandardVoice() throws Exception {
        AtomicInteger translateCalls = new AtomicInteger();
        try (VotTestServer server = new VotTestServer(request -> {
            if (request.path.equals("/session/create")) {
                return VotTestServer.Response.ok(SESSION);
            }
            int call = translateCalls.incrementAndGet();
            if (call == 1) {
                return VotTestServer.Response.ok(VotTestWire.translationResponse(
                        null, VotTranslationResponse.STATUS_FAILED, 0, null,
                        "Возникла ошибка при переводе, попробуйте позже", false));
            }
            return VotTestServer.Response.ok(VotTestWire.translationResponse(
                    "https://cdn.example/standard.mp3", VotTranslationResponse.STATUS_FINISHED,
                    0, null, null, false));
        })) {
            List<VotProgress> events = server.client().observeTranslation(request(true, "token", null))
                    .test().await().assertComplete().assertNoErrors().values();
            assertEquals(1, events.size());
            assertEquals(VotProgress.TYPE_READY, events.get(0).type);
            assertEquals(2, server.requests("POST", "/video-translation/translate").size());
        }
    }

    @Test
    public void livelyAuthFailureIsTerminal() throws Exception {
        try (VotTestServer server = new VotTestServer(request -> {
            if (request.path.equals("/session/create")) {
                return VotTestServer.Response.ok(SESSION);
            }
            return VotTestServer.Response.ok(VotTestWire.translationResponse(
                    null, VotTranslationResponse.STATUS_FAILED, 0, null,
                    "OAuth token rejected", false));
        })) {
            List<VotProgress> events = server.client().observeTranslation(request(true, "token", null))
                    .test().await().assertComplete().assertNoErrors().values();
            assertEquals(1, events.size());
            assertEquals(VotProgress.TYPE_FAILED, events.get(0).type);
            assertEquals(VotErrorKind.AUTH, events.get(0).errorKind);
            assertEquals(1, server.requests("POST", "/video-translation/translate").size());
        }
    }

    @Test
    public void audioRequestedUsesServerFallbackAndContinuesPolling() throws Exception {
        AtomicInteger translateCalls = new AtomicInteger();
        try (VotTestServer server = new VotTestServer(request -> {
            switch (request.path) {
                case "/session/create":
                    return VotTestServer.Response.ok(SESSION);
                case "/video-translation/translate": {
                    int call = translateCalls.incrementAndGet();
                    if (call == 1) {
                        return VotTestServer.Response.ok(VotTestWire.translationResponse(
                                null, VotTranslationResponse.STATUS_AUDIO_REQUESTED, 0, "tid-1", null, false));
                    }
                    return VotTestServer.Response.ok(VotTestWire.translationResponse(
                            "https://cdn.example/server.mp3", VotTranslationResponse.STATUS_FINISHED, 0,
                            null, null, false));
                }
                case "/video-translation/fail-audio-js":
                    return VotTestServer.Response.ok("{\"status\":1}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
                case "/video-translation/audio":
                    return VotTestServer.Response.ok(VotTestWire.uploadStatus(1));
                default:
                    return VotTestServer.Response.status(404, new byte[0]);
            }
        })) {
            List<VotProgress> events = server.client().observeTranslation(request(false, null, null))
                    .test().await().assertComplete().assertNoErrors().values();
            assertEquals(2, events.size());
            assertEquals(VotProgress.TYPE_WAITING, events.get(0).type);
            assertEquals(VotTranslationResponse.STATUS_AUDIO_REQUESTED, events.get(0).status);
            assertEquals(VotProgress.TYPE_READY, events.get(1).type);
            assertEquals("https://cdn.example/server.mp3", events.get(1).audioUrl);

            List<VotTestServer.Request> fail = server.requests("PUT", "/video-translation/fail-audio-js");
            assertEquals(1, fail.size());
            assertTrue(new String(fail.get(0).body, java.nio.charset.StandardCharsets.UTF_8)
                    .contains("https://www.youtube.com/watch?v=dQw4w9WgXcQ"));
            List<VotTestServer.Request> uploads = server.requests("PUT", "/video-translation/audio");
            assertEquals(1, uploads.size());
            Map<Integer, Object> upload = VotTestWire.fields(uploads.get(0).body);
            assertEquals("tid-1", VotTestWire.stringField(upload, 1));
            Map<Integer, Object> audioInfo = VotTestWire.nestedField(upload, 6);
            assertTrue(VotTestWire.stringField(audioInfo, 1).startsWith("fallback-empty-audio:video-translation:"));
        }
    }

    @Test
    public void audioRequestedUploadsProvidedAudioInChunks() throws Exception {
        byte[] audio = new byte[VotAudioChunks.CHUNK_SIZE + 17];
        Arrays.fill(audio, (byte) 7);
        List<Integer> uploadedTotals = new ArrayList<>();
        AtomicInteger translateCalls = new AtomicInteger();
        try (VotTestServer server = new VotTestServer(request -> {
            switch (request.path) {
                case "/session/create":
                    return VotTestServer.Response.ok(SESSION);
                case "/video-translation/translate": {
                    int call = translateCalls.incrementAndGet();
                    if (call == 1) {
                        return VotTestServer.Response.ok(VotTestWire.translationResponse(
                                null, VotTranslationResponse.STATUS_AUDIO_REQUESTED, 0, "tid-2", null, false));
                    }
                    return VotTestServer.Response.ok(VotTestWire.translationResponse(
                            "https://cdn.example/uploaded.mp3", VotTranslationResponse.STATUS_FINISHED, 0,
                            null, null, false));
                }
                case "/video-translation/audio": {
                    Map<Integer, Object> body = VotTestWire.fields(request.body);
                    Map<Integer, Object> chunks = VotTestWire.nestedField(body, 4);
                    uploadedTotals.add(VotTestWire.intField(chunks, 2));
                    return VotTestServer.Response.ok(VotTestWire.uploadStatus(1));
                }
                default:
                    return VotTestServer.Response.status(404, new byte[0]);
            }
        })) {
            VotClient.AudioSource source = () -> new java.io.ByteArrayInputStream(audio);
            List<VotProgress> events = server.client().observeTranslation(request(false, null, source))
                    .test().await().assertComplete().assertNoErrors().values();
            assertEquals(VotProgress.TYPE_READY, events.get(events.size() - 1).type);
            assertEquals(Arrays.asList(0, 2), uploadedTotals);
            assertEquals(0, server.requests("PUT", "/video-translation/fail-audio-js").size());

            List<VotTestServer.Request> uploads = server.requests("PUT", "/video-translation/audio");
            assertEquals(2, uploads.size());
            Map<Integer, Object> first = VotTestWire.fields(uploads.get(0).body);
            assertEquals("tid-2", VotTestWire.stringField(first, 1));
            Map<Integer, Object> chunks = VotTestWire.nestedField(first, 4);
            assertTrue(VotTestWire.stringField(chunks, 3).startsWith("random-web_sabr-"));
            Map<Integer, Object> buffer = VotTestWire.nestedField(chunks, 1);
            assertEquals(0, VotTestWire.intField(buffer, 1));
            assertEquals(VotAudioChunks.CHUNK_SIZE, ((byte[]) buffer.get(2)).length);
            Map<Integer, Object> secondBuffer = VotTestWire.nestedField(
                    VotTestWire.nestedField(VotTestWire.fields(uploads.get(1).body), 4), 1);
            assertEquals(1, VotTestWire.intField(secondBuffer, 1));
            assertEquals(17, ((byte[]) secondBuffer.get(2)).length);
        }
    }

    @Test
    public void failingAudioSourceFallsBackToServerFlow() throws Exception {
        AtomicInteger translateCalls = new AtomicInteger();
        try (VotTestServer server = new VotTestServer(request -> {
            switch (request.path) {
                case "/session/create":
                    return VotTestServer.Response.ok(SESSION);
                case "/video-translation/translate": {
                    int call = translateCalls.incrementAndGet();
                    if (call == 1) {
                        return VotTestServer.Response.ok(VotTestWire.translationResponse(
                                null, VotTranslationResponse.STATUS_AUDIO_REQUESTED, 0, "tid-3", null, false));
                    }
                    return VotTestServer.Response.ok(VotTestWire.translationResponse(
                            "https://cdn.example/fallback.mp3", VotTranslationResponse.STATUS_FINISHED, 0,
                            null, null, false));
                }
                case "/video-translation/fail-audio-js":
                    return VotTestServer.Response.ok("{\"status\":1}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
                case "/video-translation/audio":
                    return VotTestServer.Response.ok(VotTestWire.uploadStatus(1));
                default:
                    return VotTestServer.Response.status(404, new byte[0]);
            }
        })) {
            VotClient.AudioSource broken = () -> {
                throw new IOException("SABR download failed");
            };
            List<VotProgress> events = server.client().observeTranslation(request(false, null, broken))
                    .test().await().assertComplete().assertNoErrors().values();
            assertEquals(VotProgress.TYPE_READY, events.get(events.size() - 1).type);
            assertEquals(1, server.requests("PUT", "/video-translation/fail-audio-js").size());
            assertEquals(1, server.requests("PUT", "/video-translation/audio").size());
        }
    }

    @Test
    public void translateServerErrorsAreRetried() throws Exception {
        AtomicInteger translateCalls = new AtomicInteger();
        try (VotTestServer server = new VotTestServer(request -> {
            if (request.path.equals("/session/create")) {
                return VotTestServer.Response.ok(SESSION);
            }
            int call = translateCalls.incrementAndGet();
            if (call < 3) {
                return VotTestServer.Response.status(503, new byte[0]);
            }
            return VotTestServer.Response.ok(VotTestWire.translationResponse(
                    "https://cdn.example/retry.mp3", VotTranslationResponse.STATUS_FINISHED, 0, null, null, false));
        })) {
            VotClient client = new VotClient(() -> new VotHttp(server.url()), seconds -> { }, 0, 0, 16);
            List<VotProgress> events = client.observeTranslation(request(false, null, null))
                    .test().await().assertComplete().assertNoErrors().values();
            assertEquals(1, events.size());
            assertEquals(VotProgress.TYPE_READY, events.get(0).type);
            assertEquals(3, translateCalls.get());
        }
    }

    @Test
    public void rateLimitFailsWithTypedError() throws Exception {
        try (VotTestServer server = new VotTestServer(request -> {
            if (request.path.equals("/session/create")) {
                return VotTestServer.Response.ok(SESSION);
            }
            return VotTestServer.Response.status(429, new byte[0]);
        })) {
            List<VotProgress> events = server.client().observeTranslation(request(false, null, null))
                    .test().await().assertComplete().values();
            assertEquals(1, events.size());
            assertEquals(VotProgress.TYPE_FAILED, events.get(0).type);
            assertEquals(VotErrorKind.RATE_LIMITED, events.get(0).errorKind);
            assertEquals(1, server.requests("POST", "/video-translation/translate").size());
        }
    }

    @Test
    public void livelyWithoutTokenRequestsStandardVoice() throws Exception {
        try (VotTestServer server = new VotTestServer(request -> {
            if (request.path.equals("/session/create")) {
                return VotTestServer.Response.ok(SESSION);
            }
            return VotTestServer.Response.ok(VotTestWire.translationResponse(
                    "https://cdn.example/standard.mp3", VotTranslationResponse.STATUS_FINISHED, 0,
                    null, null, false));
        })) {
            List<VotProgress> events = server.client().observeTranslation(request(true, null, null))
                    .test().await().assertComplete().assertNoErrors().values();
            assertEquals(1, events.size());
            assertEquals(VotProgress.TYPE_READY, events.get(0).type);
            VotTestServer.Request translate = server.requests("POST", "/video-translation/translate").get(0);
            assertEquals(0, VotTestWire.intField(VotTestWire.fields(translate.body), 18));
            assertFalse(translate.headers.containsKey("Authorization"));
        }
    }

    @Test
    public void authoritativeSessionRequiredWithLivelyFlagFallsBackToStandard() throws Exception {
        AtomicInteger translateCalls = new AtomicInteger();
        try (VotTestServer server = new VotTestServer(request -> {
            if (request.path.equals("/session/create")) {
                return VotTestServer.Response.ok(SESSION);
            }
            int call = translateCalls.incrementAndGet();
            if (call == 1) {
                // status 7 + field 10 = 1: the API demands an authorized session for live voices.
                return VotTestServer.Response.ok(VotTestWire.translationResponse(
                        null, VotTranslationResponse.STATUS_SESSION_REQUIRED, 0, null, null, true));
            }
            return VotTestServer.Response.ok(VotTestWire.translationResponse(
                    "https://cdn.example/standard-after-session.mp3", VotTranslationResponse.STATUS_FINISHED,
                    0, null, null, false));
        })) {
            List<VotProgress> events = server.client().observeTranslation(request(true, "token", null))
                    .test().await().assertComplete().assertNoErrors().values();
            assertEquals(1, events.size());
            assertEquals(VotProgress.TYPE_READY, events.get(0).type);
            List<VotTestServer.Request> translates = server.requests("POST", "/video-translation/translate");
            assertEquals(2, translates.size());
            assertEquals(1, VotTestWire.intField(VotTestWire.fields(translates.get(0).body), 18));
            assertEquals(0, VotTestWire.intField(VotTestWire.fields(translates.get(1).body), 18));
        }
    }

    @Test
    public void sessionRequiredRetriesOnceThenFailsAuth() throws Exception {
        AtomicInteger sessionCalls = new AtomicInteger();
        try (VotTestServer server = new VotTestServer(request -> {
            if (request.path.equals("/session/create")) {
                sessionCalls.incrementAndGet();
                return VotTestServer.Response.ok(SESSION);
            }
            return VotTestServer.Response.ok(VotTestWire.translationResponse(
                    null, VotTranslationResponse.STATUS_SESSION_REQUIRED, 0, null, null, false));
        })) {
            List<VotProgress> events = server.client().observeTranslation(request(false, null, null))
                    .test().await().assertComplete().values();
            assertEquals(1, events.size());
            assertEquals(VotProgress.TYPE_FAILED, events.get(0).type);
            assertEquals(VotErrorKind.AUTH, events.get(0).errorKind);
            assertEquals(2, sessionCalls.get());
        }
    }

    @Test
    public void disposedSubscriptionStopsPolling() throws Exception {
        AtomicInteger translateCalls = new AtomicInteger();
        try (VotTestServer server = new VotTestServer(request -> {
            if (request.path.equals("/session/create")) {
                return VotTestServer.Response.ok(SESSION);
            }
            translateCalls.incrementAndGet();
            return VotTestServer.Response.ok(VotTestWire.translationResponse(
                    null, VotTranslationResponse.STATUS_WAITING, 0, null, null, false));
        })) {
            TestObserver<VotProgress> observer = new TestObserver<>();
            server.client().observeTranslation(request(false, null, null))
                    .take(1)
                    .subscribe(observer);
            observer.await();
            observer.assertComplete().assertNoErrors();
            assertEquals(1, observer.values().size());
            assertEquals(VotTranslationResponse.STATUS_WAITING, observer.values().get(0).status);
            assertTrue("unexpected extra polls: " + translateCalls.get(), translateCalls.get() <= 2);
        }
    }

    @Test
    public void protobufDecodesTypedFailureWithHttp400() throws Exception {
        byte[] failure = VotWireWriterHolder.message("Доступна обычная озвучка");
        try (VotTestServer server = new VotTestServer(request -> {
            if (request.path.equals("/session/create")) {
                return VotTestServer.Response.ok(SESSION);
            }
            return VotTestServer.Response.status(400, failure);
        })) {
            AtomicInteger translateCalls = new AtomicInteger();
            // lively=true + standard-voice message -> falls back, second 400 also typed; then next
            // reply is still typed failure -> loop keeps toggling? no: after switching mLively=false
            // the fallback branch is skipped, so status FAILED ends the run with a FAILED event.
            List<VotProgress> events = server.client().observeTranslation(request(true, "token", null))
                    .test().await().assertComplete().values();
            assertEquals(1, events.size());
            assertEquals(VotProgress.TYPE_FAILED, events.get(0).type);
            assertEquals("Доступна обычная озвучка", events.get(0).message);
            translateCalls.set(server.requests("POST", "/video-translation/translate").size());
            assertEquals(2, translateCalls.get());
        }
    }

    private static final class VotWireWriterHolder {
        static byte[] message(String message) {
            VotWireWriter writer = new VotWireWriter();
            writer.writeString(9, message);
            writer.writeInt32(4, VotTranslationResponse.STATUS_FAILED);
            return writer.toByteArray();
        }
    }
}
