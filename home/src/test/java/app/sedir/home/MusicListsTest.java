package app.sedir.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

public class MusicListsTest {
    private static MusicLists.Item item(String title, String url) {
        MusicLists.Item it = new MusicLists.Item();
        it.title = title;
        it.url = url;
        it.count = 10;
        return it;
    }

    @Test public void removeByUrlRemovesMatchingItemAcrossIndexShift() {
        List<MusicLists.Item> list = new ArrayList<>();
        list.add(item("First", "https://music.youtube.com/playlist?list=1"));
        list.add(item("Second", "https://music.youtube.com/playlist?list=2"));
        list.add(item("Third", "https://music.youtube.com/playlist?list=3"));

        assertTrue(MusicLists.removeByUrl(list, "https://music.youtube.com/playlist?list=1"));
        assertEquals(2, list.size());
        // Deleting "Third" by URL succeeds even if an older caller held index 2 before "First" was removed.
        assertTrue(MusicLists.removeByUrl(list, "https://music.youtube.com/playlist?list=3"));
        assertEquals(1, list.size());
        assertEquals("https://music.youtube.com/playlist?list=2", list.get(0).url);
        assertFalse(MusicLists.removeByUrl(list, "https://music.youtube.com/playlist?list=missing"));
    }
}
