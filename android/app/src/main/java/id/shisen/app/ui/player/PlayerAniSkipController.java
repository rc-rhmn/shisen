package id.shisen.app.ui.player;

import android.view.View;
import android.widget.Toast;

import java.util.concurrent.atomic.AtomicInteger;

import id.shisen.app.R;
import id.shisen.app.data.model.Episode;
import id.shisen.app.data.model.StreamSource;
import id.shisen.app.data.service.AniSkipClient;
import id.shisen.app.util.AppSettings;
import id.shisen.app.util.HapticHelper;

/** Mengelola pengambilan data AniSkip, pelacakan segmen intro/outro, serta tampil/klik/auto-skip btnSkipOpEd. */
class PlayerAniSkipController {

    private final PlayerActivity activity;
    private final AtomicInteger loadSeq = new AtomicInteger(0);
    private volatile AniSkipClient.SkipResult currentSkipTimes;
    private boolean hasAutoSkippedIntro = false;
    private boolean hasAutoSkippedOutro = false;

    PlayerAniSkipController(PlayerActivity activity) {
        this.activity = activity;
    }

    void setupClickListener() {
        if (activity.btnSkipOpEd == null) return;
        activity.btnSkipOpEd.setOnClickListener(v -> {
            HapticHelper.performClick(v);
            if (activity.player == null || currentSkipTimes == null) return;
            long posSec = activity.player.getCurrentPosition() / 1000;
            if (currentSkipTimes.intro != null && posSec >= currentSkipTimes.intro.startTime && posSec < currentSkipTimes.intro.endTime) {
                hasAutoSkippedIntro = true;
                activity.player.seekTo((long) (currentSkipTimes.intro.endTime * 1000) + 200);
            } else if (currentSkipTimes.outro != null && posSec >= currentSkipTimes.outro.startTime && posSec < currentSkipTimes.outro.endTime) {
                hasAutoSkippedOutro = true;
                activity.player.seekTo((long) (currentSkipTimes.outro.endTime * 1000) + 200);
            }
            hideSkipButtonSafely();
        });
    }

    void resetForNewEpisode() {
        loadSeq.incrementAndGet();
        if (activity.btnSkipOpEd != null) {
            activity.btnSkipOpEd.setVisibility(View.GONE);
        }
        currentSkipTimes = null;
        hasAutoSkippedIntro = false;
        hasAutoSkippedOutro = false;
    }

    void loadSkipTimes(StreamSource source, Episode ep, boolean isOfflinePlayback, boolean isTokuplay) {
        if (source != null && source.skipTimes != null) {
            currentSkipTimes = source.skipTimes;
        } else {
            currentSkipTimes = null;
        }
        if (activity.audioSyncEngine != null) {
            activity.audioSyncEngine.setMaskedIntervals(currentSkipTimes);
        }

        // Fetch AniSkip only when streaming anime online (bypass untuk Tokuplay)
        final int seq = loadSeq.incrementAndGet();
        if (!isOfflinePlayback && !isTokuplay && activity.anime != null && activity.anime.idMal > 0 && ep != null) {
            AniSkipClient.getSkipTimes(activity.anime.idMal, ep.number, 1420, new AniSkipClient.Callback() {
                @Override
                public void onSuccess(AniSkipClient.SkipResult result) {
                    if (loadSeq.get() != seq) return;
                    if (result != null && (result.intro != null || result.outro != null)) {
                        currentSkipTimes = result;
                        if (activity.audioSyncEngine != null) {
                            activity.audioSyncEngine.setMaskedIntervals(result);
                        }
                    }
                }

                @Override
                public void onError(Throwable t) {}
            });
        }
    }

    void checkSkipTimes() {
        if (activity.player == null || currentSkipTimes == null) return;
        long posSec = activity.player.getCurrentPosition() / 1000;

        boolean autoSkip = AppSettings.isAutoSkipEnabled(activity);

        if (currentSkipTimes.intro != null && posSec >= currentSkipTimes.intro.startTime && posSec < currentSkipTimes.intro.endTime) {
            if (autoSkip) {
                if (!hasAutoSkippedIntro) {
                    hasAutoSkippedIntro = true;
                    activity.player.seekTo((long) (currentSkipTimes.intro.endTime * 1000) + 200);
                    Toast.makeText(activity, R.string.player_toast_auto_op, Toast.LENGTH_SHORT).show();
                }
                hideSkipButtonSafely();
            } else if (activity.btnSkipOpEd != null) {
                activity.btnSkipOpEd.setText(activity.getString(R.string.player_skip_op));
                activity.btnSkipOpEd.setVisibility(View.VISIBLE);
            }
        } else if (currentSkipTimes.outro != null && posSec >= currentSkipTimes.outro.startTime && posSec < currentSkipTimes.outro.endTime) {
            if (autoSkip) {
                if (!hasAutoSkippedOutro) {
                    hasAutoSkippedOutro = true;
                    activity.player.seekTo((long) (currentSkipTimes.outro.endTime * 1000) + 200);
                    Toast.makeText(activity, R.string.player_toast_auto_ed, Toast.LENGTH_SHORT).show();
                }
                hideSkipButtonSafely();
            } else if (activity.btnSkipOpEd != null) {
                activity.btnSkipOpEd.setText(activity.getString(R.string.player_skip_ed));
                activity.btnSkipOpEd.setVisibility(View.VISIBLE);
            }
        } else {
            hideSkipButtonSafely();
        }
    }

    void hideSkipButtonSafely() {
        if (activity.btnSkipOpEd == null) return;
        boolean hadFocus = activity.btnSkipOpEd.hasFocus();
        activity.btnSkipOpEd.setVisibility(View.GONE);
        if (hadFocus && PlayerKeys.isTv()) {
            if (activity.isControllerVisible() && activity.btnExoPlayPause != null) {
                activity.btnExoPlayPause.requestFocus();
            } else if (activity.playerView != null) {
                activity.playerView.requestFocus();
            }
        }
    }

    boolean performSkipIfVisible() {
        if (activity.btnSkipOpEd != null && activity.btnSkipOpEd.getVisibility() == View.VISIBLE) {
            activity.btnSkipOpEd.performClick();
            return true;
        }
        return false;
    }
}
