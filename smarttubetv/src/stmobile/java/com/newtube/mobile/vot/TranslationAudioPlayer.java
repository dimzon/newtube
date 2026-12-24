package com.newtube.mobile.vot;

import android.content.Context;
import android.net.Uri;

import androidx.annotation.Nullable;
import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.PlaybackParameters;
import androidx.media3.common.Player;
import androidx.media3.datasource.okhttp.OkHttpDataSource;
import androidx.media3.exoplayer.DefaultRenderersFactory;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.audio.AudioSink;
import androidx.media3.exoplayer.audio.DefaultAudioSink;
import androidx.media3.exoplayer.source.ProgressiveMediaSource;

import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.sharedutils.okhttp.OkHttpFactory;
import com.liskovsoft.sharedutils.okhttp.OkHttpManager;

import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;

/**
 * Secondary media3 player for the translated Yandex voice-over MP3, run alongside the main video
 * player. It never takes audio focus or touches the main player; the controller keeps it in sync
 * (play/pause/seek/speed) and ducks the original track.
 */
public class TranslationAudioPlayer implements Player.Listener {
    private static final String TAG = TranslationAudioPlayer.class.getSimpleName();

    public interface OnReadyListener {
        void onReady();
    }

    public interface OnErrorListener {
        void onError(String message);
    }

    private final Context mContext;
    private final VotGainAudioProcessor mGainProcessor = new VotGainAudioProcessor();
    @Nullable
    private ExoPlayer mPlayer;
    @Nullable
    private OnReadyListener mOnReadyListener;
    @Nullable
    private OnErrorListener mOnErrorListener;
    private boolean mReadyFired;

    public TranslationAudioPlayer(Context context) {
        mContext = context.getApplicationContext();
    }

    public void setOnReadyListener(@Nullable OnReadyListener listener) {
        mOnReadyListener = listener;
    }

    public void setOnErrorListener(@Nullable OnErrorListener listener) {
        mOnErrorListener = listener;
    }

    public void play(String url, long startPositionMs, float volume, float speed) {
        release();
        mReadyFired = false;
        DefaultRenderersFactory renderersFactory = new DefaultRenderersFactory(mContext) {
            @Override
            protected AudioSink buildAudioSink(android.content.Context context,
                                               boolean enableFloatOutput,
                                               boolean enableAudioTrackPlaybackParams) {
                return new DefaultAudioSink.Builder(context)
                        .setAudioProcessors(new androidx.media3.common.audio.AudioProcessor[]{mGainProcessor})
                        .setEnableFloatOutput(enableFloatOutput)
                        .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                        .build();
            }
        };
        mPlayer = new ExoPlayer.Builder(mContext, renderersFactory).build();
        mPlayer.addListener(this);
        mPlayer.setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                .build(), false /* handleAudioFocus */);
        mPlayer.setHandleAudioBecomingNoisy(false);
        setVolume(volume);
        if (speed > 0f && speed != 1f) {
            mPlayer.setPlaybackParameters(new PlaybackParameters(speed, 1f));
        }
        ProgressiveMediaSource.Factory sourceFactory =
                new ProgressiveMediaSource.Factory(createDataSourceFactory());
        mPlayer.setMediaSource(sourceFactory.createMediaSource(MediaItem.fromUri(Uri.parse(url))));
        mPlayer.prepare();
        mPlayer.setPlayWhenReady(false);
        if (startPositionMs > 0) {
            mPlayer.seekTo(startPositionMs);
        }
    }

    private StaticOkHttpDataSourceFactory createDataSourceFactory() {
        OkHttpClient client = OkHttpFactory.derive(OkHttpManager.instance().getStreamingClient())
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .build();
        return new StaticOkHttpDataSourceFactory(client);
    }

    /** Small factory wrapper so the derived client is created once per play call. */
    private static final class StaticOkHttpDataSourceFactory
            implements androidx.media3.datasource.DataSource.Factory {
        private final OkHttpDataSource.Factory mDelegate;

        StaticOkHttpDataSourceFactory(OkHttpClient client) {
            mDelegate = new OkHttpDataSource.Factory(client);
        }

        @Override
        public androidx.media3.datasource.DataSource createDataSource() {
            return mDelegate.createDataSource();
        }
    }

    /** Translation volume 0..1.5: player volume covers 0..1, the PCM gain stage covers the boost. */
    public void setVolume(float volume) {
        float safeVolume = Math.max(0f, Math.min(1.5f, volume));
        mGainProcessor.setGain(safeVolume > 1f ? safeVolume : 1f);
        if (mPlayer != null) {
            float level = Math.min(1f, safeVolume);
            if (mPlayer.getVolume() != level) {
                Log.d(TAG, "VOT translation volume=%s", level);
                mPlayer.setVolume(level);
            }
        }
    }

    public void setPlaybackSpeed(float speed) {
        if (mPlayer == null) {
            return;
        }
        float safeSpeed = speed > 0f ? speed : 1f;
        mPlayer.setPlaybackParameters(new PlaybackParameters(safeSpeed, 1f));
    }

    public boolean isReady() {
        return mPlayer != null && mPlayer.getPlaybackState() == Player.STATE_READY;
    }

    public boolean isEnded() {
        return mPlayer != null && mPlayer.getPlaybackState() == Player.STATE_ENDED;
    }

    public void seekTo(long positionMs) {
        if (mPlayer != null) {
            mPlayer.seekTo(positionMs);
        }
    }

    public long getPositionMs() {
        return mPlayer != null ? mPlayer.getCurrentPosition() : 0;
    }

    public void pause() {
        if (mPlayer != null) {
            mPlayer.setPlayWhenReady(false);
        }
    }

    public void resume() {
        if (mPlayer != null) {
            mPlayer.setPlayWhenReady(true);
        }
    }

    /** RMS of the speech currently decoded, 0..1; for adaptive ducking. */
    public float getSpeechRms() {
        return mGainProcessor.getRms();
    }

    public void release() {
        if (mPlayer != null) {
            mPlayer.removeListener(this);
            mPlayer.release();
            mPlayer = null;
        }
        mReadyFired = false;
    }

    @Override
    public void onPlaybackStateChanged(int playbackState) {
        if (playbackState == Player.STATE_READY && !mReadyFired) {
            mReadyFired = true;
            if (mOnReadyListener != null) {
                mOnReadyListener.onReady();
            }
        }
    }

    @Override
    public void onPlayerError(PlaybackException error) {
        Log.e(TAG, "Translation player error: %s", error.getMessage());
        if (mOnErrorListener != null) {
            mOnErrorListener.onError(error.getMessage() != null ? error.getMessage() : "Audio playback failed");
        }
    }
}
