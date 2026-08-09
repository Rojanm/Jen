import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;

/**
 * Generates short, low-latency retro sound effects entirely in code
 * (square waves) using javax.sound.sampled — no external audio assets
 * required. Every clip plays on its own daemon thread so it never
 * blocks the game loop.
 */
public class SoundManager {

    private static final float SAMPLE_RATE = 44100f;

    public void playTick() {
        playToneAsync(440, 40, 0.5);
    }

    public void playBlip() {
        playToneAsync(330, 40, 0.5);
    }

    public void playBeep() {
        playToneAsync(880, 120, 0.6);
    }

    public void playClick() {
        playToneAsync(600, 30, 0.4);
    }

    public void playReadyTone() {
        new Thread(() -> {
            playTone(523, 90, 0.5);
            playTone(659, 90, 0.5);
            playTone(784, 140, 0.5);
        }, "ready-tone").start();
    }

    public void playGameOver() {
        new Thread(() -> {
            playTone(392, 130, 0.5);
            playTone(330, 130, 0.5);
            playTone(262, 260, 0.5);
        }, "game-over-tone").start();
    }

    private void playToneAsync(int freqHz, int durationMs, double volume) {
        new Thread(() -> playTone(freqHz, durationMs, volume), "sfx").start();
    }

    private void playTone(int freqHz, int durationMs, double volume) {
        try {
            AudioFormat format = new AudioFormat(SAMPLE_RATE, 8, 1, true, false);
            SourceDataLine line = AudioSystem.getSourceDataLine(format);
            line.open(format, 4096);
            line.start();

            int numSamples = (int) (SAMPLE_RATE * durationMs / 1000.0);
            byte[] buffer = new byte[numSamples];
            for (int i = 0; i < numSamples; i++) {
                double period = SAMPLE_RATE / freqHz;
                // Simple square wave, cheaper and more "retro" than a sine wave.
                double cyclePos = (i % period) / period;
                double sample = cyclePos < 0.5 ? 1.0 : -1.0;

                // Fade the tail out to avoid an audible click at the end.
                double fadeStart = numSamples * 0.8;
                double envelope = i > fadeStart ? (numSamples - i) / (numSamples - fadeStart) : 1.0;

                buffer[i] = (byte) (sample * volume * envelope * 100);
            }

            line.write(buffer, 0, buffer.length);
            line.drain();
            line.close();
        } catch (Exception e) {
            // Audio device unavailable (e.g. headless environment) — fail silently.
        }
    }
}
