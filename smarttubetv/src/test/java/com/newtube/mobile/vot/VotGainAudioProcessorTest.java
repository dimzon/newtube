package com.newtube.mobile.vot;

import androidx.media3.common.C;
import androidx.media3.common.audio.AudioProcessor;

import org.junit.Test;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class VotGainAudioProcessorTest {
    private static AudioProcessor.AudioFormat format() {
        return new AudioProcessor.AudioFormat(44100, 1, C.ENCODING_PCM_16BIT);
    }

    private static ByteBuffer pcm(short... samples) {
        ByteBuffer buffer = ByteBuffer.allocateDirect(samples.length * 2).order(ByteOrder.nativeOrder());
        for (short sample : samples) {
            buffer.putShort(sample);
        }
        buffer.flip();
        return buffer;
    }

    private static short firstSample(ByteBuffer output) {
        return output.order(ByteOrder.nativeOrder()).getShort(0);
    }

    @Test
    public void boostsSamplesAndClampsPeaks() throws Exception {
        VotGainAudioProcessor processor = new VotGainAudioProcessor();
        assertEquals(C.ENCODING_PCM_16BIT, processor.configure(format()).encoding);
        assertTrue(processor.isActive());

        processor.setGain(1.5f);
        processor.queueInput(pcm((short) 1000, (short) -1000, (short) 30000, (short) -30000));
        ByteBuffer out = processor.getOutput();
        assertEquals((short) 1500, firstSample(out));
        assertEquals((short) -1500, out.order(ByteOrder.nativeOrder()).getShort(2));
        assertEquals((short) 32767, out.order(ByteOrder.nativeOrder()).getShort(4));
        assertEquals((short) -32768, out.order(ByteOrder.nativeOrder()).getShort(6));
        out.position(out.limit());
        processor.queueEndOfStream();
    }

    @Test
    public void gainBelowOneIsClampedAndUnityStillPassesThrough() throws Exception {
        VotGainAudioProcessor processor = new VotGainAudioProcessor();
        processor.configure(format());
        processor.setGain(0.5f);
        assertEquals(1f, processor.getGain(), 0.0001f);
        processor.setGain(3f);
        assertEquals(2f, processor.getGain(), 0.0001f);
        processor.setGain(1f);
        processor.queueInput(pcm((short) 1234));
        assertEquals((short) 1234, firstSample(processor.getOutput()));
    }

    @Test
    public void reportsRmsOfProcessedBuffer() throws Exception {
        VotGainAudioProcessor processor = new VotGainAudioProcessor();
        processor.configure(format());
        processor.setGain(1.5f); // RMS must be measured before gain/clamping
        processor.setGain(1f);

        short[] loud = new short[256];
        for (int i = 0; i < loud.length; i++) {
            loud[i] = (short) 16000;
        }
        processor.queueInput(pcm(loud));
        float rms = processor.getRms();
        assertTrue("rms=" + rms, rms > 0.4f);
        assertTrue(VotGainAudioProcessor.isSpeechRms(rms));

        processor.queueInput(pcm(new short[256]));
        assertFalse(VotGainAudioProcessor.isSpeechRms(processor.getRms()));
    }

    @Test
    public void resetDropsActivity() throws Exception {
        VotGainAudioProcessor processor = new VotGainAudioProcessor();
        processor.configure(format());
        assertTrue(processor.isActive());
        processor.reset();
        assertFalse(processor.isActive());
    }
}
