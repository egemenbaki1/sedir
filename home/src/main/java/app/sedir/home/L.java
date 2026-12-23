package app.sedir.home;

import android.content.Context;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import org.json.JSONObject;

/**
 * Sedir Home's language. Texts are written in place as {@code L.t("Türkçe", "English")}: Turkish when the TV
 * speaks Turkish, otherwise the English text, or its translation from {@code assets/i18n/<language>.json}
 * (keys are the English texts) when the app ships one for the TV's language. A text missing from a table
 * shows in English. A language ships only once its table covers every text (scripts/i18n-eksik.py).
 */
final class L {
    private L() { }

    private static final Locale TR = new Locale("tr", "TR");
    /** Tables loaded so far, by language; an empty map means "no table for this language". */
    private static final Map<String, Map<String, String>> TABLES = new HashMap<>();
    private static Context app;

    /** Called once from SedirApp, so tables can be read from the APK's assets. */
    static void init(Context c) { app = c.getApplicationContext(); }

    static boolean tr() { return "tr".equals(Locale.getDefault().getLanguage()); }

    static String t(String tr, String en) {
        String lang = Locale.getDefault().getLanguage();
        if ("tr".equals(lang)) return tr;
        if ("en".equals(lang)) return en;
        String s = table(lang).get(en);
        return s != null ? s : en;
    }

    /** Locale for dates, upper-casing and speech, matching {@link #t}. */
    static Locale locale() {
        if (tr()) return TR;
        Locale d = Locale.getDefault();
        return !table(d.getLanguage()).isEmpty() ? d : Locale.UK;
    }

    private static synchronized Map<String, String> table(String lang) {
        Map<String, String> m = TABLES.get(lang);
        if (m != null) return m;
        m = Collections.emptyMap();
        if (app != null && lang.matches("[a-z]{2,3}")) {
            try (InputStream in = app.getAssets().open("i18n/" + lang + ".json")) {
                java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                for (int n; (n = in.read(buf)) > 0; ) b.write(buf, 0, n);
                m = parse(new String(b.toByteArray(), StandardCharsets.UTF_8));
            } catch (Exception ignored) { }   // no table for this language: English
        }
        TABLES.put(lang, m);
        return m;
    }

    /** A table file: {"English text": "translation", …}; empty or non-text values are skipped. */
    static Map<String, String> parse(String json) {
        Map<String, String> out = new HashMap<>();
        try {
            JSONObject o = new JSONObject(json);
            for (java.util.Iterator<String> it = o.keys(); it.hasNext(); ) {
                String k = it.next();
                Object v = o.opt(k);
                if (v instanceof String && !((String) v).trim().isEmpty()) out.put(k, (String) v);
            }
        } catch (Exception ignored) { }
        return out;
    }

    /** Tests: use this table for a language. */
    static synchronized void use(String lang, Map<String, String> table) { TABLES.put(lang, table); }
}
