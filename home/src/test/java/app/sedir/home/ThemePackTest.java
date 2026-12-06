package app.sedir.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

public class ThemePackTest {

    static final String HEYKEL = "{\n"
            + "  \"format\": 1, \"id\": \"heykel\", \"name\": {\"tr\": \"Heykel\", \"en\": \"Statue\"},\n"
            + "  \"author\": \"Sedir\", \"license\": \"CC-BY-4.0\", \"skeleton\": \"vitrin\",\n"
            + "  \"colors\": {\"text\": \"#F4F2EE\", \"muted\": \"#99F4F2EE\", \"accent\": \"#F5C995\", \"surface\": \"#C70C0C0E\"},\n"
            + "  \"fonts\": {\"text\": \"outfit\", \"clock\": \"outfit\", \"clockWeight\": 100},\n"
            + "  \"background\": {\"type\": \"video\", \"file\": \"media/heykel.mp4\", \"poster\": \"media/heykel.jpg\",\n"
            + "                 \"focusX\": 0.62, \"focusY\": 0.30, \"scale\": 1.0, \"dim\": 0.15},\n"
            + "  \"cards\": {\"material\": \"glass\", \"radius\": 16},\n"
            + "  \"focus\": {\"effect\": \"glow\", \"color\": \"#F5C995\"},\n"
            + "  \"reflection\": false,\n"
            + "  \"decor\": [{\"file\": \"media/halka.png\", \"zone\": \"stage\", \"blend\": \"screen\", \"opacity\": 0.8}],\n"
            + "  \"slots\": {\"clock\": {\"zone\": \"left-top\", \"style\": \"digital\", \"size\": \"xl\"},\n"
            + "            \"continue\": {\"show\": false}, \"apps\": {\"style\": \"banner\", \"max\": 6}}\n"
            + "}";

    private static ThemePack parse(String json) throws ThemePack.ThemeError {
        return ThemePack.parse(json, f -> true);
    }

    private static void rejects(String json) {
        try {
            parse(json);
            fail("should be rejected: " + json);
        } catch (ThemePack.ThemeError expected) {
            assertNotNull(expected.getMessage());
        }
    }

    @Test public void parsesHeykelExample() throws Exception {
        ThemePack p = parse(HEYKEL);
        assertEquals("heykel", p.id);
        assertEquals("vitrin", p.skeleton);
        assertEquals(0xFFF5C995, p.accent);
        assertEquals(0x99F4F2EE, p.muted);
        assertEquals(0.62f, p.bg.focusX, 1e-6);
        assertEquals("video", p.bg.type);
        assertFalse(p.slot("continue").show);
        assertTrue(p.slot("weather").show);   // absent slot: default
        assertEquals(6, p.slot("apps").max);
        assertFalse(p.reflection);
        assertEquals(1, p.decor.size());
        assertEquals(100, p.clockWeight);
    }

    @Test public void rejectsMissingMedia() {
        try {
            ThemePack.parse(HEYKEL, f -> !f.equals("media/heykel.mp4"));
            fail();
        } catch (ThemePack.ThemeError expected) {
            assertTrue(expected.getMessage().contains("media/heykel.mp4"));
        }
    }

    @Test public void rejectsBadColour() { rejects(HEYKEL.replace("\"#F5C995\"}", "\"orange\"}").replace("\"accent\": \"#F5C995\"", "\"accent\": \"orange\"")); }

    @Test public void rejectsUnknownSkeleton() { rejects(HEYKEL.replace("\"vitrin\"", "\"grid\"")); }

    @Test public void rejectsPathEscape() { rejects(HEYKEL.replace("media/heykel.mp4", "../x.mp4")); }

    @Test public void rejectsBadId() { rejects(HEYKEL.replace("\"id\": \"heykel\"", "\"id\": \"Heykel Tema!\"")); }

    @Test public void rejectsFutureFormat() { rejects(HEYKEL.replace("\"format\": 1", "\"format\": 3")); }

    @Test public void acceptsKokpitSkeleton() throws Exception {
        ThemePack p = parse("{\"format\":1,\"id\":\"kokpit-ex\",\"name\":{\"tr\":\"Test\"},\"skeleton\":\"kokpit\"}");
        assertEquals("kokpit", p.skeleton);
    }

    @Test public void parsesFormat2Features() throws Exception {
        String json = "{\n"
                + "  \"format\": 2, \"id\": \"safak-test\", \"name\": {\"tr\": \"Şafak\", \"en\": \"Daybreak\"},\n"
                + "  \"skeleton\": \"vitrin\",\n"
                + "  \"decor\": [{\"file\": \"media/decor/halo.webp\", \"zone\": \"stage\", \"blend\": \"screen\", \"opacity\": 0.7,\n"
                + "              \"motion\": {\"kind\": \"breathe\", \"speed\": 0.12, \"amplitude\": 0.08, \"phase\": 0.25}}],\n"
                + "  \"icons\": {\"style\": \"line\", \"cornerRadius\": 20, \"strokeWidth\": 1.8, \"fallbackTint\": true,\n"
                + "             \"apps\": {\"com.example.video\": \"media/icons/video.webp\"},\n"
                + "             \"dock\": {\"music\": \"media/icons/dock-music.webp\"}},\n"
                + "  \"particles\": {\"kind\": \"ember\", \"count\": 24, \"sizeMin\": 2, \"sizeMax\": 6, \"speed\": 0.35,\n"
                + "                 \"angle\": -75, \"drift\": 0.3, \"color\": \"#FFB870\", \"color2\": \"#FF7043\", \"sprite\": \"media/decor/spark.webp\"},\n"
                + "  \"transitions\": {\"panel\": \"rise\", \"curve\": \"ease-out-cubic\", \"durationMs\": 280, \"staggerMs\": 26},\n"
                + "  \"micro\": {\"clock\": \"breathe\", \"card\": \"ambient-shimmer\", \"dock\": \"wave-pulse\"}\n"
                + "}";
        ThemePack p = parse(json);
        assertEquals(2, p.format);
        assertEquals("breathe", p.decor.get(0).motion.kind);
        assertEquals(0.08f, p.decor.get(0).motion.amplitude, 1e-6);
        assertNotNull(p.icons);
        assertEquals("line", p.icons.style);
        assertEquals("media/icons/video.webp", p.icons.apps.get("com.example.video"));
        assertNotNull(p.particles);
        assertEquals(24, p.particles.count);
        assertTrue(p.particles.hasColor2);
        assertEquals("rise", p.transitions.panel);
        assertEquals(26, p.transitions.staggerMs);
        assertEquals("wave-pulse", p.micro.dock);
    }

    @Test public void rejectsOutOfBoundsFormat2Fields() {
        String base2 = "{\"format\":2,\"id\":\"v2\",\"name\":{\"tr\":\"V2\"},\"skeleton\":\"vitrin\"";
        rejects(base2 + ",\"particles\":{\"kind\":\"ember\",\"count\":41}}");
        rejects(base2 + ",\"particles\":{\"kind\":\"unknown\",\"count\":10}}");
        rejects(base2 + ",\"decor\":[{\"file\":\"media/d.webp\",\"blend\":\"xor\"}]}");
        rejects(base2 + ",\"decor\":[{\"file\":\"media/d.webp\",\"motion\":{\"kind\":\"drift\",\"amplitude\":0.5}}]}");
        rejects(base2 + ",\"transitions\":{\"panel\":\"wipe\"}}");
        rejects(base2 + ",\"transitions\":{\"staggerMs\":120}}");
        rejects(base2 + ",\"micro\":{\"clock\":\"spin\"}}");
        rejects(base2 + ",\"icons\":{\"apps\":{\"app\":\"media/icons/bad.jpg\"}}}");
        StringBuilder tooManyIcons = new StringBuilder(base2 + ",\"icons\":{\"apps\":{");
        for (int i = 0; i < 49; i++) {
            if (i > 0) tooManyIcons.append(',');
            tooManyIcons.append("\"pkg").append(i).append("\":\"media/icons/i").append(i).append(".webp\"");
        }
        tooManyIcons.append("}}}");
        rejects(tooManyIcons.toString());
    }

    @Test public void rejectsNotJson() { rejects("not json"); }

    @Test public void ignoresUnknownFields() throws Exception {
        assertEquals("heykel", parse(HEYKEL.replace("\"reflection\": false", "\"reflection\": false, \"foo\": 1")).id);
    }

    @Test public void defaultsWhenAbsent() throws Exception {
        ThemePack p = parse("{\"format\":1,\"id\":\"sade\",\"name\":{\"tr\":\"Sade\"},\"skeleton\":\"sakin\"}");
        assertEquals("color", p.bg.type);
        assertEquals("glass", p.material);
        assertEquals("glow", p.focusEffect);
        assertTrue(p.reflection == false);
        assertEquals("Sade", p.nameEn);   // falls back to the Turkish name
        assertTrue(p.slot("clock").show);
    }
}
