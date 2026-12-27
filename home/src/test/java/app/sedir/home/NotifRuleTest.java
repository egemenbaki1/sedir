package app.sedir.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class NotifRuleTest {
    private static final String OWN = "app.sedir.home";

    @Test public void messagesAreKept() {
        assertTrue(NotifRule.keep(false, false, "com.whatsapp", OWN, "Ayşe", "msg"));
        assertTrue(NotifRule.keep(false, false, "com.x", OWN, "Yeni bölüm", null));
    }

    @Test public void statusAndOwnAreDropped() {
        assertFalse(NotifRule.keep(true, false, "com.x", OWN, "İndiriliyor", null));   // ongoing
        assertFalse(NotifRule.keep(false, true, "com.x", OWN, "3 mesaj", null));      // group summary
        assertFalse(NotifRule.keep(false, false, OWN, OWN, "Sedir", null));
        assertFalse(NotifRule.keep(false, false, "com.x", OWN, "  ", null));
        assertFalse(NotifRule.keep(false, false, "com.x", OWN, "Çalıyor", "transport"));
    }

    @Test public void ageReads() {
        assertEquals("şimdi", NotifRule.age(1000, 30_000, true));
        assertEquals("5 dk", NotifRule.age(0, 5 * 60_000L, true));
        assertEquals("3 h", NotifRule.age(0, 3 * 3_600_000L, false));
        assertEquals("2 gün", NotifRule.age(0, 2 * 86_400_000L, true));
    }

    @Test public void spokenSaysAppAndTitleOnly() {
        org.junit.Assert.assertEquals("Yeni bildirim, WhatsApp: Ayşe", NotifRule.spoken("WhatsApp", "Ayşe", true));
        org.junit.Assert.assertEquals("New notification, Mail", NotifRule.spoken("Mail", "Mail", false));
        org.junit.Assert.assertEquals("Yeni bildirim, Takvim", NotifRule.spoken("Takvim", "  ", true));
        org.junit.Assert.assertTrue(NotifRule.spoken("X", new String(new char[200]).replace('\0', 'a'), true).length() < 110);
    }

    @Test public void speakNowOnlyWhenNothingStandsAgainst() {
        assertTrue(NotifRule.speakNow(14, false, false, false, false, false, false));
        assertFalse(NotifRule.speakNow(3, false, false, false, false, false, false));    // night
        assertFalse(NotifRule.speakNow(22, false, false, false, false, false, false));
        assertFalse(NotifRule.speakNow(14, true, false, false, false, false, false));    // Do Not Disturb
        assertFalse(NotifRule.speakNow(14, false, true, false, false, false, false));    // quiet channel
        assertFalse(NotifRule.speakNow(14, false, false, true, false, false, false));    // progress-style update
        assertFalse(NotifRule.speakNow(14, false, false, false, true, false, false));    // something playing
        assertFalse(NotifRule.speakNow(14, false, false, false, false, true, false));    // sleep question, screensaver
        assertFalse(NotifRule.speakNow(14, false, false, false, false, false, true));    // kids mode
    }

    @Test public void moreLine() {
        assertEquals("Bir bildirim daha", NotifRule.more(1, true));
        assertEquals("4 bildirim daha", NotifRule.more(4, true));
        assertEquals("4 more notifications", NotifRule.more(4, false));
    }
}
