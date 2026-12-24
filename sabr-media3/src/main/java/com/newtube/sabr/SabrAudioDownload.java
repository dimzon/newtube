package com.newtube.sabr;

import android.net.Uri;

import androidx.annotation.Nullable;
import androidx.media3.common.C;
import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.DataSpec;

import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import java.util.Map;

/**
 * NEWTUBE(vot): pulls one audio track out of a normal SABR VOD stream as a plain InputStream of
 * container bytes (init segment + media segments), so the Yandex VOT upload can stream the original
 * audio without a temporary file.
 *
 * <p>Uses the same {@link SabrProtocol} framing as playback but only requests the selected audio
 * track and advances the playhead with the received media end. No account APIs, no new client
 * identities: the metadata comes from {@code SabrFormatAdapter}.</p>
 */
public final class SabrAudioDownload {
    public interface Cancellation {
        boolean isCancelled();
    }

    private static final int MAX_REQUESTS = 400;
    private static final int MAX_IDLE_ATTEMPTS = 10;
    private static final long END_TOLERANCE_US = 1_500_000;
    private static final long STALL_EOF_TOLERANCE_US = 3_000_000;

    private SabrAudioDownload() {
    }

    @Nullable
    public static SabrStreamInfo.Track selectAudioTrack(SabrStreamInfo info, @Nullable String language) {
        if (info == null) {
            return null;
        }
        String want = primaryLanguage(language);
        SabrStreamInfo.Track bestOriginalMatch = null;
        long bestOriginalBitrate = Long.MIN_VALUE;
        SabrStreamInfo.Track bestDubbedMatch = null;
        long bestDubbedBitrate = Long.MIN_VALUE;
        SabrStreamInfo.Track bestNonDrc = null;
        long bestNonDrcBitrate = Long.MIN_VALUE;
        SabrStreamInfo.Track any = null;
        for (SabrStreamInfo.Track track : info.tracks) {
            if (track == null || track.type != C.TRACK_TYPE_AUDIO) {
                continue;
            }
            if (any == null) {
                any = track;
            }
            if (track.drc) {
                continue;
            }
            long bitrate = track.format.bitrate > 0 ? track.format.bitrate : track.format.averageBitrate;
            if (bitrate > bestNonDrcBitrate || bestNonDrc == null) {
                bestNonDrcBitrate = bitrate;
                bestNonDrc = track;
            }
            String lang = track.format.language;
            String raw = lang != null ? lang.toLowerCase(Locale.ROOT) : "";
            boolean langMatch = want == null || want.equals(primaryLanguage(lang));
            if (!langMatch) {
                continue;
            }
            if (raw.contains("dubbed")) {
                if (bitrate > bestDubbedBitrate || bestDubbedMatch == null) {
                    bestDubbedBitrate = bitrate;
                    bestDubbedMatch = track;
                }
            } else if (bitrate > bestOriginalBitrate || bestOriginalMatch == null) {
                bestOriginalBitrate = bitrate;
                bestOriginalMatch = track;
            }
        }
        if (bestOriginalMatch != null) {
            return bestOriginalMatch;
        }
        if (bestDubbedMatch != null) {
            return bestDubbedMatch;
        }
        if (bestNonDrc != null) {
            return bestNonDrc;
        }
        return any;
    }

    public static InputStream openStream(SabrStreamInfo info, SabrStreamInfo.Track track,
                                         DataSource.Factory transport, Cancellation cancelled) {
        return new Stream(info, track, transport, cancelled);
    }

    @Nullable
    private static String primaryLanguage(@Nullable String raw) {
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
        if (code.length() >= 2 && code.length() <= 3) {
            boolean letters = true;
            for (int i = 0; i < code.length(); i++) {
                char c = code.charAt(i);
                if (c < 'a' || c > 'z') {
                    letters = false;
                    break;
                }
            }
            if (letters) {
                return code;
            }
        }
        return null;
    }

    private static final class Stream extends InputStream {
        private final SabrStreamInfo mInfo;
        private final SabrStreamInfo.Track mTrack;
        private final DataSource.Factory mTransport;
        private final Cancellation mCancelled;
        private SabrProtocol.State mState;
        @Nullable
        private SabrProtocol.ResponseInput mResponse;
        @Nullable
        private DataSource mResponseSource;
        private long mBeforeEndUs;
        private boolean mBeforeDeclared;
        private boolean mBeforeInitialized;
        private int mRequestNumber = 1;
        private int mIdleAttempts;
        private int mRequests;
        private boolean mInitWritten;
        private boolean mEof;
        private volatile boolean mClosed;

        Stream(SabrStreamInfo info, SabrStreamInfo.Track track, DataSource.Factory transport,
               Cancellation cancelled) {
            mInfo = info;
            mTrack = track;
            mTransport = transport;
            mCancelled = cancelled;
            mState = new SabrProtocol.State(0, info.durationUs);
        }

        private boolean isInactive() {
            return mClosed || (mCancelled != null && mCancelled.isCancelled())
                    || Thread.currentThread().isInterrupted();
        }

        private void checkActive() throws IOException {
            if (isInactive()) {
                throw new IOException("SABR audio download cancelled");
            }
        }

        private boolean openNextResponse() throws IOException {
            if (mEof) {
                return false;
            }
            if (mResponse != null) {
                return true;
            }
            while (true) {
                checkActive();
                if (mState.endUs + END_TOLERANCE_US >= mState.knownDurationUs) {
                    mEof = true;
                    return false;
                }
                if (mRequests >= MAX_REQUESTS) {
                    throw new IOException("SABR audio request limit reached");
                }
                mBeforeEndUs = mState.endUs;
                mBeforeDeclared = mState.declared;
                mBeforeInitialized = mState.initialized;
                byte[] payload = SabrProtocol.request(mInfo, mTrack, null, mState,
                        mState.endUs, 2_000_000L, 1f);
                DataSource source = mTransport.createDataSource();
                long rn = mRequestNumber++;
                boolean skipInit = mInitWritten;
                mRequests++;
                DataSpec spec = new DataSpec.Builder()
                        .setUri(SabrMediaSource.numberedUri(mInfo.endpoint, rn))
                        .setHttpMethod(DataSpec.HTTP_METHOD_POST)
                        .setHttpBody(payload)
                        .setHttpRequestHeaders(Map.of(
                                "Content-Type", "application/x-protobuf",
                                "Accept", "application/vnd.yt-ump"))
                        .build();
                try {
                    source.open(spec);
                    String contentType = null;
                    for (Map.Entry<String, java.util.List<String>> entry
                            : source.getResponseHeaders().entrySet()) {
                        if ("content-type".equalsIgnoreCase(entry.getKey())
                                && !entry.getValue().isEmpty()) {
                            contentType = entry.getValue().get(0);
                        }
                    }
                    if (contentType == null
                            || !contentType.toLowerCase(Locale.ROOT).startsWith("application/vnd.yt-ump")) {
                        throw new IOException("Unexpected SABR response type");
                    }
                    InputStream raw = new SourceInputStream(source);
                    mResponse = new SabrProtocol.ResponseInput(raw, mInfo, mTrack, mState, skipInit);
                    mResponseSource = source;
                    return true;
                } catch (IOException | RuntimeException e) {
                    closeResponse();
                    if (e instanceof IOException) {
                        throw (IOException) e;
                    }
                    throw new IOException("SABR request failed: " + e.getClass().getSimpleName(), e);
                }
            }
        }

        private void closeResponse() {
            mResponse = null;
            DataSource source = mResponseSource;
            mResponseSource = null;
            if (source != null) {
                try {
                    source.close();
                } catch (IOException ignored) {
                }
            }
        }

        @Override
        public int read() throws IOException {
            byte[] one = new byte[1];
            int count = read(one, 0, 1);
            return count == -1 ? -1 : one[0] & 0xFF;
        }

        @Override
        public int read(byte[] data, int offset, int length) throws IOException {
            if (data == null) {
                throw new NullPointerException();
            }
            if (offset < 0 || length < 0 || offset > data.length - length) {
                throw new IndexOutOfBoundsException();
            }
            if (length == 0) {
                return 0;
            }
            while (true) {
                checkActive();
                if (mResponse == null && !openNextResponse()) {
                    return -1;
                }
                int count;
                try {
                    count = mResponse.read(data, offset, length);
                } catch (IOException | RuntimeException e) {
                    closeResponse();
                    if (e instanceof SabrException) {
                        throw new IOException("SABR stream failed: " + e.getMessage(), e);
                    }
                    throw new IOException("SABR stream failed: " + e.getClass().getSimpleName(), e);
                }
                if (count > 0) {
                    return count;
                }
                if (count == 0) {
                    continue;
                }
                boolean clean = mResponse.cleanEof;
                int segments = mResponse.completedSegments;
                long lastSequence = mResponse.lastCompletedSequence;
                mState = mResponse.result;
                boolean initChanged = (!mBeforeDeclared && mState.declared)
                        || (!mBeforeInitialized && mState.initialized);
                boolean advanced = mState.endUs > mBeforeEndUs;
                boolean reachedEnd = lastSequence >= 0 && mState.endSegmentNumber > 0
                        && lastSequence >= mState.endSegmentNumber;
                closeResponse();
                if (!clean) {
                    throw new IOException("SABR response incomplete");
                }
                if (reachedEnd) {
                    mEof = true;
                    continue;
                }
                if (initChanged || advanced) {
                    if (initChanged) {
                        mInitWritten = true;
                    }
                    mIdleAttempts = 0;
                    if (mState.backoffMs > 0) {
                        sleepMs(Math.min(mState.backoffMs, 2000));
                    }
                    continue;
                }
                if (segments > 0) {
                    // Media repeated without moving the end position: the track is over (some
                    // audio tracks are a little shorter than the video) or stalled.
                    if (mState.endUs + STALL_EOF_TOLERANCE_US >= mState.knownDurationUs) {
                        mEof = true;
                        continue;
                    }
                    throw new IOException("SABR audio stopped advancing");
                }
                // The server paced the delivery (control-only UMP response): retry shortly.
                mIdleAttempts++;
                if (mIdleAttempts > MAX_IDLE_ATTEMPTS) {
                    throw new IOException("SABR audio stalled");
                }
                sleepMs(mState.backoffMs > 0 ? Math.min(mState.backoffMs, 2000) : 300);
            }
        }

        private void sleepMs(int millis) throws IOException {
            if (millis <= 0) {
                return;
            }
            try {
                Thread.sleep(millis);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("SABR audio interrupted", e);
            }
        }

        @Override
        public void close() {
            mClosed = true;
            mEof = true;
            closeResponse();
        }

        private final class SourceInputStream extends InputStream {
            private final DataSource mSource;
            private final byte[] mOne = new byte[1];

            SourceInputStream(DataSource source) {
                mSource = source;
            }

            @Override
            public int read() throws IOException {
                int count = read(mOne, 0, 1);
                return count == -1 ? -1 : mOne[0] & 0xFF;
            }

            @Override
            public int read(byte[] data, int offset, int length) throws IOException {
                checkActive();
                return mSource.read(data, offset, length);
            }
        }
    }
}
