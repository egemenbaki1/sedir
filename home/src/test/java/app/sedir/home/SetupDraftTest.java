package app.sedir.home;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class SetupDraftTest {
    @Test public void returningToSavedThemeRestoresItsPhoto() {
        SetupDraft d = new SetupDraft(0, 4);
        d.changeTheme(-1, 19);
        assertEquals(18, d.theme);
        assertEquals(-1, d.wall);
        d.changeTheme(1, 19);
        assertEquals(4, d.wall);
    }
    @Test public void photoCarouselIncludesThemeAndOptionalUserImage() {
        SetupDraft d = new SetupDraft(0, -1);
        d.changeWall(-1, 13, true);
        assertEquals(MainActivity.CUSTOM_INDEX, d.wall);
        d.changeWall(-1, 13, true);
        assertEquals(12, d.wall);
        d.changeWall(1, 13, false);
        assertEquals(-1, d.wall);
        d.changeWall(1, 13, false);
        assertEquals(0, d.wall);
        assertEquals(-1, d.originalWall);
    }
    @Test public void emptyPhotoLibraryAndSingleThemeStayValid() {
        SetupDraft d = new SetupDraft(0, -1);
        d.changeWall(-1, 0, false);
        d.changeTheme(1, 1);
        assertEquals(-1, d.wall);
        assertEquals(0, d.theme);
    }
}
