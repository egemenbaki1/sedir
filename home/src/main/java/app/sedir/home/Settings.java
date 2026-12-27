package app.sedir.home;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Every home screen setting, described once. SettingsActivity draws the TV settings screen from this schema,
 * so a setting added here appears there without more UI code.
 *
 * Item types: bool, choice (options[]), int (min, max, step, unit), text (secret?).
 */
final class Settings {
    private Settings() { }

    /** How a change reaches the screen: NONE (read on use), RELOAD (rebuild the home screen), CUSTOM (own handler). */
    private static final int NONE = 0, RELOAD = 1, CUSTOM = 2;

    private static final class Item {
        final String key, type, tr, en, trHint, enHint;
        final Object def;
        int min, max, step, apply = NONE;
        String unit = "";
        boolean secret;
        Item(String key, String type, Object def, String tr, String en, String trHint, String enHint) {
            this.key = key; this.type = type; this.def = def; this.tr = tr; this.en = en; this.trHint = trHint; this.enHint = enHint;
        }
        Item range(int a, int b, int s, String u) { min = a; max = b; step = s; unit = u; return this; }
        Item apply(int a) { apply = a; return this; }
        Item secret() { secret = true; return this; }
    }

    private static final class Group {
        final String id, tr, en;
        final Item[] items;
        Group(String id, String tr, String en, Item... items) { this.id = id; this.tr = tr; this.en = en; this.items = items; }
    }

    private static Item b(String key, boolean def, String tr, String en, String trHint, String enHint) {
        return new Item(key, "bool", def, tr, en, trHint, enHint);
    }

    static final String NAV_SOUND = "nav_sound";
    static final String NOTIF_HOME = "notif_home", NOTIF_SPEAK = "notif_speak", SYS_A11Y = "sys_a11y";

    private static final Group[] GROUPS = {
            new Group("access", "Erişilebilirlik", "Accessibility",
                    b(Access.SPEAK, false, "Sesli rehber", "Spoken guide", "Kumandayla gezerken odaktaki öğeyi sesli okur; TalkBack gerekmez. Ana ekranda Geri: saat, tarih ve hava. Her ekranda Geri'ye 3 saniye basılı tutmak rehberi açar ya da kapatır", "Reads the focused item aloud as you move; no TalkBack needed. Back on the home screen: time, date and weather. Holding Back for 3 seconds on any screen turns it on or off"),
                    new Item(Access.RATE, "int", 100, "Konuşma hızı", "Speech rate", "Sesli rehberin hızı; 100: normal", "How fast the spoken guide talks; 100: normal").range(50, 200, 25, "%"),
                    new Item(Access.TEXT, "int", 100, "Büyük yazı", "Large text", "Ayarlar, sayfalar ve sorulardaki yazılar; TV'nin kendi yazı boyunun üstüne eklenir. Ana ekran için Kolay teması", "Text in settings, pages and questions, on top of the TV's own text size. For the home screen, the Kolay theme").range(100, 200, 25, "%"),
                    new Item(Access.ZOOM, "int", 100, "Ekran büyüteci", "Screen magnifier", "Ekran seçili öğenin çevresinde büyür, öğe hep bütün görünür. Geniş satırlar sığacak kadar büyür; listelerde Büyük yazı daha etkilidir", "The screen grows around the selected item, which always stays whole. Wide rows grow as far as they fit; for lists, Large text works better").range(100, 250, 25, "%"),
                    b(Access.CUE, false, "Sesli yön ipuçları", "Audio cues", "Odak her hareket ettiğinde kısa bir ton: sol ve sağ hoparlörden yerini, inceliğiyle yüksekliğini duyarsınız (üst ince, alt kalın); kenarda alçak çift ses. Konuşmadan yön bulmak için", "A short tone on every focus move: you hear left and right in the speakers and height in the pitch (top high, bottom low); a low double knock at an edge. To find your way without speech"),
                    b(FlashScan.PREF, true, "Yanıp sönen videoyu durdur", "Stop flashing video", "İçe aktardığınız bir tema videosu saniyede üçten çok yanıp sönüyorsa oynatılmaz, ilk karesi gösterilir (ışığa duyarlı epilepsi ve migren için). Her video bir kez denetlenir", "If a theme video you imported flashes more than three times a second, it does not play and its first frame shows (for photosensitive epilepsy and migraine). Each video is checked once"),
                    b(EdgeMark.PREF, true, "Kenar işareti", "Edge mark", "Ok tuşu o yönde başka öğe bulamayınca seçili öğenin o kenarında kısa bir çizgi belirir: basışın alındığını ve öğelerin bittiğini görürsünüz. Sesli kenar uyarısının görsel karşılığı", "When an arrow finds nothing more that way, a short bar shows on that side of the selected item: you see the press was heard and where the items end. The visual twin of the spoken edge warning"),
                    b(Access.LENS, false, "Odak büyüteci", "Focus lens", "Seçili öğenin adı ekranın öbür yarısında çok büyük, sarı-siyah yazılır", "The selected item's name, very large in yellow on black, on the other half of the screen"),
                    b(Access.RING, false, "Kalın odak çerçevesi", "Bold focus ring", "Seçili öğenin çevresinde her arka planda görünen kalın sarı çerçeve", "A thick yellow ring around the selected item, visible on any background"),
                    b(Access.SCAN, false, "Tek tuşla tarama", "One-key scanning", "Odak ekranda kendiliğinden sırayla ilerler; OK seçer, OK'a uzun basmak Geri'dir. Sağ altta bir Geri düğmesi de çıkar", "The focus walks through the screen by itself; OK chooses, a long press on OK is Back. A Back key also appears at the bottom right"),
                    new Item(Access.SCAN_SEC, "int", 2, "Tarama hızı", "Scanning speed", "Bir öğeden ötekine geçiş süresi", "Time on each item before moving on").range(1, 8, 1, "sn|s"),
                    new Item(Access.SLOW, "int", 0, "Tuş yavaşlatma", "Key slowdown", "Bu süre içinde aynı tuşa yeniden basılırsa ve basılı tutulursa yok sayılır (el titremesi); 0: kapalı", "A repeat press of the same key within this time, and holding a key, are ignored (hand tremor); 0: off").range(0, 2000, 250, "ms|ms"),
                    new Item(Chime.KEY, "int", 0, "Saati sesli söyle", "Say the time aloud", "Her saat ya da yarım saatte saati söyler; 22:00–08:00 arası ve bir şey oynarken susar; 10 dk'dan geç kalırsa söylemez. Yeni TV'lerde Konuşan hatırlatıcılar bölümündeki 'Tam saatinde hatırlatma izni' gerekir; 0: kapalı", "Says the time every hour or half hour; quiet 22:00–08:00 and while something plays; says nothing if over 10 min late. Newer TVs need 'Exact reminder access' in Talking reminders; 0: off").range(0, 60, 30, "dk0|min0"),
                    b(NOTIF_SPEAK, true, "Yeni bildirimi sesli söyle", "Say new notifications", "Sesli rehber açıkken ana ekrandayken gelen bildirimin uygulamasını ve başlığını söyler (metnini değil; bazı uygulamalarda başlık içeriğin kendisidir). Gece, Rahatsız Etmeyin'de ve bir şey çalarken susar. Ana ekranda bildirimler açık olmalı", "With the spoken guide on, says the app and title of a notification that comes while you are on the home screen (not its text; for some apps the title is the content). Quiet at night, with Do Not Disturb and while something plays. Needs notifications on the home screen"),
                    b(MotionBudget.PREF_STILL, false, "Hareketsiz ekran", "Still screen", "Işığa duyarlılık ve baş dönmesi için: hareketli arka planlar, parçacıklar ve yanıp sönen dekor ışıkları durur", "For light sensitivity and dizziness: moving backgrounds, particles and flashing decor lights stop").apply(RELOAD),
                    new Item(ColorAid.PREF, "choice", 0, "Renk filtresi", "Colour filter", "Sedir'in ekranlarında: gri, yüksek karşıtlık, ters renk ya da renk körlüğüne göre ayırt edilen renkler. Başka uygulamalara uygulanmaz", "On Sedir's screens: grey, high contrast, inverted, or colours shifted for colour blindness. Not applied to other apps"),
                    new Item(SYS_A11Y, "choice", 0, "TV'nin erişilebilirlik ayarları", "The TV's accessibility settings", "TV'nin kendi ayarları: TalkBack, altyazı görünümü, sistem yazı boyu, renk düzeltme. Sedir'in buradaki yardımları onlarsız da çalışır", "The TV's own settings: TalkBack, caption style, system text size, colour correction. Sedir's helpers here work without them").apply(CUSTOM),
                    b(Access.FLASH, false, "Görsel alarm", "Visual alarm", "Alarm çalınca ekran büyük yazıyla yanıp söner; bir tuş durdurur", "When an alarm rings the screen flashes with a large message; any key stops it")),
            new Group("look", "Görünüm", "Look",
                    new Item("theme", "choice", 0, "Tema", "Theme", "Canlı önizleme ile seç", "Choose with a live preview").apply(CUSTOM),
                    new Item("wall", "choice", -1, "Arka plan", "Background", "Fotoğrafları ve tema seçeneklerini önizle", "Preview photos and scene options").apply(CUSTOM),
                    b(WeatherFx.PREF, false, "Canlı hava", "Live weather", "Dışarıda yağmur ya da kar varsa ana ekranda da yağar; sisli günde birkaç yumuşak pus lekesi süzülür. Fotoğraflı ve videolu temalarda görünür, kendi sahnesini çizen temalarda görünmez; temanın kendi parçacıkları varsa onlar kalır. Şimşek çakmaz. Hareketsiz ekranda kapalı", "When it rains or snows outside it falls on the home screen too; on a foggy day a few soft haze spots drift by. Shown on photo and video themes, not on themes that draw their own scene; a theme's own particles stay. No lightning flashes. Off with Still screen").apply(RELOAD),
                    b(MotionBudget.PREF_REDUCED, false, "Hafif efektler", "Reduced effects", "Hareketli dekorları yavaşlatır ve parçacıkları azaltır", "Slows animated decor and reduces particles").apply(RELOAD),
                    new Item(IdleRule.STILL, "int", 10, "Boştayken hareketi durdur", "Pause motion when idle", "Bu kadar dakika tuşa basılmazsa hareketli arka plan durur, ilk tuşta sürer; müzik çalarken durmaz. 0: kapalı", "After this many minutes without a key the moving background stops and the first key brings it back; not while music plays. 0: off").range(0, 60, 5, "dk0|min0"),
                    b(Soften.PREF, true, "Parlak fotoğrafı yumuşat", "Soften bright photos", "Çok açık bir arka plan fotoğrafını hafifçe karartır, saat ve yazılar okunur kalır", "Darkens a very light background photo a little so the clock and labels stay readable"),
                    b(NAV_SOUND, false, "Gezinme sesi", "Navigation sound", "Kumandayla gezinirken kısa, sessiz bir tık", "A short, quiet click as you move with the remote"),
                    b(NOTIF_HOME, false, "Ana ekranda bildirimler", "Notifications on the home screen", "Kontrol merkezinde diğer uygulamaların bildirimleri; bildirim erişimi ister, içerik TV'den çıkmaz", "Other apps' notifications in the control centre; needs notification access, nothing leaves the TV"),
                    new Item("home_name", "text", "Sedir", "Ev adı", "Home name", "Ana ekranın köşesinde yazar; boş bırakırsan gizlenir", "Shown in the corner of the home screen; leave empty to hide it").apply(RELOAD),
                    new Item(Weather.PREF, "text", "", "Hava durumu konumu", "Weather location", "Semt ya da şehir, ör. Kadıköy veya Bornova, İzmir; boş: internet bağlantısından tahmin edilir", "Town or city, e.g. Camden or Springfield, Illinois; empty: guessed from your internet connection").apply(RELOAD),
                    new Item("owner_name", "text", "", "Adınız", "Your name", "Karşılamada görünür; boş bırakılabilir", "Shown in the greeting; can be left empty").apply(RELOAD)),
            new Group("sections", "Bölümler", "Sections",
                    b("show_music", true, "YouTube ve müzik", "YouTube and music", "Ana ekranda oynatıcıyı göster", "Show the player on the home screen").apply(RELOAD),
                    b(HomeTube.SHOW, true, "YouTube penceresi", "YouTube window", "Ana ekranda küçük video penceresi; sessiz başlar", "A small video window on the home screen; it starts muted").apply(RELOAD),
                    b(Prayer.PREF, false, "Namaz vakitleri", "Prayer times", "Bugün panelinde ve ekran koruyucuda; Diyanet yöntemiyle, hava durumu konumuna göre", "In Today and the screensaver; Diyanet method, at the weather location"),
                    b(Prayer.PREF_MUTE, true, "Vakitte YouTube'u sustur", "Mute YouTube at prayer time", "Namaz vakti girince sesli oynayan pencereyi sessize alır", "When a prayer time comes, a window playing with sound is muted"),
                    b("show_welcome", true, "Karşılama yazısı", "Greeting", "Saate göre selamlama", "A greeting that follows the time of day").apply(RELOAD),
                    b("show_meters", true, "Sistem göstergeleri", "System meters", "RAM, depolama ve Wi‑Fi", "Memory, storage and Wi‑Fi").apply(RELOAD),
                    b("show_theme_name", true, "Tema adı", "Theme name", "Sol altta etkin temayı göster", "Show the active theme at bottom left").apply(RELOAD),
                    b("show_credit", true, "Fotoğraf bilgisi", "Photo credit", "Duvar kâğıdının adı ve fotoğrafçısı", "Wallpaper title and photographer").apply(RELOAD)),
            new Group("screen", "Ekran", "Screen",
                    new Item("dim_level", "int", 100, "Ekran parlaklığı", "Screen brightness", "100: kısma yok", "100: no dimming").range(5, 100, 5, "%").apply(CUSTOM),
                    b("night_mode", false, "Gece modu", "Night mode", "22:30–07:00 arası ekran ve ışık kısılır", "Dims the screen and light from 22:30 to 07:00").apply(CUSTOM),
                    b("asleep_on", false, "\"Uyuyakaldınız mı?\" sorusu", "\"Still watching?\" prompt", "Gece uzun süre tuşa basılmazsa sorar ve TV'yi kapatır", "Asks at night after a long time without a key press, then turns the TV off"),
                    b(Asleep.ALL_DAY, false, "Gündüz de sor", "Ask in the daytime too", "Gündüz de boşta kalınca uyutur; ses ya da video çalarken sormaz", "Puts the TV to sleep when idle in the daytime too; never while sound or video plays"),
                    new Item("asleep_min", "int", 90, "Soru için bekleme", "Wait before asking", "Son tuşa basıştan sonra", "After the last key press").range(30, 240, 15, "dk|min"),
                    b(Power.PREF, false, "Kapalıyken uzaktan erişim", "Remote access while off", "TV kendi kumandasıyla kapatılınca kutu uyanık ve ağda kalır: bilgisayardan ve telefondan erişilir", "Switching the TV off with its own remote leaves the box awake and on the network, reachable from a computer or phone")),
            new Group("lock", "Kilit", "Lock",
                    new Item(Lock.PIN, "text", "", "PIN", "PIN", "4–8 rakam. Ayarlar ve izin dışı uygulamalar bunu sorar", "4–8 digits. Settings and apps outside the list ask for it").secret(),
                    b(Lock.KIDS, false, "Çocuk modu", "Child mode", "İzinli uygulamalar, günlük süre ve yatma saati; PIN gerekir", "Allowed apps, daily time and bedtime; needs a PIN"),
                    new Item(Lock.LIMIT, "int", 0, "Günlük ekran süresi", "Daily screen time", "0: sınır yok", "0: no limit").range(0, 360, 15, "dk|min"),
                    new Item(Lock.BED, "int", 0, "Yatma saati", "Bedtime", "Bu saatten sabah 6'ya kadar ekran kapanır; 0: yok", "From this hour until 6 in the morning the screen goes off; 0: none").range(0, 23, 1, "h0"),
                    b(Lock.BIZ, false, "İşletme modu", "Business mode", "İzinli uygulamalar; ekran açılış saatinde açılır, kapanışta kapanır", "Allowed apps; the screen turns on at opening and off at closing"),
                    new Item(Lock.OPEN, "int", 9, "Açılış", "Opening", "Ekranın açıldığı saat", "When the screen turns on").range(0, 23, 1, "h"),
                    new Item(Lock.CLOSE, "int", 22, "Kapanış", "Closing", "Ekranın kapandığı saat; açılışla aynıysa hiç kapanmaz", "When the screen turns off; the same as opening: never").range(0, 23, 1, "h")),
            new Group("saver", "Ekran koruyucu", "Screensaver",
                    b(Art.PREF, false, "Sanat eserleri", "Paintings", "Manzaralar yerine müzelerden kamu malı tablolar; ilk gösterimde indirilir", "Public-domain paintings from museums instead of landscapes; fetched the first time")),
            new Group("bulb", "Akıllı ampul", "Smart bulb",
                    new Item("bulb_id", "text", "", "Cihaz kimliği", "Device ID", "Tuya uygulaması › cihaz › bilgiler", "Tuya app › device › info"),
                    new Item("bulb_key", "text", "", "Yerel anahtar", "Local key", "16 karakter; Tuya geliştirici hesabından alınır", "16 characters, from your Tuya developer account").secret(),
                    new Item("bulb_ip", "text", "", "IP adresi", "IP address", "Boş bırakın: ağda kendisi bulur", "Leave empty to find it on the network"),
                    b("light_full", false, "Tam ekranda ışığı kıs", "Dim the light at full screen", "Mini oynatıcı tam ekrana geçince sinema ışığı; dönünce temanın rengi", "Cinema light when the mini player goes full screen; the theme's colour when it comes back")),
            new Group("media_server", "Medya sunucusu", "Media server",
                    new Item(Jellyfin.URL_PREF, "text", "", "Jellyfin sunucusu", "Jellyfin server", "Ör. 192.168.1.20:8096. Sonra Devam et panelinde \"Jellyfin'e bağlan\": şifre yok, Hızlı Bağlan kodu", "E.g. 192.168.1.20:8096. Then \"Connect to Jellyfin\" on the Continue panel: no password, a Quick Connect code"),
                    new Item(Emby.URL_PREF, "text", "", "Emby sunucusu", "Emby server", "Ör. 192.168.1.20:8096. Sonra Devam et panelinde \"Emby'ye bağlan\"", "E.g. 192.168.1.20:8096. Then \"Connect to Emby\" on the Continue panel"),
                    new Item(Kodi.URL_PREF, "text", "", "Kodi", "Kodi", "Bu TV'deki Kodi için 127.0.0.1; başka cihaz için adresi. Kodi'de Ayarlar › Hizmetler › Denetim › HTTP ile uzaktan denetime izin ver", "127.0.0.1 for Kodi on this TV, or the other box's address. In Kodi: Settings › Services › Control › Allow remote control via HTTP"),
                    new Item(Kodi.USER, "text", "kodi", "Kodi kullanıcı adı", "Kodi user name", "Kodi'nin web sunucusu kullanıcısı (varsayılan: kodi)", "Kodi's web server user (default: kodi)"),
                    new Item(Kodi.PASS, "text", "", "Kodi şifresi", "Kodi password", "Kodi'nin web sunucusu şifresi; yalnızca bu TV'de saklanır, yedeğe yazılmaz", "Kodi's web server password; kept on this TV only, never in a backup").secret(),
                    b(Plex.ON, false, "Plex", "Plex", "Devam et panelinde Plex'te yarım kalanlar; bağlanmak için plex.tv/link kodu, şifre yok", "What's half-watched on Plex on the Continue panel; connect with a plex.tv/link code, no password")),
    };

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("home", Context.MODE_PRIVATE); }

    private static Item find(String key) {
        for (Group g : GROUPS) for (Item i : g.items) if (i.key.equals(key)) return i;
        return null;
    }

    private static Object value(Context c, Item i) {
        SharedPreferences p = prefs(c);
        switch (i.key) {
            case "dim_level": return Dim.level(c);
            case "night_mode": return NightReceiver.enabled(c);
            case "theme": return ThemePacks.indexOf(c, p.getString("theme_id", ThemePacks.DEFAULT_ID));
        }
        if (i.def instanceof Boolean) return p.getBoolean(i.key, (Boolean) i.def);
        if (i.def instanceof Integer) return p.getInt(i.key, (Integer) i.def);
        return p.getString(i.key, (String) i.def);
    }

    static JSONObject schema(Context c, String lang) throws Exception {
        boolean en = !"tr".equals(lang);
        JSONArray groups = new JSONArray();
        for (Group g : GROUPS) {
            JSONArray items = new JSONArray();
            for (Item i : g.items) {
                Object v = value(c, i);
                JSONObject o = new JSONObject().put("key", i.key).put("type", i.type)
                        .put("label", en ? i.en : i.tr).put("hint", en ? i.enHint : i.trHint);
                if (i.secret) { o.put("secret", true).put("value", ((String) v).isEmpty() ? "" : "••••••••••••••••"); }
                else o.put("value", v);
                if ("int".equals(i.type)) {
                    String[] u = i.unit.split("\\|");
                    o.put("min", i.min).put("max", i.max).put("step", i.step).put("unit", u.length > 1 && en ? u[1] : u[0]);
                }
                if ("choice".equals(i.type)) o.put("options", options(c, i.key, en));
                items.put(o);
            }
            groups.put(new JSONObject().put("id", g.id).put("title", en ? g.en : g.tr).put("items", items));
        }
        return new JSONObject().put("version", 1).put("groups", groups);
    }

    private static JSONArray options(Context c, String key, boolean en) throws Exception {
        JSONArray a = new JSONArray();
        if ("theme".equals(key)) {
            java.util.List<ThemePack> packs = ThemePacks.all(c);
            for (int k = 0; k < packs.size(); k++) a.put(new JSONObject().put("value", k).put("label", en ? packs.get(k).nameEn : packs.get(k).nameTr));
        } else if (ColorAid.PREF.equals(key)) {
            String[] n = ColorAid.names();
            for (int k = 0; k < n.length; k++) a.put(new JSONObject().put("value", k).put("label", n[k]));
        } else if ("wall".equals(key)) {
            a.put(new JSONObject().put("value", -1).put("label", en ? "Theme background" : "Temanın arka planı"));
            for (int k = 0; k < Walls.NAMES.length; k++) a.put(new JSONObject().put("value", k).put("label", Walls.NAMES[k]));
        }
        return a;
    }

    /** Applies one change. Returns false for an unknown key or an invalid value. */
    static boolean set(Context c, String key, Object raw) {
        Item i = find(key);
        if (i == null) return false;
        SharedPreferences.Editor e = prefs(c).edit();
        try {
            switch (i.type) {
                case "bool": {
                    boolean v = raw instanceof Boolean ? (Boolean) raw : "1".equals(String.valueOf(raw)) || "true".equals(String.valueOf(raw));
                    if ("night_mode".equals(key)) NightReceiver.set(c, v);
                    else e.putBoolean(key, v).apply();
                    if ("asleep_on".equals(key) || Asleep.ALL_DAY.equals(key) || Lock.KIDS.equals(key) || Lock.BIZ.equals(key)) RemoteService.start(c);
                    if (Power.PREF.equals(key)) Power.apply(c);
                    break;
                }
                case "int": {
                    int v = (int) Math.round(Double.parseDouble(String.valueOf(raw)));
                    v = Math.max(i.min, Math.min(i.max, v));
                    if ("dim_level".equals(key)) { final int lv = v; new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> Dim.apply(c, lv)); }
                    else e.putInt(key, v).apply();
                    break;
                }
                case "choice": {
                    int v = (int) Math.round(Double.parseDouble(String.valueOf(raw)));
                    MainActivity a = MainActivity.live();
                    if (ColorAid.PREF.equals(key)) {
                        if (v < 0 || v > ColorAid.TRITAN) return false;
                        ColorAid.set(c, v);
                        return true;
                    }
                    if ("theme".equals(key)) {
                        java.util.List<ThemePack> packs = ThemePacks.all(c);
                        if (v < 0 || v >= packs.size()) return false;
                        if (a != null) a.phoneTheme(v); else e.putString("theme_id", packs.get(v).id).putInt("wall", -1).apply();
                    } else if ("wall".equals(key)) {
                        if (v < -1 || v >= Walls.NAMES.length) return false;
                        if (a != null) a.phoneWall(v); else e.putInt("wall", v).apply();
                    }
                    return true;
                }
                default: {
                    String v = String.valueOf(raw).trim();
                    if (i.secret && v.startsWith("•")) return true;   // unchanged mask sent back
                    if ("bulb_key".equals(key) && !v.isEmpty() && v.length() != 16) return false;
                    if (Lock.PIN.equals(key) && !v.isEmpty() && !v.matches("\\d{4,8}")) return false;
                    if ("home_name".equals(key) && v.length() > 40) v = v.substring(0, 40);
                    if (Weather.PREF.equals(key) && v.length() > 60) v = v.substring(0, 60);
                    e.putString(key, v).apply();
                    if (Weather.PREF.equals(key)) { Weather.init(c); Weather.reset(); Hub.dropCache(); }
                }
            }
        } catch (NumberFormatException ex) {
            return false;
        }
        if (i.apply == RELOAD) { MainActivity a = MainActivity.live(); if (a != null) a.phoneReload(); }
        if (Soften.PREF.equals(key)) { MainActivity a = MainActivity.live(); if (a != null) a.wallpaperChanged(); }
        return true;
    }
}
