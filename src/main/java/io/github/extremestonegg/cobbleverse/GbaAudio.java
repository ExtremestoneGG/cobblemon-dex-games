package io.github.extremestonegg.cobbleverse;

import java.util.Arrays;
import java.util.Objects;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.SourceDataLine;

/** Plays the Gen3Recomp audio_samples stream (65,536 Hz signed mono PCM16LE). */
final class GbaAudio implements AutoCloseable {
    private static final int INPUT_RATE = 65_536;
    // Leave room on both sides of the operating point for a slow frame and its catch-up.
    private static final int BUFFER_MS = 200;
    private static final int START_MS = 90;
    private final byte[] output = new byte[8192];
    private SourceDataLine line;
    private Resampler resampler;
    private int frameBytes, bytesPerSecond, capacity, queued;
    private boolean playing;
    private long submitted, recoveries;
    private long correction;

    GbaAudio() {
        for (int rate : new int[] {48_000, 44_100}) {
            for (int channels = 1; channels <= 2; channels++) {
                try {
                    AudioFormat format = new AudioFormat(rate, 16, channels, true, false);
                    frameBytes = format.getFrameSize();
                    line = AudioSystem.getSourceDataLine(format);
                    line.open(format, (rate * BUFFER_MS / 1000) * frameBytes);
                    bytesPerSecond = rate * frameBytes;
                    capacity = line.getBufferSize();
                    if (capacity < bytesPerSecond * 150 / 1000)
                        throw new IllegalStateException("Audio buffer too small");
                    resampler = new Resampler(rate);
                    return;
                } catch (LineUnavailableException | RuntimeException | LinkageError unavailable) {
                    close();
                }
            }
        }
    }

    synchronized boolean available() {
        return line != null;
    }

    long correctionNanos() { return correction; }
    long recoveries() { return recoveries; }
    long submittedFrames() { return frameBytes == 0 ? 0 : submitted / frameBytes; }

    synchronized void play(byte[] pcm, int byteCount) {
        Objects.checkFromIndexSize(0, byteCount, pcm.length);
        if ((byteCount & 1) != 0) throw new IllegalArgumentException("Incomplete PCM16 sample");
        if (line == null) return;
        try {
            int volume=EngineSettings.gba.volume();
            int used = 0;
            for (int i = 0; i < byteCount; i += 2) {
                int sample = resampler.accept((pcm[i] & 255) | (pcm[i + 1] << 8));
                if (sample == Resampler.SKIP) continue;
                if(volume!=100)sample=sample*volume/100;
                for (int channel = 0; channel < frameBytes; channel += 2) {
                    output[used++] = (byte) sample;
                    output[used++] = (byte) (sample >> 8);
                }
                if (used == output.length) {
                    submit(used);
                    used = 0;
                }
            }
            if (used > 0) submit(used);
        } catch (RuntimeException | LinkageError deviceLost) {
            close();
        }
    }

    private void submit(int bytes) {
        // On Windows an underrun can make DirectSound report a *full* buffer for
        // seconds. Reset that cursor instead of truncating every subsequent packet.
        int free = line.available();
        if (playing && (free >= capacity || free < bytes)) {
            recoveries++;
            resetQueue();
            free = line.available();
        }
        if (free < bytes || line.write(output, 0, bytes) != bytes)
            throw new IllegalStateException("Audio device rejected packet");
        submitted += bytes;
        queued = playing ? capacity - free + bytes : queued + bytes;
        if (!playing && queued * 1000 >= START_MS * bytesPerSecond) {
            line.start();
            playing = true;
        }
        correction = playing ? correctionFor(queued * 1000 / bytesPerSecond) : 0;
    }

    // Ignore normal mixer granularity. Outside that range, ease the producer
    // back to the audio clock without changing the pitch of the samples.
    static long correctionFor(int bufferedMs) {
        int offset = bufferedMs - Math.clamp(bufferedMs, 90, 110);
        return Math.clamp(offset * 20_000L, -500_000L, 500_000L);
    }

    private void resetQueue() {
        if (playing) line.stop();
        line.flush();
        queued = 0;
        playing = false;
        correction = 0;
    }

    synchronized void flush() {
        if (line == null) return;
        resampler.reset();
        try {
            resetQueue();
        } catch (RuntimeException | LinkageError deviceLost) {
            close();
        }
    }

    @Override public synchronized void close() {
        if (line == null) return;
        try {
            line.close();
        } catch (RuntimeException | LinkageError ignored) {
            // A disconnected audio device must not interrupt game shutdown.
        } finally {
            line = null;
            correction = 0;
        }
    }

    /** A short windowed-sinc low-pass filter with fractional delay and exact clock ratio. */
    static final class Resampler {
        static final int SKIP = Integer.MIN_VALUE;
        private static final int TAPS = 32;
        private static final int PHASES = 256;
        private final float[] kernel = new float[TAPS * PHASES];
        private final int[] history = new int[TAPS];
        private final int rate;
        private int head;
        private int phase;

        Resampler(int rate) {
            this.rate = rate;
            // Leave a transition band below output Nyquist to suppress aliasing.
            double cutoff = 0.82 * rate / INPUT_RATE;
            for (int p = 0; p < PHASES; p++) {
                float sum = 0;
                for (int j = 0; j < TAPS; j++) {
                    double x = j - TAPS / 2 + (double) p / PHASES;
                    double sinc = x == 0 ? cutoff : Math.sin(Math.PI * x * cutoff) / (Math.PI * x);
                    double window = 0.5 + 0.5 * Math.cos(2 * Math.PI * x / TAPS);
                    kernel[p * TAPS + j] = (float) (sinc * window);
                    sum += kernel[p * TAPS + j];
                }
                for (int j = 0; j < TAPS; j++) kernel[p * TAPS + j] /= sum;
            }
        }

        int accept(int input) {
            head = (head - 1) & (TAPS - 1);
            history[head] = input;
            // Keep the next output timestamp across packets. Both output rates
            // are lower than the input rate, so each input yields at most one sample.
            if (phase >= rate) {
                phase -= rate;
                return SKIP;
            }
            int base = (phase * PHASES / rate) * TAPS;
            phase += INPUT_RATE - rate;
            float sample = 0;
            for (int j = 0; j < TAPS; j++) {
                sample += history[(head + j) & (TAPS - 1)] * kernel[base + j];
            }
            return Math.clamp(Math.round(sample), Short.MIN_VALUE, Short.MAX_VALUE);
        }

        void reset() {
            Arrays.fill(history, 0);
            phase = head = 0;
        }
    }
}
