package app.sedir.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class MiniCaptionsTest {
    @Test public void captionsFollowTheTvSetting() {
        assertEquals("cc_load_policy:1,cc_lang_pref:'tr',", MiniPlayer.captionVars(true, "tr"));
        assertEquals("cc_load_policy:0,", MiniPlayer.captionVars(false, "tr"));
        assertEquals("cc_load_policy:1,cc_lang_pref:'enx',", MiniPlayer.captionVars(true, "en'),x"));   // nothing but letters reaches the page
        assertEquals("", MiniPlayer.captionScript(true));
        assertTrue(MiniPlayer.captionScript(false).contains("unloadModule('captions')"));
    }
}
