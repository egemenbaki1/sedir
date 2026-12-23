package app.sedir.home;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class EmbyTest {
    @Test public void header() {
        assertEquals("Emby Client=\"Sedir\", Device=\"Android TV\", DeviceId=\"sedir-abc\", Version=\"1.0\"", Emby.auth("abc", "1.0", null));
        assertEquals("Emby Client=\"Sedir\", Device=\"Android TV\", DeviceId=\"sedir-abc\", Version=\"1.0\", Token=\"t\"", Emby.auth("abc", "1.0", "t"));
    }
}
