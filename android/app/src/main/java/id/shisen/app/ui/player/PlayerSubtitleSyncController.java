package id.shisen.app.ui.player;

import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Toast;

import androidx.media3.common.Player;

import java.util.List;

import id.shisen.app.R;
import id.shisen.app.data.subtitle.SubtitleCue;
import id.shisen.app.data.subtitle.SubtitleManager;
import id.shisen.app.util.AppSettings;

/** Mengelola loop tampilan subtitle, listener SubtitleManager, dan sinkronisasi audio-speech subtitle. */
class PlayerSubtitleSyncController {

    private final PlayerActivity activity;
    private final Handler subtitleHandler = new Handler(Looper.getMainLooper());
    private Runnable pendingSubLoadRunnable;

    private final Runnable subtitleSyncRunnable = new Runnable() {
        @Override
        public void run() {
            try {
                if (activity.player != null && activity.subtitleManager != null) {
                    int pbState = activity.player.getPlaybackState();
                    boolean playerActive = pbState != Player.STATE_IDLE && pbState != Player.STATE_ENDED;
                    if (playerActive && activity.subtitleManager.isSubEnabled()) {
                        String text = activity.subtitleManager.getCurrentText(activity.player.getCurrentPosition());
                        if (text != null && !text.isEmpty()) {
                            boolean textChanged = !text.equals(activity.tvSubtitles.getText().toString());
                            if (textChanged) {
                                activity.tvSubtitles.setText(text);
                            }
                            boolean becameVisible = activity.tvSubtitles.getVisibility() != View.VISIBLE;
                            if (becameVisible) {
                                activity.tvSubtitles.setVisibility(View.VISIBLE);
                                activity.tvSubtitles.bringToFront();
                                if (activity.layoutTopBar != null && activity.layoutTopBar.getVisibility() == View.VISIBLE) {
                                    activity.layoutTopBar.bringToFront();
                                }
                            }
                            if (textChanged || becameVisible) {
                                activity.tvSubtitles.requestLayout();
                                activity.tvSubtitles.invalidate();
                            }
                        } else {
                            clearSubtitleTextView();
                        }
                    } else {
                        clearSubtitleTextView();
                    }
                }
            } catch (Throwable ignored) {}
            if (activity.isActivityRunning) {
                subtitleHandler.postDelayed(this, 50);
            }
        }
    };

    PlayerSubtitleSyncController(PlayerActivity activity) {
        this.activity = activity;
    }

    private void clearSubtitleTextView() {
        if (activity.tvSubtitles == null) return;
        if (activity.tvSubtitles.getText().length() > 0) activity.tvSubtitles.setText("");
        if (activity.tvSubtitles.getVisibility() != View.GONE) {
            activity.tvSubtitles.setVisibility(View.GONE);
        }
    }

    void setupSubtitleManager() {
        activity.subtitleManager.setListener(new SubtitleManager.SubtitleStateListener() {
            @Override
            public void onSubtitleLoaded(String label, int count) {
                activity.runOnUiThread(() -> {
                    if (activity.isFinishing() || activity.isDestroyed()
                            || activity.subtitleManager == null || !activity.subtitleManager.isSubEnabled()) return;
                    activity.tvSubStatus.setText(activity.getString(R.string.player_sub_status_lines, label, count));
                    String activeLang = activity.subtitleManager.getActiveLanguage();
                    String shortLabel = "id".equalsIgnoreCase(activeLang) ? "Sub: ID"
                            : ("en".equalsIgnoreCase(activeLang) ? "Sub: EN" : "Sub: ON");
                    activity.btnPortraitSub.setText(shortLabel);
                    activity.btnPortraitSub.setAlpha(1.0f);
                    activity.enforceExoSubButtonReady();
                    updateAudioSyncForLoadedSubtitles();
                });
            }

            @Override
            public void onSubtitleLoading(String message) {
                activity.runOnUiThread(() -> {
                    if (activity.isFinishing() || activity.isDestroyed()
                            || activity.subtitleManager == null || !activity.subtitleManager.isSubEnabled()) return;
                    activity.tvSubStatus.setText("Subtitle: " + message);
                    activity.enforceExoSubButtonReady();
                });
            }

            @Override
            public void onSubtitleError(String error) {
                activity.runOnUiThread(() -> {
                    if (activity.isFinishing() || activity.isDestroyed()
                            || activity.subtitleManager == null || !activity.subtitleManager.isSubEnabled()) return;
                    activity.tvSubStatus.setText("Sub: " + error);
                    activity.enforceExoSubButtonReady();
                });
            }

            @Override
            public void onSubtitleStatusToast(String message) {
                activity.runOnUiThread(() -> {
                    if (activity.isFinishing() || activity.isDestroyed() || message == null || message.isEmpty()) return;
                    Toast.makeText(activity, message, Toast.LENGTH_SHORT).show();
                });
            }
        });
    }

    void updateAudioSyncForLoadedSubtitles() {
        if (activity.audioSyncEngine == null || activity.subtitleManager == null) return;
        List<SubtitleCue> snapshot = activity.subtitleManager.getActiveCuesSnapshot();
        activity.audioSyncEngine.setSubtitleTimeline(snapshot, activity.subtitleManager.getSubtitleRateScale());
        boolean autoWanted = !snapshot.isEmpty()
                && activity.subtitleManager.isSubEnabled()
                && AppSettings.isSubtitleAutoSyncEnabled(activity)
                && !activity.manualSyncOverride
                && (activity.isCurrentRawProvider() || activity.subtitleManager.isUnalignedExternalSource());
        activity.audioSyncEngine.setActive(autoWanted);
        activity.dialogsHelper.refreshSyncDialogLiveState();
    }

    void clearForNewEpisode() {
        if (pendingSubLoadRunnable != null) {
            subtitleHandler.removeCallbacks(pendingSubLoadRunnable);
            pendingSubLoadRunnable = null;
        }
        activity.subtitleManager.clearCues();
        activity.manualSyncOverride = false;
        if (activity.audioSyncEngine != null) {
            activity.audioSyncEngine.resetEpisode();
            activity.audioSyncEngine.setMaskedIntervals(null);
            activity.audioSyncEngine.setActive(false);
        }
        clearSubtitleTextView();
    }

    void scheduleDelayedSubtitleLoad(Runnable task, long delayMs) {
        if (pendingSubLoadRunnable != null) {
            subtitleHandler.removeCallbacks(pendingSubLoadRunnable);
        }
        pendingSubLoadRunnable = task;
        subtitleHandler.postDelayed(pendingSubLoadRunnable, delayMs);
    }

    void startSyncLoop() {
        subtitleHandler.removeCallbacks(subtitleSyncRunnable);
        subtitleHandler.post(subtitleSyncRunnable);
    }

    void stopSyncLoop() {
        subtitleHandler.removeCallbacks(subtitleSyncRunnable);
    }

    void cleanup() {
        subtitleHandler.removeCallbacksAndMessages(null);
        pendingSubLoadRunnable = null;
        if (activity.subtitleManager != null) {
            activity.subtitleManager.setListener(null);
        }
    }
}
