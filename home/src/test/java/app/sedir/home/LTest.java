package app.sedir.home;

import java.util.Collections;
import java.util.Locale;
import java.util.Map;
import org.junit.*;
import static org.junit.Assert.*;

public class LTest {
    private Locale saved;

    @Before public void keep() { saved = Locale.getDefault(); }
    @After public void restore() { Locale.setDefault(saved); }

    @Test public void turkishAndEnglishAsBefore() {
        Locale.setDefault(new Locale("tr", "TR"));
        assertEquals("Saat", L.t("Saat", "Clock"));
        Locale.setDefault(Locale.US);
        assertEquals("Clock", L.t("Saat", "Clock"));
    }

    @Test public void otherLanguagesUseTheirTableAndFallBackToEnglish() {
        L.use("de", Collections.singletonMap("Clock", "Uhr"));
        Locale.setDefault(Locale.GERMANY);
        assertEquals("Uhr", L.t("Saat", "Clock"));
        assertEquals("Date", L.t("Tarih", "Date"));   // not in the table yet
        assertEquals(Locale.GERMANY, L.locale());
        L.use("xx", Collections.emptyMap());
        Locale.setDefault(new Locale("xx"));
        assertEquals("Clock", L.t("Saat", "Clock"));
        assertEquals(Locale.UK, L.locale());   // no table: dates stay English like the words
    }

    @Test public void tableFileSkipsBlanks() {
        Map<String, String> m = L.parse("{\"Clock\":\"Uhr\",\"Date\":\"  \",\"Size\":3}");
        assertEquals(Collections.singletonMap("Clock", "Uhr"), m);
        assertTrue(L.parse("not json").isEmpty());
    }
}
