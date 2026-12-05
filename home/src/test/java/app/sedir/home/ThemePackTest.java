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

    @Test public void rejectsFutureFormat() { rejects(HEYKEL.replace("\"format\": 1", "\"format\": 2")); }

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
