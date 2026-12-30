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

    @Test
    public void extractMatchingSubFromZip_rejectsWrongEpisodeAndSkipsMacOsx() throws Exception {
        java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
        try (java.util.zip.ZipOutputStream zos = new java.util.zip.ZipOutputStream(baos)) {
            zos.putNextEntry(new java.util.zip.ZipEntry("__MACOSX/._ep01.srt"));
            zos.write("junk".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            zos.closeEntry();

            zos.putNextEntry(new java.util.zip.ZipEntry("Anime - 01.srt"));
            zos.write("EP1_CONTENT".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            zos.closeEntry();

            zos.putNextEntry(new java.util.zip.ZipEntry("Anime - 02.signs.ass"));
            zos.write("SIGNS2".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            zos.closeEntry();

            zos.putNextEntry(new java.util.zip.ZipEntry("Anime - 02.ass"));
            zos.write("EP2_FULL".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            zos.closeEntry();
        }
        byte[] zipBytes = baos.toByteArray();

        assertEquals("EP2_FULL", KitsunekkoClient.extractMatchingSubFromZip(zipBytes, 2));
        assertNull(KitsunekkoClient.extractMatchingSubFromZip(zipBytes, 14));
    }

    @Test(expected = java.io.IOException.class)
    public void extractMatchingSubFromZip_rejectsTooManyEntries() throws Exception {
        java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
        try (java.util.zip.ZipOutputStream zos = new java.util.zip.ZipOutputStream(baos)) {
            for (int i = 1; i <= 205; i++) {
                zos.putNextEntry(new java.util.zip.ZipEntry("Anime - " + i + ".srt"));
                zos.write("x".getBytes(java.nio.charset.StandardCharsets.UTF_8));
                zos.closeEntry();
            }
        }
        KitsunekkoClient.extractMatchingSubFromZip(baos.toByteArray(), 999);
    }

    @Test
    public void extractMatchingSubFromZip_skipsReadingNonMatchingOversizedEntry() throws Exception {
        java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
        try (java.util.zip.ZipOutputStream zos = new java.util.zip.ZipOutputStream(baos)) {
            zos.putNextEntry(new java.util.zip.ZipEntry("Anime - 01.srt"));
            zos.write("EP1".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            zos.closeEntry();

            // Entry ep 03 melebihi 5 MB, namun harus dilewati tanpa dibaca saat mencari ep 02
            zos.putNextEntry(new java.util.zip.ZipEntry("Anime - 03.srt"));
            byte[] zeros = new byte[64 * 1024];
            for (int i = 0; i < 90; i++) zos.write(zeros); // ~5.76 MB
            zos.closeEntry();

            zos.putNextEntry(new java.util.zip.ZipEntry("Anime - 02.srt"));
            zos.write("EP2_OK".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            zos.closeEntry();
        }
        assertEquals("EP2_OK", KitsunekkoClient.extractMatchingSubFromZip(baos.toByteArray(), 2));
    }
}
