package app.sedir.home;

import org.junit.Test;
import static org.junit.Assert.*;

/** The home screen's mini screen keeps its own copy of the chosen list; 4K theme videos follow one naming rule. */
public class HomeVideoTest {
    @Test public void chosenListSurvivesARoundTrip() {
        VideoLibrary lib = new VideoLibrary("[]");
        VideoLibrary.Group g = lib.create("Akşam");
        assertTrue(g.add(VideoLibrary.parse("https://www.youtube.com/watch?v=K4DyBUG242c", "Bir")));
        assertTrue(g.add(VideoLibrary.parse("https://youtu.be/9bZkp7q19f0", "İki")));
        VideoLibrary.Group back = HomeVideo.decode(HomeVideo.encode(g));
        assertNotNull(back);
        assertEquals("Akşam", back.name);
        assertEquals(2, back.items.size());
        assertEquals("K4DyBUG242c", back.items.get(0).id);
        assertEquals("İki", back.items.get(1).title);
    }

    @Test public void anEmptyOrBrokenChoiceShowsNoScreen() {
        assertNull(HomeVideo.decode(""));
        assertNull(HomeVideo.decode(null));
        assertNull(HomeVideo.decode("{not json"));
        VideoLibrary lib = new VideoLibrary("[]");
        assertNull(HomeVideo.decode(HomeVideo.encode(lib.create("Boş"))));
    }

    @Test public void theMiniScreenMeetsYouTubesMinimumSize() {
        for (int mode : new int[]{MusicCard.WIDE, MusicCard.SLIM, MusicCard.STAGE}) {
            int[] s = MusicCard.screenSize(mode);
            assertTrue(s[0] >= 200 && s[1] >= 200);
            assertEquals(16 / 9f, s[0] / (float) s[1], .02f);
        }
    }

    @Test public void uhdVariantNames() {
        assertEquals("media/loops/huzme-2160p.mp4", Quality.uhdName("media/loops/huzme.mp4"));
        assertEquals("a/b.x-2160p.mp4", Quality.uhdName("a/b.x.mp4"));
        assertNull(Quality.uhdName("media/loops/huzme-2160p.mp4"));
        assertNull(Quality.uhdName("media/poster.jpg"));
        assertNull(Quality.uhdName("clip.webm"));
        assertNull(Quality.uhdName(null));
    }
}
