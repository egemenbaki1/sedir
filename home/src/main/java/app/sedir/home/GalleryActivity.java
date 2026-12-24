package app.sedir.home;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Outline;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.LruCache;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * The theme gallery of sedir.brand35.com on the TV: browse, filter by type, colour and tone, like, and install.
 * A downloaded pack is installed only when its size and SHA-256 match the gallery's index, and then it still passes
 * the importer's own checks. "Send my theme" uploads one of the user's own themes for review.
 */
public class GalleryActivity extends Activity {
    static final String BASE = "https://sedir.brand35.com/galeri/";
    private static final int BG = 0xff100c0b, CARD = 0xff1c1614, PEACH = 0xffffc19e, PAPER = 0xfffff6eb, DIM = 0xffb9aca2, LINE = 0x24ffffff;
    private static final int COLS = 4;

    /** One theme of the gallery's index.json. */
    static final class Item {
        String id, nameTr, nameEn, author, type, tone, source, preview, file, sha, license, added;
        List<String> families = new ArrayList<>();
        int[] colors = new int[0];
        long size;
        int minVersion;
        boolean community;
        String name() { return L.tr() ? nameTr : nameEn; }
        boolean pack() { return "pack".equals(source); }
    }

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newFixedThreadPool(3);
    private final LruCache<String, Bitmap> images = new LruCache<String, Bitmap>(48 * 1024 * 1024) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
    };
    private final Map<String, Integer> counts = new HashMap<>();
    private final Set<String> mine = new HashSet<>();
    private final List<Item> items = new ArrayList<>();
    private final Map<String, String[]> typeLabels = new HashMap<>(), familyLabels = new HashMap<>();
    private final List<String> typeOrder = new ArrayList<>(), familyOrder = new ArrayList<>();
    private String base, voter, type = "", fam = "", tone = "", sort = "pop";
    private SharedPreferences prefs;
    private FrameLayout root;
    private LinearLayout chipRow, grid;
    private ScrollView scroll;
    private TextView count, sortBtn;
    private FrameLayout detail;
    private Item shown;
    private TextView detailStatus, detailPrimary, detailLike;
    private boolean busy;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        Back.claim(this);   // Back reaches onBackPressed() on every Android version
        if (Ui.sans500 == null) Ui.init(this, getResources().getDisplayMetrics().widthPixels);
        prefs = getSharedPreferences("home", MODE_PRIVATE);
        voter = prefs.getString("galeri_oylayan", "");
        if (voter.isEmpty()) prefs.edit().putString("galeri_oylayan", voter = UUID.randomUUID().toString()).apply();
        base = BASE;
        String test = getIntent().getStringExtra("galeri");   // debug builds only: a local copy of the site
        if (test != null && (getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0) base = test.endsWith("/") ? test : test + "/";
        build();
        load();
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        io.shutdownNow();
    }

    // ------------------------------------------------------------------ layout

    private void build() {
        root = new FrameLayout(this);
        root.setBackgroundColor(BG);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(Ui.px(96), Ui.px(52), Ui.px(96), 0);
        root.addView(page, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.BOTTOM);
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView eyebrow = Ui.text(this, Ui.sans700, 20, PEACH);
        eyebrow.setText(L.t("—  TEMA GALERİSİ", "—  THEME GALLERY"));
        eyebrow.setLetterSpacing(.16f);
        titles.addView(eyebrow);
        TextView title = Ui.text(this, Ui.sans700, 58, PAPER);
        title.setText(L.t("Ekranına yeni bir yüz.", "A new face for your screen."));
        title.setLetterSpacing(-.03f);
        titles.addView(title);
        head.addView(titles, new LinearLayout.LayoutParams(0, -2, 1));
        sortBtn = pill(head, sortLabel(), false, v -> {
            sort = "pop".equals(sort) ? "new" : "new".equals(sort) ? "az" : "pop";
            sortBtn.setText(sortLabel());
            render(false);
        });
        pill(head, L.t("Temamı gönder  ↑", "Send my theme  ↑"), false, v -> sendMine());
        page.addView(head);

        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setClipToPadding(false);
        hs.setPadding(0, Ui.px(30), 0, Ui.px(16));
        chipRow = new LinearLayout(this);
        chipRow.setGravity(Gravity.CENTER_VERTICAL);
        hs.addView(chipRow);
        page.addView(hs);

        count = Ui.text(this, Ui.sans500, 22, DIM);
        count.setText(L.t("Galeri yükleniyor…", "Loading the gallery…"));
        page.addView(count, new LinearLayout.LayoutParams(-1, -2));

        scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        scroll.setPadding(0, Ui.px(22), 0, Ui.px(80));
        grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(grid, new ScrollView.LayoutParams(-1, -2));
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        Access.attach(this);
    }

    private String sortLabel() {
        return L.t("Sırala: ", "Sort: ") + ("new".equals(sort) ? L.t("En yeni", "Newest") : "az".equals(sort) ? "A–Z" : L.t("En beğenilen", "Most liked"));
    }

    private TextView pill(ViewGroup parent, String text, boolean on, View.OnClickListener click) {
        TextView v = Ui.text(this, Ui.sans700, 22, PAPER);
        v.setText(text);
        v.setGravity(Gravity.CENTER);
        v.setFocusable(true);
        v.setPadding(Ui.px(24), 0, Ui.px(24), 0);
        v.setTag(on);
        paintPill(v, false);
        v.setOnFocusChangeListener((x, f) -> paintPill(v, f));
        v.setOnClickListener(click);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, Ui.px(58));
        lp.leftMargin = Ui.px(12);
        parent.addView(v, lp);
        return v;
    }

    /** Focused: peach. Selected: paper. Otherwise an outline. */
    private void paintPill(TextView v, boolean focused) {
        boolean on = Boolean.TRUE.equals(v.getTag());
        v.setBackground(Ui.rounded(29, focused ? PEACH : on ? PAPER : 0x00000000, focused || on ? 0 : LINE));
        v.setTextColor(focused || on ? 0xff1a100a : PAPER);
        v.setShadowLayer(0, 0, 0, 0);   // dark text on a light pill needs no shadow
    }

    private void chips() {
        chipRow.removeAllViews();
        chip(L.t("Tüm türler", "All types"), type.isEmpty(), () -> { type = ""; render(true); });
        for (String t : typeOrder) {
            String[] lab = typeLabels.get(t);
            chip(L.tr() ? lab[0] : lab[1], t.equals(type), () -> { type = t.equals(type) ? "" : t; render(true); });
        }
        gap();
        for (String f : familyOrder) swatch(f);
        gap();
        chip(L.t("Koyu", "Dark"), "koyu".equals(tone), () -> { tone = "koyu".equals(tone) ? "" : "koyu"; render(true); });
        chip(L.t("Açık", "Light"), "acik".equals(tone), () -> { tone = "acik".equals(tone) ? "" : "acik"; render(true); });
    }

    private void chip(String text, boolean on, Runnable r) {
        TextView v = pill(chipRow, text, on, x -> r.run());
        ((LinearLayout.LayoutParams) v.getLayoutParams()).leftMargin = chipRow.getChildCount() == 1 ? 0 : Ui.px(10);
    }

    private void gap() {
        View g = new View(this);
        g.setBackgroundColor(LINE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.px(2), Ui.px(34));
        lp.leftMargin = lp.rightMargin = Ui.px(16);
        chipRow.addView(g, lp);
    }

    private void swatch(String f) {
        String[] lab = familyLabels.get(f);
        int colour = parse(lab.length > 2 ? lab[2] : "#888888");
        FrameLayout v = new FrameLayout(this);
        v.setFocusable(true);
        v.setContentDescription(L.tr() ? lab[0] : lab[1]);
        boolean on = f.equals(fam);
        Runnable paint = () -> {
            boolean focused = v.isFocused();
            GradientDrawable d = new GradientDrawable();
            d.setShape(GradientDrawable.OVAL);
            d.setColor(colour);
            d.setStroke(Ui.px(focused ? 5 : on ? 4 : 0), focused ? PEACH : PAPER);
            v.setBackground(d);
            v.setScaleX(focused ? 1.18f : 1f);
            v.setScaleY(focused ? 1.18f : 1f);
        };
        paint.run();
        v.setOnFocusChangeListener((x, h) -> { paint.run(); count.setText(h ? (L.tr() ? lab[0] : lab[1]) : countText()); });
        v.setOnClickListener(x -> { fam = on ? "" : f; render(true); });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.px(46), Ui.px(46));
        lp.leftMargin = Ui.px(12);
        chipRow.addView(v, lp);
    }

    // ------------------------------------------------------------------ data

    private void load() {
        io.execute(() -> {
            try {
                JSONObject idx = new JSONObject(get(base + "index.json", 2_000_000));
                List<Item> list = parseIndex(idx, typeLabels, typeOrder, familyLabels, familyOrder);
                Map<String, Integer> c = new HashMap<>();
                Set<String> m = new HashSet<>();
                try {
                    JSONObject v = new JSONObject(get(base + "api/oy.php?oylayan=" + voter, 2_000_000));
                    JSONObject s = v.optJSONObject("sayilar");
                    if (s != null) for (java.util.Iterator<String> it = s.keys(); it.hasNext(); ) { String k = it.next(); c.put(k, s.optInt(k)); }
                    JSONArray b = v.optJSONArray("benim");
                    if (b != null) for (int i = 0; i < b.length(); i++) m.add(b.optString(i));
                } catch (Exception e) { android.util.Log.w("SedirGallery", "votes", e); }
                ui.post(() -> {
                    items.clear(); items.addAll(list);
                    counts.clear(); counts.putAll(c);
                    mine.clear(); mine.addAll(m);
                    chips();
                    render(false);
                    View first = grid.getChildCount() > 0 ? ((ViewGroup) grid.getChildAt(0)).getChildAt(0) : null;
                    if (first != null) first.requestFocus();
                });
            } catch (Exception e) {
                android.util.Log.w("SedirGallery", "index", e);
                ui.post(this::offline);
            }
        });
    }

    /** Parses the gallery index; labels and their order fill the given maps. Package-private for tests. */
    static List<Item> parseIndex(JSONObject idx, Map<String, String[]> types, List<String> typeOrder,
                                 Map<String, String[]> fams, List<String> famOrder) throws Exception {
        JSONObject labels = idx.getJSONObject("labels");
        readLabels(labels.getJSONObject("types"), types, typeOrder);
        readLabels(labels.getJSONObject("families"), fams, famOrder);
        List<Item> list = new ArrayList<>();
        JSONArray a = idx.getJSONArray("themes");
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i);
            Item t = new Item();
            t.id = o.getString("id");
            if (!t.id.matches("[a-z0-9-]{2,32}")) continue;
            Object n = o.opt("name");
            if (n instanceof JSONObject) { t.nameTr = ((JSONObject) n).optString("tr", t.id); t.nameEn = ((JSONObject) n).optString("en", t.nameTr); }
            else t.nameTr = t.nameEn = String.valueOf(n);
            t.author = o.optString("author", "Sedir");
            t.type = o.optString("type", "minimal");
            if (!types.containsKey(t.type)) t.type = typeOrder.isEmpty() ? t.type : typeOrder.get(typeOrder.size() - 1);
            t.tone = o.optString("tone", "koyu");
            t.source = o.optString("source", "builtin");
            t.community = o.optBoolean("community");
            t.preview = o.optString("preview");
            t.file = o.optString("file", null);
            t.sha = o.optString("sha256", "").toLowerCase(Locale.ROOT);
            t.size = o.optLong("size");
            t.license = o.optString("license", "");
            t.added = o.optString("added", "");
            t.minVersion = o.optInt("minVersion");
            JSONArray f = o.optJSONArray("families");
            if (f != null) for (int k = 0; k < f.length(); k++) t.families.add(f.optString(k));
            JSONArray c = o.optJSONArray("colors");
            if (c != null) { t.colors = new int[c.length()]; for (int k = 0; k < c.length(); k++) t.colors[k] = parse(c.optString(k)); }
            if (t.pack() && (t.file == null || !t.file.matches("paketler/[a-z0-9-]{2,32}\\.sedirtema") || !t.sha.matches("[0-9a-f]{64}"))) continue;
            if (!t.preview.matches("onizleme/[a-z0-9-]{2,32}\\.webp")) continue;   // only files of the gallery itself
            list.add(t);
        }
        return list;
    }

    private static void readLabels(JSONObject o, Map<String, String[]> into, List<String> order) throws Exception {
        for (java.util.Iterator<String> it = o.keys(); it.hasNext(); ) {
            String k = it.next();
            JSONArray a = o.getJSONArray(k);
            String[] v = new String[a.length()];
            for (int i = 0; i < v.length; i++) v[i] = a.getString(i);
            into.put(k, v);
            order.add(k);
        }
    }

    /** Filters and sorts as the TV shows them. Package-private for tests. */
    static List<Item> visible(List<Item> all, String type, String fam, String tone, String sort, Map<String, Integer> counts) {
        List<Item> out = new ArrayList<>();
        for (Item t : all)
            if ((type.isEmpty() || type.equals(t.type)) && (fam.isEmpty() || t.families.contains(fam)) && (tone.isEmpty() || tone.equals(t.tone)))
                out.add(t);
        java.text.Collator col = java.text.Collator.getInstance(new Locale(L.tr() ? "tr" : "en"));
        Collections.sort(out, (a, b) -> {
            if ("az".equals(sort)) return col.compare(a.name(), b.name());
            if ("new".equals(sort)) { int d = b.added.compareTo(a.added); return d != 0 ? d : col.compare(a.name(), b.name()); }
            int d = Integer.compare(counts.getOrDefault(b.id, 0), counts.getOrDefault(a.id, 0));
            return d != 0 ? d : b.added.compareTo(a.added);
        });
        return out;
    }

    private void offline() {
        count.setText(L.t("Galeriye ulaşılamadı. İnternet bağlantısını kontrol et.", "The gallery can't be reached. Check the internet connection."));
        grid.removeAllViews();
        LinearLayout row = new LinearLayout(this);
        grid.addView(row);
        TextView retry = pill(row, L.t("Tekrar dene", "Try again"), false, v -> { count.setText(L.t("Galeri yükleniyor…", "Loading the gallery…")); grid.removeAllViews(); load(); });
        ((LinearLayout.LayoutParams) retry.getLayoutParams()).leftMargin = 0;
        retry.requestFocus();
    }

    private String countText() {
        int n = visible(items, type, fam, tone, sort, counts).size();
        return L.t(n + " tema", n + (n == 1 ? " theme" : " themes"));
    }

    // ------------------------------------------------------------------ grid

    private void render(boolean keepChipFocus) {
        View focus = getCurrentFocus();
        int chipAt = focus != null && focus.getParent() == chipRow ? chipRow.indexOfChild(focus) : -1;
        if (keepChipFocus || chipAt >= 0) chips();
        List<Item> list = visible(items, type, fam, tone, sort, counts);
        count.setText(countText());
        grid.removeAllViews();
        LinearLayout row = null;
        int w = (Ui.px(1920 - 192) - Ui.px(32) * (COLS - 1)) / COLS;
        for (int i = 0; i < list.size(); i++) {
            if (i % COLS == 0) {
                row = new LinearLayout(this);
                row.setClipChildren(false);
                LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, -2);
                rl.bottomMargin = Ui.px(34);
                grid.addView(row, rl);
            }
            View card = card(list.get(i), w);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(w, -2);
            if (i % COLS > 0) lp.leftMargin = Ui.px(32);
            row.addView(card, lp);
        }
        if (list.isEmpty()) {
            TextView empty = Ui.text(this, Ui.sans500, 26, DIM);
            empty.setText(L.t("Bu filtrelere uyan tema yok.", "No theme matches these filters."));
            grid.addView(empty);
        }
        if (chipAt >= 0 && chipAt < chipRow.getChildCount()) chipRow.getChildAt(chipAt).requestFocus();
    }

    private View card(Item t, int w) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setFocusable(true);
        card.setClipChildren(false);
        card.setTag(t.id);
        FrameLayout pic = new FrameLayout(this);
        int h = w * 9 / 16;
        pic.setBackground(Ui.rounded(18, CARD, 0));
        pic.setClipToOutline(true);
        pic.setOutlineProvider(round(18));
        ImageView img = new ImageView(this);
        img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        pic.addView(img, new FrameLayout.LayoutParams(-1, -1));
        TextView tag = Ui.text(this, Ui.sans700, 17, t.community ? 0xff1a100a : PAPER);
        tag.setText(badge(t));
        tag.setPadding(Ui.px(12), Ui.px(4), Ui.px(12), Ui.px(4));
        tag.setBackground(Ui.rounded(14, t.community ? PEACH : 0xcc100c0b, 0));
        FrameLayout.LayoutParams tl = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START);
        tl.leftMargin = tl.topMargin = Ui.px(12);
        pic.addView(tag, tl);
        View ring = new View(this);
        ring.setBackground(Ui.rounded(18, 0, 0));
        ((GradientDrawable) ring.getBackground()).setStroke(Ui.px(5), PEACH);
        ring.setVisibility(View.INVISIBLE);
        pic.addView(ring, new FrameLayout.LayoutParams(-1, -1));
        card.addView(pic, new LinearLayout.LayoutParams(w, h));

        LinearLayout meta = new LinearLayout(this);
        meta.setGravity(Gravity.CENTER_VERTICAL);
        meta.setPadding(Ui.px(4), Ui.px(14), Ui.px(4), 0);
        TextView name = Ui.text(this, Ui.sans700, 26, PAPER);
        name.setText(t.name());
        name.setSingleLine();
        name.setEllipsize(TextUtils.TruncateAt.END);
        meta.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        for (int c : t.colors) {
            View dot = new View(this);
            GradientDrawable d = new GradientDrawable();
            d.setShape(GradientDrawable.OVAL);
            d.setColor(c);
            d.setStroke(Ui.px(2), BG);
            dot.setBackground(d);
            LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(Ui.px(18), Ui.px(18));
            dl.leftMargin = -Ui.px(4);
            meta.addView(dot, dl);
        }
        TextView likes = Ui.text(this, Ui.sans700, 21, mine.contains(t.id) ? PEACH : DIM);
        likes.setText((mine.contains(t.id) ? "♥ " : "♡ ") + counts.getOrDefault(t.id, 0));
        LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(-2, -2);
        ll.leftMargin = Ui.px(16);
        meta.addView(likes, ll);
        card.addView(meta);

        card.setOnFocusChangeListener((v, f) -> {
            ring.setVisibility(f ? View.VISIBLE : View.INVISIBLE);
            pic.animate().scaleX(f ? 1.045f : 1f).scaleY(f ? 1.045f : 1f).setDuration(160).start();
            name.setTextColor(f ? PEACH : PAPER);
            if (f) {   // keep the focused row fully on screen
                View row = (View) v.getParent();
                int top = row.getTop() - Ui.px(22), bottom = row.getBottom() + Ui.px(40);
                if (top < scroll.getScrollY()) scroll.smoothScrollTo(0, Math.max(0, top));
                else if (bottom > scroll.getScrollY() + scroll.getHeight()) scroll.smoothScrollTo(0, bottom - scroll.getHeight());
            }
        });
        card.setOnClickListener(v -> openDetail(t));
        image(t, img, w);
        return card;
    }

    private String badge(Item t) {
        if (t.id.equals(prefs.getString("theme_id", ""))) return L.t("Kullanılıyor", "In use");
        if (t.community) return L.t("Topluluk", "Community");
        if (t.pack()) return installed(t) ? L.t("Yüklü", "Installed") : L.t("İndir", "Download");
        String[] lab = typeLabels.get(t.type);
        return lab == null ? t.type : L.tr() ? lab[0] : lab[1];
    }

    private boolean installed(Item t) {
        for (ThemePack p : ThemePacks.all(this)) if (p.id.equals(t.id)) return true;
        return false;
    }

    private static ViewOutlineProvider round(float r) {
        return new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), Ui.px(r)); }
        };
    }

    /** Preview from memory, then the disk cache, then the gallery. */
    private void image(Item t, ImageView into, int width) {
        String key = t.id + "@" + width;
        Bitmap b = images.get(key);
        if (b != null) { into.setImageBitmap(b); return; }
        into.setTag(key);
        io.execute(() -> {
            try {
                File dir = new File(getCacheDir(), "galeri");
                dir.mkdirs();
                File f = new File(dir, t.id + ".webp");
                if (!f.isFile() || System.currentTimeMillis() - f.lastModified() > 86_400_000L) {
                    byte[] data = getBytes(base + t.preview, 3_000_000);
                    try (FileOutputStream o = new FileOutputStream(f)) { o.write(data); }
                }
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                BitmapFactory.decodeFile(f.getPath(), o);
                o.inSampleSize = 1;
                while (o.outWidth / (o.inSampleSize * 2) >= width) o.inSampleSize *= 2;
                o.inJustDecodeBounds = false;
                Bitmap bmp = BitmapFactory.decodeFile(f.getPath(), o);
                if (bmp == null) return;
                images.put(key, bmp);
                ui.post(() -> { if (key.equals(into.getTag())) into.setImageBitmap(bmp); });
            } catch (Exception e) { android.util.Log.w("SedirGallery", "preview " + t.id, e); }
        });
    }

    // ------------------------------------------------------------------ detail

    private void openDetail(Item t) {
        shown = t;
        if (detail != null) root.removeView(detail);
        detail = new FrameLayout(this);
        detail.setBackgroundColor(0xff100c0b);   // opaque: the grid must not show through the text
        detail.setClickable(true);
        LinearLayout box = new LinearLayout(this);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setPadding(Ui.px(96), 0, Ui.px(96), 0);
        detail.addView(box, new FrameLayout.LayoutParams(-1, -1));

        int iw = Ui.px(1056), ih = Ui.px(594);
        ImageView big = new ImageView(this);
        big.setScaleType(ImageView.ScaleType.CENTER_CROP);
        big.setBackground(Ui.rounded(24, CARD, 0));
        big.setClipToOutline(true);
        big.setOutlineProvider(round(24));
        box.addView(big, new LinearLayout.LayoutParams(iw, ih));
        image(t, big, iw);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, -2, 1);
        cl.leftMargin = Ui.px(64);
        box.addView(col, cl);
        String[] lab = typeLabels.get(t.type);
        TextView eyebrow = Ui.text(this, Ui.sans700, 20, PEACH);
        eyebrow.setText("—  " + (lab == null ? t.type : (L.tr() ? lab[0] : lab[1])).toUpperCase(new Locale(L.tr() ? "tr" : "en"))
                + (t.community ? L.t("  ·  TOPLULUK", "  ·  COMMUNITY") : ""));
        eyebrow.setLetterSpacing(.16f);
        col.addView(eyebrow);
        TextView name = Ui.text(this, Ui.sans700, 60, PAPER);
        name.setText(t.name());
        name.setLetterSpacing(-.03f);
        col.addView(name);
        StringBuilder facts = new StringBuilder();
        facts.append(L.t("Hazırlayan  ", "By  ")).append(t.author);
        List<String> fn = new ArrayList<>();
        for (String f : t.families) { String[] fl = familyLabels.get(f); if (fl != null) fn.add(L.tr() ? fl[0] : fl[1]); }
        if (!fn.isEmpty()) facts.append("\n").append(L.t("Renk  ", "Colour  ")).append(TextUtils.join(", ", fn));
        if (t.pack()) facts.append("\n").append(L.t("Boyut  ", "Size  ")).append(sizeLabel(t.size));
        if (!t.license.isEmpty()) facts.append("\n").append(L.t("Lisans  ", "Licence  ")).append(t.license.length() > 48 ? t.license.substring(0, 47) + "…" : t.license);
        TextView ft = Ui.text(this, Ui.sans500, 24, DIM);
        ft.setText(facts);
        ft.setLineSpacing(Ui.px(8), 1f);
        LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(-1, -2);
        fl.topMargin = Ui.px(18);
        col.addView(ft, fl);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(Ui.px(460), -2);
        al.topMargin = Ui.px(34);
        col.addView(actions, al);
        detailPrimary = action(actions, primaryLabel(t), true, v -> primary(t));
        detailLike = action(actions, likeLabel(t), false, v -> like(t));
        action(actions, L.t("Geri", "Back"), false, v -> closeDetail());
        detailStatus = Ui.text(this, Ui.sans500, 22, DIM);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, -2);
        sl.topMargin = Ui.px(18);
        col.addView(detailStatus, sl);
        root.addView(detail, new FrameLayout.LayoutParams(-1, -1));
        detailPrimary.requestFocus();
    }

    private TextView action(LinearLayout parent, String text, boolean primary, View.OnClickListener click) {
        TextView v = Ui.text(this, Ui.sans700, 25, PAPER);
        v.setText(text);
        v.setGravity(Gravity.CENTER_VERTICAL);
        v.setPadding(Ui.px(28), 0, Ui.px(28), 0);
        v.setFocusable(true);
        Runnable paint = () -> {
            boolean f = v.isFocused();
            v.setBackground(Ui.rounded(32, f ? PEACH : primary ? 0x33ffc19e : 0x14ffffff, 0));
            v.setTextColor(f ? 0xff1a100a : PAPER);
            v.setShadowLayer(0, 0, 0, 0);
        };
        paint.run();
        v.setOnFocusChangeListener((x, f) -> paint.run());
        v.setOnClickListener(click);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Ui.px(66));
        lp.bottomMargin = Ui.px(12);
        parent.addView(v, lp);
        return v;
    }

    private int versionCode() {
        try {
            android.content.pm.PackageInfo i = getPackageManager().getPackageInfo(getPackageName(), 0);
            return android.os.Build.VERSION.SDK_INT >= 28 ? (int) i.getLongVersionCode() : i.versionCode;
        }
        catch (Exception e) { return 0; }
    }

    private String primaryLabel(Item t) {
        if (t.id.equals(prefs.getString("theme_id", ""))) return L.t("Kullanılıyor  ·  ana ekrana dön", "In use  ·  back to the home screen");
        if (t.minVersion > versionCode()) return L.t("Sedir’in yeni sürümü gerekli", "Needs a newer Sedir");
        if (!t.pack() || installed(t)) return L.t("▶  Uygula", "▶  Apply");
        return L.t("↓  İndir ve kur  ·  ", "↓  Download and install  ·  ") + sizeLabel(t.size);
    }

    /** 492 → "1 KB", 1.3 MB → "1,3 MB" (Turkish) or "1.3 MB"; never "0.0 MB". */
    static String sizeLabel(long bytes, boolean tr) {
        if (bytes < 1024 * 1024) return Math.max(1, Math.round(bytes / 1024f)) + " KB";
        return String.format(tr ? new Locale("tr") : Locale.ROOT, "%.1f MB", bytes / 1048576f);
    }

    private static String sizeLabel(long bytes) { return sizeLabel(bytes, L.tr()); }

    private String likeLabel(Item t) {
        int n = counts.getOrDefault(t.id, 0);
        return (mine.contains(t.id) ? L.t("♥  Beğendin", "♥  Liked") : L.t("♡  Beğen", "♡  Like")) + "  ·  " + n;
    }

    private void closeDetail() {
        if (detail == null || busy) return;
        root.removeView(detail);
        detail = null;
        String id = shown == null ? null : shown.id;
        shown = null;
        render(false);
        if (id != null) for (int r = 0; r < grid.getChildCount(); r++) {
            View row = grid.getChildAt(r);
            View c = row instanceof ViewGroup ? ((ViewGroup) row).findViewWithTag(id) : null;
            if (c != null) { c.requestFocus(); break; }
        }
    }

    private void primary(Item t) {
        if (busy) return;
        if (t.id.equals(prefs.getString("theme_id", ""))) { finish(); return; }
        if (t.minVersion > versionCode()) { detailStatus.setText(L.t("Bu tema için Sedir’i güncelle.", "Update Sedir for this theme.")); return; }
        if (!t.pack() || installed(t)) { apply(t.id); return; }
        busy = true;
        detailStatus.setTextColor(DIM);
        detailStatus.setText(L.t("İndiriliyor…", "Downloading…"));
        io.execute(() -> {
            File tmp = new File(getCacheDir(), "galeri-indir.sedirtema");
            try {
                download(base + t.file, tmp, t.size, t.sha, p -> ui.post(() -> detailStatus.setText(L.t("İndiriliyor… %", "Downloading… ") + p + (L.tr() ? "" : "%"))));
                ui.post(() -> detailStatus.setText(L.t("Doğrulandı, kuruluyor…", "Verified, installing…")));
                ThemePack p;
                try (InputStream in = new FileInputStream(tmp)) { p = ThemePacks.importZip(this, in); }
                if (!p.id.equals(t.id)) throw new IOException("the file holds another theme");
                ui.post(() -> { busy = false; apply(p.id); });
            } catch (Exception e) {
                android.util.Log.w("SedirGallery", "install " + t.id, e);
                ui.post(() -> {
                    busy = false;
                    detailStatus.setTextColor(0xffffb0a8);
                    detailStatus.setText(L.t("Kurulamadı: ", "Couldn't install: ") + e.getMessage());
                });
            } finally { tmp.delete(); }
        });
    }

    private void apply(String id) {
        ThemeDropActivity.pendingThemeId = id;   // the home screen switches to it when it comes back
        setResult(RESULT_OK);
        finish();
    }

    private void like(Item t) {
        boolean on = !mine.contains(t.id);
        if (on) mine.add(t.id); else mine.remove(t.id);
        counts.put(t.id, Math.max(0, counts.getOrDefault(t.id, 0) + (on ? 1 : -1)));
        detailLike.setText(likeLabel(t));
        io.execute(() -> {
            try {
                String body = "tema=" + enc(t.id) + "&oylayan=" + enc(voter) + "&islem=" + (on ? "ver" : "geri");
                JSONObject r = new JSONObject(post(base + "api/oy.php", "application/x-www-form-urlencoded", body.getBytes(StandardCharsets.UTF_8)));
                if (!r.optBoolean("ok")) throw new IOException(r.optString(L.tr() ? "hata" : "error"));
                ui.post(() -> { counts.put(t.id, r.optInt("sayi")); if (shown == t) detailLike.setText(likeLabel(t)); });
            } catch (Exception e) {
                ui.post(() -> {
                    if (on) mine.remove(t.id); else mine.add(t.id);
                    counts.put(t.id, Math.max(0, counts.getOrDefault(t.id, 0) + (on ? -1 : 1)));
                    if (shown == t) { detailLike.setText(likeLabel(t)); detailStatus.setText(L.t("Oy gönderilemedi.", "The like couldn't be sent.")); }
                });
            }
        });
    }

    // ------------------------------------------------------------------ send my theme

    private void sendMine() {
        List<ThemePack> own = new ArrayList<>();
        Set<String> listed = new HashSet<>();
        for (Item t : items) listed.add(t.id);
        for (ThemePack p : ThemePacks.all(this)) if (!p.builtIn && !listed.contains(p.id) && p.root != null) own.add(p);
        if (own.isEmpty()) {
            Access.dialog(new AlertDialog.Builder(this).setTitle(L.t("Gönderilecek tema yok", "No theme to send"))
                    .setMessage(L.t("Önce Ayarlar › Sedir Stüdyo ile kendi temanı tasarla ya da telefondan bir tema yükle.",
                            "First design your own theme in Settings › Sedir Studio, or import one from a phone."))
                    .setPositiveButton(L.t("Tamam", "OK"), null).show());
            return;
        }
        String[] names = new String[own.size()];
        for (int i = 0; i < names.length; i++) names[i] = own.get(i).name();
        Access.dialog(new AlertDialog.Builder(this).setTitle(L.t("Galeriye hangi tema gitsin?", "Which theme goes to the gallery?"))
                .setItems(names, (d, i) -> confirmSend(own.get(i))).show());
    }

    private void confirmSend(ThemePack p) {
        Access.dialog(new AlertDialog.Builder(this).setTitle(p.name())
                .setMessage(L.t("Temanın dosyaları (theme.json, fotoğraflar, videolar) incelenmek üzere sedir.brand35.com’a gönderilir. "
                                + "Güvenlik denetiminden geçerse galeride herkese açık yayınlanır.\n\nBu temayı ben yaptım ya da içindeki her dosyayı paylaşma hakkım var.",
                        "The theme's files (theme.json, photos, videos) are sent to sedir.brand35.com for review. "
                                + "If it passes the security check, it is published in the gallery for everyone.\n\nI made this theme or may share every file in it."))
                .setPositiveButton(L.t("Onaylıyorum, gönder", "I agree, send it"), (d, i) -> upload(p))
                .setNegativeButton(L.t("Vazgeç", "Cancel"), null).show());
    }

    private void upload(ThemePack p) {
        count.setText(L.t("Gönderiliyor: ", "Sending: ") + p.name() + "…");
        io.execute(() -> {
            String msg;
            try {
                byte[] zip = zipFolder(new File(p.root));
                if (zip.length > ThemePacks.MAX_TOTAL) throw new IOException(L.t("tema 30 MB’tan büyük", "the theme is bigger than 30 MB"));
                String boundary = "sedir" + UUID.randomUUID().toString().replace("-", "");
                ByteArrayOutputStream body = new ByteArrayOutputStream();
                field(body, boundary, "ad", p.name());
                field(body, boundary, "onay", "1");
                field(body, boundary, "kaynak", "tv");
                body.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"tema\"; filename=\"" + p.id + ".sedirtema\"\r\n"
                        + "Content-Type: application/zip\r\n\r\n").getBytes(StandardCharsets.UTF_8));
                body.write(zip);
                body.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
                JSONObject r = new JSONObject(post(base + "api/gonder.php", "multipart/form-data; boundary=" + boundary, body.toByteArray()));
                msg = r.optBoolean("ok")
                        ? L.t("Teşekkürler! İnceleme kodun: ", "Thank you! Your review code: ") + r.optString("kod")
                          + L.t(". Denetimden geçince galeride görünecek.", ". It appears in the gallery once it passes the check.")
                        : r.optString(L.tr() ? "hata" : "error", "?");
            } catch (Exception e) {
                msg = L.t("Gönderilemedi: ", "Couldn't send: ") + e.getMessage();
            }
            final String m = msg;
            ui.post(() -> {
                count.setText(countText());
                Access.dialog(new AlertDialog.Builder(this).setTitle(L.t("Tema Galerisi", "Theme Gallery")).setMessage(m).setPositiveButton(L.t("Tamam", "OK"), null).show());
            });
        });
    }

    private static void field(ByteArrayOutputStream b, String boundary, String name, String value) throws IOException {
        b.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + name + "\"\r\n\r\n" + value + "\r\n").getBytes(StandardCharsets.UTF_8));
    }

    /** A theme folder as a .sedirtema; hidden files and the folder's own temp files stay out. */
    static byte[] zipFolder(File dir) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(out)) {
            addTree(z, dir, "");
        }
        return out.toByteArray();
    }

    private static void addTree(ZipOutputStream z, File dir, String prefix) throws IOException {
        File[] files = dir.listFiles();
        if (files == null) return;
        java.util.Arrays.sort(files);
        for (File f : files) {
            if (f.getName().startsWith(".") || f.getName().endsWith(".tmp")) continue;
            if (f.isDirectory()) { addTree(z, f, prefix + f.getName() + "/"); continue; }
            z.putNextEntry(new ZipEntry(prefix + f.getName()));
            try (InputStream in = new FileInputStream(f)) { copy(in, z, Long.MAX_VALUE); }
            z.closeEntry();
        }
    }

    // ------------------------------------------------------------------ network

    private interface Progress { void at(int percent); }

    /** Downloads to {@code to}; the size must be what the index says and the SHA-256 must match, or nothing is kept. */
    static void download(String url, File to, long size, String sha, Progress progress) throws Exception {
        if (size <= 0 || size > ThemePacks.MAX_TOTAL) throw new IOException("bad size");
        HttpURLConnection c = open(url);
        try {
            if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode());
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            long got = 0;
            int last = -1;
            try (InputStream in = c.getInputStream(); OutputStream o = new FileOutputStream(to)) {
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) > 0) {
                    got += n;
                    if (got > size) throw new IOException(L.t("dosya beklenenden büyük", "the file is bigger than expected"));
                    md.update(buf, 0, n);
                    o.write(buf, 0, n);
                    int p = (int) (got * 100 / size);
                    if (progress != null && p != last) progress.at(last = p);
                }
            }
            if (got != size) throw new IOException(L.t("dosya eksik indi", "the download is incomplete"));
            if (!hex(md.digest()).equals(sha)) throw new IOException(L.t("parmak izi tutmuyor", "the fingerprint doesn't match"));
        } catch (Exception e) {
            to.delete();
            throw e;
        } finally { c.disconnect(); }
    }

    static String hex(byte[] b) {
        StringBuilder s = new StringBuilder();
        for (byte x : b) s.append(String.format(Locale.ROOT, "%02x", x));
        return s.toString();
    }

    private static HttpURLConnection open(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(15000);
        c.setInstanceFollowRedirects(false);   // stay on the gallery's own host
        c.setRequestProperty("User-Agent", "SedirLauncher");
        return c;
    }

    private static String get(String url, int max) throws IOException { return new String(getBytes(url, max), StandardCharsets.UTF_8); }

    private static byte[] getBytes(String url, int max) throws IOException {
        HttpURLConnection c = open(url);
        try {
            if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode());
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            try (InputStream in = c.getInputStream()) { copy(in, b, max); }
            return b.toByteArray();
        } finally { c.disconnect(); }
    }

    private static String post(String url, String type, byte[] body) throws IOException {
        HttpURLConnection c = open(url);
        try {
            c.setDoOutput(true);
            c.setRequestMethod("POST");
            c.setRequestProperty("Content-Type", type);
            c.setFixedLengthStreamingMode(body.length);
            c.setReadTimeout(60000);
            try (OutputStream o = c.getOutputStream()) { o.write(body); }
            InputStream in = c.getResponseCode() < 400 ? c.getInputStream() : c.getErrorStream();
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            if (in != null) try (InputStream i = in) { copy(i, b, 100_000); }
            return b.toString("UTF-8");
        } finally { c.disconnect(); }
    }

    private static void copy(InputStream in, OutputStream out, long max) throws IOException {
        byte[] buf = new byte[65536];
        long total = 0;
        int n;
        while ((n = in.read(buf)) > 0) {
            total += n;
            if (total > max) throw new IOException("response too large");
            out.write(buf, 0, n);
        }
    }

    private static String enc(String s) {
        try { return java.net.URLEncoder.encode(s, "UTF-8"); } catch (Exception e) { return s; }
    }

    private static int parse(String hex) {
        try { return android.graphics.Color.parseColor(hex); } catch (Exception e) { return 0xff888888; }
    }

    // ------------------------------------------------------------------ keys

    /** True when the key would leave a row sideways, or go below the last row of the grid. */
    private boolean atEdge(View f, int key) {
        if (f == null || !(f.getParent() instanceof ViewGroup)) return false;
        ViewGroup row = (ViewGroup) f.getParent();
        int at = row.indexOfChild(f), last = -1, first = -1;
        for (int i = 0; i < row.getChildCount(); i++) if (row.getChildAt(i).isFocusable()) { if (first < 0) first = i; last = i; }
        if (key == KeyEvent.KEYCODE_DPAD_RIGHT) return at == last;
        if (key == KeyEvent.KEYCODE_DPAD_LEFT) return at == first;
        if (key == KeyEvent.KEYCODE_DPAD_DOWN && row.getParent() == grid) {
            int r = grid.indexOfChild(row);
            if (r == grid.getChildCount() - 1) return true;
            ViewGroup next = (ViewGroup) grid.getChildAt(r + 1);   // a short last row: go to its last card
            if (next.getChildCount() <= at) { next.getChildAt(next.getChildCount() - 1).requestFocus(); return true; }
        }
        return false;
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (Access.key(this, e)) return true;
        if (e.getKeyCode() == KeyEvent.KEYCODE_BACK && detail != null) {
            if (e.getAction() == KeyEvent.ACTION_UP) closeDetail();
            return true;
        }
        if (e.getAction() == KeyEvent.ACTION_DOWN && detail == null && atEdge(getCurrentFocus(), e.getKeyCode())) return true;   // no jumping or wrapping at an edge
        return super.dispatchKeyEvent(e);
    }
}
