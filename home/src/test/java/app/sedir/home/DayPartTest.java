package app.sedir.home;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class DayPartTest {
    @Test public void boundaries() {
        assertEquals(DayPart.NIGHT, DayPart.of(0));
        assertEquals(DayPart.NIGHT, DayPart.of(4));
        assertEquals(DayPart.MORNING, DayPart.of(5));
        assertEquals(DayPart.MORNING, DayPart.of(10));
        assertEquals(DayPart.MIDDAY, DayPart.of(11));
        assertEquals(DayPart.MIDDAY, DayPart.of(13));
        assertEquals(DayPart.AFTERNOON, DayPart.of(14));
        assertEquals(DayPart.AFTERNOON, DayPart.of(17));
        assertEquals(DayPart.EVENING, DayPart.of(18));
        assertEquals(DayPart.EVENING, DayPart.of(21));
        assertEquals(DayPart.NIGHT, DayPart.of(22));
        assertEquals(DayPart.NIGHT, DayPart.of(23));
    }

    @Test public void everyHourHasAName() {
        for (int h = 0; h < 24; h++) {
            assertEquals(false, DayPart.name(DayPart.of(h), true).isEmpty());
            assertEquals(false, DayPart.name(DayPart.of(h), false).isEmpty());
        }
    }

}
