package id.shisen.app.data.service;

import org.junit.Test;

import id.shisen.app.data.model.Anime;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FavoriteEpisodeUpdaterTest {

    @Test
    public void testNewEpisodeOnlyWhenLatestIsAheadOfWatched() {
        assertTrue(FavoriteEpisodeUpdater.isNewEpisode(12, 11));
        assertFalse(FavoriteEpisodeUpdater.isNewEpisode(12, 12));
        assertFalse(FavoriteEpisodeUpdater.isNewEpisode(12, 15));
        assertFalse(FavoriteEpisodeUpdater.isNewEpisode(0, 0));
    }

    @Test
    public void testOnlyAiringSeriesCanHaveNewEpisodeBadge() {
        Anime airing = new Anime();
        airing.format = "TV";
        airing.status = "RELEASING";
        airing.airedEpisodesCount = 12;
        assertTrue(FavoriteEpisodeUpdater.isNewEpisodeFor(airing, 11));

        Anime finished = new Anime();
        finished.format = "TV";
        finished.status = "FINISHED";
        finished.airedEpisodesCount = 12;
        assertFalse(FavoriteEpisodeUpdater.isNewEpisodeFor(finished, 1));

        Anime movie = new Anime();
        movie.format = "MOVIE";
        movie.status = "RELEASING";
        movie.airedEpisodesCount = 1;
        assertFalse(FavoriteEpisodeUpdater.isNewEpisodeFor(movie, 0));

        assertFalse(FavoriteEpisodeUpdater.isNewEpisodeFor(null, 0));
    }

    @Test
    public void testComputeLatestEpisodeFromAniListFields() {
        assertEquals(11, AniListClient.computeLatestEpisode("RELEASING", 0, 12));
        assertEquals(24, AniListClient.computeLatestEpisode("FINISHED", 24, 0));
        assertEquals(0, AniListClient.computeLatestEpisode("RELEASING", 0, 0));
        assertEquals(0, AniListClient.computeLatestEpisode("NOT_YET_RELEASED", 0, 1));
        assertEquals(0, AniListClient.computeLatestEpisode("RELEASING", 12, 1));
    }
}
