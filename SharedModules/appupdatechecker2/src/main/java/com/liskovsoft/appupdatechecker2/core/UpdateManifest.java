package com.liskovsoft.appupdatechecker2.core;

import com.liskovsoft.appupdatechecker2.ReleaseNotes;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * NEWTUBE(update-flow): a published GitHub release parsed without touching Android APIs (so it can
 * be unit-tested). The app queries {@code GET /repos/dimzon/newtube/releases/latest}; the answer is
 * a GitHub release object with {@code tag_name}, {@code body}, {@code assets} and the usual draft /
 * prerelease flags.
 *
 * <p>The version code is derived from the tag exactly as the release workflow does it
 * ({@code major * 10000 + minor * 100 + patch}). NewTube ships one architecture-independent APK
 * per release ({@code NewTube_<version>.apk}); its size and browser download URL come from the
 * asset object. Release notes are the bullets under {@code ### What's new} in the release body,
 * with Markdown decoration stripped for the update sheet.</p>
 */
public final class UpdateManifest {
    private static final Pattern TAG = Pattern.compile("^v?(\\d+)\\.(\\d+)\\.(\\d+)$");
    private static final Pattern WHATS_NEW = Pattern.compile("^#{2,4}\\s+What['\u2019]s\\s+new\\s*$", Pattern.CASE_INSENSITIVE);
    private static final Pattern HEADING = Pattern.compile("^#{1,6}\\s+.*$");
    private static final Pattern LINK = Pattern.compile("\\[([^\\]]*)\\]\\([^)]*\\)");
    /** One latest release, newest first. Never empty. */
    public final List<ReleaseNotes> releases;
    public final List<String> downloadUrls;
    /** Bytes of the file {@link #downloadUrls} point to, or -1 when the asset doesn't say. */
    public final long downloadSize;

    private UpdateManifest(List<ReleaseNotes> releases, List<String> downloadUrls, long downloadSize) {
        this.releases = Collections.unmodifiableList(releases);
        this.downloadUrls = Collections.unmodifiableList(downloadUrls);
        this.downloadSize = downloadSize > 0 ? downloadSize : -1;
    }

    /**
     * Parses a GitHub API release object ({@code GET /repos/{owner}/{repo}/releases/latest}).
     */
    public static UpdateManifest parse(JSONObject release) throws JSONException {
        if (release.optBoolean("draft") || release.optBoolean("prerelease")) {
            throw new JSONException("Latest release is a draft or a pre-release");
        }

        String tag = release.getString("tag_name").trim();
        Matcher tagMatcher = TAG.matcher(tag);
        if (!tagMatcher.matches()) {
            throw new JSONException("Unsupported release tag: " + tag);
        }

        String versionName = tag.startsWith("v") ? tag.substring(1) : tag;
        int versionCode = versionCode(tagMatcher);
        ReleaseNotes notes = new ReleaseNotes(versionName, versionCode, extractWhatsNew(release.optString("body", "")));
        List<ReleaseNotes> releases = Collections.singletonList(notes);

        JSONObject asset = findApkAsset(release.optJSONArray("assets"), versionName);
        if (asset == null) {
            throw new JSONException("Release " + tag + " has no NewTube_" + versionName + ".apk");
        }

        String url = asset.optString("browser_download_url", "").trim();
        if (url.isEmpty()) {
            throw new JSONException("Release " + tag + " APK has no browser_download_url");
        }

        return new UpdateManifest(releases, Collections.singletonList(url), asset.optLong("size", -1));
    }

    private static int versionCode(Matcher tagMatcher) throws JSONException {
        try {
            long major = Long.parseLong(tagMatcher.group(1));
            long minor = Long.parseLong(tagMatcher.group(2));
            long patch = Long.parseLong(tagMatcher.group(3));
            long code = major * 10_000 + minor * 100 + patch;

            if (minor > 99 || patch > 99 || code > Integer.MAX_VALUE) {
                throw new JSONException("Unsupported release version");
            }

            return (int) code;
        } catch (NumberFormatException e) {
            throw new JSONException("Unsupported release version");
        }
    }

    private static JSONObject findApkAsset(JSONArray assets, String versionName) {
        if (assets == null) {
            return null;
        }

        String apkName = "NewTube_" + versionName + ".apk";

        for (int i = 0; i < assets.length(); i++) {
            JSONObject asset = assets.optJSONObject(i);
            if (asset == null) {
                continue;
            }

            if (apkName.equals(asset.optString("name", ""))) {
                return asset;
            }
        }

        return null;
    }

    /**
     * The release's "What's new" bullets, or an empty list when the body has no such section.
     * Keeps the same section boundary as tools/discord_release.py: the next heading or an HTML
     * comment (the VirusTotal report appended by the workflow) ends it.
     */
    static List<String> extractWhatsNew(String body) {
        if (body == null || body.isEmpty()) {
            return Collections.emptyList();
        }

        String[] lines = body.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
        List<String> notes = new ArrayList<>();
        StringBuilder current = null;
        boolean inSection = false;

        for (String raw : lines) {
            String line = raw.trim();

            if (!inSection) {
                if (WHATS_NEW.matcher(line).matches()) {
                    inSection = true;
                }
                continue;
            }

            if (HEADING.matcher(line).matches() || line.startsWith("<!--")) {
                flushNote(notes, current);
                current = null;
                break;
            }

            if (line.startsWith("- ") || line.startsWith("* ")) {
                flushNote(notes, current);
                current = new StringBuilder(plain(line.substring(2)));
            } else if (current != null && !line.isEmpty()) {
                current.append(' ').append(plain(line));
            }
        }

        flushNote(notes, current);
        return notes;
    }

    private static void flushNote(List<String> notes, StringBuilder current) {
        if (current == null) {
            return;
        }

        String note = current.toString().replaceAll("\\s+", " ").trim();
        if (!note.isEmpty()) {
            notes.add(note);
        }
    }

    private static String plain(String text) {
        String plain = LINK.matcher(text).replaceAll("$1");
        return plain.replace("**", "").replace("__", "").replace("`", "").trim();
    }

    public ReleaseNotes latest() {
        return releases.get(0);
    }

    /** The versions newer than {@code versionCode}, newest first. */
    public List<ReleaseNotes> newerThan(int versionCode) {
        List<ReleaseNotes> result = new ArrayList<>();

        for (ReleaseNotes release : releases) {
            if (release.versionCode > versionCode) {
                result.add(release);
            }
        }

        return result;
    }

    /** The entry for {@code versionCode}, or null when the release is not that version. */
    public ReleaseNotes find(int versionCode) {
        for (ReleaseNotes release : releases) {
            if (release.versionCode == versionCode) {
                return release;
            }
        }

        return null;
    }
}
