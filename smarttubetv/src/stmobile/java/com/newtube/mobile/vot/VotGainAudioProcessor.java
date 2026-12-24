package com.newtube.mobile.vot;

import androidx.annotation.Nullable;
import androidx.media3.common.C;
import androidx.media3.common.audio.AudioProcessor;
import androidx.media3.common.audio.BaseAudioProcessor;

import java.nio.ByteBuffer;

/**
 * 16-bit PCM gain stage of the translated voice-over track: lets the translation be boosted up to
 * 150 % (the player's own volume is capped at 1.0) and measures the speech RMS used by the
 * adaptive ducking of the original audio.
 */
public final class VotGainAudioProcessor extends BaseAudioProcessor {
    private volatile float mGain = 1f;
    private volatile float mRms;
    private boolean mActive;

    public void setGain(float gain) {
        mGain = Math.max(1f, Math.min(2f, gain));
    }

    public float getGain() {
        return mGain;
    }

    /** RMS of the last processed buffer, normalized to 0..1 (scaled by the 16-bit range). */
    public float getRms() {
        return mRms;
    }

    @Override
    public AudioProcessor.AudioFormat onConfigure(AudioProcessor.AudioFormat inputAudioFormat)
            throws AudioProcessor.UnhandledAudioFormatException {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            throw new AudioProcessor.UnhandledAudioFormatException(inputAudioFormat);
        }
        mActive = true;
        return inputAudioFormat;
    }

    @Override
    public boolean isActive() {
        return mActive;
    }

    @Override
    public void onReset() {
        mActive = false;
        mRms = 0f;
    }

    @Override
    public void queueInput(ByteBuffer inputBuffer) {
        int remaining = inputBuffer.remaining() & ~1;
        if (remaining <= 0) {
            return;
        }
        int samples = remaining / 2;
        ByteBuffer output = replaceOutputBuffer(remaining);
        float gain = mGain;
        double sumSquares = 0;
        for (int i = 0; i < samples; i++) {
            short sample = inputBuffer.getShort();
            double normalized = sample / 32768.0;
            sumSquares += normalized * normalized;
            int scaled = Math.round(sample * gain);
            if (scaled > Short.MAX_VALUE) {
                scaled = Short.MAX_VALUE;
            } else if (scaled < Short.MIN_VALUE) {
                scaled = Short.MIN_VALUE;
            }
            output.putShort((short) scaled);
        }
        if (inputBuffer.hasRemaining()) {
            inputBuffer.position(inputBuffer.limit());
        }
        output.flip();
        mRms = (float) Math.sqrt(sumSquares / Math.max(1, samples));
    }

    /** Whether the given normalized RMS means speech is audible (mirrors the controller gate). */
    public static boolean isSpeechRms(@Nullable Float rms) {
        return rms != null && rms >= 0.009f;
    }
}
