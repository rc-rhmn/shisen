package id.shisen.app.data.subtitle;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.*;

public class KitsunekkoClientTest {

    @Test
    public void pickBestAnimeDir_matchesAliasesAndZeroTwoVariant() {
        List<KitsunekkoClient.DirItem> dirs = Arrays.asList(
                new KitsunekkoClient.DirItem("Ghost at School (Gakkou No Kaidan)", "dir?dir=subtitles%2Fjapanese%2FGhost_at_School"),
                new KitsunekkoClient.DirItem("Digimon Adventure Zero Two", "dir?dir=subtitles%2Fjapanese%2FDigimon_Adventure_Zero_Two"),
                new KitsunekkoClient.DirItem("Pokemon Diamond And Perl", "dir?dir=subtitles%2Fjapanese%2FPokemon_Diamond_And_Perl"),
                new KitsunekkoClient.DirItem("Digimon Adventure Tri.", "dir?dir=subtitles%2Fjapanese%2FDigimon_Adventure_Tri"),
                new KitsunekkoClient.DirItem("Metal Fight Beyblade Baku", "dir?dir=subtitles%2Fjapanese%2FMetal_Fight_Beyblade_Baku")
        );

        KitsunekkoClient.DirItem ghost = KitsunekkoClient.pickBestAnimeDir(dirs, "Ghost Stories");
        assertNotNull(ghost);
        assertEquals("Ghost at School (Gakkou No Kaidan)", ghost.name);

        KitsunekkoClient.DirItem digimon02 = KitsunekkoClient.pickBestAnimeDir(dirs, "Digimon Adventure 02");
        assertNotNull(digimon02);
        assertEquals("Digimon Adventure Zero Two", digimon02.name);

        KitsunekkoClient.DirItem dp = KitsunekkoClient.pickBestAnimeDir(dirs, "Pokemon Diamond & Pearl");
        assertNotNull(dp);
        assertEquals("Pokemon Diamond And Perl", dp.name);

        KitsunekkoClient.DirItem tri = KitsunekkoClient.pickBestAnimeDir(dirs, "Digimon Adventure tri. 1: Saikai");
        assertNotNull(tri);
        assertEquals("Digimon Adventure Tri.", tri.name);

        KitsunekkoClient.DirItem masters = KitsunekkoClient.pickBestAnimeDir(dirs, "Beyblade: Metal Masters");
        assertNotNull(masters);
        assertEquals("Metal Fight Beyblade Baku", masters.name);
    }
}
