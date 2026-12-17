package app.sedir.home;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

/**
 * Every pack offered in the theme gallery installs with the TV's own importer. With SEDIR_CHECK=path/to/file.sedirtema
 * (tools/galeri/denetle.py sets it), the same check runs on a theme someone sent to the gallery.
 */
public class GalleryPacksTest {
    @Rule public TemporaryFolder tmp = new TemporaryFolder();

    @Test public void galleryPacksInstallOnTheTv() throws Exception {
        List<File> packs = new ArrayList<>();
        String one = System.getenv("SEDIR_CHECK");
        if (one != null && !one.isEmpty()) packs.add(new File(one));
        else {
            File[] built = new File("../gallery/out/galeri/paketler").listFiles((d, n) -> n.endsWith(".sedirtema"));
            File[] community = new File("../gallery/community").listFiles((d, n) -> n.endsWith(".sedirtema"));
            if (built != null) for (File f : built) packs.add(f);
            if (community != null) for (File f : community) packs.add(f);
        }
        for (File f : packs) {
            File themes = tmp.newFolder();
            ThemePack p;
            try (InputStream in = new FileInputStream(f)) { p = ThemePacks.importZip(themes, in); }
            catch (ThemePack.ThemeError e) { throw new AssertionError(f.getName() + ": " + e.getMessage(), e); }
            assertTrue(f.getName(), new File(themes, p.id + "/theme.json").isFile());
            System.out.println("SEDIR_CHECK OK " + f.getName() + " id=" + p.id + " name=" + p.name() + " bg=" + p.bg.type);
        }
    }
}
