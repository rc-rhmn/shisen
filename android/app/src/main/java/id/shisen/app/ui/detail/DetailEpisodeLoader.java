package id.shisen.app.ui.detail;

import android.os.Handler;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ExecutorService;

import id.shisen.app.R;
import id.shisen.app.data.cache.FeedCache;
import id.shisen.app.data.db.MenatapDatabase;
import id.shisen.app.data.model.Anime;
import id.shisen.app.data.model.Episode;
import id.shisen.app.data.service.AniChanClient;
import id.shisen.app.data.service.HiAnimeClient;
import id.shisen.app.data.service.MiruroClient;
import id.shisen.app.data.service.OtakudesuScraper;
import id.shisen.app.data.service.StreamResolver;
import id.shisen.app.data.service.TokuplayClient;
import id.shisen.app.ui.player.PlaybackDataHolder;
import id.shisen.app.util.TitleMatcher;

/** Loader resolusi daftar episode multi-sumber (Miruro -> HiAnime -> AniChan -> Otakudesu / Tokuplay) dan merge unduhan lokal. */
public class DetailEpisodeLoader {

    private final DetailActivity host;
    private final Handler mainHandler;
    private final ExecutorService dbIo;

    public DetailEpisodeLoader(DetailActivity host, Handler mainHandler, ExecutorService dbIo) {
        this.host = host;
        this.mainHandler = mainHandler;
        this.dbIo = dbIo;
    }

    private void setEpisodesLoadingVisible(boolean visible) {
        ProgressBar pb = host.getEpisodesLoadingBar();
        if (pb != null) {
            pb.setVisibility(visible ? View.VISIBLE : View.GONE);
        }
    }

    public static List<Episode> mergeCompletedLocalDownloads(List<Episode> baseEpisodes, String slug,
                                                             List<MenatapDatabase.DownloadRecord> localDownloads) {
        List<Episode> merged = new ArrayList<>();
        Set<Integer> existingNums = new HashSet<>();
        if (baseEpisodes != null) {
            for (Episode ep : baseEpisodes) {
                if (ep != null && existingNums.add(ep.number)) {
                    merged.add(ep);
                }
            }
        }
        boolean addedLocal = false;
        if (localDownloads != null) {
            for (MenatapDatabase.DownloadRecord rec : localDownloads) {
                if (rec != null && rec.status == MenatapDatabase.DownloadRecord.STATUS_COMPLETED
                        && existingNums.add(rec.epNumber)) {
                    Episode ep = new Episode(rec.epNumber);
                    ep.slug = (slug != null ? slug : "") + "-episode-" + rec.epNumber;
                    ep.title = rec.epTitle;
                    merged.add(ep);
                    addedLocal = true;
                }
            }
        }
        if (addedLocal) {
            Collections.sort(merged, (a, b) -> Integer.compare(a.number, b.number));
        }
        return merged;
    }

    public void loadAccurateEpisodes() {
        Anime anime = host.getAnime();
        if (anime == null) return;
        dbIo.execute(() -> {
            if (host.isFinishing() || host.isDestroyed()) return;
            FeedCache.syncAiringProgress(anime);
            boolean isReleasing = "RELEASING".equalsIgnoreCase(anime.status) || "AIRING".equalsIgnoreCase(anime.status);
            boolean isNotYetReleased = "NOT_YET_RELEASED".equalsIgnoreCase(anime.status) ||
                    (isReleasing && anime.nextAiringEpisode == 1 && anime.airedEpisodesCount == 0);
            List<MenatapDatabase.DownloadRecord> localDls = host.getLocalDownloadsForCurrentAnime();

            if (isNotYetReleased) {
                List<Episode> localOnly = mergeCompletedLocalDownloads(null, anime.slug, localDls);
                mainHandler.post(() -> {
                    if (host.isFinishing() || host.isDestroyed()) return;
                    host.setupEpisodeData(localOnly);
                    setEpisodesLoadingVisible(false);
                    if (!localOnly.isEmpty()) {
                        host.triggerAutoPlayIfPending();
                    }
                });
                return;
            }

            // Safe airing count (anti-overflow on on-going anime)
            int safeAiredCount = 1;
            if (isReleasing) {
                if (anime.nextAiringEpisode > 1) {
                    safeAiredCount = anime.nextAiringEpisode - 1;
                } else if (anime.airedEpisodesCount > 0) {
                    safeAiredCount = anime.airedEpisodesCount;
                }
            } else {
                if ("MOVIE".equalsIgnoreCase(anime.format)) {
                    safeAiredCount = 1;
                } else if (anime.episodesCount > 0) {
                    safeAiredCount = anime.episodesCount;
                } else if (anime.airedEpisodesCount > 0) {
                    safeAiredCount = anime.airedEpisodesCount;
                } else {
                    safeAiredCount = 12;
                }
            }

            List<Episode> cachedEps = FeedCache.getInstance(host).getCachedEpisodes(anime.slug);
            boolean hasCachedEps = (cachedEps != null && !cachedEps.isEmpty());
            boolean hasMiruroEpIds = false;
            if (hasCachedEps) {
                for (Episode ep : cachedEps) {
                    if (ep != null && ep.epId != null && !ep.epId.isEmpty()
                            && ("miruro".equalsIgnoreCase(ep.provider) || ep.epId.contains("::"))) {
                        hasMiruroEpIds = true;
                        break;
                    }
                }
                List<Episode> mergedCached = mergeCompletedLocalDownloads(cachedEps, anime.slug, localDls);
                mainHandler.post(() -> {
                    if (host.isFinishing() || host.isDestroyed()) return;
                    anime.airedEpisodesCount = Math.max(anime.airedEpisodesCount, mergedCached.size());
                    host.setupEpisodeData(mergedCached);
                    setEpisodesLoadingVisible(false);
                });

                if (host.isTokuplay()) {
                    mainHandler.post(() -> {
                        if (!host.isFinishing() && !host.isDestroyed()) host.triggerAutoPlayIfPending();
                    });
                } else {
                    // Jika anime tamat (FINISHED) dan memiliki epId Miruro valid -> skip scraping 100%!
                    if ("FINISHED".equalsIgnoreCase(anime.status) && hasMiruroEpIds && cachedEps.size() >= safeAiredCount) {
                        mainHandler.post(() -> {
                            if (!host.isFinishing() && !host.isDestroyed()) host.triggerAutoPlayIfPending();
                        });
                        return;
                    }

                    // Jika anime on-going, cache sudah lengkap hingga episode terakhir tayang, dan belum jam rilis berikutnya -> skip!
                    long nowSec = System.currentTimeMillis() / 1000L;
                    if (cachedEps.size() >= safeAiredCount && anime.airingAt > 0 && nowSec < anime.airingAt && hasMiruroEpIds) {
                        mainHandler.post(() -> {
                            if (!host.isFinishing() && !host.isDestroyed()) host.triggerAutoPlayIfPending();
                        });
                        return;
                    }
                }
            }

            if (host.isTokuplay()) {
                if (!hasCachedEps) {
                    List<Episode> localTokuEps = mergeCompletedLocalDownloads(null, anime.slug, localDls);
                    mainHandler.post(() -> {
                        if (host.isFinishing() || host.isDestroyed()) return;
                        if (!localTokuEps.isEmpty()) {
                            host.setupEpisodeData(localTokuEps);
                            host.triggerAutoPlayIfPending();
                        }
                        setEpisodesLoadingVisible(true);
                    });
                }
                TokuplayClient.getEpisodes(host, anime.slug, new TokuplayClient.Callback<List<Episode>>() {
                    @Override
                    public void onSuccess(List<Episode> episodes) {
                        if (host.isFinishing() || host.isDestroyed()) return;
                        if (episodes != null && !episodes.isEmpty()) {
                            applyLoadedEpisodes(null, episodes);
                        } else {
                            mainHandler.post(() -> {
                                if (host.isFinishing() || host.isDestroyed()) return;
                                setEpisodesLoadingVisible(false);
                            });
                        }
                    }

                    @Override
                    public void onError(Throwable t) {
                        mainHandler.post(() -> {
                            if (host.isFinishing() || host.isDestroyed()) return;
                            setEpisodesLoadingVisible(false);
                            if (host.getAllEpisodeList().isEmpty()) {
                                Toast.makeText(host, R.string.error_load_tokusatsu, Toast.LENGTH_SHORT).show();
                            }
                        });
                    }
                });
                return;
            }

            if (!hasCachedEps) {
                List<Episode> dummyList = new ArrayList<>();
                for (int i = 1; i <= safeAiredCount; i++) {
                    Episode ep = new Episode(i);
                    ep.slug = anime.slug + "-episode-" + i;
                    dummyList.add(ep);
                }
                List<Episode> mergedDummy = mergeCompletedLocalDownloads(dummyList, anime.slug, localDls);
                mainHandler.post(() -> {
                    if (host.isFinishing() || host.isDestroyed()) return;
                    host.setupEpisodeData(mergedDummy);
                    setEpisodesLoadingVisible(true);
                });
            }

            // TIER 1: Miruro (Primary) -> fallback HiAnime -> AniChan -> Otakudesu
            final int miruroEpHint = (isReleasing && anime.nextAiringEpisode > 1)
                    ? safeAiredCount
                    : (anime.episodesCount > 0 ? anime.episodesCount : 0);
            MiruroClient.resolveMiruroId(anime, new MiruroClient.Callback<String>() {
                @Override
                public void onSuccess(String miruroId) {
                    if (host.isFinishing() || host.isDestroyed()) return;
                    if (miruroId == null || miruroId.isEmpty()) {
                        fetchHiAnimeFallback();
                        return;
                    }
                    StreamResolver.cacheMiruroId(anime, miruroId);
                    MiruroClient.getEpisodes(miruroId, miruroEpHint, new MiruroClient.Callback<List<Episode>>() {
                        @Override
                        public void onSuccess(List<Episode> miruroEpisodes) {
                            if (host.isFinishing() || host.isDestroyed()) return;
                            List<Episode> filtered = filterAccurateEpisodes(miruroEpisodes);
                            if (!filtered.isEmpty()) {
                                applyLoadedEpisodes(null, filtered);
                                return;
                            }
                            fetchHiAnimeFallback();
                        }

                        @Override
                        public void onError(Throwable t) {
                            if (!host.isFinishing() && !host.isDestroyed()) fetchHiAnimeFallback();
                        }
                    });
                }

                @Override
                public void onError(Throwable t) {
                    if (!host.isFinishing() && !host.isDestroyed()) fetchHiAnimeFallback();
                }
            });
        });
    }

    // TIER 2 Fallback: HiAnime
    private void fetchHiAnimeFallback() {
        Anime anime = host.getAnime();
        if (anime == null) return;
        String primaryTitle = (anime.title != null && !anime.title.isEmpty() && !"null".equalsIgnoreCase(anime.title))
                ? anime.title : anime.romajiTitle;
        final String targetQuery = primaryTitle != null ? primaryTitle : "Anime";
        final String altQuery = (anime.romajiTitle != null && !anime.romajiTitle.isEmpty() && !"null".equalsIgnoreCase(anime.romajiTitle))
                ? anime.romajiTitle : "";
        final String cleanTarget = TitleMatcher.cleanSearchQuery(targetQuery);
        final String primarySearch = (!cleanTarget.isEmpty()) ? cleanTarget : targetQuery;

        HiAnimeClient.searchAnime(primarySearch, new HiAnimeClient.Callback<List<Anime>>() {
            @Override
            public void onSuccess(List<Anime> results) {
                if (host.isFinishing() || host.isDestroyed()) return;
                String matchedSlug = pickBestSlug(results, targetQuery, altQuery);
                if (matchedSlug != null) {
                    fetchHiAnimeEpisodes(matchedSlug);
                } else if (!altQuery.isEmpty() && !altQuery.equalsIgnoreCase(targetQuery)) {
                    String cleanAlt = TitleMatcher.cleanSearchQuery(altQuery);
                    String altSearch = (!cleanAlt.isEmpty()) ? cleanAlt : altQuery;
                    HiAnimeClient.searchAnime(altSearch, new HiAnimeClient.Callback<List<Anime>>() {
                        @Override
                        public void onSuccess(List<Anime> res2) {
                            if (host.isFinishing() || host.isDestroyed()) return;
                            String matched2 = pickBestSlug(res2, targetQuery, altQuery);
                            if (matched2 != null) {
                                fetchHiAnimeEpisodes(matched2);
                            } else {
                                fetchAniChanFallback();
                            }
                        }

                        @Override
                        public void onError(Throwable t) {
                            if (!host.isFinishing() && !host.isDestroyed()) fetchAniChanFallback();
                        }
                    });
                } else {
                    fetchAniChanFallback();
                }
            }

            @Override
            public void onError(Throwable t) {
                if (!host.isFinishing() && !host.isDestroyed()) fetchAniChanFallback();
            }
        });
    }

    private void fetchHiAnimeEpisodes(String matchedSlug) {
        HiAnimeClient.getEpisodes(matchedSlug, new HiAnimeClient.Callback<List<Episode>>() {
            @Override
            public void onSuccess(List<Episode> hiEpisodes) {
                if (host.isFinishing() || host.isDestroyed()) return;
                List<Episode> filtered = filterAccurateEpisodes(hiEpisodes);
                if (!filtered.isEmpty()) {
                    applyLoadedEpisodes(matchedSlug, filtered);
                    return;
                }
                fetchAniChanFallback();
            }

            @Override
            public void onError(Throwable t) {
                if (!host.isFinishing() && !host.isDestroyed()) fetchAniChanFallback();
            }
        });
    }

    // TIER 3 Fallback: AniChan
    private void fetchAniChanFallback() {
        Anime anime = host.getAnime();
        if (anime == null || anime.id <= 0) {
            fetchOtakudesuFallback();
            return;
        }

        AniChanClient.getEpisodes(anime.id, new AniChanClient.Callback<List<Episode>>() {
            @Override
            public void onSuccess(List<Episode> aniChanEps) {
                if (host.isFinishing() || host.isDestroyed()) return;
                List<Episode> filtered = filterAccurateEpisodes(aniChanEps);
                if (!filtered.isEmpty()) {
                    applyLoadedEpisodes(null, filtered);
                    return;
                }
                fetchOtakudesuFallback();
            }

            @Override
            public void onError(Throwable t) {
                if (!host.isFinishing() && !host.isDestroyed()) fetchOtakudesuFallback();
            }
        });
    }

    private void finishEpisodesLoading() {
        mainHandler.post(() -> {
            if (host.isFinishing() || host.isDestroyed()) return;
            setEpisodesLoadingVisible(false);
            host.triggerAutoPlayIfPending();
        });
    }

    // TIER 4 Fallback: Otakudesu
    private void fetchOtakudesuFallback() {
        Anime anime = host.getAnime();
        String rawTitle = (anime != null && anime.romajiTitle != null && !anime.romajiTitle.isEmpty() && !"null".equalsIgnoreCase(anime.romajiTitle))
                ? anime.romajiTitle : (anime != null ? anime.title : null);
        if (rawTitle == null || rawTitle.trim().isEmpty() || "null".equalsIgnoreCase(rawTitle.trim())) {
            finishEpisodesLoading();
            return;
        }
        String cleaned = rawTitle.replaceAll("(?i)\\b(season|part|s\\d+|2nd|3rd|4th)\\b", "").trim();
        final String searchTitle = cleaned.isEmpty() ? rawTitle.trim() : cleaned;

        OtakudesuScraper.searchAnime(searchTitle, new OtakudesuScraper.Callback<List<Anime>>() {
            @Override
            public void onSuccess(List<Anime> results) {
                if (host.isFinishing() || host.isDestroyed()) return;
                if (results != null && !results.isEmpty()) {
                    String matchedSlug = TitleMatcher.pickBestSlug(results, anime, anime.title, anime.romajiTitle);
                    if (matchedSlug == null) {
                        finishEpisodesLoading();
                        return;
                    }
                    OtakudesuScraper.getEpisodes(matchedSlug, new OtakudesuScraper.Callback<List<Episode>>() {
                        @Override
                        public void onSuccess(List<Episode> otakuEpisodes) {
                            if (host.isFinishing() || host.isDestroyed()) return;
                            List<Episode> filtered = filterAccurateEpisodes(otakuEpisodes);
                            if (!filtered.isEmpty()) {
                                applyLoadedEpisodes(null, filtered);
                            } else {
                                finishEpisodesLoading();
                            }
                        }

                        @Override
                        public void onError(Throwable t) {
                            finishEpisodesLoading();
                        }
                    });
                } else {
                    finishEpisodesLoading();
                }
            }

            @Override
            public void onError(Throwable t) {
                finishEpisodesLoading();
            }
        });
    }

    private List<Episode> filterAccurateEpisodes(List<Episode> rawList) {
        Anime anime = host.getAnime();
        if (rawList == null || rawList.isEmpty() || anime == null) return new ArrayList<>();
        boolean isReleasing = "RELEASING".equalsIgnoreCase(anime.status) || "AIRING".equalsIgnoreCase(anime.status);
        int maxAired = Integer.MAX_VALUE;
        if (isReleasing) {
            if (anime.nextAiringEpisode > 1) {
                maxAired = anime.nextAiringEpisode - 1;
            } else if (anime.airedEpisodesCount > 0) {
                maxAired = anime.airedEpisodesCount;
            }
        }

        List<Episode> result = new ArrayList<>();
        for (Episode ep : rawList) {
            if (isReleasing && maxAired < Integer.MAX_VALUE && ep.number > maxAired) {
                continue;
            }
            result.add(ep);
        }
        return result;
    }

    private String pickBestSlug(List<Anime> list, String target, String alt) {
        return TitleMatcher.pickBestSlug(list, host.getAnime(), target, alt);
    }

    private void applyLoadedEpisodes(String matchedSlug, List<Episode> filtered) {
        Anime anime = host.getAnime();
        if (anime == null || filtered == null || filtered.isEmpty()) return;
        if (matchedSlug != null && !matchedSlug.isEmpty()) {
            StreamResolver.cacheSlug(anime.slug, matchedSlug);
            if (anime.id > 0) StreamResolver.cacheSlug(String.valueOf(anime.id), matchedSlug);
        }
        FeedCache.getInstance(host).saveEpisodeList(anime.slug, filtered);
        List<Episode> merged = mergeCompletedLocalDownloads(
                filtered, anime.slug, host.getLocalDownloadsForCurrentAnime());
        mainHandler.post(() -> {
            if (host.isFinishing() || host.isDestroyed()) return;
            setEpisodesLoadingVisible(false);
            anime.airedEpisodesCount = merged.size();
            host.setupEpisodeData(merged);

            Anime playingAnime = PlaybackDataHolder.getAnime();
            if (PlaybackDataHolder.hasData() && playingAnime != null &&
                    ((anime.id > 0 && playingAnime.id == anime.id)
                            || (anime.slug != null && Objects.equals(anime.slug, playingAnime.slug)))) {
                PlaybackDataHolder.set(anime, host.getAllEpisodeList(), PlaybackDataHolder.getIndex());
            }
            host.triggerAutoPlayIfPending();
        });
    }
}
