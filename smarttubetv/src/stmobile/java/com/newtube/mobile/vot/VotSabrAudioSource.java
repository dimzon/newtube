package com.newtube.mobile.vot;

import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.okhttp.OkHttpDataSource;

import com.liskovsoft.mediaserviceinterfaces.data.MediaFormat;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemFormatInfo;
import com.liskovsoft.sharedutils.okhttp.OkHttpFactory;
import com.liskovsoft.sharedutils.okhttp.OkHttpManager;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;
import com.newtube.mobile.player.Media3SourceFactory;
import com.newtube.mobile.player.MediaHttpClient;
import com.newtube.mobile.player.SabrFormatAdapter;
import com.newtube.sabr.SabrAudioDownload;
import com.newtube.sabr.SabrStreamInfo;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * NEWTUBE(vot): original YouTube audio for the Yandex AUDIO_REQUESTED handshake, streamed straight
 * out of the video metadata (no temporary file):
 * <ol>
 *   <li>SABR VOD audio track when the format info is SABR-eligible (linkless modern responses);</li>
 *   <li>otherwise the best direct audio-only adaptive URL (ordinary DASH/HLS responses that still
 *       carry a signed audio URL), preferred language / original, non-dubbed, non-DRC, highest
 *       bitrate.</li>
 * </ol>
 * When neither is available the download throws and {@link com.liskovsoft.smartyoutubetv2.common.vot.VotClient}
 * falls back to the server-side audio scenario.
 */
final class VotSabrAudioSource implements com.liskovsoft.smartyoutubetv2.common.vot.VotClient.AudioSource {
    private final String mVideoId;
    private final String mSourceLang;

    VotSabrAudioSource(String videoId, String sourceLang) {
        mVideoId = videoId;
        mSourceLang = sourceLang;
    }

    @Override
    public InputStream open() throws IOException {
        MediaItemFormatInfo info;
        try {
            info = YouTubeServiceManager.instance().getMediaItemService()
                    .getFormatInfoObserve(mVideoId).blockingFirst();
        } catch (RuntimeException e) {
            throw new IOException("YouTube format info failed", e);
        }
        if (info == null) {
            throw new IOException("YouTube format info unavailable");
        }
        if (info.isUnplayable()) {
            String reason = info.getPlayabilityReason() != null
                    ? info.getPlayabilityReason().toLowerCase(Locale.ROOT) : "";
            if (reason.contains("sign in") || reason.contains("login") || reason.contains("log in")
                    || reason.contains("войдите") || reason.contains("авториз")) {
                throw new IOException("YouTube auth required");
            }
            throw new IOException("YouTube audio unavailable: " + info.getPlayabilityReason());
        }
        if (info.isLive() || info.isLiveContent()) {
            throw new IOException("SABR audio metadata unavailable");
        }
        if (info.isSabrVodEligible()) {
            InputStream sabr = openSabrStream(info);
            if (sabr != null) {
                return sabr;
            }
        }
        InputStream direct = openDirectAudioStream(info);
        if (direct != null) {
            return direct;
        }
        throw new IOException("SABR audio metadata unavailable");
    }

    private InputStream openSabrStream(MediaItemFormatInfo info) throws IOException {
        SabrStreamInfo sabr;
        try {
            sabr = SabrFormatAdapter.adapt(info);
        } catch (RuntimeException e) {
            return null;
        }
        SabrStreamInfo.Track track = SabrAudioDownload.selectAudioTrack(sabr, mSourceLang);
        if (track == null) {
            return null;
        }
        DataSource.Factory transport = new OkHttpDataSource.Factory(
                OkHttpFactory.derive(MediaHttpClient.create(OkHttpManager.instance().getClient()))
                        .retryOnConnectionFailure(false)
                        .followRedirects(false)
                        .followSslRedirects(false)
                        .callTimeout(20, TimeUnit.SECONDS)
                        .build())
                .setUserAgent(Media3SourceFactory.MEDIA_USER_AGENT);
        return SabrAudioDownload.openStream(sabr, track, transport, () -> false);
    }

    private InputStream openDirectAudioStream(MediaItemFormatInfo info) throws IOException {
        List<MediaFormat> formats = info.getAdaptiveFormats();
        if (formats == null) {
            return null;
        }
        String want = primaryLanguage(mSourceLang);
        MediaFormat bestOriginal = null;
        long bestOriginalBitrate = Long.MIN_VALUE;
        MediaFormat bestDubbed = null;
        long bestDubbedBitrate = Long.MIN_VALUE;
        MediaFormat bestAny = null;
        long bestAnyBitrate = Long.MIN_VALUE;
        for (MediaFormat format : formats) {
            if (format == null) {
                continue;
            }
            String mime = format.getMimeType() != null ? format.getMimeType().toLowerCase(Locale.ROOT) : "";
            String url = format.getUrl();
            if (!mime.startsWith("audio/") || url == null || url.isEmpty()) {
                continue;
            }
            long bitrate = parseLong(format.getBitrate());
            String langRaw = format.getLanguage();
            String lang = langRaw != null ? langRaw : format.getAudioTrackId();
            String langLower = lang != null ? lang.toLowerCase(Locale.ROOT) : "";
            boolean langMatch = want == null || want.equals(primaryLanguage(lang));
            boolean dubbed = langLower.contains("dubbed");
            if (!format.isDrc() && bitrate > bestAnyBitrate) {
                bestAnyBitrate = bitrate;
                bestAny = format;
            }
            if (!langMatch) {
                continue;
            }
            if (dubbed) {
                if (bitrate > bestDubbedBitrate) {
                    bestDubbedBitrate = bitrate;
                    bestDubbed = format;
                }
            } else if (!format.isDrc() && bitrate > bestOriginalBitrate) {
                bestOriginalBitrate = bitrate;
                bestOriginal = format;
            }
        }
        MediaFormat chosen = bestOriginal != null ? bestOriginal
                : bestDubbed != null ? bestDubbed : bestAny;
        if (chosen == null) {
            return null;
        }
        OkHttpClient client = OkHttpFactory.derive(MediaHttpClient.create(OkHttpManager.instance().getClient()))
                .callTimeout(0, TimeUnit.MILLISECONDS)
                .build();
        Request request = new Request.Builder()
                .url(chosen.getUrl())
                .header("User-Agent", Media3SourceFactory.MEDIA_USER_AGENT)
                .build();
        Response response = client.newCall(request).execute();
        if (!response.isSuccessful() || response.body() == null) {
            int code = response.code();
            response.close();
            throw new IOException("YouTube audio HTTP " + code);
        }
        return new ResponseInputStream(response);
    }

    private static final class ResponseInputStream extends InputStream {
        private final Response mResponse;
        private final InputStream mBody;

        ResponseInputStream(Response response) {
            mResponse = response;
            mBody = response.body().byteStream();
        }

        @Override
        public int read() throws IOException {
            return mBody.read();
        }

        @Override
        public int read(byte[] data, int offset, int length) throws IOException {
            return mBody.read(data, offset, length);
        }

        @Override
        public void close() throws IOException {
            try {
                mBody.close();
            } finally {
                mResponse.close();
            }
        }
    }

    private static long parseLong(String value) {
        if (value == null) {
            return -1;
        }
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static String primaryLanguage(String raw) {
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        String text = raw.trim().toLowerCase(Locale.ROOT);
        int cut = text.length();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '-' || c == '_' || c == ' ' || c == '(') {
                cut = i;
                break;
            }
        }
        String code = text.substring(0, cut);
        if (code.equals("russian")) {
            return "ru";
        }
        if (code.equals("english")) {
            return "en";
        }
        return code.length() >= 2 && code.length() <= 3 ? code : null;
    }
}
