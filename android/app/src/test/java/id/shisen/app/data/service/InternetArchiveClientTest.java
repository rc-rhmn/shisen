package id.shisen.app.data.service;

import org.junit.Test;

import java.util.List;

import id.shisen.app.data.model.Anime;
import id.shisen.app.data.model.StreamSource;
import id.shisen.app.data.model.SubtitleTrack;

import static org.junit.Assert.*;

public class InternetArchiveClientTest {

    @Test
    public void extractEpisodeNumber_parsesTekkenChinmiAndIgnoresYearOrCrc() {
        assertEquals(1, InternetArchiveClient.extractEpisodeNumber("[kuli][Tekken_Chinmi][01][VHSRIP][DIVX5_MP3x2][0525F9B0].mp4"));
        assertEquals(15, InternetArchiveClient.extractEpisodeNumber("[kuli][Tekken_Chinmi][15][VHSRIP][DIVX5_MP3x2][61D29627].mp4"));
        assertEquals(20, InternetArchiveClient.extractEpisodeNumber("[Sub-Roro] Tekken Chinmi - 20 [MASSI Upload Team].mp4"));
        assertEquals(12, InternetArchiveClient.extractEpisodeNumber("Tekken Chinmi 1988 Episode 12.mp4"));
    }

    @Test
    public void parseCandidateIdentifiers_prioritizesJapaneseOverNonEnDubAndFiltersMismatch() {
        Anime anime = new Anime();
        anime.title = "Iron Fist Chinmi";
        anime.romajiTitle = "Tekken Chinmi";
        anime.nativeTitle = "鉄拳チンミ";

        String json = "{\"response\":{\"docs\":["
                + "{\"identifier\":\"SubRoroTekkenChinmi15MASSIUploadTeam\",\"title\":\"[ Sub Roro] Tekken Chinmi\",\"description\":\"RORO\"},"
                + "{\"identifier\":\"1988-chinmi__tv\",\"title\":\"[1988] Chinmi_鐵拳小子(鉄拳チンミ)_TV\",\"description\":\"Language: Japanese raw TV broadcast Tekken Chinmi\"},"
                + "{\"identifier\":\"unrelated-anime-99\",\"title\":\"Naruto Shippuden\",\"description\":\"Anime\"}"
                + "]}}";

        List<String> ids = InternetArchiveClient.parseCandidateIdentifiers(json, anime);
        assertEquals(2, ids.size());
        assertEquals("1988-chinmi__tv", ids.get(0));
        assertEquals("SubRoroTekkenChinmi15MASSIUploadTeam", ids.get(1));
    }

    @Test
    public void resolveEpisodeFromMetadata_extractsMp4UrlAndSubTrack() {
        String meta = "{\"files\":["
                + "{\"name\":\"1988-chinmi__tv.thumbs/thumb_0001.jpg\",\"source\":\"derivative\"},"
                + "{\"name\":\"[kuli][Tekken_Chinmi][01][VHSRIP][DIVX5_MP3x2][0525F9B0].mkv\",\"source\":\"original\"},"
                + "{\"name\":\"[kuli][Tekken_Chinmi][01][VHSRIP][DIVX5_MP3x2][0525F9B0].mp4\",\"source\":\"derivative\"},"
                + "{\"name\":\"Tekken Chinmi 01 [en].srt\",\"source\":\"original\"},"
                + "{\"name\":\"[kuli][Tekken_Chinmi][20][VHSRIP][DIVX5_MP3x2][ABCDEF12].mp4\",\"source\":\"original\"}"
                + "]}";

        StreamSource ep1 = InternetArchiveClient.resolveEpisodeFromMetadata("1988-chinmi__tv", meta, 1);
        assertNotNull(ep1);
        assertFalse(ep1.isHls);
        assertTrue(ep1.url.endsWith("%5B01%5D%5BVHSRIP%5D%5BDIVX5_MP3x2%5D%5B0525F9B0%5D.mp4"));
        assertEquals(1, ep1.subtitles.size());
        assertEquals("en", ep1.subtitles.get(0).lang);

        StreamSource ep20 = InternetArchiveClient.resolveEpisodeFromMetadata("1988-chinmi__tv", meta, 20);
        assertNotNull(ep20);
        assertTrue(ep20.url.contains("%5B20%5D"));
    }

    @Test
    public void parseViewArchiveHtml_extractsJapaneseSrtFromRarIndex() {
        String html = "<pre>"
                + "<a href=\"//archive.org/download/1988-chinmi__tv/1988-chinmi__tv%20sub%20jp.rar/1988-chinmi__tv%20sub%20jp%2F%5Bkuli%5D%5BTekken_Chinmi%5D%5B01%5D%5BVHSRIP%5D%5B0525F9B0%5D.srt\">1988-chinmi__tv sub jp/[kuli][Tekken_Chinmi][01][VHSRIP][0525F9B0].srt</a>"
                + "<a href=\"//archive.org/download/1988-chinmi__tv/1988-chinmi__tv%20sub%20jp.rar/1988-chinmi__tv%20sub%20jp%2F%5Bkuli%5D%5BTekken_Chinmi%5D%5B02%5D%5BVHSRIP%5D%5B81BCFF8E%5D.srt\">1988-chinmi__tv sub jp/[kuli][Tekken_Chinmi][02][VHSRIP][81BCFF8E].srt</a>"
                + "</pre>";

        List<SubtitleTrack> tracks = InternetArchiveClient.parseViewArchiveHtml(html, "1988-chinmi__tv sub jp.rar", 1);
        assertEquals(1, tracks.size());
        assertEquals("ja", tracks.get(0).lang);
        assertTrue(tracks.get(0).url.startsWith("https://archive.org/download/"));
        assertTrue(tracks.get(0).label.startsWith("[JA]"));
    }

    @Test
    public void parseCandidateIdentifiers_penalizesEngDubBelowJapaneseRaw() {
        Anime anime = new Anime();
        anime.title = "Super Yo-Yo";
        anime.romajiTitle = "Chousoku Spinner";

        String json = "{\"response\":{\"docs\":["
                + "{\"identifier\":\"superyoyo\",\"title\":\"Chousoku Spinner (Super YoYo) eng dub\",\"description\":\"English dub upload\"},"
                + "{\"identifier\":\"18-d-chousoku-spinner-super-yo-yo\",\"title\":\"Super YoYo / Chousoku Spinner Anime [RAW, JP Audio]\",\"description\":\"Japanese audio raw\"}"
                + "]}}";

        List<String> ids = InternetArchiveClient.parseCandidateIdentifiers(json, anime);
        assertEquals(2, ids.size());
        assertEquals("18-d-chousoku-spinner-super-yo-yo", ids.get(0));
        assertEquals("superyoyo", ids.get(1));
    }

    @Test
    public void extractEpisodeNumber_parsesJapanesePrefixAndSetsRawAudioType() {
        assertEquals(1, InternetArchiveClient.extractEpisodeNumber("超速スピナー 01 ヨーヨーとの出会い (Chousoku Spinner) (Super YoYo).mp4"));
        assertEquals(12, InternetArchiveClient.extractEpisodeNumber("Gakkou_no_Kaidan_12v2_[RAW].mkv"));

        String meta = "{\"files\":[{\"name\":\"超速スピナー 01 ヨーヨーとの出会い (Chousoku Spinner).mp4\",\"source\":\"original\"}]}";
        StreamSource src = InternetArchiveClient.resolveEpisodeFromMetadata("18-d-chousoku-spinner-super-yo-yo", meta, 1);
        assertNotNull(src);
        assertEquals("raw", src.audioType);
        assertEquals("archive", src.provider);
    }

    @Test
    public void getCuratedIdentifiersForAnime_mapsDubHeavyTitlesCleanly() {
        Anime ghost = new Anime();
        ghost.title = "Ghost Stories";
        assertTrue(InternetArchiveClient.getCuratedIdentifiersForAnime(ghost).contains("gakkou-no-kaidan_202306"));

        Anime bistro = new Anime();
        bistro.title = "Fighting Foodons";
        assertTrue(InternetArchiveClient.getCuratedIdentifiersForAnime(bistro).contains("bistro-recipe"));

        Anime ag = new Anime();
        ag.title = "Pokemon: Advanced Generation";
        List<String> agIds = InternetArchiveClient.getCuratedIdentifiersForAnime(ag);
        assertEquals(1, agIds.size());
        assertEquals("stitchix-pokemon-pocket-monsters-advanced-generation-ag-001-193-raw", agIds.get(0));
    }
}
