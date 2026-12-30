package id.shisen.app.ui.player;

import java.io.Serializable;
import java.util.ArrayList;

import androidx.appcompat.app.AlertDialog;
import android.app.PendingIntent;
import android.app.PictureInPictureParams;
import android.app.RemoteAction;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.app.Dialog;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import androidx.core.graphics.ColorUtils;
import id.shisen.app.util.AnimeThemeManager;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Icon;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Rational;
import android.util.TypedValue;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.view.Window;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.ForwardingPlayer;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.PlaybackParameters;
import androidx.media3.common.Player;
import androidx.media3.datasource.okhttp.OkHttpDataSource;
import androidx.media3.exoplayer.DefaultLoadControl;
import androidx.media3.exoplayer.DefaultRenderersFactory;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.audio.AudioSink;
import androidx.media3.exoplayer.audio.ForwardingAudioSink;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.exoplayer.upstream.DefaultAllocator;
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter;
import androidx.media3.session.MediaSession;
import androidx.media3.ui.AspectRatioFrameLayout;
import androidx.media3.ui.DefaultTimeBar;
import androidx.media3.ui.PlayerView;
import androidx.media3.ui.TimeBar;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import id.shisen.app.R;
import id.shisen.app.data.db.MenatapDatabase;
import id.shisen.app.data.subtitle.KitsunekkoClient;
import id.shisen.app.data.model.Anime;
import id.shisen.app.data.model.Episode;
import id.shisen.app.data.model.StreamSource;
import id.shisen.app.data.model.SubtitleTrack;
import id.shisen.app.data.service.AniSkipClient;
import id.shisen.app.data.service.HttpClientProvider;
import id.shisen.app.data.service.NetworkConfig;
import id.shisen.app.data.service.StreamResolver;
import id.shisen.app.data.subtitle.AiSubtitleService;
import id.shisen.app.data.subtitle.AnimeToshoClient;
import id.shisen.app.data.subtitle.AudioSpeechSyncEngine;
import id.shisen.app.data.subtitle.GtxTranslator;
import id.shisen.app.data.subtitle.OpenSubtitlesClient;
import id.shisen.app.data.subtitle.SubtitleCue;
import id.shisen.app.data.subtitle.SubtitleManager;
import id.shisen.app.data.subtitle.SubtitleMergeEngine;
import id.shisen.app.data.subtitle.SubtitleParser;
import id.shisen.app.ui.adapter.AnimeAdapter;
import id.shisen.app.ui.adapter.EpisodeAdapter;
import id.shisen.app.util.AppSettings;
import id.shisen.app.util.HapticHelper;
import id.shisen.app.util.ImageLoader;
import id.shisen.app.util.LocaleHelper;
import id.shisen.app.util.SystemUiHelper;
import okhttp3.OkHttpClient;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class PlayerActivity extends AppCompatActivity {

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(LocaleHelper.onAttach(newBase));
    }

    private static final int REQUEST_CODE_PICK_SUBTITLE = 4042;

    FrameLayout flPlayerWrapper;
    PlayerView playerView;
    Button btnSkipOpEd;
    ImageButton btnScreenLock;
    View layoutSafetyUnlock;
    LinearLayout layoutBuffering;
    ProgressBar pbBuffering;
    TextView tvBufferingText;
    TextView tvSubtitles;

    // HUD & Gestures
    LinearLayout hudHoldSpeed;
    TextView tvHoldSpeedIcon;
    TextView tvHoldSpeedText;
    LinearLayout hudOsd;
    TextView tvOsdIcon;
    ProgressBar pbOsdBar;
    TextView tvOsdVal;
    TextView tvRippleLeft;
    TextView tvRippleRight;

    final PlayerPipHelper pipHelper = new PlayerPipHelper(this);
    final PlayerGestureController gestureController = new PlayerGestureController(this);
    final PlayerLayoutController layoutController = new PlayerLayoutController(this);
    final PlayerDialogsHelper dialogsHelper = new PlayerDialogsHelper(this);
    final PlayerEngineController engineController = new PlayerEngineController(this);
    final PlayerAniSkipController aniSkipController = new PlayerAniSkipController(this);
    final PlayerEpisodePanelController episodePanelController = new PlayerEpisodePanelController(this);
    final PlayerSubtitleSyncController subtitleSyncController = new PlayerSubtitleSyncController(this);
    final PlayerControlsHelper controlsHelper = new PlayerControlsHelper(this);
    final PlayerStreamSourceController streamSourceController = new PlayerStreamSourceController(this);
    final PlayerHistorySyncHelper historySyncHelper = new PlayerHistorySyncHelper(this);

    // Landscape Top Bar
    LinearLayout layoutTopBar;
    ImageButton btnPlayerBack;
    TextView tvPlayerTitle;
    TextView tvSubStatus;
    TextView tvTopQuality;
    TextView tvPlayerClock;
    Button btnAspect;
    Button btnQuality;
    Button btnSpeed;
    private Button btnSubSelector;

    // Portrait Mode Bottom Panel
    LinearLayout layoutPortraitBottom;
    View viewPlayerSeamDivider;
    View layoutPortraitHeaderCard;
    com.google.android.material.card.MaterialCardView cardPortraitPoster;
    com.google.android.material.card.MaterialCardView cardPortraitSynopsis;
    private ImageView ivPortraitPoster;
    ImageButton btnPortraitBack;
    TextView tvPortraitAnimeTitle;
    TextView tvPortraitCurrentEp;
    private TextView tvPortraitMeta;
    private TextView tvPortraitSynopsis;
    TextView tvPortraitSynopsisToggle;
    Button btnPortraitSub;
    Button btnPortraitQuality;
    Button btnPortraitSpeed;
    Button btnPortraitServer;
    Button btnPortraitPip;
    Button btnPortraitFullscreen;
    TextView tvPortraitEpCount;
    Button btnPortraitSort;
    RecyclerView rvPortraitEpisodes;
    private LinearLayout layoutPortraitSeek;
    private DefaultTimeBar portraitTimeBar;
    private TextView tvPortraitSeekPos;
    private TextView tvPortraitSeekDur;
    private boolean isPortraitSeekScrubbing = false;
    private long portraitScrubPosition = 0;
    private View exoTimeBarView;
    private boolean isPortraitSynopsisExpanded = false;
    private int portraitSynopsisSeq = 0;

    // ExoPlayer Built-in Controller Buttons (Tatap OG Parity)
    View btnExoPlayPause;
    View btnExoRew;
    View btnExoFfwd;
    View btnExoNext;
    View btnExoPrev;
    View btnExoSub;
    View btnExoPip;
    View btnExoSettings;
    View btnExoFullscreen;

    ExoPlayer player;
    Anime anime;
    final List<Episode> episodeList = new ArrayList<>();
    int currentIndex = 0;

    final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Handler sleepTimerHandler = new Handler(Looper.getMainLooper());
    long sleepTimerEndElapsedMs = 0L;
    boolean sleepTimerEndOfEpisode = false;
    int sleepTimerPresetMinutes = 0; // 0=off, >0=menit, -1=akhir episode
    TextView tvSleepTimerRowValue;
    private final Runnable sleepTimerTickRunnable = new Runnable() {
        @Override
        public void run() {
            if (isFinishing() || isDestroyed() || sleepTimerEndElapsedMs <= 0L) return;
            long remainingMs = sleepTimerEndElapsedMs - android.os.SystemClock.elapsedRealtime();
            if (remainingMs <= 0L) {
                sleepTimerEndElapsedMs = 0L;
                sleepTimerPresetMinutes = 0;
                expireSleepTimer();
                return;
            }
            if (activeQsDialog != null && activeQsDialog.isShowing() && tvSleepTimerRowValue != null) {
                tvSleepTimerRowValue.setText(dialogsHelper.formatSleepRemaining(remainingMs));
            }
            sleepTimerHandler.postDelayed(this, 1000L);
        }
    };

    float currentSpeed = 1.0f;
    boolean isControllerVisible = false;
    int currentResizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT;
    String preferredServer = "miruro";
    boolean isActivityRunning = false;
    private boolean startedInLandscape = false;
    int lastAppliedOrientation = Configuration.ORIENTATION_UNDEFINED;

    StreamSource currentStreamSource = null;
    AudioManager audioManager;

    // Multi-source Subtitle Manager
    SubtitleManager subtitleManager;
    AudioSpeechSyncEngine audioSyncEngine;
    volatile boolean manualSyncOverride = false;
    TextView tvActiveSyncOffset;
    TextView tvActiveSyncStatus;
    private Dialog currentShowingDialog;
    Dialog activeQsDialog;

    void updateKeepScreenOn(boolean keepOn) {
        if (keepOn) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
        if (playerView != null) {
            playerView.setKeepScreenOn(keepOn);
        }
    }

    void expireSleepTimer() {
        if (isFinishing() || isDestroyed()) return;
        updateKeepScreenOn(false);
        controlsHelper.stopProgressTracker();
        if (player != null) {
            if (player.isPlaying()) {
                player.pause();
            }
            // Jangan timpa clearEpisodeProgress yang sudah dijadwalkan saat STATE_ENDED
            if (player.getPlaybackState() != Player.STATE_ENDED) {
                saveCurrentPlayback(true);
            }
            try {
                player.stop();
            } catch (Throwable ignored) {}
        }
        engineController.releasePlayerAndSession(true);
        Toast.makeText(PlayerActivity.this, R.string.player_toast_sleep_expired, Toast.LENGTH_SHORT).show();
        finishAndRemoveTask();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            id.shisen.app.util.MotionHelper.applyPlayerEnter(this);
        }
        isActivityRunning = true;
        SystemUiHelper.applySystemBarsTheme(this);
        setContentView(R.layout.activity_player);

        initNotificationPermissionLauncher();

        audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        subtitleManager = new SubtitleManager(this);

        if (PlaybackDataHolder.hasData()) {
            anime = PlaybackDataHolder.getAnime();
            episodeList.clear();
            episodeList.addAll(PlaybackDataHolder.getEpisodes());
            currentIndex = PlaybackDataHolder.getIndex();
        }

        if (getIntent() != null) {
            if (anime == null && getIntent().hasExtra("anime")) {
                anime = (Anime) getIntent().getSerializableExtra("anime");
            }
            if (getIntent().hasExtra("selectedIndex")) {
                currentIndex = getIntent().getIntExtra("selectedIndex", currentIndex);
            }
        }

        if (savedInstanceState != null) {
            currentIndex = savedInstanceState.getInt("saved_index", currentIndex);
            String savedSlug = savedInstanceState.getString("saved_slug", null);
            if (anime == null && savedSlug != null && !savedSlug.isEmpty()) {
                Anime restored = new Anime();
                restored.slug = savedSlug;
                restored.anilistId = savedInstanceState.getInt("saved_anilist_id", 0);
                restored.title = savedInstanceState.getString("saved_title", "");
                restored.romajiTitle = savedInstanceState.getString("saved_romaji_title", "");
                restored.poster = savedInstanceState.getString("saved_poster", "");
                restored.format = savedInstanceState.getString("saved_format", "TV");
                anime = restored;
            }
            if ((anime == null || episodeList.isEmpty()) && savedSlug != null) {
                List<Episode> cachedEps = id.shisen.app.data.cache.FeedCache.getInstance(this).getCachedEpisodes(savedSlug);
                if (cachedEps != null && !cachedEps.isEmpty()) {
                    episodeList.clear();
                    episodeList.addAll(cachedEps);
                }
            }
        }

        if (anime == null || episodeList.isEmpty()) {
            Toast.makeText(this, R.string.player_toast_no_episodes, Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        long initialResumePos = -1;
        int initialOrientation = getResources().getConfiguration().orientation;
        lastAppliedOrientation = initialOrientation;
        startedInLandscape = getIntent().getBooleanExtra("startedInLandscape", false)
                || initialOrientation == Configuration.ORIENTATION_LANDSCAPE;
        if (savedInstanceState != null) {
            initialResumePos = savedInstanceState.getLong("saved_position", -1);
            startedInLandscape = savedInstanceState.getBoolean("saved_started_in_landscape", startedInLandscape);
        } else if (PlaybackDataHolder.getPositionMs() > 0) {
            initialResumePos = PlaybackDataHolder.getPositionMs();
        }

        PlaybackDataHolder.set(anime, episodeList, currentIndex);

        initViews();
        pipHelper.registerPipReceiver();
        subtitleSyncController.setupSubtitleManager();
        engineController.setupPlayer();
        episodePanelController.setupPortraitRecycler();
        gestureController.setupGestureControls();
        setupBackHandler();
        layoutController.applySubtitleStyle();
        updateOrientationLayout(initialOrientation);
        if (id.shisen.app.data.service.InternetArchiveClient.shouldPreferRawArchiveOverAggregator(anime)) {
            preferredServer = "archive";
        }
        playEpisodeWithServer(currentIndex, preferredServer, initialResumePos);
    }

    private void initViews() {
        View layoutPlayerRoot = findViewById(R.id.layout_player_root);
        if (layoutPlayerRoot != null) {
            layoutPlayerRoot.setBackgroundResource(id.shisen.app.util.AnimeThemeManager.getCanvasBackgroundResId(this));
        }
        flPlayerWrapper = findViewById(R.id.fl_player_wrapper);
        playerView = findViewById(R.id.player_view);
        btnSkipOpEd = findViewById(R.id.btn_skip_op_ed);
        btnScreenLock = findViewById(R.id.btn_screen_lock);
        layoutSafetyUnlock = findViewById(R.id.layout_safety_unlock);
        layoutBuffering = findViewById(R.id.layout_buffering);
        pbBuffering = findViewById(R.id.pb_video_buffering);
        tvBufferingText = findViewById(R.id.tv_buffering_text);
        tvSubtitles = findViewById(R.id.tv_subtitles);
        if (tvSubtitles != null) {
            tvSubtitles.setClickable(false);
            tvSubtitles.setFocusable(false);
        }

        hudHoldSpeed = findViewById(R.id.hud_hold_speed);
        tvHoldSpeedIcon = findViewById(R.id.tv_hold_speed_icon);
        tvHoldSpeedText = findViewById(R.id.tv_hold_speed_text);
        hudOsd = findViewById(R.id.hud_osd);
        tvOsdIcon = findViewById(R.id.tv_osd_icon);
        pbOsdBar = findViewById(R.id.pb_osd_bar);
        tvOsdVal = findViewById(R.id.tv_osd_val);
        tvRippleLeft = findViewById(R.id.tv_ripple_left);
        tvRippleRight = findViewById(R.id.tv_ripple_right);

        layoutTopBar = findViewById(R.id.layout_top_bar);
        if (layoutTopBar != null) {
            layoutTopBar.setElevation(25f);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                layoutTopBar.setZ(25f);
            }
        }
        btnPlayerBack = findViewById(R.id.btn_player_back);
        tvPlayerTitle = findViewById(R.id.tv_player_title);
        tvSubStatus = findViewById(R.id.tv_sub_status);
        tvTopQuality = findViewById(R.id.tv_top_quality);
        tvPlayerClock = findViewById(R.id.tv_player_clock);
        controlsHelper.updateTopClock();
        btnAspect = findViewById(R.id.btn_aspect);
        btnQuality = findViewById(R.id.btn_quality);
        btnSpeed = findViewById(R.id.btn_speed);
        btnSubSelector = findViewById(R.id.btn_sub_selector);

        layoutPortraitBottom = findViewById(R.id.layout_portrait_bottom);
        viewPlayerSeamDivider = findViewById(R.id.view_player_seam_divider);
        layoutPortraitHeaderCard = findViewById(R.id.layout_portrait_header_card);
        cardPortraitPoster = findViewById(R.id.card_portrait_poster);
        cardPortraitSynopsis = findViewById(R.id.card_portrait_synopsis);
        ivPortraitPoster = findViewById(R.id.iv_portrait_poster);
        btnPortraitBack = findViewById(R.id.btn_portrait_back);
        tvPortraitAnimeTitle = findViewById(R.id.tv_portrait_anime_title);
        tvPortraitCurrentEp = findViewById(R.id.tv_portrait_current_ep);
        tvPortraitMeta = findViewById(R.id.tv_portrait_meta);
        tvPortraitSynopsis = findViewById(R.id.tv_portrait_synopsis);
        tvPortraitSynopsisToggle = findViewById(R.id.tv_portrait_synopsis_toggle);
        btnPortraitSub = findViewById(R.id.btn_portrait_sub);
        btnPortraitQuality = findViewById(R.id.btn_portrait_quality);
        btnPortraitSpeed = findViewById(R.id.btn_portrait_speed);
        btnPortraitServer = findViewById(R.id.btn_portrait_server);
        btnPortraitPip = findViewById(R.id.btn_portrait_pip);
        if (btnPortraitPip != null) {
            boolean showPip = pipHelper.isPipSupported();
            btnPortraitPip.setVisibility(showPip ? View.VISIBLE : View.GONE);
            btnPortraitPip.setOnClickListener(v -> {
                HapticHelper.performClick(v);
                pipHelper.enterPipMode();
            });
        }
        btnPortraitFullscreen = findViewById(R.id.btn_portrait_fullscreen);
        tvPortraitEpCount = findViewById(R.id.tv_portrait_ep_count);
        btnPortraitSort = findViewById(R.id.btn_portrait_sort);
        rvPortraitEpisodes = findViewById(R.id.rv_portrait_episodes);
        layoutPortraitSeek = findViewById(R.id.layout_portrait_seek);
        portraitTimeBar = findViewById(R.id.portrait_time_bar);
        tvPortraitSeekPos = findViewById(R.id.tv_portrait_seek_pos);
        tvPortraitSeekDur = findViewById(R.id.tv_portrait_seek_dur);
        setupPortraitSeekBar();

        setupClickListeners();
        layoutController.setupWindowInsets();
        bindPortraitAnimeInfo();
        layoutController.applyPlayerTheme();
    }

    private void bindPortraitAnimeInfo() {
        streamSourceController.updatePortraitServerButton();
        if (anime == null) return;
        id.shisen.app.data.cache.FeedCache.getInstance(this).hydrateAnime(anime);
        if (ivPortraitPoster != null) {
            String cover = (anime.poster != null && !anime.poster.isEmpty() && !"null".equalsIgnoreCase(anime.poster))
                    ? anime.poster : anime.banner;
            if (cover != null && !cover.isEmpty()) {
                ImageLoader.load(cover, ivPortraitPoster, 240, 340);
                if (cardPortraitPoster != null) cardPortraitPoster.setVisibility(View.VISIBLE);
            } else if (cardPortraitPoster != null) {
                cardPortraitPoster.setVisibility(View.GONE);
            }
        }
        if (tvPortraitMeta != null) {
            StringBuilder meta = new StringBuilder();
            meta.append(anime.format != null && !anime.format.isEmpty() ? anime.format : "TV");
            if (anime.year > 0) meta.append(" · ").append(anime.year);
            if (anime.score > 0) meta.append(String.format(Locale.US, " · ★ %.1f", anime.score));
            String badge = AnimeAdapter.getLocalizedBadge(this, anime);
            if (badge != null && !badge.isEmpty()) {
                meta.append(" · ").append(badge);
            }
            tvPortraitMeta.setText(meta.toString());
            tvPortraitMeta.setVisibility(View.VISIBLE);
        }
        if (tvPortraitSynopsis != null) {
            isPortraitSynopsisExpanded = false;
            tvPortraitSynopsis.setMaxLines(2);
            if (tvPortraitSynopsisToggle != null) {
                tvPortraitSynopsisToggle.setText(R.string.detail_read_more);
            }
            if (anime.synopsis != null && !anime.synopsis.isEmpty() && !"null".equalsIgnoreCase(anime.synopsis)) {
                String clean = android.text.Html.fromHtml(anime.synopsis, android.text.Html.FROM_HTML_MODE_LEGACY).toString().trim();
                if (cardPortraitSynopsis != null) cardPortraitSynopsis.setVisibility(View.VISIBLE);
                tvPortraitSynopsis.setVisibility(View.VISIBLE);
                if (tvPortraitSynopsisToggle != null) {
                    tvPortraitSynopsisToggle.setVisibility(clean.length() > 95 ? View.VISIBLE : View.GONE);
                }
                String targetLang = GtxTranslator.toGtxTargetLang(LocaleHelper.getLanguage(this));
                final int seq = ++portraitSynopsisSeq;
                if ("en".equals(targetLang)) {
                    tvPortraitSynopsis.setText(clean);
                } else {
                    String cached = GtxTranslator.getCachedText(this, clean, targetLang);
                    if (cached != null && !cached.isEmpty()) {
                        tvPortraitSynopsis.setText(cached);
                    } else {
                        tvPortraitSynopsis.setText(clean);
                        GtxTranslator.translateTextAsync(this, clean, targetLang, new GtxTranslator.TextTranslateCallback() {
                            @Override
                            public void onSuccess(String translatedText) {
                                mainHandler.post(() -> {
                                    if (isFinishing() || isDestroyed() || seq != portraitSynopsisSeq) return;
                                    if (tvPortraitSynopsis != null && translatedText != null && !translatedText.isEmpty()) {
                                        tvPortraitSynopsis.setText(translatedText);
                                    }
                                });
                            }

                            @Override
                            public void onError() {}
                        });
                    }
                }
            } else {
                if (cardPortraitSynopsis != null) cardPortraitSynopsis.setVisibility(View.GONE);
                tvPortraitSynopsis.setVisibility(View.GONE);
                if (tvPortraitSynopsisToggle != null) tvPortraitSynopsisToggle.setVisibility(View.GONE);
            }
        }
    }

    /** Seek bar persisten khusus Portrait Video Mode (di luar controller Exo yang auto-hide). */
    private void setupPortraitSeekBar() {
        if (portraitTimeBar == null) return;
        int accent = AnimeThemeManager.getPrimaryAccentColor(this);
        portraitTimeBar.setPlayedColor(accent);
        portraitTimeBar.setScrubberColor(accent);
        portraitTimeBar.setBufferedColor(AnimeThemeManager.withAlpha(accent, 0x66));
        portraitTimeBar.setUnplayedColor(0x33FFFFFF);
        portraitTimeBar.setKeyTimeIncrement(10000);
        portraitTimeBar.addListener(new TimeBar.OnScrubListener() {
            @Override
            public void onScrubStart(TimeBar timeBar, long position) {
                isPortraitSeekScrubbing = true;
                portraitScrubPosition = position;
                HapticHelper.performClick(portraitTimeBar);
                if (tvPortraitSeekPos != null) tvPortraitSeekPos.setText(formatSeekTime(position));
            }

            @Override
            public void onScrubMove(TimeBar timeBar, long position) {
                portraitScrubPosition = position;
                if (tvPortraitSeekPos != null) tvPortraitSeekPos.setText(formatSeekTime(position));
            }

            @Override
            public void onScrubStop(TimeBar timeBar, long position, boolean canceled) {
                isPortraitSeekScrubbing = false;
                if (!canceled && player != null) {
                    player.seekTo(position);
                }
                updatePortraitSeekBar();
            }
        });
    }

    /** INVISIBLE (bukan GONE) supaya tinggi bottom bar tetap dan keputusan minimal mode Media3 tidak berubah. */
    private void setExoTimeBarHidden(boolean hidden) {
        if (playerView == null) return;
        if (exoTimeBarView == null) {
            exoTimeBarView = playerView.findViewById(androidx.media3.ui.R.id.exo_progress);
        }
        if (exoTimeBarView == null) return;
        int visibility = hidden ? View.INVISIBLE : View.VISIBLE;
        if (exoTimeBarView.getVisibility() != visibility) exoTimeBarView.setVisibility(visibility);
    }

    void updatePortraitSeekBar() {
        if (layoutPortraitSeek == null) return;
        boolean portrait = !PlayerKeys.isTv()
                && getResources().getConfiguration().orientation == Configuration.ORIENTATION_PORTRAIT;
        if (!portrait || player == null || portraitTimeBar == null) {
            layoutPortraitSeek.setVisibility(View.GONE);
            setExoTimeBarHidden(false);
            return;
        }
        long duration = player.getDuration();
        boolean seekable = player.isCurrentMediaItemSeekable()
                && duration > 0 && duration != C.TIME_UNSET;
        layoutPortraitSeek.setVisibility(seekable ? View.VISIBLE : View.GONE);
        // HP lebar/tablet: controller Exo tidak masuk minimal mode, jadi slider Exo disembunyikan agar tidak dobel
        setExoTimeBarHidden(seekable);
        if (!seekable) return;

        long position = player.getCurrentPosition();
        portraitTimeBar.setDuration(duration);
        if (!isPortraitSeekScrubbing) {
            portraitTimeBar.setPosition(position);
        }
        portraitTimeBar.setBufferedPosition(player.getBufferedPosition());
        long displayPosition = isPortraitSeekScrubbing ? portraitScrubPosition : position;
        if (tvPortraitSeekPos != null) tvPortraitSeekPos.setText(formatSeekTime(displayPosition));
        if (tvPortraitSeekDur != null) tvPortraitSeekDur.setText(formatSeekTime(duration));
    }

    private static String formatSeekTime(long ms) {
        if (ms < 0 || ms == C.TIME_UNSET) ms = 0;
        long totalSeconds = ms / 1000;
        long hours = totalSeconds / 3600;
        long minutes = (totalSeconds % 3600) / 60;
        long seconds = totalSeconds % 60;
        if (hours > 0) {
            return String.format(java.util.Locale.US, "%d:%02d:%02d", hours, minutes, seconds);
        }
        return String.format(java.util.Locale.US, "%02d:%02d", minutes, seconds);
    }

    static int resolvePortraitPlayerHeightPx(int rootW, int rootH, int displayW, int displayH, int fallbackPx) {
        int portraitWidth = (rootW > 0 && (rootH <= 0 || rootW <= rootH))
                ? rootW
                : Math.min(displayW, displayH);
        int playerHeight = (int) (portraitWidth * 9f / 16f);
        return playerHeight > 0 ? playerHeight : fallbackPx;
    }

    private void setupClickListeners() {
        btnPortraitBack.setOnClickListener(v -> {
            HapticHelper.performClick(v);
            finish();
        });

        btnPlayerBack.setOnClickListener(v -> {
            HapticHelper.performClick(v);
            if (!PlayerKeys.isTv() && layoutController.isLandscapeLayoutActive() && !startedInLandscape) {
                setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
            } else {
                finish();
            }
        });

        btnPortraitFullscreen.setOnClickListener(v -> {
            HapticHelper.performClick(v);
            toggleFullscreen();
        });

        btnAspect.setOnClickListener(v -> {
            HapticHelper.performClick(v);
            cycleAspectRatio();
        });

        btnPortraitQuality.setOnClickListener(v -> {
            HapticHelper.performClick(v);
            dialogsHelper.showQualityDialog();
        });

        btnQuality.setOnClickListener(v -> {
            HapticHelper.performClick(v);
            dialogsHelper.showQualityDialog();
        });

        btnPortraitSpeed.setOnClickListener(v -> {
            HapticHelper.performClick(v);
            dialogsHelper.showSpeedDialog();
        });

        btnSpeed.setOnClickListener(v -> {
            HapticHelper.performClick(v);
            dialogsHelper.showSpeedDialog();
        });

        btnPortraitSub.setOnClickListener(v -> {
            HapticHelper.performClick(v);
            dialogsHelper.showSubtitleSelectorDialog();
        });

        if (btnPortraitServer != null) {
            btnPortraitServer.setOnClickListener(v -> {
                HapticHelper.performClick(v);
                dialogsHelper.showServerSelectorDialog();
            });
        }

        if (tvPortraitSynopsis != null) {
            View.OnClickListener toggleSynopsisListener = v -> {
                if (tvPortraitSynopsisToggle == null || tvPortraitSynopsisToggle.getVisibility() != View.VISIBLE) {
                    return;
                }
                HapticHelper.performClick(v);
                isPortraitSynopsisExpanded = !isPortraitSynopsisExpanded;
                if (isPortraitSynopsisExpanded) {
                    tvPortraitSynopsis.setMaxLines(7);
                    tvPortraitSynopsisToggle.setText(R.string.detail_hide);
                } else {
                    tvPortraitSynopsis.setMaxLines(2);
                    tvPortraitSynopsisToggle.setText(R.string.detail_read_more);
                }
            };
            if (tvPortraitSynopsisToggle != null) {
                tvPortraitSynopsisToggle.setOnClickListener(toggleSynopsisListener);
            }
            if (cardPortraitSynopsis != null) {
                cardPortraitSynopsis.setOnClickListener(toggleSynopsisListener);
            }
        }

        btnSubSelector.setOnClickListener(v -> {
            HapticHelper.performClick(v);
            dialogsHelper.showSubtitleSelectorDialog();
        });

        btnPortraitSort.setOnClickListener(v -> {
            HapticHelper.performClick(v);
            episodePanelController.toggleEpisodeSort();
        });

        btnScreenLock.setOnClickListener(v -> {
            HapticHelper.performClick(v);
            gestureController.toggleScreenLock();
        });

        if (layoutSafetyUnlock != null) {
            layoutSafetyUnlock.setOnClickListener(v -> gestureController.unlockScreen(true));
        }

        aniSkipController.setupClickListener();
    }

    private void initNotificationPermissionLauncher() {
        engineController.initNotificationPermissionLauncher();
    }

    void enforceExoSubButtonReady() {
        if (btnExoSub != null) {
            btnExoSub.setVisibility(View.VISIBLE);
            btnExoSub.setEnabled(true);
            btnExoSub.setClickable(true);
            btnExoSub.setFocusable(true);
            updateExoSubButtonState(subtitleManager != null && subtitleManager.isSubEnabled());
        }
    }

    void updateExoSubButtonState(boolean enabled) {
        if (btnExoSub != null) {
            btnExoSub.setEnabled(true);
            btnExoSub.setClickable(true);
            btnExoSub.setAlpha(enabled ? 1.0f : 0.55f);
            if (btnExoSub instanceof ImageView) {
                ((ImageView) btnExoSub).setColorFilter(enabled ? AnimeThemeManager.getPrimaryAccentColor(this) : 0xFFFFFFFF);
            }
        }
    }

    void seekRelative(long deltaMs) {
        if (player == null) return;
        long cur = player.getCurrentPosition();
        long dur = player.getDuration();
        long target = cur + deltaMs;
        if (target < 0) target = 0;
        if (dur > 0 && target > dur) target = dur;
        player.seekTo(target);
    }

    public boolean isPipSupported() {
        return pipHelper.isPipSupported();
    }

    public static int calculatePortraitEpisodeSpan(int widthPixels, float density) {
        return PlayerEpisodePanelController.calculatePortraitEpisodeSpan(widthPixels, density);
    }

    void playEpisode(int index) {
        streamSourceController.playEpisode(index);
    }

    void playEpisodeWithServer(int index, String server) {
        streamSourceController.playEpisodeWithServer(index, server);
    }

    private void playEpisodeWithServer(int index, String server, long explicitResumeMs) {
        streamSourceController.playEpisodeWithServer(index, server, explicitResumeMs);
    }

    void playEpisodeWithServer(int index, String server, long explicitResumeMs, boolean allowOffline) {
        streamSourceController.playEpisodeWithServer(index, server, explicitResumeMs, allowOffline);
    }

    boolean isCurrentAnimeMovie() {
        return streamSourceController.isCurrentAnimeMovie();
    }

    boolean isCurrentRawProvider() {
        return streamSourceController.isCurrentRawProvider();
    }

    void loadLocalSubtitleFile(java.io.File f, String label, String lang, String engine) {
        streamSourceController.loadLocalSubtitleFile(f, label, lang, engine);
    }

    public static boolean isLocalMediaUri(String url) {
        return PlayerStreamSourceController.isLocalMediaUri(url);
    }

    public static StreamSource buildOfflineStreamSource(String offlineUrl, boolean isHlsOffline, Map<String, String> headers) {
        return PlayerStreamSourceController.buildOfflineStreamSource(offlineUrl, isHlsOffline, headers);
    }

    void saveCurrentPlayback() {
        historySyncHelper.saveCurrentPlayback();
    }

    void saveCurrentPlayback(boolean force) {
        historySyncHelper.saveCurrentPlayback(force);
    }

    public int getNextEpisodeIndex() {
        return episodePanelController.getNextEpisodeIndex();
    }

    public int getPrevEpisodeIndex() {
        return episodePanelController.getPrevEpisodeIndex();
    }

    public void playNextEpisode() {
        episodePanelController.playNextEpisode();
    }

    public void playPrevEpisode() {
        episodePanelController.playPrevEpisode();
    }

    void toggleFullscreen() {
        if (!layoutController.isLandscapeLayoutActive()) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        } else {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        }
    }

    void cycleAspectRatio() {
        if (currentResizeMode == AspectRatioFrameLayout.RESIZE_MODE_FIT) {
            currentResizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM;
            btnAspect.setText("Zoom");
            Toast.makeText(this, R.string.player_toast_aspect_zoom, Toast.LENGTH_SHORT).show();
        } else if (currentResizeMode == AspectRatioFrameLayout.RESIZE_MODE_ZOOM) {
            currentResizeMode = AspectRatioFrameLayout.RESIZE_MODE_FILL;
            btnAspect.setText("Fill");
            Toast.makeText(this, R.string.player_toast_aspect_fill, Toast.LENGTH_SHORT).show();
        } else {
            currentResizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT;
            btnAspect.setText("Fit");
            Toast.makeText(this, R.string.player_toast_aspect_fit, Toast.LENGTH_SHORT).show();
        }
        playerView.setResizeMode(currentResizeMode);
    }

    void setQualityButtonsText(String label) {
        engineController.setQualityButtonsText(label);
    }

    // --- SUBTITLE ENGINE MULTI-SOURCE & DIALOGS (Tatap OG Parity) ---

    int getCurrentEpisodeNumberSafe() {
        if (episodeList != null && currentIndex >= 0 && currentIndex < episodeList.size()) {
            Episode ep = episodeList.get(currentIndex);
            if (ep != null) return ep.number;
        }
        return 1;
    }

    String getSafeAnimeTitle() {
        if (anime == null) return "";
        String displayTitle = anime.getDisplayTitle("");
        return displayTitle != null ? displayTitle.trim() : "";
    }

    void openSubtitleFilePicker() {
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("*/*");
            String[] mimeTypes = {"text/plain", "text/vtt", "application/x-subrip", "application/octet-stream"};
            intent.putExtra(Intent.EXTRA_MIME_TYPES, mimeTypes);
            startActivityForResult(intent, REQUEST_CODE_PICK_SUBTITLE);
        } catch (Exception e) {
            try {
                Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
                intent.setType("*/*");
                startActivityForResult(intent, REQUEST_CODE_PICK_SUBTITLE);
            } catch (Exception ex) {
                Toast.makeText(this, "Gagal membuka pengelola berkas: " + ex.getMessage(), Toast.LENGTH_SHORT).show();
            }
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_CODE_PICK_SUBTITLE && resultCode == RESULT_OK && data != null && data.getData() != null) {
            Uri uri = data.getData();
            loadCustomSubtitleFromUri(uri);
        }
    }

    private void loadCustomSubtitleFromUri(Uri uri) {
        new Thread(() -> {
            try {
                InputStream is = getContentResolver().openInputStream(uri);
                if (is == null) throw new Exception("Tidak dapat membaca berkas");
                BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) {
                    sb.append(line).append("\n");
                }
                reader.close();

                List<SubtitleCue> cues = SubtitleParser.parse(sb.toString());
                if (cues.isEmpty()) {
                    runOnUiThread(() -> {
                        if (isFinishing() || isDestroyed()) return;
                        Toast.makeText(this, R.string.player_toast_sub_empty, Toast.LENGTH_LONG).show();
                    });
                    return;
                }

                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed() || subtitleManager == null) return;
                    subtitleManager.setCustomCues(cues, "Subtitle Lokal");
                    Toast.makeText(this, getString(R.string.player_toast_sub_loaded, cues.size()), Toast.LENGTH_SHORT).show();
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    Toast.makeText(this, "Gagal memuat berkas subtitle: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
            }
        }).start();
    }

    static final String[] TV_SUB_SIZE_KEYS = {"small", "medium", "large", "xlarge", "xxlarge", "jumbo", "max"};
    private static final float[] TV_SUB_SIZE_SP = {18f, 22f, 26f, 30f, 34f, 38f, 42f};
    static final int[] TV_SUB_SIZE_RES = {
            R.string.player_tv_sub_size_small, R.string.player_tv_sub_size_medium, R.string.player_tv_sub_size_large,
            R.string.player_tv_sub_size_xlarge, R.string.player_tv_sub_size_xxlarge,
            R.string.player_tv_sub_size_jumbo, R.string.player_tv_sub_size_max
    };
    static final String[] MOBILE_SUB_SIZE_KEYS = {"small", "medium", "large", "xlarge"};
    private static final float[] MOBILE_SUB_SIZE_SP = {14f, 17f, 21f, 25f};
    static final int[] MOBILE_SUB_SIZE_RES = {
            R.string.player_sub_size_small, R.string.player_sub_size_medium,
            R.string.player_sub_size_large, R.string.player_sub_size_xlarge
    };

    public static String getDefaultSubtitleSizeKey(boolean isTv) {
        return isTv ? "large" : "medium";
    }

    static int findSizeIndex(String[] keys, String target, int fallbackIdx) {
        for (int i = 0; i < keys.length; i++) {
            if (keys[i].equals(target)) return i;
        }
        return fallbackIdx;
    }

    public static float resolveSubtitleSizeSp(String size, boolean isTv) {
        if (isTv) {
            return TV_SUB_SIZE_SP[findSizeIndex(TV_SUB_SIZE_KEYS, size, 2)];
        }
        return MOBILE_SUB_SIZE_SP[findSizeIndex(MOBILE_SUB_SIZE_KEYS, size, 1)];
    }

    private String resolveSyncProviderKey(StreamSource source) {
        if (source == null) return "";
        if (source.provider != null && !source.provider.isEmpty()) return source.provider;
        return source.server != null ? source.server : "";
    }

    void applySavedSyncSettingsForSource(StreamSource source) {
        if (subtitleManager == null) return;
        String slug = anime != null ? anime.slug : "";
        String prov = resolveSyncProviderKey(source);
        long savedOff = AppSettings.getSubtitleOffsetMs(this, slug, prov);
        double savedRate = AppSettings.getSubtitleRateScale(this, slug, prov);
        subtitleManager.setSubtitleOffsetMs(savedOff);
        subtitleManager.setSubtitleRateScale(savedRate);
        if (audioSyncEngine != null) {
            audioSyncEngine.setCurrentAppliedOffsetMs(savedOff);
        }
    }

    void saveCurrentSyncPrefs() {
        if (subtitleManager == null || anime == null) return;
        String prov = resolveSyncProviderKey(currentStreamSource);
        AppSettings.setSubtitleOffsetMs(this, anime.slug, prov, subtitleManager.getSubtitleOffsetMs());
        AppSettings.setSubtitleRateScale(this, anime.slug, prov, subtitleManager.getSubtitleRateScale());
    }

    void applySleepTimer(int presetMinutes) {
        sleepTimerHandler.removeCallbacks(sleepTimerTickRunnable);
        sleepTimerEndElapsedMs = 0L;
        sleepTimerEndOfEpisode = false;
        sleepTimerPresetMinutes = presetMinutes;

        if (presetMinutes == 0) {
            Toast.makeText(this, R.string.player_toast_sleep_off, Toast.LENGTH_SHORT).show();
            return;
        }
        if (presetMinutes == -1) {
            sleepTimerEndOfEpisode = true;
            Toast.makeText(this, getString(R.string.player_toast_sleep_set,
                    getString(R.string.player_sleep_end_of_ep)), Toast.LENGTH_SHORT).show();
            return;
        }
        sleepTimerEndElapsedMs = android.os.SystemClock.elapsedRealtime() + presetMinutes * 60_000L;
        sleepTimerHandler.post(sleepTimerTickRunnable);
        Toast.makeText(this, getString(R.string.player_toast_sleep_set,
                getString(R.string.player_sleep_minutes, presetMinutes)), Toast.LENGTH_SHORT).show();
    }

    private void setupBackHandler() {
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (gestureController.isScreenLocked()) {
                    gestureController.showSafetyUnlockPill();
                    Toast.makeText(PlayerActivity.this, R.string.player_toast_lock_hint, Toast.LENGTH_SHORT).show();
                    return;
                }
                if (PlayerKeys.handleBack(PlayerActivity.this)) {
                    return;
                }
                if (layoutController.isLandscapeLayoutActive() && !startedInLandscape) {
                    setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
                    return;
                }
                setEnabled(false);
                getOnBackPressedDispatcher().onBackPressed();
                setEnabled(true);
            }
        });
    }

    public boolean isControllerVisible() {
        if (playerView == null) return false;
        return playerView.isControllerFullyVisible()
                || (layoutTopBar != null && layoutTopBar.getVisibility() == View.VISIBLE);
    }

    public void showTvController(boolean requestPrimaryFocus) {
        if (playerView == null) return;
        playerView.showController();
        controlsHelper.showTopBar(false, true);
        if (requestPrimaryFocus && btnExoPlayPause != null) {
            btnExoPlayPause.post(btnExoPlayPause::requestFocus);
        }
    }

    public void hideTvController() {
        if (playerView != null) {
            playerView.hideController();
        }
        controlsHelper.hideTopBar(false);
        if (PlayerKeys.isTv() && playerView != null) {
            View cur = getCurrentFocus();
            if (cur == null || cur == btnPlayerBack || cur == btnSkipOpEd) {
                playerView.requestFocus();
            }
        }
    }

    public boolean performSkipIfVisible() {
        return aniSkipController.performSkipIfVisible();
    }

    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        updateOrientationLayout(newConfig.orientation);
        episodePanelController.updatePortraitSpan(
                getResources().getDisplayMetrics().widthPixels,
                getResources().getDisplayMetrics().density
        );
        View root = findViewById(R.id.layout_player_root);
        if (root != null) {
            root.requestApplyInsets();
        }
    }

    void updateOrientationLayout(int orientation) {
        if (orientation != Configuration.ORIENTATION_UNDEFINED) {
            lastAppliedOrientation = orientation;
        }
        if (activeQsDialog != null && activeQsDialog.isShowing()) {
            activeQsDialog.dismiss();
        }
        boolean useLandscapeLayout = layoutController.isLandscapeLayoutActive();
        WindowInsetsControllerCompat controller = WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            if (useLandscapeLayout) {
                lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            } else {
                lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT;
            }
            getWindow().setAttributes(lp);
        }

        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);

        if (useLandscapeLayout) {
            layoutPortraitBottom.setVisibility(View.GONE);
            if (layoutPortraitSeek != null) layoutPortraitSeek.setVisibility(View.GONE);
            setExoTimeBarHidden(false);
            if (viewPlayerSeamDivider != null) viewPlayerSeamDivider.setVisibility(View.GONE);
            boolean isInPip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode();
            if (!gestureController.isScreenLocked() && !isInPip) {
                if (playerView != null) playerView.showController();
                controlsHelper.showTopBar(false, true);
            } else {
                controlsHelper.hideTopBar(false);
            }
            btnPortraitFullscreen.setText(R.string.player_minimize);

            if (flPlayerWrapper.getPaddingLeft() != 0 || flPlayerWrapper.getPaddingTop() != 0
                    || flPlayerWrapper.getPaddingRight() != 0 || flPlayerWrapper.getPaddingBottom() != 0) {
                flPlayerWrapper.setPadding(0, 0, 0, 0);
            }
            ViewGroup.LayoutParams flp = flPlayerWrapper.getLayoutParams();
            if (flp == null || flp.width != ViewGroup.LayoutParams.MATCH_PARENT
                    || flp.height != ViewGroup.LayoutParams.MATCH_PARENT) {
                flPlayerWrapper.setLayoutParams(new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                ));
            }

            if (controller != null) {
                controller.hide(WindowInsetsCompat.Type.systemBars());
                controller.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            if (gestureController.isScreenLocked()) {
                gestureController.unlockScreen(false); // Otomatis buka kunci bila diputar ke Portrait!
            }
            if (layoutSafetyUnlock != null) {
                layoutSafetyUnlock.setVisibility(View.GONE);
            }
            if (viewPlayerSeamDivider != null) viewPlayerSeamDivider.setVisibility(View.VISIBLE);
            layoutPortraitBottom.setVisibility(View.VISIBLE);
            updatePortraitSeekBar();
            controlsHelper.hideTopBar(false);
            btnPortraitFullscreen.setText(R.string.player_fullscreen);

            View root = findViewById(R.id.layout_player_root);
            int playerHeight = layoutController.calculatePortraitPlayerHeight(root);
            int topInset = layoutController.getPortraitTopInset();

            if (flPlayerWrapper.getPaddingLeft() != 0 || flPlayerWrapper.getPaddingTop() != topInset
                    || flPlayerWrapper.getPaddingRight() != 0 || flPlayerWrapper.getPaddingBottom() != 0) {
                flPlayerWrapper.setPadding(0, topInset, 0, 0);
            }
            int targetHeight = playerHeight + topInset;
            ViewGroup.LayoutParams flp = flPlayerWrapper.getLayoutParams();
            if (flp == null || flp.width != ViewGroup.LayoutParams.MATCH_PARENT || flp.height != targetHeight) {
                flPlayerWrapper.setLayoutParams(new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        targetHeight
                ));
            }
            getWindow().setStatusBarColor(Color.BLACK);
            if (controller != null) {
                controller.show(WindowInsetsCompat.Type.systemBars());
                controller.setAppearanceLightStatusBars(false);
                controller.setAppearanceLightNavigationBars(false);
            }
            ViewCompat.requestApplyInsets(root != null ? root : flPlayerWrapper);
            boolean isInPip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode();
            layoutController.updateControllerResponsiveLayout(false, isControllerVisible || (!isInPip && !gestureController.isScreenLocked()));
            if (!isInPip && !gestureController.isScreenLocked() && playerView != null) {
                playerView.showController();
            }
        }
        layoutController.applyEffectiveResizeMode();
        layoutController.applySubtitleStyle();
        if (playerView != null) {
            layoutController.updateControllerResponsiveLayout(useLandscapeLayout, isControllerVisible);
        }
    }

    @Override
    protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && pipHelper.isPipSupported() && player != null && player.isPlaying()) {
            pipHelper.enterPipMode();
        }
    }

    @Override
    public void onPictureInPictureModeChanged(boolean isInPictureInPictureMode, Configuration newConfig) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig);
        if (isInPictureInPictureMode) {
            if (gestureController.isScreenLocked()) {
                gestureController.unlockScreen(false); // MUTLAK BEBAS KUNCI DI PIP
            }
            if (layoutSafetyUnlock != null) {
                layoutSafetyUnlock.setVisibility(View.GONE);
            }
            if (playerView != null) {
                playerView.hideController();
                playerView.setUseController(false);
            }
            controlsHelper.hideTopBar(false);
            if (layoutPortraitBottom != null) layoutPortraitBottom.setVisibility(View.GONE);
            if (layoutPortraitSeek != null) layoutPortraitSeek.setVisibility(View.GONE);
            setExoTimeBarHidden(false);
            if (btnScreenLock != null) btnScreenLock.setVisibility(View.GONE);
            if (hudOsd != null) hudOsd.setVisibility(View.GONE);
            if (hudHoldSpeed != null) hudHoldSpeed.setVisibility(View.GONE);
            layoutController.applySubtitleStyle();
        } else {
            gestureController.resetScreenLockedFlag();
            if (playerView != null) {
                playerView.setUseController(true);
            }
            layoutController.applySubtitleStyle();

            int orientation = (newConfig != null && newConfig.orientation != Configuration.ORIENTATION_UNDEFINED)
                    ? newConfig.orientation
                    : getResources().getConfiguration().orientation;
            updateOrientationLayout(orientation);
            View root = findViewById(R.id.layout_player_root);
            if (root != null) {
                root.requestApplyInsets();
            }
            pipHelper.updatePipParams();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        backgroundStopHandler.removeCallbacks(backgroundStopRunnable);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode()) {
            return;
        }
        isActivityRunning = true;
        PlaybackService.onPlaybackResumed();
        if (player == null && anime != null && currentIndex >= 0 && currentIndex < episodeList.size()) {
            long resumeMs = Math.max(0L, PlaybackDataHolder.getPositionMs());
            engineController.setupPlayer();
            playEpisodeWithServer(currentIndex, preferredServer, resumeMs);
        } else if (player != null && PlaybackService.getActiveSession() == null) {
            engineController.initMediaSession();
        }
        updateOrientationLayout(getResources().getConfiguration().orientation);
        View root = findViewById(R.id.layout_player_root);
        if (root != null) {
            root.requestApplyInsets();
        }
        controlsHelper.registerTimeTickReceiver();
        episodePanelController.registerDownloadListener();
        episodePanelController.refreshPortraitDownloads();
        episodePanelController.syncProgressMap();
        subtitleSyncController.startSyncLoop();
        pipHelper.updatePipParams();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode()) {
            return;
        }
        isActivityRunning = false;
        controlsHelper.unregisterTimeTickReceiver(false);
        episodePanelController.unregisterDownloadListener();
        subtitleSyncController.stopSyncLoop();
        if (player != null) {
            player.pause();
        }
        updateKeepScreenOn(false);
        controlsHelper.stopProgressTracker();
        saveCurrentPlayback(true);
    }

    @Override
    protected void onStop() {
        super.onStop();
        isActivityRunning = false;
        controlsHelper.unregisterTimeTickReceiver(false);
        episodePanelController.unregisterDownloadListener();
        subtitleSyncController.stopSyncLoop();
        if (player != null) {
            player.pause();
        }
        updateKeepScreenOn(false);
        controlsHelper.stopProgressTracker();
        saveCurrentPlayback(true);

        // Fase 2.1(b): Pause di background lebih dari 3 menit → hentikan service & release player
        // (menghemat memori/wake lock; sesi media dihentikan, data progres sudah disimpan).
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N || !isInPictureInPictureMode()) {
            backgroundStopHandler.postDelayed(backgroundStopRunnable, 3 * 60 * 1000L);
        }
    }

    private final Handler backgroundStopHandler = new Handler(Looper.getMainLooper());

    private final Runnable backgroundStopRunnable = new Runnable() {
        @Override
        public void run() {
            if (isActivityRunning) return; // user sudah kembali ke foreground
            if (player == null || !engineController.hasActiveMediaSession()) return;
            if (player.isPlaying()) return; // tetap hidup jika ternyata masih memutar
            engineController.releasePlayerAndSession(true);
        }
    };

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (anime != null) {
            outState.putString("saved_slug", anime.slug);
            outState.putInt("saved_anilist_id", anime.anilistId);
            outState.putString("saved_title", anime.title);
            outState.putString("saved_romaji_title", anime.romajiTitle);
            outState.putString("saved_poster", anime.poster);
            outState.putString("saved_format", anime.format);
        }
        outState.putInt("saved_index", currentIndex);
        outState.putBoolean("saved_started_in_landscape", startedInLandscape);
        if (player != null) {
            long pos = player.getCurrentPosition();
            outState.putLong("saved_position", pos);
            PlaybackDataHolder.setPositionMs(pos);
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        int newOrient = getResources().getConfiguration().orientation;
        lastAppliedOrientation = newOrient;
        startedInLandscape = intent != null && intent.getBooleanExtra("startedInLandscape", false);
        updateOrientationLayout(newOrient);
        if (PlaybackDataHolder.hasData()) {
            anime = PlaybackDataHolder.getAnime();
            episodeList.clear();
            episodeList.addAll(PlaybackDataHolder.getEpisodes());
            bindPortraitAnimeInfo();
            episodePanelController.onNewIntentEpisodes();
            int newIndex = intent != null ? intent.getIntExtra("selectedIndex", PlaybackDataHolder.getIndex()) : PlaybackDataHolder.getIndex();
            if (newIndex >= 0 && newIndex < episodeList.size()) {
                currentIndex = newIndex;
                playEpisode(currentIndex);
            }
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        backgroundStopHandler.removeCallbacks(backgroundStopRunnable);
        backgroundStopHandler.removeCallbacksAndMessages(null);
        gestureController.cleanup();
        subtitleSyncController.cleanup();
        mainHandler.removeCallbacksAndMessages(null);
        sleepTimerHandler.removeCallbacksAndMessages(null);
        tvSleepTimerRowValue = null;
        controlsHelper.cleanup();
        pipHelper.unregisterPipReceiver();
        controlsHelper.unregisterTimeTickReceiver(true);
        isActivityRunning = false;
        episodePanelController.unregisterDownloadListener();
        subtitleSyncController.stopSyncLoop();
        controlsHelper.stopProgressTracker();
        if (player != null) {
            saveCurrentPlayback(true);
        }
        engineController.releaseOnDestroy();
    }

    @Override
    public boolean dispatchKeyEvent(android.view.KeyEvent event) {
        if (PlayerKeys.isTv() && event.getAction() == android.view.KeyEvent.ACTION_DOWN && isControllerVisible()) {
            View cur = getCurrentFocus();
            if (cur == btnPlayerBack || cur == btnSkipOpEd) {
                if (playerView != null) playerView.showController();
            }
        }
        if (id.shisen.app.ui.player.PlayerKeys.handle(this, event)) {
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    public void play() {
        if (player == null) return;
        if (player.getPlaybackState() == Player.STATE_IDLE) {
            player.prepare();
        }
        player.play();
    }

    public void pause() {
        if (player == null) return;
        player.pause();
    }

    public void togglePlayPause() {
        if (player == null) return;
        if (player.isPlaying()) {
            pause();
        } else {
            play();
        }
    }

    public void handleTvSeek(long deltaMs) {
        seekRelative(deltaMs);
        if (deltaMs < 0 && tvRippleLeft != null) {
            gestureController.showRippleFeedback(tvRippleLeft);
        } else if (deltaMs > 0 && tvRippleRight != null) {
            gestureController.showRippleFeedback(tvRippleRight);
        }
    }

    public void openSubtitleMenu() {
        dialogsHelper.showSubtitleSelectorDialog();
    }

    public void trackDialog(Dialog dialog) {
        this.currentShowingDialog = dialog;
    }

    public boolean isAnyDialogShowing() {
        if (currentShowingDialog != null) {
            if (currentShowingDialog.isShowing()) {
                return true;
            } else {
                currentShowingDialog = null;
            }
        }
        return false;
    }

    @Override
    public void finish() {
        super.finish();
        id.shisen.app.util.MotionHelper.applyPlayerExit(this);
    }

    public void dismissCurrentDialog() {
        if (currentShowingDialog != null && currentShowingDialog.isShowing()) {
            try {
                currentShowingDialog.dismiss();
            } catch (Throwable ignored) {}
        }
        currentShowingDialog = null;
    }
}
