package id.shisen.app.data.service;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.util.Map;

import static org.junit.Assert.*;

public class AniListEpisodeMetaTest {

    @Test
    public void parseStreamingEpisodesJson_extractsNumberTitleAndThumb() throws Exception {
        JSONArray arr = new JSONArray("["
                + "{\"title\":\"Episode 1 - Awakening\",\"thumbnail\":\"https://img.example/ep1.jpg\"},"
                + "{\"title\":\"Ep. 2: The Gate\",\"thumbnail\":\"https://img.example/ep2.jpg\"},"
                + "{\"title\":\"Episode 3 - Empty Thumb\",\"thumbnail\":\"\"}"
                + "]");
        Map<Integer, AniListClient.EpisodeMeta> map = AniListClient.parseStreamingEpisodesJson(arr);
        assertEquals(2, map.size());
        assertEquals("Awakening", map.get(1).title);
        assertEquals("https://img.example/ep1.jpg", map.get(1).thumbnailUrl);
        assertEquals("The Gate", map.get(2).title);
        assertEquals("https://img.example/ep2.jpg", map.get(2).thumbnailUrl);
    }

    @Test
    public void parseAniZipEpisodesJson_extractsNumberTitleAndImage() throws Exception {
        JSONObject root = new JSONObject("{\"episodes\":{"
                + "\"1\":{\"image\":\"https://anizip.example/1.jpg\",\"title\":{\"en\":\"First Step\"}},"
                + "\"2\":{\"image\":\"\",\"title\":{\"en\":\"No Image\"}},"
                + "\"S1\":{\"image\":\"https://anizip.example/s1.jpg\",\"title\":{\"en\":\"Special\"}}"
                + "}}");
        Map<Integer, AniListClient.EpisodeMeta> map = AniListClient.parseAniZipEpisodesJson(root);
        assertEquals(1, map.size());
        assertEquals("First Step", map.get(1).title);
        assertEquals("https://anizip.example/1.jpg", map.get(1).thumbnailUrl);
    }
}
