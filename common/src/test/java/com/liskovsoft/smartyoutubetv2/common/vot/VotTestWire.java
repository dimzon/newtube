package com.liskovsoft.smartyoutubetv2.common.vot;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/** Wire-level helpers for the VOT tests (parse requests / build protobuf responses). */
final class VotTestWire {
    private VotTestWire() {
    }

    static Map<Integer, Object> fields(byte[] bytes) {
        Map<Integer, Object> result = new HashMap<>();
        int[] pos = {0};
        while (pos[0] < bytes.length) {
            int tag = varint(bytes, pos);
            int wire = tag & 7;
            int field = tag >>> 3;
            switch (wire) {
                case 0:
                    result.put(field, varint(bytes, pos));
                    break;
                case 1:
                    pos[0] += 8;
                    break;
                case 2: {
                    int length = varint(bytes, pos);
                    result.put(field, Arrays.copyOfRange(bytes, pos[0], pos[0] + length));
                    pos[0] += length;
                    break;
                }
                case 5:
                    pos[0] += 4;
                    break;
                default:
                    throw new AssertionError("unexpected wire type " + wire);
            }
        }
        return result;
    }

    static int intField(Map<Integer, Object> fields, int field) {
        Object value = fields.get(field);
        return value instanceof Integer ? (Integer) value : 0;
    }

    static String stringField(Map<Integer, Object> fields, int field) {
        Object value = fields.get(field);
        return value instanceof byte[] ? new String((byte[]) value, java.nio.charset.StandardCharsets.UTF_8) : null;
    }

    @SuppressWarnings("unchecked")
    static Map<Integer, Object> nestedField(Map<Integer, Object> fields, int field) {
        Object value = fields.get(field);
        return value instanceof byte[] ? fields((byte[]) value) : null;
    }

    private static int varint(byte[] bytes, int[] pos) {
        int result = 0;
        int shift = 0;
        int x;
        do {
            x = bytes[pos[0]++] & 0xFF;
            result |= (x & 0x7F) << shift;
            shift += 7;
        } while ((x & 0x80) != 0);
        return result;
    }

    static byte[] translationResponse(String url, int status, int remainingTimeSec, String translationId,
                                      String message, boolean lively) {
        VotWireWriter writer = new VotWireWriter();
        writer.writeString(1, url);
        writer.writeInt32(4, status);
        writer.writeInt32(5, remainingTimeSec);
        writer.writeString(7, translationId);
        writer.writeString(9, message);
        writer.writeBool(10, lively);
        return writer.toByteArray();
    }

    static byte[] sessionResponse(String secretKey, int expiresSec) {
        VotWireWriter writer = new VotWireWriter();
        writer.writeString(1, secretKey);
        writer.writeInt32(2, expiresSec);
        return writer.toByteArray();
    }

    static byte[] uploadStatus(int status) {
        VotWireWriter writer = new VotWireWriter();
        writer.writeInt32(1, status);
        return writer.toByteArray();
    }
}
