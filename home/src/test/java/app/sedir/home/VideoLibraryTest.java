package app.sedir.home;

import static org.junit.Assert.*;
import org.junit.Test;
import app.sedir.home.VideoLibrary.Video;

public class VideoLibraryTest {
    private static final String ID="K4DyBUG242c";

    @Test public void linksAndRawIds() {
        for (String url : new String[]{ID,"https://youtu.be/"+ID+"?t=34",
                "music.youtube.com/watch?v="+ID+"&list=foo","https://youtube.com/shorts/"+ID,
                "https://m.youtube.com/live/"+ID+"?x=1"}) {
            Video v=VideoLibrary.parse(url,"Test");
            assertEquals(ID,v.id);
            assertFalse(v.playlist);
        }
    }

    @Test public void rejectsOtherOriginsAndScript() {
        for (String url : new String[]{"https://youtube.com.evil.org/watch?v="+ID,
                "https://user@youtube.com/watch?v="+ID,"https://example.com/"+ID,
                "javascript:alert(1)","https://youtu.be/"+ID+"';alert(1)","short","",
                "youtube.com/playlist?list=PL1234567890%27"}) assertNull(url,VideoLibrary.parse(url,""));
    }

    @Test public void playlistRoundtripAndRemoval() {
        VideoLibrary lib=new VideoLibrary("[]");
        VideoLibrary.Group g=lib.create("  Akşam  ");
        assertNull(lib.create("akşam"));
        assertNull(lib.create("  "));
        Video p=VideoLibrary.parse("https://www.youtube.com/playlist?list=PL1234567890","Türkçe");
        assertTrue(p.playlist);
        assertTrue(g.add(p));
        assertFalse(g.add(p));
        assertTrue(g.add(VideoLibrary.parse(ID,"Song")));
        VideoLibrary copy=new VideoLibrary(lib.encode());
        assertEquals("Akşam",copy.groups.get(0).name);
        assertEquals("Türkçe",copy.groups.get(0).items.get(0).title);
        assertEquals(ID,copy.groups.get(0).items.get(1).id);
        copy.groups.get(0).items.remove(0);
        assertEquals(1,new VideoLibrary(copy.encode()).groups.get(0).items.size());
    }

    @Test public void malformedStorage() {
        assertTrue(new VideoLibrary("{").groups.isEmpty());
        assertTrue(new VideoLibrary("[null,{}]").groups.isEmpty());
    }
}
