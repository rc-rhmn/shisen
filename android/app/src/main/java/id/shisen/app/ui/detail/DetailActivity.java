package id.shisen.app.ui.detail;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Html;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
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
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import id.shisen.app.R;
import id.shisen.app.data.cache.FeedCache;
import id.shisen.app.data.db.MenatapDatabase;
import id.shisen.app.data.model.Anime;
import id.shisen.app.data.model.Episode;
import id.shisen.app.data.service.AniChanClient;
import id.shisen.app.data.service.AniListClient;
import id.shisen.app.data.service.HiAnimeClient;
import id.shisen.app.data.service.MiruroClient;
import id.shisen.app.data.service.OtakudesuScraper;
import id.shisen.app.data.service.StreamResolver;
import id.shisen.app.data.service.TokuplayClient;
import id.shisen.app.data.subtitle.GtxTranslator;
import id.shisen.app.ui.adapter.AnimeAdapter;
import id.shisen.app.ui.adapter.EpisodeAdapter;
import id.shisen.app.ui.adapter.RelatedAnimeAdapter;
import id.shisen.app.ui.player.PlaybackDataHolder;
import id.shisen.app.ui.player.PlayerActivity;
import id.shisen.app.util.AnimeThemeManager;
import id.shisen.app.util.AppSettings;
import id.shisen.app.util.HapticHelper;
import id.shisen.app.util.ImageLoader;
import id.shisen.app.util.LocaleHelper;
import id.shisen.app.util.SystemUiHelper;
import id.shisen.app.util.TitleMatcher;

public class DetailActivity extends AppCompatActivity {

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(LocaleHelper.onAttach(newBase));
    }

    private View layoutDetailRoot;
    private ImageView ivBackdrop;
    private ImageView ivPoster;
    private ImageButton btnBack;
    private TextView tvTitle;
    private TextView tvRomaji;
    private TextView tvMeta;
    private TextView tvSchedule;
    private TextView tvGenres;
    private com.google.android.material.chip.ChipGroup chipGroupMeta;
    private com.google.android.material.chip.ChipGroup chipGroupGenres;
    private TextView tvSynopsis;
    private TextView tvSynopsisToggle;
    private View layoutDetailActions;
    private Button btnPlayPrimary;
    private Button btnBookmark;
    private com.google.android.material.button.MaterialButton btnBatchDownload;
    private com.google.android.material.button.MaterialButton btnEpisodeViewMode;
    private ProgressBar pbEpisodesLoading;
    private RecyclerView rvEpisodes;

    private View layoutRelatedSeasons;
    private TextView tvRelatedSeasonsCount;
    private RecyclerView rvRelatedSeasons;
    private RelatedAnimeAdapter seasonsAdapter;

    private View layoutRelatedMovies;
    private TextView tvRelatedMoviesCount;
    private RecyclerView rvRelatedMovies;
    private RelatedAnimeAdapter moviesAdapter;

    private Anime anime;
    private EpisodeAdapter episodeAdapter;
    private final id.shisen.app.data.download.EpisodeDownloadManager.DownloadListener downloadListener =
            this::refreshDownloadStates;
    private final List<Episode> episodeList = new ArrayList<>();
    private final List<Episode> allEpisodeList = new ArrayList<>();
    private HorizontalScrollView scrollEpisodeRanges;
    private LinearLayout layoutEpisodeRanges;
    private static final java.util.concurrent.ExecutorService DETAIL_DB_IO =
            java.util.concurrent.Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final DetailEpisodeLoader episodeLoader = new DetailEpisodeLoader(this, mainHandler, DETAIL_DB_IO);
    private final DetailHeaderBinder headerBinder = new DetailHeaderBinder(this, mainHandler);
    private final DetailEpisodeGridController episodeGridController =
            new DetailEpisodeGridController(this, mainHandler, DETAIL_DB_IO);
    private int lastWatchedEp = 0;
    private int lastAppliedThemeVersion = -1;
    private int dbRefreshSeq = 0;
    private boolean isBookmarkedCached = false;
    private boolean isSynopsisExpanded = false;
    private boolean pendingAutoPlay = false;
    private AniListClient.RelationsResult cachedRelationsResult;
    private boolean enterTransitionStarted = false;

    private void startPostponedEnterTransitionOnce() {
        if (enterTransitionStarted) return;
        enterTransitionStarted = true;
        if (!isFinishing() && !isDestroyed()) {
            supportStartPostponedEnterTransition();
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        id.shisen.app.util.MotionHelper.configureDetailWindowTransitions(this);
        setContentView(R.layout.activity_detail);
        SystemUiHelper.applySystemBarsTheme(this);
        if (savedInstanceState == null && !id.shisen.app.util.MotionHelper.isReducedMotion(this)) {
            supportPostponeEnterTransition();
            mainHandler.postDelayed(this::startPostponedEnterTransitionOnce, 220L);
        } else {
            enterTransitionStarted = true;
        }

        if (getIntent() != null) {
            if (getIntent().hasExtra("anime")) {
                anime = (Anime) getIntent().getSerializableExtra("anime");
            }
            if (savedInstanceState == null && getIntent().getBooleanExtra("autoPlay", false)) {
                pendingAutoPlay = true;
                getIntent().removeExtra("autoPlay");
            }
        }
        if (anime == null && savedInstanceState != null) {
            anime = (Anime) savedInstanceState.getSerializable("saved_anime");
        }
        if (anime == null) {
            anime = DetailDataHolder.getAnime();
        }

        if (anime == null) {
            finish();
            return;
        }

        FeedCache.syncAiringProgress(anime);
        DetailDataHolder.setAnime(anime);

        initViews();
        setupWindowInsets();
        bindAnimeData();
        setupEpisodeRecycler();
        if (savedInstanceState == null) {
            id.shisen.app.util.MotionHelper.runStaggeredReveal(
                    this,
                    tvTitle,
                    tvRomaji,
                    tvMeta,
                    chipGroupGenres,
                    tvGenres,
                    layoutDetailActions,
                    btnBatchDownload,
                    rvEpisodes
            );
        }

        final Anime targetAnime = anime;
        final Anime snapshot = Anime.fromJson(targetAnime.toJson());
        snapshot.lastPlayedEp = targetAnime.lastPlayedEp;
        final boolean hadEmptySynopsis = (targetAnime.synopsis == null || targetAnime.synopsis.isEmpty());
        DETAIL_DB_IO.execute(() -> {
            FeedCache cache = FeedCache.getInstance(this);
            cache.hydrateAnime(snapshot);
            cache.saveAnimeMeta(snapshot);
            mainHandler.post(() -> {
                if (!isFinishing() && !isDestroyed() && targetAnime == anime) {
                    boolean keepHistoryBadge = targetAnime.lastPlayedEp > 0;
                    String savedHistoryBadge = targetAnime.epsCounter;
                    targetAnime.mergeMetadataFrom(snapshot);
                    FeedCache.syncAiringProgress(targetAnime);
                    if (keepHistoryBadge) {
                        targetAnime.epsCounter = savedHistoryBadge;
                    } else if (snapshot.epsCounter != null && !snapshot.epsCounter.isEmpty()) {
                        targetAnime.epsCounter = snapshot.epsCounter;
                    }
                    if (hadEmptySynopsis && targetAnime.synopsis != null && !targetAnime.synopsis.isEmpty()) {
                        bindAnimeData();
                    }
                }
            });
        });

        loadAccurateEpisodes();
        loadRelations();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (anime != null) {
            outState.putSerializable("saved_anime", anime);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (lastAppliedThemeVersion != AnimeThemeManager.getThemeVersion()) {
            SystemUiHelper.applySystemBarsTheme(this);
            applyDetailTheme();
        }
        refreshDetailDbStatesAsync();
        id.shisen.app.data.download.EpisodeDownloadManager.getInstance(this).addListener(downloadListener);
        headerBinder.retranslateSynopsisIfNeeded();
        restoreFallbackFocus();
    }

    private void restoreFallbackFocus() {
        if (layoutDetailRoot == null) return;
        layoutDetailRoot.post(() -> {
            if (getCurrentFocus() == null) {
                if (btnPlayPrimary != null && btnPlayPrimary.isEnabled()) {
                    btnPlayPrimary.requestFocus();
                } else if (btnBack != null) {
                    btnBack.requestFocus();
                }
            }
        });
    }

    private void initViews() {
        layoutDetailRoot = findViewById(R.id.layout_detail_root);
        ivBackdrop = findViewById(R.id.iv_detail_backdrop);
        ivPoster = findViewById(R.id.iv_detail_poster);
        View cardDetailPoster = findViewById(R.id.card_detail_poster);
        View transitionTarget = (cardDetailPoster != null && cardDetailPoster.getVisibility() == View.VISIBLE)
                ? cardDetailPoster : ivBackdrop;
        if (transitionTarget != null) {
            ViewCompat.setTransitionName(transitionTarget, id.shisen.app.util.MotionHelper.TRANSITION_POSTER);
            if (!enterTransitionStarted) {
                transitionTarget.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
                    @Override
                    public boolean onPreDraw() {
                        if (transitionTarget.getViewTreeObserver().isAlive()) {
                            transitionTarget.getViewTreeObserver().removeOnPreDrawListener(this);
                        }
                        startPostponedEnterTransitionOnce();
                        return true;
                    }
                });
            }
        }
        btnBack = findViewById(R.id.btn_detail_back);
        tvTitle = findViewById(R.id.tv_detail_title);
        tvRomaji = findViewById(R.id.tv_detail_romaji);
        tvMeta = findViewById(R.id.tv_detail_meta);
        tvSchedule = findViewById(R.id.tv_detail_schedule);
        tvGenres = findViewById(R.id.tv_detail_genres);
        chipGroupMeta = null;
        chipGroupGenres = findViewById(R.id.chipgroup_detail_genres);
        tvSynopsis = findViewById(R.id.tv_detail_synopsis);
        tvSynopsisToggle = findViewById(R.id.tv_synopsis_toggle);
        layoutDetailActions = findViewById(R.id.layout_detail_actions);
        btnPlayPrimary = findViewById(R.id.btn_play_primary);
        btnBookmark = findViewById(R.id.btn_toggle_bookmark);
        btnBatchDownload = findViewById(R.id.btn_batch_download);
        btnEpisodeViewMode = findViewById(R.id.btn_episode_view_mode);
        pbEpisodesLoading = findViewById(R.id.pb_episodes_loading);
        scrollEpisodeRanges = findViewById(R.id.scroll_episode_ranges);
        layoutEpisodeRanges = findViewById(R.id.layout_episode_ranges);
        rvEpisodes = findViewById(R.id.rv_detail_episodes);

        layoutRelatedSeasons = findViewById(R.id.layout_related_seasons);
        tvRelatedSeasonsCount = findViewById(R.id.tv_related_seasons_count);
        rvRelatedSeasons = findViewById(R.id.rv_detail_seasons);
        seasonsAdapter = new RelatedAnimeAdapter(this);
        rvRelatedSeasons.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        rvRelatedSeasons.setAdapter(seasonsAdapter);

        layoutRelatedMovies = findViewById(R.id.layout_related_movies);
        tvRelatedMoviesCount = findViewById(R.id.tv_related_movies_count);
        rvRelatedMovies = findViewById(R.id.rv_detail_movies);
        moviesAdapter = new RelatedAnimeAdapter(this);
        rvRelatedMovies.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        rvRelatedMovies.setAdapter(moviesAdapter);

        btnBack.setOnClickListener(v -> {
            HapticHelper.performClick(v);
            supportFinishAfterTransition();
        });

        btnBookmark.setOnClickListener(v -> {
            HapticHelper.performClick(v);
            if (anime == null) return;
            isBookmarkedCached = !isBookmarkedCached;
            applyBookmarkUiState(isBookmarkedCached);
            final Anime targetAnime = anime;
            DETAIL_DB_IO.execute(() -> {
                FeedCache.getInstance(this).saveAnimeMeta(targetAnime);
                MenatapDatabase.getInstance(this).toggleBookmark(targetAnime);
                boolean actual = MenatapDatabase.getInstance(this).isBookmarked(targetAnime.slug);
                mainHandler.post(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        isBookmarkedCached = actual;
                        applyBookmarkUiState(actual);
                    }
                });
            });
        });

        btnPlayPrimary.setOnClickListener(v -> {
            HapticHelper.performClick(v);
            startPlaybackAtLastOrFirst();
        });

        if (btnEpisodeViewMode != null) {
            btnEpisodeViewMode.setVisibility(!allEpisodeList.isEmpty() ? View.VISIBLE : View.GONE);
            episodeGridController.updateViewModeButtonIcon(
                    btnEpisodeViewMode, id.shisen.app.util.AppSettings.isEpisodeListMode(this));
            btnEpisodeViewMode.setOnClickListener(v -> {
                HapticHelper.performClick(v);
                episodeGridController.toggleEpisodeViewMode(
                        rvEpisodes, episodeAdapter, calculateEpisodeSpan(), btnEpisodeViewMode);
            });
            id.shisen.app.util.TvFocusHelper.attachFocusScale(btnEpisodeViewMode, 1.06f);
            if (id.shisen.app.ui.player.PlayerKeys.isTv()) {
                btnEpisodeViewMode.setOnKeyListener((v, keyCode, event) -> {
                    if (event.getAction() == android.view.KeyEvent.ACTION_DOWN) {
                        if (keyCode == android.view.KeyEvent.KEYCODE_DPAD_LEFT) {
                            View leftTarget = btnBookmark != null ? btnBookmark : btnPlayPrimary;
                            if (leftTarget != null && leftTarget.requestFocus()) return true;
                        } else if (keyCode == android.view.KeyEvent.KEYCODE_DPAD_RIGHT) {
                            if (btnBatchDownload != null && btnBatchDownload.getVisibility() == View.VISIBLE
                                    && btnBatchDownload.requestFocus()) return true;
                        } else if (keyCode == android.view.KeyEvent.KEYCODE_DPAD_DOWN) {
                            if (focusEpisodeRangeOrFirstRow()) return true;
                        }
                    }
                    return false;
                });
            }
        }
        if (btnBatchDownload != null) {
            btnBatchDownload.setVisibility(!allEpisodeList.isEmpty() ? View.VISIBLE : View.GONE);
            btnBatchDownload.setOnClickListener(v -> {
                HapticHelper.performClick(v);
                id.shisen.app.ui.dialog.DownloadSelectionDialog.showBatchDialog(
                        this, anime, allEpisodeList, episodeList, getActiveRangeLabel());
            });
            id.shisen.app.util.TvFocusHelper.attachFocusScale(btnBatchDownload, 1.06f);
            if (id.shisen.app.ui.player.PlayerKeys.isTv()) {
                btnBatchDownload.setOnKeyListener((v, keyCode, event) -> {
                    if (event.getAction() == android.view.KeyEvent.ACTION_DOWN) {
                        if (keyCode == android.view.KeyEvent.KEYCODE_DPAD_LEFT) {
                            View leftTarget = (btnEpisodeViewMode != null && btnEpisodeViewMode.getVisibility() == View.VISIBLE)
                                    ? btnEpisodeViewMode
                                    : (btnBookmark != null ? btnBookmark : btnPlayPrimary);
                            if (leftTarget != null && leftTarget.requestFocus()) return true;
                        } else if (keyCode == android.view.KeyEvent.KEYCODE_DPAD_DOWN) {
                            if (focusEpisodeRangeOrFirstRow()) return true;
                        }
                    }
                    return false;
                });
            }
        }
        updateEpisodeRecyclerNextFocusUp();

        tvSynopsisToggle.setOnClickListener(v -> {
            HapticHelper.performClick(v);
            isSynopsisExpanded = !isSynopsisExpanded;
            if (isSynopsisExpanded) {
                tvSynopsis.setMaxLines(Integer.MAX_VALUE);
                tvSynopsisToggle.setText(getString(R.string.detail_hide));
            } else {
                tvSynopsis.setMaxLines(3);
                tvSynopsisToggle.setText(getString(R.string.detail_read_more));
            }
        });

        View[] detailButtons = {btnBack, btnPlayPrimary, btnBookmark, tvSynopsisToggle};
        for (View btn : detailButtons) {
            if (btn != null) {
                btn.setFocusable(true);
                btn.setClickable(true);
                id.shisen.app.util.TvFocusHelper.attachFocusScale(btn, 1.05f);
            }
        }
        for (View lgBtn : new View[]{btnBack, btnPlayPrimary, btnBookmark, btnBatchDownload, btnEpisodeViewMode}) {
            id.shisen.app.util.MotionHelper.attachLiquidGlassTouch(lgBtn);
        }

        if (id.shisen.app.ui.player.PlayerKeys.isTv()) {
            View.OnKeyListener toEpisodesListener = (v, keyCode, event) -> {
                if (event.getAction() == android.view.KeyEvent.ACTION_DOWN && keyCode == android.view.KeyEvent.KEYCODE_DPAD_RIGHT) {
                    if (scrollEpisodeRanges != null && scrollEpisodeRanges.getVisibility() == View.VISIBLE
                            && layoutEpisodeRanges != null && layoutEpisodeRanges.getChildCount() > 0) {
                        View activeTab = layoutEpisodeRanges.getChildAt(episodeGridController.getSelectedRangeIndex());
                        if (activeTab == null) activeTab = layoutEpisodeRanges.getChildAt(0);
                        if (activeTab != null && activeTab.requestFocus()) {
                            return true;
                        }
                    }
                    if (rvEpisodes != null && rvEpisodes.getChildCount() > 0) {
                        View first = rvEpisodes.getChildAt(0);
                        if (first != null && first.requestFocus()) {
                            return true;
                        }
                    }
                    RecyclerView[] fallbackRelated = {rvRelatedSeasons, rvRelatedMovies};
                    for (RecyclerView rv : fallbackRelated) {
                        if (rv != null && rv.getVisibility() == View.VISIBLE && rv.getChildCount() > 0) {
                            View firstRel = rv.getChildAt(0);
                            if (firstRel != null && firstRel.requestFocus()) {
                                return true;
                            }
                        }
                    }
                }
                return false;
            };
            if (btnBack != null) btnBack.setOnKeyListener(toEpisodesListener);
            if (btnBookmark != null) btnBookmark.setOnKeyListener(toEpisodesListener);
            if (tvSynopsisToggle != null) tvSynopsisToggle.setOnKeyListener(toEpisodesListener);
            syncSynopsisToggleFocusDown();
        }

        applyDetailTheme();
        if (btnPlayPrimary != null) {
            btnPlayPrimary.post(btnPlayPrimary::requestFocus);
        }
    }

    private void applyDetailTheme() {
        lastAppliedThemeVersion = AnimeThemeManager.getThemeVersion();
        boolean sao = AnimeThemeManager.isMobileSaoEnabled();
        boolean tensura = !id.shisen.app.ui.player.PlayerKeys.isTv() && AnimeThemeManager.isTensuraTheme(this);
        boolean isLiquidGlassTheme = AnimeThemeManager.isLiquidGlassTheme(this);
        boolean liquidGlass = !id.shisen.app.ui.player.PlayerKeys.isTv() && isLiquidGlassTheme;
        boolean classic = !id.shisen.app.ui.player.PlayerKeys.isTv() && AnimeThemeManager.isClassicTheme(this);
        int accent = AnimeThemeManager.getPrimaryAccentColor(this);
        int surface = AnimeThemeManager.getSurfaceColor(this);
        int border = AnimeThemeManager.getBorderColor(this);
        float d = getResources().getDisplayMetrics().density;

        View scrim = findViewById(R.id.view_detail_gradient_scrim);
        if (layoutDetailRoot != null) {
            if (scrim == null) {
                layoutDetailRoot.setBackgroundColor(AnimeThemeManager.getVoidColor(this));
            } else {
                layoutDetailRoot.setBackground(AnimeThemeManager.createRootCanvasDrawable(this));
            }
        }
        boolean aero = !id.shisen.app.ui.player.PlayerKeys.isTv() && AnimeThemeManager.isAeroTheme(this);
        if (ivBackdrop instanceof id.shisen.app.ui.widget.FadingPosterImageView) {
            ((id.shisen.app.ui.widget.FadingPosterImageView) ivBackdrop)
                    .setBottomFadeEnabled(scrim != null && (tensura || liquidGlass || aero), 0.44f);
        }
        if (scrim != null) {
            if (tensura || liquidGlass || aero) {
                scrim.setVisibility(View.GONE);
            } else {
                scrim.setVisibility(View.VISIBLE);
                scrim.setBackground(AnimeThemeManager.createDetailHeroScrimDrawable(this));
            }
            View scrollContent = findViewById(R.id.layout_detail_scroll_content);
            if (scrollContent != null) {
                scrollContent.setBackground(sao ? AnimeThemeManager.createDetailScrollGradientDrawable(this) : null);
            }
        } else {
            View backdropContainer = findViewById(R.id.fl_detail_backdrop_container);
            if (backdropContainer instanceof android.view.ViewGroup
                    && ((android.view.ViewGroup) backdropContainer).getChildCount() > 1) {
                View landScrim = ((android.view.ViewGroup) backdropContainer).getChildAt(1);
                landScrim.setBackground(AnimeThemeManager.createDetailLandscapeScrimDrawable(this));
            }
        }
        if (btnBack != null) {
            AnimeThemeManager.applyBackgroundPreservingPadding(
                    btnBack, ensureTvFocusRing(this, AnimeThemeManager.createFrostedIconButtonDrawable(this), false, 17f));
            if (id.shisen.app.ui.player.PlayerKeys.isTv()) {
                btnBack.setImageTintList(android.content.res.ColorStateList.valueOf(isLiquidGlassTheme ? 0xFFF0FAFF : accent));
            } else {
                btnBack.setImageTintList(android.content.res.ColorStateList.valueOf(
                        isLiquidGlassTheme ? 0xFFF0FAFF : ContextCompat.getColor(this, R.color.text_frost_bright)));
            }
        }
        if (btnPlayPrimary != null) {
            btnPlayPrimary.setBackgroundTintList(null);
            int playFg = AnimeThemeManager.getPrimaryButtonTextColor(this);
            btnPlayPrimary.setStateListAnimator(null);
            if (btnPlayPrimary instanceof com.google.android.material.button.MaterialButton) {
                com.google.android.material.button.MaterialButton playMb =
                        (com.google.android.material.button.MaterialButton) btnPlayPrimary;
                playMb.setCornerRadius(Math.round(AnimeThemeManager.getThemeCornerRadiusDp(this, 22f) * d));
                playMb.setStrokeWidth(0);
                playMb.setIconTint(android.content.res.ColorStateList.valueOf(playFg));
            }
            AnimeThemeManager.applyBackgroundPreservingPadding(
                    btnPlayPrimary, ensureTvFocusRing(this, AnimeThemeManager.createFrostedGlassButtonDrawable(this, true, true), true, 22f));
            btnPlayPrimary.setTextColor(playFg);
        }
        if (btnBookmark != null) {
            if (anime != null) {
                applyBookmarkUiState(isBookmarkedCached);
            } else {
                btnBookmark.setBackgroundTintList(null);
                btnBookmark.setStateListAnimator(null);
                if (btnBookmark instanceof com.google.android.material.button.MaterialButton) {
                    com.google.android.material.button.MaterialButton bmMb =
                            (com.google.android.material.button.MaterialButton) btnBookmark;
                    bmMb.setCornerRadius(Math.round(AnimeThemeManager.getThemeCornerRadiusDp(this, 22f) * d));
                    bmMb.setStrokeWidth(0);
                }
                AnimeThemeManager.applyBackgroundPreservingPadding(
                        btnBookmark, ensureTvFocusRing(this, AnimeThemeManager.createFrostedGlassButtonDrawable(this, false, false), false, 22f));
                btnBookmark.setTextColor(ContextCompat.getColor(this, R.color.text_frost_bright));
            }
        }

        com.google.android.material.card.MaterialCardView cardPoster = findViewById(R.id.card_detail_poster);
        if (cardPoster != null) {
            cardPoster.setCardBackgroundColor(surface);
            cardPoster.setStrokeColor(isLiquidGlassTheme ? 0x73FFFFFF
                    : (aero ? border : AnimeThemeManager.withAlpha(accent, sao ? 0x80 : 0x99)));
            cardPoster.setRadius(AnimeThemeManager.getThemeCornerRadiusDp(this, (isLiquidGlassTheme || aero) ? 16f : 12f) * d);
            cardPoster.setCardElevation(classic ? 6f * d : 0f);
            cardPoster.setStrokeWidth(Math.max(1, Math.round((isLiquidGlassTheme ? 1.15f : 1f) * d)));
        }
        com.google.android.material.card.MaterialCardView cardSynopsis = findViewById(R.id.card_detail_synopsis);
        if (cardSynopsis != null) {
            AnimeThemeManager.applyThemedCardFrame(cardSynopsis, this, false);
        }

        if (tvRomaji != null) tvRomaji.setTextColor(AnimeThemeManager.getSecondaryAccentColor(this));
        if (tvMeta != null) tvMeta.setTextColor(accent);
        if (tvSynopsisToggle != null) {
            tvSynopsisToggle.setTextColor(accent);
            if (id.shisen.app.ui.player.PlayerKeys.isTv()) {
                AnimeThemeManager.applyBackgroundPreservingPadding(
                        tvSynopsisToggle, AnimeThemeManager.createTvFocusDrawable(this, false));
            }
        }
        int[] headerIds = {
                R.id.tv_synopsis_header,
                R.id.tv_episode_header,
                R.id.tv_related_seasons_header,
                R.id.tv_related_movies_header
        };
        for (int id : headerIds) {
            TextView tvHeader = findViewById(id);
            if (tvHeader != null) tvHeader.setTextColor(accent);
        }
        int[] barIds = {
                R.id.view_synopsis_bar,
                R.id.view_related_seasons_bar,
                R.id.view_related_movies_bar,
                R.id.view_episode_bar
        };
        for (int id : barIds) {
            View bar = findViewById(id);
            if (bar != null) bar.setBackgroundColor(accent);
        }
        int dividerColor = AnimeThemeManager.withAlpha(border, 0x80);
        int[] dividerIds = {
                R.id.view_related_seasons_divider,
                R.id.view_related_movies_divider,
                R.id.view_episode_divider
        };
        for (int id : dividerIds) {
            View div = findViewById(id);
            if (div != null) div.setBackgroundColor(dividerColor);
        }
        int seamId = getResources().getIdentifier("view_detail_vertical_seam", "id", getPackageName());
        if (seamId != 0) {
            View seam = findViewById(seamId);
            if (seam != null) seam.setBackgroundColor(dividerColor);
        }
        if (anime != null) {
            renderDetailPills();
        }
        if (pbEpisodesLoading != null) {
            pbEpisodesLoading.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(accent));
        }
        if (btnEpisodeViewMode != null) {
            btnEpisodeViewMode.setBackgroundTintList(null);
            btnEpisodeViewMode.setCornerRadius(Math.round(AnimeThemeManager.getThemeCornerRadiusDp(this, 20f) * d));
            btnEpisodeViewMode.setStrokeWidth(0);
            btnEpisodeViewMode.setIconTint(android.content.res.ColorStateList.valueOf(accent));
            AnimeThemeManager.applyBackgroundPreservingPadding(
                    btnEpisodeViewMode, ensureTvFocusRing(this, AnimeThemeManager.createFrostedGlassButtonDrawable(this, false, true), false, 15f));
        }
        if (btnBatchDownload != null) {
            btnBatchDownload.setBackgroundTintList(null);
            btnBatchDownload.setCornerRadius(Math.round(AnimeThemeManager.getThemeCornerRadiusDp(this, 20f) * d));
            btnBatchDownload.setStrokeWidth(0);
            btnBatchDownload.setIconTint(android.content.res.ColorStateList.valueOf(accent));
            btnBatchDownload.setTextColor(ContextCompat.getColor(this, R.color.text_frost_bright));
            AnimeThemeManager.applyBackgroundPreservingPadding(
                    btnBatchDownload, ensureTvFocusRing(this, AnimeThemeManager.createFrostedGlassButtonDrawable(this, false, true), false, 15f));
        }
        episodeGridController.refreshTabTheme(layoutEpisodeRanges);
        if (episodeAdapter != null) episodeAdapter.notifyDataSetChanged();
        if (seasonsAdapter != null) seasonsAdapter.notifyDataSetChanged();
        if (moviesAdapter != null) moviesAdapter.notifyDataSetChanged();
    }

    private void setupWindowInsets() {
        if (layoutDetailRoot == null) return;
        if (id.shisen.app.ui.player.PlayerKeys.isTv()) {
            return;
        }
        ViewCompat.setOnApplyWindowInsetsListener(layoutDetailRoot, (v, windowInsets) -> {
            androidx.core.graphics.Insets statusBars = windowInsets.getInsets(WindowInsetsCompat.Type.statusBars());
            androidx.core.graphics.Insets displayCutout = windowInsets.getInsets(WindowInsetsCompat.Type.displayCutout());
            androidx.core.graphics.Insets navBars = windowInsets.getInsets(WindowInsetsCompat.Type.navigationBars());

            int topInset = Math.max(statusBars.top, displayCutout.top);
            int bottomInset = navBars.bottom;
            int leftInset = Math.max(navBars.left, displayCutout.left);
            int rightInset = Math.max(navBars.right, displayCutout.right);
            float density = getResources().getDisplayMetrics().density;

            boolean isLand = getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE;

            View backdropContainer = findViewById(R.id.fl_detail_backdrop_container);
            if (backdropContainer != null && !isLand) {
                ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) backdropContainer.getLayoutParams();
                if (lp != null) {
                    int minH = Math.round(260 * density);
                    int maxH = Math.round(330 * density);
                    int targetH = Math.round(getResources().getDisplayMetrics().heightPixels * 0.36f);
                    lp.height = Math.max(minH, Math.min(maxH, targetH));
                    lp.topMargin = 0;
                    backdropContainer.setLayoutParams(lp);
                }
            }

            if (isLand) {
                View scrollLeft = findViewById(R.id.scroll_detail_left);
                if (scrollLeft != null) {
                    scrollLeft.setPadding(
                            (int) (14 * density) + leftInset,
                            (int) (12 * density) + topInset,
                            (int) (14 * density),
                            (int) (20 * density) + bottomInset
                    );
                }
                View scrollRight = findViewById(R.id.scroll_detail_right);
                if (scrollRight != null) {
                    scrollRight.setPadding(
                            (int) (14 * density),
                            (int) (12 * density) + topInset,
                            (int) (16 * density) + rightInset,
                            (int) (24 * density) + bottomInset
                    );
                }
            } else {
                if (btnBack != null) {
                    ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) btnBack.getLayoutParams();
                    if (lp != null) {
                        lp.topMargin = (int) (16 * density) + topInset;
                        btnBack.setLayoutParams(lp);
                    }
                }

                View scrollContent = findViewById(R.id.layout_detail_scroll_content);
                if (scrollContent != null) {
                    scrollContent.setPadding(
                            scrollContent.getPaddingLeft(),
                            scrollContent.getPaddingTop(),
                            scrollContent.getPaddingRight(),
                            (int) (50 * density) + bottomInset
                    );
                }
            }

            return windowInsets;
        });
    }

    private void bindAnimeData() {
        headerBinder.bindAnimeData(
                anime, ivPoster, ivBackdrop, tvTitle, tvRomaji, tvMeta, tvSchedule, tvGenres,
                chipGroupMeta, chipGroupGenres, tvSynopsis, btnBookmark, isBookmarkedCached);
    }

    private void renderDetailPills() {
        headerBinder.renderDetailPills(anime, tvMeta, chipGroupMeta, chipGroupGenres);
    }

    private void applyBookmarkUiState(boolean bookmarked) {
        headerBinder.applyBookmarkUiState(btnBookmark, anime, bookmarked);
    }

    /** Menjamin tombol TV memiliki focus ring bertema di seluruh 9 tema. */
    public static android.graphics.drawable.Drawable ensureTvFocusRing(
            Context ctx, android.graphics.drawable.Drawable base, boolean isPrimary, float cornerRadiusDp) {
        if (ctx == null || base == null || !id.shisen.app.ui.player.PlayerKeys.isTv()) return base;
        float d = ctx.getResources().getDisplayMetrics().density;
        int accent = AnimeThemeManager.getPrimaryAccentColor(ctx);
        float radiusPx = AnimeThemeManager.getThemeCornerRadiusDp(ctx, cornerRadiusDp) * d;
        android.graphics.drawable.GradientDrawable ring = new android.graphics.drawable.GradientDrawable();
        ring.setColor(Color.TRANSPARENT);
        ring.setCornerRadius(radiusPx);
        ring.setStroke(Math.max(3, Math.round(2.5f * d)), isPrimary ? Color.WHITE : accent);
        android.graphics.drawable.LayerDrawable focused =
                new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{base, ring});
        android.graphics.drawable.StateListDrawable sld = new android.graphics.drawable.StateListDrawable();
        sld.addState(new int[]{android.R.attr.state_focused}, focused);
        sld.addState(new int[]{}, base);
        return sld;
    }

    public static int calculateEpisodeSpan(int widthPixels, float density) {
        return calculateEpisodeSpan(widthPixels, density, false, false);
    }

    public static int calculateEpisodeSpan(int widthPixels, float density, boolean isTv, boolean isLandscape) {
        float safeDensity = Math.max(1.0f, density);
        int widthDp = (int) (widthPixels / safeDensity);
        if (isTv) {
            return widthDp >= 1100 ? 5 : 4;
        }
        if (isLandscape) {
            int rightPanelDp = Math.max(300, widthDp - 340);
            if (rightPanelDp >= 600) return 5;
            if (rightPanelDp >= 420) return 4;
            return 3;
        }
        if (widthDp >= 900) return 6;
        if (widthDp >= 600) return 4;
        return 3;
    }

    private int calculateEpisodeSpan() {
        boolean isTv = id.shisen.app.ui.player.PlayerKeys.isTv();
        boolean isLand = getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        return calculateEpisodeSpan(dm.widthPixels, dm.density, isTv, isLand);
    }

    /* package */ void setEpisodeAdapter(EpisodeAdapter adapter) {
        this.episodeAdapter = adapter;
    }

    /* package */ EpisodeAdapter getEpisodeAdapter() {
        return episodeAdapter;
    }

    private void setupEpisodeRecycler() {
        episodeGridController.setupEpisodeRecycler(rvEpisodes, calculateEpisodeSpan());
    }

    private void refreshDownloadStates() {
        episodeGridController.refreshDownloadStates(episodeAdapter, anime);
    }

    @Override
    public void onConfigurationChanged(@NonNull android.content.res.Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (!id.shisen.app.ui.player.PlayerKeys.isTv()) {
            rebindOrientationLayout();
        } else {
            if (rvEpisodes != null && rvEpisodes.getLayoutManager() instanceof GridLayoutManager) {
                boolean listMode = id.shisen.app.util.AppSettings.isEpisodeListMode(this);
                ((GridLayoutManager) rvEpisodes.getLayoutManager()).setSpanCount(listMode ? 1 : calculateEpisodeSpan());
                if (episodeAdapter != null) episodeAdapter.notifyDataSetChanged();
            }
            if (layoutDetailRoot != null) {
                layoutDetailRoot.requestApplyInsets();
            }
        }
    }

    private void rebindOrientationLayout() {
        boolean wasEpisodesLoading = pbEpisodesLoading != null && pbEpisodesLoading.getVisibility() == View.VISIBLE;
        int savedRangeIndex = episodeGridController.getSelectedRangeIndex();
        setContentView(R.layout.activity_detail);
        SystemUiHelper.applySystemBarsTheme(this);
        initViews();
        lastAppliedThemeVersion = -1;
        applyDetailTheme();
        setupWindowInsets();
        bindAnimeData();
        if (isSynopsisExpanded && tvSynopsis != null && tvSynopsisToggle != null) {
            tvSynopsis.setMaxLines(Integer.MAX_VALUE);
            tvSynopsisToggle.setText(getString(R.string.detail_hide));
        }
        setupEpisodeRecycler();
        if (!allEpisodeList.isEmpty()) {
            setupEpisodeData(new ArrayList<>(allEpisodeList));
            if (allEpisodeList.size() > 50 && layoutEpisodeRanges != null
                    && savedRangeIndex >= 0 && savedRangeIndex < layoutEpisodeRanges.getChildCount()) {
                episodeGridController.selectEpisodeRange(
                        savedRangeIndex, layoutEpisodeRanges, rvEpisodes, episodeAdapter, allEpisodeList, episodeList);
            }
            if (pbEpisodesLoading != null) {
                pbEpisodesLoading.setVisibility(wasEpisodesLoading ? View.VISIBLE : View.GONE);
            }
        } else {
            if (pbEpisodesLoading != null) {
                pbEpisodesLoading.setVisibility(wasEpisodesLoading ? View.VISIBLE : View.GONE);
            }
            refreshDetailDbStatesAsync();
        }
        if (cachedRelationsResult != null) {
            applyRelationsResult(cachedRelationsResult);
        } else {
            loadRelations();
        }
        if (layoutDetailRoot != null) {
            layoutDetailRoot.requestApplyInsets();
        }
    }

    private void refreshDetailDbStatesAsync() {
        if (anime == null || anime.slug == null) return;
        final String slug = anime.slug;
        final int seq = ++dbRefreshSeq;
        DETAIL_DB_IO.execute(() -> {
            MenatapDatabase db = MenatapDatabase.getInstance(this);
            boolean bookmarked = db.isBookmarked(slug);
            int watchedEp = db.getLastWatchedEpisode(slug);
            MenatapDatabase.PlaybackProgress prog = watchedEp > 0 ? db.getEpisodeProgress(slug, watchedEp) : null;
            java.util.Set<Integer> watchedSet = db.getWatchedEpisodeNumbers(slug);
            java.util.List<MenatapDatabase.DownloadRecord> downloads = db.getDownloadsByAnime(slug);
            java.util.Map<Integer, MenatapDatabase.DownloadRecord> dlMap = new java.util.HashMap<>();
            for (MenatapDatabase.DownloadRecord rec : downloads) {
                dlMap.put(rec.epNumber, rec);
            }
            mainHandler.post(() -> {
                if (seq != dbRefreshSeq || isFinishing() || isDestroyed()) return;
                isBookmarkedCached = bookmarked;
                applyBookmarkUiState(bookmarked);
                lastWatchedEp = watchedEp;
                if (!allEpisodeList.isEmpty()) {
                    episodeGridController.setupRangesAndBind(
                            scrollEpisodeRanges, layoutEpisodeRanges, rvEpisodes, episodeAdapter,
                            allEpisodeList, episodeList, lastWatchedEp, btnBatchDownload, btnPlayPrimary, btnBookmark);
                    updateEpisodeRecyclerNextFocusUp();
                }
                applyWatchedAndPrimaryButtonState(watchedSet, prog);
                if (episodeAdapter != null) {
                    episodeAdapter.setDownloadMap(dlMap);
                }
            });
        });
    }

    private void applyWatchedAndPrimaryButtonState(
            java.util.Set<Integer> watchedSet, MenatapDatabase.PlaybackProgress prog) {
        if (watchedSet != null) {
            for (Episode ep : allEpisodeList) {
                ep.isWatched = watchedSet.contains(ep.number);
            }
            for (Episode ep : episodeList) {
                ep.isWatched = watchedSet.contains(ep.number);
            }
        }

        if (allEpisodeList.isEmpty()) {
            boolean isNotYet = "NOT_YET_RELEASED".equalsIgnoreCase(anime.status) ||
                    (("RELEASING".equalsIgnoreCase(anime.status) || "AIRING".equalsIgnoreCase(anime.status))
                            && anime.nextAiringEpisode == 1 && anime.airedEpisodesCount == 0);
            if (isNotYet) {
                btnPlayPrimary.setText(getString(R.string.detail_not_aired));
            } else {
                btnPlayPrimary.setText(getString(R.string.detail_not_available));
            }
            btnPlayPrimary.setEnabled(false);
            btnPlayPrimary.setFocusable(false);
            btnPlayPrimary.setAlpha(0.5f);
            if (id.shisen.app.ui.player.PlayerKeys.isTv()) {
                if (btnBack != null && btnBookmark != null) btnBack.setNextFocusDownId(btnBookmark.getId());
                if (tvSynopsisToggle != null && btnBookmark != null) tvSynopsisToggle.setNextFocusUpId(btnBookmark.getId());
                if (btnBookmark != null) btnBookmark.setNextFocusLeftId(View.NO_ID);
                syncSynopsisToggleFocusDown();
            }
            if (btnPlayPrimary.hasFocus()) {
                if (btnBookmark != null && btnBookmark.isFocusable()) {
                    btnBookmark.requestFocus();
                } else if (btnBack != null) {
                    btnBack.requestFocus();
                }
            }
        } else {
            btnPlayPrimary.setEnabled(true);
            btnPlayPrimary.setFocusable(true);
            btnPlayPrimary.setAlpha(1.0f);
            if (id.shisen.app.ui.player.PlayerKeys.isTv()) {
                if (btnBack != null) btnBack.setNextFocusDownId(btnPlayPrimary.getId());
                if (tvSynopsisToggle != null) tvSynopsisToggle.setNextFocusUpId(btnPlayPrimary.getId());
                if (btnBookmark != null) btnBookmark.setNextFocusLeftId(btnPlayPrimary.getId());
                syncSynopsisToggleFocusDown();
            }
            if (lastWatchedEp > 0 && prog != null) {
                if (!prog.shouldResume() && prog.durationMs > 0 && prog.progressMs >= prog.durationMs - 30_000) {
                    btnPlayPrimary.setText(getString(R.string.detail_resume_format, lastWatchedEp + 1));
                } else {
                    btnPlayPrimary.setText(getString(R.string.detail_resume_format, lastWatchedEp));
                }
            } else {
                btnPlayPrimary.setText(getString(R.string.detail_play_ep1));
            }
        }
    }

    /* package */ void setupEpisodeData(List<Episode> fullList) {
        allEpisodeList.clear();
        if (fullList != null) {
            allEpisodeList.addAll(fullList);
        }
        if (btnEpisodeViewMode != null) {
            btnEpisodeViewMode.setVisibility(!allEpisodeList.isEmpty() ? View.VISIBLE : View.GONE);
            episodeGridController.updateViewModeButtonIcon(
                    btnEpisodeViewMode, id.shisen.app.util.AppSettings.isEpisodeListMode(this));
        }
        if (btnBatchDownload != null) {
            btnBatchDownload.setVisibility(!allEpisodeList.isEmpty() ? View.VISIBLE : View.GONE);
        }
        id.shisen.app.data.download.EpisodeDownloadManager.getInstance(this).addListener(downloadListener);
        restoreFallbackFocus();

        episodeGridController.setupRangesAndBind(
                scrollEpisodeRanges, layoutEpisodeRanges, rvEpisodes, episodeAdapter,
                allEpisodeList, episodeList, lastWatchedEp, btnBatchDownload, btnPlayPrimary, btnBookmark);
        episodeGridController.maybeLoadEpisodeMetadata(episodeAdapter);
        updateEpisodeRecyclerNextFocusUp();
        refreshDetailDbStatesAsync();
    }

    private boolean focusEpisodeRangeOrFirstRow() {
        if (scrollEpisodeRanges != null && scrollEpisodeRanges.getVisibility() == View.VISIBLE
                && layoutEpisodeRanges != null && layoutEpisodeRanges.getChildCount() > 0) {
            View activeTab = layoutEpisodeRanges.getChildAt(episodeGridController.getSelectedRangeIndex());
            if (activeTab == null) activeTab = layoutEpisodeRanges.getChildAt(0);
            if (activeTab != null && activeTab.requestFocus()) return true;
        }
        if (rvEpisodes != null && rvEpisodes.getChildCount() > 0) {
            View first = rvEpisodes.getChildAt(0);
            if (first != null && first.requestFocus()) return true;
        }
        return false;
    }

    private void updateEpisodeRecyclerNextFocusUp() {
        if (rvEpisodes == null) return;
        int nextUpId = View.NO_ID;
        if (scrollEpisodeRanges != null && scrollEpisodeRanges.getVisibility() == View.VISIBLE) {
            nextUpId = R.id.scroll_episode_ranges;
        } else if (btnBatchDownload != null && btnBatchDownload.getVisibility() == View.VISIBLE) {
            nextUpId = R.id.btn_batch_download;
        }
        rvEpisodes.setNextFocusUpId(nextUpId);
    }

    private String getActiveRangeLabel() {
        return episodeGridController.getActiveRangeLabel(allEpisodeList, episodeList);
    }

    public static List<Episode> mergeCompletedLocalDownloads(List<Episode> baseEpisodes, String slug,
                                                             List<MenatapDatabase.DownloadRecord> localDownloads) {
        return DetailEpisodeLoader.mergeCompletedLocalDownloads(baseEpisodes, slug, localDownloads);
    }

    /* package */ Anime getAnime() {
        return anime;
    }

    /* package */ ProgressBar getEpisodesLoadingBar() {
        return pbEpisodesLoading;
    }

    /* package */ List<Episode> getAllEpisodeList() {
        return allEpisodeList;
    }

    /* package */ List<MenatapDatabase.DownloadRecord> getLocalDownloadsForCurrentAnime() {
        if (anime == null || anime.slug == null || anime.slug.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        return MenatapDatabase.getInstance(this).getDownloadsByAnime(anime.slug);
    }

    private void loadAccurateEpisodes() {
        episodeLoader.loadAccurateEpisodes();
    }

    private void syncSynopsisToggleFocusDown() {
        if (!id.shisen.app.ui.player.PlayerKeys.isTv()) return;
        int downId = (tvSynopsisToggle != null && tvSynopsisToggle.getVisibility() == View.VISIBLE)
                ? tvSynopsisToggle.getId() : View.NO_ID;
        if (btnPlayPrimary != null) btnPlayPrimary.setNextFocusDownId(downId);
        if (btnBookmark != null) btnBookmark.setNextFocusDownId(downId);
    }

    /* package */ void triggerAutoPlayIfPending() {
        if (!pendingAutoPlay || isFinishing() || isDestroyed()) return;
        pendingAutoPlay = false;
        if (!episodeList.isEmpty()) {
            startPlaybackAtLastOrFirst();
        }
    }

    /* package */ boolean isTokuplay() {
        return anime != null && anime.slug != null && anime.slug.startsWith("tokuplay:");
    }

    private void applyRelationsResult(AniListClient.RelationsResult result) {
        if (result == null) return;
        cachedRelationsResult = result;
        if (result.seasons != null && !result.seasons.isEmpty()) {
            if (seasonsAdapter != null) seasonsAdapter.setData(result.seasons);
            if (tvRelatedSeasonsCount != null) {
                tvRelatedSeasonsCount.setText(getString(R.string.detail_series_count_format, result.seasons.size()));
            }
            if (layoutRelatedSeasons != null) {
                layoutRelatedSeasons.setVisibility(View.VISIBLE);
            }
        } else if (layoutRelatedSeasons != null) {
            layoutRelatedSeasons.setVisibility(View.GONE);
        }

        if (result.movies != null && !result.movies.isEmpty()) {
            if (moviesAdapter != null) moviesAdapter.setData(result.movies);
            if (tvRelatedMoviesCount != null) {
                tvRelatedMoviesCount.setText(getString(R.string.detail_movies_count_format, result.movies.size()));
            }
            if (layoutRelatedMovies != null) {
                layoutRelatedMovies.setVisibility(View.VISIBLE);
            }
        } else if (layoutRelatedMovies != null) {
            layoutRelatedMovies.setVisibility(View.GONE);
        }
    }

    private void loadRelations() {
        AniListClient.RelationsResult cachedRel = FeedCache.getInstance(this).getCachedRelations(anime.id);
        if (cachedRel != null) {
            applyRelationsResult(cachedRel);
            if (FeedCache.getInstance(this).isRelationsFresh(anime.id)) {
                return;
            }
        }

        String queryTitle = (anime.title != null && !anime.title.isEmpty() && !"null".equalsIgnoreCase(anime.title))
                ? anime.title : anime.romajiTitle;

        AniListClient.getRelations(anime.id, queryTitle, new AniListClient.Callback<AniListClient.RelationsResult>() {
            @Override
            public void onSuccess(AniListClient.RelationsResult result) {
                if (result != null) {
                    FeedCache.getInstance(DetailActivity.this).saveRelations(anime.id, result);
                }
                mainHandler.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (result != null) {
                        applyRelationsResult(result);
                    } else if (cachedRel == null) {
                        if (layoutRelatedSeasons != null) layoutRelatedSeasons.setVisibility(View.GONE);
                        if (layoutRelatedMovies != null) layoutRelatedMovies.setVisibility(View.GONE);
                    }
                });
            }

            @Override
            public void onError(Throwable t) {
                mainHandler.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (cachedRel == null) {
                        if (layoutRelatedSeasons != null) layoutRelatedSeasons.setVisibility(View.GONE);
                        if (layoutRelatedMovies != null) layoutRelatedMovies.setVisibility(View.GONE);
                    }
                });
            }
        });
    }

    private void startPlaybackAtLastOrFirst() {
        if (allEpisodeList.isEmpty()) {
            Toast.makeText(this, R.string.detail_loading_episodes, Toast.LENGTH_SHORT).show();
            return;
        }

        if (lastWatchedEp > 0 && anime != null && anime.slug != null) {
            final String slug = anime.slug;
            final int watchedEp = lastWatchedEp;
            DETAIL_DB_IO.execute(() -> {
                MenatapDatabase.PlaybackProgress prog = MenatapDatabase.getInstance(this).getEpisodeProgress(slug, watchedEp);
                mainHandler.post(() -> {
                    if (isFinishing() || isDestroyed() || allEpisodeList.isEmpty()) return;
                    Episode targetEp = allEpisodeList.get(0);
                    int targetEpNum = watchedEp;
                    if (!prog.shouldResume() && prog.durationMs > 0 && prog.progressMs >= prog.durationMs - 30_000) {
                        targetEpNum = watchedEp + 1;
                    }
                    for (Episode ep : allEpisodeList) {
                        if (ep.number == targetEpNum) {
                            targetEp = ep;
                            break;
                        }
                    }
                    launchPlayerForEpisode(targetEp);
                });
            });
            return;
        }
        launchPlayerForEpisode(allEpisodeList.get(0));
    }

    /* package */ void launchPlayerForEpisode(Episode targetEp) {
        if (targetEp == null || allEpisodeList.isEmpty()) return;

        int targetIndex = 0;
        for (int i = 0; i < allEpisodeList.size(); i++) {
            if (allEpisodeList.get(i).number == targetEp.number) {
                targetIndex = i;
                break;
            }
        }

        PlaybackDataHolder.set(anime, allEpisodeList, targetIndex);

        Intent intent = new Intent(this, PlayerActivity.class);
        if (anime != null) {
            intent.putExtra("slug", anime.slug);
        }
        intent.putExtra("selectedIndex", targetIndex);
        intent.putExtra("startedInLandscape",
                !id.shisen.app.ui.player.PlayerKeys.isTv()
                        && getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE);
        startActivity(intent);
        id.shisen.app.util.MotionHelper.applyPlayerEnter(this);
    }

    @Override
    protected void onDestroy() {
        mainHandler.removeCallbacksAndMessages(null);
        super.onDestroy();
        id.shisen.app.data.download.EpisodeDownloadManager.getInstance(this).removeListener(downloadListener);
        if (isFinishing()) {
            DetailDataHolder.clear();
        }
    }
}
