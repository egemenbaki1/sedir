package app.sedir.home;

import static org.junit.Assert.assertArrayEquals;

import android.graphics.Paint;

import org.junit.Test;

public class TextProbeTest {
    @Test public void boxFollowsTheAlignment() {
        assertArrayEquals(new float[]{100, 70, 300, 105}, TextProbe.box(100, 100, 200, Paint.Align.LEFT, -30, 5), 0.01f);
        assertArrayEquals(new float[]{0, 70, 200, 105}, TextProbe.box(100, 100, 200, Paint.Align.CENTER, -30, 5), 0.01f);
        assertArrayEquals(new float[]{-100, 70, 100, 105}, TextProbe.box(100, 100, 200, Paint.Align.RIGHT, -30, 5), 0.01f);
    }
}
