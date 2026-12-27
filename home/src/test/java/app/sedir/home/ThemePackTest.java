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
        return ThemePack.parse(json, f -> true, true);
    }

    private static String rejectField(String json, String expectedField) {
        try {
            parse(json);
            fail("should be rejected: " + json);
            return "";
        } catch (ThemePack.ThemeError expected) {
            assertNotNull(expected.getMessage());
            assertTrue("Expected error naming \"" + expectedField + "\" but got: " + expected.getMessage(),
                    expected.getMessage().contains(expectedField));
            return expected.getMessage();
        }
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

    @Test public void rejectsMissingFormatExplicitly() {
        String msg = rejectField("{\"id\":\"nofmt\",\"name\":{\"tr\":\"No\"},\"skeleton\":\"sakin\"}", "format is missing");
        assertFalse(msg.contains("-1"));
    }

    @Test public void format2ParsesWithRuntimeEnabled() throws Exception {
        assertTrue(ThemePack.FORMAT_2_RUNTIME);
        ThemePack p = ThemePack.parse("{\"format\":2,\"id\":\"v2\",\"name\":{\"tr\":\"V2\"},\"skeleton\":\"vitrin\"}", f -> true);
        assertEquals(2, p.format);
    }

    @Test public void format2ParsesSurfaceTextures() throws Exception {
        String json = "{\"format\":2,\"id\":\"materials\",\"name\":{\"tr\":\"Doku\",\"en\":\"Texture\"},"
                + "\"skeleton\":\"vitrin\",\"cards\":{\"texture\":\"media/tile.webp\",\"dockTexture\":\"media/key.png\"}}";
        ThemePack p = ThemePack.parse(json, f -> true);
        assertEquals("media/tile.webp", p.tileTexture);
        assertEquals("media/key.png", p.dockTexture);
        rejects(json.replace("media/tile.webp", "media/tile.mp4"));
        rejects(json.replace("media/key.png", "media/../key.png"));
    }

    @Test public void acceptsKokpitSkeleton() throws Exception {
        ThemePack p = parse("{\"format\":1,\"id\":\"kokpit-ex\",\"name\":{\"tr\":\"Test\"},\"skeleton\":\"kokpit\"}");
        assertEquals("kokpit", p.skeleton);
    }

    @Test public void acceptsUfukSkeletonWithItsDock() throws Exception {
        ThemePack p = parse("{\"format\":1,\"id\":\"ufuk-ex\",\"name\":{\"tr\":\"Test\"},\"skeleton\":\"ufuk\","
                + "\"slots\":{\"bar\":{\"style\":\"dock\",\"keys\":[\"dim\",\"|\",\"wall\",\"settings\"]},\"apps\":{\"max\":5}}}");
        assertEquals("ufuk", p.skeleton);
        assertEquals(java.util.Arrays.asList("dim", "|", "wall", "settings"), p.slot("bar").keys);
        assertEquals("dock", Skeletons.defaultBar("ufuk"));
        assertEquals("center", Skeletons.zoneOf(p, "clock"));
        assertEquals(667, Skeletons.zone("ufuk", "sky")[3]);
    }

    @Test public void acceptsDepoSkeletonWithItsFusebox() throws Exception {
        ThemePack p = parse("{\"format\":1,\"id\":\"depo-ex\",\"name\":{\"tr\":\"Test\"},\"skeleton\":\"depo\","
                + "\"slots\":{\"bar\":{\"style\":\"dock\",\"keys\":[\"dim\",\"sleep\",\"|\",\"wall\"]},\"apps\":{\"max\":4}}}");
        assertEquals("depo", p.skeleton);
        assertEquals(java.util.Arrays.asList("dim", "sleep", "|", "wall"), p.slot("bar").keys);
        assertEquals("dock", Skeletons.defaultBar("depo"));
        assertEquals("wall", Skeletons.zoneOf(p, "clock"));
        assertEquals("stage", Skeletons.zoneOf(p, "apps"));
        assertEquals(372, Skeletons.zone("depo", "wall")[3]);   // the rail hangs under the wall band
        assertEquals(902, Skeletons.zone("depo", "dock")[1]);
    }

    @Test public void acceptsAnadoluSkeletonWithItsKilimDock() throws Exception {
        ThemePack p = parse("{\"format\":1,\"id\":\"anadolu-ex\",\"name\":{\"tr\":\"Test\"},\"skeleton\":\"anadolu\","
                + "\"fonts\":{\"text\":\"fraunces\"},"
                + "\"slots\":{\"bar\":{\"style\":\"dock\",\"keys\":[\"dim\",\"sleep\",\"|\",\"wall\"]},\"apps\":{\"max\":4}}}");
        assertEquals("anadolu", p.skeleton);
        assertEquals("fraunces", p.textFont);
        assertEquals("dock", Skeletons.defaultBar("anadolu"));
        assertEquals("wall", Skeletons.zoneOf(p, "clock"));
        assertEquals("wall", Skeletons.zoneOf(p, "music"));
        assertEquals("string", Skeletons.zoneOf(p, "apps"));
        assertEquals(828, Skeletons.zone("anadolu", "dock")[1]);   // the kilim band starts under the names
    }

    @Test public void acceptsCazSkeletonWithItsPiano() throws Exception {
        ThemePack p = parse("{\"format\":1,\"id\":\"caz-ex\",\"name\":{\"tr\":\"Test\"},\"skeleton\":\"caz\","
                + "\"slots\":{\"bar\":{\"style\":\"dock\",\"keys\":[\"dim\",\"sleep\",\"|\",\"wall\"]},\"apps\":{\"max\":4}}}");
        assertEquals("caz", p.skeleton);
        assertEquals(java.util.Arrays.asList("dim", "sleep", "|", "wall"), p.slot("bar").keys);
        assertEquals("dock", Skeletons.defaultBar("caz"));
        assertEquals("stage", Skeletons.zoneOf(p, "clock"));
        assertEquals("apps", Skeletons.zoneOf(p, "apps"));
        assertEquals(646, Skeletons.zone("caz", "apps")[1]);   // the bells stand just under the stage lip
        assertEquals(920, Skeletons.zone("caz", "dock")[1]);
    }

    @Test public void acceptsPikapSkeletonWithItsPads() throws Exception {
        ThemePack p = parse("{\"format\":1,\"id\":\"pikap-ex\",\"name\":{\"tr\":\"Test\"},\"skeleton\":\"pikap\","
                + "\"slots\":{\"bar\":{\"style\":\"dock\",\"keys\":[\"dim\",\"|\",\"wall\"]},\"apps\":{\"max\":4}}}");
        assertEquals("pikap", p.skeleton);
        assertEquals("dock", Skeletons.defaultBar("pikap"));
        assertEquals("crate", Skeletons.zoneOf(p, "apps"));
        assertEquals("deck", Skeletons.zoneOf(p, "music"));
        assertEquals(1180, Skeletons.zone("pikap", "crate")[2]);
        assertEquals(1316, Skeletons.zone("pikap", "deck")[0]);
    }

    @Test public void acceptsKasetSkeletonWithItsZones() throws Exception {
        ThemePack p = parse("{\"format\":1,\"id\":\"kaset-ex\",\"name\":{\"tr\":\"Test\"},\"skeleton\":\"kaset\","
                + "\"slots\":{\"bar\":{\"style\":\"dock\",\"keys\":[\"dim\",\"|\",\"wall\"]},\"apps\":{\"max\":4}}}");
        assertEquals("kaset", p.skeleton);
        assertEquals("dock", Skeletons.defaultBar("kaset"));
        assertEquals("shelf", Skeletons.zoneOf(p, "apps"));
        assertEquals("boombox", Skeletons.zoneOf(p, "clock"));
        assertEquals("boombox", Skeletons.zoneOf(p, "music"));
        assertEquals(466, Skeletons.zone("kaset", "boombox")[3]);
        assertEquals(884, Skeletons.zone("kaset", "dock")[1]);
    }

    @Test public void acceptsLazerSkeletonWithItsZones() throws Exception {
        ThemePack p = parse("{\"format\":1,\"id\":\"lazer-ex\",\"name\":{\"tr\":\"Test\"},\"skeleton\":\"lazer\","
                + "\"slots\":{\"bar\":{\"style\":\"dock\",\"keys\":[\"dim\",\"|\",\"wall\",\"settings\"]},\"apps\":{\"max\":4}}}");
        assertEquals("lazer", p.skeleton);
        assertEquals("dock", Skeletons.defaultBar("lazer"));
        assertEquals("center", Skeletons.zoneOf(p, "clock"));
        assertEquals("music", Skeletons.zoneOf(p, "music"));
        assertEquals("weather", Skeletons.zoneOf(p, "weather"));
        assertEquals("apps", Skeletons.zoneOf(p, "apps"));
        assertEquals(648, Skeletons.zone("lazer", "apps")[1]);
        assertEquals(906, Skeletons.zone("lazer", "dock")[1]);
    }

    @Test public void acceptsDiskoSkeletonWithItsDanceFloor() throws Exception {
        ThemePack p = parse("{\"format\":1,\"id\":\"disko-ex\",\"name\":{\"tr\":\"Test\"},\"skeleton\":\"disko\","
                + "\"slots\":{\"bar\":{\"style\":\"dock\",\"keys\":[\"dim\",\"sleep\",\"|\",\"wall\"]},\"apps\":{\"max\":4}}}");
        assertEquals("disko", p.skeleton);
        assertEquals("dock", Skeletons.defaultBar("disko"));
        assertEquals("wall", Skeletons.zoneOf(p, "clock"));
        assertEquals("wall", Skeletons.zoneOf(p, "music"));
        assertEquals("floor", Skeletons.zoneOf(p, "apps"));
        assertEquals(566, Skeletons.zone("disko", "floor")[1]);   // the chrome skirting where the velvet meets the floor
        assertEquals(905, Skeletons.zone("disko", "dock")[1]);    // the chrome lip of the step
    }

    @Test public void acceptsModulerSkeletonWithItsDock() throws Exception {
        ThemePack p = parse("{\"format\":1,\"id\":\"moduler-ex\",\"name\":{\"tr\":\"Test\"},\"skeleton\":\"moduler\","
                + "\"slots\":{\"bar\":{\"style\":\"dock\",\"keys\":[\"dim\",\"sleep\",\"|\",\"alarm\",\"|\",\"wall\",\"settings\"]},\"apps\":{\"max\":4}}}");
        assertEquals("moduler", p.skeleton);
        assertEquals(java.util.Arrays.asList("dim", "sleep", "|", "alarm", "|", "wall", "settings"), p.slot("bar").keys);
        assertEquals("dock", Skeletons.defaultBar("moduler"));
        assertEquals("apps", Skeletons.zoneOf(p, "apps"));
        assertEquals(424, Skeletons.zone("moduler", "apps")[1]);
    }

    @Test public void acceptsFlyerSkeletonWithItsDock() throws Exception {
        ThemePack p = parse("{\"format\":1,\"id\":\"flyer-ex\",\"name\":{\"tr\":\"Test\"},\"skeleton\":\"flyer\","
                + "\"slots\":{\"bar\":{\"style\":\"dock\",\"keys\":[\"dim\",\"|\",\"wall\",\"settings\"]},\"apps\":{\"max\":4}}}");
        assertEquals("flyer", p.skeleton);
        assertEquals(java.util.Arrays.asList("dim", "|", "wall", "settings"), p.slot("bar").keys);
        assertEquals("dock", Skeletons.defaultBar("flyer"));
        assertEquals("apps", Skeletons.zoneOf(p, "apps"));
        assertEquals(1080 - 930, Skeletons.zone("flyer", "band")[3]);
    }

    @Test public void acceptsReaktorSkeletonWithItsZones() throws Exception {
        ThemePack p = parse("{\"format\":1,\"id\":\"reaktor-ex\",\"name\":{\"tr\":\"Test\"},\"skeleton\":\"reaktor\","
                + "\"slots\":{\"bar\":{\"style\":\"dock\",\"keys\":[\"dim\",\"|\",\"wall\",\"settings\"]},\"apps\":{\"max\":4}}}");
        assertEquals("reaktor", p.skeleton);
        assertEquals("dock", Skeletons.defaultBar("reaktor"));
        assertEquals("top", Skeletons.zoneOf(p, "clock"));
        assertEquals("apps", Skeletons.zoneOf(p, "apps"));
        assertEquals(672, Skeletons.zone("reaktor", "apps")[1]);
    }

    @Test public void format1CapsDecorAndIgnoresV2Blocks() throws Exception {
        StringBuilder sb = new StringBuilder("{\"format\":1,\"id\":\"f1\",\"name\":{\"tr\":\"F1\"},\"skeleton\":\"vitrin\",");
        sb.append("\"decor\":[");
        for (int i = 0; i < 5; i++) {
            if (i > 0) sb.append(',');
            sb.append("{\"file\":\"media/d").append(i).append(".png\",\"blend\":\"weird\"}");
        }
        sb.append("],\"particles\":{\"count\":999},\"icons\":\"bad\",\"transitions\":{\"panel\":\"invalid\"},\"micro\":{\"clock\":\"bad\"}}");
        ThemePack p = ThemePack.parse(sb.toString(), f -> true);
        assertEquals(4, p.decor.size());
        assertEquals(null, p.particles);
        assertEquals(null, p.icons);
    }

    @Test public void parsesFormat2Features() throws Exception {
        String json = "{\n"
                + "  \"format\": 2, \"id\": \"safak-test\", \"name\": {\"tr\": \"Şafak\", \"en\": \"Daybreak\"},\n"
                + "  \"skeleton\": \"vitrin\",\n"
                + "  \"decor\": [{\"file\": \"media/decor/halo.webp\", \"zone\": \"stage\", \"blend\": \"screen\", \"opacity\": 0.7,\n"
                + "              \"motion\": {\"kind\": \"breathe\", \"speed\": 0.12, \"amplitude\": 0.08, \"phase\": 0.25}},\n"
                + "             {\"file\": \"media/decor/para.webp\", \"motion\": {\"kind\": \"parallax\", \"speed\": 0.0}},\n"
                + "             {\"file\": \"media/decor/rot.webp\", \"motion\": {\"kind\": \"rotate\"}}],\n"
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
        assertEquals(0.0f, p.decor.get(1).motion.speed, 1e-6);
        assertEquals(12.0f, p.decor.get(2).motion.amplitude, 1e-6);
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

    @Test public void enforcesExactFormat2BoundariesAndFieldNames() throws Exception {
        String base2 = "{\"format\":2,\"id\":\"v2\",\"name\":{\"tr\":\"V2\"},\"skeleton\":\"vitrin\"";

        assertEquals(40, parse(base2 + ",\"particles\":{\"kind\":\"ember\",\"count\":40}}").particles.count);
        rejectField(base2 + ",\"particles\":{\"kind\":\"ember\",\"count\":41}}", "particles.count");
        rejectField(base2 + ",\"particles\":{\"kind\":\"ember\",\"count\":40.9}}", "particles.count");
        rejectField(base2 + ",\"particles\":{\"kind\":\"ember\",\"count\":9999999999}}", "particles.count");
        rejectField(base2 + ",\"particles\":{\"kind\":\"unknown\",\"count\":10}}", "particles.kind");
        rejectField(base2 + ",\"particles\":{\"color\":\"orange\"}}", "particles.color");

        assertEquals(600, parse(base2 + ",\"transitions\":{\"durationMs\":600,\"staggerMs\":80}}").transitions.durationMs);
        rejectField(base2 + ",\"transitions\":{\"durationMs\":601}}", "transitions.durationMs");
        rejectField(base2 + ",\"transitions\":{\"staggerMs\":81}}", "transitions.staggerMs");
        rejectField(base2 + ",\"transitions\":{\"panel\":\"wipe\"}}", "transitions.panel");

        StringBuilder dec4 = new StringBuilder(base2 + ",\"decor\":[");
        for (int i = 0; i < 4; i++) {
            if (i > 0) dec4.append(',');
            dec4.append("{\"file\":\"media/d").append(i).append(".webp\"}");
        }
        assertEquals(4, parse(dec4 + "]}").decor.size());
        rejectField(dec4 + ",{\"file\":\"media/d4.webp\"}]}", "decor");
        rejectField(base2 + ",\"decor\":[{\"file\":\"media/d.webp\",\"blend\":\"xor\"}]}", "decor[0].blend");
        rejectField(base2 + ",\"decor\":[{\"file\":\"media/d.webp\",\"motion\":{\"kind\":\"drift\",\"amplitude\":0.5}}]}", "decor[0].motion.amplitude");
        rejectField(base2 + ",\"micro\":{\"clock\":\"spin\"}}", "micro.clock");

        StringBuilder icons48 = new StringBuilder(base2 + ",\"icons\":{\"apps\":{");
        for (int i = 0; i < 48; i++) {
            if (i > 0) icons48.append(',');
            icons48.append("\"pkg").append(i).append("\":\"media/icons/i").append(i).append(".webp\"");
        }
        assertEquals(48, parse(icons48 + "}}}").icons.apps.size());
        rejectField(icons48 + ",\"pkg48\":\"media/icons/i48.webp\"}}}", "icons");
        rejectField(base2 + ",\"icons\":{\"apps\":[]}}", "icons.apps");
        rejectField(base2 + ",\"icons\":{\"dock\":[]}}", "icons.dock");
        rejectField(base2 + ",\"icons\":{\"dock\":{\"bogus\":\"media/icons/b.webp\"}}}", "icons.dock");
        rejectField(base2 + ",\"icons\":{\"apps\":{\"app\":\"media/icons/bad.jpg\"}}}", "icons.apps.app");
    }

    @Test public void rejectsNotJson() { rejects("not json"); }

    @Test public void ignoresUnknownFields() throws Exception {
        assertEquals("heykel", parse(HEYKEL.replace("\"reflection\": false", "\"reflection\": false, \"foo\": 1")).id);
    }

    @Test public void acceptsArtworkAnimatedSkeletons() throws Exception {
        for (String id : new String[]{"reaktor", "fragman", "teras", "moai", "tekillik"}) {
            ThemePack p = parse("{\"format\":1,\"id\":\"" + id + "\",\"name\":{\"tr\":\"" + id + "\"},\"skeleton\":\"" + id + "\","
                    + "\"slots\":{\"bar\":{\"style\":\"dock\",\"keys\":[\"dim\",\"|\",\"wall\",\"settings\"]},\"apps\":{\"max\":4}}}");
            assertEquals(id, p.skeleton);
            assertEquals("dock", Skeletons.defaultBar(id));
            assertEquals("top", Skeletons.zoneOf(p, "clock"));
            assertEquals("apps", Skeletons.zoneOf(p, "apps"));
            assertNotNull(Skeletons.zone(id, "dock"));
        }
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
