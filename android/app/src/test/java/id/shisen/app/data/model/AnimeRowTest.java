package id.shisen.app.data.model;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class AnimeRowTest {

    @Test
    public void episodeRowCarriesItemsAndKind() {
        List<Anime> items = new ArrayList<>();
        Anime one = new Anime();
        one.slug = "a";
        items.add(one);

        Anime row = Anime.createEpisodeRow("EPISODE BARU", "sub", items);

        assertTrue(row.isEpisodeRow);
        assertFalse(row.isContinueRow);
        assertEquals(1, row.rowItems.size());
    }

    @Test
    public void continueAndEpisodeRowsAreNotVisuallyEquivalent() {
        Anime cont = Anime.createContinueRow("LANJUT TONTON", "a", new ArrayList<>());
        Anime ep = Anime.createEpisodeRow("EPISODE BARU", "b", new ArrayList<>());
        assertFalse(cont.isVisuallyEquivalent(ep));
    }

    @Test
    public void rowEquivalenceDetectsItemChanges() {
        List<Anime> a = new ArrayList<>();
        Anime one = new Anime();
        one.slug = "a";
        one.title = "A";
        a.add(one);
        Anime rowA = Anime.createEpisodeRow("EPISODE BARU", "sub", a);

        List<Anime> b = new ArrayList<>();
        Anime other = new Anime();
        other.slug = "b";
        other.title = "B";
        b.add(other);
        Anime rowB = Anime.createEpisodeRow("EPISODE BARU", "sub", b);

        assertTrue(rowA.isVisuallyEquivalent(Anime.createEpisodeRow("EPISODE BARU", "sub", a)));
        assertFalse(rowA.isVisuallyEquivalent(rowB));
    }
}
