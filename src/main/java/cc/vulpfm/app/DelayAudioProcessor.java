package cc.vulpfm.app;

import android.annotation.SuppressLint;

import androidx.media3.common.C;
import androidx.media3.common.audio.AudioProcessor;
import androidx.media3.common.audio.BaseAudioProcessor;

import java.nio.ByteBuffer;

/** Local PCM delay. Output always contains one frame per input frame, including silence
 * while building a new delay. Dropping the older frames returns to current decoded audio.
 * 1.5.05: delay is kept in tenths of a second (10 = 1.0 s, 15 = 1.5 s) so the app can offer
 * the 1 / 1.5 / 2.0 / 2.5 second steps. */
@SuppressLint("UnsafeOptInUsageError")
public final class DelayAudioProcessor extends BaseAudioProcessor {
    public static final int MAX_DELAY_SEC = 60;
    private volatile float level; // 1.5.63: real PCM amplitude 0..1 for the equalizer (no mic)
    private byte[] ring;
    private int capacity, frameSize, sampleRate, nextWrite, stored, targetTenths;

    @Override public AudioProcessor.AudioFormat onConfigure(AudioProcessor.AudioFormat input)
            throws UnhandledAudioFormatException {
        if (input.encoding != C.ENCODING_PCM_16BIT) throw new UnhandledAudioFormatException(input);
        return input;
    }

    private int targetFrames() {
        return (int) ((long) targetTenths * Math.max(0, sampleRate) / 10L);
    }

    public synchronized void setDelayTenths(int tenths) {
        targetTenths = Math.max(0, Math.min(MAX_DELAY_SEC * 10, tenths));
        stored = Math.min(stored, targetFrames());
    }

    public synchronized boolean isFilling() {
        return targetTenths > 0 && (sampleRate == 0 || stored < targetFrames());
    }

    @Override protected synchronized void onFlush() {
        sampleRate = inputAudioFormat.sampleRate;
        frameSize = inputAudioFormat.bytesPerFrame;
        capacity = Math.max(0, sampleRate * MAX_DELAY_SEC);
        ring = null;
        nextWrite = stored = 0;
    }

    @Override protected synchronized void onReset() {
        level = 0f;
        ring = null;
        capacity = frameSize = sampleRate = nextWrite = stored = 0;
        // Keep the requested value across sink resets, including route/format changes.
    }

    public float amplitude() { return level; }

    private void measure(ByteBuffer input) {
        try {
            int p = input.position(), lim = input.limit();
            if (lim - p < 2) return;
            int step = Math.max(2, ((lim - p) / 512) & ~1);
            double sum = 0; int n = 0;
            for (int i = p; i + 1 < lim; i += step) {
                int v = (input.get(i) & 0xff) | (input.get(i + 1) << 8);
                double x = (short) v / 32768.0;
                sum += x * x; n++;
            }
            if (n == 0) return;
            float rms = (float) Math.sqrt(sum / n);
            ampUpdate(rms);
        } catch (Throwable ignored) { }
    }
    private void ampUpdate(float rms) {
        float target = Math.min(1f, rms * 10.0f); // 1.5.66: sensitive to the channel's real level
        if (target > level) level = level * 0.20f + target * 0.80f; // fast attack
        else if (target < 0.004f) level = level * 0.72f;            // fast fall in quiet passages
        else level = level * 0.45f + target * 0.55f;
    }

    @Override public synchronized void queueInput(ByteBuffer input) {
        if (!input.hasRemaining()) return;
        measure(input);
        int target = targetFrames();
        ByteBuffer output = replaceOutputBuffer(input.remaining());
        if (target == 0) {
            output.put(input).flip();
            return;
        }
        if (ring == null) ring = new byte[capacity * frameSize];
        while (input.remaining() >= frameSize) {
            if (stored == target) {
                int read = nextWrite - stored;
                if (read < 0) read += capacity;
                // Read before the write: at the maximum, read and write positions coincide.
                output.put(ring, read * frameSize, frameSize);
            } else {
                for (int i = 0; i < frameSize; i++) output.put((byte) 0);
                stored++;
            }
            input.get(ring, nextWrite * frameSize, frameSize);
            if (++nextWrite == capacity) nextWrite = 0;
        }
        // Media3 supplies whole PCM frames. Consume any malformed trailing bytes.
        input.position(input.limit());
        output.flip();
    }
}
