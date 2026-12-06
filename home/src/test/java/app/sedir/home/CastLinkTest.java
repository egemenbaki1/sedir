package app.sedir.home;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class CastLinkTest {
    @Test public void imagesUpToTheMaxWidthAreDecodedAtFullSize() {
        assertEquals(1, CastLink.Art.sampleSize(480, 960));
        assertEquals(1, CastLink.Art.sampleSize(960, 960));
    }

    @Test public void tallPostersKeepTheirWidth() {
        // a 480x720 poster is cropped into a landscape card: halving it would blur it
        assertEquals(1, CastLink.Art.sampleSize(480, 960));
        assertEquals(1, CastLink.Art.sampleSize(959, 960));
    }

    @Test public void wideImagesAreHalvedUntilTheyFit() {
        assertEquals(2, CastLink.Art.sampleSize(961, 960));
        assertEquals(2, CastLink.Art.sampleSize(1920, 960));
        assertEquals(4, CastLink.Art.sampleSize(3840, 960));
    }

    @Test public void unknownBoundsDecodeAsIs() {
        assertEquals(1, CastLink.Art.sampleSize(0, 960));
        assertEquals(1, CastLink.Art.sampleSize(-1, 960));
    }
}
