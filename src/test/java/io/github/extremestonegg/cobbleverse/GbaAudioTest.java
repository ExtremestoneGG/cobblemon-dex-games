package io.github.extremestonegg.cobbleverse;

/** Standalone Java 21 check. The device test sends silence only. */
public final class GbaAudioTest {
    public static void main(String[] args) throws InterruptedException {
        if (GbaAudio.correctionFor(50) != -500_000 || GbaAudio.correctionFor(140) != 500_000 ||
                GbaAudio.correctionFor(90) != 0 || GbaAudio.correctionFor(110) != 0)
            throw new AssertionError("Audio timing adjustment");
        for (int rate : new int[]{48_000, 44_100}) {
            double pass = rms(rate, 1000);
            double stop = rms(rate, 30_000);
            if (Math.abs(pass - 7071) > 30 || stop > 20) {
                throw new AssertionError("Unexpected filter response: " + pass + ", " + stop);
            }
            System.out.printf("%d Hz: 1 kHz RMS %.2f, 30 kHz RMS %.2f%n", rate, pass, stop);
        }
        GbaAudio audio = new GbaAudio();
        try (audio) {
            boolean opened = audio.available();
            byte[] silence = new byte[2048]; // exactly 1/64 second
            long start = System.nanoTime();
            for (int i = 0; i < 64; i++) {
                long due = start + i * 15_625_000L;
                long wait = due - System.nanoTime();
                if (wait > 0) java.util.concurrent.locks.LockSupport.parkNanos(wait);
                if (i == 25) Thread.sleep(35);
                audio.play(silence, silence.length);
            }
            long elapsedMs = (System.nanoTime() - start) / 1_000_000;
            if (opened && audio.submittedFrames() != 48_000 && audio.submittedFrames() != 44_100)
                throw new AssertionError("Dropped PCM samples");
            audio.flush();
            for (int i = 0; i < 7; i++) audio.play(silence, silence.length);
            if (opened && !audio.available()) throw new AssertionError("Device lost");
            System.out.printf("Device opened: %s, 1 s silent test in %d ms, %d recoveries%n",
                    opened, elapsedMs, audio.recoveries());
        }
        if (audio.available()) throw new AssertionError("Device still open");
    }

    private static double rms(int rate, int hz) {
        GbaAudio.Resampler converter = new GbaAudio.Resampler(rate);
        int count = 0;
        double energy = 0;
        for (int i = 0; i < 65_536; i++) {
            int input = (int) Math.round(10_000 * Math.sin(2 * Math.PI * i * hz / 65_536));
            int sample = converter.accept(input);
            if (sample == GbaAudio.Resampler.SKIP) continue;
            if (count++ >= 50) energy += (double) sample * sample;
        }
        if (count != rate) throw new AssertionError("Output length " + count);
        converter.reset();
        if (converter.accept(0) != 0) throw new AssertionError("Pause left stale samples");
        return Math.sqrt(energy / (count - 50));
    }
}
