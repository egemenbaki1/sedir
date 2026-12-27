package app.sedir.home;

import java.util.Calendar;
import java.util.TimeZone;

/**
 * Prayer times computed on the device, no network: the sun's position for the day and place, with the
 * Diyanet (Turkey) method: dawn at 18° below the horizon, night at 17°, afternoon when a shadow equals its
 * object plus its noon shadow, and Diyanet's safety minutes (sunrise −7, noon +5, afternoon +4, sunset +7).
 * Checked against namazvakitleri.diyanet.gov.tr for İzmir and İstanbul (see PrayerTest).
 */
final class Prayer {
    private Prayer() { }

    static final String PREF = "show_prayer", PREF_MUTE = "prayer_mute";
    static final String[] TR = {"İmsak", "Güneş", "Öğle", "İkindi", "Akşam", "Yatsı"};
    static final String[] EN = {"Fajr", "Sunrise", "Dhuhr", "Asr", "Maghrib", "Isha"};
    private static final double[] SAFETY_MIN = {0, -7, 5, 4, 7, 0};

    static boolean on(android.content.Context c) { return c.getSharedPreferences("home", android.content.Context.MODE_PRIVATE).getBoolean(PREF, false); }

    /** Today's times at the weather location (kept from the last weather update), or null when the place is unknown. */
    static int[] today(android.content.Context c) {
        double la = Weather.lat, lo = Weather.lon;
        if (Double.isNaN(la)) {
            android.content.SharedPreferences p = c.getSharedPreferences("home", android.content.Context.MODE_PRIVATE);
            if (!p.contains("place_lat")) return null;
            la = p.getFloat("place_lat", 0); lo = p.getFloat("place_lon", 0);
        }
        return times(la, lo, Calendar.getInstance());
    }

    /** "Akşam 17:59", the next time today, or null. */
    static String nextLine(android.content.Context c) {
        int[] t = today(c);
        Calendar now = Calendar.getInstance();
        int i = next(t, now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE));
        return i < 0 ? null : name(i) + " " + hhmm(t[i]);
    }

    static String name(int i) { return L.tr() ? TR[i] : EN[i]; }

    /** Six times for the day of {@code day} (any moment in it) as minutes after local midnight, or null near the poles. */
    static int[] times(double lat, double lon, Calendar day) {
        TimeZone tz = day.getTimeZone();
        Calendar noon = (Calendar) day.clone();
        noon.set(Calendar.HOUR_OF_DAY, 12);
        noon.set(Calendar.MINUTE, 0);
        noon.set(Calendar.SECOND, 0);
        noon.set(Calendar.MILLISECOND, 0);
        double zone = tz.getOffset(noon.getTimeInMillis()) / 3_600_000.0;
        double jd = julian(day.get(Calendar.YEAR), day.get(Calendar.MONTH) + 1, day.get(Calendar.DAY_OF_MONTH)) - lon / (15 * 24.0);

        double[] t = {5, 6, 12, 13, 18, 18};   // first guesses, hours
        for (int pass = 0; pass < 2; pass++) {
            double[] n = new double[6];
            n[0] = angleTime(18, t[0], jd, lat, true);
            n[1] = angleTime(0.833, t[1], jd, lat, true);
            n[2] = midDay(t[2], jd);
            n[3] = asrTime(t[3], jd, lat);
            n[4] = angleTime(0.833, t[4], jd, lat, false);
            n[5] = angleTime(17, t[5], jd, lat, false);
            for (double v : n) if (Double.isNaN(v)) return null;
            t = n;
        }
        int[] out = new int[6];
        for (int i = 0; i < 6; i++) {
            double h = t[i] + zone - lon / 15.0;
            out[i] = (int) Math.round(h * 60 + SAFETY_MIN[i]);
            out[i] = ((out[i] % 1440) + 1440) % 1440;
        }
        return out;
    }

    /** Index of the next time after {@code minute} today, or -1 when all six have passed. */
    static int next(int[] times, int minute) {
        if (times == null) return -1;
        for (int i = 0; i < times.length; i++) if (times[i] > minute) return i;
        return -1;
    }

    static String hhmm(int minutes) { return String.format(java.util.Locale.ROOT, "%02d:%02d", minutes / 60, minutes % 60); }

    // ---- astronomy (after the public-domain PrayTimes.org formulas)
    private static double julian(int y, int m, int d) {
        if (m <= 2) { y -= 1; m += 12; }
        double a = Math.floor(y / 100.0), b = 2 - a + Math.floor(a / 4.0);
        return Math.floor(365.25 * (y + 4716)) + Math.floor(30.6001 * (m + 1)) + d + b - 1524.5;
    }

    /** {declination in degrees, equation of time in hours} for a Julian date. */
    private static double[] sun(double jd) {
        double d = jd - 2451545.0;
        double g = fix(357.529 + 0.98560028 * d, 360), q = fix(280.459 + 0.98564736 * d, 360);
        double l = fix(q + 1.915 * sin(g) + 0.020 * sin(2 * g), 360);
        double e = 23.439 - 0.00000036 * d;
        double ra = Math.toDegrees(Math.atan2(cos(e) * sin(l), cos(l))) / 15.0;
        double eqt = q / 15.0 - fix(ra, 24);
        double decl = Math.toDegrees(Math.asin(sin(e) * sin(l)));
        return new double[]{decl, eqt};
    }

    private static double midDay(double hours, double jd) { return fix(12 - sun(jd + hours / 24.0)[1], 24); }

    private static double angleTime(double angle, double hours, double jd, double lat, boolean before) {
        double decl = sun(jd + hours / 24.0)[0], noon = midDay(hours, jd);
        double c = (-sin(angle) - sin(decl) * sin(lat)) / (cos(decl) * cos(lat));
        if (c < -1 || c > 1) return Double.NaN;
        double tt = Math.toDegrees(Math.acos(c)) / 15.0;
        return noon + (before ? -tt : tt);
    }

    private static double asrTime(double hours, double jd, double lat) {
        double decl = sun(jd + hours / 24.0)[0];
        double angle = -Math.toDegrees(Math.atan(1.0 / (1 + Math.tan(Math.toRadians(Math.abs(lat - decl))))));
        return angleTime(angle, hours, jd, lat, false);
    }

    private static double sin(double deg) { return Math.sin(Math.toRadians(deg)); }
    private static double cos(double deg) { return Math.cos(Math.toRadians(deg)); }
    private static double fix(double a, double b) { a = a - b * Math.floor(a / b); return a < 0 ? a + b : a; }
}
