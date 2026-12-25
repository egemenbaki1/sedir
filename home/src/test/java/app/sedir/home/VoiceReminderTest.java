package app.sedir.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class VoiceReminderTest {
    private static String r(String said, int h, int m) {
        VoiceReminder v = VoiceReminder.parse(said, h, m);
        return v == null ? null : String.format("%02d:%02d %x %s", v.hour, v.minute, v.days, v.text);
    }

    @Test public void asksOnlyWhenRemindIsSaid() {
        assertTrue(VoiceReminder.asks("saat 9'da ilacımı hatırlat"));
        assertTrue(VoiceReminder.asks("Bana su içmeyi hatırlatır mısın"));
        assertFalse(VoiceReminder.asks("saat kaç"));
        assertFalse(VoiceReminder.asks("youtube aç"));
    }

    @Test public void clockTimes() {
        assertEquals("09:00 0 İlaç zamanı", r("saat 9'da ilacımı hatırlat", 7, 0));
        assertEquals("21:00 0 İlaç zamanı", r("saat 9'da ilacımı hatırlat", 10, 0));       // once, 9 has passed: tonight
        assertEquals("20:30 7f Su içme zamanı", r("her gün akşam 8 buçukta su içmeyi hatırlat", 10, 0));
        assertEquals("21:30 7f Su içme zamanı", r("Her gün 21.30'da su içmemi hatırlat", 10, 0));
        assertEquals("09:00 7f İlaç zamanı", r("her gün saat 9 ilaç hatırlat", 10, 0));    // every day, no period: as said
        assertEquals("23:00 0 Hatırlatma", r("gece 11'de hatırlat", 10, 0));
        assertEquals("08:15 1f Yemek zamanı", r("hafta içi sabah 8:15'te yemeği hatırlat", 10, 0));
        assertEquals("15:00 0 Randevu var", r("öğleden sonra 3'te randevumu hatırlat", 10, 0));
        assertEquals("12:00 0 Hatırlatma", r("öğlen hatırlat", 10, 0));
        assertEquals("09:00 0 İlaç zamanı", r("dokuzda ilaç hatırlat", 7, 0));
    }

    @Test public void later() {
        assertEquals("10:10 0 İlaç zamanı", r("10 dakika sonra ilacı hatırlat", 10, 0));
        assertEquals("23:45 0 Hatırlatma", r("yarım saat sonra hatırlat", 23, 15));
        assertEquals("00:15 0 Hatırlatma", r("1 saat sonra hatırlat", 23, 15));
    }

    @Test public void ownWordsKeepTheirLetters() {
        assertEquals("19:00 0 Çöpü çıkar", r("akşam 7'de çöpü çıkar diye hatırlat", 10, 0));
        assertEquals("04:28 0 Çöpü çıkar", r("2 dakika sonra çöpü çıkarmayı hatırlat", 4, 26));
        assertEquals("17:00 0 Annemi ara", r("saat 5'te annemi aramayı hatırlat", 10, 0));
        assertEquals("18:00 0 Annemi ara", r("saat 18'de annemi ara hatırlat", 10, 0));
    }

    @Test public void noTimeOrTomorrowIsNotGuessed() {
        assertNull(r("ilacımı hatırlat", 10, 0));
        assertNull(r("yarın saat 9'da ilaç hatırlat", 10, 0));
        assertNull(r("saat 25'te hatırlat", 10, 0));
    }
}
