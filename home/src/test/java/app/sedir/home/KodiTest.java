package app.sedir.home;

import static org.junit.Assert.*;

import java.util.List;
import org.json.JSONObject;
import org.junit.Test;

public class KodiTest {
    @Test public void baseAddsKodiPort() {
        assertEquals("http://127.0.0.1:8080", Kodi.base("127.0.0.1"));
        assertEquals("http://box.local:9090", Kodi.base("box.local:9090/"));
        assertNull(Kodi.base(" "));
        assertTrue(Kodi.local("http://127.0.0.1:8080"));
        assertFalse(Kodi.local("http://192.168.1.20:8080"));
    }

    @Test public void parsesMoviesAndEpisodesNewestFirst() throws Exception {
        JSONObject movies = new JSONObject("{\"movies\":[{\"movieid\":12,\"title\":\"Kuru Otlar\",\"year\":2023,"
                + "\"lastplayed\":\"2026-12-20 21:00:00\",\"resume\":{\"position\":1800.5,\"total\":7200},"
                + "\"art\":{\"fanart\":\"image://smb%3a%2f%2fnas%2ff.jpg/\"}}]}");
        JSONObject episodes = new JSONObject("{\"episodes\":[{\"episodeid\":34,\"title\":\"Pilot\",\"showtitle\":\"Dizi\","
                + "\"season\":1,\"episode\":2,\"lastplayed\":\"2026-12-23 20:00:00\",\"resume\":{\"position\":600,\"total\":2400},\"art\":{}}]}");
        List<Jellyfin.Item> l = Kodi.parse(movies, episodes, "http://127.0.0.1:8080", true, 12);
        assertEquals(2, l.size());
        assertEquals("episode:34", l.get(0).id);
        assertEquals("Dizi", l.get(0).title);
        assertEquals("S1 · B2 · Pilot", l.get(0).episode);
        assertNull(l.get(0).art);
        assertEquals(.25f, l.get(0).progress(), .001f);
        assertEquals("movie:12", l.get(1).id);
        assertEquals("2023", l.get(1).episode);
        assertEquals(1800500L, l.get(1).pos);
        assertTrue(l.get(1).art.startsWith("http://127.0.0.1:8080/image/image%3A%2F%2F"));
    }

    @Test public void limitAndEmptyAnswers() throws Exception {
        assertTrue(Kodi.parse(new JSONObject("{\"limits\":{}}"), new JSONObject(), "http://h:8080", false, 12).isEmpty());
        JSONObject m = new JSONObject("{\"movies\":[{\"movieid\":1,\"title\":\"a\"},{\"movieid\":2,\"title\":\"b\"}]}");
        assertEquals(1, Kodi.parse(m, null, "http://h:8080", false, 1).size());
    }
}
