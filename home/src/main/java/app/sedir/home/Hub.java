package app.sedir.home;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.Xml;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.xmlpull.v1.XmlPullParser;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Gündem: yan yana dört konu kutusu — Genel haberler, İç politika, Dış politika, Teknoloji ve yapay zekâ.
 * Her kutuda başlıklar su gibi, kesintisiz ve çok yavaş aşağı doğru akar (tek zamanlayıcı, her kutu kendi hızında).
 * Kaynaklar: BBC Türkçe, DW Türkçe, Euronews (genel/politika/ekonomi); Euronews Next, ShiftDelete.Net, DonanımHaber (teknoloji/YZ).
 * Başlıktan anlaşılmayan içerik (soru başlıkları, rehber, analiz, video, indirim...) elenir.
 */
final class Hub extends LinearLayout {
    private static final Locale TR = new Locale("tr", "TR");
    private static final int N = 4;
    static final String[] NAMES = {L.t("GENEL HABERLER", "TOP STORIES"), L.t("İÇ POLİTİKA", "POLITICS"), L.t("DIŞ POLİTİKA", "WORLD"), L.t("TEKNOLOJİ · YAPAY ZEKÂ", "TECH · AI")};

    interface Listener { void onWeather(String text); }

    static final class News {
        final String title, source, feed;
        final long time;
        int score;
        String img, summary, link;   // küçük görsel adresi, kısa özet, haber sayfası (varsa)
        News(String title, String source, String feed, long time) { this.title = title; this.source = source; this.feed = feed; this.time = time; }
    }

    /** Tek konu kutusu: başlık + kayan şerit. */
    private final class Column {
        final LinearLayout box, feed;
        final FrameLayout window;
        final TextView extra, hint;
        final int color;
        final android.graphics.drawable.GradientDrawable bg;
        float setH, offset;
        float manual;   // kumandayla eklenen kayma
        int heldBase;   // odaklanınca akışın durduğu ortak konum
        boolean held;   // kumandayla odaklanıldı: otomatik akış durur
        boolean scrolling;   // OK ile girilen kaydırma modu (▲▼ haberleri kaydırır)

        void setScrolling(boolean on) {
            scrolling = on;
            hint.setText(on ? L.t("▲▼ kaydır  ·  OK: bitti", "▲▼ scroll  ·  OK: done") : L.t("OK: kaydır", "OK: scroll"));
            bg.setStroke(Ui.px(on ? 3f : 2.5f), on ? Ui.ACCENT : Ui.FOCUS);
        }
        android.animation.ValueAnimator nudge;

        Column(Context c, int i) {
            color = Ui.CAT[i];
            box = new LinearLayout(c);
            box.setOrientation(VERTICAL);
            bg = Ui.rounded(Ui.RADIUS, Ui.PANEL, Ui.LINE);
            if (Ui.theme.layout == Theme.CAM)   // Cam: buzlu cam zemin + odak çerçevesi üstte
                box.setBackground(new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{
                        new Glass(box, Ui.px(Ui.RADIUS), 0x260C0E16, 0x400C0E16), bg}));
            else box.setBackground(bg);
            box.setFocusable(true);
            box.setOnFocusChangeListener((v, has) -> {
                if (has) heldBase = ipos;
                else manual += heldBase - ipos;   // bırakınca kaldığı yerden akmaya devam etsin (zıplamasın)
                held = has;
                scrolling = false;
                Column.this.hint.setText(L.t("OK: kaydır", "OK: scroll"));
                bg.setStroke(has ? Ui.px(2.5f) : Math.max(1, Ui.px(1)), has ? Ui.FOCUS : Ui.LINE);
                bg.setColor(has ? Ui.PANEL_FOCUS : Ui.PANEL);
                Column.this.hint.setVisibility(has ? VISIBLE : GONE);
                Column.this.extra.setVisibility(!has && Column.this.extra.getText().length() > 0 ? VISIBLE : GONE);
            });
            // Normalde oklar gezinir (aşağı: uygulamalar, sağ/sol: diğer kutu). OK -> kaydırma modu: ▲▼ haberleri kaydırır.
            box.setOnKeyListener((v, code, e) -> {
                final int K_UP = android.view.KeyEvent.KEYCODE_DPAD_UP, K_DOWN = android.view.KeyEvent.KEYCODE_DPAD_DOWN;
                boolean ok = code == android.view.KeyEvent.KEYCODE_DPAD_CENTER || code == android.view.KeyEvent.KEYCODE_ENTER;
                boolean back = code == android.view.KeyEvent.KEYCODE_BACK;
                boolean side = code == android.view.KeyEvent.KEYCODE_DPAD_LEFT || code == android.view.KeyEvent.KEYCODE_DPAD_RIGHT;
                if (e.getAction() != android.view.KeyEvent.ACTION_DOWN) return ok || back || code == K_UP || code == K_DOWN;
                if (scrolling) {
                    if (code == K_DOWN) { scrollBy(Ui.px(118)); return true; }
                    if (code == K_UP) { scrollBy(-Ui.px(118)); return true; }
                    if (ok || back) { setScrolling(false); return true; }
                    if (side) { setScrolling(false); return false; }   // yandaki kutuya geç
                    return false;
                }
                if (ok) { setScrolling(true); return true; }
                if (code == K_DOWN || back) { if (onExit != null) onExit.run(); return true; }   // uygulamalara in
                if (code == K_UP) { if (onUp != null) onUp.run(); return true; }   // üstte yer yok (Konsol: uygulamalara çık)
                return false;   // sağ/sol: varsayılan gezinme (diğer kutu)
            });
            box.setPadding(Ui.px(26), Ui.px(18), Ui.px(26), 0);
            LinearLayout head = new LinearLayout(c);
            head.setGravity(Gravity.CENTER_VERTICAL);
            View dot = new View(c);
            dot.setBackground(Ui.rounded(999, color, 0));
            head.addView(dot, new LayoutParams(Ui.px(8), Ui.px(8)));
            TextView t = Ui.text(c, Ui.head, 15, Ui.INK);
            t.setText(NAMES[i]);
            t.setLetterSpacing(.18f);
            t.setSingleLine(true);
            t.setPadding(Ui.px(10), 0, 0, 0);
            head.addView(t, new LayoutParams(0, -2, 1f));
            extra = Ui.text(c, Ui.sans600, 15, Ui.INK_DIM);   // yalnızca Genel: döviz kurları
            extra.setSingleLine(true);
            extra.setVisibility(GONE);
            head.addView(extra);
            hint = Ui.text(c, Ui.sans600, 14, Ui.INK_DIM);   // odaktayken: nasıl kullanılır
            hint.setText(L.t("OK: kaydır", "OK: scroll"));
            hint.setSingleLine(true);
            hint.setVisibility(GONE);
            head.addView(hint);
            box.addView(head);
            // pencere, kayan listeyi tam boyunda ölçer (yoksa liste pencere boyuna kırpılıp alttan yeni satır gelmiyordu)
            window = new FrameLayout(c) {
                @Override protected void measureChildWithMargins(View child, int ws, int wu, int hs, int hu) {
                    super.measureChildWithMargins(child, ws, wu, child == feed ? MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED) : hs, hu);
                }
                // üst ve alt kenarda yazılar saydamlaşarak kaybolur (koyu bant yok)
                @Override protected float getTopFadingEdgeStrength() { return 1f; }
                @Override protected float getBottomFadingEdgeStrength() { return 1f; }
            };
            window.setClipChildren(true);
            window.setVerticalFadingEdgeEnabled(true);
            window.setFadingEdgeLength(Ui.px(30));
            window.setWillNotDraw(false);
            feed = new LinearLayout(c);
            feed.setOrientation(VERTICAL);
            window.addView(feed, new FrameLayout.LayoutParams(-1, -2));
            LayoutParams wp = new LayoutParams(-1, 0, 1f);
            wp.topMargin = Ui.px(6);
            box.addView(window, wp);
            setItems(null);
        }

        View item(News n, String text) {
            Context c = getContext();
            LinearLayout it = new LinearLayout(c);
            it.setOrientation(VERTICAL);
            it.setPadding(0, Ui.px(10), 0, Ui.px(10));
            if (n != null) {
                TextView tag = Ui.text(c, Ui.sans700, 14, color);
                tag.setLetterSpacing(.08f);
                tag.setSingleLine(true);
                tag.setText((n.source + "  ·  " + ago(System.currentTimeMillis() - n.time)).toUpperCase(TR));
                it.addView(tag);
            }
            TextView title = Ui.text(c, Ui.sans500, 20, n == null ? Ui.INK_DIM : Ui.INK);
            title.setMaxLines(3);
            title.setEllipsize(TextUtils.TruncateAt.END);
            title.setLineSpacing(0, 1.1f);
            title.setText(n != null ? n.title : text);
            LayoutParams tp = new LayoutParams(-1, -2);
            tp.topMargin = Ui.px(4);
            it.addView(title, tp);
            return it;
        }

        void setItems(List<News> list) {
            feed.removeAllViews();
            feed.setTranslationY(0);
            setH = 0;
            if (list == null || list.isEmpty()) {
                feed.addView(item(null, list == null ? L.t("Yükleniyor…", "Loading…") : L.t("Şu an öne çıkan bir gelişme yok", "No top story right now")));
                return;
            }
            // listeyi pencereyi rahatça dolduracak kadar art arda diz (kısa listeler de boşluksuz aksın)
            final int count = list.size();
            for (News n : list) feed.addView(item(n, null));
            feed.post(() -> {
                int one = feed.getChildAt(count - 1).getBottom();
                int copies = 1 + (int) Math.ceil((window.getHeight() + 1f) / Math.max(1, one));
                for (int c = 1; c < copies; c++) for (News n : list) feed.addView(item(n, null));
                feed.post(() -> {
                    setH = feed.getChildAt(count).getTop();   // bir liste boyu: o kadar kayınca başa sar (atlama görünmez)
                    manual = -(held ? heldBase : ipos);   // en yeni haber en üstte başlar
                    apply();
                });
            });
        }

        /** Kumandayla bir haber kadar kaydır (yumuşak). */
        void scrollBy(float dy) {
            if (setH <= 0) return;
            if (nudge != null) nudge.cancel();
            final float from = manual, to = manual + dy;
            nudge = android.animation.ValueAnimator.ofFloat(0f, 1f);
            nudge.setDuration(260);
            nudge.setInterpolator(new android.view.animation.DecelerateInterpolator());
            nudge.addUpdateListener(a -> { manual = from + (to - from) * (float) a.getAnimatedValue(); apply(); });
            nudge.start();
        }

        /**
         * Konum = ortak piksel sayacı + kumanda kayması. Tüm kutular aynı tam sayı sayaca bağlı olduğundan
         * hepsi aynı karede bir piksel kayar: saniyede ~9 çizim (kutu başına ayrı ayrı değil).
         */
        void apply() {
            if (setH <= 0) return;
            float o = (held ? heldBase : ipos) + manual;
            offset = ((o % setH) + setH) % setH;
            feed.setTranslationY(-Math.round(offset));   // liste yukarı kayar: okuma son dakikadan geriye doğru ilerler
        }
    }

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Column[] cols = new Column[N];
    /** Akış hızı (tasarım pikseli/sn). 0 = durgun. Ana ekranı düzenle menüsünden seçilir. */
    float speed = 9f;
    private long lastTick;
    private float pos;    // ortak akış konumu (piksel, kesirli)
    private int ipos;     // tam piksel: yalnızca bu değişince çizilir
    /** ~25 kez/sn uyanır; görüntü yalnızca bir piksel kayınca (≈ hız kadar kez/sn) yeniden çizilir. */
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            long now = android.os.SystemClock.uptimeMillis();
            float dt = Math.min(now - lastTick, 200) / 1000f;
            lastTick = now;
            pos += Ui.px(speed) * dt;
            int p = (int) pos;
            if (p != ipos) { ipos = p; for (int i = 0; i < N; i++) cols[i].apply(); }
            if (running && speed > 0) ui.postDelayed(this, 40);
        }
    };
    private boolean running;
    private long lastFetch;
    Listener listener;
    /** Haber kutusundan çıkış (Geri/OK): odak kartlara döner. */
    Runnable onExit, onUp;
    /** Genel haberler başlığında döviz kurları gösterilsin mi (Pano'da ayrı kutucukta). */
    boolean showRates = true;

    /** Verilen görünümün (kart) tam üstündeki haber kutusuna odaklan. */
    boolean focusAbove(View from) {
        if (getVisibility() != VISIBLE) return false;
        int[] a = new int[2];
        from.getLocationOnScreen(a);
        float cx = a[0] + from.getWidth() / 2f;
        Column best = null;
        float bestD = Float.MAX_VALUE;
        for (Column c : cols) {
            int[] b = new int[2];
            c.box.getLocationOnScreen(b);
            float d = Math.abs(b[0] + c.box.getWidth() / 2f - cx);
            if (d < bestD) { bestD = d; best = c; }
        }
        return best != null && best.box.requestFocus();
    }

    boolean owns(View v) {
        for (Column c : cols) if (c.box == v) return true;
        return false;
    }

    /** perRow: bir satırdaki kutu sayısı (4 = yan yana, 2 = 2x2). */
    Hub(Context c, int perRow) {
        super(c);
        setOrientation(VERTICAL);
        LinearLayout row = null;
        for (int i = 0; i < N; i++) {
            if (i % perRow == 0) {
                row = new LinearLayout(c);
                row.setOrientation(HORIZONTAL);
                LayoutParams rp = new LayoutParams(-1, 0, 1f);
                if (i > 0) rp.topMargin = Ui.px(21);
                addView(row, rp);
            }
            cols[i] = new Column(c, i);
            LayoutParams lp = new LayoutParams(0, -1, 1f);
            if (i % perRow > 0) lp.leftMargin = Ui.px(21);
            row.addView(cols[i].box, lp);
        }
    }

    // son indirilen veriler: tema değişince yeni Hub hemen gösterir, yeniden indirmez
    private static List<List<News>> cacheSets;
    private static double[] cacheRates;
    private static String cacheWx;
    private static long cacheTime;
    /** Hava konumu değişince eski önbellek beklenmeden yeniden indirilir. */
    static void dropCache() { cacheTime = 0; }
    /** Kartlar temasının manşeti, Pano'nun döviz kutucuğu gibi başka yerler için. */
    java.util.function.Consumer<List<List<News>>> onNews;
    java.util.function.Consumer<double[]> onRates;

    private void show(List<List<News>> sets, double[] rates, String wx) {
        if (sets != null) for (int i = 0; i < N; i++) cols[i].setItems(sets.get(i));
        if (rates != null && rates[0] > 0) {
            if (showRates) {
                cols[0].extra.setText(String.format(TR, "$ %.2f   € %.2f", rates[0], rates[1]));
                cols[0].extra.setVisibility(VISIBLE);
            }
            if (onRates != null) onRates.accept(rates);
        }
        if (sets != null && onNews != null) onNews.accept(sets);
        if (wx != null && listener != null) listener.onWeather(wx);
    }

    void start() {
        if (running) return;
        running = true;
        if (cacheTime > 0 && lastFetch == 0) { lastFetch = cacheTime; show(cacheSets, cacheRates, cacheWx); }
        long wait = Math.max(0, lastFetch + 10 * 60_000L - System.currentTimeMillis());
        ui.postDelayed(fetchTask, wait);
        lastTick = android.os.SystemClock.uptimeMillis();
        ui.post(tick);
    }

    void stop() {
        running = false;
        ui.removeCallbacksAndMessages(null);
        // tick de durdu (removeCallbacksAndMessages): başka uygulama açıkken hiç kare çizilmez
    }

    private final Runnable fetchTask = new Runnable() {
        @Override public void run() {
            lastFetch = System.currentTimeMillis();
            new Thread(() -> {
                List<List<News>> sets = getParent() != null ? fetchAll() : null;   // haber kutusu yoksa haber indirme
                double[] r = fetchRates();
                android.content.SharedPreferences sp = getContext().getSharedPreferences("hub", Context.MODE_PRIVATE);
                if (r != null && r[0] > 0) {
                    sp.edit().putFloat("usd", (float) r[0]).putFloat("eur", (float) r[1]).putFloat("gbp", (float) r[2]).apply();
                } else if (sp.contains("usd")) {
                    r = new double[]{sp.getFloat("usd", 0), sp.getFloat("eur", 0), sp.getFloat("gbp", 0)};
                }
                final double[] shown = r;
                String wx = Weather.fetch();
                ui.post(() -> {
                    if (sets != null) cacheSets = sets;
                    if (shown != null) cacheRates = shown;
                    if (wx != null) cacheWx = wx;
                    cacheTime = System.currentTimeMillis();
                    show(sets, shown, wx);
                });
            }).start();
            ui.postDelayed(this, 15 * 60_000L);
        }
    };

    static String ago(long ms) {
        long m = Math.max(0, ms / 60000);
        if (m < 1) return L.t("şimdi", "now");
        if (m < 60) return m + L.t(" dk önce", " min ago");
        long h = m / 60;
        if (h < 24) return h + L.t(" sa önce", " h ago");
        return (h / 24) + L.t(" gün önce", " d ago");
    }

    // ------------------------------------------------------------------ sınıflandırma
    private static final String[] BREAKING = {"son dakika", "acil", "flaş", "hayatını kaybetti", "deprem", "patlama", "saldırı"};
    private static final String[] TR_POL = {"türkiye", "ankara", "erdoğan", "tbmm", "meclis", "bakanlığı", "bakan ", "chp", "akp",
            "ak parti", "mhp", "dem parti", "iyi parti", "yeni parti", "özgür özel", "imamoğlu", "mansur yavaş", "bahçeli",
            "anayasa", "yargıtay", "danıştay", "savcı", "gözaltı", "tutuklan", "fezleke", "dokunulmazlık", "milletvekili",
            "belediye", "valilik", "kabine", "cumhurbaşkan", "muhalefet", "operasyon", "kürt", "pkk", "terör", "aday"};
    private static final String[] WORLD = {"abd", "trump", "beyaz saray", "putin", "rusya", "ukrayna", "zelenski", "nato",
            "avrupa birliği", " ab ", "israil", "gazze", "hamas", "iran", "suriye", "irak", "lübnan", "çin", "şi cinping",
            "almanya", "fransa", "ingiltere", "yunanistan", "kıbrıs", "birleşmiş milletler", " bm ", "savaş", "ateşkes",
            "saldırı", "seçim", "başbakan", "devlet başkanı", "zirve", "dışişleri", "büyükelçi", "yaptırım", "darbe", "istifa"};
    private static final String[] AI = {"yapay zeka", "yapay zekâ", "openai", "chatgpt", "gpt-", "gemini", "anthropic", "claude",
            "llm", "dil modeli", "deepmind", "copilot", "grok", "xai", "mistral", "deepseek", "midjourney", "sora", "seedance",
            "nvidia", "üretken", "otonom", "robot", "veri merkezi"};
    private static final String[] FEATURE = {"nedir", "nasıl", "niçin", "hangi", "kimdir", "nelerdir", "fotoğraflarla",
            "video", "analiz", "köşe yazısı", "röportaj", "podcast", "tarif", "belgesel", "galeri", "ipuçları", "rehber",
            "burç", "tarihte bugün", "hava durumu", "nöbetçi eczane", "canlı izle", "şifresiz", "deprem mi oldu", "hatıra", "nostalji"};
    private static final String[] TECH_JUNK = {"indirim", "kampanya", "black friday", "fırsat", "kupon", "fiyat listesi",
            "en çok izlenen", "film", "dizi", "fragman", "burç", "hediye", "çekiliş", "sızdı"};

    private static boolean any(String t, String[] keys) { for (String k : keys) if (t.contains(k)) return true; return false; }

    private static int count(String t, String[] keys) { int n = 0; for (String k : keys) if (t.contains(k)) n++; return n; }

    private static List<List<News>> fetchAll() {
        List<News> all = new ArrayList<>();
        String[][] feeds = {
                {"https://feeds.bbci.co.uk/turkce/rss.xml", "BBC Türkçe", "gen"},
                {"https://rss.dw.com/rdf/rss-tur-all", "DW Türkçe", "gen"},
                {"https://tr.euronews.com/rss", "Euronews", "gen"},
                {"https://rss.dw.com/rdf/rss-tur-eco", "DW Türkçe", "gen"},
                {"https://rss.dw.com/rdf/rss-tur-pol", "DW Türkçe", "gen"},
                {"https://tr.euronews.com/rss?level=theme&name=news", "Euronews", "gen"},
                {"https://tr.euronews.com/rss?level=theme&name=business", "Euronews", "gen"},
                {"https://tr.euronews.com/rss?level=vertical&name=next", "Euronews Next", "tech"},
                {"https://shiftdelete.net/feed", "ShiftDelete", "tech"},
                {"https://www.donanimhaber.com/rss/tum/", "DonanımHaber", "tech"},
        };
        for (String[] f : feeds) {
            try { parseFeed(get(f[0]), f[1], f[2], all, 50); } catch (Exception ignored) { }
        }
        if (all.isEmpty()) return null;
        long now = System.currentTimeMillis();
        List<List<News>> sets = new ArrayList<>();
        for (int i = 0; i < N; i++) sets.add(new ArrayList<>());
        all.sort((a, b) -> Long.compare(b.time, a.time));
        for (News n : all) {
            if (n.time <= 0) continue;
            String t = " " + n.title.toLowerCase(TR) + " ";
            if (t.trim().endsWith("?")) continue;
            double hours = (now - n.time) / 3_600_000.0;
            int target, weight;
            if (any(t, AI) && hours < 24 * 7 && !any(t, TECH_JUNK)) { target = 3; weight = 2; }
            else if (n.feed.equals("tech")) { if (hours > 72 || any(t, TECH_JUNK) || any(t, FEATURE)) continue; target = 3; weight = 0; }
            else {
                if (hours > 48 || any(t, FEATURE)) continue;
                int pol = count(t, TR_POL), wld = count(t, WORLD);
                if (pol > 0 && pol >= wld) target = 1;
                else if (wld > 0) target = 2;
                else target = 0;   // ekonomi, afet, toplum vb.
                weight = Math.min(pol + wld, 3) + (any(t, BREAKING) ? 3 : 0);
            }
            // sıralama anahtarı: saat cinsinden yaş, her önem puanı ~3 saat öne alır (son dakika + önemli üstte)
            n.score = (int) Math.round(hours * 10) - weight * 30;
            List<News> s = sets.get(target);
            if (s.size() >= 20) continue;
            boolean dup = false;
            for (List<News> other : sets) for (News o : other) if (same(o.title, n.title)) { dup = true; break; }
            if (!dup) s.add(n);
        }
        // her kutuda: en üstte son dakika ve önemli olanlar, aşağı doğru daha eski/ikincil haberler
        for (List<News> s : sets) s.sort((a, b) -> Integer.compare(a.score, b.score));
        return sets;
    }

    /** Aynı olay farklı kaynakta: 5+ harfli kelimelerden en az 3'ü ortaksa tekrar sayılır. */
    private static boolean same(String a, String b) {
        java.util.Set<String> wa = new java.util.HashSet<>();
        for (String w : a.toLowerCase(TR).split("[^a-zA-Z0-9çğıöşüâîûÇĞİÖŞÜ]+")) if (w.length() >= 5) wa.add(w.substring(0, 5));
        int common = 0;
        for (String w : b.toLowerCase(TR).split("[^a-zA-Z0-9çğıöşüâîûÇĞİÖŞÜ]+")) if (w.length() >= 5 && wa.remove(w.substring(0, 5))) common++;
        return common >= 3;
    }

    /** RSS (item/pubDate), RDF (item/dc:date) ve Atom (entry/updated) beslemelerini okur. */
    private static void parseFeed(InputStream in, String source, String feed, List<News> out, int max) throws Exception {
        try (InputStream s = in) {
            XmlPullParser p = Xml.newPullParser();
            p.setInput(s, "UTF-8");
            String title = null, date = null, img = null, sum = null, link = null;
            boolean inItem = false;
            int count = 0;
            for (int ev = p.getEventType(); ev != XmlPullParser.END_DOCUMENT && count < max; ev = p.next()) {
                if (ev == XmlPullParser.START_TAG) {
                    String n = p.getName();
                    if ("item".equals(n) || "entry".equals(n)) { inItem = true; title = null; date = null; img = null; sum = null; link = null; }
                    else if (inItem && "title".equals(n)) title = p.nextText();
                    else if (inItem && date == null && ("pubDate".equals(n) || "updated".equals(n) || "published".equals(n)
                            || "date".equals(n) || "dc:date".equals(n))) date = p.nextText();
                    else if (inItem && link == null && "link".equals(n)) {
                        String hr = p.getAttributeValue(null, "href");   // Atom: <link href=".."/>
                        link = hr != null ? hr : p.nextText();
                        if (link != null) link = link.trim();
                    }
                    else if (inItem && img == null && (n.endsWith("thumbnail") || "media:content".equals(n) || "enclosure".equals(n))) {
                        String u = p.getAttributeValue(null, "url"), ty = p.getAttributeValue(null, "type");
                        if (u != null && u.startsWith("http") && (ty == null || ty.startsWith("image"))) img = u;
                    } else if (inItem && ("description".equals(n) || "summary".equals(n) || "content:encoded".equals(n))) {
                        String d = p.nextText();
                        if (d != null) {
                            if (img == null) {
                                java.util.regex.Matcher m = java.util.regex.Pattern.compile("<img[^>]+src=[\"']([^\"']+)").matcher(d);
                                if (m.find() && m.group(1).startsWith("http")) img = m.group(1);
                            }
                            if (sum == null) {
                                String t = clean(d.replaceAll("<[^>]+>", " "));
                                if (t.length() > 20) sum = t.length() > 220 ? t.substring(0, t.lastIndexOf(' ', 217) > 0 ? t.lastIndexOf(' ', 217) : 217) + "…" : t;
                            }
                        }
                    }
                } else if (ev == XmlPullParser.END_TAG && ("item".equals(p.getName()) || "entry".equals(p.getName()))) {
                    inItem = false;
                    if (title != null && !title.trim().isEmpty()) {
                        News nw = new News(clean(title), source, feed, parseDate(date));
                        nw.img = img;
                        nw.summary = sum;
                        nw.link = link != null && link.startsWith("http") ? link : null;
                        out.add(nw);
                        count++;
                    }
                }
            }
        }
    }

    private static String clean(String s) {
        String t = android.text.Html.fromHtml(s, android.text.Html.FROM_HTML_MODE_LEGACY).toString();
        t = t.replaceAll("\\s+", " ").replaceFirst("(?i)^(son dakika|flaş)( haberi)?\\s*[:!|-]\\s*", "").trim();
        return t.isEmpty() ? t : t.substring(0, 1).toUpperCase(TR) + t.substring(1);
    }

    private static long parseDate(String d) {
        if (d == null) return 0;
        String[] fmts = {"EEE, dd MMM yyyy HH:mm:ss zzz", "EEE, dd MMM yyyy HH:mm:ss Z", "yyyy-MM-dd'T'HH:mm:ssXXX",
                "yyyy-MM-dd'T'HH:mm:ss.SSSXXX", "yyyy-MM-dd'T'HH:mm:ss'Z'"};
        for (String f : fmts) {
            try {
                SimpleDateFormat sdf = new SimpleDateFormat(f, Locale.US);
                if (f.endsWith("'Z'")) sdf.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
                return sdf.parse(d.trim()).getTime();
            } catch (Exception ignored) { }
        }
        return 0;
    }

    /** TCMB günlük kurları (döviz satış): USD, EUR, GBP */
    private static double[] fetchRates() {
        try (InputStream s = get("https://www.tcmb.gov.tr/kurlar/today.xml")) {
            XmlPullParser p = Xml.newPullParser();
            p.setInput(s, "UTF-8");
            double[] r = new double[3];
            String code = null;
            for (int ev = p.getEventType(); ev != XmlPullParser.END_DOCUMENT; ev = p.next()) {
                if (ev != XmlPullParser.START_TAG) continue;
                if ("Currency".equals(p.getName())) code = p.getAttributeValue(null, "Kod");
                else if ("ForexSelling".equals(p.getName()) && code != null) {
                    int i = "USD".equals(code) ? 0 : "EUR".equals(code) ? 1 : "GBP".equals(code) ? 2 : -1;
                    if (i >= 0) { try { r[i] = Double.parseDouble(p.nextText().trim()); } catch (Exception ignored) { } }
                }
            }
            return r;
        } catch (Exception e) {
            return null;
        }
    }

    private static InputStream get(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(10000);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 12) SedirHome/1.0");
        try (InputStream in = c.getInputStream()) {
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            return new java.io.ByteArrayInputStream(bo.toByteArray());
        } finally {
            c.disconnect();
        }
    }
}
