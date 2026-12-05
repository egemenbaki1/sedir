package app.sedir.home;

/**
 * Temalar: ilk önerilen 10 önizlemenin yerleşimleri, v1 "Sinema Merkez" tecrübesiyle yeniden yorumlandı
 * (uzaktan okunur yazı, kırık beyaz, odakta kaymayan menü, yavaş akan haberler, düşük işlemci yükü).
 * Her tema: yerleşim + yazı tipi ailesi + saat karakteri + renk/cam/köşe dili + önerilen arka plan.
 */
final class Theme {
    // yerleşimler
    static final int CENTER = 0, MINIMAL = 1, HERO = 2, SIDE = 3, NEON = 4, MAGAZINE = 5, GRID = 6, DOCKBAR = 7, BOARD = 8, SADE = 9, CAM = 10, KONSOL = 11, KOKPIT = 12, NOKTA = 13,
            KILIT = 14, WIDGET = 15, VITRIN = 16, SALON = 17, EVIM = 18, SERIT = 19,
            AFIS = 20, TERMINAL = 21, BRAUN = 22;

    final String name, note, textFont, clockFont, brandFont;
    final int layout, clockW, brandW;
    final int ink, inkDim, accent, dark, panel, panelFocus, line, chip, focus, welcome;
    final boolean light;   // açık zeminli tema (Braun): koyu yazı, koyu çizgiler
    final float tint, radius;
    final int[] cat;     // haber kutusu renkleri: genel, iç politika, dış politika, teknoloji
    final int wall;      // önerilen arka plan (-1 = otomatik)

    private Theme(int layout, String name, String note, String textFont, String clockFont, int clockW, String brandFont, int brandW,
                  int ink, int accent, int panel, int focus, float tint, float radius, int[] cat, int wall) {
        this.layout = layout;
        this.name = name;
        this.note = note;
        this.textFont = textFont;
        this.clockFont = clockFont;
        this.clockW = clockW;
        this.brandFont = brandFont;
        this.brandW = brandW;
        this.ink = ink;
        this.inkDim = (ink & 0x00FFFFFF) | 0xB3000000;
        this.accent = accent;
        this.light = false;   // açık zeminli tema şu an yok (Braun koyuya çevrildi)
        this.dark = light ? 0xFFFFFFFF : 0xFF14141A;
        this.panel = panel;
        this.panelFocus = (panel & 0x00FFFFFF) | Math.min(0xFF, ((panel >>> 24) + 0x30)) << 24;
        this.line = light ? 0x24000000 : 0x26FFFFFF;
        this.chip = light ? 0x12000000 : 0x1FFFFFFF;
        this.focus = focus;
        this.welcome = (ink & 0x00FFFFFF) | 0xF2000000;
        this.tint = tint;
        this.radius = radius;
        this.cat = cat;
        this.wall = wall;
    }

    private static final String OUTFIT = "fonts/outfit.ttf", MANROPE = "fonts/manrope.ttf", SPACE = "fonts/spacegrotesk.ttf",
            PLAYFAIR = "fonts/playfair.ttf", MONO = "fonts/jetbrainsmono.ttf", CORM = "fonts/cormorant.ttf";

    static final Theme[] ALL = {
            new Theme(CENTER, L.t("Sinema", "Cinema"), L.t("Sinema salonu: sisli projektör huzmesi, ortada saat, müzik ve cam kartlar", "Cinema hall: a misty projector beam, the clock in the middle, music and glass cards"), MANROPE, OUTFIT, 560, OUTFIT, 800,
                    0xFFEDE3D3, 0xFFD9A867, 0xB30A0908, 0xFFEDE3D3, 1f, 21,
                    new int[]{0xFFF2C994, 0xFFFF9E94, 0xFF9CC0FF, 0xFFCDB2FF}, -1),
            new Theme(KILIT, L.t("Gece", "Night"), L.t("Gece: koyu lacivert, yavaş akan yıldızlar, dev ince saat, altta pencere öğeleri", "Night: deep navy, slowly drifting stars, a huge thin clock, widgets below"), OUTFIT, OUTFIT, 250, OUTFIT, 700,
                    0xFFD6DCEA, 0xFF7FA6E0, 0x8C070B18, 0xFFD6DCEA, 0.6f, 28,
                    new int[]{0xFF9CCBFF, 0xFFFF9F94, 0xFF9CE6C4, 0xFFC9B2FF}, 40),
            new Theme(SERIT, L.t("Şerit", "Strip"), L.t("Google TV tarzı şerit: saf siyah, beyaz odak, büyük afiş sırası", "A Google TV–style strip: pure black, white focus, a big row of posters"), OUTFIT, OUTFIT, 600, OUTFIT, 800,
                    0xFFE6E8EB, 0xFFC9CDD3, 0xB3000000, 0xFFE6E8EB, 0.4f, 16,
                    new int[]{0xFFE8EAED, 0xFFF28B82, 0xFF8AB4F8, 0xFFC58AF9}, 41),
            new Theme(WIDGET, L.t("Pencere", "Window"), L.t("Koyu cam pencere öğeleri, sis içinde kayan arka plan; saat, hava, müzik, takvim, sistem", "Dark glass widgets over a background drifting in fog: clock, weather, music, calendar, system"), OUTFIT, OUTFIT, 700, OUTFIT, 800,
                    0xFFE6E8EC, 0xFFD9B44A, 0xA6080A10, 0xFFD9B44A, 0.5f, 26,
                    new int[]{0xFFFFD60A, 0xFFFF6B5E, 0xFF5AC8FA, 0xFFBF5AF2}, 47),
            new Theme(NEON, "Neon", L.t("Gece şehri, terminal havası, camgöbeği vurgular", "A city at night, a terminal feel, cyan accents"), MONO, MONO, 500, MONO, 700,
                    0xFFDDF3F7, 0xFF4FD8E6, 0xB3050810, 0xFF4FD8E6, .3f, 10,
                    new int[]{0xFF5CF2FF, 0xFFFF5CA8, 0xFFB6FF5C, 0xFFB18CFF}, 17),
            new Theme(MAGAZINE, L.t("Dergi", "Magazine"), L.t("Büyük serif selamlama, editoryal liste ve sütunlar", "A large serif greeting, an editorial list and columns"), MANROPE, PLAYFAIR, 600, PLAYFAIR, 800,
                    0xFFEDE4D3, 0xFFD4B262, 0x99120E0A, 0xFFEDE4D3, .4f, 8,
                    new int[]{0xFFE9C46A, 0xFFE59A7F, 0xFF9DC0DA, 0xFFCDB0E8}, 12),
            new Theme(VITRIN, L.t("Vitrin", "Showcase"), L.t("Su altı ışığı: derin turkuaz zemin, cam kartlar, sağ üstte saat hapı", "Underwater light: deep turquoise, glass cards, a clock pill at the top right"), MANROPE, MANROPE, 700, MANROPE, 800,
                    0xFFDCEDF0, 0xFF3FB8BD, 0x8C04161E, 0xFFDCEDF0, 0.8f, 22,
                    new int[]{0xFF5CE1E6, 0xFFFF9E94, 0xFF9CC0FF, 0xFFCDB2FF}, 43),
            new Theme(BOARD, L.t("Pano", "Board"), L.t("Gösterge kutucukları: saat, hava, sistem, döviz, haberler", "Gauge tiles: clock, weather, system, exchange rates, news"), MANROPE, SPACE, 500, SPACE, 700,
                    0xFFE4E4E1, 0xFFE0AE60, 0xA6111214, 0xFFE4E4E1, .5f, 22,
                    new int[]{0xFFFFC46B, 0xFFFF8A7A, 0xFF8EC5FF, 0xFFC4A8FF}, 9),
            new Theme(CAM, L.t("Cam", "Glass"), L.t("Apple TV tarzı: buzlu cam katmanlar, büyük manşet, parlak uygulama afişleri", "Apple TV style: frosted glass layers, a big headline, glossy app posters"), OUTFIT, OUTFIT, 600, OUTFIT, 700,
                    0xFFEEEEF0, 0xFFE8DCC0, 0x14FFFFFF, 0xFFEEEEF0, 1f, 30,
                    new int[]{0xFFFF7A6E, 0xFFFFB35C, 0xFF64D2FF, 0xFFD08CFF}, 1),
            new Theme(KONSOL, L.t("Konsol", "Console"), L.t("PS5 tarzı: odaklanan uygulama ekranı kaplar, altta kontrol merkezi", "PS5 style: the focused app fills the screen, a control centre below"), MANROPE, MANROPE, 700, MANROPE, 800,
                    0xFFE9ECF3, 0xFF7FB2FF, 0xD9161A2E, 0xFFE9ECF3, .6f, 22,
                    new int[]{0xFFFF6A5E, 0xFF5B95FF, 0xFF3FC6FF, 0xFFB07CFF}, 13),
            new Theme(KOKPIT, L.t("Kokpit", "Cockpit"), L.t("Lüks otomobil ekranı: ibreli kadranlar, ambiyans ışığı, arkadan aydınlatmalı tuşlar", "A luxury car display: needle dials, ambient light, backlit keys"), OUTFIT, OUTFIT, 200, OUTFIT, 600,
                    0xFFFFFFFF, 0xFFFF8A3D, 0xE6141518, 0xFFFF8A3D, .5f, 24,
                    new int[]{0xFFFF8A3D, 0xFFFFC46B, 0xFF4FD1FF, 0xFFC792FF}, 30),
            new Theme(NOKTA, L.t("Nokta", "Dot"), L.t("Nothing tarzı: nokta matris saat, siyah zemin, tek kırmızı vurgu", "Nothing style: a dot-matrix clock, black background, a single red accent"), SPACE, MONO, 500, MONO, 600,
                    0xFFE8E8E8, 0xFFD71921, 0xFF0E0E0E, 0xFFE8E8E8, .3f, 30,
                    new int[]{0xFFD71921, 0xFFFFFFFF, 0xFFBDBDBD, 0xFF8A8A8A}, 10),
            // v17: referans tasarımlardan 26 yeni tema (kilit ekranı, pencere öğeleri, cam vitrin, IPTV salonu, akıllı ev, şerit),
            new Theme(SALON, L.t("Salon", "Living room"), L.t("IPTV tarzı mor salon: sağda dev saat, dikey uygulama kartları, müzik kapağı", "A purple IPTV-style lounge: a huge clock on the right, tall app cards, album art"), OUTFIT, OUTFIT, 300, OUTFIT, 800,
                    0xFFEEE6F7, 0xFFA07FE0, 0x99200C3A, 0xFFEEE6F7, 0.9f, 22,
                    new int[]{0xFFB98CFF, 0xFFFF8CC8, 0xFF8CC8FF, 0xFFFFD08C}, 44),
            new Theme(EVIM, L.t("Evim", "My home"), L.t("Akıllı ev panosu: ışık, ekran, uyku, alarm kartları; koyu zemin, yeşil durum ışıkları", "A smart-home board: light, screen, sleep and alarm cards; dark background, green status lights"), MANROPE, MANROPE, 700, MANROPE, 800,
                    0xFFE4E8E4, 0xFF2FBF55, 0xB3121418, 0xFFE4E8E4, 0.5f, 24,
                    new int[]{0xFF30D158, 0xFFFF9F0A, 0xFF64D2FF, 0xFFBF5AF2}, 47),
            new Theme(AFIS, L.t("Afiş", "Poster"), L.t("Sinema afiş duvarı: tam ekran fotoğraf, solda simge şeridi, dev selam, afiş sıraları", "A cinema poster wall: a full-screen photo, an icon strip on the left, a huge greeting, rows of posters"), MANROPE, MANROPE, 800, MANROPE, 800,
                    0xFFEDEDED, 0xFFC8101A, 0xE6141414, 0xFFEDEDED, .6f, 10,
                    new int[]{0xFFE50914, 0xFFFF8A65, 0xFF64B5F6, 0xFFBA68C8}, 19),
            new Theme(TERMINAL, "Terminal", L.t("Veri terminali: siyah zemin, amber yazı, turuncu başlıklı paneller, renkli işlev tuşları", "A data terminal: black background, amber text, orange-headed panels, coloured function keys"), MONO, MONO, 700, MONO, 800,
                    0xFFFFF1D6, 0xFFFF8C00, 0xFA050400, 0xFFFFB000, .2f, 2,
                    new int[]{0xFFFFB000, 0xFFFF4040, 0xFF22D36A, 0xFF1F6FE0}, 10),
            new Theme(BRAUN, "Braun", L.t("Koyu eloksal cihaz: grafit gövde, ibreli saat, kabarık tuşlar, turuncu odak halkası", "A dark anodised device: graphite body, a needle clock, raised keys, an orange focus ring"), OUTFIT, OUTFIT, 500, OUTFIT, 700,
                    0xFFEDEBE6, 0xFFFF6A13, 0xFF22221F, 0xFFFF6A13, .3f, 28,
                    new int[]{0xFFFF6A13, 0xFF3BB54A, 0xFF2F6FD0, 0xFFF2B705}, 10),
    };

    // logo stilleri: LINE çizgi, BRAND uygulama renginde rozet, BADGE vurgu renginde rozet, RING ışıklı halka, MONO serif baş harf
    static final int ICON_LINE = 0, ICON_BRAND = 1, ICON_BADGE = 2, ICON_RING = 3, ICON_MONO = 4, ICON_ART = 5;
    /** ALL ile aynı sırada: Sinema, Minimal, Kartlar, Yan Panel, Neon, Dergi, Izgara, Dock, Pano, Sade */
    static final int[] ICON = {ICON_LINE, ICON_LINE, ICON_ART, ICON_ART, ICON_RING, ICON_MONO, ICON_BRAND, ICON_BADGE, ICON_ART, ICON_ART, ICON_ART, ICON_LINE, ICON_BRAND, ICON_LINE, ICON_BRAND, ICON_LINE, ICON_BRAND};

    // başlık yazı tipi ikilisi: kart adları, kutu başlıkları, bölüm etiketleri (metin yazı tipi: textFont)
    /** ALL ile aynı sırada: Sinema, Minimal, Kartlar, Yan Panel, Neon, Dergi, Izgara, Dock, Pano, Sade */
    static final String[] HEAD = {OUTFIT, OUTFIT, OUTFIT, OUTFIT, MONO, PLAYFAIR, MANROPE, SPACE, OUTFIT, MANROPE, OUTFIT, MONO, OUTFIT, MANROPE, MANROPE, MONO, OUTFIT};
    static final int[] HEADW = {650, 500, 700, 700, 600, 700, 800, 600, 600, 800, 500, 500, 700, 700, 800, 700, 600};

    // odak hareketi: büyüme / parlayan halka / kalkma / alt çizgi
    static final int MOVE_SCALE = 0, MOVE_GLOW = 1, MOVE_LIFT = 2, MOVE_LINE = 3;
    /** ALL ile aynı sırada: Sinema, Minimal, Kartlar, Yan Panel, Neon, Dergi, Izgara, Dock, Pano, Sade */
    static final int[] MOVE = {MOVE_SCALE, MOVE_SCALE, MOVE_SCALE, MOVE_SCALE, MOVE_GLOW, MOVE_LINE, MOVE_LIFT, MOVE_LINE, MOVE_SCALE, MOVE_SCALE, MOVE_SCALE, MOVE_SCALE, MOVE_SCALE, MOVE_SCALE, MOVE_SCALE, MOVE_LINE, MOVE_LIFT};

    // temanın duvar kâğıdı seçkisi (assets/walls wNN): otomatik modda yalnız bunlar döner
    // 0-17 gece fotoğrafları, 18-35 gündüz/renkli (credits.json sırası)
    /** ALL ile aynı sırada (17 tema). Döngülü temalarda yalnız kullanıcı "otomatik"ten çıkınca kullanılır. */
    static final int[][] WALLS = {
            {0, 7, 9, 11, 14, 12},      // Sinema: gece gökyüzü
            {40, 36, 43, 47, 46},   // Kilit Ekranı
            {41, 38, 47, 39},   // Gece Şeridi
            {47, 48, 41, 37},   // Gece Penceresi
            {17, 2, 13, 15, 4},         // Neon: şehir gecesi, ışık izleri
            {12, 14, 0, 7, 11},         // Dergi: koyu gece manzaraları (parlak gündüz fotoğrafları çıkarıldı)
            {43, 45},   // Vitrin (döngü: derin)
            {9, 0, 11, 13, 15},         // Pano: Samanyolu ve gece gökleri
            {1, 6, 13, 8, 3},           // Cam: renkli aurora (maketteki gibi)
            {13, 3, 8, 1, 17},          // Konsol: derin gece, aurora
            {30, 24, 9, 0, 17},         // Kokpit: bozkırda tren, çöl, gece yolu
            {10, 16},                   // Nokta: zemin siyah, fotoğraf görünmez
            {44, 49, 47, 3},   // Salon
            {47, 41, 17, 13},   // Ev Gecesi
            {13, 2, 17, 45, 4},   // Afiş: koyu sinematik gece fotoğrafları
            {10, 16},   // Terminal: zemin siyah, fotoğraf görünmez
            {34, 32},   // Braun: zemin açık gri, fotoğraf görünmez
    };

    // kart malzemeleri
    static final int MAT_GLASS = 0, MAT_FROST = 1, MAT_PAPER = 2, MAT_NEON = 3, MAT_METAL = 4, MAT_VIVID = 5, MAT_NONE = 6;
    /** ALL ile aynı sırada: Sinema, Minimal, Kartlar, Yan Panel, Neon, Dergi, Izgara, Dock, Pano, Sade */
    static final int[] MAT = {MAT_GLASS, MAT_FROST, MAT_NONE, MAT_FROST, MAT_NEON, MAT_PAPER, MAT_GLASS, MAT_METAL, MAT_NONE, MAT_NONE, MAT_METAL, MAT_NONE, MAT_VIVID, MAT_METAL, MAT_NONE, MAT_NONE, MAT_PAPER};

    // arka plan döngü videosu (assets/loops/<ad>.mp4, ilk karesi <ad>.jpg); boşsa fotoğraf/düz zemin
    static final String[] LOOP = {"huzme", "yildiz", "", "sis", "izgara", "", "derin", "", "aurora", "parcacik", "", "", "kadife", "kor", "", "", ""};

    /** v20: 43 tema 17'ye indi. Eski kayıtlı seçimi yenisine eşler. */
    static final int[] MIGRATE = {0, 1, 2, 3, 4, 5, 6, 6, 7, 1, 8, 9, 10, 11, 1, 1, 1, 1, 1, 1, 3, 3, 3, 3, 6, 6, 6, 6, 12, 12, 12, 12, 13, 13, 13, 13, 2, 2, 2, 4, 14, 15, 16};

    static Theme get(int i) { return ALL[Math.max(0, Math.min(ALL.length - 1, i))]; }
}
