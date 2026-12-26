package app.sedir.home;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Sedir Studio on the TV itself: a side panel over the live home screen, driven by the remote.
 * Up/Down pick a row, Left/Right change it (holding speeds up), OK on a position row starts moving the element
 * with the arrows. Every change redraws the real home screen; nothing is written until Save.
 */
final class StudioEditor extends FrameLayout {

    interface Host {
        /** Redraw the home screen with this theme.json; {@code background} when the wallpaper must be redrawn too. */
        void preview(JSONObject theme, boolean background);
        /** The drawn width of the clock or date text, in design pixels (0 when unknown). */
        float textWidth(String layer);
        void save(JSONObject theme);
        void cancel();
        void openPhoneStudio();
        /** Where the YouTube mini screen is now, top-left in design pixels, or null when it is not shown. */
        int[] tubeAt();
    }

    static final String[] LAYERS = {"clock", "date", "apps", "youtube", "widget", "dock", "bg"};
    private static final int[] SWATCHES = {0xffffffff, 0xfffff5e3, 0xfff5c995, 0xffff6a13, 0xffff4d6d, 0xffc084fc, 0xff7dd3fc, 0xff5eead4, 0xffa3e635, 0xff111111};
    private static final int W = 1920, H = 1080;

    private final Host host;
    private final JSONObject theme;
    private final JSONArray fonts;
    private final LinearLayout list;
    private final ScrollView scroll;
    private final LinearLayout panel;
    private final TextView hint, pill;
    private final List<Row> rows = new ArrayList<>();
    private int layer, index;
    private boolean moving, dirty, leaving, justSaved;

    private abstract static class Row {
        final String label;
        TextView name, value;
        View box;
        Row(String label) { this.label = label; }
        abstract String show();
        /** dir is -1 or +1; fast grows while the key is held. Returns true if the background changed. */
        abstract boolean change(int dir, int fast);
        /** OK on the row; true when it changed the design. */
        boolean ok() { return false; }
        /** False at the end of the range, so the arrow on that side fades and the value stops instead of wrapping. */
        boolean can(int dir) { return true; }
        boolean enabled() { return true; }
        Typeface face() { return null; }
    }

    StudioEditor(Context c, Host host, JSONObject theme, JSONArray fonts) {
        super(c);
        this.host = host;
        this.theme = theme;
        this.fonts = sorted(fonts);
        setFocusable(true);
        setFocusableInTouchMode(true);
        setClipChildren(false);
        panel = new LinearLayout(c);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(Ui.rounded(28, 0xff121214, 0x332a2a2c));
        setTranslationZ(Ui.px(200));   // above focused tiles, which lift themselves with elevation
        panel.setPadding(Ui.px(30), Ui.px(26), Ui.px(30), Ui.px(22));
        TextView title = Ui.text(c, Ui.sans700, 30, 0xffe8e4dc);
        title.setText(L.t("Stüdyo", "Studio") + "  ·  " + name());
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        panel.addView(title);
        hint = Ui.text(c, Ui.sans500, 18, 0xff9a958c);
        hint.setPadding(0, Ui.px(6), 0, Ui.px(14));
        panel.addView(hint);
        scroll = new ScrollView(c);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setFocusable(false);
        list = new LinearLayout(c);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        panel.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        addView(panel, new LayoutParams(Ui.px(600), Ui.px(H - 96), Gravity.END | Gravity.CENTER_VERTICAL));
        pill = Ui.text(c, Ui.sans700, 24, 0xff140a03);
        pill.setBackground(Ui.rounded(999, 0xffff6a13, 0));
        pill.setPadding(Ui.px(26), Ui.px(12), Ui.px(26), Ui.px(12));
        pill.setVisibility(GONE);
        addView(pill, new LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL));
        ((LayoutParams) pill.getLayoutParams()).topMargin = Ui.px(36);
        build();
    }

    boolean dirty() { return dirty; }

    /** Fonts by name, A to Z, so the list is easy to scan. */
    static JSONArray sorted(JSONArray in) {
        List<JSONObject> list = new ArrayList<>();
        for (int i = 0; i < in.length(); i++) list.add(in.optJSONObject(i));
        java.text.Collator by = java.text.Collator.getInstance(new Locale("tr"));
        list.sort((a, b) -> by.compare(a.optString("name"), b.optString("name")));
        JSONArray out = new JSONArray();
        for (JSONObject o : list) out.put(o);
        return out;
    }

    // ------------------------------------------------------------------ font list

    private boolean picking;
    private JSONObject pickObj;
    private String pickKey, pickWeight, pickBefore;
    private int pickBeforeWeight, pickReturn;

    /** OK on a Font row: every font, A to Z, each in its own face. Moving through the list tries it on the screen. */
    private void openFonts(JSONObject o, String key, String weightKey) {
        picking = true;
        pickObj = o;
        pickKey = key;
        pickWeight = weightKey;
        pickBefore = o.optString(key, "outfit");
        pickBeforeWeight = o.optInt(weightKey, 500);
        pickReturn = index;
        rows.clear();
        String sample = LAYERS[layer].equals("clock") ? "21:42" : L.t("Çarşamba", "Wednesday");
        for (int i = 0; i < fonts.length(); i++) {
            JSONObject f = fonts.optJSONObject(i);
            String id = f.optString("id");
            rows.add(new Row(f.optString("name") + (f.optBoolean("tr", true) ? "" : "  · TR −")) {
                String show() { return sample; }
                boolean change(int dir, int fast) { return false; }
                @Override boolean ok() { closeFonts(true); return false; }
                @Override Typeface face() { return Ui.packFace(getContext(), Ui.pack, id, pickBeforeWeight); }
            });
        }
        index = Math.max(0, fontIndex(pickBefore));
        draw();
    }

    private void tryFont() {
        JSONObject f = fonts.optJSONObject(index);
        put(pickObj, pickKey, f.optString("id"));
        JSONArray w = f.optJSONArray("w");
        put(pickObj, pickWeight, w == null ? pickBeforeWeight : Math.max(w.optInt(0), Math.min(w.optInt(1), pickBeforeWeight)));
        changed(false);
    }

    private void closeFonts(boolean keep) {
        if (!keep) {
            put(pickObj, pickKey, pickBefore);
            put(pickObj, pickWeight, pickBeforeWeight);
            host.preview(theme, false);
        }
        picking = false;
        index = pickReturn;
        build();
    }

    /** The host wrote the design: Back now leaves without asking until the next change. */
    void saved() {
        dirty = false;
        leaving = false;
        justSaved = true;
        refresh();
    }

    // ------------------------------------------------------------------ model helpers

    private String name() {
        Object n = theme.opt("name");
        if (n instanceof JSONObject) return ((JSONObject) n).optString(L.tr() ? "tr" : "en");
        return n == null ? "" : String.valueOf(n);
    }

    private JSONObject studio() { return obj(theme, "studio"); }
    private JSONObject part(String key) { return obj(studio(), key); }

    private static JSONObject obj(JSONObject parent, String key) {
        JSONObject o = parent.optJSONObject(key);
        if (o == null) { o = new JSONObject(); put(parent, key, o); }
        return o;
    }

    private static void put(JSONObject o, String key, Object v) {
        try { o.put(key, v); } catch (JSONException e) { throw new IllegalStateException(e); }
    }

    private static String hex(int c) { return String.format(Locale.ROOT, "#%06x", c & 0xffffff); }

    private static int parse(String hex, int def) {
        try { return 0xff000000 | Integer.parseInt(hex.replace("#", ""), 16); } catch (Exception e) { return def; }
    }

    /** Fills every Studio field from the parsed pack, so legacy packs edit with their real values. */
    static JSONObject normalise(ThemePack p, JSONObject raw) throws JSONException { return normalise(p, raw, 0, 0); }

    /** clockGap and dateGap: design px between an older pack's line box and its digits, added so nothing moves. */
    static JSONObject normalise(ThemePack p, JSONObject raw, float clockGap, float dateGap) throws JSONException {
        JSONObject t = new JSONObject(raw.toString());
        ThemePack.Studio s = p.studio;
        JSONObject st = t.optJSONObject("studio");
        if (st == null) { st = new JSONObject(); t.put("studio", st); }
        JSONObject c = new JSONObject().put("x", Math.round(s.clockX)).put("y", Math.round(s.clockY + clockGap)).put("size", s.size)
                .put("align", s.clockAlign).put("spacing", s.clockSpacing).put("shadow", s.shadow);
        JSONObject d = new JSONObject().put("show", s.dateShow).put("x", Math.round(s.dateX)).put("y", Math.round(s.dateY + dateGap))
                .put("size", s.dateSize).put("align", s.dateAlign).put("font", s.dateFont).put("weight", s.dateWeight)
                .put("spacing", s.dateSpacing).put("caps", s.dateCaps);
        JSONObject old = st.optJSONObject("date");
        if (old != null && old.has("ink")) d.put("ink", old.optString("ink"));
        JSONObject k = new JSONObject().put("edge", s.edge).put("align", s.dockAlong).put("margin", s.dockMargin).put("shift", s.dockShift)
                .put("gap", s.dockGap).put("scale", s.dockScale).put("labels", s.dockLabels).put("shape", s.shape);
        JSONObject a = new JSONObject().put("show", s.appsShow).put("x", Math.round(s.appsX)).put("y", Math.round(s.appsY)).put("align", s.appsAlign);
        JSONObject y = new JSONObject().put("show", s.tubeShow);
        if (s.tubeX >= 0) y.put("x", Math.round(s.tubeX)).put("y", Math.round(s.tubeY));
        st.put("youtube", y);
        st.put("widget", new JSONObject().put("show", s.widgetShow).put("x", Math.round(s.widgetX)).put("y", Math.round(s.widgetY))
                .put("w", s.widgetW).put("h", s.widgetH));
        st.put("clock", c).put("date", d).put("dock", k).put("apps", a).put("ink", hex(s.ink)).put("edge", s.edge).put("shape", s.shape);
        JSONObject f = t.optJSONObject("fonts");
        if (f == null) { f = new JSONObject(); t.put("fonts", f); }
        f.put("clock", p.clockFont).put("clockWeight", p.clockWeight);
        JSONObject bg = t.optJSONObject("background");
        if (bg == null) { bg = new JSONObject().put("type", "color").put("color", "#364e5a").put("color2", "#211b2d"); t.put("background", bg); }
        if (!bg.has("dim")) bg.put("dim", p.bg.dim);
        return t;
    }

    /** A fresh Studio theme for a household that has not designed one yet. */
    static JSONObject blank(String id, String name) throws JSONException {
        return new JSONObject().put("format", 1).put("id", id).put("name", name).put("skeleton", "vitrin")
                .put("studio", new JSONObject().put("x", 50).put("y", 38).put("size", 142).put("ink", "#fff5e3").put("edge", "bottom").put("shape", "circle"))
                .put("fonts", new JSONObject().put("clock", "outfit").put("clockWeight", 500))
                .put("background", new JSONObject().put("type", "color").put("color", "#364e5a").put("color2", "#211b2d").put("dim", 0.28))
                .put("slots", new JSONObject().put("bar", new JSONObject().put("keys", new JSONArray().put("dim").put("sleep").put("alarm").put("today").put("clean").put("wall").put("settings")))
                        .put("music", new JSONObject().put("show", false)).put("apps", new JSONObject().put("size", "s")));
    }

    // ------------------------------------------------------------------ rows

    private Row num(String label, JSONObject o, String key, int min, int max, int step, String unit) {
        return new Row(label) {
            String show() { return o.optInt(key) + (unit.isEmpty() ? "" : " " + unit); }
            boolean change(int dir, int fast) { put(o, key, Math.max(min, Math.min(max, o.optInt(key) + dir * step * fast))); return false; }
            @Override boolean can(int dir) { return dir < 0 ? o.optInt(key) > min : o.optInt(key) < max; }
        };
    }

    private Row choice(String label, JSONObject o, String key, String[] values, String[] names, Runnable after) {
        return new Row(label) {
            String show() { int i = indexOf(values, o.optString(key)); return i < 0 ? o.optString(key) : names[i]; }
            boolean change(int dir, int fast) {
                int i = indexOf(values, o.optString(key));
                put(o, key, values[Math.max(0, Math.min(values.length - 1, (i < 0 ? 0 : i) + dir))]);
                if (after != null) after.run();
                return false;
            }
            @Override boolean can(int dir) { int i = Math.max(0, indexOf(values, o.optString(key))); return dir < 0 ? i > 0 : i < values.length - 1; }
        };
    }

    private Row bool(String label, JSONObject o, String key, boolean def) {
        return new Row(label) {
            String show() { return o.optBoolean(key, def) ? L.t("Açık", "On") : L.t("Kapalı", "Off"); }
            boolean change(int dir, int fast) { put(o, key, !o.optBoolean(key, def)); return false; }
            @Override boolean ok() { change(1, 1); return true; }
        };
    }

    private Row colour(String label, JSONObject o, String key, boolean follow, boolean background) {
        return new Row(label) {
            String show() { String v = o.optString(key, ""); return v.isEmpty() ? L.t("Saatle aynı", "Same as clock") : v.toUpperCase(Locale.ROOT); }
            boolean change(int dir, int fast) {
                String v = o.optString(key, "");
                int n = count(), at = at();
                int next = at < 0 ? (dir > 0 ? 0 : n - 1) : Math.max(0, Math.min(n - 1, at + dir));
                if (next == SWATCHES.length) o.remove(key); else put(o, key, hex(SWATCHES[next]));
                return background;
            }
            int count() { return SWATCHES.length + (follow ? 1 : 0); }
            /** The swatch shown now, or -1 for a colour picked on the phone. "Same as clock" comes last. */
            int at() {
                String v = o.optString(key, "");
                if (v.isEmpty()) return follow ? SWATCHES.length : -1;
                for (int i = 0; i < SWATCHES.length; i++) if (hex(SWATCHES[i]).equalsIgnoreCase(v)) return i;
                return -1;
            }
            @Override boolean can(int dir) { int a = at(); return a < 0 || (dir < 0 ? a > 0 : a < count() - 1); }
        };
    }

    private Row font(String label, JSONObject o, String key, String weightKey) {
        return new Row(label) {
            String show() { return fontName(o.optString(key, "outfit")); }
            @Override boolean ok() { openFonts(o, key, weightKey); return false; }
            @Override boolean can(int dir) { int i = fontIndex(o.optString(key, "outfit")); return dir < 0 ? i > 0 : i < fonts.length() - 1; }
            boolean change(int dir, int fast) {
                int i = fontIndex(o.optString(key, "outfit"));
                JSONObject f = fonts.optJSONObject(Math.max(0, Math.min(fonts.length() - 1, i + dir)));
                put(o, key, f.optString("id"));
                JSONArray w = f.optJSONArray("w");
                if (w != null) put(o, weightKey, Math.max(w.optInt(0), Math.min(w.optInt(1), o.optInt(weightKey, 500))));
                return false;
            }
            @Override Typeface face() { return Ui.packFace(getContext(), Ui.pack, o.optString(key, "outfit"), o.optInt(weightKey, 500)); }
        };
    }

    private Row weight(String label, JSONObject o, String fontKey, String key) {
        return new Row(label) {
            JSONArray range() { int i = fontIndex(o.optString(fontKey, "outfit")); return i < 0 ? null : fonts.optJSONObject(i).optJSONArray("w"); }
            String show() { return range() == null ? L.t("Tek kalınlık", "Single weight") : String.valueOf(o.optInt(key, 500)); }
            boolean change(int dir, int fast) {
                JSONArray w = range();
                if (w != null) put(o, key, Math.max(w.optInt(0), Math.min(w.optInt(1), o.optInt(key, 500) + dir * 10 * fast)));
                return false;
            }
            @Override boolean can(int dir) { JSONArray w = range(); return w != null && (dir < 0 ? o.optInt(key, 500) > w.optInt(0) : o.optInt(key, 500) < w.optInt(1)); }
            @Override boolean enabled() { return range() != null; }
        };
    }

    /** Alignment changes keep the text where it is on screen: only the anchor moves. */
    private Row align(String label, JSONObject o, String layerName, float width) {
        String[] v = {"left", "center", "right"};
        return new Row(label) {
            String show() { return new String[]{L.t("Sola", "Left"), L.t("Ortaya", "Centre"), L.t("Sağa", "Right")}[Math.max(0, indexOf(v, o.optString("align", "center")))]; }
            boolean change(int dir, int fast) {
                float w = width >= 0 ? width : host.textWidth(layerName);
                String a = o.optString("align", "center");
                float x = o.optInt("x"), left = a.equals("left") ? x : a.equals("right") ? x - w : x - w / 2;
                String next = v[Math.max(0, Math.min(2, indexOf(v, a) + dir))];
                float nx = next.equals("left") ? left : next.equals("right") ? left + w : left + w / 2;
                put(o, "align", next);
                put(o, "x", Math.round(Math.max(0, Math.min(W, nx))));
                return false;
            }
            @Override boolean can(int dir) { int i = Math.max(0, indexOf(v, o.optString("align", "center"))); return dir < 0 ? i > 0 : i < 2; }
        };
    }

    private Row mover(String label, String layerName) {
        return new Row(label) {
            String show() {
                if (layerName.equals("dock")) { JSONObject k = part("dock"); return k.optInt("margin") + " / " + k.optInt("shift") + " px"; }
                JSONObject o = part(layerName);
                return "X " + o.optInt("x") + " · Y " + o.optInt("y");
            }
            boolean change(int dir, int fast) { return false; }
            @Override boolean ok() { startMove(); return false; }
            @Override boolean can(int dir) { return false; }
        };
    }

    private Row action(String label, Runnable run) {
        return new Row(label) {
            String show() { return "›"; }
            boolean change(int dir, int fast) { return false; }
            @Override boolean can(int dir) { return false; }
            @Override boolean ok() { run.run(); return false; }
        };
    }

    private static int indexOf(String[] a, String v) { for (int i = 0; i < a.length; i++) if (a[i].equals(v)) return i; return -1; }

    private int fontIndex(String id) {
        for (int i = 0; i < fonts.length(); i++) if (id.equals(fonts.optJSONObject(i).optString("id"))) return i;
        return -1;
    }

    private String fontName(String id) { int i = fontIndex(id); return i < 0 ? id : fonts.optJSONObject(i).optString("name"); }

    private void build() {
        rows.clear();
        String[] layerNames = {L.t("Saat", "Clock"), L.t("Tarih", "Date"), L.t("Uygulamalar", "Apps"), L.t("YouTube penceresi", "YouTube window"), L.t("Widget", "Widget"), L.t("Menü", "Dock"), L.t("Arka plan", "Background")};
        rows.add(new Row(L.t("Düzenlenen", "Editing")) {
            String show() { return layerNames[layer]; }
            boolean change(int dir, int fast) { layer = Math.max(0, Math.min(LAYERS.length - 1, layer + dir)); rebuildRows(); return false; }
            @Override boolean can(int dir) { return dir < 0 ? layer > 0 : layer < LAYERS.length - 1; }
        });
        JSONObject f = obj(theme, "fonts");
        String pos = L.t("Konum  ·  OK ile taşı", "Position  ·  OK to move");
        switch (LAYERS[layer]) {
            case "clock": {
                JSONObject c = part("clock"), s = studio();
                rows.add(font(L.t("Font", "Font"), f, "clock", "clockWeight"));
                rows.add(num(L.t("Yazı boyutu", "Font size"), c, "size", 24, 640, 2, "px"));
                rows.add(weight(L.t("Kalınlık", "Weight"), f, "clock", "clockWeight"));
                rows.add(colour(L.t("Renk", "Colour"), s, "ink", false, false));
                rows.add(num(L.t("Harf aralığı", "Letter spacing"), c, "spacing", -20, 80, 1, "%"));
                rows.add(num(L.t("Gölge", "Shadow"), c, "shadow", 0, 100, 5, "%"));
                rows.add(align(L.t("Hizalama", "Alignment"), c, "clock", -1));
                rows.add(mover(pos, "clock"));
                rows.add(num("X", c, "x", 0, W, 2, "px"));
                rows.add(num("Y", c, "y", 0, H, 2, "px"));
                break;
            }
            case "date": {
                JSONObject d = part("date");
                rows.add(bool(L.t("Göster", "Show"), d, "show", true));
                rows.add(font(L.t("Font", "Font"), d, "font", "weight"));
                rows.add(num(L.t("Yazı boyutu", "Font size"), d, "size", 12, 200, 1, "px"));
                rows.add(weight(L.t("Kalınlık", "Weight"), d, "font", "weight"));
                rows.add(colour(L.t("Renk", "Colour"), d, "ink", true, false));
                rows.add(bool(L.t("Büyük harf", "All caps"), d, "caps", false));
                rows.add(num(L.t("Harf aralığı", "Letter spacing"), d, "spacing", -10, 80, 1, "%"));
                rows.add(align(L.t("Hizalama", "Alignment"), d, "date", -1));
                rows.add(mover(pos, "date"));
                rows.add(num("X", d, "x", 0, W, 2, "px"));
                rows.add(num("Y", d, "y", 0, H, 2, "px"));
                break;
            }
            case "apps": {
                JSONObject a = part("apps");
                rows.add(bool(L.t("Göster", "Show"), a, "show", true));
                rows.add(align(L.t("Hizalama", "Alignment"), a, "apps", -1));
                rows.add(mover(pos, "apps"));
                rows.add(num("X", a, "x", 0, W, 2, "px"));
                rows.add(num("Y", a, "y", 0, H, 2, "px"));
                break;
            }
            case "youtube": {
                JSONObject y = part("youtube");
                if (!y.has("x") || !y.has("y")) {   // start from where it is now (the emptiest corner)
                    int[] at = host.tubeAt();
                    put(y, "x", at == null ? 56 : at[0]);
                    put(y, "y", at == null ? 52 : at[1]);
                }
                rows.add(bool(L.t("Göster", "Show"), y, "show", true));
                rows.add(mover(pos, "youtube"));
                rows.add(num("X", y, "x", 0, W - HomeTube.W, 2, "px"));
                rows.add(num("Y", y, "y", 0, H - HomeTube.H, 2, "px"));
                break;
            }
            case "widget": {
                JSONObject w = part("widget");
                if (!w.optBoolean("show", false)) {   // not placed yet: start clear of the YouTube window
                    int[] spot = widgetSpot(host.tubeAt(), w.optInt("w", 520), w.optInt("h", 240), w.optInt("x", 1340), w.optInt("y", 140));
                    put(w, "x", spot[0]);
                    put(w, "y", spot[1]);
                }
                rows.add(bool(L.t("Göster (Widget'lar panelindeki ilk widget)", "Show (the first widget on the Widgets panel)"), w, "show", false));
                rows.add(mover(pos, "widget"));
                rows.add(num("X", w, "x", 0, W - ThemePack.Studio.WIDGET_MIN_W, 2, "px"));
                rows.add(num("Y", w, "y", 0, H - ThemePack.Studio.WIDGET_MIN_H, 2, "px"));
                rows.add(num(L.t("Genişlik", "Width"), w, "w", ThemePack.Studio.WIDGET_MIN_W, W, 10, "px"));
                rows.add(num(L.t("Yükseklik", "Height"), w, "h", ThemePack.Studio.WIDGET_MIN_H, H, 10, "px"));
                break;
            }
            case "dock": {
                JSONObject k = part("dock");
                Runnable sync = () -> { put(studio(), "edge", k.optString("edge")); put(studio(), "shape", k.optString("shape")); };
                rows.add(choice(L.t("Kenar", "Edge"), k, "edge", new String[]{"bottom", "top", "left", "right"},
                        new String[]{L.t("Alt", "Bottom"), L.t("Üst", "Top"), L.t("Sol", "Left"), L.t("Sağ", "Right")}, sync));
                rows.add(choice(L.t("Kenar boyunca", "Along the edge"), k, "align", new String[]{"start", "center", "end"},
                        new String[]{L.t("Başta", "Start"), L.t("Ortada", "Centre"), L.t("Sonda", "End")}, null));
                rows.add(num(L.t("Kenara uzaklık", "Distance from edge"), k, "margin", 0, 900, 2, "px"));
                rows.add(num(L.t("Kaydırma", "Shift"), k, "shift", -1920, 1920, 4, "px"));
                rows.add(mover(L.t("Taşı  ·  OK", "Move  ·  OK"), "dock"));
                rows.add(num(L.t("Simge boyutu", "Icon size"), k, "scale", 40, 300, 5, "%"));
                rows.add(num(L.t("Simge aralığı", "Spacing"), k, "gap", 40, 400, 2, "px"));
                rows.add(bool(L.t("Etiketler", "Labels"), k, "labels", true));
                rows.add(choice(L.t("Simge stili", "Icon style"), k, "shape", new String[]{"circle", "square", "plain"},
                        new String[]{L.t("Daire", "Circle"), L.t("Kare", "Square"), L.t("Sade", "Plain")}, sync));
                break;
            }
            default: {
                JSONObject bg = obj(theme, "background");
                rows.add(new Row(L.t("Karartma", "Dimming")) {
                    String show() { return Math.round(bg.optDouble("dim", 0) * 100) + " %"; }
                    boolean change(int dir, int fast) {
                        long v = Math.max(0, Math.min(85, Math.round(bg.optDouble("dim", 0) * 100) + dir * fast));
                        put(bg, "dim", v / 100.0);
                        return true;
                    }
                    @Override boolean can(int dir) { long v = Math.round(bg.optDouble("dim", 0) * 100); return dir < 0 ? v > 0 : v < 85; }
                });
                if (!"photos".equals(bg.optString("type"))) {
                    rows.add(colour(L.t("Renk 1", "Colour 1"), bg, "color", false, true));
                    rows.add(colour(L.t("Renk 2", "Colour 2"), bg, "color2", false, true));
                }
                rows.add(action(L.t("Fotoğrafı telefondan seç", "Pick a photo on the phone"), host::openPhoneStudio));
            }
        }
        rows.add(action(L.t("Kaydet", "Save"), () -> host.save(theme)));
        rows.add(action(L.t("Çık", "Close"), () -> {
            if (dirty && !leaving) { leaving = true; refresh(); }   // unsaved changes: a second OK leaves
            else host.cancel();
        }));
        draw();
    }

    private void rebuildRows() { index = 0; build(); }

    private void draw() {
        list.removeAllViews();
        for (int i = 0; i < rows.size(); i++) {
            Row r = rows.get(i);
            LinearLayout line = new LinearLayout(getContext());
            line.setGravity(Gravity.CENTER_VERTICAL);
            line.setPadding(Ui.px(18), Ui.px(13), Ui.px(18), Ui.px(13));
            r.name = Ui.text(getContext(), Ui.sans600, 22, 0xffe8e4dc);
            r.name.setText(r.label);
            line.addView(r.name, new LinearLayout.LayoutParams(0, -2, 1));
            r.value = Ui.text(getContext(), Ui.sans700, 22, 0xffe8e4dc);
            r.value.setSingleLine(true);
            line.addView(r.value);
            r.box = line;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.bottomMargin = Ui.px(4);
            if (i == rows.size() - 2) lp.topMargin = Ui.px(14);
            list.addView(line, lp);
        }
        refresh();
    }

    private void refresh() {
        index = Math.max(0, Math.min(rows.size() - 1, index));
        for (int i = 0; i < rows.size(); i++) {
            Row r = rows.get(i);
            boolean on = i == index, live = r.enabled();
            String v = r.show();
            if (on && live && !picking && (r.can(-1) || r.can(1))) {
                android.text.SpannableString t = new android.text.SpannableString("‹  " + v + "  ›");
                if (!r.can(-1)) t.setSpan(new android.text.style.ForegroundColorSpan(0x33111111), 0, 1, 0);
                if (!r.can(1)) t.setSpan(new android.text.style.ForegroundColorSpan(0x33111111), t.length() - 1, t.length(), 0);
                r.value.setText(t);
            } else r.value.setText(v);
            Typeface tf = Math.abs(i - index) <= 9 ? r.face() : null;   // faces load as the list scrolls
            r.value.setTypeface(tf != null ? tf : Ui.sans700);
            r.box.setBackground(on ? Ui.rounded(16, 0xffe8e4dc, 0) : null);
            int ink = on ? 0xff111111 : live ? 0xffe8e4dc : 0xff6a665f;
            r.name.setTextColor(on ? 0xff111111 : live ? 0xff9a958c : 0xff6a665f);
            r.value.setTextColor(ink);
            r.name.setShadowLayer(0, 0, 0, 0);
            r.value.setShadowLayer(0, 0, 0, 0);
        }
        View sel = rows.get(index).box;
        sel.post(() -> {
            int top = sel.getTop(), bottom = sel.getBottom(), h = scroll.getHeight(), y = scroll.getScrollY();
            if (top < y + Ui.px(40)) scroll.smoothScrollTo(0, Math.max(0, top - Ui.px(40)));
            else if (bottom > y + h - Ui.px(40)) scroll.smoothScrollTo(0, bottom - h + Ui.px(40));
        });
        if (picking) {
            hint.setText(L.t("Font seç · ▲▼ ekranda dene · ◀▶ sayfa · OK seç · Geri vazgeç", "Choose a font · ▲▼ try it · ◀▶ page · OK choose · Back cancel"));
            hint.setTextColor(0xff9a958c);
            placePanel();
            return;
        }
        hint.setText(leaving ? L.t("Kaydedilmedi. Çıkmak için tekrar bas.", "Not saved. Press again to leave.")
                : justSaved ? L.t("✓ Kaydedildi. Düzenlemeye devam edebilir ya da Geri ile çıkabilirsin.", "✓ Saved. Keep editing or press Back to leave.")
                : L.t("▲▼ satır   ◀▶ değiştir (basılı tut: hızlı)   OK seç", "▲▼ row   ◀▶ change (hold: faster)   OK select"));
        hint.setTextColor(leaving ? 0xffff6a13 : justSaved ? 0xff3dbe5e : 0xff9a958c);
        placePanel();
    }

    /** Keep the panel on the side away from the element being edited. */
    private void placePanel() {
        String l = LAYERS[layer];
        float x = 960;
        if (!l.equals("bg")) {
            JSONObject o = part(l);
            if (l.equals("dock")) { String e = o.optString("edge"); x = e.equals("right") ? 1900 : e.equals("left") ? 20 : 960; }
            else x = o.optInt("x", 960);
        }
        LayoutParams lp = (LayoutParams) panel.getLayoutParams();
        int g = (x > 1060 ? Gravity.START : Gravity.END) | Gravity.CENTER_VERTICAL;
        if (lp.gravity != g) {
            lp.gravity = g;
            lp.leftMargin = lp.rightMargin = Ui.px(48);
            panel.setLayoutParams(lp);
        }
    }

    // ------------------------------------------------------------------ the date follows the clock

    /** True when the date sits right under the clock, as it does until the user places it elsewhere. */
    private boolean dateAttached() {
        JSONObject c = part("clock"), d = part("date");
        return d.optInt("x") == c.optInt("x") && d.optString("align", "center").equals(c.optString("align", "center"))
                && Math.abs(d.optInt("y") - (c.optInt("y") + Math.round(c.optInt("size") * 1.16f))) <= 24;
    }

    /** Runs a clock change; an attached date moves with it, so a bigger clock never covers its date. */
    private <T> T withDate(java.util.function.Supplier<T> change) {
        boolean follow = LAYERS[layer].equals("clock") && dateAttached();
        T out = change.get();
        if (follow) {
            JSONObject c = part("clock"), d = part("date");
            put(d, "x", c.optInt("x"));
            put(d, "align", c.optString("align", "center"));
            put(d, "y", Math.max(0, Math.min(H, c.optInt("y") + Math.round(c.optInt("size") * 1.16f))));
        }
        return out;
    }

    // ------------------------------------------------------------------ moving

    private String moveBefore;

    private void startMove() {
        moveBefore = studio().toString();
        moving = true;
        panel.setVisibility(GONE);
        pill.setVisibility(VISIBLE);
        showPill();
    }

    /** OK keeps the new place; Back puts the element back where it was. */
    private void stopMove(boolean revert) {
        moving = false;
        panel.setVisibility(VISIBLE);
        pill.setVisibility(GONE);
        if (revert && !moveBefore.equals(studio().toString())) {
            try { put(theme, "studio", new JSONObject(moveBefore)); } catch (JSONException ex) { throw new IllegalStateException(ex); }
            build();   // rows hold the replaced objects
            host.preview(theme, false);
        } else refresh();
    }

    private void showPill() {
        String l = LAYERS[layer];
        String where;
        if (l.equals("dock")) { JSONObject k = part("dock"); where = L.t("Kenar ", "Edge ") + k.optInt("margin") + " px  ·  " + L.t("Kaydırma ", "Shift ") + k.optInt("shift") + " px"; }
        else { JSONObject o = part(l); where = "X " + o.optInt("x") + "  ·  Y " + o.optInt("y"); }
        pill.setText(L.t("TAŞI", "MOVE") + "   " + where + "   ·   " + L.t("OK bitir  ·  Geri vazgeç", "OK done  ·  Back undo"));
    }

    private void move(int dx, int dy, int fast) {
        withDate(() -> { moveBy(dx, dy, fast); return null; });
        changed(false);
        showPill();
    }

    private void moveBy(int dx, int dy, int fast) {
        String l = LAYERS[layer];
        int step = fast;
        if (l.equals("dock")) {
            JSONObject k = part("dock");
            String e = k.optString("edge");
            boolean side = e.equals("left") || e.equals("right");
            int across = side ? (e.equals("left") ? dx : -dx) : (e.equals("top") ? dy : -dy), along = side ? dy : dx;
            put(k, "margin", Math.max(0, Math.min(900, k.optInt("margin") + across * step)));
            put(k, "shift", Math.max(-1920, Math.min(1920, k.optInt("shift") + along * step)));
        } else {
            JSONObject o = part(l);
            boolean tube = l.equals("youtube"), widget = l.equals("widget");   // boxes: their top-left corner, kept whole on the screen
            int maxX = tube ? W - HomeTube.W : widget ? W - o.optInt("w", 520) : W, maxY = tube ? H - HomeTube.H : widget ? H - o.optInt("h", 240) : H;
            put(o, "x", Math.max(0, Math.min(maxX, o.optInt("x") + dx * step)));
            put(o, "y", Math.max(0, Math.min(maxY, o.optInt("y") + dy * step)));
        }
    }

    /** Where a new widget goes: where it is, unless that covers the YouTube window; then the first free spot. */
    static int[] widgetSpot(int[] tube, int ww, int wh, int x, int y) {
        if (tube == null) return new int[]{x, y};
        int[][] spots = {{x, y}, {1340, 140}, {60, 140}, {1340, 600}, {60, 600}, {700, 140}};
        for (int[] p : spots) {
            boolean clear = p[0] + ww <= tube[0] || tube[0] + HomeTube.W <= p[0] || p[1] + wh <= tube[1] || tube[1] + HomeTube.H <= p[1];
            if (clear && p[0] + ww <= W && p[1] + wh <= H) return p;
        }
        return new int[]{x, y};
    }

    // ------------------------------------------------------------------ keys

    private static int fast(KeyEvent e) {
        int r = e.getRepeatCount();
        return r < 3 ? 1 : r < 10 ? 4 : r < 25 ? 12 : 30;
    }

    /** Handles every key while the editor is open, so the home screen underneath never moves focus. */
    boolean onKey(KeyEvent e) {
        boolean handled = handle(e);
        if (handled && e.getAction() == KeyEvent.ACTION_DOWN) trace(e);
        return handled;
    }

    private boolean handle(KeyEvent e) {
        int c = e.getKeyCode();
        if (c == KeyEvent.KEYCODE_HOME || c == KeyEvent.KEYCODE_VOLUME_UP || c == KeyEvent.KEYCODE_VOLUME_DOWN || c == KeyEvent.KEYCODE_VOLUME_MUTE || c == KeyEvent.KEYCODE_POWER) return false;
        if (e.getAction() != KeyEvent.ACTION_DOWN) return true;
        boolean back = c == KeyEvent.KEYCODE_BACK || c == KeyEvent.KEYCODE_ESCAPE;
        boolean ok = c == KeyEvent.KEYCODE_DPAD_CENTER || c == KeyEvent.KEYCODE_ENTER || c == KeyEvent.KEYCODE_NUMPAD_ENTER;
        if (picking) {
            if (back) { if (e.getRepeatCount() == 0) closeFonts(false); return true; }
            if (ok) { if (e.getRepeatCount() == 0) closeFonts(true); return true; }
            int step = c == KeyEvent.KEYCODE_DPAD_UP ? -1 : c == KeyEvent.KEYCODE_DPAD_DOWN ? 1
                    : c == KeyEvent.KEYCODE_DPAD_LEFT ? -8 : c == KeyEvent.KEYCODE_DPAD_RIGHT ? 8 : 0;
            if (step != 0) {
                index = Math.max(0, Math.min(rows.size() - 1, index + step));
                tryFont();
            }
            return true;
        }
        if (moving) {
            int f = fast(e) * 2;
            if (ok || back) { if (e.getRepeatCount() == 0) stopMove(back); }
            else if (c == KeyEvent.KEYCODE_DPAD_LEFT) move(-1, 0, f);
            else if (c == KeyEvent.KEYCODE_DPAD_RIGHT) move(1, 0, f);
            else if (c == KeyEvent.KEYCODE_DPAD_UP) move(0, -1, f);
            else if (c == KeyEvent.KEYCODE_DPAD_DOWN) move(0, 1, f);
            return true;
        }
        if (back) {
            if (e.getRepeatCount() > 0) return true;
            if (!dirty || leaving) { host.cancel(); return true; }
            leaving = true;
            index = rows.size() - 2;   // land on Save
            refresh();
            return true;
        }
        if (leaving && c != KeyEvent.KEYCODE_DPAD_UP && c != KeyEvent.KEYCODE_DPAD_DOWN && !ok) leaving = false;
        Row r = rows.get(index);
        switch (c) {
            case KeyEvent.KEYCODE_DPAD_UP: if (index > 0) { index--; refresh(); } return true;
            case KeyEvent.KEYCODE_DPAD_DOWN: if (index < rows.size() - 1) { index++; refresh(); } return true;
            case KeyEvent.KEYCODE_DPAD_LEFT: case KeyEvent.KEYCODE_DPAD_RIGHT: {
                int dir = c == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1, f = fast(e);
                if (!r.enabled() || !r.can(dir) || index == 0 && e.getRepeatCount() > 0) return true;
                if (index == 0) { r.change(dir, f); return true; }
                String before = theme.toString();
                boolean bg = withDate(() -> r.change(dir, f));
                if (!theme.toString().equals(before)) changed(bg); else refresh();
                return true;
            }
            default:
                if (ok && e.getRepeatCount() == 0 && r.ok()) changed(false);
                return true;
        }
    }

    /** Debug builds: one line per key, so remote behaviour can be checked from logcat. */
    private void trace(KeyEvent e) {
        if ((getContext().getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) == 0) return;
        Row r = rows.get(Math.max(0, Math.min(rows.size() - 1, index)));
        android.util.Log.d("SedirStudio", KeyEvent.keyCodeToString(e.getKeyCode()) + " rep=" + e.getRepeatCount() + " layer=" + LAYERS[layer]
                + " row=" + index + "/" + rows.size() + " '" + r.label + "'=" + r.show() + (moving ? " MOVING" : "") + (picking ? " PICKING" : "")
                + (dirty ? " dirty" : "") + (leaving ? " leaving" : ""));
    }

    private void changed(boolean background) {
        dirty = true;
        justSaved = false;
        leaving = false;
        host.preview(theme, background);
        if (!moving) refresh();
    }
}
