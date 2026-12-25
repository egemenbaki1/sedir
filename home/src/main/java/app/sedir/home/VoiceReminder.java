package app.sedir.home;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A talking reminder set by voice: "saat 9'da ilacımı hatırlat", "her gün öğlen 2'de ilacımı hatırlat",
 * "10 dakika sonra hatırlat". For someone who can't move through a menu, the whole reminder is one sentence.
 * The result is said back in full ("her gün saat 14:00, İlaç zamanı") so a misheard time is caught at once.
 * A medicine at the wrong hour is worse than none: whatever can't be read for sure (another day, two times, a
 * quarter past, a number left over) is not guessed; the person is told how to say it. Pure, so it is unit tested.
 */
final class VoiceReminder {
    static final int OK = 0, NO_TIME = 1, OTHER_DAY = 2, UNSURE = 3;

    final int problem;
    final int hour, minute, days;   // days as in Reminders.Item: 0 once, 0x7F every day …
    final String text;

    private VoiceReminder(int problem, int hour, int minute, int days, String text) {
        this.problem = problem; this.hour = hour; this.minute = minute; this.days = days; this.text = text;
    }

    private static VoiceReminder no(int why) { return new VoiceReminder(why, -1, 0, 0, ""); }

    /**
     * Whether this sentence asks for a reminder (then it is not a search): "… hatırlat", "hatırlatır mısın",
     * "hatırlatma kur", "remind me". A title is a search: "Bana Hatırlat şarkısı", "hatırlatan şarkılar".
     */
    static boolean asks(String said) {
        String p = " " + fold(said).replaceAll("['’]", "") + " ";
        if (p.matches(".* (sarki\\w*|film\\w*|klip\\w*|album\\w*|cal|calsana|song|movie|play) .*")) return false;   // a title: "Bana Hatırlat şarkısı"
        return p.matches(".* hatirlat(ir|irsin|sana|in|iniz|abilir|abilirsin)? .*") || p.matches(".* (hatirlatma|hatirlatici) (kur|ekle)\\w* .*")
                || p.contains(" remind me ");
    }

    private static final String[] UNITS = {"", "bir", "iki", "uc", "dort", "bes", "alti", "yedi", "sekiz", "dokuz"};
    private static final String[] TENS = {"", "on", "yirmi", "otuz", "kirk", "elli"};
    private static final Pattern TOKEN = Pattern.compile("^(\\d{1,2})(?::(\\d{2}))?(da|de|ta|te)?$");
    private static final Pattern SUFFIX = Pattern.compile("^(.+?)(da|de|ta|te)$");
    private static final Pattern OTHER_DAY_WORDS = Pattern.compile(".*\\b(yarin\\w*|obur gun|ertesi gun|haftaya|gun sonra|pazartesi\\w*|sali\\w*|carsamba\\w*|persembe\\w*|cuma\\w*|cumartesi\\w*|pazar\\w*|itibaren"
            + "|tomorrow|monday|tuesday|wednesday|thursday|friday|saturday|sunday|next week)\\b.*");

    /**
     * The reminder this sentence describes. {@code nowH:nowM} is the time now: "10 dakika sonra" counts from it,
     * and "saat 9" said for once means the next 9 o'clock to come (9 or 21).
     */
    static VoiceReminder parse(String said, int nowH, int nowM) {
        String o = (said == null ? "" : said.toLowerCase(new Locale("tr"))).replaceAll("(\\d)[.:](\\d\\d)", "$1:$2")
                .replaceAll("[?!.,;]", " ").replaceAll("\\s+", " ").trim();
        if (o.isEmpty()) return no(NO_TIME);
        List<String> ow = new ArrayList<>(), fw = new ArrayList<>();
        for (String x : o.split(" ")) { ow.add(x); fw.add(fold(x).replaceAll("['’]", "")); }
        numbers(fw, ow);   // "on bir" → 11, "kırk beşte" → 45te, "dokuz otuzda" → 9 30da
        String p = String.join(" ", fw);
        if (OTHER_DAY_WORDS.matcher(p).matches()) return no(OTHER_DAY);   // a once-reminder rings today: never "tomorrow" set as today
        if (p.matches(".*\\b(ceyrek|kala|quarter|past)\\b.*")) return no(UNSURE);
        boolean weekdays = p.contains("hafta ici") || p.contains("weekdays"), weekends = p.contains("hafta sonu") || p.contains("weekends");
        if (weekdays && weekends) return no(UNSURE);
        int days = weekdays ? 0x1F : weekends ? 0x60   // "hafta içi her sabah": weekdays, not every day
                : p.matches(".*\\b(her ?gun\\w*|her (sabah|aksam|ogle\\w*|oglen\\w*|gece)|every day|daily|every (morning|evening|night))\\b.*") ? 0x7F : 0;

        int later = later(fw);
        if (later == -2) return no(UNSURE);
        if (later > 0) {
            if (later > 24 * 60) return no(UNSURE);
            for (int i = 0; i < fw.size(); i++) {   // "10 dakika sonra saat 9'da": two times, not guessed
                Matcher k = TOKEN.matcher(fw.get(i));
                boolean amount = i + 1 < fw.size() && fw.get(i + 1).matches("dakika\\w*|dk|saat\\w*|bucuk\\w*|minutes?|min|hours?");   // "5 saat 30 dakika"
                if (k.matches() && !amount && (k.group(2) != null || k.group(3) != null || i > 0 && fw.get(i - 1).matches("saat|at"))) return no(UNSURE);
            }
            int at = (nowH * 60 + nowM + later) % (24 * 60);
            return new VoiceReminder(OK, at / 60, at % 60, 0, what(fw, ow));
        }

        int h = -1, m = 0, at = -1, minuteAt = -1;
        for (int i = 0; i < fw.size(); i++) {
            Matcher k = TOKEN.matcher(fw.get(i));
            if (!k.matches()) continue;
            boolean sure = k.group(2) != null || k.group(3) != null;
            boolean cue = i > 0 && fw.get(i - 1).matches("saat|sabah\\w*|aksam\\w*|gece\\w*|oglen\\w*|ogle|ogleyin|at")
                    || i + 1 < fw.size() && (fw.get(i + 1).startsWith("bucuk") || fw.get(i + 1).matches("\\d\\d(da|de|ta|te)"));   // "dokuz otuzda"
            if (!sure && !cue) continue;
            if (h >= 0) return no(UNSURE);   // two times: "sabah 6 ve akşam 6", "7 ile 8 arası"
            h = Integer.parseInt(k.group(1)); at = i;
            if (k.group(2) != null) m = Integer.parseInt(k.group(2));
            else if (k.group(3) == null && i + 1 < fw.size()) {   // "9 15'te", "9 30": the minutes said as a second number
                Matcher n = TOKEN.matcher(fw.get(i + 1));
                if (n.matches() && n.group(2) == null && n.group(1).length() == 2) { m = Integer.parseInt(n.group(1)); minuteAt = i + 1; i++; }
            }
            if (i + 1 < fw.size() && fw.get(i + 1).startsWith("bucuk")) { if (m != 0) return no(UNSURE); m = 30; }
        }
        for (int i = 0; i < fw.size(); i++) {   // any other number left ("saat 9'da 2", "7 ile 8"): not guessed, except "3 tane"
            if (i == at || i == minuteAt || !fw.get(i).matches("\\d+\\w*")) continue;
            if (i + 1 < fw.size() && fw.get(i + 1).matches("tane|adet|kez|defa|hap\\w*|tablet\\w*|bardak\\w*|damla\\w*")) continue;
            return no(UNSURE);
        }
        boolean noon = p.matches(".*\\b(oglen\\w*|ogle|ogleyin|noon)\\b.*") && !p.contains("ogleden sonra");
        if (h < 0 && noon) h = 12;
        if (h < 0) return no(NO_TIME);
        if (h > 23 || m > 59) return no(UNSURE);

        int periods = 0;
        boolean evening = p.matches(".*\\b(aksam\\w*|ogleden sonra|ikindi\\w*|evening|tonight)\\b.*"),
                pm = p.matches(".*\\b(pm|p m|afternoon)\\b.*"), am = p.matches(".*\\b(am|a m|in the morning)\\b.*"),
                night = p.matches(".*\\b(gece\\w*|night)\\b.*"), morning = p.matches(".*\\b(sabah\\w*|morning)\\b.*") && !am;
        for (boolean b : new boolean[]{evening, pm, am, night, morning, noon}) if (b) periods++;
        if (periods > 1) return no(UNSURE);
        if (morning || am) { if (h > 12) return no(UNSURE); if (am && h == 12) h = 0; }                 // "sabah 21": contradicts itself
        else if (pm) { if (h > 12) return no(UNSURE); if (h < 12) h += 12; }                            // 12 pm is noon
        else if (evening) { if (h <= 12) h = h == 12 ? 0 : h + 12; else if (h < 17) return no(UNSURE); } // akşam 12 is midnight
        else if (night) {                                                                                // gece 11 → 23, gece 2 → 02
            if (h == 12) h = 0; else if (h >= 9 && h <= 11) h += 12; else if (h >= 6 && h <= 8 || h > 12 && h < 21) return no(UNSURE);
        } else if (noon) {                                                                               // öğlen 2 → 14; öğlen 6 isn't noon
            if (h >= 1 && h <= 5) h += 12; else if (h != 12 && !(h >= 13 && h <= 17)) return no(UNSURE);
        }
        if (periods == 0 && days == 0 && h >= 1 && h <= 11) {   // "saat 9", once: the next nine o'clock, whichever comes first
            int now = nowH * 60 + nowM;
            if (h * 60 + m <= now && (h + 12) * 60 + m > now) h += 12;
        }
        return new VoiceReminder(OK, h, m, days, what(fw, ow));
    }

    /**
     * Minutes from now for "10 dakika sonra", "1 buçuk saat sonra", "5 saat 30 dakika sonra", "in 10 minutes";
     * 0 when the sentence says no such thing, -2 when it does but the amount can't be read.
     */
    static int later(List<String> w) {
        String p = String.join(" ", w);
        Matcher en = Pattern.compile("\\bin (\\d{1,4}|an|a|half an) (minute|min|hour)s?\\b").matcher(p);
        if (en.find()) {
            String n = en.group(1);
            boolean hour = en.group(2).startsWith("hour");
            if (n.equals("half an")) return hour ? 30 : -2;
            int v = n.matches("\\d+") ? Integer.parseInt(n) : 1;
            return hour ? v * 60 : v;
        }
        for (int s = 0; s < w.size(); s++) {
            if (!w.get(s).startsWith("sonra") || s == 0 || w.get(s - 1).equals("ogleden")) continue;
            int j = s - 1, mins = 0; boolean any = false;
            if (j >= 0 && w.get(j).matches("dakika\\w*|dk")) {
                if (j < 1) return -2;
                int n = amount(w.get(j - 1));
                if (n < 0) return -2;
                mins += n; any = true; j -= 2;
                if (j >= 0 && w.get(j).equals("ve")) j--;
            }
            if (j >= 0 && w.get(j).matches("saat\\w*")) {
                int half = 0, k = j - 1;
                if (k >= 0 && w.get(k).startsWith("bucuk")) { half = 30; k--; }
                if (k < 0) return -2;
                String n = w.get(k);
                if (n.equals("yarim")) { if (half > 0) return -2; mins += 30; }
                else { int v = amount(n); if (v < 0) return -2; mins += v * 60 + half; }
                any = true;
            }
            if (any) return mins > 0 ? mins : -2;
        }
        return 0;
    }

    private static int amount(String w) {
        if (w.matches("\\d{1,4}")) return Integer.parseInt(w);
        return w.equals("yarim") ? 30 : -1;
    }

    /** Number words to digits, in both lists alike: "on bir" → "11", "kırk beşte" → "45te". A suffix stays on the last word. */
    static void numbers(List<String> fw, List<String> ow) {
        for (int i = 0; i < fw.size(); i++) {
            int[] a = word(fw.get(i));
            if (a == null) continue;
            if (fw.get(i).equals("bir") && !(i + 1 < fw.size() && fw.get(i + 1).matches("bucuk\\w*|saat\\w*|dakika\\w*|dk") || i > 0 && fw.get(i - 1).equals("saat")))
                continue;   // "bir şey": the article, not one
            int value = a[0]; String suffix = a[1] == 1 ? suffixOf(fw.get(i)) : "";
            if (suffix.isEmpty() && value % 10 == 0 && value >= 10 && value <= 50 && i + 1 < fw.size()) {   // "on" + "bir"
                int[] b = word(fw.get(i + 1));
                if (b != null && b[0] >= 1 && b[0] <= 9) {
                    value += b[0];
                    suffix = b[1] == 1 ? suffixOf(fw.get(i + 1)) : "";
                    fw.remove(i + 1); ow.remove(i + 1);
                }
            }
            fw.set(i, value + suffix); ow.set(i, value + suffix);
        }
    }

    /** {value, 1 if it had a suffix} for "dokuz", "dokuzda", "onbir", "kırkbeşte"; null for any other word. */
    private static int[] word(String w) {
        int v = plain(w);
        if (v >= 0) return new int[]{v, 0};
        Matcher s = SUFFIX.matcher(w);
        if (s.matches() && (v = plain(s.group(1))) >= 0) return new int[]{v, 1};
        return null;
    }

    private static int plain(String w) {
        for (int i = 1; i < UNITS.length; i++) if (UNITS[i].equals(w)) return i;
        for (int t = 1; t < TENS.length; t++) {
            if (TENS[t].equals(w)) return t * 10;
            if (w.startsWith(TENS[t])) for (int u = 1; u < UNITS.length; u++) if (w.equals(TENS[t] + UNITS[u])) return t * 10 + u;
        }
        return -1;
    }

    private static String suffixOf(String w) {
        Matcher s = SUFFIX.matcher(w);
        return s.matches() ? s.group(2) : "";
    }

    private static final Pattern DROP = Pattern.compile("hatirlat\\w*|hatirlatma|hatirlatici\\w*|kur|ekle|remind|me|to|in|lutfen|bana|beni|bunu|saat|sabah\\w*|aksam\\w*|gece\\w*|oglen\\w*|ogle|ogleyin|ogleden|ikindi\\w*|sonra|her|gun\\w*|hergun\\w*|hafta|ici|sonu|bucuk\\w*|dakika\\w*|dk|icin|ki|ve|diye|tane|adet"
            + "|bu|karsi|sabaha|da|de|ta|te|every|day|daily|at|morning|evening|night|tonight|noon|afternoon|pm|am|the|an|a|half|of|oclock|minutes?|hours?|weekdays|weekends|yarim|\\d{1,4}(:\\d\\d)?\\w*");

    /** What to say at that time: the usual ones in their full words, otherwise the person's own words (letters and apostrophes kept). */
    static String what(List<String> fw, List<String> ow) {
        String q = " " + String.join(" ", fw) + " ";
        if (q.matches(".* (ilac\\w*|hap\\w*|medicine|pills?) .*")) return L.t("İlaç zamanı", "Medicine time");
        if (q.matches(".* (su|suyu|suyumu|suyunu|water) .*") || q.contains(" su icme")) return L.t("Su içme zamanı", "Time to drink water");
        if (q.matches(".* (yeme[kg]\\w*|meal|lunch|dinner) .*")) return L.t("Yemek zamanı", "Meal time");
        if (q.matches(".* (randevu\\w*|appointment) .*")) return L.t("Randevu var", "You have an appointment");
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < fw.size(); i++) if (!fw.get(i).isEmpty() && !DROP.matcher(fw.get(i)).matches()) b.append(b.length() > 0 ? " " : "").append(ow.get(i));
        if (b.length() == 0) return L.t("Hatırlatma", "Reminder");
        // "çöpü çıkarmayı (hatırlat)" → "Çöpü çıkar": the thing to do, as it should be said at that time
        String said = b.toString().replaceAll("(?<=\\S)(mayı|meyi|mamı|memi|masını|mesini|mamızı|memizi)$", "");
        return said.substring(0, 1).toUpperCase(new Locale("tr")) + said.substring(1);
    }

    static String fold(String s) {
        return s == null ? "" : s.toLowerCase(new Locale("tr")).replace('ı', 'i').replace('ç', 'c').replace('ş', 's')
                .replace('ğ', 'g').replace('ö', 'o').replace('ü', 'u').replace('â', 'a').trim();
    }
}
