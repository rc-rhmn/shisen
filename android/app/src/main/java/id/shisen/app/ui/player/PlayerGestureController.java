package id.shisen.app.ui.player;

import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.WindowManager;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.media3.common.PlaybackParameters;
import androidx.media3.ui.AspectRatioFrameLayout;

import id.shisen.app.R;
import id.shisen.app.util.HapticHelper;

/** Mengelola gestur sentuh player (tap, seek, brightness/volume swipe, hold 2x/rewind, pinch zoom) dan kunci layar. */
class PlayerGestureController {

    private final PlayerActivity activity;

    private GestureDetector gestureDetector;
    private ScaleGestureDetector scaleGestureDetector;
    private boolean isHoldingSpeed = false;
    private boolean isHoldingRewind = false;
    private int activeGestureZone = 0; // 0=none, 1=brightness, 2=volume
    private float currentVolumeFraction = -1f;
    private float currentBrightness = -1f;
    private int lastHapticStep = -1;
    private boolean isScreenLocked = false;

    private final Handler gestureHandler = new Handler(Looper.getMainLooper());
    private final Handler autoHideHandler = new Handler(Looper.getMainLooper());
    private final Runnable hideSafetyUnlockRunnable = this::hideSafetyUnlockPill;
    private final Runnable holdRewindRunnable = new Runnable() {
        @Override
        public void run() {
            if (!isHoldingRewind || activity.player == null) return;
            long curPos = activity.player.getCurrentPosition();
            long newPos = Math.max(0, curPos - 2000);
            activity.player.seekTo(newPos);
            HapticHelper.performTick(activity.playerView);
            if (isHoldingRewind) {
                gestureHandler.postDelayed(this, 250);
            }
        }
    };

    PlayerGestureController(PlayerActivity activity) {
        this.activity = activity;
    }

    boolean isScreenLocked() {
        return isScreenLocked;
    }

    void resetScreenLockedFlag() {
        isScreenLocked = false;
    }

    void cleanup() {
        autoHideHandler.removeCallbacksAndMessages(null);
        gestureHandler.removeCallbacksAndMessages(null);
        activity.mainHandler.removeCallbacks(hideSafetyUnlockRunnable);
    }

    private void startHoldingSpeed() {
        if (activity.player == null || isHoldingSpeed || isHoldingRewind) return;
        isHoldingSpeed = true;
        activity.player.setPlaybackParameters(new PlaybackParameters(2.0f));
        if (activity.tvHoldSpeedIcon != null) activity.tvHoldSpeedIcon.setText("⚡");
        if (activity.tvHoldSpeedText != null) activity.tvHoldSpeedText.setText(R.string.player_fast_forward);
        activity.hudHoldSpeed.setVisibility(View.VISIBLE);
        HapticHelper.performTick(activity.playerView);
    }

    private void stopHoldingSpeed() {
        if (!isHoldingSpeed) return;
        isHoldingSpeed = false;
        if (activity.player != null) {
            activity.player.setPlaybackParameters(new PlaybackParameters(activity.currentSpeed));
        }
        activity.hudHoldSpeed.setVisibility(View.GONE);
    }

    private void startHoldingRewind() {
        if (activity.player == null || isHoldingRewind || isHoldingSpeed) return;
        isHoldingRewind = true;
        if (activity.tvHoldSpeedIcon != null) activity.tvHoldSpeedIcon.setText("⏪");
        if (activity.tvHoldSpeedText != null) activity.tvHoldSpeedText.setText(R.string.player_rewind);
        activity.hudHoldSpeed.setVisibility(View.VISIBLE);
        HapticHelper.performTick(activity.playerView);
        gestureHandler.post(holdRewindRunnable);
    }

    private void stopHoldingRewind() {
        if (!isHoldingRewind) return;
        isHoldingRewind = false;
        gestureHandler.removeCallbacks(holdRewindRunnable);
        activity.hudHoldSpeed.setVisibility(View.GONE);
    }

    void setupGestureControls() {
        gestureDetector = new GestureDetector(activity, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(@NonNull MotionEvent e) {
                return true;
            }

            @Override
            public boolean onSingleTapConfirmed(MotionEvent e) {
                if (isScreenLocked) return false;
                boolean isControlsShowing = (activity.layoutTopBar != null && activity.layoutTopBar.getVisibility() == View.VISIBLE)
                        || (activity.playerView != null && activity.playerView.isControllerFullyVisible());
                if (isControlsShowing) {
                    if (activity.playerView != null) activity.playerView.hideController();
                    activity.controlsHelper.hideTopBar(false);
                } else {
                    if (activity.playerView != null) activity.playerView.showController();
                    if (activity.layoutController.isLandscapeLayoutActive()) {
                        activity.controlsHelper.showTopBar(false, true);
                    }
                }
                return true;
            }

            @Override
            public boolean onDoubleTap(@NonNull MotionEvent e) {
                if (activity.player == null || isScreenLocked || activity.playerView == null) return false;
                int width = activity.playerView.getWidth();
                if (width <= 0) return false;
                float x = e.getX();

                if (x < width * 0.35f) {
                    activity.seekRelative(-10000);
                    showRippleFeedback(activity.tvRippleLeft);
                } else if (x > width * 0.65f) {
                    activity.seekRelative(10000);
                    showRippleFeedback(activity.tvRippleRight);
                } else {
                    if (activity.player.isPlaying()) {
                        activity.player.pause();
                    } else {
                        activity.player.play();
                    }
                }
                HapticHelper.performTick(activity.playerView);
                return true;
            }

            @Override
            public void onLongPress(@NonNull MotionEvent e) {
                if (activity.player == null || isScreenLocked || activeGestureZone != 0 || activity.playerView == null) return;
                int width = activity.playerView.getWidth();
                if (width <= 0) return;
                float x = e.getX();

                if (x >= width * 0.5f) {
                    startHoldingSpeed();
                } else {
                    startHoldingRewind();
                }
            }

            @Override
            public boolean onScroll(MotionEvent e1, @NonNull MotionEvent e2, float distanceX, float distanceY) {
                if (isScreenLocked || isHoldingSpeed || isHoldingRewind || e1 == null || e2 == null || activity.playerView == null) return false;

                float viewHeight = activity.playerView.getHeight();
                float viewWidth = activity.playerView.getWidth();
                if (viewHeight <= 0 || viewWidth <= 0) return false;

                // Exclusion zones: cegah swipe saat menyentuh status bar atau navigation bar
                boolean isLandscape = activity.layoutController.isLandscapeLayoutActive();
                float topExclusion = isLandscape ? Math.max(activity.layoutController.dpToPx(50), viewHeight * 0.12f) : activity.layoutController.dpToPx(24);
                float bottomExclusion = viewHeight - (isLandscape ? Math.max(activity.layoutController.dpToPx(40), viewHeight * 0.10f) : activity.layoutController.dpToPx(24));
                if (e1.getY() < topExclusion || e1.getY() > bottomExclusion) {
                    return false;
                }

                // Disambiguasi awal dan penguncian zona (Edge zoning: kiri 35% kecerahan, kanan 35% volume, tengah 30% deadzone)
                if (activeGestureZone == 0) {
                    float totalDeltaY = Math.abs(e1.getY() - e2.getY());
                    float totalDeltaX = Math.abs(e1.getX() - e2.getX());
                    if (totalDeltaY < activity.layoutController.dpToPx(12) || totalDeltaY <= totalDeltaX * 1.2f) {
                        return false;
                    }
                    if (e1.getX() <= viewWidth * 0.35f) {
                        activeGestureZone = 1;
                    } else if (e1.getX() >= viewWidth * 0.65f) {
                        activeGestureZone = 2;
                    } else {
                        return false;
                    }
                }

                if (activeGestureZone == 1) {
                    handleBrightnessSwipe(distanceY / viewHeight);
                    return true;
                } else if (activeGestureZone == 2) {
                    handleVolumeSwipe(distanceY / viewHeight);
                    return true;
                }
                return false;
            }
        });

        scaleGestureDetector = new ScaleGestureDetector(activity, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(ScaleGestureDetector detector) {
                if (isScreenLocked || activity.playerView == null || !activity.layoutController.isLandscapeLayoutActive()) return false;
                float factor = detector.getScaleFactor();
                if (factor > 1.08f && activity.currentResizeMode != AspectRatioFrameLayout.RESIZE_MODE_ZOOM) {
                    activity.currentResizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM;
                    activity.playerView.setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_ZOOM);
                    activity.btnAspect.setText(R.string.player_zoom);
                    showOsd("⛶", 100);
                    HapticHelper.performClick(activity.playerView);
                    return true;
                } else if (factor < 0.92f && activity.currentResizeMode != AspectRatioFrameLayout.RESIZE_MODE_FIT) {
                    activity.currentResizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT;
                    activity.playerView.setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_FIT);
                    activity.btnAspect.setText(R.string.player_fit);
                    showOsd("⛶", 0);
                    HapticHelper.performClick(activity.playerView);
                    return true;
                }
                return false;
            }
        });

        activity.playerView.setOnTouchListener((v, event) -> {
            if (isScreenLocked) {
                if (event.getAction() == MotionEvent.ACTION_DOWN) {
                    showSafetyUnlockPill();
                }
                return true;
            }

            if (scaleGestureDetector != null && event.getPointerCount() > 1) {
                scaleGestureDetector.onTouchEvent(event);
                activeGestureZone = 0;
                return true;
            }

            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                activeGestureZone = 0;
                if (activity.audioManager != null) {
                    int maxVol = activity.audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
                    int curVol = activity.audioManager.getStreamVolume(AudioManager.STREAM_MUSIC);
                    currentVolumeFraction = maxVol > 0 ? ((float) curVol / (float) maxVol) : 0f;
                }
                WindowManager.LayoutParams lp = activity.getWindow().getAttributes();
                currentBrightness = lp.screenBrightness < 0 ? 0.5f : lp.screenBrightness;
                lastHapticStep = (int) (currentBrightness * 100) / 5;
            } else if (event.getAction() == MotionEvent.ACTION_UP || event.getAction() == MotionEvent.ACTION_CANCEL) {
                currentVolumeFraction = -1f;
                activeGestureZone = 0;
                if (isHoldingSpeed) {
                    stopHoldingSpeed();
                }
                if (isHoldingRewind) {
                    stopHoldingRewind();
                }
            }

            boolean handled = gestureDetector.onTouchEvent(event);
            return handled || activeGestureZone != 0 || isHoldingSpeed || isHoldingRewind;
        });
    }

    private void handleBrightnessSwipe(float deltaFraction) {
        if (currentBrightness < 0) {
            WindowManager.LayoutParams lp = activity.getWindow().getAttributes();
            currentBrightness = lp.screenBrightness < 0 ? 0.5f : lp.screenBrightness;
        }
        currentBrightness = Math.max(0.01f, Math.min(1.0f, currentBrightness + deltaFraction * 1.5f));
        WindowManager.LayoutParams lp = activity.getWindow().getAttributes();
        lp.screenBrightness = currentBrightness;
        activity.getWindow().setAttributes(lp);

        int percent = Math.round(currentBrightness * 100);
        int step = percent / 5;
        if (step != lastHapticStep) {
            lastHapticStep = step;
            HapticHelper.performTick(activity.playerView);
        }
        showOsd("☀", percent);
    }

    private void handleVolumeSwipe(float deltaFraction) {
        if (activity.audioManager == null) return;
        int maxVol = activity.audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        if (maxVol <= 0) return;

        if (currentVolumeFraction < 0) {
            int curVol = activity.audioManager.getStreamVolume(AudioManager.STREAM_MUSIC);
            currentVolumeFraction = (float) curVol / (float) maxVol;
        }

        currentVolumeFraction = Math.max(0f, Math.min(1.0f, currentVolumeFraction + deltaFraction * 1.5f));
        int targetVol = Math.round(currentVolumeFraction * maxVol);
        int curVol = activity.audioManager.getStreamVolume(AudioManager.STREAM_MUSIC);
        if (targetVol != curVol) {
            activity.audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0);
            HapticHelper.performTick(activity.playerView);
        }

        int percent = Math.round(currentVolumeFraction * 100);
        int step = percent / 5;
        if (step != lastHapticStep) {
            lastHapticStep = step;
            HapticHelper.performTick(activity.playerView);
        }
        String icon = targetVol == 0 ? "🔇" : (percent < 50 ? "🔉" : "🔊");
        showOsd(icon, percent);
    }

    private void showOsd(String icon, int percent) {
        activity.tvOsdIcon.setText(icon);
        activity.pbOsdBar.setProgress(percent);
        activity.tvOsdVal.setText(percent + "%");
        activity.hudOsd.bringToFront();
        if (activity.hudOsd.getVisibility() != View.VISIBLE) {
            activity.hudOsd.setAlpha(0f);
            activity.hudOsd.setVisibility(View.VISIBLE);
            activity.hudOsd.animate().alpha(1f).setDuration(120).start();
        } else {
            activity.hudOsd.animate().cancel();
            activity.hudOsd.setAlpha(1f);
        }

        autoHideHandler.removeCallbacksAndMessages(null);
        autoHideHandler.postDelayed(() -> {
            if (activity.hudOsd != null && activity.hudOsd.getVisibility() == View.VISIBLE) {
                activity.hudOsd.animate().alpha(0f).setDuration(180)
                        .withEndAction(() -> activity.hudOsd.setVisibility(View.GONE)).start();
            }
        }, 1200);
    }

    void showRippleFeedback(View rippleView) {
        rippleView.setVisibility(View.VISIBLE);
        rippleView.setAlpha(1.0f);
        rippleView.animate().alpha(0.0f).setDuration(500)
                .withEndAction(() -> rippleView.setVisibility(View.GONE)).start();
    }

    void showSafetyUnlockPill() {
        if (activity.layoutSafetyUnlock == null) return;
        activity.mainHandler.removeCallbacks(hideSafetyUnlockRunnable);
        activity.layoutSafetyUnlock.setVisibility(View.VISIBLE);
        activity.layoutSafetyUnlock.setAlpha(1.0f);
        activity.mainHandler.postDelayed(hideSafetyUnlockRunnable, 3500);
    }

    private void hideSafetyUnlockPill() {
        if (activity.layoutSafetyUnlock == null || activity.layoutSafetyUnlock.getVisibility() != View.VISIBLE) return;
        activity.layoutSafetyUnlock.animate()
                .alpha(0f)
                .setDuration(250)
                .withEndAction(() -> {
                    if (activity.layoutSafetyUnlock != null) activity.layoutSafetyUnlock.setVisibility(View.GONE);
                })
                .start();
    }

    private void lockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && activity.isInPictureInPictureMode()) {
            return;
        }
        if (!activity.layoutController.isLandscapeLayoutActive()) {
            Toast.makeText(activity, R.string.player_toast_lock_fullscreen_only, Toast.LENGTH_SHORT).show();
            return;
        }
        isScreenLocked = true;
        if (activity.btnScreenLock != null) {
            activity.btnScreenLock.setImageResource(R.drawable.ic_lock);
            activity.btnScreenLock.setVisibility(View.GONE);
        }
        if (activity.playerView != null) {
            activity.playerView.hideController();
            activity.playerView.setUseController(false);
        }
        activity.controlsHelper.hideTopBar(false);
        if (activity.btnSkipOpEd != null) activity.btnSkipOpEd.setVisibility(View.GONE);
        showSafetyUnlockPill();
        HapticHelper.performClick(activity.layoutSafetyUnlock != null ? activity.layoutSafetyUnlock : activity.playerView);
        Toast.makeText(activity, R.string.player_toast_screen_locked, Toast.LENGTH_SHORT).show();
    }

    void unlockScreen(boolean showFeedback) {
        if (!isScreenLocked) return;
        isScreenLocked = false;
        activity.mainHandler.removeCallbacks(hideSafetyUnlockRunnable);
        if (activity.layoutSafetyUnlock != null) {
            activity.layoutSafetyUnlock.setVisibility(View.GONE);
        }
        if (activity.btnScreenLock != null) {
            activity.btnScreenLock.setImageResource(R.drawable.ic_lock_open);
            boolean isLandscape = activity.layoutController.isLandscapeLayoutActive();
            boolean isInPip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && activity.isInPictureInPictureMode();
            activity.btnScreenLock.setVisibility(isLandscape && !isInPip ? View.VISIBLE : View.GONE);
        }
        if (activity.playerView != null) {
            activity.playerView.setUseController(true);
            activity.playerView.showController();
        }
        if (activity.layoutController.isLandscapeLayoutActive()) {
            activity.controlsHelper.showTopBar(false, true);
        }
        if (showFeedback) {
            HapticHelper.performClick(activity.layoutSafetyUnlock != null ? activity.layoutSafetyUnlock : activity.playerView);
            Toast.makeText(activity, R.string.player_toast_screen_unlocked, Toast.LENGTH_SHORT).show();
        }
    }

    void toggleScreenLock() {
        if (isScreenLocked) {
            unlockScreen(true);
        } else {
            lockScreen();
        }
    }
}
