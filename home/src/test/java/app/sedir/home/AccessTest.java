package app.sedir.home;

import static org.junit.Assert.*;

import org.junit.Test;

public class AccessTest {
    @Test public void whereAmIReadsTimeDateAndWeatherWithoutSymbols() {
        String s = Access.whereAmI(null, "11° Bulutlu · Alaşehir");
        assertTrue(s, s.matches(".*\\d\\d:\\d\\d.*"));
        assertFalse(s, s.contains("·"));
        assertFalse(s, s.contains("°"));
        assertTrue(s, s.contains("11"));
    }

    @Test public void noWeatherNoWeatherSentence() {
        String s = Access.whereAmI(null, "");
        assertTrue(s.endsWith("."));
        assertTrue(s.split("\\.").length >= 2);
    }
}
