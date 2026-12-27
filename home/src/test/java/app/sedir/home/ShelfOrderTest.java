package app.sedir.home;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import java.util.Arrays;
import java.util.List;

import org.junit.Test;

public class ShelfOrderTest {
    private static List<String> l(String... s) { return Arrays.asList(s); }

    @Test public void parseSkipsBlanksAndRepeats() {
        assertEquals(l("a", "b"), ShelfOrder.parse(" a,,b,a "));
        assertEquals(l(), ShelfOrder.parse(null));
    }

    @Test public void mergeKeepsPinnedFirstAndDropsGoneApps() {
        assertEquals(l("c", "a", "b", "d"), ShelfOrder.merge(l("c", "x", "a"), l("a", "b", "c", "d")));
    }

    @Test public void mergeWithNothingPinnedIsTheUsualOrder() {
        assertEquals(l("a", "b"), ShelfOrder.merge(l(), l("a", "b")));
    }

    @Test public void moveFirstLeftRight() {
        assertEquals(l("c", "a", "b"), ShelfOrder.move(l("a", "b", "c"), "c", ShelfOrder.FIRST));
        assertEquals(l("b", "a", "c"), ShelfOrder.move(l("a", "b", "c"), "b", ShelfOrder.LEFT));
        assertEquals(l("a", "c", "b"), ShelfOrder.move(l("a", "b", "c"), "b", ShelfOrder.RIGHT));
    }

    @Test public void moveAtTheEdgesOrUnknownChangesNothing() {
        assertEquals(l("a", "b"), ShelfOrder.move(l("a", "b"), "a", ShelfOrder.LEFT));
        assertEquals(l("a", "b"), ShelfOrder.move(l("a", "b"), "b", ShelfOrder.RIGHT));
        assertEquals(l("a", "b"), ShelfOrder.move(l("a", "b"), "z", ShelfOrder.FIRST));
    }

    @Test public void room() {
        assertArrayEquals(new boolean[]{false, true}, ShelfOrder.room(l("a", "b"), "a"));
        assertArrayEquals(new boolean[]{true, false}, ShelfOrder.room(l("a", "b"), "b"));
        assertArrayEquals(new boolean[]{false, false}, ShelfOrder.room(l("a", "b"), "z"));
    }
}
