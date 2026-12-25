package app.sedir.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class VoiceReminderTest {
    private static String r(String said, int h, int m) {
        VoiceReminder v = VoiceReminder.parse(said, h, m);
        if (v.problem == VoiceReminder.NO_TIME) return "NO_TIME";
        if (v.problem == VoiceReminder.OTHER_DAY) return "OTHER_DAY";
        if (v.problem == VoiceReminder.UNSURE) return "UNSURE";
        return String.format("%02d:%02d %x %s", v.hour, v.minute, v.days, v.text);
    }

    @Test public void asksOnlyWhenRemindIsSaid() {
        assertTrue(VoiceReminder.asks("saat 9'da ilacımı hatırlat"));
        assertTrue(VoiceReminder.asks("Bana su içmeyi hatırlatır mısın"));
        assertTrue(VoiceReminder.asks("saat 9'da hatırlatma kur"));
        assertTrue(VoiceReminder.asks("remind me in 10 minutes"));
        assertFalse(VoiceReminder.asks("saat kaç"));
        assertFalse(VoiceReminder.asks("youtube aç"));
        assertFalse(VoiceReminder.asks("Hatırlatma filmi"));
        assertFalse(VoiceReminder.asks("Bana Hatırlat şarkısı"));
        assertFalse(VoiceReminder.asks("seni hatırlatan şarkılar"));
        assertFalse(VoiceReminder.asks("hatırlat beni şarkısını aç"));
        assertFalse(VoiceReminder.asks("hatırlatıcıları aç"));
    }

    @Test public void clockTimes() {
        assertEquals("09:00 0 İlaç zamanı", r("saat 9'da ilacımı hatırlat", 7, 0));
        assertEquals("21:00 0 İlaç zamanı", r("saat 9'da ilacımı hatırlat", 10, 0));       // once, 9 has passed: tonight
        assertEquals("20:30 7f Su içme zamanı", r("her gün akşam 8 buçukta su içmeyi hatırlat", 10, 0));
        assertEquals("21:30 7f Su içme zamanı", r("Her gün 21.30'da su içmemi hatırlat", 10, 0));
        assertEquals("09:00 7f İlaç zamanı", r("her gün saat 9 ilaç hatırlat", 10, 0));
        assertEquals("23:00 0 Hatırlatma", r("gece 11'de hatırlat", 10, 0));
        assertEquals("08:15 1f Yemek zamanı", r("hafta içi sabah 8:15'te yemeği hatırlat", 10, 0));
        assertEquals("15:00 0 Randevu var", r("öğleden sonra 3'te randevumu hatırlat", 10, 0));
        assertEquals("12:00 0 Hatırlatma", r("öğlen hatırlat", 10, 0));
        assertEquals("09:00 0 İlaç zamanı", r("dokuzda ilaç hatırlat", 7, 0));
    }

    @Test public void noonAndEveningHours() {
        assertEquals("14:00 0 İlaç zamanı", r("öğlen 2'de ilacımı hatırlat", 10, 0));
        assertEquals("13:00 7f İlaç zamanı", r("her gün öğlen 1'de ilacımı hatırlat", 10, 0));
        assertEquals("12:00 0 İlaç zamanı", r("öğlen 12'de ilacımı hatırlat", 10, 0));
        assertEquals("00:00 0 Hatırlatma", r("akşam 12'de hatırlat", 10, 0));
        assertEquals("21:00 7f İlaç zamanı", r("her akşam 9'da ilacımı hatırlat", 10, 0));   // every evening: every day
        assertEquals("08:00 7f İlaç zamanı", r("her sabah 8'de ilacımı hatırlat", 10, 0));
    }

    @Test public void minutesAndWordNumbers() {
        assertEquals("09:15 7f İlaç zamanı", r("her gün saat 9 15'te ilacımı hatırlat", 7, 0));
        assertEquals("08:45 7f İlaç zamanı", r("her gün sabah 8 45'te ilacımı hatırlat", 7, 0));
        assertEquals("21:30 0 İlaç zamanı", r("saat dokuz otuzda ilacımı hatırlat", 10, 0));
        assertEquals("11:00 0 Hatırlatma", r("saat on birde hatırlat", 10, 0));
        assertEquals("12:00 0 Hatırlatma", r("saat on ikide hatırlat", 10, 0));
        assertEquals("UNSURE", r("saat 9 çeyrek geçe hatırlat", 7, 0));
    }

    @Test public void later() {
        assertEquals("10:10 0 İlaç zamanı", r("10 dakika sonra ilacı hatırlat", 10, 0));
        assertEquals("23:45 0 Hatırlatma", r("yarım saat sonra hatırlat", 23, 15));
        assertEquals("00:15 0 Hatırlatma", r("1 saat sonra hatırlat", 23, 15));
        assertEquals("10:45 0 Hatırlatma", r("kırk beş dakika sonra hatırlat", 10, 0));
        assertEquals("15:30 0 Hatırlatma", r("5 saat 30 dakika sonra hatırlat", 10, 0));
        assertEquals("11:30 0 Hatırlatma", r("bir buçuk saat sonra hatırlat", 10, 0));
        assertEquals("10:04 0 Hatırlatma", r("dört dakika sonra hatırlat", 10, 0));
    }

    @Test public void english() {
        assertEquals("21:00 0 Medicine time", r("remind me at 9 to take my medicine", 10, 0).replace("İlaç zamanı", "Medicine time"));
        assertEquals("10:10 0 Hatırlatma", r("remind me in 10 minutes", 10, 0).replace("Reminder", "Hatırlatma"));
    }

    @Test public void ownWordsKeepTheirLetters() {
        assertEquals("19:00 0 Çöpü çıkar", r("akşam 7'de çöpü çıkar diye hatırlat", 10, 0));
        assertEquals("04:28 0 Çöpü çıkar", r("2 dakika sonra çöpü çıkarmayı hatırlat", 4, 26));
        assertEquals("17:00 0 Annemi ara", r("saat 5'te annemi aramayı hatırlat", 10, 0));
        assertEquals("18:00 0 Ahmet'i ara", r("saat 18'de Ahmet'i ara hatırlat", 10, 0));
        assertEquals("21:00 0 Bir şey al", r("saat 9'da bir şey al hatırlat", 10, 0));
        assertEquals("09:00 7f İlaç zamanı", r("her gün saat 9'da 3 tane hapımı hatırlat", 10, 0));
        assertEquals("21:00 0 Hatırlatma", r("saat 9'da hatırlatma kur", 10, 0));
    }

    @Test public void notGuessed() {
        assertEquals("NO_TIME", r("ilacımı hatırlat", 10, 0));
        assertEquals("NO_TIME", r("", 10, 0));
        assertEquals("OTHER_DAY", r("yarın saat 9'da ilaç hatırlat", 10, 0));
        assertEquals("OTHER_DAY", r("yarına saat 9'da ilaç hatırlat", 10, 0));
        assertEquals("OTHER_DAY", r("pazartesi saat 9'da ilaç hatırlat", 10, 0));
        assertEquals("OTHER_DAY", r("haftaya saat 9'da hatırlat", 10, 0));
        assertEquals("OTHER_DAY", r("2 gün sonra hatırlat", 10, 0));
        assertEquals("OTHER_DAY", r("her pazar saat 10'da kiliseyi hatırlat", 10, 0));
        assertEquals("OTHER_DAY", r("yarından itibaren her gün saat 9'da ilaç hatırlat", 10, 0));
        assertEquals("UNSURE", r("saat 25'te hatırlat", 10, 0));
        assertEquals("UNSURE", r("saat 7 ile 8 arası hatırlat", 10, 0));
        assertEquals("UNSURE", r("sabah 6 ve akşam 6 ilacımı hatırlat", 10, 0));
    }
}
