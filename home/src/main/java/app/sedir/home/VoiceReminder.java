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
 *
 * A medicine at the wrong hour is worse than none, so nothing is guessed. Every word about time must be one this
 * reads: each part that is understood marks its words as used, and if any word about time is left over ("bir
 * hafta sonra", "günde iki kez", "hafta sonu hariç", "and 30 minutes") the sentence is refused and the person is
 * told how to say it. Pure, so it is unit tested.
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

    private static final Pattern TITLE = Pattern.compile(".* (sarki\\w*|film\\w*|klip\\w*|album\\w*|cal|calsana|song|movie|play) .*");
    private static final Pattern HAS_TIME = Pattern.compile(".*(\\d|\\b(dakika|saat|sabah|aksam|ogle|oglen|gece|minute|hour|morning|evening|noon)\\w*\\b"
            + "|\\b(bir|iki|uc|dort|bes|alti|yedi|sekiz|dokuz|on|yirmi|otuz|kirk|elli)\\w*(da|de|ta|te)\\b).*");

    /**
     * Whether this sentence asks for a reminder (then it is not a search): "… hatırlat", "hatırlatır mısın",
     * "hatırlatma kur", "remind me". A title with no time in it is a search: "Bana Hatırlat şarkısı"; with a time it
     * is a reminder: "akşam 8'de filmi izlemeyi hatırlat".
     */
    static boolean asks(String said) {
        String p = " " + fold(said).replaceAll("['’]", "") + " ";
        boolean verb = p.matches(".* hatirlat(ir|irsin|sana|in|iniz|abilir|abilirsin)? .*") || p.matches(".* (hatirlatma|hatirlatici) (kur|kurar|kursana|kurun|kurabilir\\w*|ekle|ekler|ekleyin|ekleyebilir\\w*) .*")
                || p.contains(" remind me ");
        return verb && (!TITLE.matcher(p).matches() || HAS_TIME.matcher(p).matches());
    }

    private static final String[] UNITS = {"", "bir", "iki", "uc", "dort", "bes", "alti", "yedi", "sekiz", "dokuz"};
    private static final String[] TENS = {"", "on", "yirmi", "otuz", "kirk", "elli"};
    private static final Pattern TOKEN = Pattern.compile("^(\\d{1,2})(?::(\\d{2}))?(da|de|ta|te)?$");
    private static final Pattern SUFFIX = Pattern.compile("^(.+?)(da|de|ta|te)$");
    private static final Pattern OTHER_DAY_WORDS = Pattern.compile(".*\\b(yeni yil\\w*|yil sonu\\w*|yil basi\\w*|sene sonu\\w*|sene basi\\w*|ay sonu\\w*|ay basi\\w*|bir ara|yarin\\w*|obur gun|ertesi gun|haftaya|gun sonra|hafta sonra|ay sonra|yil sonra|sonraki|pazartesi\\w*|sali\\w*|carsamba\\w*"
            + "|persembe\\w*|cuma\\w*|cumartesi\\w*|pazar|pazari|pazarlari|pazara|pazar gunu\\w*|itibaren|bayram\\w*|yilbasi\\w*|kandil\\w*|noel\\w*|dugun\\w*|dogum gunu\\w*|yildonum\\w*|ayin|ertesi\\w*|obur\\w*|gelecek\\w*"
            + "|ocak\\w*|subat\\w*|mart\\w*|nisan\\w*|mayis\\w*|haziran\\w*|temmuz\\w*|agustos\\w*|eylul\\w*|ekim\\w*|kasim\\w*|aralik\\w*"
            + "|christmas|birthday|anniversary|easter|thanksgiving|halloween|holidays?|january|february|march|april|june|july|august|september|october|november|december|fortnight|the first|\\d+(st|nd|rd|th)"
            + "|tomorrow|mondays?|tuesdays?|wednesdays?|thursdays?|fridays?|saturdays?|sundays?|next|in a week|in a month)\\b.*");
    /** Words about time; any of them left unread means the sentence says something this doesn't understand. */
    private static final Pattern TEMPORAL = Pattern.compile("her|hafta\\w*|haftaici\\w*|haftasonu\\w*|ay|aylik|ayda|gun\\w*|gunluk|sonra\\w*|once\\w*|kez|kere|defa|asiri|dakika\\w*|dk|saat\\w*|yarisi\\w*"
            + "|sabah\\w*|aksam\\w*|gece\\w*|oglen\\w*|ogle\\w*|ikindi\\w*|bucu[kg]\\w*|yarimda|haric\\w*|disinda|week\\w*|month\\w*|days?|daily|each|every|hours?|minutes?|mins?|half|twice|once|except"
            + "|morning|evening|night|tonight|noon|afternoon|am|pm|weekdays?|weekends?|o?clock"
            + "|(iki|uc|dort|bes|alti|yedi|sekiz|dokuz|yirmi|otuz|kirk|elli)(a|e|ya|ye|ye|da|de|ta|te|i|u|e)?|ona|onu"   // "otuza", "ikiye": a number word not read as a time
            + "|one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve|fifteen|twenty|thirty|forty|fifty|oh");

    /**
     * The reminder this sentence describes. {@code nowH:nowM} is the time now: "10 dakika sonra" counts from it,
     * and "saat 9" said for once means the next 9 o'clock to come (9 or 21).
     */
    static VoiceReminder parse(String said, int nowH, int nowM) {
        String o = (said == null ? "" : said.toLowerCase(new Locale("tr"))).replaceAll("(\\d)[.:](\\d\\d)", "$1:$2")
                .replaceAll("[?!.,;]", " ").replaceAll("\\b([ap]) m\\b", "$1m").replaceAll("\\s+", " ").trim();   // "a.m." → "am"
        if (o.isEmpty()) return no(NO_TIME);
        List<String> ow = new ArrayList<>(), fw = new ArrayList<>();
        for (String x : o.split(" ")) { ow.add(x); fw.add(fold(x).replaceAll("['’]", "")); }
        numbers(fw, ow);   // "on bir" → 11, "kırk beşte" → 45te, "dokuz otuzda" → 9 30da
        String p = String.join(" ", fw);
        if (OTHER_DAY_WORDS.matcher(p).matches()) return no(OTHER_DAY);   // a once-reminder rings today: never "tomorrow" set as today
        if (p.matches(".*\\byarim (dakika|dk)\\w*.*")) return no(UNSURE);   // half a minute, not thirty
        if (p.matches(".*\\b(sik sik|ara ara|ara sira|arasira|zaman zaman|defalarca|periyodik\\w*|dongu\\w*|dek|degin|durma|durmaksizin|boyuna|habire|kesintisiz|mutemadiyen|israr\\w*|arka arkaya|arkaarkaya|pes pese|pespese|ha bire|sikca|siklikla|ardi ardina|yineleyerek|sik|\\w+(asiya|esiye)"
                + "|again and again|repeatedly|over and over|constantly|continuously|nonstop|keep reminding)\\b.*"))
            return no(UNSURE);   // "ara ara", "kalkana dek": a repeat this does not read; never a once-reminder in its place
        if (p.matches(".*\\b(ceyrek|kala|quarter|past)\\b.*") || (" " + o + " ").matches(".* geçe\\w* .*")) return no(UNSURE);   // "geçe" folds to "gece"
        if (p.matches(".*\\b(degil\\w*|yok|olmadan|olmasin|olmayan\\w*|haric\\w*|disinda\\w*|ama|fakat|ancak|alma|kurma|ekleme|istemiyorum|istemem|neyse|gitsin|sakin|forget|scratch|hatirlatacak\\w*|tatil\\w*|unut|unutun|unutsana|unutalim|bos ver|vazgec\\w*|bosver\\w*|iptal\\w*|hayir|dur|yanlis\\w*|mi|mu|midnight|but|not|no|did|nevermind|cancel\\w*|dont|never|excluding|except\\w*|without|apart|other than)\\b.*"))
            return no(UNSURE);   // "hafta sonu değil", "but not on weekends": a negation is never guessed, it would turn the days around
        int n = fw.size();
        boolean[] used = new boolean[n];

        // days: "her gün", "hafta içi / içleri", "hafta sonu / sonları", "every day / weekday / weekend", "her sabah"
        boolean weekdays = false, weekends = false, daily = false, everyDay = false, oneWeekend = false;   // everyDay: "her gün" / "every day" said in so many words
        for (int i = 0; i < n; i++) {
            String w = fw.get(i), next = i + 1 < n ? fw.get(i + 1) : "";
            if (w.equals("hafta") && next.matches("icinde\\w*")) return no(UNSURE);   // "hafta içinde": some day this week
            if (w.equals("hafta") && next.matches("ici\\w*|icleri\\w*")) { weekdays = true; used[i] = used[i + 1] = true; }
            else if (w.equals("hafta") && next.matches("sonu\\w*|sonlari\\w*")) { weekends = true; used[i] = used[i + 1] = true; if (!next.startsWith("sonlari")) oneWeekend = true; }
            else if (w.matches("haftaici\\w*|weekdays?|workdays?")) { weekdays = true; used[i] = true; }
            else if (w.matches("haftasonu\\w*|haftasonlari\\w*|weekends?")) { weekends = true; used[i] = true; if (!w.matches("haftasonlari\\w*|weekends")) oneWeekend = true; }
            else if (w.matches("hergun\\w*|daily|gunluk|everyday")) { daily = everyDay = true; used[i] = true; }
            else if (w.matches("sabahlari\\w*|aksamlari\\w*|geceleri\\w*|ogleleri\\w*|oglenleri\\w*|mornings|evenings|nights")) daily = true;   // "sabahları 8'de": every morning
            else if (w.equals("her") && next.matches("gun\\w*|sabah|aksam|ogle\\w*|oglen\\w*|gece")) { daily = true; used[i] = true; if (next.startsWith("gun")) { used[i + 1] = true; everyDay = true; } }
            else if (w.matches("every|each") && next.matches("days?|morning|evening|night|afternoon")) { daily = true; used[i] = true; if (next.startsWith("day")) { used[i + 1] = true; everyDay = true; } }
            if ((w.equals("every") || w.equals("on")) && next.matches("weekdays?|weekends?")) used[i] = true;
        }
        if (weekdays && weekends) return no(UNSURE);
        if (p.matches(".*\\b(bu hafta\\w*|this week\\w*|this weekend)\\b.*")) return no(UNSURE);   // this one weekend, not every
        if (oneWeekend && !p.matches(".*\\b(her|every)\\b.*")) return no(UNSURE);   // "hafta sonu randevum var": one weekend or every? said "hafta sonları" / "her hafta sonu"
        if (everyDay && (weekdays || weekends)) return no(UNSURE);   // "her gün, hafta sonları dahil / hariç / tatil": which days is not guessed
        int days = weekdays ? 0x1F : weekends ? 0x60 : daily ? 0x7F : 0;   // "hafta içi her sabah": weekdays, not every day
        if (weekdays || weekends) for (int i = 0; i < n; i++) if (fw.get(i).equals("her") || fw.get(i).matches("gun\\w*") && i > 0 && fw.get(i - 1).equals("her")) used[i] = true;

        int later = later(fw, used);
        if (later == -2) return no(UNSURE);
        int h = -1, m = 0;
        if (later > 0) {
            if (later > 24 * 60) return no(UNSURE);
            int again = -1, agains = 0;   // "10 dakika sonra yine hatırlat": once more, in 10 minutes; "tekrar tekrar" (over and over) is still not read
            for (int i = 0; i < n; i++) if (!used[i] && fw.get(i).matches("yine|tekrar|gene")) { again = i; agains++; }
            boolean tail = false;   // "tekrar hatırlat ısrarla / ben gelene değin": something said after the verb may make it a repeat
            for (int i = 0, verb = -1; i < n; i++) {
                if (verb < 0 && fw.get(i).startsWith("hatirlat")) verb = i;
                else if (verb >= 0 && !FILLER.matcher(fw.get(i)).matches()) tail = true;
            }
            boolean plain = true;   // besides the time and the again-word, only fillers and the thing to do ("ilacımı", "annemi aramayı"): "sıkça", "ardı ardına", "ha bire" are not read
            for (int i = 0; i < n; i++) {
                String w = fw.get(i);
                if (i == again || used[i] || FILLER.matcher(w).matches()) continue;
                if (!w.matches("\\w+(i|u|yi|yu|ni|nu|mayi|meyi|mami|memi)") || w.matches("\\w*(li|lu)")) plain = false;
            }
            if (agains == 1 && plain && !tail && !p.matches(".*\\bbir daha\\b.*")) used[again] = true;
            for (int i = 0; i < n; i++) {   // "yemekten yarım saat sonra", "uyandıktan 10 dakika sonra", "after dinner": from that, not from now
                String w = fw.get(i);
                if (!used[i] && (w.matches("\\w{2,}(dan|den|tan|ten)") || w.matches("\\w+(ince|inca|unca|unce)") || w.matches("after|before|when|once|until"))) return no(UNSURE);
            }
            int at = (nowH * 60 + nowM + later) % (24 * 60);
            h = at / 60; m = at % 60; days = days == 0 ? 0 : -1;   // "every day in 10 minutes": not read
            if (days < 0) return no(UNSURE);
        } else {
            int at = -1;
            for (int i = 0; i < n; i++) {
                Matcher k = TOKEN.matcher(fw.get(i));
                if (!k.matches()) continue;
                boolean sure = k.group(2) != null || k.group(3) != null;
                boolean cue = i > 0 && fw.get(i - 1).matches("saat|sabah\\w*|aksam\\w*|gece\\w*|oglen\\w*|ogle|ogleyin|at")
                        || i + 1 < n && (fw.get(i + 1).matches("bucu[kg]\\w*") || fw.get(i + 1).equals("yarimda") || fw.get(i + 1).matches("\\d\\d(da|de|ta|te)") || fw.get(i + 1).matches("am|pm|oclock"));
                if (!sure && !cue) continue;
                if (h >= 0) return no(UNSURE);   // two times: "sabah 6 ve akşam 6", "7 ile 8 arası"
                h = Integer.parseInt(k.group(1)); at = i; used[i] = true;
                if (i > 0 && fw.get(i - 1).matches("saat|at")) used[i - 1] = true;
                if (k.group(2) != null) m = Integer.parseInt(k.group(2));
                else if (k.group(3) == null && i + 1 < n) {   // "9 15'te", "9 30": the minutes said as a second number
                    Matcher q = TOKEN.matcher(fw.get(i + 1));
                    if (q.matches() && q.group(2) == null && q.group(1).length() == 2) { m = Integer.parseInt(q.group(1)); used[i + 1] = true; i++; }
                }
                boolean halfPast = i + 1 < n && (fw.get(i + 1).matches("bucu[kg]\\w*") || k.group(3) == null && fw.get(i + 1).equals("yarimda"));   // "9 yarımda"; "9'da yarım hap" is a dose
                if (halfPast) { if (m != 0) return no(UNSURE); m = 30; used[i + 1] = true; }
                if (i + 1 < n && fw.get(i + 1).equals("oclock")) used[i + 1] = true;
            }
            if (h < 0) {
                for (int i = 0; i + 1 < n; i++) if (fw.get(i).startsWith("gece") && fw.get(i + 1).startsWith("yarisi")) { h = 0; used[i] = used[i + 1] = true; }   // "gece yarısı"
            }
        }
        for (int i = 0; i < n; i++) {   // any other number left ("saat 9'da 2", "7 ile 8"): not guessed, except "3 tane"
            if (used[i] || !fw.get(i).matches("\\d+\\w*")) continue;
            if (i + 1 < n && fw.get(i + 1).matches("tane|adet|hap\\w*|tablet\\w*|bardak\\w*|damla\\w*|pills?|glass\\w*")) continue;
            return no(UNSURE);
        }

        // the part of the day: marks its words, then moves the hour
        boolean evening = false, afternoon = false, pm = false, am = false, night = false, morning = false, noon = false;
        for (int i = 0; i < n; i++) {
            String w = fw.get(i), next = i + 1 < n ? fw.get(i + 1) : "";
            if (w.equals("ogleden") && next.startsWith("sonra")) { afternoon = true; used[i] = used[i + 1] = true; }
            else if (w.matches("aksam\\w*|evening\\w*|tonight|nights")) { evening = true; used[i] = true; }
            else if (w.matches("ikindi\\w*|afternoon\\w*")) { afternoon = true; used[i] = true; }
            else if (w.equals("pm")) { pm = true; used[i] = true; }
            else if (w.equals("am")) { am = true; used[i] = true; }
            else if (w.matches("gece\\w*|night") && !used[i]) { night = true; used[i] = true; }
            else if (w.matches("sabah\\w*|mornings?")) { morning = true; used[i] = true; }
            else if (w.matches("oglen\\w*|ogle|ogleyin|noon")) { noon = true; used[i] = true; }
            if (w.equals("in") && next.equals("the") && i + 2 < n && fw.get(i + 2).matches("morning|afternoon|evening")) used[i] = used[i + 1] = true;
        }
        if (morning && am) morning = false;
        int periods = 0;
        for (boolean b : new boolean[]{evening, afternoon, pm, am, night, morning, noon}) if (b) periods++;
        if (periods > 1) return no(UNSURE);
        if (later > 0) {
            if (periods > 0) return no(UNSURE);   // "akşam 10 dakika sonra": not read
        } else {
            if (h < 0 && noon) {
                h = 12;
                for (int i = 1; i < n; i++) if (!used[i] && fw.get(i).equals("yarimda") && fw.get(i - 1).matches("oglen|ogle|ogleyin")) { m = 30; used[i] = true; }   // "öğlen yarımda": 12:30; "öğlen yarım hap": a dose
            }
            if (h < 0) return no(NO_TIME);
            if (h > 23 || m > 59) return no(UNSURE);
            if (morning || am) { if (h > 12) return no(UNSURE); if (am && h == 12) h = 0; }                 // "sabah 21": contradicts itself
            else if (pm) { if (h > 12) return no(UNSURE); if (h < 12) h += 12; }                            // 12 pm is noon
            else if (afternoon) { if (h >= 1 && h <= 6) h += 12; else if (h != 12 && !(h >= 13 && h <= 18)) return no(UNSURE); }   // "öğleden sonra 12" is noon; "11" isn't afternoon
            else if (evening) {   // akşam 8 → 20, akşam 12 → 00:00; "akşam 1" / "tonight at 1" could be 01:00 or 13:00: not guessed
                if (h >= 5 && h <= 11) h += 12; else if (h == 12) h = 0; else if (h < 5 || h < 17) return no(UNSURE);
            }
            else if (night) {                                                                                // gece 11 → 23, gece 2 → 02
                if (h == 12) h = 0; else if (h >= 9 && h <= 11) h += 12; else if (h >= 6 && h <= 8 || h > 12 && h < 21) return no(UNSURE);
            } else if (noon) {                                                                               // öğlen 2 → 14; öğlen 6 isn't noon
                if (h >= 1 && h <= 5) h += 12; else if (h != 12 && !(h >= 13 && h <= 17)) return no(UNSURE);
            }
            if (periods == 0 && days != 0 && h >= 1 && h <= 6) return no(UNSURE);
            if (periods == 0 && days == 0 && h == 12 && 12 * 60 + m <= nowH * 60 + nowM) return no(UNSURE);   // "saat 12" in the afternoon: tomorrow's noon or tonight's midnight   // "her gün saat 2": two at night or in the afternoon, not guessed
            if (periods == 0 && days == 0 && h >= 1 && h <= 11) {   // "saat 9", once: the next nine o'clock, whichever comes first
                int now = nowH * 60 + nowM;
                if (h * 60 + m <= now && (h + 12) * 60 + m > now) h += 12;
                if (h < 7) return no(UNSURE);   // "saat 3'te" said in the afternoon would be 03:00: night is said, not guessed
            }
        }

        boolean today = false;
        for (int i = 0; i < n; i++) {
            if (fw.get(i).matches("bugun\\w*|today")) { today = true; used[i] = true; }
            if (fw.get(i).matches("bu|this") && i + 1 < n && fw.get(i + 1).matches("sabah\\w*|aksam\\w*|ogle\\w*|oglen\\w*|gece\\w*|morning|evening|afternoon|night")) { today = true; used[i] = true; }   // "bu sabah": today's
        }
        if (today && (days != 0 || h * 60 + m <= nowH * 60 + nowM)) return no(UNSURE);   // "bugün sabah 9" at 10:00 would be tomorrow
        for (int i = 0; i < n; i++) if (!used[i] && TEMPORAL.matcher(fw.get(i)).matches()) return no(UNSURE);   // a word about time left unread
        boolean english = p.contains("remind");
        for (int i = 0; i < n; i++) {   // "kurbanda", "on beşinde", "maaş yattığında", "yatarken": a when or where not understood; not guessed as today
            String w = fw.get(i);
            if (!used[i] && !english && WHEN.matcher(w).matches() && !FILLER.matcher(w).matches()) return no(UNSURE);
            if (!used[i] && (OTHER_WHEN.matcher(w).matches() || DAY_WORDS.matcher(w).matches())) return no(UNSURE);
            if (!used[i] && english && w.matches("before|after|until|till|always|forever")) return no(UNSURE);   // "the night before", "remind me always"
            if (!used[i] && w.matches("on|in|during|until|till|by|after|before|when|this|next|last") && english && i + 1 < n && !used[i + 1]) return no(UNSURE);   // "on the fifth", "in may"
        }
        if (weekdays || weekends) {   // which days, said with anything more ("dahil", "da", "tatil", "hatırlatma", "too", "off"): not guessed
            for (int i = 0; i < n; i++) {
                String w = fw.get(i);
                if (used[i] || DAYS_OK.matcher(w).matches() || MEDICINE.matcher(w).matches() || WATER.matcher(w).matches() || MEAL.matcher(w).matches() || APPOINTMENT.matcher(w).matches()) continue;
                return no(UNSURE);
            }
        }
        return new VoiceReminder(OK, h, m, days, what(fw, ow, used));
    }

    /**
     * Minutes from now for "10 dakika sonra", "1 buçuk saat sonra", "5 saat 30 dakika sonra", "in 10 minutes",
     * "in 1 hour and 30 minutes", "in an hour and a half"; 0 when the sentence says no such thing, -2 when it does
     * but the amount can't be read. The words read are marked in {@code used}.
     */
    static int later(List<String> w, boolean[] used) {
        int n = w.size();
        for (int i = 0; i + 2 < n; i++) {   // English: "in N hour(s) [and] [M minute(s) | a half]", "in N minute(s)", "in half an hour"
            if (!w.get(i).equals("in")) continue;
            int j = i + 1, mins;
            if (w.get(j).equals("half") && j + 2 < n && w.get(j + 1).equals("an") && w.get(j + 2).matches("hours?")) { mins = 30; j += 3; }
            else {
                int v = w.get(j).matches("an|a") ? 1 : w.get(j).matches("\\d{1,4}") ? Integer.parseInt(w.get(j)) : -1;
                if (v < 0 || j + 1 >= n) continue;
                String unit = w.get(j + 1);
                if (unit.matches("hours?")) mins = v * 60;
                else if (unit.matches("minutes?|mins?")) mins = v;
                else continue;
                j += 2;
                if (unit.startsWith("hour")) {
                    int k = j < n && w.get(j).equals("and") ? j + 1 : j;
                    if (k + 1 < n && w.get(k).equals("a") && w.get(k + 1).equals("half")) { mins += 30; j = k + 2; }
                    else if (k + 1 < n && w.get(k).matches("\\d{1,2}") && w.get(k + 1).matches("minutes?|mins?")) { mins += Integer.parseInt(w.get(k)); j = k + 2; }
                }
            }
            for (int k = i; k < j; k++) used[k] = true;
            return mins > 0 ? mins : -2;
        }
        for (int s = 0; s < n; s++) {   // Turkish: "[N [buçuk] saat] [ve] [M dakika] sonra"
            if (!w.get(s).startsWith("sonra") || s == 0 || w.get(s - 1).equals("ogleden")) continue;
            int j = s - 1, mins = 0; boolean any = false;
            List<Integer> took = new ArrayList<>();
            if (j >= 0 && w.get(j).matches("dakika\\w*|dk")) {
                if (j < 1) return -2;
                int v = amount(w.get(j - 1));
                if (v < 0) return -2;
                mins += v; any = true; took.add(j); took.add(j - 1); j -= 2;
                if (j >= 0 && w.get(j).equals("ve")) { took.add(j); j--; }
            }
            if (j >= 0 && w.get(j).matches("saat\\w*")) {
                int half = 0, k = j - 1;
                took.add(j);
                if (k >= 0 && w.get(k).matches("bucu[kg]\\w*")) { half = 30; took.add(k); k--; }
                if (k < 0) return -2;
                String v = w.get(k);
                if (v.equals("yarim")) { if (half > 0) return -2; mins += 30; }
                else { int a = amount(v); if (a < 0) return -2; mins += a * 60 + half; }
                took.add(k); any = true;
            }
            if (any) {
                used[s] = true;
                for (int k : took) used[k] = true;
                return mins > 0 ? mins : -2;
            }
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
            String w = fw.get(i), next = i + 1 < fw.size() ? fw.get(i + 1) : "", prev = i > 0 ? fw.get(i - 1) : "";
            boolean timeNear = next.matches("bucuk\\w*|saat\\w*|dakika\\w*|dk") || prev.equals("saat");
            if (w.equals("bir") && !timeNear) continue;   // "bir şey": the article, not one
            boolean partOfDay = prev.matches("sabah\\w*|aksam\\w*|gece\\w*|oglen\\w*|ogle|ogleyin") || next.matches("bucuk\\w*|yarimda");
            if (w.matches("onda|birde|ikide") && !timeNear && !partOfDay) continue;   // "anahtar onda", "bir de": words, not "at ten"
            if (w.equals("on") && !timeNear && !(word(next) != null && word(next)[0] >= 1 && word(next)[0] <= 9)) continue;   // "on weekdays"
            int value = a[0]; String suffix = a[1] == 1 ? suffixOf(w) : "";
            if (suffix.isEmpty() && value % 10 == 0 && value >= 10 && value <= 50 && i + 1 < fw.size()) {   // "on" + "bir"
                int[] b = word(next);
                if (b != null && b[0] >= 1 && b[0] <= 9) {
                    value += b[0];
                    suffix = b[1] == 1 ? suffixOf(next) : "";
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

    /** All a weekday or weekend sentence may hold besides its time and the usual reminders: no "da", no "dahil", no "too". */
    private static final Pattern DAYS_OK = Pattern.compile("hatirlat|hatirlatir|hatirlatsana|hatirlatin|hatirlatiniz|hatirlatabilir\\w*|misin|musun|misiniz|musunuz|remind|me|to|lutfen|please|bana|beni|saat|at|the|an|a|of|on|in|every|her|kur|ekle|hatirlatici");

    /** Days, nights and repeats the parser does not read, in any language. */
    private static final Pattern OTHER_WHEN = Pattern.compile("kadir|berat|regaip|regaib|aysonu\\w*|yilsonu\\w*|yilbasi\\w*|duzenli\\w*|tekrar\\w*|yine|artik|mevlid\\w*|mevlut\\w*|mirac\\w*|nevruz\\w*|hidrellez\\w*|paskalya\\w*|aybasi\\w*|ayortasi\\w*|ay sonu\\w*"
            + "|evvelsi|evvelki|oteki|diger|baska|gene|hep|surekli|daima|devamli|bitene|bitinceye|kadar"
            + "|(bir|iki|uc|dort|bes|alti|yedi|sekiz|dokuz|on|yirmi|otuz)(i|u|si|su)|(on|yirmi)(bir|iki|uc|dort|bes|alti|yedi|sekiz|dokuz)(i|u|si|su)"
            + "|sixth|seventh|eighth|ninth|eleventh|twelfth|first|mon|wed|sun|thu|tue");

    /** An unread word saying when or where: a locative, "-ken", "-ınca", "-dığında". */
    private static final Pattern WHEN = Pattern.compile(".{2,}(da|de|ta|te|ken|inca|ince|unca|unce|dikce|dukce|tikce|digi\\w*|tigi\\w*|dugu\\w*|tugu\\w*|diginda|tiginda|dugunda|tugunda)");
    /** Other days in so many words, in either language: never set as today. */
    private static final Pattern DAY_WORDS = Pattern.compile("seneye|dun|yazin|kisin|dahaki|kurban\\w*|arife\\w*|ramazan\\w*|oruc\\w*"
            + "|xmas|eid|ramadan|vacation|payday|sometime|someday|yesterday|summer|winter|spring|autumn|tues|thurs|fri|sat|new|year\\w*|fifth|second|third|fourth|tenth|twentieth|\\w+(teenth|tieth)");

    /** Words that carry nothing to say at that time. */
    private static final Pattern FILLER = Pattern.compile("hatirlat\\w*|hatirlatma|hatirlatici\\w*|kur|ekle|remind|me|to|lutfen|bana|beni|bunu|icin|ki|ve|diye|tane|adet|bu|karsi|da|de|ta|te|unutma|unutmayayim|unutmamami|unutmayin|civari\\w*|sularinda"
            + "|misin|musun|misiniz|musunuz|mi|please|the|an|a|of|at|in|on|and|this|sadece|yalnizca|yalniz|only|just|gibi|civari\\w*|sularinda|around|about|\\d{1,4}(:\\d\\d)?\\w*");

    /** What to say at that time: the usual ones in their full words, otherwise the person's own words (letters and apostrophes kept). */
    private static final Pattern MEDICINE = Pattern.compile("ilac\\w*|hap\\w*|medicine\\w*|medication\\w*|pills?|al|almayi|almami|almamizi|alayim|ic|icmeyi|icmemi|kullan\\w*|take|my");
    private static final Pattern WATER = Pattern.compile("su|suyu|suyumu|suyunu|water|ic|icmeyi|icmemi|icmek|icme|drink\\w*|bir|bardak\\w*|my");
    private static final Pattern MEAL = Pattern.compile("yeme[kg]\\w*|ye|yemeyi|yememi|meal|lunch|dinner|eat\\w*|my|have");
    private static final Pattern APPOINTMENT = Pattern.compile("randevu\\w*|var|appointment\\w*|my|have");

    /**
     * What to say at that time: "İlaç zamanı" and the like only when the sentence is about that alone ("ilacımı
     * almayı"); otherwise the person's own words, letters and apostrophes kept ("Annemin ilacını ver").
     */
    static String what(List<String> fw, List<String> ow, boolean[] used) {
        List<String> own = new ArrayList<>(), ownSaid = new ArrayList<>();
        for (int i = 0; i < fw.size(); i++) if (!used[i] && !fw.get(i).isEmpty() && !FILLER.matcher(fw.get(i)).matches()) { own.add(fw.get(i)); ownSaid.add(ow.get(i)); }
        if (only(own, MEDICINE, "ilac\\w*|hap\\w*|medicine\\w*|medication\\w*|pills?")) return L.t("İlaç zamanı", "Medicine time");
        if (only(own, WATER, "su|suyu|suyumu|suyunu|water") && own.stream().anyMatch(w -> w.matches("ic|icmeyi|icmemi|icmek|icme|drink\\w*"))) return L.t("Su içme zamanı", "Time to drink water");
        if (only(own, MEAL, "yeme[kg]\\w*|meal|lunch|dinner")) return L.t("Yemek zamanı", "Meal time");
        if (only(own, APPOINTMENT, "randevu\\w*|appointment\\w*")) return L.t("Randevu var", "You have an appointment");
        if (ownSaid.isEmpty()) return L.t("Hatırlatma", "Reminder");
        // "çöpü çıkarmayı (hatırlat)" → "Çöpü çıkar": the thing to do, as it should be said at that time
        String said = String.join(" ", ownSaid).replaceAll("(?<=\\S)(mayı|meyi|mamı|memi|masını|mesini|mamızı|memizi)$", "");
        return said.substring(0, 1).toUpperCase(new Locale("tr")) + said.substring(1);
    }

    /** Every word is one of {@code allowed} and at least one is the {@code key} word itself. */
    private static boolean only(List<String> words, Pattern allowed, String key) {
        boolean keyed = false;
        for (String w : words) { if (!allowed.matcher(w).matches()) return false; if (w.matches(key)) keyed = true; }
        return keyed;
    }

    static String fold(String s) {
        return s == null ? "" : s.toLowerCase(new Locale("tr")).replace('ı', 'i').replace('ç', 'c').replace('ş', 's')
                .replace('ğ', 'g').replace('ö', 'o').replace('ü', 'u').replace('â', 'a').trim();
    }
}
