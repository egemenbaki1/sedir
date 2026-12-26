package app.sedir.home;

import static app.sedir.home.HomeReminder.DAY;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class HomeReminderTest {
    private static final long T = 1_000_000_000_000L;

    @Test public void silentWhenHomeWorks() { assertFalse(HomeReminder.due(true, T, T + 9 * DAY, 0, 0)); }
    @Test public void notOnTheFirstDay() { assertFalse(HomeReminder.due(false, T, T + DAY - 1, 0, 0)); }
    @Test public void firstAfterADay() { assertTrue(HomeReminder.due(false, T, T + DAY, 0, 0)); }
    @Test public void secondAWeekLater() {
        assertFalse(HomeReminder.due(false, T, T + 3 * DAY, 1, T + DAY));
        assertTrue(HomeReminder.due(false, T, T + 7 * DAY, 1, T + DAY));
    }
    @Test public void neverAThirdTime() { assertFalse(HomeReminder.due(false, T, T + 90 * DAY, 2, T + 7 * DAY)); }
}
