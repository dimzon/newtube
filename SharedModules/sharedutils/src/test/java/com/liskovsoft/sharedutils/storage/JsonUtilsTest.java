package com.liskovsoft.sharedutils.storage;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import com.google.gson.annotations.Expose;
import com.google.gson.annotations.SerializedName;

import org.junit.Test;

public class JsonUtilsTest {
    private static class Model {
        @Expose
        @SerializedName("a")
        String a;
        @Expose
        @SerializedName("seq")
        CharSequence seq;
        @Expose
        @SerializedName("counter")
        int counter = 1;
        String hidden = "keep";
    }

    @Test
    public void toJsonWritesOnlyExposeFields() {
        Model model = new Model();
        model.a = "alpha";
        model.seq = "sequence";
        model.hidden = "secret";

        String json = JsonUtils.toJson(model);

        assertTrue(json.contains("\"a\":\"alpha\""));
        assertTrue(json.contains("\"seq\":\"sequence\""));
        assertFalse(json.contains("hidden"));
        assertFalse(json.contains("secret"));
    }

    @Test
    public void fromJsonIntoFillsExistingInstance() {
        Model existing = new Model();
        existing.a = "old";
        existing.hidden = "keep";
        existing.counter = 7;

        Model result = JsonUtils.fromJsonInto("{\"a\":\"new\",\"seq\":\"text\"}", existing);

        assertSame(existing, result);
        assertEquals("new", existing.a);
        assertEquals("text", existing.seq.toString());
        assertEquals("keep", existing.hidden);
        assertEquals("absent field keeps current default", 7, existing.counter);
    }

    @Test
    public void charSequenceRoundTripsAsPlainString() {
        Model model = new Model();
        model.seq = new StringBuilder("hello");

        String json = JsonUtils.toJson(model);
        Model restored = JsonUtils.fromJson(json, Model.class);

        assertTrue(json.contains("\"seq\":\"hello\""));
        assertEquals("hello", restored.seq.toString());
    }

    @Test
    public void nullCharSequenceRoundTrips() {
        Model model = new Model();
        model.seq = null;

        Model restored = JsonUtils.fromJson(JsonUtils.toJson(model), Model.class);

        assertNull(restored.seq);
    }
}
