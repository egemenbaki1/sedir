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
 * A theme package (format 1): the look of the home screen, as data. No code runs from a theme.
 * See docs/THEME-SPEC.md. Unknown fields are ignored, absent fields take the skeleton's defaults,
 * anything invalid rejects the whole theme with a reason.
 */
final class ThemePack {
    static final int FORMAT = 1;
    static final String[] SKELETONS = {"vitrin", "pano", "sakin", "kokpit"};
    static final String[] MATERIALS = {"glass", "frost", "metal", "paper", "solid"};
    static final String[] EFFECTS = {"glow", "scale", "lift", "line"};
    static final String[] BG_TYPES = {"color", "photos", "video"};
    private static final Pattern ID = Pattern.compile("[a-z0-9-]{2,32}");

    /** Why a theme can't be used. The message names the field, in English (shown to the user as is). */
    static final class ThemeError extends Exception {
        ThemeError(String m) { super(m); }
    }

    static final class Background {
        String type = "color", file, poster;
        List<String> files = new ArrayList<>();
        float focusX = .5f, focusY = .5f, scale = 1f, dim;
        /** Part of the media's bottom hidden behind the background colour (soft edge), e.g. a floor reflection. */
        float cropBottom;
        int colorA = 0xFF0B0A0D, colorB = 0xFF0B0A0D;
    }

    static final class Decor {
        String file, zone = "stage", blend = "normal";
        float opacity = 1f;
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
    String skeleton;
    int text = 0xFFF2F2F2, muted = 0xB3F2F2F2, accent = 0xFFF5C995, surface = 0xA6101014, focusColor;
    String textFont = "outfit", clockFont = "outfit";
    int clockWeight = 300;
    Background bg = new Background();
    String material = "glass";
    float radius = 16;
    String focusEffect = "glow";
    boolean reflection;
    List<Decor> decor = new ArrayList<>();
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
        JSONObject o;
        try { o = new JSONObject(json); }
        catch (JSONException e) { throw new ThemeError("theme.json is not valid JSON: " + e.getMessage()); }
        ThemePack p = new ThemePack();
        p.format = o.optInt("format", -1);
        if (p.format != FORMAT) throw new ThemeError("format must be " + FORMAT + " (this Sedir is too old for format " + p.format + ")");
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
            p.text = colour(c, "text", p.text);
            p.muted = colour(c, "muted", (p.text & 0x00FFFFFF) | 0xB3000000);
            p.accent = colour(c, "accent", p.accent);
            p.surface = colour(c, "surface", p.surface);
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
            g.cropBottom = Math.min(.9f, frac(b, "cropBottom", 0));
            g.colorA = colour(b, "color", g.colorA);
            g.colorB = colour(b, "color2", g.colorA);
            if (g.type.equals("video")) {
                g.file = media(b.optString("file", null), hasFile, "background.file", true);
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
        }
        p.focusColor = p.accent;
        JSONObject fo = o.optJSONObject("focus");
        if (fo != null) {
            p.focusEffect = oneOf(fo.optString("effect", p.focusEffect), EFFECTS, "focus.effect");
            p.focusColor = colour(fo, "color", p.accent);
        }
        p.reflection = o.optBoolean("reflection", false);
        JSONArray d = o.optJSONArray("decor");
        if (d != null) for (int i = 0; i < Math.min(d.length(), 4); i++) {
            JSONObject x = d.optJSONObject(i);
            if (x == null) continue;
            Decor k = new Decor();
            k.file = media(x.optString("file", null), hasFile, "decor[" + i + "].file", true);
            k.zone = x.optString("zone", k.zone);
            k.blend = x.optString("blend", k.blend);
            k.opacity = frac(x, "opacity", k.opacity);
            p.decor.add(k);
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
        p.slots = Collections.unmodifiableMap(p.slots);
        return p;
    }

    private static String oneOf(String v, String[] allowed, String field) throws ThemeError {
        for (String a : allowed) if (a.equals(v)) return v;
        throw new ThemeError(field + " must be one of " + String.join(", ", allowed));
    }

    private static int colour(JSONObject o, String key, int def) throws ThemeError {
        if (!o.has(key)) return def;
        String v = o.optString(key, "");
        if (v.matches("#[0-9A-Fa-f]{6}")) return 0xFF000000 | (int) Long.parseLong(v.substring(1), 16);
        if (v.matches("#[0-9A-Fa-f]{8}")) return (int) Long.parseLong(v.substring(1), 16);
        throw new ThemeError(key + " must be a colour like #RRGGBB or #AARRGGBB, not \"" + v + "\"");
    }

    private static float frac(JSONObject o, String key, float def) {
        return (float) Math.max(0, Math.min(1, o.optDouble(key, def)));
    }

    private static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }

    static final String[] BUILT_IN_FONTS = {"outfit", "manrope", "spacegrotesk", "playfair", "jetbrainsmono", "cormorant"};

    private static String font(String v, Predicate<String> hasFile, String field) throws ThemeError {
        for (String b : BUILT_IN_FONTS) if (b.equals(v)) return v;
        if (v.endsWith(".ttf") || v.endsWith(".otf")) return media(v, hasFile, field, true);
        throw new ThemeError(field + " must be a built-in font (" + String.join(", ", BUILT_IN_FONTS) + ") or a media/*.ttf file");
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
