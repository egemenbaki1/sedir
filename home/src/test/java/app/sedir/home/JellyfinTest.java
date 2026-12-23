package app.sedir.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class JellyfinTest {
    @Test public void serverAddress() {
        assertEquals("http://192.168.1.5:8096", Jellyfin.base("192.168.1.5"));
        assertEquals("http://192.168.1.5:8096", Jellyfin.base(" 192.168.1.5:8096/ "));
        assertEquals("https://jf.example.org", Jellyfin.base("https://jf.example.org/"));
        assertEquals("http://nas.local:8920/jellyfin", Jellyfin.base("nas.local:8920/jellyfin"));
        assertNull(Jellyfin.base(""));
        assertNull(Jellyfin.base("http://"));
        assertNull(Jellyfin.base("my server"));
    }

    @Test public void ticksAndEpisodes() {
        assertEquals(90_000L, Jellyfin.ms(900_000_000L));
        assertEquals("S1 · E3 · Pilot", Jellyfin.episode(1, 3, "Pilot", false));
        assertEquals("S2 · B5 · Dönüş", Jellyfin.episode(2, 5, "Dönüş", true));
        assertEquals("Film", Jellyfin.episode(0, 0, "Film", false));
    }
}
