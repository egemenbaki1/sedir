package app.sedir.home;

import java.util.Locale;

/**
 * Spoken commands for the voice search ("Sesle ara"): someone who cannot read the screen or move through it easily
 * says what they want. "Saat kaç", "hava nasıl", "neredeyim", "rehberi aç / kapat" and "… aç" (a Sedir feature or an
 * app). Anything else is an ordinary search. Turkish and English; pure, so it is unit tested.
 */
final class VoiceCommand {
    static final int SEARCH = 0, TIME = 1, WEATHER = 2, WHERE = 3, GUIDE_ON = 4, GUIDE_OFF = 5, OPEN = 6;

    final int kind;
    final String arg;   // OPEN: what to open, the case ending taken off ("ayarları" → "ayarlar"); SEARCH: the words

    private VoiceCommand(int kind, String arg) { this.kind = kind; this.arg = arg; }

    static VoiceCommand parse(String said) {
        if (said == null) return new VoiceCommand(SEARCH, "");
        String s = said.toLowerCase(new Locale("tr")).replaceAll("[?!.,]", " ").replaceAll("\\s+", " ").trim();
        String plain = s.replace('ı', 'i').replace('ç', 'c').replace('ş', 's').replace('ğ', 'g').replace('ö', 'o').replace('ü', 'u');   // recognisers mix i/ı; matched without Turkish letters
        String p = " " + plain + " ";   // whole words only: "hava" in a song title is not the weather
        if (has(p, "saat kac", "saati soyle", "saat su an kac", "what time is it", "tell me the time"))
            return new VoiceCommand(TIME, "");
        if (has(p, "hava nasil", "hava durumu", "hava kac derece", "bugun hava", "how is the weather", "what is the weather", "weather today"))
            return new VoiceCommand(WEATHER, "");
        if (has(p, "neredeyim", "nerdeyim", "where am i"))
            return new VoiceCommand(WHERE, "");
        if (has(p, "rehber", "rehberi", "spoken guide", "screen reader")) {
            if (has(p, "kapat", "kapa", "off")) return new VoiceCommand(GUIDE_OFF, "");
            if (has(p, "ac", "acik", "on")) return new VoiceCommand(GUIDE_ON, "");
        }
        String target = null;
        if (s.startsWith("open ")) target = s.substring(5);
        else {
            for (String tail : new String[]{" açar mısın", " açabilir misin", " aç", " başlat"}) {
                if (s.endsWith(tail)) { target = s.substring(0, s.length() - tail.length()); break; }
            }
        }
        if (target != null && !target.trim().isEmpty()) return new VoiceCommand(OPEN, stem(target.trim()).trim());   // "zapla tv yi": the ending said apart
        return new VoiceCommand(SEARCH, said.trim());
    }

    /** Any of the phrases, as whole words, in " text " (spaces around). */
    private static boolean has(String padded, String... phrases) {
        for (String w : phrases) if (padded.contains(" " + w + " ")) return true;
        return false;
    }

    /** "youtube'u" → "youtube", "ayarları" → "ayarlar", "netflixi" → "netflix": the accusative ending, said or written. */
    static String stem(String w) {
        String t = w.replaceAll("['’]\\S*$", "");   // "zapla'yı"
        if (!t.equals(w)) return t;
        if (t.length() > 4) {
            for (String end : new String[]{"yı", "yi", "yu", "yü"}) if (t.endsWith(end)) return t.substring(0, t.length() - 2);
            char last = t.charAt(t.length() - 1), prev = t.charAt(t.length() - 2);
            boolean vowelBefore = "aeıioöuü".indexOf(prev) >= 0;
            if ("ıiuü".indexOf(last) >= 0 && !vowelBefore) return t.substring(0, t.length() - 1);
        }
        return t;
    }
}
