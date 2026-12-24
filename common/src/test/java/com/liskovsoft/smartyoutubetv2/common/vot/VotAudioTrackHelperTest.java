package com.liskovsoft.smartyoutubetv2.common.vot;

import com.liskovsoft.smartyoutubetv2.common.exoplayer.selector.FormatItem;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.selector.track.MediaTrack;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

public class VotAudioTrackHelperTest {
    private static final class FakeFormat implements FormatItem {
        private final int mId;
        private final String mLanguage;
        private final boolean mSelected;
        private final int mType;

        FakeFormat(int id, String language, boolean selected, int type) {
            mId = id;
            mLanguage = language;
            mSelected = selected;
            mType = type;
        }

        @Override public int getId() { return mId; }
        @Override public String getFormatId() { return String.valueOf(mId); }
        @Override public CharSequence getTitle() { return mLanguage; }
        @Override public boolean isDefault() { return false; }
        @Override public boolean isSelected() { return mSelected; }
        @Override public boolean isPreset() { return false; }
        @Override public float getFrameRate() { return 0; }
        @Override public String getLanguage() { return mLanguage; }
        @Override public int getWidth() { return 0; }
        @Override public int getHeight() { return 0; }
        @Override public int getType() { return mType; }
        @Override public MediaTrack getTrack() { return null; }
    }

    private static FakeFormat audio(int id, String language, boolean selected) {
        return new FakeFormat(id, language, selected, FormatItem.TYPE_AUDIO);
    }

    @Test
    public void parsesBcp47AndUnicodeHyphenLabels() {
        VotAudioTrackHelper.TrackInfo en = VotAudioTrackHelper.from(audio(1, "en-US (original)", true));
        assertEquals("en", en.langCode);
        assertEquals("original", en.acont);
        assertTrue(VotAudioTrackHelper.isOriginalTrack(en));

        VotAudioTrackHelper.TrackInfo autoDub =
                VotAudioTrackHelper.from(audio(2, "en\u2010us (dubbed-auto)", false));
        assertEquals("en", autoDub.langCode);
        assertEquals("dubbed-auto", autoDub.acont);
        assertTrue(VotAudioTrackHelper.isYoutubeAutoDub(autoDub));
        assertTrue(VotAudioTrackHelper.isDubbed(autoDub));
        assertFalse(VotAudioTrackHelper.isOriginalTrack(autoDub));

        VotAudioTrackHelper.TrackInfo plain = VotAudioTrackHelper.from(audio(3, "ru", true));
        assertEquals("ru", plain.langCode);
        assertNull(plain.acont);
        assertTrue(VotAudioTrackHelper.isRussianLang(plain.langCode));
    }

    @Test
    public void parsesDisplayNames() {
        assertEquals("ru", VotAudioTrackHelper.from(audio(1, "Russian", true)).langCode);
        assertEquals("en", VotAudioTrackHelper.from(audio(2, "English (original)", true)).langCode);
        assertEquals("ru", VotAudioTrackHelper.from(audio(3, "russian (dubbed-auto)", false)).langCode);
        assertNull(VotAudioTrackHelper.from(audio(4, "??", true)).langCode);
    }

    @Test
    public void russianOriginalIsSkippedButRussianAutoDubIsNotOriginal() {
        VotAudioTrackHelper.TrackInfo ruOriginal =
                VotAudioTrackHelper.from(audio(1, "ru (original)", true));
        VotAudioTrackHelper.TrackInfo ruAutoDub =
                VotAudioTrackHelper.from(audio(2, "ru (dubbed-auto)", false));
        assertTrue(VotAudioTrackHelper.isRussianOriginal(ruOriginal));
        assertFalse(VotAudioTrackHelper.isYoutubeRussianAutoDub(ruOriginal));
        assertFalse(VotAudioTrackHelper.isRussianOriginal(ruAutoDub));
        assertTrue(VotAudioTrackHelper.isYoutubeRussianAutoDub(ruAutoDub));

        assertFalse(VotAudioTrackHelper.shouldStartYandex(ruOriginal));
        assertFalse(VotAudioTrackHelper.shouldStartYandex(ruAutoDub));
        assertTrue(VotAudioTrackHelper.shouldStartYandex(
                VotAudioTrackHelper.from(audio(3, "en (original)", true))));
    }

    @Test
    public void autoStartGateSkipsRussianOriginalsAndStartsOnForeignAudio() {
        List<FormatItem> ruOnly = Collections.singletonList(audio(1, "ru (original)", true));
        List<FormatItem> enOnly = Collections.singletonList(audio(1, "en (original)", true));
        List<FormatItem> enWithRuDub = Arrays.asList(
                audio(1, "en (original)", true),
                audio(2, "ru (dubbed-auto)", false));
        List<FormatItem> ruContentWithEnDub = Arrays.asList(
                audio(1, "ru (original)", true),
                audio(2, "en (dubbed-auto)", false));

        assertFalse(VotAudioTrackHelper.shouldAutoStartLikeManual(
                VotAudioTrackHelper.from(ruOnly.get(0)), ruOnly));
        assertTrue(VotAudioTrackHelper.shouldAutoStartLikeManual(
                VotAudioTrackHelper.from(enOnly.get(0)), enOnly));
        assertTrue(VotAudioTrackHelper.shouldAutoStartLikeManual(
                VotAudioTrackHelper.from(enWithRuDub.get(0)), enWithRuDub));
        // Original is Russian with an English auto-dub: content is Russian, skip.
        assertFalse(VotAudioTrackHelper.shouldAutoStartLikeManual(
                VotAudioTrackHelper.from(ruContentWithEnDub.get(0)), ruContentWithEnDub));
        // Russian auto-dub selected while the original is foreign: still translate to Russian via Yandex.
        assertTrue(VotAudioTrackHelper.shouldAutoStartLikeManual(
                VotAudioTrackHelper.from(enWithRuDub.get(1)), enWithRuDub));
    }

    @Test
    public void picksOriginalTrackToTranslateAndYoutubeDub() {
        FakeFormat ruDub = audio(3, "ru (dubbed-auto)", false);
        FakeFormat enDub = audio(2, "en (dubbed-auto)", true);
        FakeFormat enOriginal = audio(1, "en (original)", false);
        FakeFormat esOriginal = audio(4, "es (original)", false);
        List<FormatItem> formats = Arrays.asList(enDub, enOriginal, ruDub, esOriginal);

        assertSame(ruDub, VotAudioTrackHelper.findYoutubeRussianAutoDub(formats));
        assertSame(enOriginal, VotAudioTrackHelper.findBestOriginalForYandex(formats));
        assertEquals("[en (dubbed-auto)*, en (original), ru (dubbed-auto), es (original)]",
                VotAudioTrackHelper.formatTracksForLog(formats));
    }

    @Test
    public void resolvesCurrentFromSelectedEntryWhenTrackLabelIsMissing() {
        FakeFormat selected = audio(5, "en (original)", true);
        List<FormatItem> formats = Collections.singletonList(selected);
        VotAudioTrackHelper.TrackInfo info =
                VotAudioTrackHelper.resolveCurrent(audio(9, null, false), formats);
        assertEquals("en", info.langCode);
        assertSame(selected, info.format);
    }

    @Test
    public void detectsMetadataPoorNonRussianAudio() {
        List<FormatItem> noLang = Arrays.asList(audio(1, null, true), audio(2, null, false));
        assertTrue(VotAudioTrackHelper.isMetadataPoorNonRussianAudio(noLang));
        List<FormatItem> russianLabel = Collections.singletonList(audio(1, "Russian original", true));
        assertFalse(VotAudioTrackHelper.isMetadataPoorNonRussianAudio(russianLabel));
        assertTrue(VotAudioTrackHelper.isLikelyRussianContent(
                VotAudioTrackHelper.from(audio(1, "ru (original)", true)), russianLabel));
    }
}
