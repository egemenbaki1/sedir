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

    @Test public void secondVerifierCases() {
        assertEquals("12:00 0 Hatırlatma", r("remind me at 12 pm", 10, 0).replace("Reminder", "Hatırlatma"));
        assertEquals("00:00 0 Hatırlatma", r("remind me at 12 am", 10, 0).replace("Reminder", "Hatırlatma"));
        assertEquals("14:00 0 Hatırlatma", r("remind me at 2 in the afternoon", 1, 0).replace("Reminder", "Hatırlatma"));
        assertEquals("08:00 0 Hatırlatma", r("remind me at 8 in the morning", 10, 0).replace("Reminder", "Hatırlatma"));
        assertEquals("07:00 1f İlaç zamanı", r("hafta içi her sabah 7'de ilaç hatırlat", 10, 0));
        assertEquals("UNSURE", r("hafta içi her gün saat 7'de ilaç hatırlat", 10, 0));
        assertEquals("UNSURE", r("her gün hafta sonu 10'da hatırlat", 8, 0));
        assertEquals("UNSURE", r("öğlen 6'da ilacımı hatırlat", 10, 0));
        assertEquals("UNSURE", r("gece 6'da hatırlat", 10, 0));
        assertEquals("UNSURE", r("sabah 21'de hatırlat", 10, 0));
        assertEquals("UNSURE", r("10 dakika sonra saat 9'da hatırlat", 10, 0));
        assertEquals("UNSURE", r("saat 9 10 dakika sonra hatırlat", 10, 0));
        assertEquals("UNSURE", r("remind me in 3000000000 minutes", 10, 0));   // not read as a time: refused, no crash
        assertEquals("23:00 0 Hatırlatma", r("bu gece 11'de hatırlat", 10, 0));
        assertEquals("04:00 0 Hatırlatma", r("sabaha karşı 4'te hatırlat", 1, 0));
        assertEquals("11:00 0 Hatırlatma", r("remind me in an hour", 10, 0).replace("Reminder", "Hatırlatma"));
        assertEquals("10:30 0 Hatırlatma", r("remind me in half an hour", 10, 0).replace("Reminder", "Hatırlatma"));
        assertTrue(VoiceReminder.asks("saat 8'de maçı izlemeyi hatırlat"));
        assertTrue(VoiceReminder.asks("akşam 8'de dizimi izlemeyi hatırlat"));
        assertTrue(VoiceReminder.asks("saat 5'te radyo dinlemeyi hatırlat"));
        assertEquals("20:00 0 Maçı izle", r("saat 8'de maçı izlemeyi hatırlat", 10, 0));
    }

    @Test public void thirdVerifierCases() {
        String en = "Hatırlatma";
        assertEquals("11:30 0 " + en, r("remind me in 1 hour and 30 minutes", 10, 0).replace("Reminder", en));
        assertEquals("12:30 0 " + en, r("remind me in 2 hours 30 minutes", 10, 0).replace("Reminder", en));
        assertEquals("11:30 0 " + en, r("remind me in an hour and a half", 10, 0).replace("Reminder", en));
        assertEquals("08:00 1f İlaç zamanı", r("hafta içleri saat 8'de ilacımı hatırlat", 10, 0));
        assertEquals("08:00 1f İlaç zamanı", r("haftaiçi saat 8'de ilacımı hatırlat", 10, 0));
        assertEquals("08:00 60 İlaç zamanı", r("hafta sonları saat 8'de ilacımı hatırlat", 10, 0));
        assertEquals("08:00 1f " + en, r("remind me every weekday at 8 am", 10, 0).replace("Reminder", en));
        assertEquals("08:00 1f " + en, r("remind me on weekdays at 8 am", 10, 0).replace("Reminder", en));
        assertEquals("OTHER_DAY", r("bir hafta sonra saat 9'da ilacımı hatırlat", 10, 0));
        assertEquals("OTHER_DAY", r("bir ay sonra saat 9'da hatırlat", 10, 0));
        assertEquals("OTHER_DAY", r("bir sonraki gün saat 9'da hatırlat", 10, 0));
        assertEquals("OTHER_DAY", r("remind me in a week at 9", 10, 0));
        assertEquals("UNSURE", r("hafta sonu hariç her gün saat 8'de ilacımı hatırlat", 10, 0));
        assertEquals("UNSURE", r("günde iki kez ilacımı hatırlat", 10, 0));
        assertEquals("UNSURE", r("gün aşırı saat 9'da ilacımı hatırlat", 10, 0));
        assertEquals("UNSURE", r("her hafta saat 9'da hatırlat", 10, 0));
        assertEquals("09:00 7f İlaç zamanı", r("günlük saat 9'da ilacımı hatırlat", 10, 0));
        assertEquals("15:00 7f " + en, r("remind me every afternoon at 3", 10, 0).replace("Reminder", en));
        assertEquals("21:00 0 Take water plants".replace("Take water plants", "Water plants"), r("remind me at 9 to water the plants", 10, 0));
        assertEquals("17:00 0 Suyu kapat", r("suyu kapatmayı saat 5'te hatırlat", 10, 0));
        assertEquals("00:00 0 " + en, r("gece yarısı hatırlat", 10, 0));
        assertEquals("UNSURE", r("bugün sabah 9'da hatırlat", 10, 0));
        assertTrue(VoiceReminder.asks("akşam 8'de filmi izlemeyi hatırlat"));
        assertTrue(VoiceReminder.asks("saat 5'te kapıyı çal diye hatırlat"));
        assertFalse(VoiceReminder.asks("Bana Hatırlat şarkısını çal"));
        assertEquals("20:00 0 Filmi izle", r("akşam 8'de filmi izlemeyi hatırlat", 10, 0));
    }

    @Test public void fourthVerifierCases() {
        assertEquals("UNSURE", r("hafta sonu değil her gün saat 8'de ilacımı hatırlat", 10, 0));
        assertEquals("UNSURE", r("hafta sonu yok her gün 8'de ilaç hatırlat", 10, 0));
        assertEquals("UNSURE", r("hafta sonu olmasın her gün saat 8'de ilacımı hatırlat", 10, 0));
        assertEquals("UNSURE", r("her gün saat 8'de ama hafta sonu değil ilacımı hatırlat", 10, 0));
        assertEquals("UNSURE", r("remind me every day but weekends at 8", 10, 0));
        assertEquals("UNSURE", r("remind me at 8 but not on weekends", 10, 0));
        assertEquals("UNSURE", r("remind me every day without weekends at 8", 10, 0));
        assertEquals("UNSURE", r("don't remind me at 9", 10, 0));
        assertEquals("UNSURE", r("remind me tonight at 1", 10, 0));
        assertEquals("UNSURE", r("akşam 2'de hatırlat", 10, 0));
        assertEquals("UNSURE", r("öğleden sonra 11'de hatırlat", 10, 0));
        assertEquals("12:00 0 Hatırlatma", r("öğleden sonra 12'de hatırlat", 10, 0));
        assertEquals("12:30 0 Hatırlatma", r("öğleden sonra 12 buçukta hatırlat", 10, 0));
        assertEquals("UNSURE", r("saat 9 10 geçe hatırlat", 3, 0));
        assertEquals("UNSURE", r("saat 9 geçe hatırlat", 3, 0));
        assertEquals("UNSURE", r("saat 9'da ilacımı değil suyu hatırlat", 10, 0));
        assertEquals("UNSURE", r("saat 9'da ilacımı alma diye hatırlat", 10, 0));
        assertEquals("17:00 0 Eczaneden ilaç al", r("saat 5'te eczaneden ilaç almayı hatırlat", 10, 0));
        assertEquals("17:00 0 Annemin ilacını ver", r("saat 5'te annemin ilacını vermeyi hatırlat", 10, 0));
        assertEquals("08:00 7f İlaç zamanı", r("sabahları 8'de ilacımı hatırlat", 3, 0));
        assertEquals("21:00 7f İlaç zamanı", r("akşamları 9'da ilacımı almayı hatırlat", 10, 0));
        assertEquals("17:00 0 Köpeğe su ver", r("saat 5'te köpeğe su vermeyi hatırlat", 10, 0));
        assertEquals("20:00 0 Su içme zamanı", r("akşam 8'de bir bardak su içmeyi hatırlat", 10, 0));
    }

    @Test public void fifthVerifierCases() {
        assertEquals("UNSURE", r("her gün hafta sonları dahil saat 8'de ilacımı hatırlat", 10, 0));
        assertEquals("UNSURE", r("hafta sonu dahil her gün 8'de ilacımı hatırlat", 10, 0));
        assertEquals("UNSURE", r("remind me every day including weekends at 8 am", 10, 0));
        assertEquals("UNSURE", r("her gün saat 8'de hafta sonu tatil ilacımı hatırlat", 10, 0));
        assertEquals("UNSURE", r("remind me every day weekends off at 8 am", 10, 0));
        assertEquals("UNSURE", r("yemekten yarım saat sonra ilacımı hatırlat", 10, 0));
        assertEquals("UNSURE", r("kahvaltıdan 30 dakika sonra ilacımı hatırlat", 10, 0));
        assertEquals("UNSURE", r("uyandıktan 10 dakika sonra hatırlat", 10, 0));
        assertEquals("UNSURE", r("maç bitince 5 dakika sonra hatırlat", 10, 0));
        assertEquals("UNSURE", r("remind me in 30 minutes after dinner", 10, 0));
        assertEquals("UNSURE", r("her gün saat 2'de ilacımı hatırlat", 10, 0));
        assertEquals("UNSURE", r("remind me every day at 2", 10, 0));
        assertEquals("14:00 7f İlaç zamanı", r("her gün öğleden sonra 2'de ilacımı hatırlat", 10, 0));
        assertEquals("UNSURE", r("bu sabah 9'da hatırlat", 15, 30));
        assertEquals("20:00 0 Hatırlatma", r("bu akşam 8'de hatırlat", 15, 30));
        assertEquals("21:00 0 İlaç zamanı", r("saat 9'da ilacımı sadece hatırlat", 10, 0));
        assertEquals("07:00 1f İlaç zamanı", r("hafta içi her sabah 7'de ilaç hatırlat", 10, 0));
    }

    @Test public void sixthVerifierCases() {
        assertEquals("UNSURE", r("her sabah 8'de hafta sonları dahil ilacımı hatırlat", 10, 0));
        assertEquals("UNSURE", r("her sabah 8'de hafta sonları da ilacımı hatırlat", 10, 0));
        assertEquals("UNSURE", r("hafta sonları hatırlatma sabah 8'de ilacımı hatırlat", 10, 0));
        assertEquals("UNSURE", r("hafta sonu tatil her sabah 8'de ilacımı hatırlat", 10, 0));
        assertEquals("UNSURE", r("remind me every morning at 8 including weekends", 10, 0));
        assertEquals("UNSURE", r("remind me at 8 am weekends too", 10, 0));
        assertEquals("UNSURE", r("remind me at 8 am skip weekends", 10, 0));
        assertEquals("08:00 60 İlaç zamanı", r("hafta sonları sabah 8'de ilacımı hatırlat", 10, 0));
        assertEquals("07:00 1f İlaç zamanı", r("hafta içi her sabah 7'de ilaç hatırlat", 10, 0));
        assertEquals("12:30 0 İlaç zamanı", r("öğlen yarımda ilacımı hatırlat", 10, 0));
        assertEquals("12:30 0 Hatırlatma", r("saat 12 yarımda hatırlat", 10, 0));
        assertEquals("NO_TIME", r("anahtarın onda olduğunu hatırlat", 10, 0));
        assertEquals("NO_TIME", r("birde ilacımı hatırlat", 10, 0));
        assertEquals("09:00 0 İlaç zamanı", r("dokuzda ilaç hatırlat", 7, 0));
        assertEquals("22:00 0 Hatırlatma", r("saat onda hatırlat", 15, 0));
        assertEquals("UNSURE", r("saat 3'te su içmeyi hatırlat", 15, 30));
        assertEquals("03:00 0 Hatırlatma", r("gece 3'te hatırlat", 15, 30));
        assertEquals("UNSURE", r("bu hafta sonu saat 9'da hatırlat", 10, 0));
    }

    @Test public void seventhVerifierCases() {
        assertEquals("21:00 0 Yarım hap iç", r("saat 9'da yarım hap içmeyi hatırlat", 10, 0));
        assertEquals("20:00 0 Yarım bardak su iç", r("akşam 8'de yarım bardak su içmeyi hatırlat", 10, 0));
        assertEquals("08:00 7f Yarım hap ilacımı", r("her gün sabah 8'de yarım hap ilacımı hatırlat", 10, 0));
        assertEquals("12:00 0 Yarım ekmek ye", r("öğlen yarım ekmek yemeyi hatırlat", 10, 0));
        assertEquals("12:30 0 İlaç zamanı", r("öğlen yarımda ilacımı hatırlat", 10, 0));
        assertEquals("21:30 0 Hatırlatma", r("saat 9 yarımda hatırlat", 10, 0));
        assertEquals("OTHER_DAY", r("remind me on mondays at 9 to take my medicine", 10, 0));
        assertEquals("OTHER_DAY", r("remind me on fridays at 9", 10, 0));
        assertEquals("UNSURE", r("hafta sonu randevum var saat 10'da hatırlat", 8, 0));
        assertEquals("UNSURE", r("remind me of my appointment at 10 on the weekend", 8, 0));
        assertEquals("UNSURE", r("hafta içinde saat 9'da randevumu hatırlat", 8, 0));
        assertEquals("10:00 60 Hatırlatma", r("her hafta sonu saat 10'da hatırlat", 8, 0));
        assertEquals("10:00 60 Hatırlatma", r("hafta sonları saat 10'da hatırlat", 8, 0));
        assertEquals("UNSURE", r("saat 12'de ilacımı hatırlat", 15, 30));
        assertEquals("12:00 0 İlaç zamanı", r("saat 12'de ilacımı hatırlat", 10, 0));
        assertFalse(VoiceReminder.asks("saat 9'da hatırlatma kurma"));
    }

    @Test public void eighthVerifierCases() {
        assertEquals("21:30 0 İlaç zamanı", r("akşam 9 buçuğa ilacımı hatırlat", 10, 0));
        assertEquals("08:30 7f Hatırlatma", r("her gün saat 8 buçuğa hatırlat", 10, 0));
        assertEquals("UNSURE", r("saat dokuz otuza hatırlat", 10, 0));
        assertEquals("OTHER_DAY", r("bayramda saat 9'da annemi aramayı hatırlat", 8, 0));
        assertEquals("OTHER_DAY", r("ocakta saat 9'da hatırlat", 8, 0));
        assertEquals("OTHER_DAY", r("ayın on beşinde saat 9'da hatırlat", 8, 0));
        assertEquals("OTHER_DAY", r("ertesi sabah 8'de hatırlat", 10, 0));
        assertEquals("OTHER_DAY", r("remind me on christmas at 9", 8, 0));
        assertEquals("UNSURE", r("tatilde saat 9'da hatırlat", 8, 0));
        assertEquals("UNSURE", r("remind me at 12 midnight every day", 10, 0));
        assertEquals("UNSURE", r("remind me at 9 thirty to take my pills", 10, 0));
        assertEquals("09:00 7f İlaç zamanı", r("remind me everyday at 9 to take my pills", 10, 0));
        assertEquals("08:00 1f Hatırlatma", r("remind me on workdays at 8 am", 10, 0));
        assertEquals("UNSURE", r("saat 9'da hatırlat vazgeçtim", 8, 0));
        assertEquals("UNSURE", r("remind me at 9 nevermind", 8, 0));
        assertEquals("UNSURE", r("no need to remind me at 9", 8, 0));
        assertEquals("UNSURE", r("ilacımı saat 9'da hatırlatır mı", 8, 0));
        assertEquals("09:00 0 İlaç zamanı", r("ilacımı saat 9'da hatırlatır mısın", 8, 0));
    }

    @Test public void ninthVerifierCases() {
        for (String said : new String[] {"seneye saat 9'da hatırlat", "kurbanda saat 9'da hatırlat", "arifede saat 9'da hatırlat", "ramazanda saat 9'da hatırlat",
                "on beşinde saat 9'da hatırlat", "okullar açılınca saat 9'da hatırlat", "emekli maaşı yattığında saat 9'da hatırlat", "dün saat 9'da hatırlat",
                "yatarken saat 11'de hatırlat", "remind me at 9 on the fifth", "remind me at 9 in may", "remind me at 9 on new year's eve",
                "saat 9'da hatırlat istemiyorum", "saat 9'da hatırlat neyse", "remind me at 9 forget it", "saat 9'da hatırlatacak mısın"})
            assertTrue(said, r(said, 8, 0).equals("UNSURE") || r(said, 8, 0).equals("OTHER_DAY"));
        assertEquals("09:00 0 İlaç zamanı", r("saat 9'da ilacımı hatırlat", 8, 0));
        assertEquals("21:30 0 İlaç zamanı", r("akşam 9 buçukta ilacımı hatırlat", 8, 0));
    }

    @Test public void tenthVerifierCases() {
        for (String said : new String[] {"kadir gecesi saat 9'da hatırlat", "aybaşı saat 9'da kirayı ödemeyi hatırlat", "evvelsi akşam 8'de hatırlat", "başka akşam 8'de hatırlat",
                "saat 9'da hep ilacımı hatırlat", "remind me at 9 always", "her gün saat 9'da hatırlat ilaç bitene kadar", "yirmisi saat 9'da hatırlat",
                "remind me at 9 the sixth", "remind me at 9 wed", "remind me the night before at 9", "saat 9'da hatırlat unut gitsin"})
            assertTrue(said, r(said, 8, 0).equals("UNSURE") || r(said, 8, 0).equals("OTHER_DAY"));
        assertEquals("09:00 0 İlaç zamanı", r("saat 9'da ilacımı unutma diye hatırlat", 8, 0));
        assertEquals("09:00 0 Hatırlatma", r("saat 9 civarında hatırlat", 8, 0));
        assertEquals("09:00 0 Write note", r("remind me at 9 am to write a note", 8, 0));
        assertEquals("09:00 0 Update my phone", r("remind me at 9 am to update my phone", 8, 0));
    }

    @Test public void eleventhVerifierCases() {
        for (String said : new String[] {"remind me new year's eve at 9 to call mom", "remind me the third at 9 am to pay rent", "remind me the fifth at 9",
                "remind me at 9 pm ramadan", "remind me at 9 payday to pay the bills", "remind me at 9 am sat", "remind me at 9 yesterday", "remind me at 9 tues",
                "yeni yıl saat 9'da hatırlat", "yıl sonu saat 9'da hatırlat", "aysonu saat 9'da hatırlat", "saat 9'da hatırlat boş ver",
                "saat 9'da düzenli olarak ilacımı hatırlat", "saat 9'da yine hatırlat", "bir ara saat 9'da hatırlat"})
            assertTrue(said, r(said, 8, 0).equals("UNSURE") || r(said, 8, 0).equals("OTHER_DAY"));
        assertEquals("09:00 0 Write note", r("remind me at 9 am to write a note", 8, 0));
        assertEquals("09:00 0 İlaç zamanı", r("saat 9'da ilacımı unutma diye hatırlat", 8, 0));
    }

    @Test public void againLater() {
        assertEquals("10:10 0 Hatırlatma", r("10 dakika sonra yine hatırlat", 10, 0));
        assertEquals("11:00 0 Hatırlatma", r("1 saat sonra tekrar hatırlat", 10, 0));
        assertEquals("10:30 0 İlaç zamanı", r("yarım saat sonra ilacımı tekrar hatırlat", 10, 0));
        assertEquals("UNSURE", r("10 dakika sonra tekrar tekrar hatırlat", 10, 0));
        assertEquals("UNSURE", r("10 dakika sonra yine tekrar hatırlat", 10, 0));
        assertEquals("UNSURE", r("saat 9'da yine hatırlat", 8, 0));   // with a clock time it may mean every day: still not guessed
        assertEquals("UNSURE", r("yemekten 10 dakika sonra yine hatırlat", 10, 0));
    }

    @Test public void thirteenthVerifierCases() {
        for (String said : new String[] {"yarım dakika sonra hatırlat", "yarım dakika sonra tekrar hatırlat", "10 dakika sonra sık sık tekrar hatırlat",
                "10 dakika sonra ara ara tekrar hatırlat", "10 dakika sonra zaman zaman hatırlat", "10 dakika sonra tekrar hatırlat defalarca",
                "10 dakika sonra tekrar hatırlat ben kalkana dek", "10 dakika sonra tekrar hatırlat ve durma", "saat 9'da gene hatırlat",
                "remind me again and again in 10 minutes", "remind me in 10 minutes repeatedly"})
            assertEquals(said, "UNSURE", r(said, 10, 0));
        assertEquals("10:30 0 Hatırlatma", r("yarım saat sonra tekrar hatırlat", 10, 0));
        assertEquals("10:10 0 Hatırlatma", r("10 dakika sonra gene hatırlat", 10, 0));
        assertEquals("20:00 0 Annemi ara", r("akşam 8'de annemi aramayı hatırlat", 10, 0));
    }

    @Test public void fourteenthVerifierCases() {
        for (String said : new String[] {"10 dakika sonra tekrar hatırlat ben gelene değin", "10 dakika sonra yine hatırlat mütemadiyen", "10 dakika sonra tekrar hatırlat ısrarla",
                "10 dakika sonra tekrar hatırlat arka arkaya", "10 dakika sonra tekrar hatırlat peş peşe", "10 dakika sonra tekrar hatırlat ben kalkasıya",
                "10 dakika sonra yine bir daha hatırlat", "10 dakika sonra hatırlat durmaksızın", "10 dakika sonra hatırlat boyuna", "10 dakika sonra sık hatırlat",
                "remind me in 10 minutes constantly", "remind me in 10 minutes and keep reminding"})
            assertEquals(said, "UNSURE", r(said, 10, 0));
        assertEquals("10:10 0 Hatırlatma", r("10 dakika sonra tekrar hatırlat lütfen", 10, 0));
        assertEquals("10:10 0 Hatırlatma", r("10 dakika sonra tekrar hatırlatır mısın", 10, 0));
    }

    @Test public void fifteenthVerifierCases() {
        for (String said : new String[] {"10 dakika sonra sıkça tekrar hatırlat", "10 dakika sonra sıklıkla tekrar hatırlat", "10 dakika sonra ardı ardına tekrar hatırlat",
                "10 dakika sonra peşi sıra tekrar hatırlat", "10 dakika sonra ha bire tekrar hatırlat", "10 dakika sonra peşpeşe tekrar hatırlat",
                "10 dakika sonra ısrarlı tekrar hatırlat", "10 dakika sonra inatla yine hatırlat", "10 dakika sonra döne döne tekrar hatırlat", "10 dakika sonra bol bol tekrar hatırlat"})
            assertEquals(said, "UNSURE", r(said, 10, 0));
        assertEquals("10:30 0 İlaç zamanı", r("yarım saat sonra ilacımı tekrar hatırlat", 10, 0));
        assertEquals("10:10 0 Annemi ara", r("10 dakika sonra annemi aramayı tekrar hatırlat", 10, 0));
        assertEquals("10:10 0 Hatırlatma", r("10 dakika sonra bana tekrar hatırlat", 10, 0));
    }
}
