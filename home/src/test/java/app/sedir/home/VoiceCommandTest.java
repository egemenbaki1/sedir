package app.sedir.home;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class VoiceCommandTest {
    private static void is(String said, int kind, String arg) {
        VoiceCommand c = VoiceCommand.parse(said);
        assertEquals(said, kind, c.kind);
        if (arg != null) assertEquals(said, arg, c.arg);
    }

    @Test public void timeWeatherWhere() {
        is("Saat kaç?", VoiceCommand.TIME, null);
        is("saati söyle", VoiceCommand.TIME, null);
        is("What time is it", VoiceCommand.TIME, null);
        is("bugün hava nasıl", VoiceCommand.WEATHER, null);
        is("Hava nasıl", VoiceCommand.WEATHER, null);
        is("hava durumu", VoiceCommand.WEATHER, null);
        is("neredeyim", VoiceCommand.WHERE, null);
    }

    @Test public void guide() {
        is("Sesli rehberi aç", VoiceCommand.GUIDE_ON, null);
        is("rehberi kapat", VoiceCommand.GUIDE_OFF, null);
    }

    @Test public void openWithTurkishEndings() {
        is("YouTube'u aç", VoiceCommand.OPEN, "youtube");
        is("ayarları aç", VoiceCommand.OPEN, "ayarlar");
        is("Zapla'yı açar mısın", VoiceCommand.OPEN, "zapla");
        is("netflixi aç", VoiceCommand.OPEN, "netflix");
        is("alarm aç", VoiceCommand.OPEN, "alarm");
        is("open settings", VoiceCommand.OPEN, "settings");
        is("Zapla TV yi aç", VoiceCommand.OPEN, "zapla tv");
    }

    @Test public void anythingElseIsASearch() {
        is("Marc Anthony", VoiceCommand.SEARCH, "Marc Anthony");
        is("havana", VoiceCommand.SEARCH, "havana");
        is("Sıcak Hava", VoiceCommand.SEARCH, null);        // a song, not the weather
        is("Stormy Weather", VoiceCommand.SEARCH, null);
        is("saat", VoiceCommand.SEARCH, null);              // a clock app
        is("maç saat kaçta", VoiceCommand.SEARCH, null);
        is("rehber hacı", VoiceCommand.SEARCH, null);
        is("", VoiceCommand.SEARCH, "");
    }

    @Test public void magnifierKeepsTheItemAndFillsTheScreen() {
        // 1920 wide at 2x: the window is 960; an item in the middle is centred, one at the edge stays whole
        float k = 2f;
        float p = Access.pivotFor(900, 1020, 1920, k);   // centre 960 -> window 480..1440
        assertEquals(480f, p * (1 - 1 / k), 0.5f);
        p = Access.pivotFor(0, 200, 1920, k);            // left edge -> window 0..960
        assertEquals(0f, p * (1 - 1 / k), 0.5f);
        p = Access.pivotFor(1800, 1920, 1920, k);        // right edge -> window 960..1920
        assertEquals(960f, p * (1 - 1 / k), 0.5f);
        p = Access.pivotFor(100, 1800, 1920, k);         // a full-width row -> its start
        assertEquals(100f, p * (1 - 1 / k), 0.5f);
    }
}
