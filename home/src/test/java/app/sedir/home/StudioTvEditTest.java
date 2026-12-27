package app.sedir.home;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import org.json.JSONObject;
import org.junit.*;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

/** Studio on the TV: a legacy design opens with its real values, and saving keeps the photo and validates first. */
public class StudioTvEditTest {
    @Rule public TemporaryFolder tmp = new TemporaryFolder();

    @Test public void legacyDesignOpensWithItsRealLayout() throws Exception {
        String json = "{\"format\":1,\"id\":\"studio-a\",\"name\":\"A\",\"skeleton\":\"vitrin\",\"studio\":{\"x\":50,\"y\":40,\"size\":142,\"ink\":\"#ffcc66\",\"edge\":\"left\"},"
                + "\"fonts\":{\"clock\":\"playfair\",\"clockWeight\":600}}";
        ThemePack p = ThemePack.parse(json, f -> false);
        JSONObject t = StudioEditor.normalise(p, new JSONObject(json));
        JSONObject s = t.getJSONObject("studio");
        assertEquals(Math.round(522 + 8.76f * 50), s.getJSONObject("clock").getInt("x"));
        assertEquals(44, s.getJSONObject("dock").getInt("margin"));
        assertEquals("left", s.getJSONObject("dock").getString("edge"));
        assertEquals("playfair", t.getJSONObject("fonts").getString("clock"));
        assertEquals(600, t.getJSONObject("fonts").getInt("clockWeight"));
        // Re-parsing the normalised design draws exactly the same screen.
        ThemePack q = ThemePack.parse(t.toString(), f -> false);
        assertEquals(p.studio.clockX, q.studio.clockX, 1f);
        assertEquals(p.studio.dateY, q.studio.dateY, 1f);
        assertEquals(p.studio.dockGap, q.studio.dockGap);
    }

    @Test public void theYouTubeWindowKeepsItsPlaceOrFindsOne() throws Exception {
        String base = "{\"format\":1,\"id\":\"studio-b\",\"name\":\"B\",\"skeleton\":\"vitrin\",\"studio\":{\"size\":142%s}}";
        ThemePack auto = ThemePack.parse(String.format(base, ""), f -> false);
        assertTrue(auto.studio.tubeShow);
        assertEquals(-1f, auto.studio.tubeX, 0f);   // no place yet: the emptiest corner
        assertFalse(StudioEditor.normalise(auto, new JSONObject(String.format(base, ""))).getJSONObject("studio").getJSONObject("youtube").has("x"));
        String placed = String.format(base, ",\"youtube\":{\"show\":false,\"x\":1700,\"y\":40}");
        ThemePack p = ThemePack.parse(placed, f -> false);
        assertFalse(p.studio.tubeShow);
        assertEquals(1920 - HomeTube.W, p.studio.tubeX, 0f);   // kept whole on the screen
        assertEquals(40f, p.studio.tubeY, 0f);
        JSONObject y = StudioEditor.normalise(p, new JSONObject(placed)).getJSONObject("studio").getJSONObject("youtube");
        assertEquals(1920 - HomeTube.W, y.getInt("x"));
        assertFalse(y.getBoolean("show"));
    }

    @Test public void fontsAreListedAToZ() throws Exception {
        org.json.JSONArray in = new org.json.JSONArray(new String(Files.readAllBytes(new File("src/main/assets/fonts/catalog.json").toPath()), StandardCharsets.UTF_8));
        org.json.JSONArray out = StudioEditor.sorted(in);
        assertEquals(in.length(), out.length());
        java.text.Collator by = java.text.Collator.getInstance(new java.util.Locale("tr"));
        for (int i = 1; i < out.length(); i++)
            assertTrue(by.compare(out.getJSONObject(i - 1).getString("name"), out.getJSONObject(i).getString("name")) <= 0);
    }

    @Test public void olderPacksKeepTheirPlaceWhenOpenedForEditing() throws Exception {
        String json = "{\"format\":1,\"id\":\"studio-a\",\"name\":\"A\",\"skeleton\":\"vitrin\",\"studio\":{\"x\":50,\"y\":40}}";
        ThemePack p = ThemePack.parse(json, f -> false);
        assertFalse(p.studio.glyphTop);
        JSONObject t = StudioEditor.normalise(p, new JSONObject(json), 30, 8);
        assertEquals(Math.round(p.studio.clockY + 30), t.getJSONObject("studio").getJSONObject("clock").getInt("y"));
        assertEquals(Math.round(p.studio.dateY + 8), t.getJSONObject("studio").getJSONObject("date").getInt("y"));
        assertTrue(ThemePack.parse(t.toString(), f -> false).studio.glyphTop);
    }

    @Test public void blankDesignIsAValidStudioTheme() throws Exception {
        ThemePack p = ThemePack.parse(StudioEditor.blank("studio-tv-1", "Stüdyom").toString(), f -> false);
        assertNotNull(p.studio);
        assertEquals("studio-tv-1", p.id);
    }

    @Test public void savingKeepsThePhotoAndRejectsBadDesigns() throws Exception {
        File themes = tmp.newFolder("themes"), own = new File(themes, "studio-a");
        new File(own, "media").mkdirs();
        Files.write(new File(own, "media/photo.jpg").toPath(), new byte[]{1, 2, 3});
        String json = "{\"format\":1,\"id\":\"studio-a\",\"name\":\"A\",\"skeleton\":\"vitrin\",\"studio\":{\"clock\":{\"x\":0,\"y\":0,\"size\":640,\"align\":\"left\"}},"
                + "\"background\":{\"type\":\"photos\",\"files\":[\"media/photo.jpg\"]}}";
        ThemePack p = ThemePacks.saveStudio(themes, json, own);
        assertEquals(640, p.studio.size);
        assertTrue(new File(own, "media/photo.jpg").isFile());
        assertEquals(json, new String(Files.readAllBytes(new File(own, "theme.json").toPath()), StandardCharsets.UTF_8));

        try { ThemePacks.saveStudio(themes, json.replace("vitrin\",\"studio\"", "vitrin\",\"x\""), own); fail(); }
        catch (ThemePack.ThemeError expected) { }
        assertEquals(json, new String(Files.readAllBytes(new File(own, "theme.json").toPath()), StandardCharsets.UTF_8));

        try { ThemePacks.saveStudio(themes, json.replace("studio-a", "heykel"), null); fail(); }
        catch (ThemePack.ThemeError expected) { }
        assertFalse(new File(themes, "heykel").exists());

        ThemePack fresh = ThemePacks.saveStudio(themes, json.replace("studio-a", "studio-tv-9").replace("photos", "color"), null);
        assertTrue(new File(themes, "studio-tv-9/theme.json").isFile());
        assertNotNull(fresh.studio);
    }

    @Test public void newWidgetStaysClearOfTheYouTubeWindow() {
        assertArrayEquals(new int[]{1340, 140}, StudioEditor.widgetSpot(null, 520, 240, 1340, 140));   // no window: where it is
        assertArrayEquals(new int[]{60, 140}, StudioEditor.widgetSpot(new int[]{1304, 52}, 520, 240, 1340, 140));   // window top right
        assertArrayEquals(new int[]{1340, 140}, StudioEditor.widgetSpot(new int[]{56, 52}, 520, 240, 1340, 140));   // window top left
    }

    @Test public void widgetLayerReadsAndKeepsOnScreen() throws Exception {
        JSONObject st = new JSONObject().put("widget", new JSONObject().put("show", true).put("x", 1800).put("y", 1000).put("w", 600).put("h", 50));
        ThemePack.Studio s = new ThemePack.Studio(st, n -> false);
        assertTrue(s.widgetShow);
        assertEquals(600, s.widgetW);
        assertEquals(ThemePack.Studio.WIDGET_MIN_H, s.widgetH);
        assertTrue(s.widgetX + s.widgetW <= 1920 && s.widgetY + s.widgetH <= 1080);
        assertFalse(new ThemePack.Studio(new JSONObject(), n -> false).widgetShow);   // off unless turned on
    }
}
