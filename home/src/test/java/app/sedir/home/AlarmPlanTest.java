package app.sedir.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;

public class AlarmPlanTest {
    private static int hm(int h, int m) { return h * 60 + m; }

    // ------------------------------------------------------------ cloning
    @Test public void clonesEveryStepUpToAndIncludingTheEnd() {
        List<Integer> t = AlarmPlan.cloneTimes(hm(7, 0), hm(7, 30), 5, Collections.emptySet());
        assertEquals(Arrays.asList(hm(7, 5), hm(7, 10), hm(7, 15), hm(7, 20), hm(7, 25), hm(7, 30)), t);
    }

    @Test public void endNotOnAStepStopsBeforeIt() {
        assertEquals(Arrays.asList(hm(7, 15)), AlarmPlan.cloneTimes(hm(7, 0), hm(7, 20), 15, Collections.emptySet()));
    }

    @Test public void rangeCrossingMidnightContinuesIntoTheNextDay() {
        List<Integer> t = AlarmPlan.cloneTimes(hm(23, 50), hm(0, 10), 10, Collections.emptySet());
        // minutes past the start day's midnight are returned as 1440 + m, so the caller can move the days
        assertEquals(Arrays.asList(1440, 1440 + 10), t);
    }

    @Test public void skipsTimesThatAlreadyHaveAnAlarm() {
        List<Integer> t = AlarmPlan.cloneTimes(hm(7, 0), hm(7, 20), 5, new HashSet<>(Arrays.asList(hm(7, 10), hm(7, 0))));
        assertEquals(Arrays.asList(hm(7, 5), hm(7, 15), hm(7, 20)), t);
    }

    @Test public void skipsTakenTimesAfterMidnightToo() {
        // taken keys after midnight are 1440 + m (see takenKey)
        List<Integer> t = AlarmPlan.cloneTimes(hm(23, 55), hm(0, 5), 5, new HashSet<>(Collections.singletonList(1440 + hm(0, 0))));
        assertEquals(Arrays.asList(1440 + 5), t);
    }

    // a time is only "taken" if an enabled alarm there rings on every day the copy would ring
    @Test public void disabledOrOtherDayAlarmsDoNotBlockACopy() {
        int weekdays = 0b0011111, weekend = 0b1100000;
        assertFalse(AlarmPlan.covers(false, weekdays, weekdays));   // switched-off alarm
        assertFalse(AlarmPlan.covers(true, weekend, weekdays));     // weekend-only alarm
        assertFalse(AlarmPlan.covers(true, 0, weekdays));           // one-off alarm vs repeating copy
        assertTrue(AlarmPlan.covers(true, weekdays, weekdays));
        assertTrue(AlarmPlan.covers(true, 0x7F, weekdays));         // every day covers weekdays
        assertTrue(AlarmPlan.covers(true, 0, 0));                   // one-off vs one-off
        assertTrue(AlarmPlan.covers(true, 0x7F, 0));                // a daily alarm covers a one-off copy
    }

    @Test public void takenKeysUseShiftedDaysAfterMidnight() {
        int mon = 0b0000001, tue = 0b0000010;
        // a Tuesday 00:05 alarm blocks the 00:05 copy of a Monday 23:55 alarm (it rings on Tuesday)
        assertEquals(Arrays.asList(1440 + 5), AlarmPlan.takenKeys(true, tue, hm(0, 5), mon));
        // ...but not a same-day 00:05 copy
        assertEquals(Arrays.asList(hm(0, 5)), AlarmPlan.takenKeys(true, tue, hm(0, 5), tue));
        assertFalse(AlarmPlan.takenKeys(true, tue, hm(0, 5), tue).contains(1440 + 5));
    }

    @Test public void makesAtMost24Copies() {
        List<Integer> t = AlarmPlan.cloneTimes(hm(6, 0), hm(9, 0), 5, Collections.emptySet());
        assertEquals(AlarmPlan.MAX_CLONES, t.size());
        assertEquals(24, AlarmPlan.MAX_CLONES);
        assertEquals(hm(6, 5), (int) t.get(0));
        assertEquals(hm(8, 0), (int) t.get(23));
    }

    @Test public void sameStartAndEndOrBadStepMakesNothing() {
        assertTrue(AlarmPlan.cloneTimes(hm(7, 0), hm(7, 0), 5, Collections.emptySet()).isEmpty());
        assertTrue(AlarmPlan.cloneTimes(hm(7, 0), hm(7, 30), 0, Collections.emptySet()).isEmpty());
    }

    @Test public void shiftDaysMovesEachWeekdayToTheNextOne() {
        assertEquals(0b0000010, AlarmPlan.shiftDays(0b0000001));   // Monday → Tuesday
        assertEquals(0b0000001, AlarmPlan.shiftDays(0b1000000));   // Sunday → Monday
        assertEquals(0b0111110, AlarmPlan.shiftDays(0b0011111));   // weekdays → Tue..Sat
        assertEquals(0x7F, AlarmPlan.shiftDays(0x7F));
        assertEquals(0, AlarmPlan.shiftDays(0));                   // "once" stays once
    }

    // ------------------------------------------------------------ repeat / silence
    @Test public void readsLastUserActivityFromDumpsysPower() {
        String d = "Power Manager State:\n  mWakefulness=Awake\n  mLastUserActivityTime=123456 (1000 ms ago)\n";
        assertEquals(123456L, AlarmPlan.lastActivity(d));
        assertEquals(-1L, AlarmPlan.lastActivity("nothing here"));
        assertEquals(-1L, AlarmPlan.lastActivity(null));
    }

    @Test public void readsTheAndroid9PlusFormatSeenOnTheTv() {
        // real `dumpsys power` lines from the test TV (Android 9): no plain "mLastUserActivityTime=" line
        String d = "  mUserActivityTimeoutOverrideFromWindowManager=-1\n"
                + " mLastUserActivityTime(excludingAttention)=64153331\n"
                + "  lastUserActivityTime=63624377 (1553864 ms ago)\n"
                + "  lastUserActivityTimeNoChangeLights=64153331 (1024910 ms ago)\n";
        // NoChangeLights (and excludingAttention, which folds it in) is bumped by the alarm's own ON_AFTER_RELEASE
        // wake lock, so only the plain lastUserActivityTime counts as the user touching the remote
        assertEquals(63624377L, AlarmPlan.lastActivity(d));
    }

    @Test public void takesTheLatestWhenSeveralActivityLinesExist() {
        String d = "mLastUserActivityTime=100\n  lastUserActivityTime=250 (1 ms ago)\n";
        assertEquals(250L, AlarmPlan.lastActivity(d));
    }

    @Test public void anyRemoteActivityAfterTheRingSilencesTheRepeats() {
        long rang = 1_000_000;
        assertTrue(AlarmPlan.silenced(rang + 60_000, rang));
        assertFalse(AlarmPlan.silenced(rang - 5_000, rang));            // before the ring: still asleep
        assertFalse(AlarmPlan.silenced(rang + 1_000, rang));            // our own wake-up key, inside the grace
        assertFalse(AlarmPlan.silenced(-1, rang));                      // unknown: ring again
    }

    // ------------------------------------------------------------ YouTube / YouTube Music
    @Test public void musicUrlTurnsYoutubeLinksIntoYoutubeMusicLinks() {
        assertEquals("https://music.youtube.com/watch?v=dQw4w9WgXcQ", AlarmPlan.musicUrl("https://youtu.be/dQw4w9WgXcQ"));
        assertEquals("https://music.youtube.com/watch?v=dQw4w9WgXcQ", AlarmPlan.musicUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=3"));
        assertEquals("https://music.youtube.com/playlist?list=PL123", AlarmPlan.musicUrl("https://www.youtube.com/playlist?list=PL123"));
        assertEquals("https://music.youtube.com/watch?v=abcdefghijk", AlarmPlan.musicUrl("https://music.youtube.com/watch?v=abcdefghijk"));
    }

    @Test public void youtubeUrlTurnsMusicLinksBack() {
        assertEquals("https://www.youtube.com/watch?v=abcdefghijk", AlarmPlan.youtubeUrl("https://music.youtube.com/watch?v=abcdefghijk"));
        assertEquals("https://youtu.be/abcdefghijk", AlarmPlan.youtubeUrl("https://youtu.be/abcdefghijk"));
    }

    @Test public void routePicksThePlayerForEachLink() {
        assertEquals(AlarmPlan.AUTO, AlarmPlan.route("", true));
        assertEquals(AlarmPlan.MUSIC_APP, AlarmPlan.route("https://music.youtube.com/watch?v=abcdefghijk", true));
        // no YouTube Music app: the song opens in YouTube
        assertEquals(AlarmPlan.YOUTUBE, AlarmPlan.route("https://music.youtube.com/watch?v=abcdefghijk", false));
        // lists without a song: Sedir's own player (YouTube on the TV can't open them)
        assertEquals(AlarmPlan.OWN_PLAYER, AlarmPlan.route("https://music.youtube.com/playlist?list=PL1", true));
        assertEquals(AlarmPlan.OWN_PLAYER, AlarmPlan.route("https://www.youtube.com/playlist?list=PL1", false));
        assertEquals(AlarmPlan.YOUTUBE, AlarmPlan.route("https://youtu.be/abcdefghijk", true));
        assertEquals(AlarmPlan.OTHER, AlarmPlan.route("https://example.com/radio", true));
    }

    // ------------------------------------------------------------ stored alarms
    @Test public void oldStoredAlarmsHaveNoRepeats() throws Exception {
        Alarms.Alarm a = Alarms.Alarm.of(new JSONObject("{\"id\":3,\"h\":7,\"m\":0,\"days\":31,\"vol\":40,\"url\":\"https://youtu.be/abcdefghijk\"}"));
        assertEquals(0, a.repeatCount);
        assertEquals(0, a.repeatEvery);
        assertEquals(7, a.hour);
    }

    @Test public void repeatsSurviveSaving() throws Exception {
        Alarms.Alarm a = new Alarms.Alarm();
        a.hour = 6;
        a.minute = 45;
        a.repeatCount = 3;
        a.repeatEvery = 10;
        Alarms.Alarm b = Alarms.Alarm.of(a.json());
        assertEquals(3, b.repeatCount);
        assertEquals(10, b.repeatEvery);
        assertEquals(45, b.minute);
    }
}
