package com.liskovsoft.sharedutils.storage;

import androidx.annotation.Keep;
import androidx.annotation.Nullable;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.annotations.Expose;
import com.google.gson.annotations.SerializedName;
import com.liskovsoft.sharedutils.mylogger.Log;

import java.io.File;
import java.lang.reflect.Type;

/**
 * JSON envelope for sensitive files (accounts/tokens):
 * <pre>{ "schema": 1, "is_encrypted": false, "data": { "section": { ... } } }</pre>
 *
 * <p>Encryption is not implemented yet: {@code is_encrypted} is always {@code false} and the data
 * is stored in plain text. When encryption is added, {@code data} becomes an encrypted string and
 * the reader decrypts it before parsing.
 *
 * <p>{@code data} is split into named sections so that several independent stores (accounts list,
 * oauth2 tokens, access token cache, UI passwords) can share the single secure file without
 * overwriting each other's keys: every write reads the current file, replaces only its own
 * section and writes the whole envelope atomically.
 *
 * <p>Every successful write is mirrored into {@code <name>.bak}. If the main file becomes
 * unreadable, reads and subsequent writes fall back to the last good backup. If both copies are
 * unreadable, they are preserved as {@code *.corrupt} and the store starts with a fresh envelope so
 * the app remains usable (the user simply signs in again).
 */
public final class SecureJson {
    private static final String TAG = SecureJson.class.getSimpleName();
    private static final int SCHEMA = 1;
    private static final String BACKUP_SUFFIX = ".bak";
    private static final String CORRUPT_SUFFIX = ".corrupt";

    @Keep
    static final class Envelope {
        @Expose
        @SerializedName("schema")
        int schema = SCHEMA;
        @Expose
        @SerializedName("is_encrypted")
        boolean isEncrypted;
        @Expose
        @SerializedName("data")
        JsonElement data;
    }

    private SecureJson() {
        // NOP
    }

    /**
     * Replaces one named section of the secure file. Other sections are kept as-is.
     */
    public static synchronized boolean writeSection(File file, String section, Object value) {
        if (file == null || section == null) {
            return false;
        }

        File backup = backupFile(file);
        String mainRaw = JsonStore.read(file);
        String backupRaw = JsonStore.read(backup);

        Envelope envelope = null;
        boolean mainCorrupt = false;
        if (mainRaw != null) {
            try {
                envelope = JsonUtils.fromJson(mainRaw, Envelope.class);
                if (envelope == null) {
                    mainCorrupt = true;
                }
            } catch (Exception | LinkageError e) {
                mainCorrupt = true;
                Log.w(TAG, "writeSection: main file is unreadable, trying backup: %s", e.getMessage());
            }
            if (mainCorrupt) {
                preserveCorrupt(file, mainRaw);
            }
        }

        if (envelope == null && backupRaw != null) {
            boolean backupCorrupt = false;
            try {
                envelope = JsonUtils.fromJson(backupRaw, Envelope.class);
                if (envelope == null) {
                    backupCorrupt = true;
                }
            } catch (Exception | LinkageError e) {
                backupCorrupt = true;
                Log.w(TAG, "writeSection: backup file is unreadable: %s", e.getMessage());
            }
            if (backupCorrupt) {
                preserveCorrupt(backup, backupRaw);
            }
        }

        if (envelope == null) {
            envelope = new Envelope();
        }
        if (envelope.isEncrypted) {
            throw new IllegalStateException("Encrypted secure JSON is not supported yet");
        }

        JsonObject data;
        if (envelope.data != null && envelope.data.isJsonObject()) {
            data = envelope.data.getAsJsonObject();
        } else {
            data = new JsonObject();
        }
        data.add(section, JsonParser.parseString(JsonUtils.toJson(value)));
        envelope.schema = SCHEMA;
        envelope.isEncrypted = false;
        envelope.data = data;

        String json = JsonUtils.toJson(envelope);
        boolean written = JsonStore.write(file, json);
        if (!written) {
            Log.w(TAG, "writeSection: cannot write %s", file.getName());
            return false;
        }

        if (!JsonStore.write(backup, json)) {
            Log.w(TAG, "writeSection: cannot update backup %s", backup.getName());
        }
        return true;
    }

    /**
     * Reads a section into a new object of the given type. Returns null when the file or section
     * is missing/empty. Parse errors and an encrypted envelope are thrown.
     */
    @Nullable
    public static synchronized <T> T readSection(File file, String section, Class<T> clazz) {
        JsonElement sectionElement = readSectionElement(file, section);
        if (sectionElement == null) {
            return null;
        }
        return JsonUtils.fromJson(sectionElement.toString(), clazz);
    }

    @Nullable
    public static synchronized <T> T readSection(File file, String section, Type type) {
        JsonElement sectionElement = readSectionElement(file, section);
        if (sectionElement == null) {
            return null;
        }
        return JsonUtils.fromJson(sectionElement.toString(), type);
    }

    /**
     * Reads a section into an existing instance, keeping fields absent from the file untouched.
     * Returns the existing instance, or null when the file or section is missing.
     */
    @Nullable
    public static synchronized <T> T readSectionInto(File file, String section, T existing) {
        JsonElement sectionElement = readSectionElement(file, section);
        if (sectionElement == null) {
            return null;
        }
        return JsonUtils.fromJsonInto(sectionElement.toString(), existing);
    }

    @Nullable
    private static JsonElement readSectionElement(File file, String section) {
        Envelope envelope = readBestEnvelope(file);
        if (envelope == null) {
            return null;
        }
        if (envelope.isEncrypted) {
            throw new IllegalStateException("Encrypted secure JSON is not supported yet");
        }
        if (envelope.data == null || !envelope.data.isJsonObject()) {
            return null;
        }
        JsonElement sectionElement = envelope.data.getAsJsonObject().get(section);
        if (sectionElement == null || sectionElement.isJsonNull()) {
            return null;
        }
        return sectionElement;
    }

    @Nullable
    private static Envelope readBestEnvelope(File file) {
        String mainRaw = JsonStore.read(file);
        if (mainRaw != null) {
            try {
                Envelope envelope = JsonUtils.fromJson(mainRaw, Envelope.class);
                if (envelope != null) {
                    return envelope;
                }
            } catch (Exception | LinkageError e) {
                Log.w(TAG, "readBestEnvelope: main file is unreadable, trying backup: %s", e.getMessage());
            }
        }

        String backupRaw = JsonStore.read(backupFile(file));
        if (backupRaw != null) {
            try {
                Envelope envelope = JsonUtils.fromJson(backupRaw, Envelope.class);
                if (envelope != null) {
                    return envelope;
                }
            } catch (Exception | LinkageError e) {
                Log.w(TAG, "readBestEnvelope: backup file is unreadable: %s", e.getMessage());
            }
        }
        return null;
    }

    private static File backupFile(File file) {
        File parent = file.getParentFile();
        return new File(parent, file.getName() + BACKUP_SUFFIX);
    }

    private static void preserveCorrupt(File source, String raw) {
        if (source == null || raw == null) {
            return;
        }
        File parent = source.getParentFile();
        File corrupt = new File(parent, source.getName() + CORRUPT_SUFFIX);
        if (!JsonStore.write(corrupt, raw)) {
            Log.w(TAG, "preserveCorrupt: cannot preserve %s", source.getName());
        }
    }
}
