package com.liskovsoft.sharedutils.storage;

import static org.junit.Assert.assertEquals;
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
public class SecureJsonTest {
    private static class Secret {
        @Expose
        @SerializedName("token")
        String token;
    }

    private File mFile;

    @Before
    public void setUp() {
        Context context = RuntimeEnvironment.getApplication();
        mFile = StoragePaths.secureFile(context, "secure-json-test.json");
        cleanFiles();
        //noinspection ResultOfMethodCallIgnored
        mFile.getParentFile().mkdirs();
    }

    @After
    public void tearDown() {
        cleanFiles();
    }

    private void cleanFiles() {
        //noinspection ResultOfMethodCallIgnored
        mFile.delete();
        //noinspection ResultOfMethodCallIgnored
        new File(mFile.getParentFile(), mFile.getName() + ".bak").delete();
        //noinspection ResultOfMethodCallIgnored
        new File(mFile.getParentFile(), mFile.getName() + ".corrupt").delete();
        //noinspection ResultOfMethodCallIgnored
        new File(mFile.getParentFile(), mFile.getName() + ".bak.corrupt").delete();
    }

    @Test
    public void writesPlaintextWithEncryptedFalseEnvelope() {
        Secret secret = new Secret();
        secret.token = "plain-token";

        assertTrue(SecureJson.writeSection(mFile, "auth", secret));

        String raw = JsonStore.read(mFile);
        assertTrue(raw.contains("\"schema\":1"));
        assertTrue(raw.contains("\"is_encrypted\":false"));
        assertTrue(raw.contains("\"token\":\"plain-token\""));

        Secret restored = SecureJson.readSection(mFile, "auth", Secret.class);
        assertEquals("plain-token", restored.token);
    }

    @Test
    public void missingFileReturnsNull() {
        File missing = new File(mFile.getParentFile(), "missing-secure.json");
        assertNull(SecureJson.readSection(missing, "auth", Secret.class));
        assertNull(SecureJson.readSectionInto(missing, "auth", new Secret()));
    }

    @Test(expected = IllegalStateException.class)
    public void encryptedEnvelopeIsRejectedForNow() {
        JsonStore.write(mFile, "{\"schema\":1,\"is_encrypted\":true,\"data\":\"ciphertext\"}");

        SecureJson.readSection(mFile, "auth", Secret.class);
    }

    @Test
    public void readIntoKeepsExistingFieldsAbsentFromJson() {
        Secret existing = new Secret();
        existing.token = "old";
        JsonStore.write(mFile, "{\"schema\":1,\"is_encrypted\":false,\"data\":{\"auth\":{}}}");

        Secret restored = SecureJson.readSectionInto(mFile, "auth", existing);

        assertEquals("old", restored.token);
    }

    @Test
    public void sectionsDoNotOverwriteEachOther() {
        Secret first = new Secret();
        first.token = "one";
        Secret second = new Secret();
        second.token = "two";

        assertTrue(SecureJson.writeSection(mFile, "first", first));
        assertTrue(SecureJson.writeSection(mFile, "second", second));

        assertEquals("one", SecureJson.readSection(mFile, "first", Secret.class).token);
        assertEquals("two", SecureJson.readSection(mFile, "second", Secret.class).token);
        assertNull(SecureJson.readSection(mFile, "third", Secret.class));
    }

    @Test
    public void writingSectionOverCorruptFileStartsFresh() {
        JsonStore.write(mFile, "{not json");
        Secret secret = new Secret();
        secret.token = "fresh";

        assertTrue(SecureJson.writeSection(mFile, "auth", secret));

        assertEquals("fresh", SecureJson.readSection(mFile, "auth", Secret.class).token);
        File corrupt = new File(mFile.getParentFile(), mFile.getName() + ".corrupt");
        assertTrue(corrupt.isFile());
        assertEquals("{not json", JsonStore.read(corrupt));
    }

    @Test
    public void corruptMainFallsBackToBackupAndRepairsOnWrite() {
        Secret first = new Secret();
        first.token = "one";
        Secret second = new Secret();
        second.token = "two";
        assertTrue(SecureJson.writeSection(mFile, "first", first));
        assertTrue(SecureJson.writeSection(mFile, "second", second));

        JsonStore.write(mFile, "{broken main");

        // Reads still come from the last good backup.
        assertEquals("one", SecureJson.readSection(mFile, "first", Secret.class).token);
        assertEquals("two", SecureJson.readSection(mFile, "second", Secret.class).token);

        // Next write repairs the main file and keeps both sections.
        Secret third = new Secret();
        third.token = "three";
        assertTrue(SecureJson.writeSection(mFile, "third", third));
        assertEquals("one", SecureJson.readSection(mFile, "first", Secret.class).token);
        assertEquals("two", SecureJson.readSection(mFile, "second", Secret.class).token);
        assertEquals("three", SecureJson.readSection(mFile, "third", Secret.class).token);
    }

    @Test
    public void missingMainStillReadsBackup() {
        Secret secret = new Secret();
        secret.token = "kept";
        assertTrue(SecureJson.writeSection(mFile, "auth", secret));
        //noinspection ResultOfMethodCallIgnored
        mFile.delete();

        assertEquals("kept", SecureJson.readSection(mFile, "auth", Secret.class).token);
    }

    @Test
    public void bothCorruptStartsFreshAndPreservesCorruptCopies() {
        JsonStore.write(mFile, "{broken main");
        File backup = new File(mFile.getParentFile(), mFile.getName() + ".bak");
        JsonStore.write(backup, "{broken backup");

        assertNull(SecureJson.readSection(mFile, "auth", Secret.class));

        Secret secret = new Secret();
        secret.token = "fresh";
        assertTrue(SecureJson.writeSection(mFile, "auth", secret));
        assertEquals("fresh", SecureJson.readSection(mFile, "auth", Secret.class).token);
        assertTrue(new File(mFile.getParentFile(), mFile.getName() + ".corrupt").isFile());
        assertTrue(new File(mFile.getParentFile(), mFile.getName() + ".bak.corrupt").isFile());
    }
}
