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

    @Test public void sizeAndEntryLimits() throws Exception {
        ThemePacks.checkSizes(29_000_000, 19_000_000);
        try { ThemePacks.checkSizes(31_000_000, 1); fail(); } catch (ThemePack.ThemeError expected) { }
        try { ThemePacks.checkSizes(29_000_000, 21_000_000); fail(); } catch (ThemePack.ThemeError expected) { }
        ThemePacks.checkEntryCount(512);
        try { ThemePacks.checkEntryCount(513); fail(); } catch (ThemePack.ThemeError expected) { }
    }

    @Test public void decodesPngAndWebpHeadersWithoutAndroidBitmap() throws Exception {
        int[] png = ThemeMedia.imageDimensions(new java.io.ByteArrayInputStream(pngBytes(256, 256, 0)));
        assertEquals(256, png[0]);
        assertEquals(256, png[1]);
        int[] vp8 = ThemeMedia.imageDimensions(new java.io.ByteArrayInputStream(webpVp8(1920, 1080, 0)));
        assertEquals(1920, vp8[0]);
        assertEquals(1080, vp8[1]);
        int[] vp8l = ThemeMedia.imageDimensions(new java.io.ByteArrayInputStream(webpVp8L(64, 64, 0)));
        assertEquals(64, vp8l[0]);
        assertEquals(64, vp8l[1]);
        int[] vp8x = ThemeMedia.imageDimensions(new java.io.ByteArrayInputStream(webpVp8X(192, 192, 0)));
        assertEquals(192, vp8x[0]);
        assertEquals(192, vp8x[1]);
        int[] jpg = ThemeMedia.imageDimensions(new java.io.ByteArrayInputStream(jpegBytes(800, 600)));
        assertEquals(800, jpg[0]);
        assertEquals(600, jpg[1]);
    }

    @Test public void corruptOrShortHeadersReturnNullSafely() throws Exception {
        assertEquals(null, ThemeMedia.imageDimensions(new java.io.ByteArrayInputStream(new byte[0])));
        assertEquals(null, ThemeMedia.imageDimensions(new java.io.ByteArrayInputStream(new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xC0})));
        byte[] badFf = new byte[128];
        badFf[0] = (byte) 0xFF; badFf[1] = (byte) 0xD8;
        for (int i = 2; i < badFf.length; i++) badFf[i] = (byte) 0xFF;
        assertEquals(null, ThemeMedia.imageDimensions(new java.io.ByteArrayInputStream(badFf)));
        assertEquals(null, ThemeMedia.imageDimensions(new java.io.ByteArrayInputStream(new byte[]{'G','I','F','8','9','a',1,0,1,0})));
    }

    @Test public void format1AllowsLargeDecorAndFormat2EnforcesByteAndPixelBounds() throws Exception {
        java.io.File root = java.nio.file.Files.createTempDirectory("sedir-zip-lim").toFile();
        try {
            new java.io.File(root, "media/icons").mkdirs();
            new java.io.File(root, "media/decor").mkdirs();

            // Format 1 keeps existing behavior even with decor > 1.5 MB.
            java.io.File f1Decor = new java.io.File(root, "media/decor/big1.png");
            java.nio.file.Files.write(f1Decor.toPath(), pngBytes(2400, 1600, 1_600_000));
            ThemePack f1 = ThemePack.parse("{\"format\":1,\"id\":\"f1\",\"name\":{\"tr\":\"F1\"},\"skeleton\":\"vitrin\",\"decor\":[{\"file\":\"media/decor/big1.png\"}]}",
                    f -> new java.io.File(root, f).isFile(), false);
            ThemePacks.checkMediaAssets(root, f1);

            // Format 2 passes at exact bounds (icon 256x256 & 128 KB, sprite 64x64, decor 1920x1080 & 1.5 MB).
            java.io.File okIcon = new java.io.File(root, "media/icons/ok.webp");
            java.io.File okSprite = new java.io.File(root, "media/decor/sprite.webp");
            java.io.File okDecor = new java.io.File(root, "media/decor/ok.png");
            java.nio.file.Files.write(okIcon.toPath(), webpVp8X(256, 256, (int) ThemePack.MAX_ICON_BYTES));
            java.nio.file.Files.write(okSprite.toPath(), webpVp8L(64, 64, 512));
            java.nio.file.Files.write(okDecor.toPath(), pngBytes(1920, 1080, (int) ThemePack.MAX_DECOR_BYTES));

            String f2Json = "{\"format\":2,\"id\":\"lim\",\"name\":{\"tr\":\"Lim\"},\"skeleton\":\"vitrin\","
                    + "\"decor\":[{\"file\":\"media/decor/ok.png\"}],"
                    + "\"icons\":{\"apps\":{\"a\":\"media/icons/ok.webp\"}},"
                    + "\"particles\":{\"kind\":\"ember\",\"count\":10,\"sprite\":\"media/decor/sprite.webp\"}}";
            ThemePack p = ThemePack.parse(f2Json, f -> new java.io.File(root, f).isFile(), true);
            ThemePacks.checkMediaAssets(root, p);

            // Icon byte overflow
            java.nio.file.Files.write(okIcon.toPath(), webpVp8X(256, 256, (int) ThemePack.MAX_ICON_BYTES + 1));
            assertRejectsAsset(root, p, "icons.apps.a");
            // Icon pixel overflow (257x256)
            java.nio.file.Files.write(okIcon.toPath(), webpVp8X(257, 256, 512));
            assertRejectsAsset(root, p, "icons.apps.a");
            java.nio.file.Files.write(okIcon.toPath(), webpVp8X(256, 256, 512));

            // Sprite pixel overflow (65x64) and byte overflow
            java.nio.file.Files.write(okSprite.toPath(), webpVp8L(65, 64, 512));
            assertRejectsAsset(root, p, "particles.sprite");
            java.nio.file.Files.write(okSprite.toPath(), webpVp8L(64, 64, (int) ThemePack.MAX_ICON_BYTES + 1));
            assertRejectsAsset(root, p, "particles.sprite");
            java.nio.file.Files.write(okSprite.toPath(), webpVp8L(64, 64, 512));

            // Decor pixel overflow (1921x1080) and byte overflow
            java.nio.file.Files.write(okDecor.toPath(), pngBytes(1921, 1080, 512));
            assertRejectsAsset(root, p, "decor[0].file");
            java.nio.file.Files.write(okDecor.toPath(), pngBytes(1920, 1080, (int) ThemePack.MAX_DECOR_BYTES + 1));
            assertRejectsAsset(root, p, "decor[0].file");
        } finally {
            okDelete(root);
        }
    }

    private static void assertRejectsAsset(java.io.File root, ThemePack p, String expectedField) {
        try {
            ThemePacks.checkMediaAssets(root, p);
            fail("expected rejection for " + expectedField);
        } catch (ThemePack.ThemeError expected) {
            org.junit.Assert.assertTrue(expected.getMessage() + " should mention " + expectedField,
                    expected.getMessage().contains(expectedField));
        }
    }

    private static byte[] pngBytes(int w, int h, int totalLen) {
        byte[] b = new byte[Math.max(24, totalLen)];
        byte[] hdr = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13, 'I', 'H', 'D', 'R'};
        System.arraycopy(hdr, 0, b, 0, hdr.length);
        b[16] = (byte) (w >>> 24); b[17] = (byte) (w >>> 16); b[18] = (byte) (w >>> 8); b[19] = (byte) w;
        b[20] = (byte) (h >>> 24); b[21] = (byte) (h >>> 16); b[22] = (byte) (h >>> 8); b[23] = (byte) h;
        return b;
    }

    private static byte[] webpVp8(int w, int h, int totalLen) {
        byte[] b = new byte[Math.max(30, totalLen)];
        System.arraycopy(new byte[]{'R','I','F','F',0,0,0,0,'W','E','B','P','V','P','8',' '}, 0, b, 0, 16);
        b[23] = (byte) 0x9D; b[24] = 0x01; b[25] = 0x2A;
        b[26] = (byte) w; b[27] = (byte) ((w >>> 8) & 0x3F);
        b[28] = (byte) h; b[29] = (byte) ((h >>> 8) & 0x3F);
        return b;
    }

    private static byte[] webpVp8L(int w, int h, int totalLen) {
        byte[] b = new byte[Math.max(25, totalLen)];
        System.arraycopy(new byte[]{'R','I','F','F',0,0,0,0,'W','E','B','P','V','P','8','L'}, 0, b, 0, 16);
        b[20] = 0x2F;
        int bits = ((w - 1) & 0x3FFF) | (((h - 1) & 0x3FFF) << 14);
        b[21] = (byte) bits; b[22] = (byte) (bits >>> 8); b[23] = (byte) (bits >>> 16); b[24] = (byte) (bits >>> 24);
        return b;
    }

    private static byte[] webpVp8X(int w, int h, int totalLen) {
        byte[] b = new byte[Math.max(30, totalLen)];
        System.arraycopy(new byte[]{'R','I','F','F',0,0,0,0,'W','E','B','P','V','P','8','X'}, 0, b, 0, 16);
        int wm = w - 1, hm = h - 1;
        b[24] = (byte) wm; b[25] = (byte) (wm >>> 8); b[26] = (byte) (wm >>> 16);
        b[27] = (byte) hm; b[28] = (byte) (hm >>> 8); b[29] = (byte) (hm >>> 16);
        return b;
    }

    private static byte[] jpegBytes(int w, int h) {
        return new byte[]{
            (byte) 0xFF, (byte) 0xD8,
            (byte) 0xFF, (byte) 0xE0, 0x00, 0x04, 0x00, 0x00,
            (byte) 0xFF, (byte) 0xC0, 0x00, 0x0B, 0x08,
            (byte) (h >>> 8), (byte) h, (byte) (w >>> 8), (byte) w,
            0x03, 0x01, 0x11, 0x00
        };
    }

    private static void okDelete(java.io.File f) {
        java.io.File[] cs = f.listFiles();
        if (cs != null) for (java.io.File c : cs) okDelete(c);
        f.delete();
    }
}
