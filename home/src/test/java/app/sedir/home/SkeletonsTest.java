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

    /**
     * Wherever a theme's media covers the screen as placed, its video (and poster) placed over the edges reach far
     * enough past every edge to slide by the parallax without a gap.
     */
    @Test public void placeOverCoversTheScreenWithRoomToSlide() {
        int over = 22;
        float far = 18f;   // ArtHud.Depth.FAR, horizontal; vertical is 60 % of it
        float[][] media = {{1920, 1080}, {3840, 2160}, {1080, 1920}, {2560, 1080}, {1440, 1080}};
        float[] scales = {1f, 1.15f};
        float[] focus = {0f, .4f, .464f, .5f, .6f, 1f};
        int covered = 0;
        for (float[] m : media) for (float sc : scales) for (float fx : focus) for (float fy : focus) {
            ThemePack.Background b = new ThemePack.Background();
            b.scale = sc; b.focusX = fx; b.focusY = fy;
            float[] plain = Skeletons.place(1920, 1080, (int) m[0], (int) m[1], b);
            if (plain[0] > 0 || plain[1] > 0 || plain[0] + plain[2] < 1920 || plain[1] + plain[3] < 1080) continue;   // an edge shows anyway
            covered++;
            float[] r = Skeletons.placeOver(1920, 1080, (int) m[0], (int) m[1], b, over);
            String at = m[0] + "x" + m[1] + " s" + sc + " f" + fx + "," + fy + ": " + java.util.Arrays.toString(r);
            org.junit.Assert.assertTrue(at, r[0] + far <= 0 && r[0] + r[2] - far >= 1920);
            org.junit.Assert.assertTrue(at, r[1] + far * .6f <= 0 && r[1] + r[3] - far * .6f >= 1080);
        }
        org.junit.Assert.assertTrue("cases where the plain placement covers: " + covered, covered >= 20);
        // exact: 16:9 at scale 1 is enlarged evenly (2.3 %), centred, 22 px past the sides and 12.4 past top and bottom
        float[] r = Skeletons.placeOver(1920, 1080, 1920, 1080, new ThemePack.Background(), over);
        assertEquals(-22f, r[0], .5f);
        assertEquals(1964f, r[2], .5f);
        assertEquals(1105f, r[3], 1f);
        assertEquals(1080 / 2f, r[1] + r[3] / 2f, .01f);   // still centred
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
