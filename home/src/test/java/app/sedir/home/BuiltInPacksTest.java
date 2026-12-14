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
                org.junit.Assert.assertTrue(id, p.slot("bar").keys.contains("menu"));
        }
    }
}
