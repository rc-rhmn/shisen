package id.shisen.app.ui.home;

import androidx.appcompat.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewStub;
import android.view.Window;
import android.view.animation.OvershootInterpolator;
import android.transition.AutoTransition;
import android.transition.Transition;
import android.transition.TransitionManager;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import id.shisen.app.data.subtitle.AiSubtitleService;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;

import id.shisen.app.R;
import id.shisen.app.data.cache.FeedCache;
import id.shisen.app.data.db.MenatapDatabase;
import id.shisen.app.util.AppSettings;
import id.shisen.app.data.model.Anime;
import id.shisen.app.data.service.AniListClient;
import id.shisen.app.data.service.HiAnimeClient;
import id.shisen.app.data.service.FavoriteEpisodeUpdater;
import id.shisen.app.data.service.MiruroClient;
import id.shisen.app.data.service.TokuplayClient;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import id.shisen.app.util.AnimeThemeManager;
import id.shisen.app.ui.adapter.AnimeAdapter;
import id.shisen.app.util.AppUpdateManager;
import id.shisen.app.util.HapticHelper;
import id.shisen.app.util.LocaleHelper;
import id.shisen.app.util.SystemUiHelper;

public class MainActivity extends AppCompatActivity {

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(LocaleHelper.onAttach(newBase));
    }

    public enum MainTab {
        MUSIM, AIRING, JADWAL, RIWAYAT, FAVORIT, KATALOG, GENRE, PENGATURAN
    }

    public enum TokuTab {
        KATALOG, RIWAYAT, FAVORIT, PENGATURAN
    }

    // Root Layout & Theme Support
    View layoutMainRoot;

    // Top Aurora Bar & Dynamic Fluid Search Views
    private FrameLayout layoutAuroraTop;
    private ImageView ivHeaderEmblem;
    TextView tvAppLogo;
    TextView tvAppLogoKanji;
    public TextView tvCurrentMenuBadge;
    private ProgressBar pbLoading;
    private int currentHeaderTopInset = 0;

    // Main Feed Views
    SwipeRefreshLayout swipeRefresh;
    RecyclerView rvGrid;
    boolean pendingGridLayoutAnim = false;
    LinearLayout layoutEmpty;
    TextView tvEmptyTitle;
    TextView tvEmptyDesc;

    id.shisen.app.ui.DeviceNav deviceNav;

    // Menu Items in Folded Floating Menu / TV Left Rail
    public View menuItemMusim, menuItemAiring, menuItemJadwal, menuItemRiwayat, menuItemFavorit, menuItemKatalog, menuItemGenre, menuItemSettings;
    public TextView tvMenuMusim, tvMenuAiring, tvMenuJadwal, tvMenuRiwayat, tvMenuFavorit, tvMenuKatalog, tvMenuGenre, tvMenuSettings;

    // Dedicated Settings View Container & Controller (Lazy ViewStub)
    ViewStub stubSettingsView;
    View scrollSettingsView;
    SettingsViewController settingsViewController;
    private int lastAppliedThemeVersion = -1;
    int feedLoadSeq = 0;

    public MainTab getCurrentTab() {
        return currentTab;
    }

    AnimeAdapter gridAdapter;
    final Handler mainHandler = new Handler(Looper.getMainLooper());
    final HomeFeedCoordinator feedCoordinator = new HomeFeedCoordinator(this, mainHandler);
    final HomeSubFilterController subFilterController = new HomeSubFilterController(this);
    final HomePaginationController paginationController = new HomePaginationController(this, mainHandler);
    final HomeSearchController searchController = new HomeSearchController(this, mainHandler);
    final HomeLayoutChromeHelper layoutChromeHelper = new HomeLayoutChromeHelper(this);
    final HomeTabModeController tabModeController = new HomeTabModeController(this);
    private final HomeFeedRenderHelper feedRenderHelper = new HomeFeedRenderHelper(this);
    // Backup & restore data lokal (Settings → Backup & Restore)
    private static final int REQ_BACKUP_STORAGE_PERMISSION = 4107;
    private boolean pendingBackupAfterStoragePermission = false;
    private androidx.activity.result.ActivityResultLauncher<Intent> backupRestoreLauncher;

    private int lastBoundOrientation = -1;

    MainTab currentTab = MainTab.MUSIM;
    boolean isTokusatsuMode = false;
    TokuTab currentTokuTab = TokuTab.KATALOG;
    String selectedTokuCategory = "Semua";
    String selectedTokuFormat = "ALL";
    String selectedTokuStatus = "ALL";
    final List<String> tokuCategories = new ArrayList<>(TokuplayClient.DEFAULT_CATEGORIES);
    boolean focusGridOnNextLoad = false;

    // Basis feed home (tanpa lane) untuk menyusun ulang lane "Lanjut Tonton" saat kembali ke home
    Anime lastHomeHero = null;
    static final String PREF_TRENDING_HERO = "shisen_trending_hero";
    static final long TRENDING_HERO_TTL_MS = 6L * 60L * 60L * 1000L;
    boolean trendingHeroFetchInFlight = false;
    List<Anime> lastHomeItems = null;

    public boolean isTokusatsuMode() {
        return isTokusatsuMode;
    }

    public TokuTab getCurrentTokuTab() {
        return currentTokuTab;
    }

    public boolean isSearchExpanded() {
        return searchController.isExpanded();
    }

    public boolean focusFirstGridItem() {
        if (isTokusatsuMode ? (currentTokuTab == TokuTab.PENGATURAN) : (currentTab == MainTab.PENGATURAN)) {
            if (settingsViewController != null) {
                settingsViewController.focusFirstItem();
                return true;
            }
            return false;
        }
        if (rvGrid == null || rvGrid.getVisibility() != View.VISIBLE || rvGrid.getChildCount() <= 0) {
            return false;
        }
        for (int i = 0; i < rvGrid.getChildCount(); i++) {
            View child = rvGrid.getChildAt(i);
            if (child == null) continue;
            View heroBtn = child.findViewById(R.id.btn_hero_play);
            if (heroBtn != null && heroBtn.getVisibility() == View.VISIBLE && heroBtn.isFocusable()) {
                return heroBtn.requestFocus();
            }
            if (child.isFocusable() && child.requestFocus()) {
                return true;
            }
        }
        return false;
    }

    // Contextual Sub-Filter States
    int selectedDayOfWeek = Calendar.MONDAY;
    boolean scheduleSortByRating = false;
    String selectedGenre = "Action";
    String selectedAiringLane = "ALL";
    /** Folder Favorit terpilih di tab Favorit (0 = Default). */
    long selectedBookmarkFolderId = MenatapDatabase.DEFAULT_FOLDER_ID;

    // Full Tatap Catalog Cross-Filter States
    String filterCatalogSort = "popularity";
    String filterCatalogYear = "";
    String filterCatalogSeason = "";
    String filterCatalogMonth = "";
    String filterCatalogType = "";
    String filterCatalogStatus = "";
    String filterCatalogGenre = "";

    /* package */ int getFeedLoadSeq() {
        return feedLoadSeq;
    }

    /* package */ List<String> getTokuCategories() {
        return tokuCategories;
    }

    /* package */ String getSelectedTokuCategory() {
        return selectedTokuCategory;
    }

    /* package */ String getSelectedTokuFormat() {
        return selectedTokuFormat;
    }

    /* package */ String getSelectedTokuStatus() {
        return selectedTokuStatus;
    }

    /* package */ String getFilterCatalogSort() {
        return filterCatalogSort;
    }

    /* package */ String getFilterCatalogYear() {
        return filterCatalogYear;
    }

    /* package */ String getFilterCatalogSeason() {
        return filterCatalogSeason;
    }

    /* package */ String getFilterCatalogMonth() {
        return filterCatalogMonth;
    }

    /* package */ String getFilterCatalogType() {
        return filterCatalogType;
    }

    /* package */ String getFilterCatalogStatus() {
        return filterCatalogStatus;
    }

    /* package */ String getFilterCatalogGenre() {
        return filterCatalogGenre;
    }

    /* package */ void setFilterCatalogGenre(String genre) {
        this.filterCatalogGenre = genre == null ? "" : genre;
    }

    /* package */ void setFilterCatalogSort(String sort) {
        this.filterCatalogSort = sort;
    }

    /* package */ id.shisen.app.ui.DeviceNav getDeviceNav() {
        return deviceNav;
    }

    /* package */ void resetPaginationPage() {
        paginationController.resetPage();
    }

    /* package */ void applyTokuFilter(String category, String format, String status) {
        selectedTokuCategory = category;
        selectedTokuFormat = format;
        selectedTokuStatus = status;
        currentTokuTab = TokuTab.KATALOG;
        paginationController.resetPage();
        if (id.shisen.app.ui.player.PlayerKeys.isTv()) focusGridOnNextLoad = true;
        updateTabsUI();
        updateSubFilterUI();
        loadCurrentFeed();
    }

    /* package */ void resetTokuFilterAndReload() {
        resetTokuFilterState();
        currentTokuTab = TokuTab.KATALOG;
        if (id.shisen.app.ui.player.PlayerKeys.isTv()) focusGridOnNextLoad = true;
        updateTabsUI();
        updateSubFilterUI();
        loadCurrentFeed();
    }

    /* package */ void applyCatalogFilter(String sort, String year, String season, String month, String type, String status) {
        filterCatalogSort = sort;
        filterCatalogYear = year;
        filterCatalogSeason = season;
        filterCatalogMonth = month;
        filterCatalogType = type;
        filterCatalogStatus = status;
        currentTab = MainTab.KATALOG;
        paginationController.resetPage();
        if (id.shisen.app.ui.player.PlayerKeys.isTv()) focusGridOnNextLoad = true;
        updateTabsUI();
        updateSubFilterUI();
        loadCurrentFeed();
    }

    /* package */ void resetCatalogFilterAndReload() {
        resetCatalogFilterState();
        currentTab = MainTab.KATALOG;
        paginationController.resetPage();
        if (id.shisen.app.ui.player.PlayerKeys.isTv()) focusGridOnNextLoad = true;
        updateTabsUI();
        updateSubFilterUI();
        loadCurrentFeed();
    }

    /* package */ void applyGenreFilter(String title) {
        setGenreFilter(title);
    }

    /* package */ void resetGenreFilterAndReload() {
        selectedGenre = "Action";
        currentTab = MainTab.GENRE;
        paginationController.resetPage();
        updateTabsUI();
        updateSubFilterUI();
        loadCurrentFeed();
    }

    /* package */ void notifyGenreDialogDismissed() {
        if (deviceNav != null) {
            deviceNav.onTabChanged(currentTab);
        }
    }

    /* package */ void onLocalFolderHeaderReady(String folderName, int total) {
        subFilterController.showFolderHeader(folderName, total);
    }

    private boolean isContinueLaneContext() {
        return feedRenderHelper.isContinueLaneContext();
    }

    void refreshContinueLane() {
        feedRenderHelper.refreshContinueLane();
    }

    /* package */ void onLocalCollectionHeaderReady(boolean isHistory, int total, boolean isEmpty) {
        if (isTokusatsuMode
                ? (currentTokuTab != (isHistory ? TokuTab.RIWAYAT : TokuTab.FAVORIT))
                : (currentTab != (isHistory ? MainTab.RIWAYAT : MainTab.FAVORIT))) {
            return;
        }
        subFilterController.showHistoryOrFavoriteBar(isHistory, total, isEmpty);
    }

    /* package */ String[] getDayNames() {
        return new String[]{
                getString(R.string.day_mon),
                getString(R.string.day_tue),
                getString(R.string.day_wed),
                getString(R.string.day_thu),
                getString(R.string.day_fri),
                getString(R.string.day_sat),
                getString(R.string.day_sun)
        };
    }

    static final int[] DAYS_CALENDAR = {
            Calendar.MONDAY, Calendar.TUESDAY, Calendar.WEDNESDAY,
            Calendar.THURSDAY, Calendar.FRIDAY, Calendar.SATURDAY, Calendar.SUNDAY
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        backupRestoreLauncher = registerForActivityResult(
                new androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result == null || result.getResultCode() != RESULT_OK || result.getData() == null) return;
                    android.net.Uri uri = result.getData().getData();
                    if (uri != null) restoreBackupFromUri(uri);
                });
        lastBoundOrientation = getResources().getConfiguration().orientation;
        setContentView(R.layout.activity_main);
        SystemUiHelper.applySystemBarsTheme(this);

        // Auto-select today in Jakarta / WIB timezone
        Calendar wibCal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Jakarta"));
        selectedDayOfWeek = wibCal.get(Calendar.DAY_OF_WEEK);
        scheduleSortByRating = AppSettings.isScheduleSortByRating(this);

        initViews();
        deviceNav = new id.shisen.app.ui.DeviceNav(this);
        deviceNav.init(getWindow().getDecorView());
        setupWindowInsets();
        layoutChromeHelper.setupRecyclerView();
        setupListeners();
        tabModeController.setupBackHandler();
        AniListClient.setAdultContentEnabled(AppSettings.isAdultContentEnabled(this));
        AniListClient.setSafeModeEnabled(AppSettings.isEffectiveSafeMode(this));

        // Bersihkan sisa APK pembaruan lama di subfolder updates/ cache
        AppUpdateManager.cleanupAtStart(this);
        // Lanjutkan antrean unduhan yang tertunda (mis. app sempat ditutup paksa)
        id.shisen.app.data.download.EpisodeDownloadManager.resumePendingWorkAsync(this);
        // Bersihkan entri cache lama (> 14 hari) di latar belakang
        FeedCache.getInstance(this).cleanupOldCache();

        isTokusatsuMode = AppSettings.isTokusatsuMode(this);
        MainTab targetTab = MainTab.MUSIM;
        TokuTab targetTokuTab = TokuTab.KATALOG;
        if (savedInstanceState != null) {
            isTokusatsuMode = savedInstanceState.getBoolean("saved_toku_mode", isTokusatsuMode);
            String tabName = savedInstanceState.getString("saved_tab");
            if (tabName != null) {
                try {
                    targetTab = MainTab.valueOf(tabName);
                } catch (Exception ignored) {}
            }
            String tokuTabName = savedInstanceState.getString("saved_toku_tab");
            if (tokuTabName != null) {
                try {
                    targetTokuTab = TokuTab.valueOf(tokuTabName);
                } catch (Exception ignored) {}
            }
            String savedCat = savedInstanceState.getString("saved_toku_cat");
            if (savedCat != null && !savedCat.isEmpty()) {
                selectedTokuCategory = savedCat;
            }
            String savedFmt = savedInstanceState.getString("saved_toku_format");
            if (savedFmt != null && !savedFmt.isEmpty()) {
                selectedTokuFormat = savedFmt;
            }
            String savedStatus = savedInstanceState.getString("saved_toku_status");
            if (savedStatus != null && !savedStatus.isEmpty()) {
                selectedTokuStatus = savedStatus;
            }
            paginationController.setCurrentPage(savedInstanceState.getInt("saved_page", 1));
        }
        if (id.shisen.app.ui.player.PlayerKeys.isTv()) {
            focusGridOnNextLoad = true;
        }
        boolean resetPage = (savedInstanceState == null);
        tabModeController.updateModeUI();
        if (isTokusatsuMode) {
            tabModeController.refreshTokuCategoriesAsync();
            tabModeController.selectTokuTab(targetTokuTab, resetPage);
        } else {
            tabModeController.selectTab(targetTab, resetPage);
        }

        // Logger performa DEBUG-ONLY: reportFullyDrawn resmi + log cold start sekali
        getWindow().getDecorView().post(() -> {
            id.shisen.app.util.PerfLogger.onFullyDrawn();
            try { reportFullyDrawn(); } catch (Throwable ignored) {}
        });

        // Silent background update check on app launch
        mainHandler.postDelayed(() -> AppUpdateManager.getInstance().checkUpdate(this, false), 2500);
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean("saved_toku_mode", isTokusatsuMode);
        if (currentTab != null) {
            outState.putString("saved_tab", currentTab.name());
        }
        if (currentTokuTab != null) {
            outState.putString("saved_toku_tab", currentTokuTab.name());
        }
        outState.putString("saved_toku_cat", selectedTokuCategory);
        outState.putString("saved_toku_format", selectedTokuFormat);
        outState.putString("saved_toku_status", selectedTokuStatus);
        outState.putInt("saved_page", paginationController.getCurrentPage());
    }

    void refreshFavoriteNewIndicator() {
        new Thread(() -> {
            final boolean hasNew = FavoriteEpisodeUpdater.hasNewEpisodes(this);
            mainHandler.post(() -> {
                if (deviceNav != null) deviceNav.setFavoriteNewIndicator(hasNew);
            });
        }, "shisen-fav-indicator").start();
    }

    void onFavoriteUpdatesRefreshed() {
        refreshFavoriteNewIndicator();
        if (currentTab == MainTab.FAVORIT) {
            loadCurrentFeed();
        } else if (currentTab == MainTab.MUSIM && isContinueLaneContext()) {
            refreshContinueLane();
        }
    }

    // ==========================================
    // Backup & restore data lokal (Settings)
    // ==========================================
    /** Dipanggil Settings: buat file backup di Download/Shisen (Android 10+ tanpa izin). */
    public void createBackupFromSettings() {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q
                && ContextCompat.checkSelfPermission(this, android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            pendingBackupAfterStoragePermission = true;
            androidx.core.app.ActivityCompat.requestPermissions(this,
                    new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE},
                    REQ_BACKUP_STORAGE_PERMISSION);
            return;
        }
        runCreateBackup(false);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQ_BACKUP_STORAGE_PERMISSION) return;
        boolean granted = grantResults.length > 0
                && grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED;
        boolean shouldRun = pendingBackupAfterStoragePermission;
        pendingBackupAfterStoragePermission = false;
        if (shouldRun) runCreateBackup(!granted);
    }

    private void runCreateBackup(boolean fallbackInternal) {
        Toast.makeText(this, R.string.backup_creating, Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            try {
                String json = id.shisen.app.data.backup.BackupManager.exportJson(this);
                String fileName = id.shisen.app.data.backup.BackupManager.defaultFileName();
                String location = fallbackInternal
                        ? id.shisen.app.data.backup.BackupManager.writeBackupFileInternal(this, fileName, json)
                        : id.shisen.app.data.backup.BackupManager.writeBackupFile(this, fileName, json);
                final String msg = getString(R.string.backup_success, location);
                mainHandler.post(() -> Toast.makeText(this, msg, Toast.LENGTH_LONG).show());
            } catch (Exception e) {
                final String reason = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
                final String msg = getString(R.string.backup_failed, reason);
                mainHandler.post(() -> Toast.makeText(this, msg, Toast.LENGTH_LONG).show());
            }
        }, "shisen-backup-export").start();
    }

    /** Dipanggil Settings: pilih file backup lewat SAF, picker mulai di Download/Shisen bila didukung. */
    public void pickBackupFile() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/json", "text/plain", "application/octet-stream"});
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            try {
                android.net.Uri initial = android.provider.DocumentsContract.buildDocumentUri(
                        "com.android.externalstorage.documents",
                        "primary:Download/" + id.shisen.app.data.backup.BackupManager.BACKUP_DIR_NAME);
                intent.putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI, initial);
            } catch (Throwable ignored) {}
        }
        try {
            backupRestoreLauncher.launch(intent);
        } catch (Exception e) {
            Toast.makeText(this, R.string.backup_no_picker, Toast.LENGTH_SHORT).show();
        }
    }

    private void restoreBackupFromUri(android.net.Uri uri) {
        new Thread(() -> {
            try {
                String json = id.shisen.app.data.backup.BackupManager.readText(this, uri);
                id.shisen.app.data.backup.BackupManager.RestoreResult res =
                        id.shisen.app.data.backup.BackupManager.restoreJson(this, json);
                final String msg = getString(R.string.backup_restore_success,
                        res.bookmarks, res.history, res.watchedEps, res.watchProgress);
                mainHandler.post(() -> {
                    Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
                    afterBackupRestore();
                });
            } catch (Exception e) {
                final String msg = e instanceof org.json.JSONException
                        ? getString(R.string.backup_restore_invalid)
                        : getString(R.string.backup_restore_failed,
                                e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName());
                mainHandler.post(() -> Toast.makeText(this, msg, Toast.LENGTH_LONG).show());
            }
        }, "shisen-backup-restore").start();
    }

    private void afterBackupRestore() {
        AnimeThemeManager.reloadTheme(this);
        applyCurrentTheme();
        AniListClient.setAdultContentEnabled(AppSettings.isAdultContentEnabled(this));
        AniListClient.setSafeModeEnabled(AppSettings.isEffectiveSafeMode(this));
        if (settingsViewController != null) settingsViewController.refreshUI();
        refreshFavoriteNewIndicator();
        if (currentTab == MainTab.RIWAYAT || currentTab == MainTab.FAVORIT) {
            if (currentTab == MainTab.FAVORIT) updateSubFilterUI();
            loadCurrentFeed();
        } else if (currentTab == MainTab.MUSIM) {
            refreshContinueLane();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (lastAppliedThemeVersion != AnimeThemeManager.getThemeVersion()) {
            applyCurrentTheme();
        }
        if (isTokusatsuMode
                ? (currentTokuTab == TokuTab.RIWAYAT || currentTokuTab == TokuTab.FAVORIT)
                : (currentTab == MainTab.RIWAYAT || currentTab == MainTab.FAVORIT)) {
            loadCurrentFeed();
        } else {
            refreshContinueLane();
        }
        refreshFavoriteNewIndicator();
        // Sinkronkan widget home screen "Lanjut Tonton" dengan riwayat terbaru
        id.shisen.app.ui.widget.ContinueWatchingWidgetProvider.requestUpdate(this);
        FavoriteEpisodeUpdater.refreshIfStale(this, this::onFavoriteUpdatesRefreshed);
        if (id.shisen.app.ui.player.PlayerKeys.isTv() && getCurrentFocus() == null && rvGrid != null) {
            rvGrid.post(() -> {
                if (getCurrentFocus() == null && !focusFirstGridItem() && menuItemMusim != null) {
                    menuItemMusim.requestFocus();
                }
            });
        }
    }

    @Override
    protected void onDestroy() {
        mainHandler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    /* package */ void applyCurrentTheme() {
        lastAppliedThemeVersion = AnimeThemeManager.getThemeVersion();
        int accent = AnimeThemeManager.getPrimaryAccentColor(this);
        int surface = AnimeThemeManager.getSurfaceColor(this);
        boolean isTv = id.shisen.app.ui.player.PlayerKeys.isTv();
        boolean isTensura = !isTv && AnimeThemeManager.isTensuraTheme(this);
        boolean isLiquidGlassTheme = AnimeThemeManager.isLiquidGlassTheme(this);
        boolean isLiquidGlass = !isTv && isLiquidGlassTheme;
        boolean isClassic = !isTv && AnimeThemeManager.isClassicTheme(this);
        boolean isAero = !isTv && AnimeThemeManager.isAeroTheme(this);
        boolean isModernSkin = !isTv && (AnimeThemeManager.isYorhaTheme(this)
                || AnimeThemeManager.isMagiTheme(this) || AnimeThemeManager.isSakuraTheme(this));

        if (layoutMainRoot != null) {
            layoutMainRoot.setBackground(AnimeThemeManager.createRootCanvasDrawable(this));
        }
        SystemUiHelper.applySystemBarsTheme(this);

        if (ivHeaderEmblem != null && !isTv) {
            float d = getResources().getDisplayMetrics().density;
            android.view.ViewGroup.LayoutParams lp = ivHeaderEmblem.getLayoutParams();
            if (lp != null) {
                int sz = Math.round(24f * d);
                if (lp.width != sz || lp.height != sz) {
                    lp.width = sz;
                    lp.height = sz;
                    ivHeaderEmblem.setLayoutParams(lp);
                }
            }
            ivHeaderEmblem.setImageResource(R.drawable.ic_shisen_emblem);
            ivHeaderEmblem.setImageTintList(android.content.res.ColorStateList.valueOf(accent));
            ivHeaderEmblem.setPadding(0, 0, 0, 0);
            ivHeaderEmblem.setBackground(null);
        }
        ImageView ivAppLogoIcon = findViewById(R.id.iv_app_logo_icon);
        if (ivAppLogoIcon != null) {
            ivAppLogoIcon.setImageResource(R.drawable.ic_shisen_emblem);
            ivAppLogoIcon.setImageTintList(android.content.res.ColorStateList.valueOf(accent));
            ivAppLogoIcon.setPadding(0, 0, 0, 0);
            ivAppLogoIcon.setBackground(null);
        }
        int headerIconTint = (isTensura || isLiquidGlassTheme || isAero) ? 0xFFE8F4FF : accent;
        for (int btnId : new int[]{R.id.btn_downloads_trigger, R.id.btn_surprise_trigger}) {
            View headerBtn = findViewById(btnId);
            if (headerBtn instanceof ImageView) {
                ((ImageView) headerBtn).setImageTintList(android.content.res.ColorStateList.valueOf(headerIconTint));
                if (!isTv) {
                    AnimeThemeManager.applyBackgroundPreservingPadding(
                            headerBtn, AnimeThemeManager.createFrostedIconButtonDrawable(this));
                } else {
                    AnimeThemeManager.applyBackgroundPreservingPadding(
                            headerBtn, AnimeThemeManager.createTvFocusDrawable(this, false));
                }
            }
        }
        if (tvAppLogo != null) {
            tvAppLogo.setTextColor(0xFFF3F4F6);
        }
        if (tvAppLogoKanji != null) {
            tvAppLogoKanji.setTextColor(accent);
        }
        if (tvCurrentMenuBadge != null) {
            AnimeThemeManager.applyBackgroundPreservingPadding(
                    tvCurrentMenuBadge,
                    !isTv ? AnimeThemeManager.createSaoHeaderBadgeDrawable(this)
                          : AnimeThemeManager.createSearchCapsuleDrawable(this));
            if (!isTv) {
                tvCurrentMenuBadge.setTextColor((isTensura || isLiquidGlass || isAero) ? 0xFFE8F4FF : accent);
            }
        }
        if (pbLoading != null) {
            pbLoading.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(accent));
        }
        searchController.applyTheme(isTv, isLiquidGlassTheme, accent, headerIconTint);
        if (!isTv && layoutAuroraTop != null) {
            AnimeThemeManager.applyBackgroundPreservingPadding(
                    layoutAuroraTop, AnimeThemeManager.createAuroraHeaderDrawable(this, currentHeaderTopInset));
        }
        View topbarDivider = findViewById(R.id.view_topbar_divider);
        if (topbarDivider != null) {
            int dividerCenter = isLiquidGlassTheme
                    ? 0x59FFFFFF
                    : AnimeThemeManager.withAlpha(accent, isTv ? 0x4D : 0x66);
            topbarDivider.setBackground(new android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[]{0x00000000, dividerCenter, 0x00000000}));
        }
        subFilterController.applyTheme(isTv, accent, isLiquidGlass, isAero, isClassic);
        paginationController.applyTheme(isTv, accent, isTensura, isLiquidGlass, isAero);
        if (swipeRefresh != null) {
            swipeRefresh.setColorSchemeColors(accent);
            swipeRefresh.setProgressBackgroundColorSchemeColor(
                    isLiquidGlassTheme ? AnimeThemeManager.withAlpha(surface, 0xFF) : surface);
        }
        if (deviceNav != null) {
            deviceNav.applyTheme();
            deviceNav.onTabChanged(currentTab);
        }
        HorizontalScrollView scrollSubFilters = subFilterController.getScrollSubFilters();
        if (scrollSubFilters != null && scrollSubFilters.getVisibility() == View.VISIBLE) {
            updateSubFilterUI();
        }
        if (rvGrid != null) {
            rvGrid.getRecycledViewPool().clear();
        }
        if (gridAdapter != null && gridAdapter.getItemCount() > 0) {
            gridAdapter.notifyDataSetChanged();
        }
        if (settingsViewController != null) {
            settingsViewController.applyTheme();
        }
        layoutChromeHelper.applyLayoutModeChrome();
    }

    /* package */ void applyUiLayoutMode() {
        if (id.shisen.app.ui.player.PlayerKeys.isTv()) return;
        layoutChromeHelper.syncAdapterLayoutMode(true);
        if (!isTokusatsuMode && (currentTab == MainTab.AIRING || currentTab == MainTab.KATALOG)
                && gridAdapter != null && gridAdapter.getItemCount() > 0) {
            List<Anime> snapshot = gridAdapter.getItemsSnapshot();
            if (feedRenderHelper.shouldShowHero() && !snapshot.isEmpty()) {
                Anime hero = snapshot.get(0);
                List<Anime> rest = snapshot.size() > 1 ? snapshot.subList(1, snapshot.size()) : new ArrayList<>();
                gridAdapter.updateFeed(hero, rest);
            } else {
                gridAdapter.updateFeed(null, snapshot);
            }
        }
        layoutChromeHelper.applyLayoutModeChrome();
        if (deviceNav != null) {
            deviceNav.updateNavigationChrome();
        }
        boolean isSettings = isTokusatsuMode ? (currentTokuTab == TokuTab.PENGATURAN) : (currentTab == MainTab.PENGATURAN);
        boolean isJadwal = !isTokusatsuMode && currentTab == MainTab.JADWAL;
        if (paginationController.isLastPaginationVisible() && !isSettings && !isJadwal) {
            paginationController.restoreIfVisible();
        } else {
            hideAllPaginationChrome();
        }
        if (layoutMainRoot != null) {
            layoutMainRoot.requestApplyInsets();
        }
    }

    boolean shouldAllowSwimlanesForCurrentFeed() {
        // Mode LAYOUT_SHELF kini memakai Etalase Sorotan (Hero + grid 2 kolom), bukan swimlane horizontal.
        return false;
    }

    private void initViews() {
        layoutMainRoot = findViewById(R.id.layout_main_root);
        layoutAuroraTop = findViewById(R.id.layout_aurora_top);
        ivHeaderEmblem = findViewById(R.id.iv_header_emblem);
        tvAppLogo = findViewById(R.id.tv_app_logo);
        tvAppLogoKanji = findViewById(R.id.tv_app_logo_kanji);
        String kanji = getString(R.string.app_logo_kanji);
        if (tvAppLogoKanji != null) {
            if (TextUtils.isEmpty(kanji)) {
                tvAppLogoKanji.setVisibility(View.GONE);
            } else {
                tvAppLogoKanji.setText(kanji);
                tvAppLogoKanji.setVisibility(View.VISIBLE);
            }
        }
        tvCurrentMenuBadge = findViewById(R.id.tv_current_menu_badge);
        pbLoading = findViewById(R.id.pb_header_loading);
        View btnSurpriseTrigger = findViewById(R.id.btn_surprise_trigger);
        if (btnSurpriseTrigger != null) {
            id.shisen.app.util.MotionHelper.attachLiquidGlassTouch(btnSurpriseTrigger);
            btnSurpriseTrigger.setOnClickListener(v -> {
                HapticHelper.performClick(v);
                List<Anime> pool = gridAdapter != null ? gridAdapter.getItemsSnapshot() : null;
                new SurpriseCardDialog(this, pool).show();
            });
        }
        View btnDownloadsTrigger = findViewById(R.id.btn_downloads_trigger);
        if (btnDownloadsTrigger != null) {
            id.shisen.app.util.MotionHelper.attachLiquidGlassTouch(btnDownloadsTrigger);
            btnDownloadsTrigger.setOnClickListener(v -> {
                HapticHelper.performClick(v);
                id.shisen.app.ui.dialog.DownloadsDialog.show(this);
            });
        }

        searchController.bindViews();
        subFilterController.bindViews();

        swipeRefresh = findViewById(R.id.swipe_refresh);
        rvGrid = findViewById(R.id.rv_anime_grid);
        layoutEmpty = findViewById(R.id.layout_empty);
        tvEmptyTitle = findViewById(R.id.tv_empty_title);
        tvEmptyDesc = findViewById(R.id.tv_empty_desc);

        menuItemMusim = findViewById(R.id.menu_item_musim);
        menuItemAiring = findViewById(R.id.menu_item_airing);
        menuItemJadwal = findViewById(R.id.menu_item_jadwal);
        menuItemRiwayat = findViewById(R.id.menu_item_riwayat);
        menuItemFavorit = findViewById(R.id.menu_item_favorit);
        menuItemKatalog = findViewById(R.id.menu_item_katalog);
        menuItemGenre = findViewById(R.id.menu_item_genre);
        menuItemSettings = findViewById(R.id.menu_item_settings);

        tvMenuMusim = findViewById(R.id.tv_menu_musim);
        tvMenuAiring = findViewById(R.id.tv_menu_airing);
        tvMenuJadwal = findViewById(R.id.tv_menu_jadwal);
        tvMenuRiwayat = findViewById(R.id.tv_menu_riwayat);
        tvMenuFavorit = findViewById(R.id.tv_menu_favorit);
        tvMenuKatalog = findViewById(R.id.tv_menu_katalog);
        tvMenuGenre = findViewById(R.id.tv_menu_genre);
        tvMenuSettings = findViewById(R.id.tv_menu_settings);

        stubSettingsView = findViewById(R.id.stub_settings_view);
        scrollSettingsView = findViewById(R.id.scroll_settings_view);
        if (scrollSettingsView != null && settingsViewController == null) {
            settingsViewController = new SettingsViewController(this, scrollSettingsView);
        }

        paginationController.bindViews();

        applyCurrentTheme();
    }

    private void setupWindowInsets() {
        if (layoutMainRoot == null) return;
        ViewCompat.setOnApplyWindowInsetsListener(layoutMainRoot, (v, windowInsets) -> {
            androidx.core.graphics.Insets statusBars = windowInsets.getInsets(WindowInsetsCompat.Type.statusBars());
            androidx.core.graphics.Insets displayCutout = windowInsets.getInsets(WindowInsetsCompat.Type.displayCutout());
            androidx.core.graphics.Insets navBars = windowInsets.getInsets(WindowInsetsCompat.Type.navigationBars());

            int topInset = Math.max(statusBars.top, displayCutout.top);
            int bottomInset = navBars.bottom;
            int leftInset = Math.max(navBars.left, displayCutout.left);
            int rightInset = Math.max(navBars.right, displayCutout.right);
            float density = getResources().getDisplayMetrics().density;

            boolean hasSidebar = !id.shisen.app.ui.player.PlayerKeys.isTv()
                    && findViewById(R.id.layout_tv_side_rail) != null;
            String layoutMode = id.shisen.app.ui.player.PlayerKeys.isTv()
                    ? AppSettings.LAYOUT_ORIGINAL : AppSettings.getUiLayoutMode(this);
            boolean isEditorial = AppSettings.LAYOUT_EDITORIAL.equals(layoutMode);
            boolean isCompact = AppSettings.LAYOUT_COMPACT.equals(layoutMode);
            boolean isShelf = AppSettings.LAYOUT_SHELF.equals(layoutMode);

            if (layoutAuroraTop != null) {
                currentHeaderTopInset = topInset;
                int baseDp = hasSidebar
                        ? (isEditorial ? 46 : 42)
                        : (isCompact ? 46 : (isEditorial ? 50 : 48));
                int baseHeight = Math.round(baseDp * density);
                ViewGroup.LayoutParams lp = layoutAuroraTop.getLayoutParams();
                if (lp != null && lp.height != ViewGroup.LayoutParams.WRAP_CONTENT) {
                    lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                    layoutAuroraTop.setLayoutParams(lp);
                }
                layoutAuroraTop.setMinimumHeight(baseHeight + topInset);
                layoutAuroraTop.setPadding(hasSidebar ? 0 : leftInset, topInset, rightInset, 0);
                if (!id.shisen.app.ui.player.PlayerKeys.isTv()) {
                    AnimeThemeManager.applyBackgroundPreservingPadding(
                            layoutAuroraTop, AnimeThemeManager.createAuroraHeaderDrawable(this, currentHeaderTopInset));
                }
            }
            if (!hasSidebar && !id.shisen.app.ui.player.PlayerKeys.isTv()) {
                int availWidthDp = Math.round((getResources().getDisplayMetrics().widthPixels - leftInset - rightInset) / density);
                layoutChromeHelper.updatePortraitHeaderCompactness(availWidthDp, density);
                if (tvAppLogoKanji != null) {
                    boolean hasKanji = !TextUtils.isEmpty(getString(R.string.app_logo_kanji));
                    tvAppLogoKanji.setVisibility((!isCompact && hasKanji && availWidthDp >= 350) ? View.VISIBLE : View.GONE);
                }
            }

            if (deviceNav != null) {
                deviceNav.applyInsets(topInset, bottomInset, leftInset, rightInset, density);
            }

            boolean usesDedicatedBottomNav = !hasSidebar && AppSettings.usesBottomDockNavigation(this);
            if (rvGrid != null) {
                int bottomDp = hasSidebar ? 18 : (usesDedicatedBottomNav ? (isCompact ? 96 : (isEditorial ? 88 : 90)) : 80);
                int basePaddingBottom = (int) (bottomDp * density);
                int finalBottom = basePaddingBottom + (hasSidebar ? 0 : bottomInset);
                int basePaddingH = (int) ((isCompact ? 4 : (isEditorial ? 12 : (isShelf ? 6 : 8))) * density);
                int basePaddingTop = (int) ((isCompact ? 4 : (isEditorial ? 10 : (isShelf ? 8 : 6))) * density);
                rvGrid.setPadding((hasSidebar ? 0 : leftInset) + basePaddingH, basePaddingTop, rightInset + basePaddingH, finalBottom);
            }
            if (!id.shisen.app.ui.player.PlayerKeys.isTv()) {
                int splitBottomDp = usesDedicatedBottomNav ? (isCompact ? 76 : (isShelf ? 73 : 71)) : 14;
                int splitBottom = Math.round(splitBottomDp * density) + (hasSidebar ? 0 : bottomInset);
                paginationController.applySplitBottomMargin(splitBottom);
            }
            if (scrollSettingsView != null && !id.shisen.app.ui.player.PlayerKeys.isTv()) {
                int settingsBottom = usesDedicatedBottomNav
                        ? ((int) ((isCompact ? 92 : 84) * density) + bottomInset)
                        : ((int) ((hasSidebar ? 24 : 84) * density) + bottomInset);
                scrollSettingsView.setPadding(
                        scrollSettingsView.getPaddingLeft(),
                        scrollSettingsView.getPaddingTop(),
                        hasSidebar ? rightInset : 0,
                        settingsBottom);
            }

            return windowInsets;
        });
    }

    @Override
    public void onConfigurationChanged(@NonNull android.content.res.Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (!id.shisen.app.ui.player.PlayerKeys.isTv() && newConfig.orientation != lastBoundOrientation) {
            rebindOrientationLayout(newConfig.orientation);
            return;
        }
        if (rvGrid != null && rvGrid.getLayoutManager() instanceof GridLayoutManager) {
            ((GridLayoutManager) rvGrid.getLayoutManager()).setSpanCount(layoutChromeHelper.calculateGridSpan());
            if (gridAdapter != null) {
                gridAdapter.notifyDataSetChanged();
            }
        }
        if (layoutMainRoot != null) {
            layoutMainRoot.requestApplyInsets();
        }
    }

    private void rebindOrientationLayout(int newOrientation) {
        String savedSearch = searchController.getRawQuery();
        boolean wasSearchExpanded = searchController.isExpanded();
        boolean wasEmpty = layoutEmpty != null && layoutEmpty.getVisibility() == View.VISIBLE;
        android.view.View oldCtxBar = subFilterController.getContextualBar();
        boolean wasCtxVisible = oldCtxBar != null && oldCtxBar.getVisibility() == View.VISIBLE;
        TextView oldCtxTitle = oldCtxBar != null ? oldCtxBar.findViewById(R.id.tv_contextual_title) : null;
        CharSequence savedCtxTitle = (wasCtxVisible && oldCtxTitle != null) ? oldCtxTitle.getText() : null;
        TextView oldClearBtn = subFilterController.getClearHistoryAllButton();
        boolean wasClearVisible = oldClearBtn != null && oldClearBtn.getVisibility() == View.VISIBLE;
        CharSequence savedClearText = (wasClearVisible && oldClearBtn != null) ? oldClearBtn.getText() : null;

        lastBoundOrientation = newOrientation;
        // Putus referensi DeviceNav & lazy SettingsView sebelum setContentView() orientasi baru
        deviceNav = null;
        settingsViewController = null;
        scrollSettingsView = null;
        stubSettingsView = null;
        lastAppliedThemeVersion = -1;
        setContentView(R.layout.activity_main);
        SystemUiHelper.applySystemBarsTheme(this);

        initViews();
        deviceNav = new id.shisen.app.ui.DeviceNav(this);
        deviceNav.init(getWindow().getDecorView());
        setupWindowInsets();
        layoutChromeHelper.setupRecyclerView();

        // Pulihkan query sebelum setupListeners() agar TextWatcher tidak memicu fetch ulang
        searchController.restoreQueryBeforeListeners(savedSearch);

        setupListeners();

        tabModeController.updateModeUI();
        updateTabsUI();
        updateSubFilterUI();
        searchController.restoreExpandedState(wasSearchExpanded);

        boolean isSettings = isTokusatsuMode ? (currentTokuTab == TokuTab.PENGATURAN) : (currentTab == MainTab.PENGATURAN);
        boolean isHistoryOrFavorite = isTokusatsuMode
                ? (currentTokuTab == TokuTab.RIWAYAT || currentTokuTab == TokuTab.FAVORIT)
                : (currentTab == MainTab.RIWAYAT || currentTab == MainTab.FAVORIT);
        if (!isSettings && wasCtxVisible && savedCtxTitle != null
                && (isHistoryOrFavorite || wasSearchExpanded || !savedSearch.trim().isEmpty())) {
            android.view.View ctxBar = subFilterController.getContextualBar();
            if (ctxBar != null) ctxBar.setVisibility(View.VISIBLE);
            TextView ctxTitle = ctxBar != null ? ctxBar.findViewById(R.id.tv_contextual_title) : null;
            if (ctxTitle != null) ctxTitle.setText(savedCtxTitle);
            TextView clearBtn = subFilterController.getClearHistoryAllButton();
            if (clearBtn != null) {
                clearBtn.setVisibility(wasClearVisible ? View.VISIBLE : View.GONE);
                if (wasClearVisible && savedClearText != null) clearBtn.setText(savedClearText);
            }
        }
        if (isSettings) {
            if (swipeRefresh != null) swipeRefresh.setVisibility(View.GONE);
            hideAllPaginationChrome();
            subFilterController.hideAll();
            tabModeController.ensureSettingsViewInflated();
            if (scrollSettingsView != null) scrollSettingsView.setVisibility(View.VISIBLE);
            if (settingsViewController != null) settingsViewController.refreshUI();
        } else {
            if (scrollSettingsView != null) scrollSettingsView.setVisibility(View.GONE);
            if (swipeRefresh != null) swipeRefresh.setVisibility(View.VISIBLE);
            if (wasEmpty) {
                if (layoutEmpty != null) layoutEmpty.setVisibility(View.VISIBLE);
                if (tvEmptyTitle != null) tvEmptyTitle.setText(R.string.empty_no_data_title);
                if (tvEmptyDesc != null) tvEmptyDesc.setText(R.string.empty_no_data_desc);
                hideAllPaginationChrome();
            } else if (paginationController.isLastPaginationVisible()) {
                paginationController.restoreIfVisible();
            }
        }

        if (layoutMainRoot != null) {
            layoutMainRoot.requestApplyInsets();
        }
    }

    private void setupListeners() {
        swipeRefresh.setOnChildScrollUpCallback((parent, child) ->
                rvGrid != null && rvGrid.canScrollVertically(-1));
        swipeRefresh.setOnRefreshListener(() -> {
            paginationController.resetPage();
            loadCurrentFeed();
        });

        paginationController.setupListeners(rvGrid);

        // 1. Folded Floating Menu Triggers (Bottom-Right FAB + Scrim)
        // 7 Menu Items
        if (menuItemMusim != null) menuItemMusim.setOnClickListener(v -> selectMenuItem(MainTab.MUSIM));
        if (menuItemAiring != null) menuItemAiring.setOnClickListener(v -> selectMenuItem(MainTab.AIRING));
        if (menuItemJadwal != null) menuItemJadwal.setOnClickListener(v -> selectMenuItem(MainTab.JADWAL));
        if (menuItemRiwayat != null) menuItemRiwayat.setOnClickListener(v -> selectMenuItem(MainTab.RIWAYAT));
        if (menuItemFavorit != null) menuItemFavorit.setOnClickListener(v -> selectMenuItem(MainTab.FAVORIT));
        if (menuItemKatalog != null) menuItemKatalog.setOnClickListener(v -> selectMenuItem(MainTab.KATALOG));
        if (menuItemGenre != null) menuItemGenre.setOnClickListener(v -> selectMenuItem(MainTab.GENRE));

        if (menuItemSettings != null) {
            menuItemSettings.setOnClickListener(v -> selectMenuItem(MainTab.PENGATURAN));
        }

        View.OnClickListener checkUpdateClick = v -> {
            HapticHelper.performClick(v);
            AppUpdateManager.getInstance().checkUpdate(this, true);
        };
        if (tvAppLogo != null) {
            tvAppLogo.setOnClickListener(checkUpdateClick);
        }
        if (ivHeaderEmblem != null) {
            ivHeaderEmblem.setOnClickListener(checkUpdateClick);
        }

        // 2. Dynamic Fluid Searchbar Transitions
        searchController.setupListeners();

        // 3. Contextual Action Button (Riwayat: Hapus Semua, Katalog: Reset Filter, Genre: Pilih Genre)
        TextView btnClearHistoryAll = subFilterController.getClearHistoryAllButton();
        TextView btnTokuFilter = subFilterController.getTokuFilterButton();
        TextView tvContextualTitle = subFilterController.getContextualBar() != null
                ? subFilterController.getContextualBar().findViewById(R.id.tv_contextual_title) : null;
        if (btnClearHistoryAll != null) {
            btnClearHistoryAll.setOnClickListener(v -> {
                HapticHelper.performClick(v);
                if (isTokusatsuMode ? (currentTokuTab == TokuTab.RIWAYAT) : (currentTab == MainTab.RIWAYAT)) {
                    AlertDialog dialog = new AlertDialog.Builder(this)
                            .setTitle(R.string.dialog_clear_history_title)
                            .setMessage(R.string.dialog_clear_history_msg)
                            .setPositiveButton(R.string.action_clear_all, (d, which) -> {
                                new Thread(() -> {
                                    MenatapDatabase.getInstance(this).clearAllHistory();
                                    mainHandler.post(() -> {
                                        if (isFinishing() || isDestroyed()) return;
                                        Toast.makeText(this, R.string.toast_history_cleared, Toast.LENGTH_SHORT).show();
                                        loadCurrentFeed();
                                    });
                                }).start();
                            })
                            .setNegativeButton(R.string.dialog_cancel, null)
                            .create();
                    id.shisen.app.util.SystemUiHelper.setupDialogBounds(dialog, this);
                    dialog.show();
                } else if (isTokusatsuMode && currentTokuTab == TokuTab.KATALOG) {
                    resetTokuFilterState();
                    updateTabsUI();
                    updateSubFilterUI();
                    loadCurrentFeed();
                } else if (currentTab == MainTab.KATALOG) {
                    if (subFilterController.isCatalogFilterActive()) {
                        resetCatalogFilterState();
                        updateTabsUI();
                        updateSubFilterUI();
                        loadCurrentFeed();
                    } else {
                        showCatalogFilterDialog();
                    }
                } else if (currentTab == MainTab.GENRE) {
                    showGenreSelectorDialog();
                }
            });
        }

        if (btnTokuFilter != null) {
            btnTokuFilter.setOnClickListener(v -> {
                if (isTokusatsuMode && currentTokuTab == TokuTab.KATALOG) {
                    HapticHelper.performClick(v);
                    showTokuCatalogFilterDialog(null);
                }
            });
        }

        if (tvContextualTitle != null) {
            tvContextualTitle.setOnClickListener(v -> {
                if (isTokusatsuMode && currentTokuTab == TokuTab.KATALOG) {
                    HapticHelper.performClick(v);
                    showTokuCatalogFilterDialog(null);
                } else if (currentTab == MainTab.KATALOG) {
                    HapticHelper.performClick(v);
                    showCatalogFilterDialog();
                } else if (currentTab == MainTab.GENRE) {
                    HapticHelper.performClick(v);
                    showGenreSelectorDialog();
                }
            });
        }
    }

    public void toggleTokusatsuMode() {
        tabModeController.toggleTokusatsuMode();
    }

    public void setTokusatsuMode(boolean enabled) {
        tabModeController.setTokusatsuMode(enabled);
    }

    public void selectTokuTab(TokuTab tab) {
        tabModeController.selectTokuTab(tab);
    }

    public void selectMenuItem(MainTab tab) {
        tabModeController.selectMenuItem(tab);
    }

    void updateTabsUI() {
        tabModeController.updateTabsUI();
    }

    public void collapseFluidSearch() {
        searchController.collapseFluidSearch();
    }

    // --- CONTEXTUAL SUB-FILTER BAR (Tatap Parity) ---

    // Folder Favorit: buat / rename / hapus / pindah
    // ==========================================
    void showFolderNameDialog(final MenatapDatabase.BookmarkFolder existing) {
        final android.widget.EditText input = new android.widget.EditText(this);
        input.setSingleLine(true);
        input.setHint(R.string.folder_name_hint);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        input.setPadding(pad, pad / 2, pad, pad / 2);
        if (existing != null) input.setText(existing.name);
        new AlertDialog.Builder(this)
                .setTitle(existing == null ? R.string.folder_new : R.string.folder_rename)
                .setView(input)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    String name = input.getText() != null ? input.getText().toString().trim() : "";
                    if (name.isEmpty()) {
                        Toast.makeText(this, R.string.folder_name_empty, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    MenatapDatabase db = MenatapDatabase.getInstance(this);
                    if (existing == null) {
                        long id = db.createBookmarkFolder(name);
                        if (id <= 0) {
                            Toast.makeText(this, R.string.folder_name_exists, Toast.LENGTH_SHORT).show();
                            return;
                        }
                        selectedBookmarkFolderId = id;
                    } else if (!db.renameBookmarkFolder(existing.id, name)) {
                        Toast.makeText(this, R.string.folder_name_exists, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    paginationController.resetPage();
                    updateSubFilterUI();
                    loadCurrentFeed();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    void showFolderActionsDialog(final MenatapDatabase.BookmarkFolder folder) {
        String[] options = {
                getString(R.string.folder_rename),
                getString(R.string.folder_delete)
        };
        new AlertDialog.Builder(this)
                .setTitle(folder.name != null ? folder.name : getString(R.string.folder_default))
                .setItems(options, (d, which) -> {
                    if (which == 0) {
                        showFolderNameDialog(folder);
                    } else {
                        confirmDeleteFolder(folder);
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    void confirmDeleteFolder(final MenatapDatabase.BookmarkFolder folder) {
        String name = folder.name != null ? folder.name : getString(R.string.folder_default);
        new AlertDialog.Builder(this)
                .setTitle(R.string.folder_delete_confirm_title)
                .setMessage(getString(R.string.folder_delete_confirm_msg, name))
                .setPositiveButton(R.string.folder_delete, (d, w) -> {
                    MenatapDatabase.getInstance(this).deleteBookmarkFolder(folder.id);
                    if (selectedBookmarkFolderId == folder.id) {
                        selectedBookmarkFolderId = MenatapDatabase.DEFAULT_FOLDER_ID;
                    }
                    paginationController.resetPage();
                    updateSubFilterUI();
                    loadCurrentFeed();
                    Toast.makeText(this, R.string.folder_delete_done, Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    void showMoveToFolderDialog(final Anime anime) {
        if (anime == null || anime.slug == null) return;
        MenatapDatabase db = MenatapDatabase.getInstance(this);
        long currentFolder = db.getBookmarkFolderId(anime.slug);
        List<MenatapDatabase.BookmarkFolder> targets = new ArrayList<>();
        List<String> names = new ArrayList<>();
        for (MenatapDatabase.BookmarkFolder f : db.getBookmarkFolders()) {
            if (f.id == currentFolder) continue;
            targets.add(f);
            names.add(f.name != null ? f.name : getString(R.string.folder_default));
        }
        if (targets.isEmpty()) {
            Toast.makeText(this, R.string.folder_move_none, Toast.LENGTH_SHORT).show();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.folder_move_title, anime.getDisplayTitle()))
                .setItems(names.toArray(new String[0]), (d, which) -> {
                    MenatapDatabase.BookmarkFolder target = targets.get(which);
                    db.moveBookmarkToFolder(anime.slug, target.id);
                    Toast.makeText(this, getString(R.string.folder_moved,
                            target.name != null ? target.name : getString(R.string.folder_default)),
                            Toast.LENGTH_SHORT).show();
                    updateSubFilterUI();
                    loadCurrentFeed();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    void updateSubFilterUI() {
        subFilterController.updateSubFilterUI(null);
    }

    private void resetTokuFilterState() {
        selectedTokuCategory = "Semua";
        selectedTokuFormat = "ALL";
        selectedTokuStatus = "ALL";
        paginationController.resetPage();
    }

    void showTokuCatalogFilterDialog(String initialSection) {
        CatalogFilterDialogs.showTokuCatalogFilterDialog(this, initialSection);
    }

    private void resetCatalogFilterState() {
        filterCatalogSort = "popularity";
        filterCatalogYear = "";
        filterCatalogSeason = "";
        filterCatalogMonth = "";
        filterCatalogType = "";
        filterCatalogStatus = "";
        filterCatalogGenre = "";
        paginationController.resetPage();
    }

    /* package */ void setupDialogWindowBounds(Dialog dialog) {
        SystemUiHelper.setupCustomDialogBounds(dialog, this);
    }

    void showCatalogFilterDialog() {
        CatalogFilterDialogs.showCatalogFilterDialog(this);
    }

    void showGenreSelectorDialog() {
        CatalogFilterDialogs.showGenreSelectorDialog(this);
    }

    private void setGenreFilter(String title) {
        selectedGenre = title;
        currentTab = MainTab.GENRE;
        paginationController.resetPage();
        if (id.shisen.app.ui.player.PlayerKeys.isTv()) focusGridOnNextLoad = true;
        updateTabsUI();
        updateSubFilterUI();
        loadCurrentFeed();
    }

    /* package */ TextView createSubFilterChip(String text, boolean isSelected) {
        return subFilterController.createSubFilterChip(text, isSelected);
    }

    /* package */ void setLoading(boolean loading) {
        pbLoading.setVisibility(loading ? View.VISIBLE : View.GONE);
        if (!loading) {
            swipeRefresh.setRefreshing(false);
        }
    }

    void hideAllPaginationChrome() {
        paginationController.hideAllPaginationChrome();
    }

    void updatePaginationUI(int currentCount, int pageSize, boolean hasNextPage) {
        paginationController.updatePaginationUI(currentCount, pageSize, hasNextPage);
    }

    /* package */ void loadCurrentFeed() {
        feedRenderHelper.loadCurrentFeed();
    }

    void performSearch(String query) {
        feedRenderHelper.performSearch(query);
    }

    /* package */ void displayResults(int expectedSeq, List<Anime> rawList, String emptyTitle, String emptyDesc, int pageSize, boolean hasNextPage, boolean hasStaleData) {
        feedRenderHelper.displayResults(expectedSeq, rawList, emptyTitle, emptyDesc, pageSize, hasNextPage, hasStaleData);
    }

    /* package */ void applyPendingTvFocus(boolean hasItems) {
        feedRenderHelper.applyPendingTvFocus(hasItems);
    }

    boolean isFocusInTopGridRow(View focus) {
        if (focus == null || rvGrid == null) return false;
        View parentCard = focus;
        while (parentCard != null && parentCard.getParent() != rvGrid) {
            if (parentCard.getParent() instanceof View) {
                parentCard = (View) parentCard.getParent();
            } else {
                return false;
            }
        }
        if (parentCard == null || parentCard.getParent() != rvGrid) return false;
        int pos = rvGrid.getChildAdapterPosition(parentCard);
        if (pos < 0) return false;
        int spanCount = layoutChromeHelper.calculateGridSpan();
        if (gridAdapter != null && gridAdapter.getItemCount() > 0) {
            int firstType = gridAdapter.getItemViewType(0);
            if (firstType == AnimeAdapter.VIEW_TYPE_HERO) {
                return pos == 0;
            }
            if (firstType == AnimeAdapter.VIEW_TYPE_HEADER) {
                return pos <= spanCount;
            }
        }
        return pos < spanCount;
    }

    private boolean focusTopBarControl() {
        View[] candidates = {
                paginationController.getBtnNextPage(),
                paginationController.getBtnPrevPage(),
                subFilterController.getTokuFilterButton(),
                subFilterController.getClearHistoryAllButton()
        };
        for (View v : candidates) {
            if (v != null && v.isShown() && v.isFocusable() && v.requestFocus()) {
                return true;
            }
        }
        return false;
    }

    private boolean isViewInside(View child, View container) {
        for (View cur = child; cur != null; cur = (cur.getParent() instanceof View) ? (View) cur.getParent() : null) {
            if (cur == container) return true;
        }
        return false;
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            int keyCode = event.getKeyCode();
            View focus = getCurrentFocus();

            Boolean searchHandled = searchController.handleDispatchKeyEvent(keyCode, focus);
            if (searchHandled != null) {
                return searchHandled;
            }
            if (!searchController.isExpanded() && id.shisen.app.ui.player.PlayerKeys.isTv()) {
                // Pastikan Hero/grid baris atas mudah naik ke pagination/topbar & turun kembali ke konten
                HorizontalScrollView scrollSubFilters = subFilterController.getScrollSubFilters();
                LinearLayout layoutSubChips = subFilterController.getLayoutSubChips();
                if (keyCode == KeyEvent.KEYCODE_DPAD_UP) {
                    boolean subVisible = scrollSubFilters != null && scrollSubFilters.getVisibility() == View.VISIBLE
                            && layoutSubChips != null && layoutSubChips.getChildCount() > 0;
                    if (isFocusInTopGridRow(focus)) {
                        if (!subVisible && focusTopBarControl()) {
                            return true;
                        }
                    } else if (subVisible && isViewInside(focus, layoutSubChips)) {
                        if (focusTopBarControl()) {
                            return true;
                        }
                    }
                } else if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                    if (focus == paginationController.getBtnPrevPage()
                            || focus == paginationController.getBtnNextPage()
                            || focus == subFilterController.getTokuFilterButton()
                            || focus == subFilterController.getClearHistoryAllButton()) {
                        if (scrollSubFilters != null && scrollSubFilters.getVisibility() == View.VISIBLE
                                && layoutSubChips != null && layoutSubChips.getChildCount() > 0) {
                            for (int i = 0; i < layoutSubChips.getChildCount(); i++) {
                                View chip = layoutSubChips.getChildAt(i);
                                if (chip != null && chip.isFocusable() && chip.requestFocus()) {
                                    return true;
                                }
                            }
                        }
                        if (focusFirstGridItem()) {
                            return true;
                        }
                    }
                }
            }
        }
        return super.dispatchKeyEvent(event);
    }

    public void onSafeModeChanged(boolean isSafeMode) {
        AniListClient.setAdultContentEnabled(AppSettings.isAdultContentEnabled(this));
        AniListClient.setSafeModeEnabled(AppSettings.isEffectiveSafeMode(this));
        swipeRefresh.setRefreshing(true);
        loadCurrentFeed();
    }

    /** Dipanggil Settings setelah preferensi mode konten dewasa berubah. */
    public void onAdultContentChanged() {
        AniListClient.setAdultContentEnabled(AppSettings.isAdultContentEnabled(this));
        AniListClient.setSafeModeEnabled(AppSettings.isEffectiveSafeMode(this));
        if (currentTab != MainTab.PENGATURAN) {
            swipeRefresh.setRefreshing(true);
            paginationController.resetPage();
            updateSubFilterUI();
            loadCurrentFeed();
        }
    }

    /* package */ void applyMotionPreference() {
        if (rvGrid == null || id.shisen.app.ui.player.PlayerKeys.isTv()) return;
        if (id.shisen.app.util.MotionHelper.isReducedMotion(this)) {
            rvGrid.setLayoutAnimation(null);
        } else {
            int animRes = AnimeThemeManager.isMagiTheme(this)
                    ? R.anim.layout_anim_magi_stagger
                    : R.anim.layout_anim_grid_stagger;
            rvGrid.setLayoutAnimation(android.view.animation.AnimationUtils.loadLayoutAnimation(
                    this, animRes));
        }
    }

    /* package */ void openSettingsDialog(boolean focusTheme) {
        selectMenuItem(MainTab.PENGATURAN);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == AppUpdateManager.REQUEST_CODE_INSTALL_PERMISSION) {
            AppUpdateManager.getInstance().onInstallPermissionResult(this);
        }
    }
}
