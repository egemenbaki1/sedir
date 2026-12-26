package app.sedir.home;

import org.junit.Test;
import static org.junit.Assert.*;

/** The home screen's YouTube mini screen: its list, size, corner and arrows; 4K theme videos follow one naming rule. */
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

    @Test public void theMiniScreenIsATwelfthOfTheScreenAndMeetsYouTubesMinimum() {
        assertTrue(HomeTube.W >= 200 && HomeTube.H >= 200);
        assertEquals(16 / 9f, HomeTube.W / (float) HomeTube.H, .01f);
        assertEquals(12f, 1920f * 1080f / (HomeTube.W * HomeTube.H), .5f);
    }

    @Test public void picksAreTheFallbackList() {
        VideoLibrary.Group g = HomeVideo.picks();
        assertEquals(HomeVideo.PICKS.length, g.items.size());
        for (VideoLibrary.Video v : g.items) { assertFalse(v.playlist); assertFalse(v.title.isEmpty()); }
    }

    @Test public void cornersSitInsideTheScreen() {
        assertArrayEquals(new int[]{56, 52, 616, 367}, HomeTube.box(HomeTube.TOP_LEFT, 1920, 1080, 560, 315, 56, 52));
        assertArrayEquals(new int[]{1304, 713, 1864, 1028}, HomeTube.box(HomeTube.BOTTOM_RIGHT, 1920, 1080, 560, 315, 56, 52));
    }

    @Test public void theEmptiestCornerWins() {
        java.util.List<int[]> busy = new java.util.ArrayList<>();
        assertEquals(HomeTube.TOP_RIGHT, HomeTube.emptiest(1920, 1080, 560, 315, 56, 52, busy));   // nothing: top right
        busy.add(new int[]{1820, 170, 1900, 900});   // a rail of keys on the right
        busy.add(new int[]{560, 280, 1360, 530});    // the clock
        busy.add(new int[]{520, 770, 1400, 890});    // the apps
        busy.add(new int[]{56, 1030, 200, 1056});    // the theme's name, bottom left
        assertEquals(HomeTube.TOP_LEFT, HomeTube.emptiest(1920, 1080, 560, 315, 56, 52, busy));
        // No corner is free at full size: it shrinks just enough to clear the clock, never below MIN_FIT.
        int[] fit = HomeTube.fit(1920, 1080, 560, 315, 56, 52, busy);
        assertEquals(HomeTube.TOP_LEFT, fit[0]);
        assertTrue(fit[1] < 560 && fit[1] >= Math.round(560 * HomeTube.MIN_FIT));
        assertEquals(0, HomeTube.covered(HomeTube.box(fit[0], 1920, 1080, fit[1], fit[2], 56, 52), busy));
        assertEquals(560, HomeTube.fit(1920, 1080, 560, 315, 56, 52, new java.util.ArrayList<>())[1]);   // room: full size
    }

    @Test public void arrowsFindTheNearestKeyThatWay() {
        int[] tube = {56, 52, 616, 367};
        java.util.List<int[]> keys = java.util.Arrays.asList(
                new int[]{524, 772, 644, 892}, new int[]{669, 772, 789, 892}, new int[]{1820, 170, 1900, 250});
        assertEquals(0, Skeletons.nearest(tube, keys, Skeletons.DOWN));
        assertEquals(2, Skeletons.nearest(tube, keys, Skeletons.RIGHT));
        assertEquals(-1, Skeletons.nearest(tube, keys, Skeletons.UP));
        assertEquals(-1, Skeletons.nearest(tube, keys, Skeletons.LEFT));
        assertEquals(0, Skeletons.nearest(keys.get(0), java.util.Collections.singletonList(tube), Skeletons.UP));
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
