package app.sedir.home;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Disko's pure maths: the floor geometry, the focus light, the beat's colour steps (no flashing) and the ball loop. */
public class DiskoTest {
    @Test public void floorMeetsTheWallAt566AndAppsSitOnTheFrontRow() {
        assertEquals(565.6f, Disko.BACK, .1f);
        float[] xs = {506, 733, 960, 1187, 1414};
        int[] cols = Disko.appCols(5);
        assertArrayEquals(new int[]{-2, -1, 0, 1, 2}, cols);
        for (int i = 0; i < 5; i++) assertEquals(xs[i], Disko.tileCx(0, cols[i]), 1f);
        float[] q = Disko.tileQuad(0, 0);
        assertEquals(905f, q[1], 6f);            // the front edge sits on the chrome lip
        assertTrue(q[5] < q[1]);                  // the back edge is higher on screen
        assertArrayEquals(new int[]{-1, 0, 1}, Disko.appCols(3));
        assertArrayEquals(new int[]{0}, Disko.appCols(1));
    }

    @Test public void diagonalStripesUseAllFourColours() {
        boolean[] seen = new boolean[4];
        for (int r = 0; r < Disko.ROWS; r++) for (int c = Disko.C0; c <= Disko.C1; c++) seen[Disko.baseColor(r, c)] = true;
        for (boolean s : seen) assertTrue(s);
        assertEquals((Disko.baseColor(0, 0) + 3) % 4, Disko.baseColor(1, 0));
    }

    @Test public void focusedTileBurnsGoldAndLeaksIntoNeighbours() {
        float[] o = new float[2];
        Disko.target(0, 1, false, false, Disko.ZONE_APPS, 1, -2, 2, 0, o);
        assertEquals(1f, o[0], 1e-6);
        assertEquals(-1f, o[1], 1e-6);   // gold, whatever the variant
        Disko.target(0, 2, false, false, Disko.ZONE_APPS, 1, -2, 2, 0, o);
        assertEquals(.56f, o[0], 1e-6);
        Disko.target(1, 1, false, false, Disko.ZONE_APPS, 1, -2, 2, 0, o);
        assertEquals(.56f, o[0], 1e-6);
        Disko.target(1, 2, false, false, Disko.ZONE_APPS, 1, -2, 2, 0, o);
        assertEquals(.42f, o[0], 1e-6);
        Disko.target(2, 5, false, false, Disko.ZONE_APPS, 1, -2, 2, 0, o);
        assertEquals(.3f, o[0], 1e-6);   // calm
        // night: the floor dims to .16, the focused tile stays at .85
        Disko.target(0, 1, false, true, Disko.ZONE_APPS, 1, -2, 2, 0, o);
        assertEquals(.85f, o[0], 1e-6);
        Disko.target(2, 5, false, true, Disko.ZONE_APPS, 1, -2, 2, 0, o);
        assertEquals(.16f, o[0], 1e-6);
        // in the dock the front row dims to 80 % and nothing is gold
        Disko.target(0, 1, false, false, Disko.ZONE_DOCK, 1, -2, 2, 0, o);
        assertTrue(o[1] >= 0);
        assertEquals(Math.min(.3f + .08f, .46f) * .8f, o[0], 1e-6);
    }

    @Test public void beatChangesEachTileAboutOncePerSecondWithoutFlashing() {
        int beats = 236;   // two minutes at 118 BPM
        for (int r = 0; r < Disko.ROWS; r++) for (int c = Disko.C0; c <= Disko.C1; c++) {
            int changes = 0, prev = Disko.beatColor(Disko.baseColor(r, c), c, r, 0);
            float[] o = new float[2];
            for (int b = 1; b <= beats; b++) {
                int now = Disko.beatColor(Disko.baseColor(r, c), c, r, b);
                if (now != prev) changes++;
                prev = now;
                Disko.target(r, c, true, false, Disko.ZONE_OTHER, 0, -2, 2, b, o);
                assertTrue(o[0] >= .4f && o[0] <= .52f);   // brightness only between .40 and .52
            }
            float perSecond = changes / (beats * 60f / Disko.BPM);
            assertTrue("tile " + r + "," + c + " " + perSecond, perSecond > .8f && perSecond < 1.2f);
            assertTrue(perSecond < 3f);   // eye safety: well under 3 changes a second
        }
        // on every beat half the floor moves
        int moved = 0;
        for (int r = 0; r < Disko.ROWS; r++) for (int c = Disko.C0; c <= Disko.C1; c++)
            if (Disko.beatColor(0, c, r, 6) != Disko.beatColor(0, c, r, 7)) moved++;
        assertEquals(Disko.TILE_N, moved * 2, 1);
    }

    @Test public void ballLoopIsOneFacetColumnOf24Frames() {
        double col = Math.PI * 2 / Disko.BALL_FACETS;
        assertEquals(0, Disko.ballFrame(0));
        assertEquals(12, Disko.ballFrame(col * .5 + 1e-9));
        assertEquals(23, Disko.ballFrame(col * .999));
        assertEquals(0, Disko.ballFrame(col * 3));   // the loop closes on every column
        assertEquals(0, Disko.ballFrame(-col));
        // at 0.4 rev/min the frame changes about 5.4 times a second
        double framesPerSecond = .4 / 60.0 * Disko.BALL_FACETS * Disko.BALL_FRAMES;
        assertEquals(5.44, framesPerSecond, .05);
        assertEquals(.4f, Disko.rpm(false, false), 0);
        assertEquals(.55f, Disko.rpm(true, false), 0);
        assertEquals(.25f, Disko.rpm(false, true), 0);
    }

    @Test public void lightDotsSlideAcrossAndNightStartsAtMidnight() {
        assertEquals(-240f, Disko.spotX(0, 0), 1e-3);
        assertEquals(960f, Disko.spotX(Math.PI, 0), 1e-3);
        assertEquals(Disko.spotX(1, 0), Disko.spotX(1, Math.PI * 2), 1e-3);
        assertTrue(Disko.nightHour(0) && Disko.nightHour(5));
        assertTrue(!Disko.nightHour(6) && !Disko.nightHour(23));
    }
}
