package app.sedir.home;

import androidx.media3.common.PlaybackException;

/**
 * A Wi-Fi blip in the middle of a song is not a reason to skip it (and after three, to stop): retry the same song
 * from the same spot every few seconds, for three minutes, as YouTube Music does. Only a song that was already
 * playing qualifies; one that never started still moves on to the next.
 */
final class Reconnect {
    static final long EVERY_MS = 4_000, GIVE_UP_MS = 3 * 60_000L;

    private Reconnect() { }

    static boolean network(int code) {
        return code == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED
                || code == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT
                || code == PlaybackException.ERROR_CODE_IO_UNSPECIFIED
                || code == PlaybackException.ERROR_CODE_TIMEOUT;
    }

    static boolean retry(int code, boolean wasPlaying, long failingForMs) {
        return wasPlaying && network(code) && failingForMs < GIVE_UP_MS;
    }
}
