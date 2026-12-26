package app.sedir.home;

/** Which notifications the home screen lists; plain Java so it runs in unit tests. */
final class NotifRule {
    private NotifRule() { }

    /**
     * Messages a person would want to see: not ongoing (downloads, playback, the box's own services), not a group's
     * summary line, not a media or system status, not Sedir's own, and with a title.
     */
    static boolean keep(boolean ongoing, boolean groupSummary, String pkg, String own, String title, String category) {
        if (ongoing || groupSummary || pkg == null || pkg.equals(own)) return false;
        if (title == null || title.trim().isEmpty()) return false;
        if (category != null) switch (category) {
            case "transport": case "service": case "progress": case "sys": case "status": return false;
            default: break;
        }
        return true;
    }

    /** What the spoken guide says for a new message: its app and title, never its text. */
    static String spoken(String app, String title, boolean tr) {
        String t = title == null ? "" : title.trim();
        if (t.length() > 80) t = t.substring(0, 80);
        String head = tr ? "Yeni bildirim, " : "New notification, ";
        return t.isEmpty() || t.equalsIgnoreCase(app) ? head + app : head + app + ": " + t;
    }

    /** Seconds after one spoken notification in which the next ones are only counted, then said as one line. */
    static final long GAP_MS = 10_000;

    /**
     * Whether a new notification may be said now. Not at night (the clock's quiet hours), not with Do Not Disturb,
     * not for a quiet (low importance) channel, not for an update the app itself marks as alerting only once, not
     * while something plays (over a film or the mini window), not over the sleep question or the screensaver, and
     * not in kids mode (a child would hear titles of grown-ups' apps).
     */
    static boolean speakNow(int hour, boolean dnd, boolean quietChannel, boolean alertOnceUpdate, boolean playing, boolean covered, boolean kids) {
        return !Chime.quiet(hour) && !dnd && !quietChannel && !alertOnceUpdate && !playing && !covered && !kids;
    }

    /** The line for the notifications counted while another was being said. */
    static String more(int n, boolean tr) {
        return n == 1 ? (tr ? "Bir bildirim daha" : "One more notification") : (tr ? n + " bildirim daha" : n + " more notifications");
    }

    /** "now", "5 min", "3 h", "2 d" style age. */
    static String age(long when, long now, boolean tr) {
        long m = Math.max(0, (now - when) / 60_000L);
        if (m < 1) return tr ? "şimdi" : "now";
        if (m < 60) return m + (tr ? " dk" : " min");
        if (m < 24 * 60) return (m / 60) + (tr ? " sa" : " h");
        return (m / (24 * 60)) + (tr ? " gün" : " d");
    }
}
