package com.liskovsoft.sharedutils.storage;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.InstanceCreator;
import com.google.gson.TypeAdapter;
import com.google.gson.reflect.TypeToken;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.google.gson.stream.JsonWriter;

import java.io.IOException;
import java.lang.reflect.Type;
import java.util.List;

/**
 * Gson helpers for persisted state (same approach as SmartRuTube):
 * <ul>
 *     <li>only {@code @Expose} fields are persisted, runtime fields are skipped;</li>
 *     <li>{@link #fromJsonInto(String, Object)} fills an existing instance through an
 *     {@link InstanceCreator} so singletons/listeners/references survive the restore;</li>
 *     <li>{@link CharSequence} is written as a plain string and read back as a string.</li>
 * </ul>
 */
public final class JsonUtils {
    /**
     * Gson has no built-in adapter for the CharSequence interface, so fields declared as
     * CharSequence (e.g. Video.secondTitle) fail to deserialize. Persist them as plain strings.
     */
    private static final TypeAdapter<CharSequence> CHAR_SEQUENCE_ADAPTER = new TypeAdapter<CharSequence>() {
        @Override
        public void write(JsonWriter out, CharSequence value) throws IOException {
            if (value == null) {
                out.nullValue();
            } else {
                out.value(value.toString());
            }
        }

        @Override
        public CharSequence read(JsonReader in) throws IOException {
            return in.peek() == JsonToken.NULL ? null : in.nextString();
        }
    };

    private static final Gson GSON = builder().create();

    private JsonUtils() {
        // NOP
    }

    public static String toJson(Object value) {
        return GSON.toJson(value);
    }

    public static <T> T fromJson(String json, Class<T> clazz) {
        return GSON.fromJson(json, clazz);
    }

    public static <T> T fromJson(String json, Type type) {
        return GSON.fromJson(json, type);
    }

    public static <T> List<T> fromJsonList(String json, Class<T> clazz) {
        if (json == null) {
            return null;
        }
        Type type = TypeToken.getParameterized(List.class, clazz).getType();
        return GSON.fromJson(json, type);
    }

    /**
     * Deserializes {@code json} into the given existing instance and returns that same instance.
     * Only {@code @Expose} fields are overwritten; fields absent from the JSON keep their current
     * values (call {@code loadDefaults()} first to make them defaults).
     */
    public static <T> T fromJsonInto(String json, T existing) {
        Type type = existing.getClass();
        Gson gson = builder()
                .registerTypeAdapter(type, (InstanceCreator<T>) t -> existing)
                .create();
        return gson.fromJson(json, type);
    }

    public static GsonBuilder builder() {
        return new GsonBuilder()
                .excludeFieldsWithoutExposeAnnotation()
                .registerTypeAdapter(CharSequence.class, CHAR_SEQUENCE_ADAPTER);
    }
}
