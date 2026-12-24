package app.sedir.home;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/** Every built-in pack must parse and find its media in the APK's assets. Run with the module dir as cwd. */
public class BuiltInPacksTest {
    @Test public void allBuiltInPacksAreValid() throws Exception {
        File assets = new File("src/main/assets");
        for (String id : ThemePacks.BUILT_IN) {
            String json = new String(Files.readAllBytes(new File(assets, "themes/" + id + "/theme.json").toPath()), StandardCharsets.UTF_8);
            ThemePack p = ThemePack.parse(json, f -> new File(assets, ThemePacks.builtInPath(id, f)).isFile());
            assertEquals(id, p.id);
            assertEquals(id, "dock", p.slot("bar").style);
            org.junit.Assert.assertFalse(id, p.slot("bar").keys.contains("music"));
            if (!p.slot("bar").keys.isEmpty())
                org.junit.Assert.assertTrue(id, p.slot("bar").keys.contains("settings"));
            for (String key : new String[]{"menu", "theme", "catalog"})
                org.junit.Assert.assertFalse(id + ": " + key, p.slot("bar").keys.contains(key));
        }
    }

    @Test public void everyWallpaperHasPreviewAndBothLabels() throws Exception {
        File assets = new File("src/main/assets");
        String json = new String(Files.readAllBytes(new File(assets, "walls/credits.json").toPath()), StandardCharsets.UTF_8);
        org.json.JSONArray entries = new org.json.JSONArray(json);
        org.junit.Assert.assertTrue(entries.length() > 0);
        for (int i = 0; i < entries.length(); i++) {
            org.json.JSONObject row = entries.getJSONObject(i);
            for (String key : new String[]{"name", "en"})
                org.junit.Assert.assertFalse(row.getString(key).trim().isEmpty());
            for (String folder : new String[]{"thumbs/", "walls/"}) {
                File image = new File(assets, folder + row.getString("file"));
                byte[] bytes = Files.readAllBytes(image.toPath());
                // a real picture: JPEG, or WebP (wallpapers are stored as WebP under their old .jpg names; Android reads the content)
                boolean jpeg = bytes[0] == (byte) 0xff && bytes[1] == (byte) 0xd8;
                boolean webp = new String(bytes, 0, 4, StandardCharsets.US_ASCII).equals("RIFF") && new String(bytes, 8, 4, StandardCharsets.US_ASCII).equals("WEBP");
                org.junit.Assert.assertTrue(image.toString(), bytes.length > 256 && (jpeg || webp));
            }
        }
    }
}
