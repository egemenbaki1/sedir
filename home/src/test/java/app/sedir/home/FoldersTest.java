package app.sedir.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.Test;

public class FoldersTest {
    @Test public void appIsInOneFolderOnly() {
        String s = Folders.put("", "a.b", "Oyun");
        s = Folders.put(s, "c.d", "Oyun");
        s = Folders.put(s, "a.b", "Film");
        Map<String, List<String>> m = Folders.parse(s);
        assertEquals(Arrays.asList("c.d"), m.get("Oyun"));
        assertEquals(Arrays.asList("a.b"), m.get("Film"));
        assertEquals("Film", Folders.folderOf(m, "a.b"));
    }

    @Test public void emptyFolderIsGone() {
        String s = Folders.put(Folders.put("", "a.b", "Oyun"), "a.b", null);
        assertFalse(Folders.parse(s).containsKey("Oyun"));
        assertEquals("", s);
    }

    @Test public void renameOntoExistingMerges() {
        String s = Folders.put(Folders.put("", "a.b", "Oyun"), "c.d", "Film");
        s = Folders.rename(s, "Oyun", "Film");
        Map<String, List<String>> m = Folders.parse(s);
        assertEquals(1, m.size());
        assertEquals(2, m.get("Film").size());
    }

    @Test public void renameKeepsPlace() {
        String s = Folders.put(Folders.put("", "a.b", "Bir"), "c.d", "İki");
        s = Folders.rename(s, "Bir", "Üç");
        assertEquals(Arrays.asList("Üç", "İki"), new java.util.ArrayList<>(Folders.parse(s).keySet()));
    }

    @Test public void dissolveKeepsOthers() {
        String s = Folders.put(Folders.put("", "a.b", "Bir"), "c.d", "İki");
        Map<String, List<String>> m = Folders.parse(Folders.dissolve(s, "Bir"));
        assertNull(Folders.folderOf(m, "a.b"));
        assertEquals("İki", Folders.folderOf(m, "c.d"));
    }

    @Test public void namesAreCleaned() {
        assertNull(Folders.cleanName("  "));
        assertEquals("a-b", Folders.cleanName(" a=b "));
        assertEquals(Folders.MAX_NAME, Folders.cleanName("x".repeat(60)).length());
    }

    @Test public void brokenStoredTextIsSafe() {
        Map<String, List<String>> m = Folders.parse("=a.b\nBoş=\nX=a.b,a.b,c.d\nY=a.b");
        assertEquals(Arrays.asList("a.b", "c.d"), m.get("X"));
        assertFalse(m.containsKey("Y"));   // a.b is already in X
    }

    @Test public void folderKeepsItsPlaceOnTheRow() {
        List<String> row = Arrays.asList("a.b", "folder:Oyun", "c.d");
        assertEquals(Arrays.asList("a.b", "folder:Oyunlar", "c.d"), Folders.renameOnRow(row, "Oyun", "Oyunlar"));
        assertEquals(Arrays.asList("a.b", "c.d"), Folders.renameOnRow(row, "Oyun", null));
        assertEquals("a b", Folders.cleanName("a,b"));   // the row order is comma separated
    }
}
