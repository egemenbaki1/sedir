package app.sedir.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class CueTest {
    @Test public void leftIsLeftAndUpIsHigh() {
        float[] left = Cue.params(0f, .5f), right = Cue.params(1f, .5f), mid = Cue.params(.5f, .5f);
        assertTrue(left[1] > .99f && left[2] < .01f);
        assertTrue(right[2] > .99f && right[1] < .01f);
        assertEquals(mid[1], mid[2], .001f);   // the middle: both sides alike
        assertTrue(Cue.params(.5f, 0f)[0] > Cue.params(.5f, 1f)[0]);   // top higher than bottom
        assertEquals(1320f, Cue.params(2f, -1f)[0], .1f);   // off-screen values are clamped
    }

    @Test public void edgeIsTwoKnocks() {
        short[] pcm = Cue.tone(190f, .8f, .8f, 40, 70);
        int n = Cue.RATE * 40 / 1000, gap = Cue.RATE * 70 / 1000;
        assertEquals((2 * n + gap) * 2, pcm.length);
        int mid = n + gap / 2;
        assertEquals(0, pcm[2 * mid]);   // silence between the knocks
    }
}
