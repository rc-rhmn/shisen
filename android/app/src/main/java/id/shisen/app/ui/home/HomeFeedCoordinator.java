package id.shisen.app.ui.home;

import android.os.Handler;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import id.shisen.app.R;
import id.shisen.app.data.cache.FeedCache;
import id.shisen.app.data.db.MenatapDatabase;
import id.shisen.app.data.model.Anime;
import id.shisen.app.data.service.AniListClient;
import id.shisen.app.data.service.FavoriteEpisodeUpdater;
import id.shisen.app.data.service.HiAnimeClient;
import id.shisen.app.data.service.MiruroClient;

/** Koordinator pengambilan feed multi-sumber, merge hasil, paginasi lokal, dan kunci cache untuk MainActivity. */
public class HomeFeedCoordinator {

    public interface PrimaryPagedStarter {
        void start(AniListClient.PagedCallback<List<Anime>> callback);
    }

    public interface ExtraFeedStarter {
        void start(AniListClient.Callback<List<Anime>> callback);
    }

    private final MainActivity host;
    private final Handler mainHandler;

    public HomeFeedCoordinator(MainActivity host, Handler mainHandler) {
        this.host = host;
        this.mainHandler = mainHandler;
    }

    private boolean isInvalidRequest(int reqSeq) {
        return reqSeq != host.getFeedLoadSeq() || host.isFinishing() || host.isDestroyed();
    }

    public String buildCacheKey(
            boolean isTokusatsuMode,
            MainActivity.MainTab currentTab,
            String searchQuery,
            int page,
            boolean safeMode,
            String selectedAiringLane,
            int selectedDayOfWeek,
            String filterCatalogSort,
            String filterCatalogYear,
            String filterCatalogSeason,
            String filterCatalogMonth,
            String filterCatalogType,
            String filterCatalogStatus,
            String selectedGenre) {
        if (isTokusatsuMode) return null;
        String safeSuffix = "_safe" + (safeMode ? 1 : 0);
        if (searchQuery != null && !searchQuery.isEmpty()) {
            return "feed_search_" + searchQuery.toLowerCase(Locale.US).trim() + "_p" + page + safeSuffix;
        }
        if (currentTab == MainActivity.MainTab.MUSIM) {
            return "feed_musim_p" + page + safeSuffix;
        } else if (currentTab == MainActivity.MainTab.AIRING) {
            return "feed_airing_" + selectedAiringLane + "_p" + page + safeSuffix;
        } else if (currentTab == MainActivity.MainTab.JADWAL) {
            return "feed_jadwal_" + selectedDayOfWeek + safeSuffix;
        } else if (currentTab == MainActivity.MainTab.KATALOG) {
            return "feed_katalog_" + filterCatalogSort + "_" + filterCatalogYear + "_" + filterCatalogSeason +
                    "_" + filterCatalogMonth + "_" + filterCatalogType + "_" + filterCatalogStatus + "_p" + page + safeSuffix;
        } else if (currentTab == MainActivity.MainTab.GENRE) {
            return "feed_genre_" + selectedGenre + "_p" + page + safeSuffix;
        }
        return null;
    }

    public void searchDualSource(String query, String cacheKey, boolean hasStaleData, int reqSeq) {
        final Object lock = new Object();
        final int[] pending = {3};
        final boolean[] anilistDone = {false};
        final boolean[] hasFirstRender = {false};
        @SuppressWarnings("unchecked")
        final List<Anime>[] anilistRaw = new List[1];
        @SuppressWarnings("unchecked")
        final List<Anime>[] miruroRaw = new List[1];
        @SuppressWarnings("unchecked")
        final List<Anime>[] hiRaw = new List[1];
        final boolean[] hasNext = {false};
        final Throwable[] anilistErr = new Throwable[1];

        Runnable publishSnapshot = () -> {
            if (isInvalidRequest(reqSeq)) return;
            List<Anime> merged;
            boolean next;
            boolean allDone;
            boolean priorRender;
            Throwable err;
            synchronized (lock) {
                next = hasNext[0];
                allDone = (pending[0] == 0);
                priorRender = hasFirstRender[0];
                err = anilistErr[0];
                merged = mergeAnimeLists(anilistRaw[0], miruroRaw[0], hiRaw[0]);
                rankSearchResults(merged, query);
                if (!(allDone && merged.isEmpty() && err != null) && (allDone || !merged.isEmpty())) {
                    hasFirstRender[0] = true;
                }
            }
            if (allDone && merged.isEmpty() && err != null) {
                mainHandler.post(() -> {
                    if (isInvalidRequest(reqSeq)) return;
                    host.setLoading(false);
                    if (!hasStaleData && !priorRender) {
                        Toast.makeText(host, host.getString(R.string.error_search_failed) + ": " + err.getMessage(), Toast.LENGTH_SHORT).show();
                        host.applyPendingTvFocus(false);
                    }
                });
                return;
            }
            if (!allDone && merged.isEmpty()) return;
            if (allDone && cacheKey != null && !merged.isEmpty() && !host.isFinishing() && !host.isDestroyed()) {
                FeedCache.getInstance(host).put(cacheKey, merged, next, merged.size());
            }
            host.displayResults(reqSeq, merged, host.getString(R.string.empty_no_data_title), host.getString(R.string.empty_no_data_desc), 40, next, hasStaleData || priorRender);
        };

        AniListClient.search(query, 1, 40, new AniListClient.PagedCallback<List<Anime>>() {
            @Override
            public void onSuccess(List<Anime> result, boolean next, int total) {
                boolean shouldPublish;
                synchronized (lock) {
                    anilistRaw[0] = result;
                    hasNext[0] = next;
                    anilistDone[0] = true;
                    pending[0]--;
                    shouldPublish = (pending[0] == 0) || (result != null && !result.isEmpty());
                }
                if (shouldPublish) publishSnapshot.run();
            }

            @Override
            public void onError(Throwable t) {
                boolean done;
                synchronized (lock) {
                    anilistErr[0] = t;
                    anilistDone[0] = true;
                    pending[0]--;
                    done = (pending[0] == 0);
                }
                if (done) publishSnapshot.run();
            }
        });

        MiruroClient.searchAnime(query, new MiruroClient.Callback<List<Anime>>() {
            @Override
            public void onSuccess(List<Anime> result) {
                boolean shouldPublish;
                synchronized (lock) {
                    miruroRaw[0] = result;
                    pending[0]--;
                    shouldPublish = (pending[0] == 0) || (anilistDone[0] && result != null && !result.isEmpty());
                }
                if (shouldPublish) publishSnapshot.run();
            }

            @Override
            public void onError(Throwable t) {
                boolean done;
                synchronized (lock) {
                    pending[0]--;
                    done = (pending[0] == 0);
                }
                if (done) publishSnapshot.run();
            }
        });

        HiAnimeClient.searchAnime(query, new HiAnimeClient.Callback<List<Anime>>() {
            @Override
            public void onSuccess(List<Anime> result) {
                boolean shouldPublish;
                synchronized (lock) {
                    hiRaw[0] = result;
                    pending[0]--;
                    shouldPublish = (pending[0] == 0) || (anilistDone[0] && result != null && !result.isEmpty());
                }
                if (shouldPublish) publishSnapshot.run();
            }

            @Override
            public void onError(Throwable t) {
                boolean done;
                synchronized (lock) {
                    pending[0]--;
                    done = (pending[0] == 0);
                }
                if (done) publishSnapshot.run();
            }
        });
    }

    public void loadMergedPageOne(
            String errorPrefix, boolean isSeasonFormat, int pageSize,
            String cacheKey, boolean hasStaleData, int reqSeq,
            PrimaryPagedStarter primaryStarter, ExtraFeedStarter extraStarter) {
        final Object lock = new Object();
        final int[] pending = {2};
        @SuppressWarnings("unchecked")
        final List<Anime>[] primaryRaw = new List[1];
        @SuppressWarnings("unchecked")
        final List<Anime>[] extraRaw = new List[1];
        final boolean[] hasNext = {false};
        final Throwable[] primaryErr = new Throwable[1];

        Runnable finish = () -> {
            if (isInvalidRequest(reqSeq)) return;
            List<Anime> merged;
            boolean next;
            Throwable err;
            synchronized (lock) {
                merged = mergeAnimeLists(primaryRaw[0], extraRaw[0]);
                next = hasNext[0];
                err = primaryErr[0];
            }
            if (merged.isEmpty() && err != null) {
                mainHandler.post(() -> {
                    if (isInvalidRequest(reqSeq)) return;
                    host.setLoading(false);
                    if (!hasStaleData) {
                        String msg = isSeasonFormat
                                ? host.getString(R.string.error_load_season, err.getMessage())
                                : (errorPrefix + ": " + err.getMessage());
                        Toast.makeText(host, msg, Toast.LENGTH_SHORT).show();
                        host.applyPendingTvFocus(false);
                    }
                });
                return;
            }
            if (cacheKey != null && !merged.isEmpty() && !host.isFinishing() && !host.isDestroyed()) {
                FeedCache.getInstance(host).put(cacheKey, merged, next, merged.size());
            }
            host.displayResults(reqSeq, merged, host.getString(R.string.empty_no_data_title), host.getString(R.string.empty_no_data_desc), pageSize, next, hasStaleData);
        };

        primaryStarter.start(new AniListClient.PagedCallback<List<Anime>>() {
            @Override
            public void onSuccess(List<Anime> result, boolean next, int total) {
                boolean done;
                synchronized (lock) {
                    primaryRaw[0] = result;
                    hasNext[0] = next;
                    pending[0]--;
                    done = (pending[0] == 0);
                }
                if (done) finish.run();
            }

            @Override
            public void onError(Throwable t) {
                boolean done;
                synchronized (lock) {
                    primaryErr[0] = t;
                    pending[0]--;
                    done = (pending[0] == 0);
                }
                if (done) finish.run();
            }
        });

        extraStarter.start(new AniListClient.Callback<List<Anime>>() {
            @Override
            public void onSuccess(List<Anime> result) {
                boolean done;
                synchronized (lock) {
                    extraRaw[0] = result;
                    pending[0]--;
                    done = (pending[0] == 0);
                }
                if (done) finish.run();
            }

            @Override
            public void onError(Throwable t) {
                boolean done;
                synchronized (lock) {
                    pending[0]--;
                    done = (pending[0] == 0);
                }
                if (done) finish.run();
            }
        });
    }

    public AniListClient.PagedCallback<List<Anime>> createPagedCallback(
            String errorPrefix, boolean isSeasonFormat, int pageSize, String cacheKey, boolean hasStaleData, int reqSeq) {
        return new AniListClient.PagedCallback<List<Anime>>() {
            @Override
            public void onSuccess(List<Anime> result, boolean hasNextPage, int total) {
                if (isInvalidRequest(reqSeq)) return;
                if (cacheKey != null && result != null && !result.isEmpty()) {
                    FeedCache.getInstance(host).put(cacheKey, result, hasNextPage, total);
                }
                host.displayResults(reqSeq, result, host.getString(R.string.empty_no_data_title), host.getString(R.string.empty_no_data_desc), pageSize, hasNextPage, hasStaleData);
            }

            @Override
            public void onError(Throwable t) {
                mainHandler.post(() -> {
                    if (isInvalidRequest(reqSeq)) return;
                    host.setLoading(false);
                    if (!hasStaleData) {
                        String msg = isSeasonFormat
                                ? host.getString(R.string.error_load_season, t.getMessage())
                                : (errorPrefix + ": " + t.getMessage());
                        Toast.makeText(host, msg, Toast.LENGTH_SHORT).show();
                        host.applyPendingTvFocus(false);
                    }
                });
            }
        };
    }

    public AniListClient.Callback<List<Anime>> createCallback(
            String errorPrefix, int pageSize, String cacheKey, boolean hasStaleData, int reqSeq) {
        return new AniListClient.Callback<List<Anime>>() {
            @Override
            public void onSuccess(List<Anime> result) {
                if (isInvalidRequest(reqSeq)) return;
                boolean hasNext = result != null && result.size() >= pageSize;
                if (cacheKey != null && result != null && !result.isEmpty()) {
                    FeedCache.getInstance(host).put(cacheKey, result, hasNext, result.size());
                }
                host.displayResults(reqSeq, result, host.getString(R.string.empty_no_data_title), host.getString(R.string.empty_no_data_desc), pageSize, hasNext, hasStaleData);
            }

            @Override
            public void onError(Throwable t) {
                mainHandler.post(() -> {
                    if (isInvalidRequest(reqSeq)) return;
                    host.setLoading(false);
                    if (!hasStaleData) {
                        Toast.makeText(host, errorPrefix + ": " + t.getMessage(), Toast.LENGTH_SHORT).show();
                        host.applyPendingTvFocus(false);
                    }
                });
            }
        };
    }

    public void loadLocalCollectionFeed(boolean isHistory, int reqSeq, int targetPage) {
        new Thread(() -> {
            if (isInvalidRequest(reqSeq)) return;
            MenatapDatabase db = MenatapDatabase.getInstance(host);
            List<Anime> items;
            String folderName = null;
            int grandTotal = 0;
            if (isHistory) {
                items = db.getHistoryList();
                FeedCache.getInstance(host).hydrateAnimeList(items);
            } else {
                FavoriteEpisodeUpdater.refreshIfStale(host, host::onFavoriteUpdatesRefreshed);
                long folderId = host.selectedBookmarkFolderId;
                if (!db.bookmarkFolderExists(folderId)) folderId = MenatapDatabase.DEFAULT_FOLDER_ID;
                host.selectedBookmarkFolderId = folderId;
                items = db.getBookmarkListByFolder(folderId);
                FeedCache.getInstance(host).hydrateAnimeList(items);
                FavoriteEpisodeUpdater.applyNewFlags(host, items);
                folderName = host.getString(R.string.folder_default);
                for (MenatapDatabase.BookmarkFolder bf : db.getBookmarkFolders()) {
                    grandTotal += bf.count;
                    if (folderId != MenatapDatabase.DEFAULT_FOLDER_ID && bf.id == folderId && bf.name != null) {
                        folderName = bf.name;
                    }
                }
            }
            int total = items.size();
            int pageSize = 40;
            int fromIndex = (targetPage - 1) * pageSize;
            List<Anime> pagedList = new ArrayList<>();
            if (fromIndex < total) {
                int toIndex = Math.min(fromIndex + pageSize, total);
                pagedList = items.subList(fromIndex, toIndex);
            }
            final List<Anime> finalPagedList = pagedList;
            final String finalFolderName = folderName;
            final int finalGrandTotal = grandTotal;
            mainHandler.post(() -> {
                if (isInvalidRequest(reqSeq)) return;
                if (isHistory) {
                    host.onLocalCollectionHeaderReady(true, total, items.isEmpty());
                } else {
                    host.onLocalFolderHeaderReady(finalFolderName, finalGrandTotal);
                    host.refreshFavoriteNewIndicator();
                }
            });
            boolean hasNextPage = (fromIndex + pageSize) < total;
            String emptyTitle = host.getString(isHistory ? R.string.label_empty_history_title : R.string.label_empty_favorites_title);
            String emptyDesc = host.getString(isHistory ? R.string.label_empty_history_desc : R.string.label_empty_favorites_desc);
            host.displayResults(reqSeq, finalPagedList, emptyTitle, emptyDesc, pageSize, hasNextPage, false);
        }).start();
    }

    @SafeVarargs
    public static List<Anime> mergeAnimeLists(List<Anime>... sources) {
        List<Anime> merged = new ArrayList<>();
        Map<String, Anime> byKey = new HashMap<>();
        Map<Integer, Anime> byAnilistId = new HashMap<>();
        if (sources == null) return merged;
        for (List<Anime> list : sources) {
            if (list == null) continue;
            for (Anime a : list) {
                if (a == null) continue;
                int alId = a.anilistId > 0 ? a.anilistId : a.id;
                String kRomaji = normalizeKey(a.romajiTitle);
                String kTitle = normalizeKey(a.title);
                String kSlug = (kRomaji.isEmpty() && kTitle.isEmpty()) ? normalizeKey(a.slug) : "";

                Anime existing = alId > 0 ? byAnilistId.get(alId) : null;
                if (existing == null && !kRomaji.isEmpty()) existing = byKey.get(kRomaji);
                if (existing == null && !kTitle.isEmpty()) existing = byKey.get(kTitle);
                if (existing == null && !kSlug.isEmpty()) existing = byKey.get(kSlug);

                if (existing != null) {
                    existing.mergeMetadataFrom(a);
                    if (alId > 0 && !byAnilistId.containsKey(alId)) byAnilistId.put(alId, existing);
                    if (!kRomaji.isEmpty() && !byKey.containsKey(kRomaji)) byKey.put(kRomaji, existing);
                    if (!kTitle.isEmpty() && !byKey.containsKey(kTitle)) byKey.put(kTitle, existing);
                    continue;
                }
                merged.add(a);
                if (alId > 0) byAnilistId.put(alId, a);
                if (!kRomaji.isEmpty()) byKey.put(kRomaji, a);
                if (!kTitle.isEmpty()) byKey.put(kTitle, a);
                if (!kSlug.isEmpty()) byKey.put(kSlug, a);
            }
        }
        return merged;
    }

    private static String normalizeKey(String raw) {
        if (raw == null) return "";
        return raw.toLowerCase(Locale.US).replaceAll("[^a-z0-9]", "");
    }

    private static void rankSearchResults(List<Anime> list, String query) {
        if (list == null || list.size() <= 1 || query == null) return;
        final String nq = normalizeKey(query);
        final String[] rawTokens = query.toLowerCase(Locale.US).replaceAll("[^a-z0-9]+", " ").trim().split("\\s+");
        final List<String> tokens = new ArrayList<>(rawTokens.length);
        for (String t : rawTokens) {
            if (!t.isEmpty()) tokens.add(t);
        }

        final Map<Anime, Integer> scores = new IdentityHashMap<>(list.size());
        for (Anime a : list) {
            scores.put(a, computeSearchScore(a, nq, tokens));
        }
        Collections.sort(list, (a, b) -> Integer.compare(
                scores.getOrDefault(b, 0),
                scores.getOrDefault(a, 0)));
    }

    private static int computeSearchScore(Anime a, String nq, List<String> tokens) {
        int matchScore = 0;
        if (!nq.isEmpty()) {
            matchScore = Math.max(matchScore, scoreTitleCandidate(a.romajiTitle, nq, tokens));
            matchScore = Math.max(matchScore, scoreTitleCandidate(a.title, nq, tokens));
            if (a.synonyms != null) {
                for (String syn : a.synonyms) {
                    matchScore = Math.max(matchScore, scoreTitleCandidate(syn, nq, tokens));
                }
            }
        }

        String fmt = a.format != null ? a.format.toUpperCase(Locale.US) : "";
        int formatWeight;
        if ("TV".equals(fmt) || "MOVIE".equals(fmt)) formatWeight = 1200;
        else if ("ONA".equals(fmt)) formatWeight = 1000;
        else if ("TV_SHORT".equals(fmt)) formatWeight = 600;
        else if ("OVA".equals(fmt)) formatWeight = 400;
        else if ("SPECIAL".equals(fmt)) formatWeight = 100;
        else if ("MUSIC".equals(fmt)) formatWeight = -4000;
        else formatWeight = 200;

        int alBonus = (a.anilistId > 0 || a.id > 0) ? 200 : 0;
        int popBonus = Math.min(Math.max(a.popularity, 0), 500000) / 1000;
        int ratingBonus = (int) Math.round(Math.max(a.score, 0.0) * 20.0);
        return matchScore + formatWeight + alBonus + popBonus + ratingBonus;
    }

    private static int scoreTitleCandidate(String candidate, String nq, List<String> tokens) {
        if (candidate == null || candidate.isEmpty()) return 0;
        String nt = normalizeKey(candidate);
        if (nt.isEmpty()) return 0;
        if (nt.equals(nq)) return 10000;
        if (nt.startsWith(nq)) return 6000;
        if (!tokens.isEmpty()) {
            String spaced = " " + candidate.toLowerCase(Locale.US).replaceAll("[^a-z0-9]+", " ").trim() + " ";
            int matched = 0;
            for (String tok : tokens) {
                if (spaced.contains(" " + tok + " ") || nt.contains(tok)) matched++;
            }
            if (matched == tokens.size()) return 3500;
            if (nt.contains(nq)) return 2500;
            if (matched > 0) return 1000 + (matched * 400 / tokens.size());
        }
        return nt.contains(nq) ? 1500 : 0;
    }
}
