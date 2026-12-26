package app.sedir.home;

import static org.junit.Assert.*;

import org.junit.Test;

public class DimTest {
    @Test public void zeroIsFullyDark() {
        assertEquals(1f, Dim.alpha(0), 0f);
    }

    @Test public void otherLevelsStayReadable() {
        assertEquals(.88f * .95f, Dim.alpha(5), 1e-6f);
        assertEquals(0f, Dim.alpha(100), 0f);
    }

    @Test public void aKeyBringsBackALevelYouCanSee() {
        assertEquals(100, Dim.wakeLevel(100));
        assertEquals(60, Dim.wakeLevel(60));
        assertEquals(20, Dim.wakeLevel(5));
        assertEquals(50, Dim.wakeLevel(0));
    }
}
