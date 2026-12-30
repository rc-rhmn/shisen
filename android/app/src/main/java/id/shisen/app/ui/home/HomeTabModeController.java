package id.shisen.app.ui.home;

import android.view.View;

import androidx.activity.OnBackPressedCallback;

import java.util.List;

import id.shisen.app.R;
import id.shisen.app.data.service.TokuplayClient;
import id.shisen.app.ui.player.PlayerKeys;
import id.shisen.app.util.AppSettings;
import id.shisen.app.util.MotionHelper;

/** Pengelola tab navigasi utama, mode Tokusatsu, inflasi ViewStub Settings, dan back handler. */
class HomeTabModeController {

    private final MainActivity host;

    HomeTabModeController(MainActivity host) {
        this.host = host;
    }

    void setupBackHandler() {
        host.getOnBackPressedDispatcher().addCallback(host, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (host.searchController.isExpanded()) {
                    host.collapseFluidSearch();
                    if (host.deviceNav != null) {
                        host.deviceNav.handleBackPressed();
                    }
                    return;
                }
                if (host.deviceNav != null && host.deviceNav.handleBackPressed()) {
                    return;
                }
                if (host.isTokusatsuMode) {
                    if (host.currentTokuTab != MainActivity.TokuTab.KATALOG) {
                        selectTokuTab(MainActivity.TokuTab.KATALOG);
                        if (host.menuItemKatalog != null && PlayerKeys.isTv()) {
                            host.menuItemKatalog.requestFocus();
                        }
                        return;
                    }
                } else if (host.currentTab != MainActivity.MainTab.MUSIM) {
                    selectTab(MainActivity.MainTab.MUSIM);
                    if (host.menuItemMusim != null && PlayerKeys.isTv()) {
                        host.menuItemMusim.requestFocus();
                    }
                    return;
                }
                setEnabled(false);
                host.getOnBackPressedDispatcher().onBackPressed();
                setEnabled(true);
            }
        });
    }

    void toggleTokusatsuMode() {
        setTokusatsuMode(!host.isTokusatsuMode);
    }

    void setTokusatsuMode(boolean enabled) {
        if (host.isTokusatsuMode == enabled) return;
        host.isTokusatsuMode = enabled;
        AppSettings.setTokusatsuMode(host, enabled);
        host.paginationController.resetPage();
        if (host.searchController.hasQueryOrExpanded()) {
            host.searchController.collapseSearchInternal(false);
        }
        if (enabled) {
            host.currentTokuTab = MainActivity.TokuTab.KATALOG;
            host.selectedTokuCategory = "Semua";
            host.selectedTokuFormat = "ALL";
            host.selectedTokuStatus = "ALL";
            refreshTokuCategoriesAsync();
            updateModeUI();
            selectTokuTab(MainActivity.TokuTab.KATALOG);
        } else {
            host.currentTab = MainActivity.MainTab.MUSIM;
            updateModeUI();
            selectTab(MainActivity.MainTab.MUSIM);
        }
        MotionHelper.animateBadgePulse(host.tvCurrentMenuBadge);
    }

    void refreshTokuCategoriesAsync() {
        TokuplayClient.getCategories(host, new TokuplayClient.Callback<List<String>>() {
            @Override
            public void onSuccess(List<String> result) {
                if (result == null || result.isEmpty()) return;
                host.mainHandler.post(() -> {
                    if (host.isFinishing() || host.isDestroyed()) return;
                    host.tokuCategories.clear();
                    host.tokuCategories.addAll(result);
                    if (host.isTokusatsuMode && host.currentTokuTab == MainActivity.TokuTab.KATALOG) {
                        host.updateSubFilterUI();
                    }
                });
            }

            @Override
            public void onError(Throwable t) {}
        });
    }

    void updateModeUI() {
        host.searchController.updateHint(host.isTokusatsuMode);
        if (host.tvMenuKatalog != null) {
            host.tvMenuKatalog.setText(host.isTokusatsuMode ? R.string.toku_menu_catalog : R.string.menu_catalog);
        }
        View btnSurprise = host.findViewById(R.id.btn_surprise_trigger);
        if (btnSurprise != null) {
            btnSurprise.setVisibility(host.isTokusatsuMode ? View.GONE : View.VISIBLE);
        }
        if (host.deviceNav != null) {
            host.deviceNav.updateNavigationChrome();
            host.deviceNav.onTabChanged(host.currentTab);
        }
    }

    void selectTokuTab(MainActivity.TokuTab tab) {
        selectTokuTab(tab, true);
    }

    void selectTokuTab(MainActivity.TokuTab tab, boolean resetPage) {
        if (tab == null) tab = MainActivity.TokuTab.KATALOG;
        host.currentTokuTab = tab;
        if (resetPage) host.paginationController.resetPage();
        host.pendingGridLayoutAnim = (tab != MainActivity.TokuTab.PENGATURAN);
        if (host.searchController.hasQueryOrExpanded()) {
            host.searchController.collapseSearchInternal(false);
        }
        updateTabsUI();
        host.updateSubFilterUI();
        host.loadCurrentFeed();
        if (tab == MainActivity.TokuTab.PENGATURAN) {
            MotionHelper.animateContentSwitch(host.scrollSettingsView);
        } else if (PlayerKeys.isTv() || host.rvGrid == null || host.rvGrid.getLayoutAnimation() == null) {
            MotionHelper.animateContentSwitch(host.rvGrid);
        }
    }

    void selectMenuItem(MainActivity.MainTab tab) {
        if (host.isTokusatsuMode) {
            switch (tab) {
                case RIWAYAT:
                    selectTokuTab(MainActivity.TokuTab.RIWAYAT);
                    break;
                case FAVORIT:
                    selectTokuTab(MainActivity.TokuTab.FAVORIT);
                    break;
                case PENGATURAN:
                    selectTokuTab(MainActivity.TokuTab.PENGATURAN);
                    break;
                case KATALOG:
                    if (host.currentTokuTab == MainActivity.TokuTab.KATALOG) {
                        if (host.deviceNav != null) {
                            host.deviceNav.onTabChanged(tab);
                        }
                        host.showTokuCatalogFilterDialog(null);
                    } else {
                        selectTokuTab(MainActivity.TokuTab.KATALOG);
                    }
                    break;
                default:
                    break;
            }
            return;
        }
        if (tab == MainActivity.MainTab.GENRE) {
            if (host.deviceNav != null) {
                host.deviceNav.handleBackPressed();
            }
            host.showGenreSelectorDialog();
            return;
        }
        if (tab == MainActivity.MainTab.KATALOG && host.currentTab == MainActivity.MainTab.KATALOG) {
            if (host.deviceNav != null) {
                host.deviceNav.onTabChanged(tab);
            }
            host.showCatalogFilterDialog();
            return;
        }
        selectTab(tab);
    }

    void ensureSettingsViewInflated() {
        if (host.scrollSettingsView == null && host.stubSettingsView != null) {
            host.scrollSettingsView = host.stubSettingsView.inflate();
            host.stubSettingsView = null;
        }
        if (host.scrollSettingsView != null && host.settingsViewController == null) {
            host.settingsViewController = new SettingsViewController(host, host.scrollSettingsView);
        }
        if (host.layoutMainRoot != null && host.scrollSettingsView != null) {
            host.layoutMainRoot.requestApplyInsets();
        }
    }

    void selectTab(MainActivity.MainTab tab) {
        selectTab(tab, true);
    }

    void selectTab(MainActivity.MainTab tab, boolean resetPage) {
        host.currentTab = tab;
        if (resetPage) host.paginationController.resetPage();
        host.pendingGridLayoutAnim = (tab != MainActivity.MainTab.PENGATURAN);
        if (host.searchController.hasQueryOrExpanded()) {
            host.searchController.collapseSearchInternal(false);
        }
        updateTabsUI();
        host.updateSubFilterUI();
        host.loadCurrentFeed();
        if (tab == MainActivity.MainTab.PENGATURAN) {
            MotionHelper.animateContentSwitch(host.scrollSettingsView);
        } else if (PlayerKeys.isTv() || host.rvGrid == null || host.rvGrid.getLayoutAnimation() == null) {
            MotionHelper.animateContentSwitch(host.rvGrid);
        }
    }

    void updateTabsUI() {
        if (host.deviceNav != null) {
            host.deviceNav.onTabChanged(host.currentTab);
        }
        if (host.tvCurrentMenuBadge != null) {
            String badge = "";
            if (host.isTokusatsuMode) {
                switch (host.currentTokuTab) {
                    case RIWAYAT: badge = host.getString(R.string.badge_history); break;
                    case FAVORIT: badge = host.getString(R.string.badge_favorites); break;
                    case PENGATURAN: badge = host.getString(R.string.menu_settings); break;
                    case KATALOG:
                    default:
                        badge = host.getString(R.string.toku_badge_catalog);
                        break;
                }
            } else {
                switch (host.currentTab) {
                    case MUSIM: badge = host.getString(R.string.badge_this_season); break;
                    case AIRING: badge = host.getString(R.string.badge_airing); break;
                    case JADWAL: badge = host.getString(R.string.badge_schedule); break;
                    case RIWAYAT: badge = host.getString(R.string.badge_history); break;
                    case FAVORIT: badge = host.getString(R.string.badge_favorites); break;
                    case KATALOG: badge = host.getString(R.string.badge_catalog); break;
                    case GENRE: badge = host.getString(R.string.badge_genre); break;
                    case PENGATURAN: badge = host.getString(R.string.menu_settings); break;
                }
            }
            host.tvCurrentMenuBadge.setText(badge);
        }
    }

    View getActiveNavView() {
        if (host.isTokusatsuMode) {
            switch (host.currentTokuTab) {
                case RIWAYAT: return host.menuItemRiwayat;
                case FAVORIT: return host.menuItemFavorit;
                case PENGATURAN: return host.menuItemSettings;
                case KATALOG:
                default:
                    return host.menuItemKatalog;
            }
        }
        switch (host.currentTab) {
            case AIRING: return host.menuItemAiring;
            case KATALOG: return host.menuItemKatalog;
            case GENRE: return host.menuItemGenre;
            case JADWAL: return host.menuItemJadwal;
            case FAVORIT: return host.menuItemFavorit;
            case RIWAYAT: return host.menuItemRiwayat;
            default: return host.menuItemMusim;
        }
    }
}
