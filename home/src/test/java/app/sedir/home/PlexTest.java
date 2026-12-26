package app.sedir.home;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class PlexTest {
    @Test public void labels() {
        assertEquals("S2 · E4 · Kar", Plex.label("episode", 2, 4, "Kar", 0, false));
        assertEquals("2019", Plex.label("movie", 0, 0, "Film", 2019, false));
        assertEquals("", Plex.label("movie", 0, 0, "Film", 0, true));
    }

    @Test public void tokenOnlyGoesToItsServer() {
        MediaTokens.put("http://10.0.0.5:32400", "t1");
        assertEquals("t1", MediaTokens.forUrl("http://10.0.0.5:32400/photo/:/transcode?url=x"));
        assertEquals(null, MediaTokens.forUrl("http://10.0.0.5:32400.evil.example/x"));
        assertEquals(null, MediaTokens.forUrl("http://10.0.0.6:32400/x"));
        MediaTokens.put("http://10.0.0.5:32400", null);
        assertEquals(null, MediaTokens.forUrl("http://10.0.0.5:32400/x"));
    }
}
