package app.sedir.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public class BackupTest {
    @Rule public TemporaryFolder tmp = new TemporaryFolder();

    /** Collects what apply() writes. */
    static final class Rec implements Backup.Editor {
        final Map<String, Object> m = new HashMap<>();
        @Override public void putBoolean(String k, boolean v) { m.put(k, v); }
        @Override public void putInt(String k, int v) { m.put(k, v); }
        @Override public void putLong(String k, long v) { m.put(k, v); }
        @Override public void putFloat(String k, float v) { m.put(k, v); }
        @Override public void putString(String k, String v) { m.put(k, v); }
        @Override public void putStringSet(String k, Set<String> v) { m.put(k, v); }
    }

    @Test public void everyTypeRoundTripsAndSecretsStayOut() throws Exception {
        Map<String, Object> p = new HashMap<>();
        p.put("hidden", new HashSet<>(Arrays.asList("com.a", "com.b")));
        p.put("theme_id", "teras");
        p.put("n", 3);
        p.put("at", 5L);
        p.put("dim", 0.5f);
        p.put("on", true);
        p.put(Lock.PIN, "1234");
        p.put("bulb_key", "x");
        JSONObject o = new JSONObject(Backup.encode(p).toString());   // through text, as on disk
        Rec r = new Rec();
        assertEquals(6, Backup.apply(o, r));
        assertEquals(new HashSet<>(Arrays.asList("com.a", "com.b")), r.m.get("hidden"));
        assertEquals("teras", r.m.get("theme_id"));
        assertEquals(3, r.m.get("n"));
        assertEquals(5L, r.m.get("at"));
        assertEquals(0.5f, r.m.get("dim"));
        assertEquals(true, r.m.get("on"));
        assertFalse(r.m.containsKey(Lock.PIN));
        assertFalse(r.m.containsKey("bulb_key"));
    }

    @Test public void signInsAndDeviceIdsStayOut() throws Exception {
        Map<String, Object> p = new HashMap<>();
        p.put("jf_url", "192.168.1.5");
        p.put(Jellyfin.TOKEN, "a"); p.put(Emby.TOKEN, "b"); p.put(Plex.ACCOUNT, "c"); p.put(Plex.TOKEN, "d");
        p.put(Plex.CLIENT, "e"); p.put(WidgetIds.PREF, "4"); p.put(AppNames.PREF, "x.y=Ad"); p.put(Folders.PREF, "F=x.y");
        JSONObject o = Backup.encode(p);
        assertEquals(3, o.length());   // the server address, names and folders go; tokens and widget ids don't
        for (String k : Backup.SECRET) assertEquals(false, o.has(k));
        Rec r = new Rec();
        JSONObject bad = new JSONObject().put(Plex.TOKEN, new JSONObject().put("t", "s").put("v", "x"));
        assertEquals(0, Backup.apply(bad, r));   // a hand-made backup can't plant a token either
    }

    @Test public void olderBackupsGetTheHiddenSetBack() throws Exception {
        // before beta18 a set was written as the text of an array
        JSONObject o = new JSONObject("{\"hidden\":{\"t\":\"s\",\"v\":\"[\\\"com.a\\\"]\"},\"theme_id\":{\"t\":\"s\",\"v\":\"[x]\"}}");
        Rec r = new Rec();
        Backup.apply(o, r);
        assertEquals(new HashSet<>(Arrays.asList("com.a")), r.m.get("hidden"));
        assertEquals("[x]", r.m.get("theme_id"));   // only known set keys are converted
    }

    @Test public void copyTreeKeepsOthersAndReplacesSameName() throws Exception {
        File from = tmp.newFolder("from"), to = tmp.newFolder("to");
        new File(from, "t1").mkdirs();
        Files.write(new File(from, "t1/theme.json").toPath(), "new".getBytes());
        new File(to, "t1").mkdirs();
        Files.write(new File(to, "t1/theme.json").toPath(), "old".getBytes());
        Files.write(new File(to, "keep.jpg").toPath(), "k".getBytes());
        assertEquals(1, Backup.copyTree(from, to));
        assertEquals("new", new String(Files.readAllBytes(new File(to, "t1/theme.json").toPath())));
        assertTrue(new File(to, "keep.jpg").exists());
        assertEquals(0, Backup.copyTree(new File(from, "missing"), to));
    }
}
