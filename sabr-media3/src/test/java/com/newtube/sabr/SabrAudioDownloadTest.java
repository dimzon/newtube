package com.newtube.sabr;

import static org.junit.Assert.assertSame;

import android.app.Application;

import androidx.media3.common.Format;
import androidx.media3.common.MimeTypes;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;

import java.util.Arrays;

/** Track selection of the voice-over audio pump. */
@RunWith(RobolectricTestRunner.class)
@Config(manifest = Config.NONE, sdk = 24, application = Application.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
public class SabrAudioDownloadTest {
    private static SabrStreamInfo.Track track(int id, String language, String audioTrackId, int bitrate,
                                              boolean drc) {
        return new SabrStreamInfo.Track(new Format.Builder().setId(String.valueOf(id))
                .setSampleMimeType(MimeTypes.AUDIO_AAC).setContainerMimeType(MimeTypes.AUDIO_MP4)
                .setCodecs("mp4a.40.2").setLanguage(language).setLabel(language)
                .setAverageBitrate(bitrate).build(), 123456L + id, null, audioTrackId, drc);
    }

    @Test
    public void prefersOriginalLanguageOverDubsAndDrc() {
        SabrStreamInfo.Track video = SabrTestData.video();
        SabrStreamInfo.Track ruDub = track(140, "ru (dubbed-auto)", "ru.1", 256_000, false);
        SabrStreamInfo.Track enOriginal = track(141, "en-US (original)", "en.1", 128_000, false);
        SabrStreamInfo.Track enDrc = track(142, "en-US (original)", "en.2", 300_000, true);
        SabrStreamInfo.Track esOriginal = track(143, "es (original)", "es.1", 128_000, false);
        SabrStreamInfo info = SabrTestData.info(video, ruDub, enDrc, esOriginal, enOriginal);

        assertSame(enOriginal, SabrAudioDownload.selectAudioTrack(info, "en"));
        assertSame(enOriginal, SabrAudioDownload.selectAudioTrack(info, "en-US"));
        assertSame(esOriginal, SabrAudioDownload.selectAudioTrack(info, "es"));
        // Requested language only has a dub: the dub is better than a foreign language track.
        assertSame(ruDub, SabrAudioDownload.selectAudioTrack(info, "ru"));
        // Unknown language falls back to the best non-drc track.
        assertSame(ruDub, SabrAudioDownload.selectAudioTrack(info, "fr"));
        // No language hint: highest-bitrate non-dubbed original (ru dub sorts first in the list but
        // is filtered out as dubbed; es and en tie at 128k and es comes first in this list).
        assertSame(esOriginal, SabrAudioDownload.selectAudioTrack(info, null));
    }

    @Test
    public void fallsBackToDrcWhenNothingElseExists() {
        SabrStreamInfo.Track video = SabrTestData.video();
        SabrStreamInfo.Track drc = track(149, "en", "en.1", 64_000, true);
        assertSame(drc, SabrAudioDownload.selectAudioTrack(
                SabrTestData.info(video, drc), "en"));
    }
}
