package app.sedir.home;

import static org.junit.Assert.assertEquals;

import java.util.Arrays;
import java.util.List;
import org.junit.Test;

public class MusicQueueTest {
    @Test public void pickedSongFirstWithNamesKept() {
        String arg = MusicService.queueArg("Akşam\nlistesi", Arrays.asList(
                new String[]{"dQw4w9WgXcQ", "Birinci\tşarkı"}, new String[]{"9bZkp7q19f0", "İkinci"}));
        List<Yt.Track> l = MusicService.parseQueue(arg);
        assertEquals(2, l.size());
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ", l.get(0).url);
        assertEquals("Birinci şarkı", l.get(0).title);
        assertEquals("Akşam listesi", l.get(0).artist);
        assertEquals("İkinci", l.get(1).title);
    }

    @Test public void badIdsAreSkipped() {
        assertEquals(0, MusicService.parseQueue("Liste\nkısa\tX\n../../etc\tY").size());
        assertEquals(0, MusicService.parseQueue(null).size());
    }
}
