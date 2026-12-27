package app.sedir.home;

import java.util.List;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class YouTubeAccountTest {
    @Test public void readsTheDeviceCode() throws Exception {
        YouTubeAccount.Code c = YouTubeAccount.parseCode(new JSONObject("{\"device_code\":\"dev\",\"user_code\":\"ABCD-EFGH\","
                + "\"verification_url\":\"https://www.google.com/device\",\"expires_in\":1800,\"interval\":5}"));
        assertEquals("ABCD-EFGH", c.user);
        assertEquals("https://www.google.com/device", c.url);
        assertEquals(5, c.interval);
        assertNull(YouTubeAccount.parseCode(new JSONObject("{\"error\":\"invalid_client\"}")));
    }

    @Test public void pollAnswers() throws Exception {
        assertEquals(YouTubeAccount.Poll.DONE, YouTubeAccount.parsePoll(200, new JSONObject("{\"access_token\":\"a\",\"expires_in\":3599}")));
        assertEquals(YouTubeAccount.Poll.WAIT, YouTubeAccount.parsePoll(428, new JSONObject("{\"error\":\"authorization_pending\"}")));
        assertEquals(YouTubeAccount.Poll.SLOWER, YouTubeAccount.parsePoll(403, new JSONObject("{\"error\":\"slow_down\"}")));
        assertEquals(YouTubeAccount.Poll.DENIED, YouTubeAccount.parsePoll(403, new JSONObject("{\"error\":\"access_denied\"}")));
        assertEquals(YouTubeAccount.Poll.EXPIRED, YouTubeAccount.parsePoll(400, new JSONObject("{\"error\":\"expired_token\"}")));
        assertEquals(YouTubeAccount.Poll.FAILED, YouTubeAccount.parsePoll(500, new JSONObject("{}")));
    }

    @Test public void playlistsAndVideos() throws Exception {
        List<YouTubeLists.Entry> l = YouTubeLists.parsePlaylists(new JSONObject("{\"items\":[{\"id\":\"PL1\",\"snippet\":{\"title\":\"Yol\","
                + "\"thumbnails\":{\"default\":{\"url\":\"d\"},\"high\":{\"url\":\"h\"}}},\"contentDetails\":{\"itemCount\":12}},{\"snippet\":{}}]}"));
        assertEquals(1, l.size());
        assertEquals("PL1", l.get(0).id);
        assertEquals("h", l.get(0).art);
        assertEquals(12, l.get(0).count);
        List<YouTubeLists.Entry> v = YouTubeLists.parseVideos(new JSONObject("{\"items\":["
                + "{\"snippet\":{\"title\":\"Şarkı\",\"resourceId\":{\"videoId\":\"abc\"},\"thumbnails\":{\"medium\":{\"url\":\"m\"}}}},"
                + "{\"snippet\":{\"title\":\"Deleted video\",\"resourceId\":{\"videoId\":\"x\"}}},"
                + "{\"snippet\":{\"title\":\"Private video\",\"resourceId\":{\"videoId\":\"y\"}}}]}"));
        assertEquals(1, v.size());
        assertEquals("abc", v.get(0).id);
        assertEquals("m", v.get(0).art);
    }

    @Test public void answersAreKeptTenMinutes() {
        assertTrue(YouTubeLists.fresh(0, 9 * 60_000L));
        assertFalse(YouTubeLists.fresh(0, 10 * 60_000L));
    }
}
