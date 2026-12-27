package app.sedir.home;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Saf alarm kuralları (Android yok): klonlama, tekrarın susturulması ve bağlantının hangi oynatıcıda açılacağı. Birim testli. */
final class AlarmPlan {
    private AlarmPlan() { }

    /** Bir klonlamada en çok bu kadar kopya. */
    static final int MAX_CLONES = 24;
    /** Alarmın kendi uyandırma tuşu (KEYCODE_WAKEUP) da "kullanıcı etkinliği" sayılır; çalma anından bu kadar sonrası sayılmaz. */
    static final long GRACE_MS = 3000;
    static final int AUTO = 0, YOUTUBE = 1, MUSIC_APP = 2, OWN_PLAYER = 3, OTHER = 4;

    /**
     * start'tan (dahil değil) end'e (dahil) step dakikada bir kopya saatleri, gün dakikası olarak. end start'tan önceyse
     * aralık gece yarısını geçer: ertesi güne düşen saatler 1440 + dakika olarak döner (çağıran günleri kaydırır).
     * Zaten alarm olan saatler atlanır: taken anahtarları {@link #takenKeys} ile (aynı gün 0..1439, ertesi gün 1440 + dakika).
     * En çok {@link #MAX_CLONES}.
     */
    static List<Integer> cloneTimes(int start, int end, int step, Set<Integer> taken) {
        List<Integer> out = new ArrayList<>();
        if (step <= 0 || start == end) return out;
        int last = end > start ? end : end + 1440;
        for (int t = start + step; t <= last && out.size() < MAX_CLONES; t += step) {
            if (taken != null && taken.contains(t)) continue;
            out.add(t);
        }
        return out;
    }

    /**
     * Var olan bir alarm, günleri copyDays olan bir kopyanın yerini tutar mı? Yalnız açıksa ve kopyanın çalacağı her
     * gün çalıyorsa. 0 = bir kez: bir kerelik kopyayı her açık alarm karşılar; tekrarlı kopyayı bir kerelik alarm karşılamaz.
     */
    static boolean covers(boolean enabled, int days, int copyDays) {
        if (!enabled) return false;
        if (copyDays == 0) return true;
        if (days == 0) return false;
        return (days & copyDays) == copyDays;
    }

    /** Var olan bir alarmın (dakika m) kapattığı kopya anahtarları: aynı gün m, ertesi gün (kaydırılmış günlerle) 1440 + m. */
    static List<Integer> takenKeys(boolean enabled, int days, int minute, int srcDays) {
        List<Integer> out = new ArrayList<>();
        if (covers(enabled, days, srcDays)) out.add(minute);
        if (covers(enabled, days, shiftDays(srcDays))) out.add(1440 + minute);
        return out;
    }

    /** Gün bitlerini bir gün ileri kaydırır (Pazartesi → Salı, Pazar → Pazartesi); 0 (bir kez) aynı kalır. */
    static int shiftDays(int days) {
        days &= 0x7F;
        return ((days << 1) | (days >>> 6)) & 0x7F;
    }

    /**
     * Eski sürümler "mLastUserActivityTime=", Android 9+ "lastUserActivityTime=" yazar. "...NoChangeLights=" ve
     * "(excludingAttention)=" sayılmaz: onları alarmın kendi ON_AFTER_RELEASE wake lock'u da günceller.
     */
    private static final Pattern LAST = Pattern.compile("(?i)\\b(?:m)?lastUserActivityTime=(\\d+)");

    /** `dumpsys power` çıktısındaki son kullanıcı etkinliği (uptime ms, birden çok satırda en büyüğü); bulunamazsa -1. */
    static long lastActivity(String dumpsys) {
        if (dumpsys == null) return -1;
        Matcher m = LAST.matcher(dumpsys);
        long best = -1;
        while (m.find()) best = Math.max(best, Long.parseLong(m.group(1)));
        return best;
    }

    /** Alarm çaldıktan (rang, uptime ms) sonra kumandaya dokunuldu mu? Bilinmiyorsa (-1) hayır: alarm yine çalar. */
    static boolean silenced(long lastActivity, long rang) {
        return lastActivity >= 0 && lastActivity > rang + GRACE_MS;
    }

    /**
     * Is the viewer up, so the alarm's repeat should stay quiet? Without network ADB the remote's activity cannot be read
     * (shellActivity -1), so Sedir also counts what it can see itself: a key in its own window after the alarm
     * (sedirKey, uptime ms, -1 unknown), the screen turned off, or the alarm's music paused by hand.
     */
    static boolean awake(long shellActivity, long rang, long sedirKey, boolean screenOn, boolean userPaused) {
        if (silenced(shellActivity, rang)) return true;
        if (sedirKey >= 0 && sedirKey > rang + GRACE_MS) return true;
        return !screenOn || userPaused;
    }

    private static final Pattern VIDEO = Pattern.compile("(?:youtube\\.com/(?:watch\\?(?:.*&)?v=|shorts/|live/|embed/)|youtu\\.be/)([A-Za-z0-9_-]{11})");
    private static final Pattern LIST = Pattern.compile("[?&]list=([A-Za-z0-9_-]+)");

    /** YouTube bağlantısını YouTube Music bağlantısına çevirir (şarkı ya da çalma listesi). */
    static String musicUrl(String url) {
        if (url == null) return "";
        url = url.trim();
        Matcher v = VIDEO.matcher(url);
        if (v.find()) return "https://music.youtube.com/watch?v=" + v.group(1);
        Matcher l = LIST.matcher(url);
        if (l.find() && url.contains("youtu")) return "https://music.youtube.com/playlist?list=" + l.group(1);
        return url.replace("://www.youtube.com/", "://music.youtube.com/").replace("://m.youtube.com/", "://music.youtube.com/");
    }

    /** YouTube Music bağlantısını YouTube bağlantısına geri çevirir. */
    static String youtubeUrl(String url) {
        if (url == null) return "";
        return url.trim().replace("://music.youtube.com/", "://www.youtube.com/");
    }

    /** Bağlantı alarm anında nerede açılır. musicApp: TV'de YouTube Music uygulaması var mı. */
    static int route(String url, boolean musicApp) {
        if (url == null || url.trim().isEmpty()) return AUTO;
        boolean song = VIDEO.matcher(url).find();
        boolean music = url.contains("music.youtube.com");
        // şarkısız liste ya da Music sayfası: TV'deki YouTube açamıyor, Sedir'in kendi müzik çaları çalar
        if (!song && (music || (url.contains("youtu") && url.contains("list=")))) return OWN_PLAYER;
        if (music) return musicApp ? MUSIC_APP : YOUTUBE;
        if (url.contains("youtu")) return YOUTUBE;
        return OTHER;
    }
}
