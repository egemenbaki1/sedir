package app.sedir.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

import org.junit.Test;

public class ThemeZipTest {

    private static void badEntry(String name) {
        try {
            ThemePacks.unzipEntryName(name);
            fail("should reject " + name);
        } catch (ThemePack.ThemeError expected) { }
    }

    @Test public void rejectsEscapingEntries() {
        badEntry("../a");
        badEntry("/etc/x");
        badEntry("media/../../a");
        badEntry("C:\\x");
        badEntry("media\\..\\a");
        badEntry("other/x.png");
    }

    @Test public void acceptsPackEntries() throws Exception {
        assertEquals("media/a.mp4", ThemePacks.unzipEntryName("media/a.mp4"));
        assertEquals("theme.json", ThemePacks.unzipEntryName("theme.json"));
        assertEquals(null, ThemePacks.unzipEntryName("media/"));     // directories are skipped
        assertEquals(null, ThemePacks.unzipEntryName("__MACOSX/x"));  // macOS zip clutter is skipped
    }

    @Test public void sizeLimits() throws Exception {
        ThemePacks.checkSizes(29_000_000, 19_000_000);
        try { ThemePacks.checkSizes(31_000_000, 1); fail(); } catch (ThemePack.ThemeError expected) { }
        try { ThemePacks.checkSizes(29_000_000, 21_000_000); fail(); } catch (ThemePack.ThemeError expected) { }
    }

    @Test public void format2AssetByteLimits() throws Exception {
        java.io.File root = java.nio.file.Files.createTempDirectory("sedir-zip-lim").toFile();
        try {
            java.io.File iconDir = new java.io.File(root, "media/icons");
            iconDir.mkdirs();
            java.io.File okIcon = new java.io.File(iconDir, "ok.webp");
            java.nio.file.Files.write(okIcon.toPath(), new byte[1024]);
            String json = "{\"format\":2,\"id\":\"lim\",\"name\":{\"tr\":\"Lim\"},\"skeleton\":\"vitrin\",\"icons\":{\"apps\":{\"a\":\"media/icons/ok.webp\"}}}";
            ThemePack p = ThemePack.parse(json, f -> new java.io.File(root, f).isFile());
            ThemePacks.checkMediaSizes(root, p);

            java.nio.file.Files.write(okIcon.toPath(), new byte[(int) ThemePack.MAX_ICON_BYTES + 1]);
            try { ThemePacks.checkMediaSizes(root, p); fail(); } catch (ThemePack.ThemeError expected) { }
        } finally {
            okDelete(root);
        }
    }

    private static void okDelete(java.io.File f) {
        java.io.File[] cs = f.listFiles();
        if (cs != null) for (java.io.File c : cs) okDelete(c);
        f.delete();
    }
}
