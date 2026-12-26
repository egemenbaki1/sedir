package app.sedir.home;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.util.Log;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Audio cues: a short tone on every focus move that says where on the screen the focus is, without words. Left and
 * right are heard as left and right (stereo pan), up is a higher tone and down a lower one; an arrow that finds no more
 * items gives a low double knock. For someone with low vision who finds the spoken guide too much.
 */
final class Cue {
    private Cue() { }

    static final int RATE = 22050;
    private static final ExecutorService ONE = Executors.newSingleThreadExecutor();

    /** {frequency Hz, left gain, right gain} for a focus at (x, y), each 0..1 across the screen. */
    static float[] params(float x, float y) {
        x = Math.max(0f, Math.min(1f, x));
        y = Math.max(0f, Math.min(1f, y));
        float freq = 1320f - 770f * y;   // top 1320 Hz, bottom 550 Hz: about an octave and a half
        double a = x * Math.PI / 2;   // equal-power pan
        return new float[]{freq, (float) Math.cos(a), (float) Math.sin(a)};
    }

    /** A focus at (x, y) on the screen. */
    static void at(float x, float y) {
        float[] p = params(x, y);
        Log.d(Access.TAG, String.format(java.util.Locale.ROOT, "cue %.0f Hz L%.2f R%.2f", p[0], p[1], p[2]));
        play(tone(p[0], p[1], p[2], 45, 0), 45);
    }

    /** No more items that way. */
    static void edge() {
        Log.d(Access.TAG, "cue edge");
        play(tone(190f, .8f, .8f, 40, 70), 150);
    }

    /** A 16-bit stereo sine of ms milliseconds with soft ends; repeated once after gapMs when gapMs > 0. */
    static short[] tone(float freq, float left, float right, int ms, int gapMs) {
        int n = RATE * ms / 1000, gap = RATE * gapMs / 1000, total = gapMs > 0 ? 2 * n + gap : n;
        short[] pcm = new short[total * 2];
        int fade = Math.max(1, RATE * 6 / 1000);
        for (int i = 0; i < total; i++) {
            int k = i < n ? i : i >= n + gap ? i - n - gap : -1;
            if (k < 0) continue;
            float env = Math.min(1f, Math.min(k, n - 1 - k) / (float) fade);
            double s = Math.sin(2 * Math.PI * freq * k / RATE) * env * .35 * Short.MAX_VALUE;
            pcm[2 * i] = (short) (s * left);
            pcm[2 * i + 1] = (short) (s * right);
        }
        return pcm;
    }

    private static void play(short[] pcm, int ms) {
        ONE.execute(() -> {
            AudioTrack t = null;
            try {
                t = new AudioTrack.Builder()
                        .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                        .setAudioFormat(new AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
                        .setBufferSizeInBytes(pcm.length * 2).setTransferMode(AudioTrack.MODE_STATIC).build();
                int w = t.write(pcm, 0, pcm.length);
                t.play();
                Log.d(Access.TAG, "cue played " + w + " samples");
                Thread.sleep(ms + 60L);
            } catch (Exception e) {
                Log.w(Access.TAG, "cue", e);
            } finally {
                if (t != null) try { t.release(); } catch (Exception ignored) { }
            }
        });
    }
}
