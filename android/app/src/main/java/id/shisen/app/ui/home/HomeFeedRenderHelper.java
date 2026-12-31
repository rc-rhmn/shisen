package id.shisen.app.ui.home;

import android.view.View;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import id.shisen.app.R;
import id.shisen.app.data.cache.FeedCache;
import id.shisen.app.data.model.Anime;
import id.shisen.app.data.service.FavoriteEpisodeUpdater;
import id.shisen.app.data.db.MenatapDatabase;
import id.shisen.app.data.service.AniListClient;
import id.shisen.app.data.service.HiAnimeClient;
import id.shisen.app.data.service.MiruroClient;
import id.shisen.app.data.service.TokuplayClient;
import id.shisen.app.ui.player.PlayerKeys;
import id.shisen.app.util.AppSettings;
import id.shisen.app.util.MotionHelper;

/** Pengelola pemuatan feed (cache/network/lokal) dan rendering hasil ke grid beserta empty/error state. */
class HomeFeedRenderHelper {

    private final MainActivity host;

    HomeFeedRenderHelper(MainActivity host) {
        this.host = host;
    }

    String getCurrentCacheKey() {
        return getCacheKeyForPage(host.paginationController.getCurrentPage());
    }

    private String getCacheKeyForPage(int page) {
        String key = host.feedCoordinator.buildCacheKey(
                host.isTokusatsuMode,
                host.currentTab,
                host.searchController.getQuery(),
                page,
                AppSettings.isSafeMode(host),
                host.selectedAiringLane,
                host.selectedDayOfWeek,
                host.filterCatalogSort,
                host.filterCatalogYear,
                host.filterCatalogSeason,
                host.filterCatalogMonth,
                host.filterCatalogType,
                host.filterCatalogStatus,
                host.selectedGenre);
        if (key == null) return null;
        if (!host.filterCatalogGenre.isEmpty()) {
            key += "_g" + host.filterCatalogGenre.toLowerCase(Locale.US).replace(" ", "-");
        }
        if (host.currentTab == MainActivity.MainTab.JADWAL && host.scheduleSortByRating) key += "_r";
        if (host.currentTab == MainActivity.MainTab.FAVORIT) key += "_f" + host.selectedBookmarkFolderId;
        return key;
    }

    void loadCurrentFeed() {
        final int reqSeq = ++host.feedLoadSeq;
        boolean isSettings = host.isTokusatsuMode
                ? (host.currentTokuTab == MainActivity.TokuTab.PENGATURAN)
                : (host.currentTab == MainActivity.MainTab.PENGATURAN);
        if (isSettings) {
            host.setLoading(false);
            if (host.swipeRefresh != null) host.swipeRefresh.setVisibility(View.GONE);
            host.hideAllPaginationChrome();
            host.subFilterController.hideAll();
            host.tabModeController.ensureSettingsViewInflated();
            if (host.scrollSettingsView != null) host.scrollSettingsView.setVisibility(View.VISIBLE);
            if (host.settingsViewController != null) host.settingsViewController.refreshUI();
            return;
        }

        if (host.scrollSettingsView != null) host.scrollSettingsView.setVisibility(View.GONE);
        if (host.swipeRefresh != null) host.swipeRefresh.setVisibility(View.VISIBLE);

        String searchQuery = host.searchController.getQuery();
        final int page = host.paginationController.getCurrentPage();
        if (!searchQuery.isEmpty()) {
            performSearch(searchQuery, page);
            return;
        }

        final String cacheKey = getCurrentCacheKey();
        if (cacheKey != null) {
            if (!host.isTokusatsuMode) {
                host.subFilterController.showContextualBarForFeed(host.currentTab, host.selectedGenre);
            }
            FeedCache.CachePayload cached = FeedCache.getInstance(host).getMemoryImmediate(cacheKey);
            if (cached != null && !cached.items.isEmpty()) {
                renderFeedList(cached.items, cached.hasNextPage, host.currentTab == MainActivity.MainTab.MUSIM ? 35 : 40);
                boolean needsRevalidate = host.swipeRefresh.isRefreshing() || FeedCache.isRevalidationNeeded(cached);
                // Data cache sudah tampil: hentikan spinner sekarang, revalidasi jalan di latar belakang.
                host.setLoading(false);
                host.swipeRefresh.setRefreshing(false);
                if (!needsRevalidate) return;
                dispatchCurrentTabFeed(reqSeq, cacheKey, true);
                return;
            }
            host.setLoading(true);
            final boolean isRefresh = host.swipeRefresh.isRefreshing();
            FeedCache.getInstance(host).getDiskAsync(cacheKey, diskPayload -> host.mainHandler.post(() -> {
                if (reqSeq != host.feedLoadSeq || host.isFinishing() || host.isDestroyed()) return;
                if (diskPayload != null && !diskPayload.items.isEmpty()) {
                    renderFeedList(diskPayload.items, diskPayload.hasNextPage, host.currentTab == MainActivity.MainTab.MUSIM ? 35 : 40);
                    boolean needsRevalidate = isRefresh || FeedCache.isRevalidationNeeded(diskPayload);
                    // Sama seperti cache memori: tampilkan data cache dulu, spinner langsung berhenti.
                    host.setLoading(false);
                    if (!needsRevalidate) return;
                    dispatchCurrentTabFeed(reqSeq, cacheKey, true);
                } else {
                    dispatchCurrentTabFeed(reqSeq, cacheKey, false);
                }
            }));
            return;
        }

        host.setLoading(true);
        dispatchCurrentTabFeed(reqSeq, null, false);
    }

    private void dispatchCurrentTabFeed(int reqSeq, String cacheKey, boolean hasStaleData) {
        final int page = host.paginationController.getCurrentPage();
        if (reqSeq != host.feedLoadSeq) return;
        if (host.isTokusatsuMode) {
            if (host.currentTokuTab == MainActivity.TokuTab.RIWAYAT) {
                loadHistoryFeed(reqSeq);
                return;
            }
            if (host.currentTokuTab == MainActivity.TokuTab.FAVORIT) {
                loadFavoritesFeed(reqSeq);
                return;
            }
            TokuplayClient.getCatalogFiltered(host, host.selectedTokuCategory, host.selectedTokuFormat, host.selectedTokuStatus, page, new TokuplayClient.Callback<List<Anime>>() {
                @Override
                public void onSuccess(List<Anime> items) {
                    boolean hasNext = items != null && items.size() >= 150;
                    host.mainHandler.post(() -> {
                        if (reqSeq != host.feedLoadSeq || !host.isTokusatsuMode
                                || host.currentTokuTab != MainActivity.TokuTab.KATALOG
                                || host.isFinishing() || host.isDestroyed()) return;
                        host.setLoading(false);
                        if (host.swipeRefresh != null) host.swipeRefresh.setRefreshing(false);
                        renderFeedList(items != null ? items : new ArrayList<>(), hasNext, 150);
                    });
                }

                @Override
                public void onError(Throwable t) {
                    host.mainHandler.post(() -> {
                        if (reqSeq != host.feedLoadSeq || !host.isTokusatsuMode
                                || host.currentTokuTab != MainActivity.TokuTab.KATALOG
                                || host.isFinishing() || host.isDestroyed()) return;
                        host.setLoading(false);
                        if (host.swipeRefresh != null) host.swipeRefresh.setRefreshing(false);
                        Toast.makeText(host, R.string.error_load_tokusatsu, Toast.LENGTH_SHORT).show();
                        renderFeedList(new ArrayList<>(), false, 150);
                    });
                }
            });
            return;
        }
        if (host.currentTab == MainActivity.MainTab.MUSIM) {
            host.subFilterController.showContextualBarForFeed(host.currentTab, host.selectedGenre);
            if (page == 1) {
                host.feedCoordinator.loadMergedPageOne(host.getString(R.string.error_load_season, ""), true, 35, cacheKey, hasStaleData, reqSeq,
                        cb -> AniListClient.getCurrentSeasonAiring(1, 35, cb),
                        cb -> MiruroClient.browseAnime(35, new MiruroClient.Callback<List<Anime>>() {
                            @Override public void onSuccess(List<Anime> r) { cb.onSuccess(r); }
                            @Override public void onError(Throwable t) { cb.onError(t); }
                        }));
            } else {
                AniListClient.getCurrentSeasonAiring(page, 35,
                        host.feedCoordinator.createPagedCallback(host.getString(R.string.error_load_season, ""), true, 35, cacheKey, hasStaleData, reqSeq));
            }
            return;
        }

        switch (host.currentTab) {
            case AIRING:
                host.subFilterController.showContextualBarForFeed(host.currentTab, host.selectedGenre);
                if (page == 1) {
                    host.feedCoordinator.loadMergedPageOne(host.getString(R.string.error_load_airing), false, 35, cacheKey, hasStaleData, reqSeq,
                            cb -> AniListClient.getMasihTayangDualLane(1, 35, host.selectedAiringLane, cb),
                            cb -> MiruroClient.browseAnime(35, new MiruroClient.Callback<List<Anime>>() {
                                @Override public void onSuccess(List<Anime> r) { cb.onSuccess(r); }
                                @Override public void onError(Throwable t) { cb.onError(t); }
                            }));
                } else {
                    AniListClient.getMasihTayangDualLane(page, 35, host.selectedAiringLane,
                            host.feedCoordinator.createPagedCallback(host.getString(R.string.error_load_airing), false, 35, cacheKey, hasStaleData, reqSeq));
                }
                break;
            case JADWAL:
                host.subFilterController.showContextualBarForFeed(host.currentTab, host.selectedGenre);
                host.hideAllPaginationChrome();
                AniListClient.getSchedule(host.selectedDayOfWeek,
                        host.feedCoordinator.createCallback(host.getString(R.string.error_load_schedule), 100, cacheKey, hasStaleData, reqSeq));
                break;
            case RIWAYAT:
                loadHistoryFeed(reqSeq);
                break;
            case FAVORIT:
                loadFavoritesFeed(reqSeq);
                break;
            case KATALOG:
                host.subFilterController.showContextualBarForFeed(host.currentTab, host.selectedGenre);
                if (page == 1 && !host.subFilterController.isCatalogFilterActive()) {
                    host.feedCoordinator.loadMergedPageOne(host.getString(R.string.error_load_catalog), false, 40, cacheKey, hasStaleData, reqSeq,
                            cb -> AniListClient.getCatalogCrossFiltered(
                                    host.filterCatalogSort, host.filterCatalogYear, host.filterCatalogSeason, host.filterCatalogMonth,
                                    host.filterCatalogType, host.filterCatalogStatus, host.filterCatalogGenre, 1, 40, cb),
                            cb -> MiruroClient.browseAnime(40, new MiruroClient.Callback<List<Anime>>() {
                                @Override public void onSuccess(List<Anime> r) { cb.onSuccess(r); }
                                @Override public void onError(Throwable t) { cb.onError(t); }
                            }));
                } else {
                    AniListClient.getCatalogCrossFiltered(
                            host.filterCatalogSort, host.filterCatalogYear, host.filterCatalogSeason, host.filterCatalogMonth,
                            host.filterCatalogType, host.filterCatalogStatus, host.filterCatalogGenre, page, 40,
                            host.feedCoordinator.createPagedCallback(host.getString(R.string.error_load_catalog), false, 40, cacheKey, hasStaleData, reqSeq)
                    );
                }
                break;
            case GENRE:
                host.subFilterController.showContextualBarForFeed(host.currentTab, host.selectedGenre);
                if (!AppSettings.isSafeQuery(host, host.selectedGenre)) {
                    host.setLoading(false);
                    displayResults(reqSeq, new ArrayList<>(), host.getString(R.string.empty_safemode_title), host.getString(R.string.empty_safemode_desc), 40, false, false);
                    break;
                }
                if (page == 1) {
                    host.feedCoordinator.loadMergedPageOne(host.getString(R.string.error_load_genre, host.selectedGenre), false, 40, cacheKey, hasStaleData, reqSeq,
                            cb -> AniListClient.getByGenre(host.selectedGenre, 1, 40, cb),
                            cb -> HiAnimeClient.browseByGenre(CatalogFilterDialogs.getGenreSlug(host.selectedGenre), 1, new HiAnimeClient.Callback<List<Anime>>() {
                                @Override public void onSuccess(List<Anime> r) { cb.onSuccess(r); }
                                @Override public void onError(Throwable t) { cb.onError(t); }
                            }));
                } else {
                    AniListClient.getByGenre(host.selectedGenre, page, 40, new AniListClient.PagedCallback<List<Anime>>() {
                        @Override
                        public void onSuccess(List<Anime> result, boolean hasNextPage, int total) {
                            if (reqSeq != host.feedLoadSeq || host.isFinishing() || host.isDestroyed()) return;
                            if (result != null && !result.isEmpty()) {
                                if (cacheKey != null) {
                                    FeedCache.getInstance(host).put(cacheKey, result, hasNextPage, total);
                                }
                                displayResults(reqSeq, result, host.getString(R.string.empty_no_data_title), host.getString(R.string.empty_no_data_desc), 40, hasNextPage, hasStaleData);
                            } else {
                                browseGenreHiAnime(host.selectedGenre, page, cacheKey, hasStaleData, reqSeq);
                            }
                        }

                        @Override
                        public void onError(Throwable t) {
                            if (reqSeq != host.feedLoadSeq || host.isFinishing() || host.isDestroyed()) return;
                            browseGenreHiAnime(host.selectedGenre, page, cacheKey, hasStaleData, reqSeq);
                        }
                    });
                }
                break;
            default:
                break;
        }
    }

    private void browseGenreHiAnime(String genre, int page, String cacheKey, boolean hasStaleData, int reqSeq) {
        AniListClient.Callback<List<Anime>> cb = host.feedCoordinator.createCallback(
                host.getString(R.string.error_load_genre, genre), 40, cacheKey, hasStaleData, reqSeq);
        HiAnimeClient.browseByGenre(CatalogFilterDialogs.getGenreSlug(genre), page, new HiAnimeClient.Callback<List<Anime>>() {
            @Override
            public void onSuccess(List<Anime> result) {
                cb.onSuccess(result);
            }

            @Override
            public void onError(Throwable t) {
                cb.onError(t);
            }
        });
    }

    void performSearch(String query) {
        host.paginationController.resetPage();
        performSearch(query, 1);
    }

    void performSearch(String query, int page) {
        host.searchController.cancelPendingDebounce();
        final int reqSeq = ++host.feedLoadSeq;
        if (host.scrollSettingsView != null) host.scrollSettingsView.setVisibility(View.GONE);
        if (host.swipeRefresh != null) host.swipeRefresh.setVisibility(View.VISIBLE);

        host.tvCurrentMenuBadge.setText(host.getString(R.string.badge_search));
        String pageSuffix = page > 1 ? " (" + host.getString(R.string.page_indicator_format, page) + ")" : "";
        host.subFilterController.showSearchHeader(query, pageSuffix);

        if (!AppSettings.isSafeQuery(host, query)) {
            host.setLoading(false);
            if (query.toLowerCase().contains("hentai")) {
                displayResults(reqSeq, new ArrayList<>(), host.getString(R.string.empty_blocked_title), host.getString(R.string.empty_blocked_desc), 40, false, false);
            } else {
                displayResults(reqSeq, new ArrayList<>(), host.getString(R.string.empty_safemode_title), host.getString(R.string.empty_safemode_desc), 40, false, false);
            }
            return;
        }

        if (host.isTokusatsuMode) {
            host.setLoading(true);
            TokuplayClient.search(host, query, new TokuplayClient.Callback<List<Anime>>() {
                @Override
                public void onSuccess(List<Anime> items) {
                    host.mainHandler.post(() -> {
                        if (reqSeq != host.feedLoadSeq || !host.isTokusatsuMode || host.isFinishing() || host.isDestroyed()) return;
                        host.setLoading(false);
                        if (host.swipeRefresh != null) host.swipeRefresh.setRefreshing(false);
                        renderFeedList(items != null ? items : new ArrayList<>(), false, 150);
                    });
                }

                @Override
                public void onError(Throwable t) {
                    host.mainHandler.post(() -> {
                        if (reqSeq != host.feedLoadSeq || !host.isTokusatsuMode || host.isFinishing() || host.isDestroyed()) return;
                        host.setLoading(false);
                        if (host.swipeRefresh != null) host.swipeRefresh.setRefreshing(false);
                        Toast.makeText(host, R.string.error_search_failed, Toast.LENGTH_SHORT).show();
                        renderFeedList(new ArrayList<>(), false, 150);
                    });
                }
            });
            return;
        }

        final String normalizedQ = query.toLowerCase(Locale.US).trim().replaceAll("\\s+", " ");
        final String cacheKey = "feed_search_" + normalizedQ + "_p" + page
                + "_safe" + (AppSettings.isSafeMode(host) ? 1 : 0);
        FeedCache.CachePayload cached = FeedCache.getInstance(host).getMemoryImmediate(cacheKey);
        if (cached != null && !cached.items.isEmpty()) {
            renderFeedList(cached.items, cached.hasNextPage, 40);
            boolean needsRevalidate = host.swipeRefresh.isRefreshing() || FeedCache.isRevalidationNeeded(cached);
            host.setLoading(false);
            host.swipeRefresh.setRefreshing(false);
            if (!needsRevalidate) return;
            dispatchSearchNetwork(query, page, cacheKey, true, reqSeq);
            return;
        }

        host.setLoading(true);
        final boolean isRefresh = host.swipeRefresh.isRefreshing();
        FeedCache.getInstance(host).getDiskAsync(cacheKey, diskPayload -> host.mainHandler.post(() -> {
            if (reqSeq != host.feedLoadSeq || host.isFinishing() || host.isDestroyed()) return;
            if (diskPayload != null && !diskPayload.items.isEmpty()) {
                renderFeedList(diskPayload.items, diskPayload.hasNextPage, 40);
                boolean needsRevalidate = isRefresh || FeedCache.isRevalidationNeeded(diskPayload);
                host.setLoading(false);
                if (!needsRevalidate) return;
                dispatchSearchNetwork(query, page, cacheKey, true, reqSeq);
            } else {
                dispatchSearchNetwork(query, page, cacheKey, false, reqSeq);
            }
        }));
    }

    private void dispatchSearchNetwork(String query, int page, String cacheKey, boolean hasStaleData, int reqSeq) {
        if (reqSeq != host.feedLoadSeq) return;
        if (page == 1) {
            host.feedCoordinator.searchDualSource(query, cacheKey, hasStaleData, reqSeq);
        } else {
            AniListClient.search(query, page, 40,
                    host.feedCoordinator.createPagedCallback(host.getString(R.string.error_search_failed), false, 40, cacheKey, hasStaleData, reqSeq));
        }
    }

    void loadHistoryFeed(int reqSeq) {
        host.feedCoordinator.loadLocalCollectionFeed(true, reqSeq, host.paginationController.getCurrentPage());
    }

    void loadFavoritesFeed(int reqSeq) {
        host.feedCoordinator.loadLocalCollectionFeed(false, reqSeq, host.paginationController.getCurrentPage());
    }

    boolean shouldShowHero() {
        if (host.isTokusatsuMode) return false;
        boolean isShowcase = !PlayerKeys.isTv()
                && AppSettings.LAYOUT_SHELF.equals(AppSettings.getUiLayoutMode(host));
        boolean tabAllowed = host.currentTab == MainActivity.MainTab.MUSIM
                || (isShowcase && (host.currentTab == MainActivity.MainTab.AIRING || host.currentTab == MainActivity.MainTab.KATALOG));
        return tabAllowed && host.paginationController.getCurrentPage() == 1
                && host.searchController.getQuery().isEmpty();
    }

    void applyPendingTvFocus(boolean hasItems) {
        if (!host.focusGridOnNextLoad) return;
        host.focusGridOnNextLoad = false;
        if (!PlayerKeys.isTv()) return;
        final View fallbackNav = host.tabModeController.getActiveNavView();
        if (hasItems && host.rvGrid != null) {
            host.rvGrid.postDelayed(() -> {
                if (!host.focusFirstGridItem() && fallbackNav != null) {
                    fallbackNav.requestFocus();
                }
            }, 150);
        } else if (fallbackNav != null) {
            fallbackNav.post(fallbackNav::requestFocus);
        }
    }

    void displayResults(int expectedSeq, List<Anime> rawList, String emptyTitle, String emptyDesc, int pageSize, boolean hasNextPage, boolean hasStaleData) {
        if (expectedSeq != host.feedLoadSeq) return;
        final List<Anime> list = AppSettings.filterSafe(host, rawList);
        host.mainHandler.post(() -> {
            if (host.isFinishing() || host.isDestroyed()) return;
            boolean isSettings = host.isTokusatsuMode
                    ? (host.currentTokuTab == MainActivity.TokuTab.PENGATURAN)
                    : (host.currentTab == MainActivity.MainTab.PENGATURAN);
            if (expectedSeq != host.feedLoadSeq || isSettings) return;
            displayResultsPreFiltered(list, emptyTitle, emptyDesc, pageSize, hasNextPage, hasStaleData);
        });
    }

    void displayResultsPreFiltered(List<Anime> list, String emptyTitle, String emptyDesc, int pageSize, boolean hasNextPage, boolean hasStaleData) {
        list = applyScheduleSort(list);
        host.setLoading(false);
        host.layoutChromeHelper.syncAdapterLayoutMode(false);
        if (list == null || list.isEmpty()) {
            if (host.paginationController.getCurrentPage() > 1) {
                host.paginationController.decrementPage();
                Toast.makeText(host, R.string.toast_last_page, Toast.LENGTH_SHORT).show();
                host.updatePaginationUI(0, pageSize, false);
            } else if (!hasStaleData) {
                showEmptyState(emptyTitle, emptyDesc);
            }
        } else {
            updateGridWithHero(list);
            if (!hasStaleData) {
                host.rvGrid.scrollToPosition(0);
            }
            applyPendingTvFocus(true);
            boolean isJadwal = !host.isTokusatsuMode && host.currentTab == MainActivity.MainTab.JADWAL;
            boolean isSinglePagePersonal = (host.isTokusatsuMode
                    ? (host.currentTokuTab == MainActivity.TokuTab.RIWAYAT || host.currentTokuTab == MainActivity.TokuTab.FAVORIT)
                    : (host.currentTab == MainActivity.MainTab.RIWAYAT || host.currentTab == MainActivity.MainTab.FAVORIT))
                    && host.paginationController.getCurrentPage() == 1 && !hasNextPage;
            if (!isJadwal && !isSinglePagePersonal) {
                host.updatePaginationUI(list.size(), pageSize, hasNextPage);
            } else {
                host.paginationController.setLastPaginationVisible(false);
                host.hideAllPaginationChrome();
            }
        }
    }

    private void renderFeedList(List<Anime> rawList, boolean hasNextPage, int pageSize) {
        final List<Anime> result = applyScheduleSort(AppSettings.filterSafe(host, rawList));
        host.layoutChromeHelper.syncAdapterLayoutMode(false);
        if (result != null && !result.isEmpty()) {
            updateGridWithHero(result);
            if (host.pendingGridLayoutAnim) {
                host.pendingGridLayoutAnim = false;
                if (host.rvGrid != null && !PlayerKeys.isTv()
                        && !MotionHelper.isReducedMotion(host)
                        && host.rvGrid.getLayoutAnimation() != null) {
                    host.rvGrid.animate().cancel();
                    host.rvGrid.setAlpha(1f);
                    host.rvGrid.setTranslationY(0f);
                    host.rvGrid.scheduleLayoutAnimation();
                }
            }
            if (host.isTokusatsuMode || host.currentTab != MainActivity.MainTab.JADWAL) {
                host.updatePaginationUI(result.size(), pageSize, hasNextPage);
            } else {
                host.paginationController.setLastPaginationVisible(false);
                host.hideAllPaginationChrome();
            }
            applyPendingTvFocus(true);
        } else {
            host.pendingGridLayoutAnim = false;
            if (host.paginationController.getCurrentPage() > 1) {
                host.paginationController.decrementPage();
                Toast.makeText(host, R.string.toast_last_page, Toast.LENGTH_SHORT).show();
                host.updatePaginationUI(0, pageSize, false);
            } else {
                host.paginationController.setLastPaginationVisible(false);
                showEmptyState(host.getString(R.string.empty_no_data_title), host.getString(R.string.empty_no_data_desc));
            }
        }
    }

    private void updateGridWithHero(List<Anime> list) {
        host.layoutEmpty.setVisibility(View.GONE);
        host.rvGrid.setVisibility(View.VISIBLE);
        if (shouldShowHero()) {
            Anime hero = list.get(0);
            List<Anime> gridList = (list.size() > 1) ? new ArrayList<>(list.subList(1, list.size())) : new ArrayList<>();
            applyFeedWithContinueLane(hero, gridList);
        } else {
            applyFeedWithContinueLane(null, list);
        }
        maybeApplyTrendingHero();
    }

    private static final int CONTINUE_ROW_MAX = 10;
    private static final int NEW_EPISODE_SECTION_MAX = 10;

    void applyFeedWithContinueLane(Anime hero, List<Anime> items) {
        if (items != null && isContinueLaneContext()) {
            host.lastHomeHero = hero;
            host.lastHomeItems = new ArrayList<>(items);
        } else {
            host.lastHomeHero = null;
            host.lastHomeItems = null;
        }
        host.gridAdapter.updateFeed(hero, withContinueLane(hero, items));
    }

    void refreshContinueLane() {
        if (host.gridAdapter == null || host.lastHomeItems == null || !isContinueLaneContext()) return;
        if (host.gridAdapter.getItemCount() == 0) return;
        if (host.layoutEmpty != null && host.layoutEmpty.getVisibility() == View.VISIBLE) return;
        List<Anime> next = withContinueLane(host.lastHomeHero, host.lastHomeItems);
        if (!host.gridAdapter.replacePinnedRows(next)) {
            host.gridAdapter.updateFeed(host.lastHomeHero, next);
        }
    }

    boolean isContinueLaneContext() {
        return !host.isTokusatsuMode && host.currentTab == MainActivity.MainTab.MUSIM
                && host.paginationController.getCurrentPage() == 1
                && host.searchController.getQuery().isEmpty();
    }

    private List<Anime> withContinueLane(Anime hero, List<Anime> items) {
        if (items == null || !isContinueLaneContext()) return items;
        List<Anime> out = new ArrayList<>(items.size() + 12);
        List<Anime> cont = null;
        try {
            cont = MenatapDatabase.getInstance(host).getContinueWatchingList(CONTINUE_ROW_MAX + 5);
            FeedCache.getInstance(host).hydrateAnimeList(cont);
            cont = AppSettings.filterSafe(host, cont);
        } catch (Throwable ignored) {}
        if (cont != null && !cont.isEmpty()) {
            if (cont.size() > CONTINUE_ROW_MAX) cont = new ArrayList<>(cont.subList(0, CONTINUE_ROW_MAX));
            out.add(Anime.createContinueRow(host.getString(R.string.lane_header_continue),
                    host.getString(R.string.lane_header_continue_sub), cont));
        }
        try {
            List<Anime> newEpisodes = FavoriteEpisodeUpdater.getNewEpisodes(host, NEW_EPISODE_SECTION_MAX);
            if (newEpisodes != null && !newEpisodes.isEmpty()) {
                out.add(Anime.createEpisodeRow(host.getString(R.string.lane_header_new_episodes),
                        host.getString(R.string.lane_header_new_episodes_sub), newEpisodes));
            }
        } catch (Throwable ignored) {}
        if (!items.isEmpty()) {
            out.add(Anime.createHeader(host.getString(R.string.lane_header_ongoing),
                    host.getString(R.string.lane_header_ongoing_sub)));
        }
        out.addAll(items);
        return out;
    }

    private void maybeApplyTrendingHero() {
        if (!shouldShowHero()) return;
        android.content.SharedPreferences sp = host.getSharedPreferences(host.PREF_TRENDING_HERO, android.content.Context.MODE_PRIVATE);
        String json = sp.getString("json", null);
        long ts = sp.getLong("ts", 0L);
        boolean fresh = json != null && System.currentTimeMillis() - ts < host.TRENDING_HERO_TTL_MS;
        if (json != null) {
            try {
                Anime cached = Anime.fromJson(new org.json.JSONObject(json));
                if (cached != null && cached.slug != null && !cached.slug.isEmpty()) applyTrendingHero(cached);
            } catch (Throwable ignored) {}
        }
        if (fresh || host.trendingHeroFetchInFlight) return;
        host.trendingHeroFetchInFlight = true;
        AniListClient.getTrending(1, 1, new AniListClient.Callback<List<Anime>>() {
            @Override
            public void onSuccess(List<Anime> result) {
                host.trendingHeroFetchInFlight = false;
                if (result == null || result.isEmpty()) return;
                final Anime top = result.get(0);
                if (top == null) return;
                try {
                    host.getSharedPreferences(host.PREF_TRENDING_HERO, android.content.Context.MODE_PRIVATE).edit()
                            .putString("json", top.toJson().toString())
                            .putLong("ts", System.currentTimeMillis()).apply();
                } catch (Throwable ignored) {}
                host.mainHandler.post(() -> applyTrendingHero(top));
            }

            @Override
            public void onError(Throwable t) {
                host.trendingHeroFetchInFlight = false;
            }
        });
    }

    private void applyTrendingHero(Anime trending) {
        if (trending == null || trending.slug == null || trending.slug.isEmpty()) return;
        if (!shouldShowHero() || host.lastHomeItems == null || host.lastHomeHero == null) return;
        if (!AppSettings.isSafeAnime(host, trending)) return;
        if (trending.slug.equals(host.lastHomeHero.slug)) return;
        List<Anime> grid = new ArrayList<>(host.lastHomeItems);
        for (int i = 0; i < grid.size(); i++) {
            Anime a = grid.get(i);
            if (a != null && trending.slug.equals(a.slug)) {
                grid.remove(i);
                break;
            }
        }
        applyFeedWithContinueLane(trending, grid);
    }

    private List<Anime> applyScheduleSort(List<Anime> list) {
        if (!host.scheduleSortByRating || host.currentTab != MainActivity.MainTab.JADWAL
                || list == null || list.size() < 2) {
            return list;
        }
        List<Anime> sorted = new ArrayList<>(list.size());
        for (Anime a : list) {
            if (a != null) sorted.add(a);
        }
        Collections.sort(sorted, (a, b) -> {
            int byScore = Double.compare(b.score, a.score);
            if (byScore != 0) return byScore;
            int byTime = String.valueOf(a.airingDay).compareTo(String.valueOf(b.airingDay));
            if (byTime != 0) return byTime;
            return a.getDisplayTitle().compareToIgnoreCase(b.getDisplayTitle());
        });
        return sorted;
    }

    private void showEmptyState(String emptyTitle, String emptyDesc) {
        host.gridAdapter.updateFeed(null, new ArrayList<>());
        host.layoutEmpty.setVisibility(View.VISIBLE);
        host.tvEmptyTitle.setText(emptyTitle);
        host.tvEmptyDesc.setText(emptyDesc);
        host.hideAllPaginationChrome();
        applyPendingTvFocus(false);
    }
}
