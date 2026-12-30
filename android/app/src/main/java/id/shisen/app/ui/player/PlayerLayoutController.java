package id.shisen.app.ui.player;

import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;

import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.media3.common.C;
import androidx.media3.ui.AspectRatioFrameLayout;

import com.google.android.material.button.MaterialButton;

import id.shisen.app.R;
import id.shisen.app.ui.detail.DetailActivity;
import id.shisen.app.util.AnimeThemeManager;
import id.shisen.app.util.AppSettings;

/** Mengelola tata letak responsif (portrait/landscape/TV), window insets, resize mode, dan gaya subtitle. */
class PlayerLayoutController {

    private final PlayerActivity activity;

    private int portraitTopInset = 0;
    private int landscapeInsetLeft = 0;
    private int landscapeInsetRight = 0;
    private int landscapeInsetBottom = 0;
    private String lastAppliedSubtitleBg = null;

    PlayerLayoutController(PlayerActivity activity) {
        this.activity = activity;
    }

    int getPortraitTopInset() {
        return portraitTopInset;
    }

    float dpToPx(float dp) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, activity.getResources().getDisplayMetrics());
    }

    boolean isLandscapeLayoutActive() {
        if (PlayerKeys.isTv()) return true;
        int orientation = activity.lastAppliedOrientation != Configuration.ORIENTATION_UNDEFINED
                ? activity.lastAppliedOrientation
                : activity.getResources().getConfiguration().orientation;
        return orientation == Configuration.ORIENTATION_LANDSCAPE;
    }

    int calculatePortraitPlayerHeight(@Nullable View root) {
        android.util.DisplayMetrics dm = activity.getResources().getDisplayMetrics();
        int rootW = root != null ? root.getWidth() : 0;
        int rootH = root != null ? root.getHeight() : 0;
        return PlayerActivity.resolvePortraitPlayerHeightPx(rootW, rootH, dm.widthPixels, dm.heightPixels, (int) dpToPx(220));
    }

    private int getEffectiveResizeMode() {
        return isLandscapeLayoutActive() ? activity.currentResizeMode : AspectRatioFrameLayout.RESIZE_MODE_FIT;
    }

    /** Menetapkan resizeMode aman: selalu FIT di Portrait, mengikuti pilihan user di Landscape/TV. */
    void applyEffectiveResizeMode() {
        if (activity.player != null) {
            activity.player.setVideoScalingMode(C.VIDEO_SCALING_MODE_SCALE_TO_FIT);
        }
        if (activity.playerView != null) {
            int targetMode = getEffectiveResizeMode();
            if (activity.playerView.getResizeMode() != targetMode) {
                activity.playerView.setResizeMode(targetMode);
            }
        }
    }

    void updateBufferingLayoutPosition(boolean controllerVisible) {
        if (activity.layoutBuffering == null
                || !(activity.layoutBuffering.getLayoutParams() instanceof FrameLayout.LayoutParams)) {
            return;
        }
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) activity.layoutBuffering.getLayoutParams();
        boolean moveTop = !isLandscapeLayoutActive() && controllerVisible;
        int targetGravity = moveTop ? (Gravity.TOP | Gravity.CENTER_HORIZONTAL) : Gravity.CENTER;
        int targetTop = moveTop ? (int) dpToPx(10) : 0;
        if (lp.gravity != targetGravity || lp.topMargin != targetTop) {
            lp.gravity = targetGravity;
            lp.topMargin = targetTop;
            activity.layoutBuffering.setLayoutParams(lp);
        }
    }

    private void setViewSizeIfChanged(@Nullable View view, int widthPx, int heightPx, int marginStartPx, int marginEndPx) {
        if (view == null || !(view.getLayoutParams() instanceof ViewGroup.MarginLayoutParams)) return;
        ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) view.getLayoutParams();
        boolean changed = lp.width != widthPx || lp.height != heightPx;
        if (lp.leftMargin != marginStartPx || lp.rightMargin != marginEndPx) {
            lp.leftMargin = marginStartPx;
            lp.rightMargin = marginEndPx;
            changed = true;
        }
        if (changed) {
            lp.width = widthPx;
            lp.height = heightPx;
            view.setLayoutParams(lp);
        }
    }

    /** Menyesuaikan skala kontrol PlayerView agar tidak bertabrakan pada viewport Portrait ~202dp. */
    void updateControllerResponsiveLayout(boolean isLandscape, boolean controllerVisible) {
        if (activity.playerView != null) {
            View centerControls = activity.playerView.findViewById(androidx.media3.ui.R.id.exo_center_controls);
            if (centerControls != null) {
                if (centerControls.getLayoutParams() instanceof FrameLayout.LayoutParams) {
                    FrameLayout.LayoutParams clp = (FrameLayout.LayoutParams) centerControls.getLayoutParams();
                    if (clp.bottomMargin != 0) {
                        clp.bottomMargin = 0;
                        centerControls.setLayoutParams(clp);
                    }
                }
                // Geser visual ke atas di Portrait via translationY agar tidak memicu useMinimalMode() Media3
                float targetTransY = (isLandscape || PlayerKeys.isTv()) ? 0f : -dpToPx(14);
                if (Float.compare(centerControls.getTranslationY(), targetTransY) != 0) {
                    centerControls.setTranslationY(targetTransY);
                }
            }
            int playSize = (int) dpToPx(isLandscape ? 58 : 48);
            int rewSize = (int) dpToPx(isLandscape ? 44 : 38);
            int prevNextSize = (int) dpToPx(isLandscape ? 44 : 38);
            int actionSize = (int) dpToPx(isLandscape ? 42 : 36);
            int actionGap = (int) dpToPx(isLandscape ? 6 : 4);
            setViewSizeIfChanged(activity.btnExoPlayPause, playSize, playSize, 0, 0);
            setViewSizeIfChanged(activity.btnExoRew, rewSize, rewSize, 0, (int) dpToPx(isLandscape ? 16 : 6));
            setViewSizeIfChanged(activity.btnExoFfwd, rewSize, rewSize, (int) dpToPx(isLandscape ? 16 : 6), 0);
            setViewSizeIfChanged(activity.btnExoPrev, prevNextSize, prevNextSize, 0, (int) dpToPx(isLandscape ? 12 : 6));
            setViewSizeIfChanged(activity.btnExoNext, prevNextSize, prevNextSize, (int) dpToPx(isLandscape ? 12 : 6), 0);
            setViewSizeIfChanged(activity.btnExoSub, actionSize, actionSize, 0, actionGap);
            setViewSizeIfChanged(activity.btnExoPip, actionSize, actionSize, 0, actionGap);
            setViewSizeIfChanged(activity.btnExoSettings, actionSize, actionSize, 0, actionGap);
            setViewSizeIfChanged(activity.btnExoFullscreen, actionSize, actionSize, 0, 0);

            applyExoBottomBarInsets(isLandscape);
        }
        if (activity.hudHoldSpeed != null && activity.hudHoldSpeed.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams hlp = (ViewGroup.MarginLayoutParams) activity.hudHoldSpeed.getLayoutParams();
            int topM = (int) dpToPx(isLandscape ? 20 : 8);
            if (hlp.topMargin != topM) {
                hlp.topMargin = topM;
                activity.hudHoldSpeed.setLayoutParams(hlp);
            }
            int hPad = (int) dpToPx(isLandscape ? 18 : 12);
            int vPad = (int) dpToPx(isLandscape ? 8 : 5);
            if (activity.hudHoldSpeed.getPaddingLeft() != hPad || activity.hudHoldSpeed.getPaddingTop() != vPad) {
                activity.hudHoldSpeed.setPadding(hPad, vPad, hPad, vPad);
            }
        }
        if (activity.btnSkipOpEd != null && activity.btnSkipOpEd.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams slp = (ViewGroup.MarginLayoutParams) activity.btnSkipOpEd.getLayoutParams();
            int bottomM = PlayerKeys.isTv()
                    ? (int) dpToPx(controllerVisible ? 96 : 48)
                    : (int) dpToPx(isLandscape ? (controllerVisible ? 118 : 24) : (controllerVisible ? 82 : 16))
                            + (isLandscape ? landscapeInsetBottom : 0);
            int rightM = PlayerKeys.isTv()
                    ? (int) dpToPx(36)
                    : (int) dpToPx(16) + (isLandscape ? landscapeInsetRight : 0);
            if (slp.bottomMargin != bottomM || slp.rightMargin != rightM) {
                slp.bottomMargin = bottomM;
                slp.rightMargin = rightM;
                activity.btnSkipOpEd.setLayoutParams(slp);
            }
            float targetSp = isLandscape ? 13f : 11.5f;
            float targetTextSizePx = TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_SP,
                    targetSp,
                    activity.getResources().getDisplayMetrics()
            );
            if (Math.abs(activity.btnSkipOpEd.getTextSize() - targetTextSizePx) > 0.5f) {
                activity.btnSkipOpEd.setTextSize(TypedValue.COMPLEX_UNIT_SP, targetSp);
            }
            int targetMinH = (int) dpToPx(44);
            if (activity.btnSkipOpEd.getMinimumHeight() != targetMinH) {
                activity.btnSkipOpEd.setMinHeight(targetMinH);
            }
        }
        updateBufferingLayoutPosition(controllerVisible);
    }

    void applyExoBottomBarInsets(boolean isLandscape) {
        if (activity.playerView == null) return;
        boolean compactPortrait = !isLandscape && !PlayerKeys.isTv();
        View exoBottomBar = activity.playerView.findViewById(androidx.media3.ui.R.id.exo_bottom_bar);
        if (exoBottomBar == null) return;
        int basePadH = PlayerKeys.isTv() ? (int) dpToPx(32) : (int) dpToPx(isLandscape ? 16 : 8);
        int padLeft = isLandscape ? (basePadH + landscapeInsetLeft) : basePadH;
        int padRight = isLandscape ? (basePadH + landscapeInsetRight) : basePadH;
        int padTop = (int) dpToPx(compactPortrait ? 2 : 16);
        int basePadBottom = PlayerKeys.isTv() ? (int) dpToPx(20) : (int) dpToPx(isLandscape ? 10 : 4);
        int padBottom = isLandscape ? (basePadBottom + landscapeInsetBottom) : basePadBottom;
        if (exoBottomBar.getPaddingLeft() != padLeft || exoBottomBar.getPaddingTop() != padTop
                || exoBottomBar.getPaddingRight() != padRight || exoBottomBar.getPaddingBottom() != padBottom) {
            exoBottomBar.setPadding(padLeft, padTop, padRight, padBottom);
        }
        View bottomRow = activity.playerView.findViewById(R.id.exo_bottom_controls_row);
        if (bottomRow != null) {
            int rowMinH = (int) dpToPx(compactPortrait ? 36 : 40);
            if (bottomRow.getMinimumHeight() != rowMinH) {
                bottomRow.setMinimumHeight(rowMinH);
            }
        }
        View timeBar = activity.playerView.findViewById(androidx.media3.ui.R.id.exo_progress);
        if (timeBar != null && timeBar.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams tlp = (ViewGroup.MarginLayoutParams) timeBar.getLayoutParams();
            int targetH = (int) dpToPx(compactPortrait ? 28 : 36);
            int targetTop = (int) dpToPx(compactPortrait ? 0 : 2);
            if (tlp.height != targetH || tlp.topMargin != targetTop) {
                tlp.height = targetH;
                tlp.topMargin = targetTop;
                timeBar.setLayoutParams(tlp);
            }
        }
    }

    void setupWindowInsets() {
        View root = activity.findViewById(R.id.layout_player_root);
        if (root == null) return;
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, windowInsets) -> {
            Insets insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            if (isLandscapeLayoutActive()) {
                if (activity.layoutPortraitBottom != null && activity.layoutPortraitBottom.getVisibility() != View.GONE) {
                    activity.layoutPortraitBottom.setVisibility(View.GONE);
                }
                if (activity.viewPlayerSeamDivider != null && activity.viewPlayerSeamDivider.getVisibility() != View.GONE) {
                    activity.viewPlayerSeamDivider.setVisibility(View.GONE);
                }
                if (activity.flPlayerWrapper != null) {
                    if (activity.flPlayerWrapper.getPaddingLeft() != 0 || activity.flPlayerWrapper.getPaddingTop() != 0
                            || activity.flPlayerWrapper.getPaddingRight() != 0 || activity.flPlayerWrapper.getPaddingBottom() != 0) {
                        activity.flPlayerWrapper.setPadding(0, 0, 0, 0);
                    }
                    ViewGroup.LayoutParams flp = activity.flPlayerWrapper.getLayoutParams();
                    if (flp != null && (flp.width != ViewGroup.LayoutParams.MATCH_PARENT
                            || flp.height != ViewGroup.LayoutParams.MATCH_PARENT)) {
                        flp.width = ViewGroup.LayoutParams.MATCH_PARENT;
                        flp.height = ViewGroup.LayoutParams.MATCH_PARENT;
                        activity.flPlayerWrapper.setLayoutParams(flp);
                    }
                }
                landscapeInsetLeft = insets.left;
                landscapeInsetRight = insets.right;
                landscapeInsetBottom = insets.bottom;
                if (activity.layoutSafetyUnlock != null) {
                    ViewGroup.MarginLayoutParams slp = (ViewGroup.MarginLayoutParams) activity.layoutSafetyUnlock.getLayoutParams();
                    if (slp != null) {
                        int desiredStart = (int) dpToPx(24) + landscapeInsetLeft;
                        if (slp.getMarginStart() != desiredStart) {
                            slp.setMarginStart(desiredStart);
                            activity.layoutSafetyUnlock.setLayoutParams(slp);
                        }
                    }
                }
                applySubtitleStyle();
                int padH = PlayerKeys.isTv() ? (int) dpToPx(32) : (int) dpToPx(16);
                int padTop = PlayerKeys.isTv() ? (int) dpToPx(24) : (int) dpToPx(14);
                int padBottom = (int) dpToPx(20);
                if (activity.layoutTopBar != null) {
                    activity.layoutTopBar.setPadding(padH + insets.left, padTop + insets.top, padH + insets.right, padBottom);
                }
                applyExoBottomBarInsets(true);
                if (activity.btnSkipOpEd != null && PlayerKeys.isTv()) {
                    ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) activity.btnSkipOpEd.getLayoutParams();
                    if (lp != null) {
                        int tvBottom = (int) dpToPx(activity.isControllerVisible ? 96 : 48);
                        int tvRight = (int) dpToPx(36);
                        if (lp.bottomMargin != tvBottom || lp.rightMargin != tvRight) {
                            lp.bottomMargin = tvBottom;
                            lp.rightMargin = tvRight;
                            activity.btnSkipOpEd.setLayoutParams(lp);
                        }
                    }
                }
            } else {
                landscapeInsetLeft = 0;
                landscapeInsetRight = 0;
                landscapeInsetBottom = 0;
                boolean topInsetChanged = portraitTopInset != insets.top;
                portraitTopInset = insets.top;
                if (activity.flPlayerWrapper != null) {
                    if (activity.flPlayerWrapper.getPaddingLeft() != 0 || activity.flPlayerWrapper.getPaddingTop() != portraitTopInset
                            || activity.flPlayerWrapper.getPaddingRight() != 0 || activity.flPlayerWrapper.getPaddingBottom() != 0) {
                        activity.flPlayerWrapper.setPadding(0, portraitTopInset, 0, 0);
                    }
                    int playerHeight = calculatePortraitPlayerHeight(v);
                    ViewGroup.LayoutParams lp = activity.flPlayerWrapper.getLayoutParams();
                    if (lp != null && lp.height != playerHeight + portraitTopInset) {
                        lp.height = playerHeight + portraitTopInset;
                        activity.flPlayerWrapper.setLayoutParams(lp);
                    }
                }
                if (activity.layoutPortraitBottom != null) {
                    if (activity.layoutPortraitBottom.getPaddingLeft() != insets.left
                            || activity.layoutPortraitBottom.getPaddingTop() != 0
                            || activity.layoutPortraitBottom.getPaddingRight() != insets.right
                            || activity.layoutPortraitBottom.getPaddingBottom() != 0) {
                        activity.layoutPortraitBottom.setPadding(insets.left, 0, insets.right, 0);
                    }
                }
                if (activity.rvPortraitEpisodes != null) {
                    Insets navInsets = windowInsets.getInsets(WindowInsetsCompat.Type.navigationBars());
                    int padH = (int) dpToPx(12);
                    int padTop = (int) dpToPx(4);
                    int padBottom = (int) dpToPx(20) + navInsets.bottom;
                    if (activity.rvPortraitEpisodes.getPaddingLeft() != padH
                            || activity.rvPortraitEpisodes.getPaddingTop() != padTop
                            || activity.rvPortraitEpisodes.getPaddingRight() != padH
                            || activity.rvPortraitEpisodes.getPaddingBottom() != padBottom) {
                        activity.rvPortraitEpisodes.setPadding(padH, padTop, padH, padBottom);
                    }
                }
                if (topInsetChanged) {
                    applyExoBottomBarInsets(false);
                    applySubtitleStyle();
                }
            }
            return windowInsets;
        });

        // Safeguard untuk perangkat yang mengubah bounds window ke landscape/portrait tanpa update tepat waktu
        root.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if (activity.isFinishing() || activity.isDestroyed()) return;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && activity.isInPictureInPictureMode()) return;
            int w = right - left;
            int h = bottom - top;
            if (w <= 0 || h <= 0) return;
            if (w > h) {
                if (!PlayerKeys.isTv() && activity.getResources().getConfiguration().orientation == Configuration.ORIENTATION_PORTRAIT) {
                    return;
                }
                boolean wrapperMismatch = activity.flPlayerWrapper != null && activity.flPlayerWrapper.getHeight() < h - (int) dpToPx(8);
                boolean portraitPanelVisible = activity.layoutPortraitBottom != null && activity.layoutPortraitBottom.getVisibility() == View.VISIBLE;
                if (!isLandscapeLayoutActive() || wrapperMismatch || portraitPanelVisible) {
                    v.post(() -> {
                        if (activity.isFinishing() || activity.isDestroyed()) return;
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && activity.isInPictureInPictureMode()) return;
                        if (v.getWidth() <= v.getHeight()) return;
                        activity.updateOrientationLayout(Configuration.ORIENTATION_LANDSCAPE);
                        v.requestApplyInsets();
                    });
                }
            } else if (w < h && !PlayerKeys.isTv()) {
                if (isLandscapeLayoutActive()) {
                    v.post(() -> {
                        if (activity.isFinishing() || activity.isDestroyed()) return;
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && activity.isInPictureInPictureMode()) return;
                        if (v.getWidth() >= v.getHeight()) return;
                        activity.updateOrientationLayout(Configuration.ORIENTATION_PORTRAIT);
                        v.requestApplyInsets();
                    });
                } else if (activity.flPlayerWrapper != null) {
                    int expectedHeight = calculatePortraitPlayerHeight(v) + portraitTopInset;
                    boolean heightMismatch = Math.abs(activity.flPlayerWrapper.getHeight() - expectedHeight) > 2;
                    boolean resizeMismatch = activity.playerView != null && activity.playerView.getResizeMode() != AspectRatioFrameLayout.RESIZE_MODE_FIT;
                    if (heightMismatch || resizeMismatch) {
                        v.post(() -> {
                            if (activity.isFinishing() || activity.isDestroyed() || isLandscapeLayoutActive()) return;
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && activity.isInPictureInPictureMode()) return;
                            if (v.getWidth() >= v.getHeight()) return;
                            ViewGroup.LayoutParams flp = activity.flPlayerWrapper.getLayoutParams();
                            int targetH = calculatePortraitPlayerHeight(v) + portraitTopInset;
                            if (flp != null && flp.height != targetH) {
                                flp.height = targetH;
                                activity.flPlayerWrapper.setLayoutParams(flp);
                            }
                            applyEffectiveResizeMode();
                        });
                    }
                }
            }
        });
    }

    void applySubtitleStyle() {
        if (activity.tvSubtitles == null) return;
        boolean isTv = PlayerKeys.isTv();
        boolean isPip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && activity.isInPictureInPictureMode();
        boolean isPortraitMobile = !isTv && !isPip && !isLandscapeLayoutActive();
        String pos = AppSettings.getSubtitlePos(activity);
        String bg = AppSettings.getSubtitleBg(activity);
        String size = AppSettings.getSubtitleSize(activity, isTv);

        // 1. Posisi (TV menghormati title-safe area & naik di atas seekbar saat controller tampil)
        android.util.DisplayMetrics dm = activity.getResources().getDisplayMetrics();
        float density = dm.density;
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) activity.tvSubtitles.getLayoutParams();
        int marginDp;
        if (isTv) {
            marginDp = "high".equals(pos) ? 68 : ("mid".equals(pos) ? 44 : 24);
            if (activity.isControllerVisible) {
                marginDp = Math.max(marginDp, 96);
            }
            int padH = (int) (18 * density);
            int padV = (int) (8 * density);
            if (activity.tvSubtitles.getPaddingLeft() != padH || activity.tvSubtitles.getPaddingTop() != padV
                    || activity.tvSubtitles.getPaddingRight() != padH || activity.tvSubtitles.getPaddingBottom() != padV) {
                activity.tvSubtitles.setPadding(padH, padV, padH, padV);
            }
        } else if (isPip) {
            marginDp = 6;
        } else if (isPortraitMobile) {
            marginDp = "high".equals(pos) ? 28 : ("mid".equals(pos) ? 18 : 8);
            if (activity.isControllerVisible) {
                marginDp = Math.max(marginDp, 64);
            }
        } else {
            marginDp = "high".equals(pos) ? 52 : ("mid".equals(pos) ? 32 : 14);
            if (activity.isControllerVisible) {
                marginDp = Math.max(marginDp, 80);
            }
        }
        int marginPx = (int) (marginDp * density) + (!isTv && !isPortraitMobile && !isPip ? landscapeInsetBottom : 0);
        if (lp.bottomMargin != marginPx) {
            lp.bottomMargin = marginPx;
            activity.tvSubtitles.setLayoutParams(lp);
        }

        // 2. Latar Belakang
        String bgKey = ("transparent".equals(bg) || "medium".equals(bg) || "dark".equals(bg)) ? bg : "subtle";
        if (!bgKey.equals(lastAppliedSubtitleBg)) {
            lastAppliedSubtitleBg = bgKey;
            if ("transparent".equals(bgKey)) {
                activity.tvSubtitles.setBackground(null);
                activity.tvSubtitles.setShadowLayer(5.0f, 2.0f, 2.0f, 0xFF000000);
            } else if ("medium".equals(bgKey)) {
                activity.tvSubtitles.setBackgroundResource(R.drawable.bg_subtitle_pill);
                if (activity.tvSubtitles.getBackground() != null) {
                    activity.tvSubtitles.getBackground().setAlpha((int) (255 * 0.55f));
                }
                activity.tvSubtitles.setShadowLayer(3.5f, 1.5f, 1.5f, 0xFF000000);
            } else if ("dark".equals(bgKey)) {
                activity.tvSubtitles.setBackgroundResource(R.drawable.bg_subtitle_pill);
                if (activity.tvSubtitles.getBackground() != null) {
                    activity.tvSubtitles.getBackground().setAlpha((int) (255 * 0.85f));
                }
                activity.tvSubtitles.setShadowLayer(2.0f, 1.0f, 1.0f, 0xFF000000);
            } else { // subtle (30%)
                activity.tvSubtitles.setBackgroundResource(R.drawable.bg_subtitle_pill);
                if (activity.tvSubtitles.getBackground() != null) {
                    activity.tvSubtitles.getBackground().setAlpha((int) (255 * 0.30f));
                }
                activity.tvSubtitles.setShadowLayer(4.0f, 1.5f, 1.5f, 0xFF000000);
            }
        }

        // 3. Ukuran Huruf, Spasi Baris & Lebar Maksimum (10-Foot UI proporsional di TV)
        float baseSp = PlayerActivity.resolveSubtitleSizeSp(size, isTv);
        float effectiveSp = isPip ? 10f
                : (isPortraitMobile ? Math.max(11f, baseSp * 0.72f)
                : (isTv ? Math.min(34f, baseSp * 0.85f) : baseSp));
        float targetTextSizePx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, effectiveSp, dm);
        if (Math.abs(activity.tvSubtitles.getTextSize() - targetTextSizePx) > 0.5f) {
            activity.tvSubtitles.setTextSize(TypedValue.COMPLEX_UNIT_SP, effectiveSp);
        }
        if (isTv) {
            int maxW = (int) (dm.widthPixels * 0.82f);
            if (activity.tvSubtitles.getMaxWidth() != maxW) {
                activity.tvSubtitles.setMaxWidth(maxW);
            }
            if (Float.compare(activity.tvSubtitles.getLineSpacingExtra(), 0f) != 0
                    || Float.compare(activity.tvSubtitles.getLineSpacingMultiplier(), 1.25f) != 0) {
                activity.tvSubtitles.setLineSpacing(0f, 1.25f);
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                if (activity.tvSubtitles.getBreakStrategy() != android.graphics.text.LineBreaker.BREAK_STRATEGY_BALANCED) {
                    activity.tvSubtitles.setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_BALANCED);
                }
                if (activity.tvSubtitles.getHyphenationFrequency() != android.text.Layout.HYPHENATION_FREQUENCY_NONE) {
                    activity.tvSubtitles.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);
                }
            }
        } else {
            float widthRatio = isPip ? 0.92f : (isPortraitMobile ? 0.90f : 0.85f);
            int maxW = (int) (dm.widthPixels * widthRatio);
            if (activity.tvSubtitles.getMaxWidth() != maxW) {
                activity.tvSubtitles.setMaxWidth(maxW);
            }
        }
    }

    /** Menyelaraskan seluruh elemen Portrait Video Mode dan overlay HUD video dengan tema aktif. */
    void applyPlayerTheme() {
        int accent = AnimeThemeManager.getPrimaryAccentColor(activity);
        int surface = AnimeThemeManager.getSurfaceColor(activity);
        int border = AnimeThemeManager.getBorderColor(activity);
        int elevated = AnimeThemeManager.getElevatedColor(activity);
        int voidColor = AnimeThemeManager.getVoidColor(activity);
        ColorStateList accentTint = ColorStateList.valueOf(accent);
        ColorStateList borderTint = ColorStateList.valueOf(border);
        ColorStateList elevatedTint = ColorStateList.valueOf(elevated);

        boolean sao = AnimeThemeManager.isMobileSaoEnabled();
        boolean tensura = AnimeThemeManager.isTensuraTheme(activity);
        boolean liquidGlass = AnimeThemeManager.isLiquidGlassTheme(activity);
        boolean aero = AnimeThemeManager.isAeroTheme(activity);
        boolean translucentTheme = tensura || liquidGlass || aero;
        float d = activity.getResources().getDisplayMetrics().density;

        View playerRoot = activity.findViewById(R.id.layout_player_root);
        if (playerRoot != null) {
            playerRoot.setBackground(AnimeThemeManager.createRootCanvasDrawable(activity));
        }
        if (activity.viewPlayerSeamDivider != null) {
            activity.viewPlayerSeamDivider.setBackground(new GradientDrawable(
                    GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[]{0x00000000, AnimeThemeManager.withAlpha(accent, 0xCC), 0x00000000}));
        }
        if (activity.layoutPortraitBottom != null) {
            if (sao) {
                activity.layoutPortraitBottom.setBackground(AnimeThemeManager.createSaoCanvasDrawable(activity));
            } else if (translucentTheme) {
                activity.layoutPortraitBottom.setBackground(new GradientDrawable(
                        GradientDrawable.Orientation.TOP_BOTTOM,
                        new int[]{AnimeThemeManager.withAlpha(voidColor, 0x80), AnimeThemeManager.withAlpha(voidColor, 0xE6)}));
            } else {
                activity.layoutPortraitBottom.setBackground(new GradientDrawable(
                        GradientDrawable.Orientation.TOP_BOTTOM,
                        new int[]{surface, voidColor}));
            }
        }
        if (activity.layoutPortraitHeaderCard != null) {
            int topColor = translucentTheme
                    ? AnimeThemeManager.withAlpha(surface, liquidGlass ? 0x7A : 0xB8)
                    : surface;
            int bottomColor = sao
                    ? 0x00111317
                    : (translucentTheme
                        ? AnimeThemeManager.withAlpha(voidColor, 0x33)
                        : AnimeThemeManager.withAlpha(voidColor, 0xF2));
            AnimeThemeManager.applyBackgroundPreservingPadding(
                    activity.layoutPortraitHeaderCard,
                    new GradientDrawable(
                            GradientDrawable.Orientation.TOP_BOTTOM,
                            new int[]{topColor, bottomColor}));
        }
        View portraitHeaderDivider = activity.findViewById(R.id.view_portrait_header_divider);
        if (portraitHeaderDivider != null) {
            int midColor = AnimeThemeManager.withAlpha(sao ? accent : border, sao ? 0x80 : 0x99);
            portraitHeaderDivider.setBackground(new GradientDrawable(
                    GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[]{0x00000000, midColor, 0x00000000}));
        }
        if (activity.cardPortraitPoster != null) {
            activity.cardPortraitPoster.setRadius(AnimeThemeManager.getThemeCornerRadiusDp(activity, (liquidGlass || aero) ? 10f : 8f) * d);
            activity.cardPortraitPoster.setStrokeColor(AnimeThemeManager.withAlpha(accent, 0x4D));
        }
        if (activity.cardPortraitSynopsis != null) {
            AnimeThemeManager.applyThemedCardFrame(activity.cardPortraitSynopsis, activity, false);
        }
        if (activity.tvPortraitCurrentEp != null) activity.tvPortraitCurrentEp.setTextColor(accent);
        if (activity.tvPortraitEpCount != null) activity.tvPortraitEpCount.setTextColor(accent);
        if (activity.tvPortraitSynopsisToggle != null) activity.tvPortraitSynopsisToggle.setTextColor(accent);
        if (activity.btnPortraitBack != null) {
            AnimeThemeManager.applyBackgroundPreservingPadding(
                    activity.btnPortraitBack, AnimeThemeManager.createFrostedIconButtonDrawable(activity));
        }

        Button[] portraitPills = {activity.btnPortraitSub, activity.btnPortraitQuality, activity.btnPortraitSpeed, activity.btnPortraitServer, activity.btnPortraitPip};
        for (Button pill : portraitPills) {
            if (pill instanceof MaterialButton) {
                MaterialButton mb = (MaterialButton) pill;
                if (sao) {
                    mb.setBackgroundTintList(null);
                    mb.setCornerRadius(0);
                    mb.setStrokeWidth(0);
                    mb.setStateListAnimator(null);
                    AnimeThemeManager.applyBackgroundPreservingPadding(
                            mb, AnimeThemeManager.createFrostedGlassButtonDrawable(activity, false));
                } else if (liquidGlass || tensura || aero) {
                    mb.setBackgroundTintList(null);
                    mb.setCornerRadius((int) (17f * d));
                    mb.setStrokeWidth(0);
                    mb.setStateListAnimator(null);
                    AnimeThemeManager.applyBackgroundPreservingPadding(
                            mb, AnimeThemeManager.createMobileGlassEpisodeTileDrawable(activity, false, false));
                } else {
                    mb.setCornerRadius(Math.round(AnimeThemeManager.getThemeCornerRadiusDp(activity, 17f) * d));
                    mb.setBackgroundTintList(elevatedTint);
                    mb.setStrokeColor(borderTint);
                }
                mb.setIconTint(accentTint);
            }
        }
        if (activity.btnPortraitSort instanceof MaterialButton) {
            MaterialButton mb = (MaterialButton) activity.btnPortraitSort;
            if (sao) {
                mb.setBackgroundTintList(null);
                mb.setCornerRadius(0);
                mb.setStrokeWidth(0);
                mb.setStateListAnimator(null);
                AnimeThemeManager.applyBackgroundPreservingPadding(
                        mb, AnimeThemeManager.createFrostedGlassButtonDrawable(activity, false));
            } else if (liquidGlass || tensura || aero) {
                mb.setBackgroundTintList(null);
                mb.setCornerRadius((int) (17f * d));
                mb.setStrokeWidth(0);
                mb.setStateListAnimator(null);
                AnimeThemeManager.applyBackgroundPreservingPadding(
                        mb, AnimeThemeManager.createMobileGlassEpisodeTileDrawable(activity, false, false));
            } else {
                mb.setCornerRadius(Math.round(AnimeThemeManager.getThemeCornerRadiusDp(activity, 17f) * d));
                mb.setBackgroundTintList(ColorStateList.valueOf(surface));
                mb.setStrokeColor(borderTint);
            }
        }
        if (activity.btnPortraitFullscreen instanceof MaterialButton) {
            MaterialButton mb = (MaterialButton) activity.btnPortraitFullscreen;
            if (sao) {
                mb.setBackgroundTintList(null);
                mb.setCornerRadius(0);
                mb.setStrokeWidth(0);
                mb.setStateListAnimator(null);
                AnimeThemeManager.applyBackgroundPreservingPadding(
                        mb, DetailActivity.ensureTvFocusRing(
                                activity, AnimeThemeManager.createFrostedGlassButtonDrawable(activity, false, true), false, 0f));
            } else if (liquidGlass || tensura || aero) {
                mb.setBackgroundTintList(null);
                mb.setCornerRadius((int) (17f * d));
                mb.setStrokeWidth(0);
                mb.setStateListAnimator(null);
                AnimeThemeManager.applyBackgroundPreservingPadding(
                        mb, AnimeThemeManager.createMobileGlassEpisodeTileDrawable(activity, true, false));
            } else {
                mb.setCornerRadius(Math.round(AnimeThemeManager.getThemeCornerRadiusDp(activity, 17f) * d));
                mb.setBackgroundTintList(ColorStateList.valueOf(ColorUtils.blendARGB(voidColor, accent, 0.16f)));
                mb.setStrokeColor(accentTint);
            }
            mb.setIconTint(accentTint);
            mb.setTextColor(accent);
        }

        float hudRadius = AnimeThemeManager.getThemeCornerRadiusDp(activity, 20f);
        int hudStroke = sao ? AnimeThemeManager.withAlpha(border, 0x99) : AnimeThemeManager.withAlpha(accent, 0x4D);
        int hudFill = AnimeThemeManager.withAlpha(sao ? surface : voidColor, sao ? 0xE6 : 0xCC);
        if (activity.hudHoldSpeed != null) {
            AnimeThemeManager.applyBackgroundPreservingPadding(activity.hudHoldSpeed,
                    AnimeThemeManager.createPillDrawable(activity, hudFill, hudStroke, 1f, hudRadius));
        }
        if (activity.tvHoldSpeedIcon != null) activity.tvHoldSpeedIcon.setTextColor(accent);

        if (activity.hudOsd != null) {
            AnimeThemeManager.applyBackgroundPreservingPadding(activity.hudOsd,
                    AnimeThemeManager.createPillDrawable(activity, hudFill, hudStroke, 1f, hudRadius));
        }
        if (activity.tvOsdIcon != null) activity.tvOsdIcon.setTextColor(accent);
        if (activity.pbOsdBar != null) {
            activity.pbOsdBar.setProgressTintList(accentTint);
            activity.pbOsdBar.setProgressBackgroundTintList(borderTint);
        }

        if (activity.layoutSafetyUnlock != null) {
            AnimeThemeManager.applyBackgroundPreservingPadding(activity.layoutSafetyUnlock,
                    AnimeThemeManager.createPillDrawable(activity, hudFill, hudStroke, 1f, hudRadius));
            if (activity.layoutSafetyUnlock instanceof ViewGroup && ((ViewGroup) activity.layoutSafetyUnlock).getChildCount() > 0) {
                View first = ((ViewGroup) activity.layoutSafetyUnlock).getChildAt(0);
                if (first instanceof ImageView) ((ImageView) first).setImageTintList(accentTint);
            }
        }

        if (activity.layoutBuffering != null) {
            AnimeThemeManager.applyBackgroundPreservingPadding(activity.layoutBuffering,
                    AnimeThemeManager.createPillDrawable(
                            activity, hudFill, AnimeThemeManager.withAlpha(sao ? border : accent, sao ? 0x99 : 0x33),
                            1f, AnimeThemeManager.getThemeCornerRadiusDp(activity, 16f)));
        }
        if (activity.pbBuffering != null) activity.pbBuffering.setIndeterminateTintList(accentTint);
        if (activity.tvBufferingText != null) activity.tvBufferingText.setTextColor(accent);

        if (activity.tvRippleLeft != null) activity.tvRippleLeft.setBackground(AnimeThemeManager.createRippleSeekDrawable(activity, true));
        if (activity.tvRippleRight != null) activity.tvRippleRight.setBackground(AnimeThemeManager.createRippleSeekDrawable(activity, false));

        if (activity.btnSkipOpEd instanceof MaterialButton) {
            MaterialButton mb = (MaterialButton) activity.btnSkipOpEd;
            if (sao) {
                mb.setBackgroundTintList(null);
                mb.setCornerRadius(0);
                mb.setStrokeWidth(0);
                mb.setStateListAnimator(null);
                AnimeThemeManager.applyBackgroundPreservingPadding(
                        mb, DetailActivity.ensureTvFocusRing(
                                activity, AnimeThemeManager.createFrostedGlassButtonDrawable(activity, false, true), false, 0f));
            } else {
                mb.setCornerRadius(Math.round(AnimeThemeManager.getThemeCornerRadiusDp(activity, 20f) * d));
                mb.setBackgroundTintList(ColorStateList.valueOf(AnimeThemeManager.withAlpha(voidColor, 0xD9)));
                mb.setStrokeColor(accentTint);
            }
            mb.setIconTint(accentTint);
            mb.setTextColor(accent);
        }

        if (activity.btnScreenLock != null) {
            AnimeThemeManager.applyBackgroundPreservingPadding(activity.btnScreenLock, AnimeThemeManager.createBadgeFrostDrawable(activity));
        }
        if (activity.tvTopQuality != null) {
            AnimeThemeManager.applyBackgroundPreservingPadding(activity.tvTopQuality, AnimeThemeManager.createBadgeFrostDrawable(activity));
            activity.tvTopQuality.setTextColor(accent);
        }
        if (activity.tvPlayerClock != null) {
            AnimeThemeManager.applyBackgroundPreservingPadding(activity.tvPlayerClock, AnimeThemeManager.createBadgeFrostDrawable(activity));
        }
        if (activity.btnPlayerBack != null) {
            AnimeThemeManager.applyBackgroundPreservingPadding(activity.btnPlayerBack, AnimeThemeManager.createExoButtonDrawable(activity, false));
        }
    }
}
