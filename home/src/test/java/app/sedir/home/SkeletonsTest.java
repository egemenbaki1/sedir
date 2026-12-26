package app.sedir.home;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class SkeletonsTest {
    @Test public void nearestInNextRow() {
        assertEquals(1, Skeletons.nearest(new float[]{100, 500, 900}, 480));
        assertEquals(0, Skeletons.nearest(new float[]{100, 500, 900}, -50));
        assertEquals(2, Skeletons.nearest(new float[]{100, 500, 900}, 5000));
        assertEquals(-1, Skeletons.nearest(new float[]{}, 10));
    }

    @Test public void placeCentresTheFocusPoint() {
        ThemePack.Background b = new ThemePack.Background();
        // 16:9 media on a 16:9 screen, scale 1, focus at the centre: fills the screen exactly
        float[] r = Skeletons.place(1920, 1080, 1920, 1080, b);
        assertEquals(0, r[0], .01); assertEquals(0, r[1], .01); assertEquals(1920, r[2], .01); assertEquals(1080, r[3], .01);
        // focusY .537 moves the media up by 40 px; the gap below shows the background colour
        b.focusY = .537f;
        r = Skeletons.place(1920, 1080, 1920, 1080, b);
        assertEquals(-40, r[1], .5);
        // a wider-than-screen video is scaled to cover the height
        b.focusY = .5f;
        r = Skeletons.place(1920, 1080, 3840, 1080, b);
        assertEquals(3840, r[2], .01); assertEquals(1080, r[3], .01); assertEquals(-960, r[0], .01);
    }

    @Test public void shortcutsResolveSkipsUnknownAndUnavailable() {
        java.util.List<Features.F> all = java.util.Arrays.asList(
                new Features.F("light", 0, "Işık", "Light", () -> false, null),
                new Features.F("dim", 0, "Ekran", "Screen", () -> true, null));
        java.util.List<Features.F> got = Features.resolve(all, java.util.Arrays.asList("light", "x", "dim"));
        assertEquals(1, got.size());
        assertEquals("dim", got.get(0).id);
        assertEquals(0, Features.resolve(all, java.util.Collections.emptyList()).size());
        assertEquals(java.util.Arrays.asList("dim", "sleep"), Features.parseIds(" dim, ,sleep "));
    }

    @Test public void panoWindowFillsTheMusicTileAt16by9() {
        int[] t = Skeletons.zone("pano", "tile-4");
        org.junit.Assert.assertArrayEquals(new int[]{138, 464, 444, 250}, Skeletons.fitIn(t));
        org.junit.Assert.assertArrayEquals(new int[]{0, 10, 160, 90}, Skeletons.fitIn(new int[]{0, 0, 160, 110}));
    }
}
