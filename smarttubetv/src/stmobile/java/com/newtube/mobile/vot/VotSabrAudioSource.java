package com.newtube.mobile.vot;

import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.okhttp.OkHttpDataSource;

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
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * NEWTUBE(vot): original YouTube audio for the Yandex AUDIO_REQUESTED handshake, streamed straight
 * out of a SABR VOD audio track (no temporary file). When the format metadata is not SABR-eligible
 * the download throws and {@link com.liskovsoft.smartyoutubetv2.common.vot.VotClient} falls back to
 * the server-side audio scenario.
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
        if (info.isLive() || info.isLiveContent() || !info.isSabrVodEligible()) {
            throw new IOException("SABR audio metadata unavailable");
        }
        SabrStreamInfo sabr;
        try {
            sabr = SabrFormatAdapter.adapt(info);
        } catch (RuntimeException e) {
            throw new IOException("SABR metadata unavailable: " + e.getMessage(), e);
        }
        SabrStreamInfo.Track track = SabrAudioDownload.selectAudioTrack(sabr, mSourceLang);
        if (track == null) {
            throw new IOException("No SABR audio track");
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
}
