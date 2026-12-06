package app.sedir.home;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class CastLinkTest {
    @Test public void smallImagesAreDecodedAtFullSize() {
        assertEquals(1, CastLink.Art.sampleSize(480, 270, 960, 600));
        assertEquals(1, CastLink.Art.sampleSize(960, 600, 960, 600));
    }

    @Test public void tallPostersAreHalvedUntilTheyFit() {
        assertEquals(2, CastLink.Art.sampleSize(800, 1200, 960, 600));
        assertEquals(4, CastLink.Art.sampleSize(1000, 1500, 960, 600));
        assertEquals(2, CastLink.Art.sampleSize(400, 601, 960, 600));
    }

    @Test public void wideImagesAreBoundByWidth() {
        assertEquals(2, CastLink.Art.sampleSize(1920, 1080 / 2, 960, 600));
        assertEquals(4, CastLink.Art.sampleSize(3840, 400, 960, 600));
    }

    @Test public void unknownBoundsDecodeAsIs() {
        assertEquals(1, CastLink.Art.sampleSize(0, 0, 960, 600));
        assertEquals(1, CastLink.Art.sampleSize(-1, -1, 960, 600));
    }
}
