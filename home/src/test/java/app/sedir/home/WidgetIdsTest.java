package app.sedir.home;

import static org.junit.Assert.assertEquals;

import java.util.Arrays;
import org.junit.Test;

public class WidgetIdsTest {
    @Test public void addRemoveAndLimits() {
        assertEquals(Arrays.asList(3, 7), WidgetIds.parse("3, 7,x,-1,3"));
        assertEquals("3,7,9", WidgetIds.add("3,7", 9));
        assertEquals("3,7", WidgetIds.add("3,7", 7));
        assertEquals("1,2,3,4", WidgetIds.add("1,2,3,4", 5));   // full
        assertEquals("3,9", WidgetIds.remove("3,7,9", 7));
        assertEquals("", WidgetIds.remove("", 7));
    }
}
