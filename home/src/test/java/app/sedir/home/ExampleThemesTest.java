package app.sedir.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * The example packs in examples/themes/ are what theme makers copy, so they must stay valid for the real loader.
 * If the format changes and an example breaks, this test fails. Run with the module dir as cwd.
 */
public class ExampleThemesTest {
    @Rule public TemporaryFolder tmp = new TemporaryFolder();

    static List<File> examples() {
        File root = new File("../examples/themes");
        List<File> out = new ArrayList<>();
        File[] dirs = root.listFiles(File::isDirectory);
        if (dirs != null) for (File d : dirs) out.add(d);
        assertFalse("no example themes in " + root.getAbsolutePath(), out.isEmpty());
        return out;
    }

    @Test public void examplesAreValidPacks() throws Exception {
        for (File d : examples()) {
            String json = new String(Files.readAllBytes(new File(d, "theme.json").toPath()), StandardCharsets.UTF_8);
            ThemePack p = ThemePack.parse(json, f -> new File(d, f).isFile());
            assertEquals("the folder is named after the id", d.getName(), p.id);
            assertFalse(p.id + " must not reuse a built-in id", ThemePacks.isBuiltIn(p.id));
            JSONObject name = new JSONObject(json).getJSONObject("name");
            assertFalse(p.id + ": name.tr", name.optString("tr").isEmpty());
            assertFalse(p.id + ": name.en", name.optString("en").isEmpty());
            assertFalse(p.id + ": author", p.author.isEmpty());
            assertFalse(p.id + ": license", p.license.isEmpty());
        }
    }

    @Test public void examplesInstallFromSedirtema() throws Exception {
        for (File d : examples()) {
            File themes = tmp.newFolder("themes-" + d.getName());
            ThemePack p = ThemePacks.importZip(themes, new ByteArrayInputStream(sedirtema(d)));
            assertEquals(d.getName(), p.id);
            assertTrue(new File(themes, p.id + "/theme.json").isFile());
            assertEquals(new File(themes, p.id).getAbsolutePath(), p.root);
            assertFalse("the temp folder is cleaned up", new File(themes, ".tmp").exists());
        }
    }

    /** The same zip `./gradlew packThemes` makes: only theme.json and media/**, at the root. */
    private static byte[] sedirtema(File dir) throws Exception {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        Path base = dir.toPath();
        try (ZipOutputStream z = new ZipOutputStream(b); Stream<Path> files = Files.walk(base)) {
            for (Path f : (Iterable<Path>) files.filter(Files::isRegularFile)::iterator) {
                String name = base.relativize(f).toString().replace(File.separatorChar, '/');
                if (!name.equals("theme.json") && !name.startsWith("media/")) continue;
                z.putNextEntry(new ZipEntry(name));
                z.write(Files.readAllBytes(f));
                z.closeEntry();
            }
        }
        return b.toByteArray();
    }
}
