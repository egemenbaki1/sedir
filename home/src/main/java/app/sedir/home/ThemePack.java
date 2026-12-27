package app.sedir.home;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * A theme package (format 1 or 2): the look of the home screen, as declarative data only. No code runs from a theme.
 * See docs/THEME-SPEC.md. Unknown fields are ignored, absent fields take the skeleton's defaults,
 * anything invalid rejects the whole theme with a reason.
 */
final class ThemePack {
    static final int MIN_FORMAT = 1, FORMAT = 2, MAX_DECOR = 4, MAX_ICONS = 48, MAX_PARTICLES = 40;
    static final int MAX_ICON_PX = 256, MAX_SPRITE_PX = 64, MAX_DECOR_W = 1920, MAX_DECOR_H = 1080;
    static final int MAX_TRANSITION_MS = 600, MAX_STAGGER_MS = 80;
    static final long MAX_ICON_BYTES = 128 * 1024L, MAX_DECOR_BYTES = 1_500_000L;
    /** Format 2 runtime is enabled now that Stages 1a, 1b and 1c are in place. */
    static final boolean FORMAT_2_RUNTIME = true;
    static final String[] SKELETONS = {"vitrin", "pano", "sakin", "kokpit", "ufuk", "depo", "caz", "pikap", "kaset", "lazer", "disko", "moduler", "flyer", "anadolu", "reaktor", "fragman", "teras", "moai", "tekillik"};
    static final String[] MATERIALS = {"glass", "frost", "metal", "paper", "solid"};
    static final String[] EFFECTS = {"glow", "scale", "lift", "line"};
    static final String[] BG_TYPES = {"color", "photos", "video"};
    static final String[] ICON_STYLES = {"line", "filled", "duotone", "custom"};
    static final String[] DOCK_KEYS = {"light", "dim", "sleep", "alarm", "menu", "music", "today", "catalog", "cast", "clean", "wall", "theme", "apps", "settings"};
    static final String[] DECOR_BLENDS = {"normal", "screen", "add", "multiply"};
    static final String[] MOTION_KINDS = {"none", "drift", "breathe", "rotate", "parallax"};
    static final String[] PARTICLE_KINDS = {"dust", "ember", "bokeh", "petal", "snow"};
    static final String[] PANEL_TRANSITIONS = {"fade", "slide", "scale", "rise", "instant"};
    static final String[] TRANSITION_CURVES = {"linear", "ease-out-cubic", "overshoot-soft"};
    static final String[] MICRO_CLOCK = {"none", "tick-glow", "breathe"};
    static final String[] MICRO_CARD = {"none", "breathe", "tilt-glow", "ambient-shimmer"};
    static final String[] MICRO_DOCK = {"none", "wave-pulse", "glow-step"};
    private static final Pattern ID = Pattern.compile("[a-z0-9-]{2,32}");

    /** Why a theme can't be used. The message names the field, in English (shown to the user as is). */
    static final class ThemeError extends Exception {
        ThemeError(String m) { super(m); }
    }

    static final class Background {
        String type = "color", file, poster;
        List<String> files = new ArrayList<>();
        boolean photoMotion;
        float focusX = .5f, focusY = .5f, scale = 1f, dim;
        /** Part of the media's bottom hidden behind the background colour (soft edge), e.g. a floor reflection. */
        float cropBottom;
        int colorA = 0xFF0B0A0D, colorB = 0xFF0B0A0D;
    }

    static final class DecorMotion {
        String kind = "none";
        float speed = .12f, amplitude, phase;
    }

    static final class Decor {
        String file, zone = "stage", blend = "normal";
        float opacity = 1f;
        DecorMotion motion = new DecorMotion();
    }

    static final class Icons {
        String style = "line";
        float cornerRadius = 18f, strokeWidth = 1.8f;
        boolean fallbackTint = true;
        Map<String, String> apps = new HashMap<>(), dock = new HashMap<>();
    }

    static final class Particles {
        String kind = "dust", sprite;
        int count;
        float sizeMin = 2f, sizeMax = 6f, speed = .35f, angle = -90f, drift = .25f;
        int color = 0xFFFFFFFF, color2;
        boolean hasColor2;
    }

    static final class Transitions {
        String panel = "fade", curve = "ease-out-cubic";
        int durationMs = 220, staggerMs;
    }

    static final class Micro {
        String clock = "none", card = "none", dock = "none";
    }

    static final class Slot {
        boolean show = true;
        String zone, style, size;
        int max;
        /** The dock's feature keys, in order (bar slot); empty = every available feature. */
        java.util.List<String> keys = new java.util.ArrayList<>();
    }

    int format;
    String id, nameTr, nameEn, author = "", license = "";
    /**
     * A phone-designed layout on a 1920×1080 canvas. Every position is in design pixels and may sit anywhere on
     * screen, including flush against an edge. Packs written before beta11 only have x/y (0–100) and size; those
     * map to the original centred layout.
     */
    static final class Studio {
        static final int W = 1920, H = 1080;
        static final String[] ALIGN = {"left", "center", "right"}, EDGES = {"bottom", "top", "left", "right"},
                SHAPES = {"circle", "square", "plain"}, ALONG = {"start", "center", "end"};
        // legacy fields, still written for older builds
        final int x, y, size, ink;
        final String edge, shape;
        // clock
        final float clockX, clockY;
        /** Pixel layouts (beta11) measure Y from the top of the digits; older packs from the font's line box. */
        final boolean glyphTop;
        final String clockAlign;
        final int clockSpacing, shadow;
        // date
        final boolean dateShow, dateCaps;
        final float dateX, dateY;
        final int dateSize, dateInk, dateSpacing, dateWeight;
        final String dateAlign, dateFont;
        // dock
        final String dockAlong;
        final int dockMargin, dockShift, dockGap, dockScale;
        final boolean dockLabels;
        // apps row
        final boolean appsShow;
        final float appsX, appsY;
        final String appsAlign;
        // the YouTube mini screen: its top-left corner, or -1 for the emptiest corner
        final boolean tubeShow;
        final float tubeX, tubeY;
        // a widget from the Widgets panel (the first one), placed anywhere; off until the user turns it on
        final boolean widgetShow;
        final float widgetX, widgetY;
        final int widgetW, widgetH;

        Studio(JSONObject o, Predicate<String> hasFile) throws ThemeError {
            x = clamp(o.optInt("x", 50), 0, 100);
            y = clamp(o.optInt("y", 40), 0, 100);
            ink = colour(o, "ink", 0xffffffff, "studio.ink") | 0xff000000;
            JSONObject c = o.optJSONObject("clock");
            glyphTop = c != null;
            size = clamp(c != null ? c.optInt("size", o.optInt("size", 142)) : o.optInt("size", 142), 24, 640);
            float legacyX = 522 + 8.76f * x, legacyY = 198 + 2.18f * y;
            if (c == null) c = new JSONObject();
            clockX = pos(c, "x", legacyX, W);
            clockY = pos(c, "y", legacyY, H);
            clockAlign = oneOf(c.optString("align", "center"), ALIGN, "studio.clock.align");
            clockSpacing = clamp(c.optInt("spacing", -3), -20, 80);
            shadow = clamp(c.optInt("shadow", 60), 0, 100);
            JSONObject d = o.optJSONObject("date");
            if (d == null) d = new JSONObject();
            dateShow = d.optBoolean("show", true);
            dateCaps = d.optBoolean("caps", false);
            dateX = pos(d, "x", clockX, W);
            dateY = pos(d, "y", clockY + size * 1.16f, H);
            dateSize = clamp(d.optInt("size", 30), 12, 200);
            dateInk = d.has("ink") ? colour(d, "ink", ink, "studio.date.ink") | 0xff000000 : ink;
            dateSpacing = clamp(d.optInt("spacing", 2), -10, 80);
            dateWeight = clamp(d.optInt("weight", 500), 100, 900);
            dateAlign = oneOf(d.optString("align", clockAlign), ALIGN, "studio.date.align");
            dateFont = d.has("font") ? font(d.optString("font"), hasFile, "studio.date.font") : "source-sans";
            JSONObject k = o.optJSONObject("dock");
            if (k == null) k = new JSONObject();
            edge = oneOf(k.optString("edge", o.optString("edge", "bottom")), EDGES, "studio.edge");
            shape = oneOf(k.optString("shape", o.optString("shape", "circle")), SHAPES, "studio.shape");
            dockAlong = oneOf(k.optString("align", "center"), ALONG, "studio.dock.align");
            int legacyMargin = edge.equals("bottom") ? 50 : edge.equals("top") ? 58 : 44;
            dockMargin = clamp(k.optInt("margin", legacyMargin), 0, 900);
            dockShift = clamp(k.optInt("shift", 0), -1920, 1920);
            dockGap = clamp(k.optInt("gap", side() ? 92 : 118), 40, 400);
            dockScale = clamp(k.optInt("scale", 100), 40, 300);
            dockLabels = k.optBoolean("labels", true);
            JSONObject a = o.optJSONObject("apps");
            if (a == null) a = new JSONObject();
            appsShow = a.optBoolean("show", true);
            appsX = pos(a, "x", W / 2f, W);
            appsY = pos(a, "y", 730, H);
            appsAlign = oneOf(a.optString("align", "center"), ALIGN, "studio.apps.align");
            JSONObject t = o.optJSONObject("youtube");
            if (t == null) t = new JSONObject();
            tubeShow = t.optBoolean("show", true);
            boolean placed = t.has("x") && t.has("y");
            tubeX = placed ? pos(t, "x", 0, W - HomeTube.W) : -1;
            tubeY = placed ? pos(t, "y", 0, H - HomeTube.H) : -1;
            JSONObject w = o.optJSONObject("widget");
            if (w == null) w = new JSONObject();
            widgetShow = w.optBoolean("show", false);
            widgetW = Math.max(WIDGET_MIN_W, Math.min(W, w.optInt("w", 520)));
            widgetH = Math.max(WIDGET_MIN_H, Math.min(H, w.optInt("h", 240)));
            widgetX = pos(w, "x", 1340, W - widgetW);
            widgetY = pos(w, "y", 140, H - widgetH);
        }
        static final int WIDGET_MIN_W = 200, WIDGET_MIN_H = 120;
        boolean side() { return edge.equals("left") || edge.equals("right"); }

        private static float pos(JSONObject o, String key, float def, int max) {
            double v = o.optDouble(key, def);
            if (Double.isNaN(v) || Double.isInfinite(v)) v = def;
            return (float) Math.max(0, Math.min(max, v));
        }
    }
    Studio studio;
    String skeleton;
    int text = 0xFFF2F2F2, muted = 0xB3F2F2F2, accent = 0xFFF5C995, surface = 0xA6101014, focusColor;
    String textFont = "outfit", clockFont = "outfit";
    int clockWeight = 300;
    Background bg = new Background();
    String material = "glass";
    float radius = 16;
    String tileTexture, dockTexture;
    String focusEffect = "glow";
    boolean reflection;
    List<Decor> decor = new ArrayList<>();
    Icons icons;
    Particles particles;
    Transitions transitions;
    Micro micro;
    Map<String, Slot> slots = new HashMap<>();
    /** Set by the loader: where the pack's media lives (asset dir or files dir). */
    String root;
    boolean builtIn;

    private static final Slot DEFAULT_SLOT = new Slot();

    /** Never null: a slot the theme doesn't mention is shown in the skeleton's default place. */
    Slot slot(String name) {
        Slot s = slots.get(name);
        return s != null ? s : DEFAULT_SLOT;
    }

    String name() { return "tr".equals(Locale.getDefault().getLanguage()) ? nameTr : nameEn; }

    // ------------------------------------------------------------------ parsing

    static ThemePack parse(String json, Predicate<String> hasFile) throws ThemeError {
        return parse(json, hasFile, FORMAT_2_RUNTIME);
    }

    static ThemePack parse(String json, Predicate<String> hasFile, boolean allowFormat2) throws ThemeError {
        JSONObject o;
        try { o = new JSONObject(json); }
        catch (JSONException e) { throw new ThemeError("theme.json is not valid JSON: " + e.getMessage()); }
        ThemePack p = new ThemePack();
        if (!o.has("format")) throw new ThemeError("format is missing");
        int maxAllowed = allowFormat2 ? FORMAT : MIN_FORMAT;
        p.format = o.optInt("format", -1);
        if (p.format == FORMAT && !allowFormat2)
            throw new ThemeError(L.t(
                    "Format 2 temaları bu sürümde henüz etkin değil (Aşama 1c bekleniyor)",
                    "Format 2 themes are not enabled in this build yet (pending Stage 1c)"));
        if (p.format < MIN_FORMAT || p.format > maxAllowed)
            throw new ThemeError("format must be " + (allowFormat2 ? "1 or 2" : "1") + " (got " + p.format + ")");
        p.id = o.optString("id", "");
        if (!ID.matcher(p.id).matches()) throw new ThemeError("id must be 2-32 characters of a-z, 0-9 and -");
        JSONObject n = o.optJSONObject("name");
        if (n != null) { p.nameTr = n.optString("tr", ""); p.nameEn = n.optString("en", ""); }
        else p.nameTr = p.nameEn = o.optString("name", "");
        if (p.nameTr.isEmpty()) p.nameTr = p.nameEn;
        if (p.nameEn.isEmpty()) p.nameEn = p.nameTr;
        if (p.nameTr.isEmpty()) throw new ThemeError("name is missing");
        p.author = o.optString("author", "");
        p.license = o.optString("license", "");
        p.skeleton = oneOf(o.optString("skeleton", ""), SKELETONS, "skeleton");

        JSONObject c = o.optJSONObject("colors");
        if (c != null) {
            p.text = colour(c, "text", p.text, "colors.text");
            p.muted = colour(c, "muted", (p.text & 0x00FFFFFF) | 0xB3000000, "colors.muted");
            p.accent = colour(c, "accent", p.accent, "colors.accent");
            p.surface = colour(c, "surface", p.surface, "colors.surface");
        }
        JSONObject f = o.optJSONObject("fonts");
        if (f != null) {
            p.textFont = font(f.optString("text", p.textFont), hasFile, "fonts.text");
            p.clockFont = font(f.optString("clock", p.clockFont), hasFile, "fonts.clock");
            p.clockWeight = clamp(f.optInt("clockWeight", p.clockWeight), 100, 900);
        }
        JSONObject b = o.optJSONObject("background");
        if (b != null) {
            Background g = p.bg;
            g.type = oneOf(b.optString("type", "color"), BG_TYPES, "background.type");
            g.focusX = frac(b, "focusX", g.focusX);
            g.focusY = frac(b, "focusY", g.focusY);
            g.scale = (float) Math.max(.5, Math.min(3, b.optDouble("scale", g.scale)));
            g.dim = frac(b, "dim", g.dim);
            g.photoMotion = "photos".equals(g.type) && b.optBoolean("photoMotion", false);
            g.cropBottom = Math.min(.9f, frac(b, "cropBottom", 0));
            g.colorA = colour(b, "color", g.colorA, "background.color");
            g.colorB = colour(b, "color2", g.colorA, "background.color2");
            if (g.type.equals("video")) {
                g.file = media(b.optString("file", null), hasFile, "background.file", true);
                if (b.has("playlist")) {
                    JSONArray extra = b.optJSONArray("playlist");
                    if (extra == null || extra.length() > 11) throw new ThemeError("Expected up to 11 additional videos");
                    for (int i = 0; i < extra.length(); i++) {
                        String item = media(extra.optString(i, null), hasFile, "background.playlist", true);
                        if (!item.endsWith(".mp4") && !item.endsWith(".webm")) throw new ThemeError("Invalid playlist video");
                        g.files.add(item);
                    }
                }
                g.poster = media(b.optString("poster", null), hasFile, "background.poster", false);
            } else if (g.type.equals("photos")) {
                JSONArray a = b.optJSONArray("files");
                if (a == null || a.length() == 0) throw new ThemeError("background.files needs at least one photo");
                for (int i = 0; i < a.length(); i++) g.files.add(media(a.optString(i, null), hasFile, "background.files[" + i + "]", true));
            }
        }
        JSONObject cards = o.optJSONObject("cards");
        if (cards != null) {
            p.material = oneOf(cards.optString("material", p.material), MATERIALS, "cards.material");
            p.radius = (float) Math.max(0, Math.min(48, cards.optDouble("radius", p.radius)));
            if (p.format >= 2) {
                p.tileTexture = texture(cards, "texture", hasFile);
                p.dockTexture = texture(cards, "dockTexture", hasFile);
            }
        }
        p.focusColor = p.accent;
        JSONObject fo = o.optJSONObject("focus");
        if (fo != null) {
            p.focusEffect = oneOf(fo.optString("effect", p.focusEffect), EFFECTS, "focus.effect");
            p.focusColor = colour(fo, "color", p.accent, "focus.color");
        }
        p.reflection = o.optBoolean("reflection", false);
        JSONArray d = o.optJSONArray("decor");
        if (d != null) {
            if (p.format >= 2 && d.length() > MAX_DECOR)
                throw new ThemeError("decor can have at most " + MAX_DECOR + " items");
            for (int i = 0; i < Math.min(d.length(), MAX_DECOR); i++) {
                JSONObject x = d.optJSONObject(i);
                if (x == null) continue;
                Decor k = new Decor();
                String df = "decor[" + i + "]";
                k.file = media(x.optString("file", null), hasFile, df + ".file", true);
                k.zone = x.optString("zone", k.zone);
                k.blend = p.format >= 2 ? oneOf(x.optString("blend", k.blend), DECOR_BLENDS, df + ".blend") : x.optString("blend", k.blend);
                k.opacity = frac(x, "opacity", k.opacity);
                if (p.format >= 2 && x.has("motion")) k.motion = parseMotion(x.optJSONObject("motion"), df + ".motion");
                p.decor.add(k);
            }
        }
        if (p.format >= 2) {
            if (o.has("icons")) p.icons = parseIcons(o.optJSONObject("icons"), hasFile);
            if (o.has("particles")) p.particles = parseParticles(o.optJSONObject("particles"), hasFile);
            if (o.has("transitions")) p.transitions = parseTransitions(o.optJSONObject("transitions"));
            if (o.has("micro")) p.micro = parseMicro(o.optJSONObject("micro"));
        }
        JSONObject s = o.optJSONObject("slots");
        if (s != null) for (Iterator<String> it = s.keys(); it.hasNext(); ) {
            String key = it.next();
            JSONObject x = s.optJSONObject(key);
            if (x == null) continue;
            Slot sl = new Slot();
            sl.show = x.optBoolean("show", true);
            sl.zone = x.optString("zone", null);
            sl.style = x.optString("style", null);
            sl.size = x.optString("size", null);
            sl.max = clamp(x.optInt("max", 0), 0, 24);
            org.json.JSONArray ks = x.optJSONArray("keys");
            if (ks != null) for (int i = 0; i < ks.length() && i < 32; i++) if (!ks.optString(i).isEmpty()) sl.keys.add(ks.optString(i));
            p.slots.put(key, sl);
        }
        if ("vitrin".equals(p.skeleton) && o.optJSONObject("studio") != null)
            p.studio = new Studio(o.optJSONObject("studio"), hasFile);
        p.slots = Collections.unmodifiableMap(p.slots);
        return p;
    }

    private static String oneOf(String v, String[] allowed, String field) throws ThemeError {
        for (String a : allowed) if (a.equals(v)) return v;
        throw new ThemeError(field + " must be one of " + String.join(", ", allowed));
    }

    private static int colour(JSONObject o, String key, int def, String field) throws ThemeError {
        if (!o.has(key)) return def;
        String v = o.optString(key, "");
        if (v.matches("#[0-9A-Fa-f]{6}")) return 0xFF000000 | (int) Long.parseLong(v.substring(1), 16);
        if (v.matches("#[0-9A-Fa-f]{8}")) return (int) Long.parseLong(v.substring(1), 16);
        throw new ThemeError(field + " must be a colour like #RRGGBB or #AARRGGBB, not \"" + v + "\"");
    }

    private static float frac(JSONObject o, String key, float def) {
        return (float) Math.max(0, Math.min(1, o.optDouble(key, def)));
    }

    private static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }

    private static DecorMotion parseMotion(JSONObject m, String field) throws ThemeError {
        if (m == null) throw new ThemeError(field + " must be an object");
        DecorMotion out = new DecorMotion();
        out.kind = oneOf(m.optString("kind", "none"), MOTION_KINDS, field + ".kind");
        boolean parallax = "parallax".equals(out.kind);
        out.speed = realRange(m, "speed", parallax ? 0f : .02f, 1f, parallax ? .2f : out.speed, field + ".speed");
        float maxAmp = "rotate".equals(out.kind) ? 360f : "drift".equals(out.kind) ? .15f : .25f;
        float defAmp = "none".equals(out.kind) ? 0f : "rotate".equals(out.kind) ? 12f : Math.min(.08f, maxAmp);
        out.amplitude = realRange(m, "amplitude", 0f, maxAmp, defAmp, field + ".amplitude");
        out.phase = realRange(m, "phase", 0f, 1f, 0f, field + ".phase");
        return out;
    }

    private static Icons parseIcons(JSONObject o, Predicate<String> hasFile) throws ThemeError {
        if (o == null) throw new ThemeError("icons must be an object");
        Icons ic = new Icons();
        ic.style = oneOf(o.optString("style", ic.style), ICON_STYLES, "icons.style");
        ic.cornerRadius = realRange(o, "cornerRadius", 0f, 48f, ic.cornerRadius, "icons.cornerRadius");
        ic.strokeWidth = realRange(o, "strokeWidth", 1f, 3.5f, ic.strokeWidth, "icons.strokeWidth");
        ic.fallbackTint = o.optBoolean("fallbackTint", true);
        if (o.has("apps") && o.optJSONObject("apps") == null)
            throw new ThemeError("icons.apps must be an object");
        if (o.has("dock") && o.optJSONObject("dock") == null)
            throw new ThemeError("icons.dock must be an object");
        parseIconMap(o.optJSONObject("apps"), "icons.apps", hasFile, ic.apps, null);
        parseIconMap(o.optJSONObject("dock"), "icons.dock", hasFile, ic.dock, DOCK_KEYS);
        if (ic.apps.size() + ic.dock.size() > MAX_ICONS)
            throw new ThemeError("icons can define at most " + MAX_ICONS + " entries");
        ic.apps = Collections.unmodifiableMap(ic.apps);
        ic.dock = Collections.unmodifiableMap(ic.dock);
        return ic;
    }

    private static void parseIconMap(JSONObject src, String field, Predicate<String> hasFile, Map<String, String> dst, String[] allowedKeys) throws ThemeError {
        if (src == null) return;
        for (Iterator<String> it = src.keys(); it.hasNext(); ) {
            String key = it.next();
            if (key.trim().isEmpty()) throw new ThemeError(field + " has an empty key");
            if (allowedKeys != null) oneOf(key, allowedKeys, field);
            String path = media(src.optString(key, null), hasFile, field + "." + key, true);
            String low = path.toLowerCase(Locale.ROOT);
            if (!low.endsWith(".webp") && !low.endsWith(".png"))
                throw new ThemeError(field + "." + key + " must be a .webp or .png file under media/");
            dst.put(key, path);
        }
    }

    private static Particles parseParticles(JSONObject o, Predicate<String> hasFile) throws ThemeError {
        if (o == null) throw new ThemeError("particles must be an object");
        Particles pt = new Particles();
        pt.kind = oneOf(o.optString("kind", pt.kind), PARTICLE_KINDS, "particles.kind");
        pt.count = intRange(o, "count", 0, MAX_PARTICLES, 18, "particles.count");
        pt.sizeMin = realRange(o, "sizeMin", 1f, 16f, pt.sizeMin, "particles.sizeMin");
        pt.sizeMax = realRange(o, "sizeMax", pt.sizeMin, 24f, Math.max(pt.sizeMin, pt.sizeMax), "particles.sizeMax");
        pt.speed = realRange(o, "speed", .05f, 2f, pt.speed, "particles.speed");
        pt.angle = realRange(o, "angle", -180f, 180f, pt.angle, "particles.angle");
        pt.drift = realRange(o, "drift", 0f, 1f, pt.drift, "particles.drift");
        pt.color = colour(o, "color", pt.color, "particles.color");
        if (o.has("color2")) { pt.color2 = colour(o, "color2", pt.color, "particles.color2"); pt.hasColor2 = true; }
        if (o.has("sprite")) {
            pt.sprite = media(o.optString("sprite", null), hasFile, "particles.sprite", false);
            if (pt.sprite != null) {
                String low = pt.sprite.toLowerCase(Locale.ROOT);
                if (!low.endsWith(".webp") && !low.endsWith(".png"))
                    throw new ThemeError("particles.sprite must be a .webp or .png file under media/");
            }
        }
        return pt;
    }

    private static Transitions parseTransitions(JSONObject o) throws ThemeError {
        if (o == null) throw new ThemeError("transitions must be an object");
        Transitions tr = new Transitions();
        tr.panel = oneOf(o.optString("panel", tr.panel), PANEL_TRANSITIONS, "transitions.panel");
        tr.curve = oneOf(o.optString("curve", tr.curve), TRANSITION_CURVES, "transitions.curve");
        tr.durationMs = intRange(o, "durationMs", 0, 600, tr.durationMs, "transitions.durationMs");
        tr.staggerMs = intRange(o, "staggerMs", 0, 80, tr.staggerMs, "transitions.staggerMs");
        return tr;
    }

    private static Micro parseMicro(JSONObject o) throws ThemeError {
        if (o == null) throw new ThemeError("micro must be an object");
        Micro mc = new Micro();
        mc.clock = oneOf(o.optString("clock", mc.clock), MICRO_CLOCK, "micro.clock");
        mc.card = oneOf(o.optString("card", mc.card), MICRO_CARD, "micro.card");
        mc.dock = oneOf(o.optString("dock", mc.dock), MICRO_DOCK, "micro.dock");
        return mc;
    }

    private static float realRange(JSONObject o, String key, float lo, float hi, float def, String field) throws ThemeError {
        if (!o.has(key)) return def;
        Object raw = o.opt(key);
        if (!(raw instanceof Number)) throw new ThemeError(field + " must be between " + lo + " and " + hi);
        double v = ((Number) raw).doubleValue();
        if (Double.isNaN(v) || Double.isInfinite(v) || v < lo || v > hi)
            throw new ThemeError(field + " must be between " + lo + " and " + hi);
        return (float) v;
    }

    private static int intRange(JSONObject o, String key, int lo, int hi, int def, String field) throws ThemeError {
        if (!o.has(key)) return def;
        Object raw = o.opt(key);
        if (!(raw instanceof Integer)) throw new ThemeError(field + " must be an integer between " + lo + " and " + hi);
        int v = (Integer) raw;
        if (v < lo || v > hi) throw new ThemeError(field + " must be between " + lo + " and " + hi);
        return v;
    }

    /** Fonts bundled in assets/fonts; assets/fonts/catalog.json lists the same ids with names for Studio. */
    static final String[] BUILT_IN_FONTS = {
        "outfit", "manrope", "spacegrotesk", "source-sans", "inter", "montserrat", "raleway", "urbanist", "sora",
        "lexend", "rubik", "worksans", "josefinsans", "quicksand", "comfortaa", "nunito", "exo2", "figtree",
        "plusjakartasans", "redhatdisplay", "syne", "unbounded", "archivo", "saira", "oswald", "bebasneue", "anton",
        "bigshoulders", "teko", "rajdhani", "sixcaps", "orbitron", "audiowide", "michroma", "righteous", "monoton",
        "bungee", "majormonodisplay", "shrikhand", "abrilfatface", "playfair", "cormorant", "fraunces",
        "dmserifdisplay", "lora", "cinzel", "bodonimoda", "librebaskerville", "italiana", "zillaslab",
        "jetbrainsmono", "spacemono", "ibmplexmono", "firacode", "sharetechmono", "vt323", "caveat", "caveatbrush",
        "greatvibes", "permanentmarker", "pacifico", "lobster", "dancingscript", "sacramento"};

    private static String font(String v, Predicate<String> hasFile, String field) throws ThemeError {
        for (String b : BUILT_IN_FONTS) if (b.equals(v)) return v;
        if (v.endsWith(".ttf") || v.endsWith(".otf")) return media(v, hasFile, field, true);
        throw new ThemeError(field + " must be a built-in font id (see assets/fonts/catalog.json) or a media/*.ttf file");
    }

    private static String texture(JSONObject cards, String key, Predicate<String> hasFile) throws ThemeError {
        String field = "cards." + key;
        String path = media(cards.optString(key, null), hasFile, field, cards.has(key));
        if (path == null) return null;
        String extension = path.toLowerCase(Locale.ROOT);
        if (!extension.endsWith(".webp") && !extension.endsWith(".png"))
            throw new ThemeError(field + " must be a .webp or .png file under media/");
        return path;
    }

    /** A path inside the pack: must stay under media/ and exist. */
    static String media(String path, Predicate<String> hasFile, String field, boolean required) throws ThemeError {
        if (path == null || path.isEmpty()) {
            if (required) throw new ThemeError(field + " is missing");
            return null;
        }
        if (!path.startsWith("media/") || path.contains("..") || path.contains("\\") || path.contains("//"))
            throw new ThemeError(field + " must be a file under media/");
        if (!hasFile.test(path)) throw new ThemeError(field + ": " + path + " is not in the theme");
        return path;
    }
}
