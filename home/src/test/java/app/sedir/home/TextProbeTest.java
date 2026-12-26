package app.sedir.home;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import android.graphics.Paint;

import org.junit.Test;

public class TextProbeTest {
    @Test public void boxFollowsTheAlignment() {
        assertArrayEquals(new float[]{100, 70, 300, 105}, TextProbe.box(100, 100, 200, Paint.Align.LEFT, -30, 5), 0.01f);
        assertArrayEquals(new float[]{0, 70, 200, 105}, TextProbe.box(100, 100, 200, Paint.Align.CENTER, -30, 5), 0.01f);
        assertArrayEquals(new float[]{-100, 70, 100, 105}, TextProbe.box(100, 100, 200, Paint.Align.RIGHT, -30, 5), 0.01f);
    }

    @Test
    public void coveredShareCountsTheOverlap() {
        assertEquals(1f, TextProbe.coveredShare(10, 10, 20, 20, 0, 0, 100, 100), 1e-6);   // fully under the window
        assertEquals(0f, TextProbe.coveredShare(10, 10, 20, 20, 30, 30, 100, 100), 1e-6); // beside it
        assertEquals(.4f, TextProbe.coveredShare(0, 0, 10, 10, 6, 0, 100, 100), 1e-6);    // its right 40 %
        assertEquals(0f, TextProbe.coveredShare(5, 5, 5, 9, 0, 0, 100, 100), 1e-6);       // empty box
    }
}
