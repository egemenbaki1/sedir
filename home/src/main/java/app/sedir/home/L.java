package app.sedir.home;

import java.util.Locale;

/**
 * Sedir Home's language: Turkish when the TV's system language is Turkish, English otherwise.
 * Texts are written in place as {@code L.t("Türkçe", "English")}.
 */
final class L {
    private L() { }

    private static final Locale TR = new Locale("tr", "TR");

    static boolean tr() { return "tr".equals(Locale.getDefault().getLanguage()); }

    static String t(String tr, String en) { return tr() ? tr : en; }

    /** Locale for dates, upper-casing and speech, matching {@link #t}. */
    static Locale locale() { return tr() ? TR : Locale.UK; }
}
