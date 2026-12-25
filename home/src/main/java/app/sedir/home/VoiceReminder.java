package app.sedir.home;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A talking reminder set by voice: "saat 9'da ilacımı hatırlat", "her gün akşam 8 buçukta su içmeyi hatırlat",
 * "10 dakika sonra hatırlat". For someone who can't move through a menu, the whole reminder is one sentence.
 * The result is said back in full ("her gün saat 20:30, Su içme zamanı") so a misheard time is caught at once.
 * Pure, so it is unit tested.
 */
final class VoiceReminder {
    final int hour, minute, days;   // days as in Reminders.Item: 0 once, 0x7F every day …
    final String text;

    private VoiceReminder(int hour, int minute, int days, String text) {
        this.hour = hour; this.minute = minute; this.days = days; this.text = text;
    }

    /** Whether this sentence asks for a reminder at all (then it is never a search). */
    static boolean asks(String said) {
        String p = " " + fold(said) + " ";
        return p.matches(".* hatirlat\\w* .*") || p.contains(" remind me ");
    }

    private static final String[] NUM = {"", "bir", "iki", "uc", "dort", "bes", "alti", "yedi", "sekiz", "dokuz", "on", "onbir", "oniki"};
    private static final Pattern TOKEN = Pattern.compile("^(\\d{1,2})(?::(\\d{2}))?(da|de|ta|te)?$");
    private static final Pattern LATER = Pattern.compile("(?:^| )(\\d{1,3}|yarim|bir|iki|uc|bes|on|onbes|yirmi|otuz) (dakika|dk|saat)\\w* sonra(?: |$)");

    /**
     * The reminder this sentence describes, or null when no time can be heard in it. {@code nowH:nowM} is the time
     * now: "10 dakika sonra" counts from it, and "saat 9" said for once means the next 9 o'clock to come (9 or 21).
     */
    static VoiceReminder parse(String said, int nowH, int nowM) {
        String o = tidy(said == null ? "" : said.toLowerCase(new Locale("tr"))), p = fold(o);   // same words, letter for letter
        if (p.matches(".*\\b(yarin|tomorrow)\\b.*")) return null;   // a once-reminder rings at the next such time: not tomorrow's
        int days = p.matches(".*\\bher ?gun\\w*\\b.*") || p.contains("every day") || p.contains("daily") ? 0x7F
                : p.contains("hafta ici") || p.contains("weekdays") ? 0x1F
                : p.contains("hafta sonu") || p.contains("weekends") ? 0x60 : 0;
        int h = -1, m = 0;
        Matcher later = LATER.matcher(p);
        if (later.find()) {
            String n = later.group(1);
            int amount = n.equals("yarim") ? 30 : n.matches("\\d+") ? Integer.parseInt(n) : word(n);
            int mins = later.group(2).startsWith("saat") ? (n.equals("yarim") ? 30 : amount * 60) : amount;
            if (mins <= 0 || mins > 24 * 60) return null;
            int at = (nowH * 60 + nowM + mins) % (24 * 60);
            return new VoiceReminder(at / 60, at % 60, 0, what(p, o));
        }
        String[] w = p.split(" ");
        for (int i = 0; i < w.length && h < 0; i++) {
            String t = w[i];
            Matcher k = TOKEN.matcher(t);
            int n = -1, mm = 0; boolean sure;
            if (k.matches()) {
                n = Integer.parseInt(k.group(1));
                if (k.group(2) != null) mm = Integer.parseInt(k.group(2));
                sure = k.group(2) != null || k.group(3) != null;
            } else {
                String root = t.replaceAll("(da|de|ta|te)$", "");
                n = word(root);
                sure = n > 0 && !root.equals(t);
            }
            boolean cue = i > 0 && w[i - 1].matches("saat|sabah\\w*|aksam\\w*|gece\\w*|oglen\\w*|ogle|sonra") || i + 1 < w.length && w[i + 1].startsWith("bucuk");
            if (n < 0 || (!sure && !cue)) continue;
            if (i + 1 < w.length && w[i + 1].startsWith("bucuk") || t.startsWith("bucuk")) mm = 30;
            h = n; m = mm;
        }
        if (h < 0 && p.matches(".*\\b(oglen|oglende|ogle)\\b.*") && !p.contains("ogleden sonra")) h = 12;
        if (h < 0 || h > 23 || m > 59) return null;
        boolean period = false;
        if (h <= 12) {
            if (p.matches(".*\\b(aksam\\w*|ogleden sonra|ikindi\\w*)\\b.*")) { if (h < 12) h += 12; period = true; }
            else if (p.matches(".*\\bgece\\w*\\b.*")) { if (h >= 6 && h < 12) h += 12; else if (h == 12) h = 0; period = true; }
            else if (p.matches(".*\\b(sabah\\w*|oglen\\w*|ogle)\\b.*")) period = true;
        }
        if (!period && days == 0 && h >= 1 && h <= 11) {   // "saat 9", once: the next nine o'clock, whichever comes first
            int now = nowH * 60 + nowM;
            if (h * 60 + m <= now && (h + 12) * 60 + m > now) h += 12;
        }
        return new VoiceReminder(h, m, days, what(p, o));
    }

    private static final Pattern DROP = Pattern.compile("hatirlat\\w*|remind|me|to|lutfen|bana|beni|bunu|saat|sabah\\w*|aksam\\w*|gece\\w*|oglen\\w*|ogle|ogleden|ikindi\\w*|sonra|her|gun\\w*|hergun\\w*|hafta|ici|sonu|bucuk\\w*|dakika\\w*|dk|icin|ki|ve|diye|every|day|daily|at|"
            + "\\d{1,3}(:\\d\\d)?(da|de|ta|te)?|(bir|iki|uc|dort|bes|alti|yedi|sekiz|dokuz|on|onbir|oniki|onbes|yirmi|otuz|yarim)(da|de|ta|te)?");

    /** What to say at that time: the usual ones in their full words, otherwise the person's own words (from {@code o}, letters kept). */
    static String what(String p, String o) {
        String q = " " + p + " ";
        if (q.matches(".* ilac\\w* .*")) return L.t("İlaç zamanı", "Medicine time");
        if (q.matches(".* (su|suyu|suyumu|suyunu) .*") || q.contains(" su icme")) return L.t("Su içme zamanı", "Time to drink water");
        if (q.matches(".* yeme[kg]\\w* .*")) return L.t("Yemek zamanı", "Meal time");
        if (q.matches(".* randevu\\w* .*")) return L.t("Randevu var", "You have an appointment");
        String[] fw = p.split(" "), ow = o.split(" ");
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < fw.length && i < ow.length; i++) if (!fw[i].isEmpty() && !DROP.matcher(fw[i]).matches()) b.append(b.length() > 0 ? " " : "").append(ow[i]);
        if (b.length() == 0) return L.t("Hatırlatma", "Reminder");
        // "çöpü çıkarmayı (hatırlat)" → "Çöpü çıkar": the thing to do, as it should be said at that time
        String said = b.toString().replaceAll("(?<=\\S)(mayı|meyi|mamı|memi|masını|mesini|mamızı|memizi)$", "");
        return said.substring(0, 1).toUpperCase(new Locale("tr")) + said.substring(1);
    }

    private static String tidy(String s) {
        return s.replaceAll("(\\d)[.:](\\d\\d)", "$1:$2").replaceAll("['’]", "").replaceAll("[?!.,]", " ").replaceAll("\\s+", " ").trim();
    }

    private static int word(String w) {
        for (int i = 1; i < NUM.length; i++) if (NUM[i].equals(w)) return i;
        switch (w) { case "on bir": return 11; case "onbes": return 15; case "yirmi": return 20; case "otuz": return 30; default: return -1; }
    }

    static String fold(String s) {
        return s == null ? "" : s.toLowerCase(new Locale("tr")).replace('ı', 'i').replace('ç', 'c').replace('ş', 's')
                .replace('ğ', 'g').replace('ö', 'o').replace('ü', 'u').replace('â', 'a').trim();
    }
}
