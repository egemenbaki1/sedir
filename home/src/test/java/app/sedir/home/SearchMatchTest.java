package app.sedir.home;

import static org.junit.Assert.assertEquals;

import java.util.Arrays;
import java.util.List;
import org.junit.Test;

public class SearchMatchTest {
    private final List<String> apps = Arrays.asList("Play Store", "YouTube", "YouTube Music", "Zapla TV", "Şahin İzle", "Ayarlar");

    @Test public void startOfNameFirstThenWords() {
        assertEquals(Arrays.asList(1, 2), SearchMatch.rank(apps, "you", 9));
        assertEquals(Arrays.asList(2), SearchMatch.rank(apps, "music", 9));
        assertEquals(Arrays.asList(3), SearchMatch.rank(apps, "tv", 9));
    }

    @Test public void turkishLettersAndSpacesFold() {
        assertEquals(Arrays.asList(4), SearchMatch.rank(apps, "sahin izle", 9));
        assertEquals(Arrays.asList(4), SearchMatch.rank(apps, "İZLE", 9));
        assertEquals(Arrays.asList(1, 2), SearchMatch.rank(apps, "you tube", 9));
    }

    @Test public void nothingForEmptyOrOneLetterInside() {
        assertEquals(0, SearchMatch.rank(apps, "", 9).size());
        assertEquals(0, SearchMatch.score("Zapla TV", "p"));
        assertEquals(1, SearchMatch.rank(apps, "a", 1).size());
    }
}
