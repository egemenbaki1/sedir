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
        if (plain.contains("saat kac") || plain.contains("saati soyle") || plain.startsWith("what time") || plain.equals("saat"))
            return new VoiceCommand(TIME, "");
        if (plain.matches("(.* )?hava( durumu)?( nasil)?") || plain.contains("hava nasil") || plain.contains("weather"))
            return new VoiceCommand(WEATHER, "");
        if (plain.contains("neredeyim") || plain.contains("nerdeyim") || plain.contains("where am i"))
            return new VoiceCommand(WHERE, "");
        if (plain.contains("rehber") || plain.contains("spoken guide")) {
            if (plain.contains("kapat") || plain.endsWith(" off")) return new VoiceCommand(GUIDE_OFF, "");
            if (plain.contains("ac") || plain.endsWith(" on")) return new VoiceCommand(GUIDE_ON, "");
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
