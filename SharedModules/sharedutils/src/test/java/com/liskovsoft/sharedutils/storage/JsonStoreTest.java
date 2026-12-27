package com.liskovsoft.sharedutils.storage;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import com.google.gson.annotations.Expose;
import com.google.gson.annotations.SerializedName;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.io.File;

@RunWith(RobolectricTestRunner.class)
public class JsonStoreTest {
    private static class Model {
        @Expose
        @SerializedName("title")
        String title;
        String runtime;
    }

    private File mDir;

    @Before
    public void setUp() {
        Context context = RuntimeEnvironment.getApplication();
        mDir = new File(context.getFilesDir(), "json-store-test-" + System.nanoTime());
    }

    @After
    public void tearDown() {
        deleteRecursively(mDir);
    }

    @Test
    public void writeAndReadIntoExactFile() {
        File file = new File(mDir, "settings/model.json");
        Model source = new Model();
        source.title = "Hello";
        source.runtime = "ignored";

        assertTrue(JsonStore.writeJson(file, source));

        assertTrue(file.exists());
        assertEquals("Hello", JsonStore.readInto(file, new Model()).title);
    }

    @Test
    public void readMissingFileReturnsNull() {
        assertNull(JsonStore.read(new File(mDir, "missing.json")));
        assertNull(JsonStore.readInto(new File(mDir, "missing.json"), new Model()));
    }

    @Test
    public void writeReplacesExistingContentAtomically() {
        File file = new File(mDir, "a.json");
        Model first = new Model();
        first.title = "first";
        Model second = new Model();
        second.title = "second";

        assertTrue(JsonStore.writeJson(file, first));
        assertTrue(JsonStore.writeJson(file, second));

        assertEquals("second", JsonStore.readInto(file, new Model()).title);
        assertFalse(new File(mDir, "a.json.tmp").exists());
    }

    @Test(expected = RuntimeException.class)
    public void readIntoThrowsOnBrokenJson() {
        File file = new File(mDir, "broken.json");
        assertTrue(JsonStore.write(file, "{not json"));

        JsonStore.readInto(file, new Model());
    }

    @Test
    public void writeCreatesParentDirectories() {
        File file = new File(mDir, "deep/nested/file.json");
        Model model = new Model();
        model.title = "nested";

        assertTrue(JsonStore.writeJson(file, model));
        assertTrue(file.exists());
    }

    private static void deleteRecursively(File file) {
        if (file == null || !file.exists()) {
            return;
        }

        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) {
                deleteRecursively(child);
            }
        }

        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }
}
