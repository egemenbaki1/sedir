package app.sedir.home;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class HomeTubeAwakeTest {
    @Test public void fullScreenPlayingStaysOn() { assertTrue(HomeTube.keepAwake(true, true, true)); }
    @Test public void miniWindowWithSoundStaysOn() { assertTrue(HomeTube.keepAwake(true, false, false)); }
    @Test public void mutedPreviewLetsTheTvSleep() { assertFalse(HomeTube.keepAwake(true, false, true)); }
    @Test public void pausedFullScreenLetsTheTvSleep() { assertFalse(HomeTube.keepAwake(false, true, false)); }
}
