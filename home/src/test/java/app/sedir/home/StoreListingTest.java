package app.sedir.home;

import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import org.junit.Test;

/** Play listing texts under fastlane/: both languages have them, within Play's limits. */
public class StoreListingTest {
    private static final String[] LANGS = {"tr-TR", "en-US"};

    private static File root() {
        File f = new File("").getAbsoluteFile();
        while (f != null && !new File(f, "fastlane").isDirectory()) f = f.getParentFile();
        assertTrue("fastlane folder", f != null);
        return f;
    }

    private static String read(File f) throws Exception {
        assertTrue("missing " + f, f.isFile());
        String s = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8).replace("\r\n", "\n");
        while (s.endsWith("\n")) s = s.substring(0, s.length() - 1);
        return s;
    }

    private static void within(File f, int max) throws Exception {
        String s = read(f);
        int n = s.codePointCount(0, s.length());
        assertTrue(f + " is empty", n > 0);
        assertTrue(f + " has " + n + " characters, limit " + max, n <= max);
    }

    @Test public void textsExistWithinLimits() throws Exception {
        for (String lang : LANGS) {
            File d = new File(root(), "fastlane/metadata/android/" + lang);
            within(new File(d, "title.txt"), 30);
            within(new File(d, "short_description.txt"), 80);
            within(new File(d, "full_description.txt"), 4000);
            File[] logs = new File(d, "changelogs").listFiles();
            assertTrue(d + " has no changelog", logs != null && logs.length > 0);
            for (File l : logs) within(l, 500);
        }
    }

    @Test public void changelogForNextOrCurrentVersion() throws Exception {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("sedirVersionCode\\s*=\\s*(\\d+)").matcher(read(new File(root(), "build.gradle")));
        assertTrue(m.find());
        int now = Integer.parseInt(m.group(1));
        for (String lang : LANGS) {
            File d = new File(root(), "fastlane/metadata/android/" + lang + "/changelogs");
            assertTrue("no changelog for version " + now + " or " + (now + 1) + " in " + lang,
                    new File(d, (now + 1) + ".txt").isFile() || new File(d, now + ".txt").isFile());
        }
    }
}
