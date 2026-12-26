package app.sedir.home;

import android.view.View;

import java.util.List;

/**
 * Shared rules of the skeletons (Vitrin, Pano, Sakin, Kokpit, Ufuk, Depo, Caz, Pikap, Lazer, Disko, Modüler, Flyer): zone boxes on the 1920×1080 design canvas,
 * D-pad focus wiring and where a background's media sits on screen. The views themselves are built by
 * MainActivity, which owns the data each slot shows.
 */
final class Skeletons {
    private Skeletons() { }

    /** Zone → {left, top, width, height} on the 1920×1080 canvas. Width/height -2 = wrap content. */
    static int[] zone(String skeleton, String zone) {
        switch (skeleton + "/" + zone) {
            // Vitrin: clock & music on the left, weather & shortcuts on the right, a stage in the middle, two rows at the bottom
            case "vitrin/left-top":     return new int[]{72, 150, 620, 260};
            case "vitrin/left-middle":  return new int[]{92, 430, 520, 190};
            case "vitrin/right-top":    return new int[]{1365, 126, 503, 222};
            case "vitrin/right-middle": return new int[]{1365, 372, 503, 250};
            case "vitrin/bottom-1":     return new int[]{80, 560, 1760, 110};
            case "vitrin/bottom-2":     return new int[]{80, 694, 1760, 128};
            // Pano: a 3×2 grid of tiles, apps below
            case "pano/tile-1": return new int[]{80, 144, 560, 290};
            case "pano/tile-2": return new int[]{680, 144, 560, 290};
            case "pano/tile-3": return new int[]{1280, 144, 560, 290};
            case "pano/tile-4": return new int[]{80, 464, 560, 250};
            case "pano/tile-5": return new int[]{680, 464, 560, 250};
            case "pano/tile-6": return new int[]{1280, 464, 560, 250};
            case "pano/apps":   return new int[]{80, 760, 1760, 150};
            // Sakin: a big clock in the middle, one quiet row of apps
            case "sakin/top":    return new int[]{0, 58, 1920, 60};
            case "sakin/center": return new int[]{0, 250, 1920, 420};
            case "sakin/music":  return new int[]{470, 640, 980, 164};
            case "sakin/apps":   return new int[]{160, 860, 1600, 130};
            // Kokpit: one instrument panel and the weather side by side, apps centred below
            case "kokpit/dash":    return new int[]{80, 140, 1160, 470};
            case "kokpit/weather": return new int[]{1280, 140, 560, 470};
            case "kokpit/apps":    return new int[]{80, 668, 1760, 150};
            // Ufuk: a sky over a sea, the horizon on the golden ratio (y 667); the clock rests on it, apps float below
            case "ufuk/sky":     return new int[]{0, 0, 1920, 667};
            case "ufuk/arc":     return new int[]{110, 130, 300, 150};
            case "ufuk/weather": return new int[]{1410, 150, 400, 220};
            case "ufuk/center":  return new int[]{0, 400, 1920, 240};
            case "ufuk/apps":    return new int[]{0, 716, 1920, 210};
            case "ufuk/dock":    return new int[]{200, 944, 1520, 100};
            // Depo: a concrete wall (clock, red lamp and music, weather), a steel rail at y 372, spotlit apps, a fusebox
            case "depo/wall":    return new int[]{0, 0, 1920, 372};
            case "depo/stage":   return new int[]{0, 406, 1920, 454};
            case "depo/dock":    return new int[]{407, 902, 1106, 158};
            // Caz: a club stage behind a velvet curtain (poster clock, sign or now playing, weather), brass bells, a piano
            case "caz/stage":    return new int[]{0, 0, 1920, 652};
            case "caz/apps":     return new int[]{0, 646, 1920, 290};
            case "caz/dock":     return new int[]{257, 920, 1406, 112};
            // Pikap: a DJ booth; the clock reads like a deck, a record crate on the left, the turntable on the right, cue pads below
            case "pikap/readout": return new int[]{96, 54, 700, 200};
            case "pikap/weather": return new int[]{1240, 54, 600, 160};
            case "pikap/wave":    return new int[]{96, 272, 1174, 60};
            case "pikap/crate":   return new int[]{90, 318, 1180, 470};
            case "pikap/deck":    return new int[]{1316, 240, 524, 600};
            case "pikap/dock":    return new int[]{0, 884, 1920, 140};
            // Kaset: a boombox crowns the screen (radio dial, counter clock, tape door, VU, VFD), a shelf of tape cases, piano keys
            case "kaset/boombox": return new int[]{64, 22, 1792, 466};
            case "kaset/shelf":   return new int[]{104, 520, 1712, 338};
            case "kaset/dock":    return new int[]{176, 884, 1568, 146};
            // Lazer: two laser heads over a hazy hall; music top left, weather top right, the vector clock in the middle,
            // apps as light nodes the beams lock onto, the dock on a floor beam
            case "lazer/music":   return new int[]{112, 118, 520, 220};
            case "lazer/weather": return new int[]{1328, 118, 480, 240};
            case "lazer/center":  return new int[]{560, 214, 800, 280};
            case "lazer/apps":    return new int[]{0, 648, 1920, 190};
            case "lazer/dock":    return new int[]{230, 906, 1460, 120};
            // Disko: a velvet curtain (music, ball, clock, weather), a lit glass dance floor, a lacquer step with the dock
            case "disko/wall":  return new int[]{0, 0, 1920, 566};
            case "disko/floor": return new int[]{0, 566, 1920, 339};
            case "disko/dock":  return new int[]{0, 905, 1920, 175};
            // Modüler: a three-row synth rack; clock, weather, scope and ☰ on top, apps as modules, the dock as key modules
            case "moduler/top":  return new int[]{44, 36, 1832, 344};
            case "moduler/apps": return new int[]{44, 424, 1832, 372};
            case "moduler/dock": return new int[]{44, 836, 1832, 200};
            // Flyer: a photocopied night flyer; the clock as the night's date, rooms (apps) above an info band
            case "flyer/clock":   return new int[]{56, 88, 860, 540};
            case "flyer/weather": return new int[]{1318, 110, 530, 276};
            case "flyer/music":   return new int[]{1342, 420, 500, 150};
            case "flyer/apps":    return new int[]{72, 640, 1776, 268};
            case "flyer/band":    return new int[]{0, 930, 1920, 150};
            // Anadolu: a poster wall (clock, weather, the 45 sleeve), a string of medallions across the screen, a kilim dock
            case "anadolu/wall":   return new int[]{0, 0, 1920, 500};
            case "anadolu/string": return new int[]{0, 500, 1920, 328};
            case "anadolu/dock":   return new int[]{0, 828, 1920, 252};
            // Reaktör & custom animated artwork concepts: hero scene on right, HUD clock/weather/music on left, apps & dock below
            case "reaktor/top": case "fragman/top": case "teras/top": case "moai/top": case "tekillik/top":
                return new int[]{96, 64, 820, 520};
            case "reaktor/apps": case "fragman/apps": case "teras/apps": case "moai/apps": case "tekillik/apps":
                return new int[]{96, 672, 860, 176};
            case "reaktor/dock": case "fragman/dock": case "teras/dock": case "moai/dock": case "tekillik/dock":
                return new int[]{96, 916, 1728, 90};
            default: return null;
        }
    }

    /** Which zone a slot takes when the theme doesn't say (or names a zone the skeleton lacks). */
    static String defaultZone(String skeleton, String slot) {
        if (skeleton.equals("vitrin")) switch (slot) {
            case "clock": return "left-top";
            case "music": return "left-middle";
            case "weather": return "right-top";
            case "shortcuts": return "right-middle";
            case "continue": return "bottom-1";
            case "apps": return "bottom-2";
        }
        if (skeleton.equals("pano")) switch (slot) {
            case "clock": return "tile-1";
            case "weather": return "tile-2";
            case "shortcuts": return "tile-3";
            case "music": return "tile-4";
            case "system": return "tile-5";
            case "today": return "tile-6";
            case "apps": return "apps";
        }
        if (skeleton.equals("kokpit")) switch (slot) {
            case "clock": case "system": return "dash";
            case "weather": return "weather";
            case "apps": return "apps";
        }
        if (skeleton.equals("ufuk")) switch (slot) {
            case "clock": return "center";
            case "weather": case "music": return "weather";
            case "apps": return "apps";
        }
        if (skeleton.equals("depo")) switch (slot) {
            case "clock": case "weather": case "music": return "wall";
            case "apps": return "stage";
        }
        if (skeleton.equals("caz")) switch (slot) {
            case "clock": case "weather": case "music": return "stage";
            case "apps": return "apps";
        }
        if (skeleton.equals("pikap")) switch (slot) {
            case "clock": return "readout";
            case "weather": return "weather";
            case "music": return "deck";
            case "apps": return "crate";
        }
        if (skeleton.equals("kaset")) switch (slot) {
            case "clock": case "weather": case "music": return "boombox";
            case "apps": return "shelf";
        }
        if (skeleton.equals("lazer")) switch (slot) {
            case "clock": return "center";
            case "weather": return "weather";
            case "music": return "music";
            case "apps": return "apps";
        }
        if (skeleton.equals("disko")) switch (slot) {
            case "clock": case "weather": case "music": return "wall";
            case "apps": return "floor";
        }
        if (skeleton.equals("moduler")) switch (slot) {
            case "clock": case "weather": case "music": return "top";
            case "apps": return "apps";
        }
        if (skeleton.equals("anadolu")) switch (slot) {
            case "clock": case "weather": case "music": return "wall";
            case "apps": return "string";
        }
        if (skeleton.equals("flyer")) switch (slot) {
            case "clock": return "clock";
            case "weather": return "weather";
            case "music": return "music";
            case "apps": return "apps";
        }
        if (skeleton.equals("reaktor") || skeleton.equals("fragman") || skeleton.equals("teras") || skeleton.equals("moai") || skeleton.equals("tekillik")) switch (slot) {
            case "clock": case "weather": case "music": return "top";
            case "apps": return "apps";
        }
        if (skeleton.equals("sakin")) switch (slot) {
            case "brand": return "top";
            case "clock": return "center";
            case "music": return "music";
            case "apps": return "apps";
        }
        return null;
    }

    /** Legacy wave and hidden bars also get the navigation dock. */
    static String defaultBar(String skeleton) { return "dock"; }

    static String zoneOf(ThemePack p, String slot) {
        String z = p.slot(slot).zone;
        return z != null && zone(p.skeleton, z) != null ? z : defaultZone(p.skeleton, slot);
    }

    // ------------------------------------------------------------------ focus

    /** Index of the centre closest to x, or -1 for an empty row. */
    static int nearest(float[] centres, float x) {
        int best = -1;
        float d = Float.MAX_VALUE;
        for (int i = 0; i < centres.length; i++) {
            float e = Math.abs(centres[i] - x);
            if (e < d) { d = e; best = i; }
        }
        return best;
    }

    /**
     * Wires D-pad focus as a grid: left/right within a row (no wrapping), up/down to the nearest item by
     * horizontal centre in the next non-empty row. Call after layout so the positions are known.
     */
    static void link(List<List<View>> rows) {
        for (int r = 0; r < rows.size(); r++) {
            List<View> row = rows.get(r);
            for (int i = 0; i < row.size(); i++) {
                View v = row.get(i);
                if (v.getId() == View.NO_ID) v.setId(View.generateViewId());
            }
        }
        for (int r = 0; r < rows.size(); r++) {
            List<View> row = rows.get(r);
            for (int i = 0; i < row.size(); i++) {
                View v = row.get(i);
                v.setNextFocusLeftId(i > 0 ? row.get(i - 1).getId() : v.getId());
                v.setNextFocusRightId(i < row.size() - 1 ? row.get(i + 1).getId() : v.getId());
                View up = neighbour(rows, r, -1, centreX(v)), down = neighbour(rows, r, 1, centreX(v));
                v.setNextFocusUpId(up != null ? up.getId() : v.getId());
                v.setNextFocusDownId(down != null ? down.getId() : v.getId());
            }
        }
    }

    /**
     * Where the YouTube mini screen (560×315) sits in skeletons whose own player is painted into the scene or has no
     * room for it: {x, y, replaces} in design px; replaces = 1 when the theme's player steps aside. Null: the mini
     * screen takes the player's own place.
     */
    /** Pano's music tile, in design px, when the window should sit in it; null for other layouts or with no music tile. */
    static int[] tubeTile(ThemePack p, boolean musicOn) {
        if (!"pano".equals(p.skeleton) || !p.slot("music").show || !musicOn) return null;
        return zone("pano", zoneOf(p, "music"));
    }

    /** {x, y, w, h}: the largest 16:9 box centred in {x, y, w, h}. */
    static int[] fitIn(int[] z) {
        int w = z[2], h = Math.round(w * 9f / 16);
        if (h > z[3]) { h = z[3]; w = Math.round(h * 16f / 9); }
        return new int[]{z[0] + (z[2] - w) / 2, z[1] + (z[3] - h) / 2, w, h};
    }

    /**
     * Puts the window in the focus row of the views level with it (Pano: beside the system and today tiles), in
     * left-to-right order, so the keys reach it like the tile it stands in for. False when no row is level with it.
     */
    static boolean joinRow(View w, int top, int left, List<List<View>> rows) {
        for (List<View> row : rows) {
            boolean level = false;
            for (View v : row) if (v != w && Math.abs(v.getTop() - top) <= 8) { level = true; break; }
            if (!level) continue;
            row.remove(w);
            int i = 0;
            while (i < row.size() && row.get(i).getLeft() < left) i++;
            row.add(i, w);
            return true;
        }
        return false;
    }

    static int[] tubeSlot(String skeleton) {
        switch (skeleton) {
            case "anadolu": return new int[]{1304, 130, 1};   // the 45's sleeve, beside a two-day forecast
            case "disko": return new int[]{56, 100, 1};       // the music corner, clear of the mirror ball
            case "kaset": return new int[]{1440, 172, 1, 412};  // the right speaker, as tall as the deck row: clear of the VU meters and the strip
            case "pikap": return new int[]{985, 36, 0, 360};    // the empty band between BPM and the weather: the turntable stays whole
            case "kokpit": return new int[]{1280, 140, 1};    // the right-hand screen, the weather below it
            case "moduler": return new int[]{1121, 49, 1};    // the oscilloscope module, edge to edge
            case "sinaps": return new int[]{1306, 366, 1};     // under the weather, its right edge in line: clear of the face, the apps and the dock
            case "fragman": case "teras": case "moai": case "tekillik": case "reaktor":
                return new int[]{560, 100, 1};                // beside the clock; the music card steps aside: one player
            default: return null;
        }
    }

    static final int LEFT = 0, UP = 1, RIGHT = 2, DOWN = 3;

    /**
     * A key that is not in the rows (the YouTube mini screen) joins the D-pad: it goes to the nearest key in each
     * direction, and a key whose arrow led nowhere now leads to it when it lies that way.
     */
    static void attach(View extra, List<View> stops) {
        if (extra.getId() == View.NO_ID) extra.setId(View.generateViewId());
        List<View> keys = new java.util.ArrayList<>();
        List<int[]> boxes = new java.util.ArrayList<>();
        for (View v : stops) {
            if (v == extra || !v.isAttachedToWindow() || v.getVisibility() != View.VISIBLE || !v.isFocusable()) continue;
            if (v.getId() == View.NO_ID) v.setId(View.generateViewId());
            keys.add(v);
            boxes.add(boxOf(v));
        }
        int[] me = boxOf(extra);
        for (int dir = 0; dir < 4; dir++) {
            int i = nearest(me, boxes, dir);
            setNext(extra, dir, i < 0 ? extra.getId() : keys.get(i).getId());
        }
        List<int[]> only = java.util.Collections.singletonList(me);
        for (int k = 0; k < keys.size(); k++) {
            View v = keys.get(k);
            for (int dir = 0; dir < 4; dir++)
                if (next(v, dir) == v.getId() && nearest(boxes.get(k), only, dir) == 0) setNext(v, dir, extra.getId());
        }
    }

    /**
     * The box nearest {@code from} in a direction, or -1: its centre must lie beyond {@code from}'s edge that way;
     * the distance along the arrow counts once, the sideways offset twice. Boxes are {left, top, right, bottom}.
     */
    static int nearest(int[] from, List<int[]> boxes, int dir) {
        float fx = (from[0] + from[2]) / 2f, fy = (from[1] + from[3]) / 2f, best = Float.MAX_VALUE;
        int pick = -1;
        for (int i = 0; i < boxes.size(); i++) {
            int[] b = boxes.get(i);
            float cx = (b[0] + b[2]) / 2f, cy = (b[1] + b[3]) / 2f, along, side;
            switch (dir) {
                case LEFT: if (cx >= from[0]) continue; along = Math.max(0, from[0] - b[2]); side = Math.abs(cy - fy); break;
                case RIGHT: if (cx <= from[2]) continue; along = Math.max(0, b[0] - from[2]); side = Math.abs(cy - fy); break;
                case UP: if (cy >= from[1]) continue; along = Math.max(0, from[1] - b[3]); side = Math.abs(cx - fx); break;
                default: if (cy <= from[3]) continue; along = Math.max(0, b[1] - from[3]); side = Math.abs(cx - fx); break;
            }
            float d = along + 2 * side;
            if (d < best) { best = d; pick = i; }
        }
        return pick;
    }

    private static int[] boxOf(View v) {
        int[] at = new int[2];
        v.getLocationOnScreen(at);
        return new int[]{at[0], at[1], at[0] + v.getWidth(), at[1] + v.getHeight()};
    }

    private static int next(View v, int dir) {
        switch (dir) {
            case LEFT: return v.getNextFocusLeftId();
            case UP: return v.getNextFocusUpId();
            case RIGHT: return v.getNextFocusRightId();
            default: return v.getNextFocusDownId();
        }
    }

    private static void setNext(View v, int dir, int id) {
        switch (dir) {
            case LEFT: v.setNextFocusLeftId(id); break;
            case UP: v.setNextFocusUpId(id); break;
            case RIGHT: v.setNextFocusRightId(id); break;
            default: v.setNextFocusDownId(id);
        }
    }

    private static View neighbour(List<List<View>> rows, int r, int dir, float x) {
        for (int k = r + dir; k >= 0 && k < rows.size(); k += dir) {
            List<View> row = rows.get(k);
            if (row.isEmpty()) continue;
            float[] c = new float[row.size()];
            for (int i = 0; i < c.length; i++) c[i] = centreX(row.get(i));
            return row.get(nearest(c, x));
        }
        return null;
    }

    private static float centreX(View v) {
        int[] at = new int[2];
        v.getLocationOnScreen(at);
        return at[0] + v.getWidth() / 2f;
    }

    // ------------------------------------------------------------------ background media

    /**
     * {@link #place} on a frame {@code over} px wider on each side and as much taller in proportion (the screen's
     * shape kept, so the media is enlarged evenly, about 2.3 % for 22 px on 1920), in screen coordinates. Wherever
     * the plain placement covers the screen, this covers it with {@code over} px to spare sideways and
     * {@code over}·H/W up and down, room for the focus parallax (18 and 10.8 px in design px). A theme's video and its
     * poster use the same, so the video starts exactly over its poster.
     */
    static float[] placeOver(int screenW, int screenH, int mediaW, int mediaH, ThemePack.Background b, int over) {
        float overY = over * screenH / (float) screenW;
        float[] r = place(screenW + 2 * over, Math.round(screenH + 2 * overY), mediaW, mediaH, b);
        r[0] -= over;
        r[1] -= Math.round(screenH + 2 * overY) / 2f - screenH / 2f;
        return r;
    }

    /**
     * Where the media goes on screen: {left, top, width, height}. The media is scaled to cover the screen
     * (times bg.scale) and moved so its point (focusX, focusY) sits at the screen centre. It isn't clamped:
     * a gap shows the theme's background colour, which lets a theme push part of a video off screen.
     */
    static float[] place(int screenW, int screenH, int mediaW, int mediaH, ThemePack.Background b) {
        float s = Math.max(screenW / (float) mediaW, screenH / (float) mediaH) * b.scale;
        float w = mediaW * s, h = mediaH * s;
        return new float[]{screenW / 2f - b.focusX * w, screenH / 2f - b.focusY * h, w, h};
    }
}
