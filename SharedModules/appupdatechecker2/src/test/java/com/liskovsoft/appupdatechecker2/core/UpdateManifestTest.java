package com.liskovsoft.appupdatechecker2.core;

import com.liskovsoft.appupdatechecker2.ReleaseNotes;

import org.json.JSONException;
import org.json.JSONObject;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * NEWTUBE(update-api): parses the GitHub REST release object the app fetches from
 * {@code /repos/dimzon/newtube/releases/latest}: tag -> versionName/versionCode, the single
 * architecture-independent {@code NewTube_<version>.apk} asset, its size/URL and the
 * "What's new" bullets from the release body.
 */
public class UpdateManifestTest {
    private static final String RELEASE = "{"
            + "\"tag_name\": \"v1.17.2\","
            + "\"name\": \"NewTube 1.17.2\","
            + "\"draft\": false,"
            + "\"prerelease\": false,"
            + "\"body\": \"Unofficial YouTube client.\\n\\n### What's new\\n\\n"
            + "- **Faster feed** ([#1](https://example.org/1)): loads sooner.\\n"
            + "- **Fixed playback** with `code` formatting.\\n"
            + "\\n### Download\\n\\n"
            + "| Phone | File |\\n"
            + "\\n<!-- virustotal-report -->\\n"
            + "### VirusTotal scan\\n"
            + "- ignored after the report marker\\n\","
            + "\"assets\": ["
            + "  {\"name\": \"NewTube_1.17.2.apk\", \"size\": 15083234,"
            + "   \"browser_download_url\": \"https://github.com/dimzon/newtube/releases/download/v1.17.2/NewTube_1.17.2.apk\"},"
            + "  {\"name\": \"newtube.json\", \"size\": 2048,"
            + "   \"browser_download_url\": \"https://github.com/dimzon/newtube/releases/download/v1.17.2/newtube.json\"}"
            + "]}";

    private static UpdateManifest parse() throws JSONException {
        return UpdateManifest.parse(new JSONObject(RELEASE));
    }

    @Test
    public void tagBecomesVersionNameAndCode() throws JSONException {
        UpdateManifest manifest = parse();
        ReleaseNotes latest = manifest.latest();

        assertEquals("1.17.2", latest.versionName);
        assertEquals(11702, latest.versionCode);
        assertEquals(Collections.singletonList(latest), manifest.releases);
    }

    @Test
    public void whatsNewBulletsAreExtractedAndCleaned() throws JSONException {
        List<String> lines = parse().latest().lines;

        assertEquals(Arrays.asList(
                "Faster feed (#1): loads sooner.",
                "Fixed playback with code formatting."
        ), lines);
    }

    @Test
    public void singleApkAssetGivesUrlAndSize() throws JSONException {
        UpdateManifest manifest = parse();

        assertEquals(Collections.singletonList(
                "https://github.com/dimzon/newtube/releases/download/v1.17.2/NewTube_1.17.2.apk"),
                manifest.downloadUrls);
        assertEquals(15083234L, manifest.downloadSize);
    }

    @Test
    public void newerThanAndFindCompareVersionCodes() throws JSONException {
        UpdateManifest manifest = parse();

        assertEquals(1, manifest.newerThan(11701).size());
        assertEquals(Collections.emptyList(), manifest.newerThan(11702));
        assertEquals("1.17.2", manifest.find(11702).versionName);
        assertNull(manifest.find(11701));
    }

    @Test
    public void bodyWithoutWhatsNewHasNoNotes() throws JSONException {
        JSONObject jo = new JSONObject(RELEASE);
        jo.put("body", "Just a release description.");

        assertTrue(UpdateManifest.parse(jo).latest().lines.isEmpty());
    }

    @Test
    public void whatsNewWithoutLanguageStillStopsAtTheNextHeading() throws JSONException {
        JSONObject jo = new JSONObject(RELEASE);
        jo.put("body", "### What's new\n- one\n- two\n### Download\n- not a note\n");

        assertEquals(Arrays.asList("one", "two"), UpdateManifest.parse(jo).latest().lines);
    }

    @Test
    public void draftAndPrereleaseAreRejected() throws JSONException {
        for (String flag : new String[]{"draft", "prerelease"}) {
            JSONObject jo = new JSONObject(RELEASE);
            jo.put(flag, true);
            try {
                UpdateManifest.parse(jo);
                throw new AssertionError(flag + " was accepted");
            } catch (JSONException expected) {
                // expected
            }
        }
    }

    @Test(expected = JSONException.class)
    public void nonSemverTagIsRejected() throws JSONException {
        JSONObject jo = new JSONObject(RELEASE);
        jo.put("tag_name", "latest");
        UpdateManifest.parse(jo);
    }

    @Test(expected = JSONException.class)
    public void releaseWithoutAnyApkAssetIsRejected() throws JSONException {
        JSONObject jo = new JSONObject(RELEASE);
        jo.put("assets", new org.json.JSONArray("[{\"name\": \"newtube.json\"}]"));
        UpdateManifest.parse(jo);
    }
}
