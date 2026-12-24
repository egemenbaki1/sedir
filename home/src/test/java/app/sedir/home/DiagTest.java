package app.sedir.home;

import static org.junit.Assert.*;

import java.nio.charset.StandardCharsets;
import org.junit.Test;

public class DiagTest {
    @Test public void reasonNames() {
        assertEquals("low-memory", Diag.reasonName(3));
        assertEquals("anr", Diag.reasonName(6));
        assertEquals("crash", Diag.reasonName(4));
        assertEquals("unknown", Diag.reasonName(99));
    }

    @Test public void trimKeepsShortText() {
        assertEquals("abc", Diag.trim("abc", 3));
        assertEquals("ab…", Diag.trim("abcd", 3));
        assertEquals("", Diag.trim(null, 5));
    }

    @Test public void qrTextFitsAndCutsAtLine() {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 200; i++) b.append("satır ").append(i).append(" çğüşöı\n");
        String q = Diag.forQr(b.toString());
        assertTrue(q.getBytes(StandardCharsets.UTF_8).length <= Diag.QR_MAX);
        assertTrue(q.endsWith("\n…"));
    }

    @Test public void shortReportUnchanged() {
        assertEquals("Sedir 1\nAndroid 14\n", Diag.forQr("Sedir 1\nAndroid 14\n"));
    }

    @Test public void neverSplitsSurrogates() {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 600; i++) b.append("😀");
        String q = Diag.trimBytes(b.toString(), 100);
        assertTrue(q.getBytes(StandardCharsets.UTF_8).length <= 100);
        assertFalse(Character.isHighSurrogate(q.charAt(q.length() - 2)));
    }
}
