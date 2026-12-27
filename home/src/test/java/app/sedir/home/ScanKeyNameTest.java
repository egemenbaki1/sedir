package app.sedir.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ScanKeyNameTest {
    @Test public void aCapitalIsSaidAsOne() {
        assertEquals("a", ScanKeys.keyName("a", false, "A"));
        assertTrue(ScanKeys.keyName("i", true, "İ").endsWith("İ"));
        assertTrue(ScanKeys.keyName("i", true, "İ").length() > 2);   // "büyük İ" / "capital İ", never the bare letter
    }
}
