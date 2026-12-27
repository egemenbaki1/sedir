package app.sedir.home;

import static org.junit.Assert.assertEquals;

import java.util.Calendar;

import org.junit.Test;

public class RemindersTest {
    private static long at(int y, int mo, int d, int h, int mi) {
        Calendar k = Calendar.getInstance();
        k.clear();
        k.set(y, mo - 1, d, h, mi, 0);
        return k.getTimeInMillis();
    }

    private static Reminders.Item item(int h, int m, int days) {
        Reminders.Item i = new Reminders.Item();
        i.hour = h; i.minute = m; i.days = days;
        return i;
    }

    @Test public void everyDayLaterTodayElseTomorrow() {
        long now = at(2026, 12, 25, 10, 0);   // Friday
        assertEquals(at(2026, 12, 25, 14, 0), Reminders.next(item(14, 0, 0x7F), now));
        assertEquals(at(2026, 12, 26, 9, 0), Reminders.next(item(9, 0, 0x7F), now));
        assertEquals(at(2026, 12, 26, 10, 0), Reminders.next(item(10, 0, 0x7F), now));   // the same minute: tomorrow
    }

    @Test public void weekdaysSkipTheWeekend() {
        long fridayEvening = at(2026, 12, 25, 20, 0);
        assertEquals(at(2026, 12, 28, 8, 0), Reminders.next(item(8, 0, 0x1F), fridayEvening));   // Monday
        assertEquals(at(2026, 12, 26, 8, 0), Reminders.next(item(8, 0, 0x60), fridayEvening));   // Saturday
    }

    @Test public void offIsNever() {
        Reminders.Item i = item(14, 0, 0x7F);
        i.on = false;
        assertEquals(-1, Reminders.next(i, at(2026, 12, 25, 10, 0)));
    }

    @Test public void twoAtTheSameMinuteAndALateAlarmAreAllDue() {
        long armed = at(2026, 12, 25, 14, 0);
        java.util.List<Reminders.Item> l = java.util.Arrays.asList(item(14, 0, 0x7F), item(14, 0, 0), item(14, 2, 0x7F), item(15, 0, 0x7F));
        assertEquals(2, Reminders.due(l, armed, armed + 1000).size());
        assertEquals(3, Reminders.due(l, armed, at(2026, 12, 25, 14, 3)).size());   // the alarm came 3 min late
    }

    @Test public void theMinuteBeforeIsNotShownAgain() {
        java.util.List<Reminders.Item> l = java.util.Arrays.asList(item(8, 0, 0x7F), item(8, 1, 0x7F));
        long armed = at(2026, 12, 25, 8, 1);   // 08:00 has rung; 08:01 is armed
        java.util.List<Reminders.Item> d = Reminders.due(l, armed, armed + 500);
        assertEquals(1, d.size());
        assertEquals(1, d.get(0).minute);
    }

    @Test public void hoursLateIsLetGo() {
        java.util.List<Reminders.Item> l = java.util.Arrays.asList(item(13, 0, 0x7F), item(19, 50, 0x7F));
        long armed = at(2026, 12, 25, 13, 0);   // the box was off from 12:59 to 20:00
        java.util.List<Reminders.Item> d = Reminders.due(l, armed, at(2026, 12, 25, 20, 0));
        assertEquals(1, d.size());   // 19:50 (10 min late) yes, 13:00 (7 h late) no
        assertEquals(19, d.get(0).hour);
    }

    @Test public void aOnceReminderHoursLateIsLetGoNotMovedToTomorrow() {
        java.util.List<Reminders.Item> l = java.util.Arrays.asList(item(13, 0, 0), item(13, 0, 0x7F), item(19, 50, 0));
        long armed = at(2026, 12, 25, 13, 0), now = at(2026, 12, 25, 20, 0);
        java.util.List<Reminders.Item> gone = Reminders.expiredOnce(l, armed, now);
        assertEquals(1, gone.size());   // the 13:00 "once"; the daily one simply waits for tomorrow; 19:50 is still in time
        assertEquals(13, gone.get(0).hour);
        assertEquals(0, gone.get(0).days);
    }

    @Test public void lateIsJudgedPerItem() {
        long now = at(2026, 12, 25, 14, 0);
        assertEquals(true, Reminders.isLate(item(13, 40, 0x7F), now));
        assertEquals(false, Reminders.isLate(item(14, 0, 0x7F), now));
    }

    @Test public void anOddMinuteStaysInTheList() {
        assertEquals(12, Reminders.minuteChoices(-1).length);
        assertEquals(12, Reminders.minuteChoices(30).length);
        int[] m = Reminders.minuteChoices(7);
        assertEquals(13, m.length);
        assertEquals(5, m[1]); assertEquals(7, m[2]); assertEquals(10, m[3]);
        int[] z = Reminders.minuteChoices(58);
        assertEquals(58, z[12]); assertEquals(55, z[11]);
        int[] a = Reminders.minuteChoices(2);
        assertEquals(0, a[0]); assertEquals(2, a[1]); assertEquals(5, a[2]);
    }
}
