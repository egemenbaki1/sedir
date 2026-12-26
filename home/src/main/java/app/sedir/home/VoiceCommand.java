package app.sedir.home;

import java.util.Locale;

/**
 * Spoken commands for the voice search ("Sesle ara"): someone who cannot read the screen or move through it easily
 * says what they want. "Saat kaç", "hava nasıl", "neredeyim", "rehberi aç / kapat" and "… aç" (a Sedir feature or an
 * app). Anything else is an ordinary search. Turkish and English; pure, so it is unit tested.
 */
final class VoiceCommand {
    static final int SEARCH = 0, TIME = 1, WEATHER = 2, WHERE = 3, GUIDE_ON = 4, GUIDE_OFF = 5, OPEN = 6, GUIDE_STATE = 7;

    final int kind;
    final String arg;   // OPEN: what to open, the case ending taken off ("ayarları" → "ayarlar"); SEARCH: the words

    private VoiceCommand(int kind, String arg) { this.kind = kind; this.arg = arg; }

    static VoiceCommand parse(String said) {
        if (said == null) return new VoiceCommand(SEARCH, "");
        String s = said.toLowerCase(new Locale("tr")).replaceAll("[?!.,]", " ").replaceAll("\\s+", " ").trim()
                .replaceAll("^(lütfen|hey sedir|sedir) ", "").replaceAll(" lütfen$", "");   // politeness and the name, not part of it
        String plain = s.replace('ı', 'i').replace('ç', 'c').replace('ş', 's').replace('ğ', 'g').replace('ö', 'o').replace('ü', 'u');   // recognisers mix i/ı; matched without Turkish letters
        String p = " " + plain + " ";   // whole words only: "hava" in a song title is not the weather
        if (p.matches(".* saat kac(tir|ti)? .*") || p.matches(".* saat kac oldu .*") || p.matches(".* saati soyle\\w* .*")
                || has(p, "saat su an kac", "what time is it", "tell me the time"))
            return new VoiceCommand(TIME, "");
        if (has(p, "hava nasil", "hava durumu", "hava kac derece", "bugun hava", "hava bugun", "disarida hava", "how is the weather", "what is the weather", "weather today"))
            return new VoiceCommand(WEATHER, "");
        if (has(p, "neredeyim", "nerdeyim", "where am i"))
            return new VoiceCommand(WHERE, "");
        boolean tvGuide = p.matches(".* (tv|televizyon|kanal|yayin|program|telefon|acil) (durum )?rehber\\w* .*");   // another guide: the channel guide, the phone book
        if (!tvGuide && (p.matches(".* rehber\\w* .*") || has(p, "spoken guide", "screen reader"))) {
            if (p.matches(".* acik mi(sin)? .*") || has(p, "is it on")) return new VoiceCommand(GUIDE_STATE, "");   // only asking
            if (p.matches(".* kapa\\w* .*") || has(p, "turn off", "switch off")) return new VoiceCommand(GUIDE_OFF, "");
            if (p.matches(".* (ac|acar|acabilir|acsana|acin|acar misin|actir)\\b.*") || has(p, "turn on", "switch on")) return new VoiceCommand(GUIDE_ON, "");
        }
        String target = null;
        if (s.startsWith("open ")) target = s.substring(5);
        else {
            for (String tail : new String[]{" acar misin", " acabilir misin", " acar misiniz", " acsana", " acin", " ac", " baslat"}) {
                if (plain.endsWith(tail)) { target = s.substring(0, s.length() - tail.length()); break; }   // same length: letters swapped one for one
            }
        }
        if (target != null && !target.trim().isEmpty()) return new VoiceCommand(OPEN, stem(target.trim()).trim());   // "zapla tv yi": the ending said apart
        return new VoiceCommand(SEARCH, said.trim());
    }

    /**
     * Which app "… aç" means, or -1 to show the results instead: the one named exactly ("youtube" → YouTube, not
     * YouTube Music), else the single best match that starts a word of its name.
     */
    static int pickApp(java.util.List<String> labels, String arg) {
        String a = SearchMatch.fold(arg);
        int exact = -1;
        for (int i = 0; i < labels.size(); i++) {
            if (SearchMatch.fold(labels.get(i)).equals(a)) { if (exact >= 0) return -1; exact = i; }
        }
        if (exact >= 0) return exact;
        int best = -1, bestScore = 0; boolean tie = false;
        for (int i = 0; i < labels.size(); i++) {
            int sc = SearchMatch.score(labels.get(i), arg);
            if (sc > bestScore) { best = i; bestScore = sc; tie = false; } else if (sc == bestScore && sc > 0) tie = true;
        }
        return bestScore >= 2 && !tie ? best : -1;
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
