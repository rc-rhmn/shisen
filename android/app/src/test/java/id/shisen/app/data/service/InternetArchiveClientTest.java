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

    @Test
    public void bakugan2007_mapsAll52EpisodesAcrossJapaneseDvdVolumes() {
        Anime bakugan2007 = new Anime();
        bakugan2007.title = "Bakugan Battle Brawlers";
        bakugan2007.romajiTitle = "Bakugan Battle Brawlers";
        assertTrue(InternetArchiveClient.isBakugan2007(bakugan2007));
        assertTrue(InternetArchiveClient.shouldPreferRawArchiveOverAggregator(bakugan2007));

        assertEquals("bakugan-japan-dvd-1", InternetArchiveClient.getCuratedIdentifiersForAnime(bakugan2007, 1).get(0));
        assertEquals("bakugan-japan-dvd-5", InternetArchiveClient.getCuratedIdentifiersForAnime(bakugan2007, 18).get(0));
        assertEquals("bakugan-japan-dvd-13", InternetArchiveClient.getCuratedIdentifiersForAnime(bakugan2007, 52).get(0));

        Anime sequel = new Anime();
        sequel.title = "Bakugan Battle Brawlers: New Vestroia";
        assertFalse(InternetArchiveClient.isBakugan2007(sequel));
        assertFalse(InternetArchiveClient.shouldPreferRawArchiveOverAggregator(sequel));

        String dvd5Meta = "{\"files\":["
                + "{\"name\":\"爆丸 バトルブローラーズ (DVD 5)/爆丸 バトルブローラーズ (DVD 5).mp4\",\"length\":\"5662.0\"},"
                + "{\"name\":\"爆丸 バトルブローラーズ (DVD 5)/爆丸 バトルブローラーズ (DVD 5)2.mp4\",\"length\":\"1416.5\"},"
                + "{\"name\":\"爆丸 バトルブローラーズ (DVD 5)/爆丸 バトルブローラーズ (DVD 5)3.mp4\",\"length\":\"1416.5\"},"
                + "{\"name\":\"爆丸 バトルブローラーズ (DVD 5)/爆丸 バトルブローラーズ (DVD 5)4.mp4\",\"length\":\"1416.5\"},"
                + "{\"name\":\"爆丸 バトルブローラーズ (DVD 5)/爆丸 バトルブローラーズ (DVD 5)5.mp4\",\"length\":\"1417.0\"}"
                + "]}";
        StreamSource ep18 = InternetArchiveClient.resolveEpisodeFromMetadata("bakugan-japan-dvd-5", dvd5Meta, 18);
        assertNotNull(ep18);
        assertEquals("raw", ep18.audioType);
        assertEquals("DVD", ep18.quality);
        assertTrue(ep18.url.endsWith("%28DVD%205%293.mp4"));

        StreamSource ep52 = InternetArchiveClient.resolveEpisodeFromMetadata("bakugan-japan-dvd-13", dvd5Meta.replace("DVD 5", "DVD 13"), 52);
        assertNotNull(ep52);
        assertTrue(ep52.url.endsWith("%28DVD%2013%295.mp4"));
    }

    @Test
    public void extractEpisodeNumber_parsesJapaneseAndHashFormats() {
        assertEquals(1, InternetArchiveClient.extractEpisodeNumber("第01話 冒険の始まり.mp4"));
        assertEquals(12, InternetArchiveClient.extractEpisodeNumber("アニメ 第12話.mkv"));
        assertEquals(1, InternetArchiveClient.extractEpisodeNumber("Idaten Jump #01.mp4"));
        assertEquals(101, InternetArchiveClient.extractEpisodeNumber("Series #101.mp4"));
    }

    @Test
    public void resolveEpisodeFromMetadata_prefersOriginalMp4OverIaAndFiltersNonEnIdJaSubs() {
        String meta = "{"
                + "\"server\":\"ia600001.us.archive.org\","
                + "\"dir\":\"/1/items/gakkou-no-kaidan_202306\","
                + "\"files\":["
                + "{\"name\":\"01. Ghost Stories.ia.mp4\",\"format\":\"MPEG4\"},"
                + "{\"name\":\"01. Ghost Stories.mp4\",\"format\":\"MPEG4\"},"
                + "{\"name\":\"01. Ghost Stories [dual-audio][kuchikirukia].BIG5.ass\",\"format\":\"Unknown\"}"
                + "]"
                + "}";
        StreamSource source = InternetArchiveClient.resolveEpisodeFromMetadata("gakkou-no-kaidan_202306", meta, 1);
        assertNotNull(source);
        assertTrue(source.url.endsWith("01.%20Ghost%20Stories.mp4"));
        assertTrue("Non-EN/ID/JA subtitles like .BIG5.ass must be filtered out", source.subtitles.isEmpty());
    }

    @Test
    public void getCuratedIdentifiers_mapsAddedJapaneseRawSeries() {
        id.shisen.app.data.model.Anime mushrambo = new id.shisen.app.data.model.Anime();
        mushrambo.title = "Mushrambo";
        assertTrue(InternetArchiveClient.getCuratedIdentifiersForAnime(mushrambo)
                .contains("tv-japan-mushrambo-02-raw-dvd-640x-480-x-264-ac-3"));

        id.shisen.app.data.model.Anime dino = new id.shisen.app.data.model.Anime();
        dino.title = "Dinosaur King";
        assertTrue(InternetArchiveClient.getCuratedIdentifiersForAnime(dino)
                .contains("kodai-ouja-kyouryuu-king"));

        id.shisen.app.data.model.Anime chrono = new id.shisen.app.data.model.Anime();
        chrono.title = "Pokemon Chronicles";
        assertTrue(InternetArchiveClient.getCuratedIdentifiersForAnime(chrono)
                .contains("winx-bloom-1980-pocket-monsters-side-story-raw-480p"));

        id.shisen.app.data.model.Anime idaten = new id.shisen.app.data.model.Anime();
        idaten.title = "Idaten Jump";
        assertTrue(InternetArchiveClient.getCuratedIdentifiersForAnime(idaten)
                .contains("r-raws-idaten-jump-20-dvd-640x-480-x-264-10bit-aac-0-fe-1844-e_202110"));
    }
}
