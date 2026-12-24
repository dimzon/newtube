package com.liskovsoft.smartyoutubetv2.common.vot;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class VotProtobufTest {
    @Test
    public void actualAudioUsesPartialAudioInfoFieldAndOpaqueBytes() {
        byte[] audio = {0, 1, (byte) 255, 42};
        Map<Integer, Object> request = VotTestWire.fields(
                VotProtobuf.encodeAudioChunkRequest("url", "translation", "file", audio, 0, 0));
        assertFalse(request.containsKey(6));
        assertEquals("translation", VotTestWire.stringField(request, 1));
        Map<Integer, Object> partial = VotTestWire.nestedField(request, 4);
        assertEquals(1, VotTestWire.intField(partial, 4));
        assertFalse(partial.containsKey(2));
        Map<Integer, Object> buffer = VotTestWire.nestedField(partial, 1);
        assertFalse(buffer.containsKey(1));
        assertArrayEquals(audio, (byte[]) buffer.get(2));
    }

    @Test
    public void finalChunkIncludesLastIndexAndTotal() {
        Map<Integer, Object> partial = VotTestWire.nestedField(
                VotTestWire.fields(VotProtobuf.encodeAudioChunkRequest("url", "id", "file", new byte[]{1}, 2, 3)), 4);
        assertEquals(3, VotTestWire.intField(partial, 2));
        assertEquals(2, VotTestWire.intField(VotTestWire.nestedField(partial, 1), 1));
        assertEquals(1, VotProtobuf.decodeAudioUploadStatus(new byte[]{8, 1}));
        assertEquals(2, VotProtobuf.decodeAudioUploadStatus(new byte[]{8, 2}));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsInvalidTerminalTotal() {
        VotProtobuf.encodeAudioChunkRequest("url", "id", "file", new byte[]{1}, 2, 2);
    }

    @Test
    public void preservesCyrillicErrorForStandardVoiceFallback() {
        VotWireWriter w = new VotWireWriter();
        w.writeString(9, "Доступна обычная озвучка");
        assertEquals("Доступна обычная озвучка", VotProtobuf.decodeTranslationResponse(w.toByteArray()).message);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsTruncatedApiResponse() {
        VotProtobuf.decodeTranslationResponse(new byte[]{10, 5, 65});
    }

    @Test
    public void translationRequestCarriesDocumentedFields() {
        byte[] body = VotProtobuf.encodeTranslationRequest(
                "https://www.youtube.com/watch?v=abc", 42.5, "en", "ru", true, true, "Title");
        Map<Integer, Object> fields = VotTestWire.fields(body);
        assertEquals("https://www.youtube.com/watch?v=abc",
                new String((byte[]) fields.get(3), StandardCharsets.UTF_8));
        assertEquals(1, VotTestWire.intField(fields, 5));
        assertEquals("en", VotTestWire.stringField(fields, 8));
        assertEquals("ru", VotTestWire.stringField(fields, 14));
        assertEquals(1, VotTestWire.intField(fields, 18));
        assertEquals("Title", VotTestWire.stringField(fields, 19));
        assertEquals(1, VotTestWire.intField(fields, 7));
        assertEquals(1, VotTestWire.intField(fields, 15));
        assertEquals(2, VotTestWire.intField(fields, 16));
    }

    @Test
    public void decodesTranslationAndSessionResponses() {
        VotWireWriter translation = new VotWireWriter();
        translation.writeString(1, "https://cdn.example/a.mp3");
        translation.writeInt32(4, VotTranslationResponse.STATUS_FINISHED);
        translation.writeInt32(5, 9);
        translation.writeString(7, "tid");
        translation.writeString(9, "msg");
        translation.writeBool(10, true);
        VotTranslationResponse response = VotProtobuf.decodeTranslationResponse(translation.toByteArray());
        assertEquals("https://cdn.example/a.mp3", response.url);
        assertEquals(VotTranslationResponse.STATUS_FINISHED, response.status);
        assertEquals(9, response.remainingTimeSec);
        assertEquals("tid", response.translationId);
        assertEquals("msg", response.message);
        assertTrue(response.isLivelyVoice);
        assertTrue(response.isReady());

        VotWireWriter session = new VotWireWriter();
        session.writeString(1, "secret");
        session.writeInt32(2, 120);
        VotSession decoded = VotProtobuf.decodeSessionResponse(session.toByteArray());
        assertEquals("secret", decoded.secretKey);
        assertEquals(120, decoded.expiresSec);
    }

    @Test
    public void sourceLanguageSupportMatchesVotJs() {
        assertTrue(VotConfig.isSupportedSourceLang("en"));
        assertTrue(VotConfig.isSupportedSourceLang("en-US"));
        assertTrue(VotConfig.isSupportedSourceLang("ja"));
        assertFalse(VotConfig.isSupportedSourceLang("ru"));
        assertFalse(VotConfig.isSupportedSourceLang("uk"));
        assertTrue(VotConfig.isSupportedSourceLang(null));
        assertTrue(VotConfig.isRussianLang("ru-RU"));
        assertFalse(VotConfig.isRussianLang("en"));
    }
}
