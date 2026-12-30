package id.shisen.app.ui.player;

import android.app.PendingIntent;
import android.app.PictureInPictureParams;
import android.app.RemoteAction;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Rect;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.util.Rational;
import android.view.View;
import android.widget.Toast;

import java.util.ArrayList;

import id.shisen.app.R;

/** Mengelola Picture-in-Picture (PiP) dan kontrol media remote untuk PlayerActivity. */
class PlayerPipHelper {

    private static final String ACTION_PIP_CONTROL = "id.shisen.app.PIP_CONTROL";
    private static final String EXTRA_PIP_ACTION = "pip_action";
    private static final int PIP_ACTION_REWIND = 1;
    private static final int PIP_ACTION_PLAY_PAUSE = 2;
    private static final int PIP_ACTION_FORWARD = 3;

    private final PlayerActivity activity;
    private BroadcastReceiver pipReceiver;
    private boolean pipReceiverRegistered = false;

    PlayerPipHelper(PlayerActivity activity) {
        this.activity = activity;
    }

    boolean isPipSupported() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                && !PlayerKeys.isTv()
                && activity.getPackageManager().hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE);
    }

    void registerPipReceiver() {
        if (pipReceiver == null && isPipSupported()) {
            pipReceiver = new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    if (intent == null || !ACTION_PIP_CONTROL.equals(intent.getAction()) || activity.player == null) return;
                    int action = intent.getIntExtra(EXTRA_PIP_ACTION, 0);
                    if (action == PIP_ACTION_REWIND) {
                        activity.seekRelative(-10000);
                    } else if (action == PIP_ACTION_PLAY_PAUSE) {
                        if (activity.player.isPlaying()) {
                            activity.player.pause();
                        } else {
                            activity.player.play();
                        }
                        updatePipParams();
                    } else if (action == PIP_ACTION_FORWARD) {
                        activity.seekRelative(10000);
                    }
                }
            };
            IntentFilter filter = new IntentFilter(ACTION_PIP_CONTROL);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                activity.registerReceiver(pipReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
            } else {
                activity.registerReceiver(pipReceiver, filter);
            }
            pipReceiverRegistered = true;
        }
    }

    void unregisterPipReceiver() {
        if (pipReceiverRegistered && pipReceiver != null) {
            try {
                activity.unregisterReceiver(pipReceiver);
            } catch (Throwable ignored) {}
            pipReceiverRegistered = false;
            pipReceiver = null;
        }
    }

    PictureInPictureParams buildPipParams() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null;

        PictureInPictureParams.Builder builder = new PictureInPictureParams.Builder();

        // 1. Native Video Aspect Ratio
        Rational rational = new Rational(16, 9);
        if (activity.player != null && activity.player.getVideoSize() != null
                && activity.player.getVideoSize().width > 0 && activity.player.getVideoSize().height > 0) {
            int w = activity.player.getVideoSize().width;
            int h = activity.player.getVideoSize().height;
            float ratio = (float) w / (float) h;
            if (ratio >= 0.418410f && ratio <= 2.39f) {
                rational = new Rational(w, h);
            }
        }
        builder.setAspectRatio(rational);

        // 2. Source Rect Hint
        if (activity.playerView != null) {
            Rect sourceRect = new Rect();
            activity.playerView.getGlobalVisibleRect(sourceRect);
            if (!sourceRect.isEmpty()) {
                builder.setSourceRectHint(sourceRect);
            }
        }

        // 3. Android 12+ (API 31) Auto-Enter and Seamless Resize
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(activity.player != null && activity.player.isPlaying());
            builder.setSeamlessResizeEnabled(true);
        }

        // 4. Remote Actions
        ArrayList<RemoteAction> actions = new ArrayList<>();
        int pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT
                | (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ? PendingIntent.FLAG_IMMUTABLE : 0);

        Intent rewindIntent = new Intent(ACTION_PIP_CONTROL).putExtra(EXTRA_PIP_ACTION, PIP_ACTION_REWIND);
        rewindIntent.setPackage(activity.getPackageName());
        PendingIntent rewindPendingIntent = PendingIntent.getBroadcast(activity, PIP_ACTION_REWIND, rewindIntent, pendingFlags);
        Icon rewindIcon = Icon.createWithResource(activity, R.drawable.ic_replay_10);
        actions.add(new RemoteAction(rewindIcon, "Mundur 10d", "Mundur 10 detik", rewindPendingIntent));

        boolean isPlaying = (activity.player != null && activity.player.isPlaying());
        Intent playPauseIntent = new Intent(ACTION_PIP_CONTROL).putExtra(EXTRA_PIP_ACTION, PIP_ACTION_PLAY_PAUSE);
        playPauseIntent.setPackage(activity.getPackageName());
        PendingIntent playPausePendingIntent = PendingIntent.getBroadcast(activity, PIP_ACTION_PLAY_PAUSE, playPauseIntent, pendingFlags);
        Icon playPauseIcon = Icon.createWithResource(activity, isPlaying ? R.drawable.ic_pause : R.drawable.ic_play);
        actions.add(new RemoteAction(playPauseIcon, isPlaying ? "Jeda" : "Putar", isPlaying ? "Jeda video" : "Putar video", playPausePendingIntent));

        Intent forwardIntent = new Intent(ACTION_PIP_CONTROL).putExtra(EXTRA_PIP_ACTION, PIP_ACTION_FORWARD);
        forwardIntent.setPackage(activity.getPackageName());
        PendingIntent forwardPendingIntent = PendingIntent.getBroadcast(activity, PIP_ACTION_FORWARD, forwardIntent, pendingFlags);
        Icon forwardIcon = Icon.createWithResource(activity, R.drawable.ic_forward_10);
        actions.add(new RemoteAction(forwardIcon, "Maju 10d", "Maju 10 detik", forwardPendingIntent));

        builder.setActions(actions);
        return builder.build();
    }

    void updatePipParams() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && isPipSupported()) {
            try {
                PictureInPictureParams params = buildPipParams();
                if (params != null) {
                    activity.setPictureInPictureParams(params);
                }
            } catch (Throwable ignored) {}
        }
    }

    void enterPipMode() {
        if (!isPipSupported() || activity.player == null) return;

        // Safety Screen Lock MUTLAK TIDAK DIBERLAKUKAN di PiP!
        if (activity.gestureController.isScreenLocked()) {
            activity.gestureController.unlockScreen(false);
        }
        if (activity.layoutSafetyUnlock != null) {
            activity.layoutSafetyUnlock.setVisibility(View.GONE);
        }

        if (activity.playerView != null) {
            activity.playerView.hideController();
        }
        activity.controlsHelper.hideTopBar(false);
        if (activity.layoutPortraitBottom != null) activity.layoutPortraitBottom.setVisibility(View.GONE);
        if (activity.btnScreenLock != null) activity.btnScreenLock.setVisibility(View.GONE);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                PictureInPictureParams params = buildPipParams();
                if (params != null) {
                    activity.enterPictureInPictureMode(params);
                }
            } catch (Throwable t) {
                Toast.makeText(activity, activity.getString(R.string.player_toast_pip_failed, t.getMessage()), Toast.LENGTH_SHORT).show();
            }
        }
    }
}
