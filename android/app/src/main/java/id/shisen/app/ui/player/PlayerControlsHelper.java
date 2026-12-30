package id.shisen.app.ui.player;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.media3.ui.DefaultTimeBar;
import androidx.media3.ui.TimeBar;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import id.shisen.app.R;
import id.shisen.app.util.AnimeThemeManager;
import id.shisen.app.util.HapticHelper;
import id.shisen.app.util.TvFocusHelper;

/** Mengelola top bar, jam player, binding kontrol ExoPlayer, scrub listener, dan progress tracker. */
class PlayerControlsHelper {

    private final PlayerActivity activity;
    private final Handler progressHandler = new Handler(Looper.getMainLooper());
    private Runnable progressRunnable;
    private BroadcastReceiver timeTickReceiver;
    private boolean timeTickReceiverRegistered = false;

    PlayerControlsHelper(PlayerActivity activity) {
        this.activity = activity;
    }

    void showTopBar(boolean animate) {
        showTopBar(animate, activity.layoutController.isLandscapeLayoutActive());
    }

    void updateTopClock() {
        if (activity.tvPlayerClock == null) return;
        String now = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date());
        activity.tvPlayerClock.setText(now);
    }

    void showTopBar(boolean animate, boolean isLandscape) {
        if (activity.layoutTopBar == null) return;
        if (!isLandscape || activity.gestureController.isScreenLocked()) {
            activity.layoutTopBar.setVisibility(View.GONE);
            return;
        }

        boolean isInPip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && activity.isInPictureInPictureMode();
        if (isInPip) {
            activity.layoutTopBar.setVisibility(View.GONE);
            return;
        }

        updateTopClock();
        if (activity.btnScreenLock != null) {
            activity.btnScreenLock.setVisibility(PlayerKeys.isTv() ? View.GONE : View.VISIBLE);
        }
        if (activity.tvPlayerClock != null) {
            activity.tvPlayerClock.setVisibility(View.VISIBLE);
        }
        activity.layoutTopBar.setVisibility(View.VISIBLE);
        activity.layoutTopBar.setAlpha(1.0f);
        activity.layoutTopBar.bringToFront();
    }

    void hideTopBar(boolean animate) {
        if (activity.layoutTopBar == null) return;
        activity.layoutTopBar.setVisibility(View.GONE);
        activity.layoutTopBar.setAlpha(1.0f);
    }

    void registerTimeTickReceiver() {
        updateTopClock();
        if (!timeTickReceiverRegistered) {
            if (timeTickReceiver == null) {
                timeTickReceiver = new BroadcastReceiver() {
                    @Override
                    public void onReceive(Context context, Intent intent) {
                        updateTopClock();
                    }
                };
            }
            try {
                activity.registerReceiver(timeTickReceiver, new IntentFilter(Intent.ACTION_TIME_TICK));
                timeTickReceiverRegistered = true;
            } catch (Throwable ignored) {}
        }
    }

    void unregisterTimeTickReceiver(boolean releaseReceiver) {
        if (timeTickReceiverRegistered && timeTickReceiver != null) {
            try {
                activity.unregisterReceiver(timeTickReceiver);
            } catch (IllegalArgumentException ignored) {}
            timeTickReceiverRegistered = false;
        }
        if (releaseReceiver) {
            timeTickReceiver = null;
        }
    }

    void bindExoControlButtons() {
        activity.playerView.post(() -> {
            View controlsBg = activity.playerView.findViewById(androidx.media3.ui.R.id.exo_controls_background);
            if (controlsBg != null) {
                controlsBg.setBackgroundResource(R.drawable.bg_exo_controls_scrim);
            }

            View exoBottomBar = activity.playerView.findViewById(androidx.media3.ui.R.id.exo_bottom_bar);
            if (exoBottomBar != null) {
                exoBottomBar.setBackgroundResource(R.drawable.bg_player_bottom_scrim);
            }

            View posView = activity.playerView.findViewById(androidx.media3.ui.R.id.exo_position);
            if (posView instanceof TextView) {
                ((TextView) posView).setTextColor(0xFFF5F5F7);
                ((TextView) posView).setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            }

            View durView = activity.playerView.findViewById(androidx.media3.ui.R.id.exo_duration);
            if (durView instanceof TextView) {
                ((TextView) durView).setTextColor(0xFFA1A1A6);
                ((TextView) durView).setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            }

            int exoAccent = AnimeThemeManager.getPrimaryAccentColor(activity);
            TimeBar timeBar = activity.playerView.findViewById(androidx.media3.ui.R.id.exo_progress);
            if (timeBar instanceof DefaultTimeBar) {
                DefaultTimeBar dtb = (DefaultTimeBar) timeBar;
                dtb.setPlayedColor(exoAccent);
                dtb.setScrubberColor(exoAccent);
                dtb.setBufferedColor(AnimeThemeManager.withAlpha(exoAccent, 0x66));
                dtb.setUnplayedColor(0x33FFFFFF);
                dtb.setKeyTimeIncrement(10000);
                dtb.addListener(new TimeBar.OnScrubListener() {
                    @Override
                    public void onScrubStart(TimeBar timeBar, long position) {
                        HapticHelper.performClick(activity.playerView);
                    }

                    @Override
                    public void onScrubMove(TimeBar timeBar, long position) {
                        HapticHelper.performTick(activity.playerView);
                    }

                    @Override
                    public void onScrubStop(TimeBar timeBar, long position, boolean canceled) {
                        HapticHelper.performClick(activity.playerView);
                    }
                });
            }

            // 1. Play / Pause Center
            activity.btnExoPlayPause = activity.playerView.findViewById(androidx.media3.ui.R.id.exo_play_pause);
            if (activity.btnExoPlayPause == null) {
                activity.btnExoPlayPause = activity.playerView.findViewById(androidx.media3.ui.R.id.exo_play);
            }
            if (activity.btnExoPlayPause != null) {
                AnimeThemeManager.applyBackgroundPreservingPadding(
                        activity.btnExoPlayPause, AnimeThemeManager.createExoButtonDrawable(activity, true));
                if (activity.btnExoPlayPause instanceof ImageView) {
                    boolean playing = activity.player != null && activity.player.isPlaying();
                    ((ImageView) activity.btnExoPlayPause).setImageResource(playing ? R.drawable.ic_pause : R.drawable.ic_play);
                }
            }

            // 2. Rewind (-10s sinkron dengan ikon ic_replay_10 & double-tap)
            activity.btnExoRew = activity.playerView.findViewById(androidx.media3.ui.R.id.exo_rew);
            if (activity.btnExoRew == null) {
                activity.btnExoRew = activity.playerView.findViewById(androidx.media3.ui.R.id.exo_rew_with_amount);
            }
            if (activity.btnExoRew != null) {
                AnimeThemeManager.applyBackgroundPreservingPadding(
                        activity.btnExoRew, AnimeThemeManager.createExoButtonDrawable(activity, false));
                activity.btnExoRew.setOnClickListener(v -> {
                    HapticHelper.performClick(v);
                    activity.seekRelative(-10000);
                    activity.gestureController.showRippleFeedback(activity.tvRippleLeft);
                });
            }

            // 3. Fast Forward (+10s sinkron dengan ikon ic_forward_10 & double-tap)
            activity.btnExoFfwd = activity.playerView.findViewById(androidx.media3.ui.R.id.exo_ffwd);
            if (activity.btnExoFfwd == null) {
                activity.btnExoFfwd = activity.playerView.findViewById(androidx.media3.ui.R.id.exo_ffwd_with_amount);
            }
            if (activity.btnExoFfwd != null) {
                AnimeThemeManager.applyBackgroundPreservingPadding(
                        activity.btnExoFfwd, AnimeThemeManager.createExoButtonDrawable(activity, false));
                activity.btnExoFfwd.setOnClickListener(v -> {
                    HapticHelper.performClick(v);
                    activity.seekRelative(10000);
                    activity.gestureController.showRippleFeedback(activity.tvRippleRight);
                });
            }

            // 4. Next & Prev Episode
            activity.btnExoNext = activity.playerView.findViewById(androidx.media3.ui.R.id.exo_next);
            if (activity.btnExoNext != null) {
                AnimeThemeManager.applyBackgroundPreservingPadding(
                        activity.btnExoNext, AnimeThemeManager.createExoButtonDrawable(activity, false));
                activity.btnExoNext.setOnClickListener(v -> {
                    HapticHelper.performClick(v);
                    activity.playNextEpisode();
                });
            }

            activity.btnExoPrev = activity.playerView.findViewById(androidx.media3.ui.R.id.exo_prev);
            if (activity.btnExoPrev != null) {
                AnimeThemeManager.applyBackgroundPreservingPadding(
                        activity.btnExoPrev, AnimeThemeManager.createExoButtonDrawable(activity, false));
                activity.btnExoPrev.setOnClickListener(v -> {
                    HapticHelper.performClick(v);
                    activity.playPrevEpisode();
                });
            }
            activity.episodePanelController.updateNextPrevButtons();

            // 5. Subtitle Button (CC)
            activity.btnExoSub = activity.playerView.findViewById(androidx.media3.ui.R.id.exo_subtitle);
            if (activity.btnExoSub != null) {
                AnimeThemeManager.applyBackgroundPreservingPadding(
                        activity.btnExoSub, AnimeThemeManager.createExoButtonDrawable(activity, false));
                activity.btnExoSub.setOnClickListener(v -> {
                    HapticHelper.performClick(v);
                    activity.dialogsHelper.showSubtitleSelectorDialog();
                });
                activity.enforceExoSubButtonReady();
            }

            // 6. Picture-in-Picture (exo_vr)
            activity.btnExoPip = activity.playerView.findViewById(androidx.media3.ui.R.id.exo_vr);
            if (activity.btnExoPip != null) {
                boolean showPip = !PlayerKeys.isTv() && activity.pipHelper.isPipSupported();
                AnimeThemeManager.applyBackgroundPreservingPadding(
                        activity.btnExoPip, AnimeThemeManager.createExoButtonDrawable(activity, false));
                if (activity.btnExoPip instanceof ImageView) {
                    ((ImageView) activity.btnExoPip).setImageResource(R.drawable.ic_pip);
                }
                activity.btnExoPip.setVisibility(showPip ? View.VISIBLE : View.GONE);
                activity.btnExoPip.setEnabled(showPip);
                activity.btnExoPip.setClickable(showPip);
                activity.btnExoPip.setOnClickListener(v -> {
                    HapticHelper.performClick(v);
                    activity.pipHelper.enterPipMode();
                });
            }

            // 7. Settings Button
            activity.btnExoSettings = activity.playerView.findViewById(androidx.media3.ui.R.id.exo_settings);
            if (activity.btnExoSettings != null) {
                activity.btnExoSettings.setVisibility(View.VISIBLE);
                AnimeThemeManager.applyBackgroundPreservingPadding(
                        activity.btnExoSettings, AnimeThemeManager.createExoButtonDrawable(activity, false));
                activity.btnExoSettings.setOnClickListener(v -> {
                    HapticHelper.performClick(v);
                    activity.dialogsHelper.showPlayerUnifiedSettingsDialog();
                });
            }

            // 8. Fullscreen / Aspect Ratio (sembunyikan di TV agar D-pad tidak memicu zoom; rasio tetap ada di Quick Settings)
            activity.btnExoFullscreen = activity.playerView.findViewById(androidx.media3.ui.R.id.exo_fullscreen);
            if (activity.btnExoFullscreen != null) {
                if (PlayerKeys.isTv()) {
                    activity.btnExoFullscreen.setVisibility(View.GONE);
                    activity.btnExoFullscreen.setFocusable(false);
                } else {
                    activity.btnExoFullscreen.setVisibility(View.VISIBLE);
                    AnimeThemeManager.applyBackgroundPreservingPadding(
                            activity.btnExoFullscreen, AnimeThemeManager.createExoButtonDrawable(activity, false));
                    activity.btnExoFullscreen.setOnClickListener(v -> {
                        HapticHelper.performClick(v);
                        if (activity.layoutController.isLandscapeLayoutActive()) {
                            activity.cycleAspectRatio();
                        } else {
                            activity.toggleFullscreen();
                        }
                    });
                    activity.btnExoFullscreen.setOnLongClickListener(v -> {
                        HapticHelper.performClick(v);
                        if (activity.layoutController.isLandscapeLayoutActive()) {
                            activity.cycleAspectRatio();
                        } else {
                            activity.toggleFullscreen();
                        }
                        return true;
                    });
                }
            }

            View[] focusableControls = {
                    activity.btnExoPlayPause, activity.btnExoRew, activity.btnExoFfwd, activity.btnExoPrev, activity.btnExoNext,
                    activity.btnExoSub, activity.btnExoPip, activity.btnExoSettings, activity.btnExoFullscreen,
                    activity.btnPlayerBack, activity.btnSkipOpEd
            };
            for (View ctrl : focusableControls) {
                if (ctrl != null && !(PlayerKeys.isTv() && ctrl == activity.btnExoFullscreen)) {
                    ctrl.setFocusable(true);
                    TvFocusHelper.attachFocusScale(ctrl, 1.12f);
                }
            }
            if (activity.btnPlayerBack != null && activity.btnExoPlayPause != null && activity.btnExoPlayPause.getId() != View.NO_ID) {
                activity.btnPlayerBack.setNextFocusDownId(activity.btnExoPlayPause.getId());
            }
            activity.layoutController.updateControllerResponsiveLayout(
                    activity.layoutController.isLandscapeLayoutActive(), activity.isControllerVisible);
        });
    }

    void startProgressTracker() {
        stopProgressTracker();
        progressRunnable = new Runnable() {
            @Override
            public void run() {
                try {
                    if (activity.player != null && activity.player.isPlaying()) {
                        activity.aniSkipController.checkSkipTimes();
                        activity.historySyncHelper.saveCurrentPlayback(false);
                        activity.updatePortraitSeekBar();
                    }
                } catch (Throwable ignored) {}
                if (activity.isActivityRunning) {
                    progressHandler.postDelayed(this, 1000);
                }
            }
        };
        progressHandler.postDelayed(progressRunnable, 1000);
    }

    void stopProgressTracker() {
        if (progressRunnable != null) {
            progressHandler.removeCallbacks(progressRunnable);
            progressRunnable = null;
        }
    }

    void cleanup() {
        progressHandler.removeCallbacksAndMessages(null);
        progressRunnable = null;
    }
}
