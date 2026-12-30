package id.shisen.app.ui.home;

import android.os.Handler;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import android.transition.AutoTransition;
import android.transition.Transition;
import android.transition.TransitionManager;

import id.shisen.app.R;
import id.shisen.app.util.AnimeThemeManager;
import id.shisen.app.ui.DeviceNav;
import id.shisen.app.util.HapticHelper;

/** Pengelola floating pagination bar, tombol split bottom-dock, auto-fold saat scroll, dan state halaman. */
class HomePaginationController {

    private final MainActivity host;
    private final Handler mainHandler;

    private LinearLayout layoutPagination;
    private TextView btnPrevPage;
    private TextView tvPageIndicator;
    private TextView btnNextPage;
    private TextView btnSplitPrevPage;
    private TextView tvSplitPageIndicator;
    private TextView btnSplitNextPage;

    private int currentPage = 1;
    private boolean isPaginationFolded = false;
    private final Runnable expandPaginationRunnable = () -> setPaginationFolded(false);
    private int lastPaginationCount = 0;
    private int lastPaginationPageSize = 35;
    private boolean lastPaginationHasNext = false;
    private boolean lastPaginationVisible = false;

    HomePaginationController(MainActivity host, Handler mainHandler) {
        this.host = host;
        this.mainHandler = mainHandler;
    }

    void bindViews() {
        layoutPagination = host.findViewById(R.id.layout_pagination);
        btnPrevPage = host.findViewById(R.id.btn_prev_page);
        tvPageIndicator = host.findViewById(R.id.tv_page_indicator);
        btnNextPage = host.findViewById(R.id.btn_next_page);
        btnSplitPrevPage = host.findViewById(R.id.btn_split_prev_page);
        tvSplitPageIndicator = host.findViewById(R.id.tv_split_page_indicator);
        btnSplitNextPage = host.findViewById(R.id.btn_split_next_page);
    }

    void setupListeners(RecyclerView rvGrid) {
        View.OnClickListener prevPageListener = v -> {
            if (currentPage > 1) {
                HapticHelper.performClick(v);
                if (id.shisen.app.ui.player.PlayerKeys.isTv()) host.focusGridOnNextLoad = true;
                host.pendingGridLayoutAnim = true;
                currentPage--;
                host.loadCurrentFeed();
                if (rvGrid != null) rvGrid.scrollToPosition(0);
            }
        };
        View.OnClickListener nextPageListener = v -> {
            if (!lastPaginationHasNext) return;
            HapticHelper.performClick(v);
            if (id.shisen.app.ui.player.PlayerKeys.isTv()) host.focusGridOnNextLoad = true;
            host.pendingGridLayoutAnim = true;
            currentPage++;
            host.loadCurrentFeed();
            if (rvGrid != null) rvGrid.scrollToPosition(0);
        };
        View.OnClickListener expandFoldedListener = v -> {
            if (isPaginationFolded) {
                HapticHelper.performClick(v);
                mainHandler.removeCallbacks(expandPaginationRunnable);
                setPaginationFolded(false);
            }
        };

        if (btnPrevPage != null) btnPrevPage.setOnClickListener(prevPageListener);
        if (btnSplitPrevPage != null) btnSplitPrevPage.setOnClickListener(prevPageListener);
        if (btnNextPage != null) btnNextPage.setOnClickListener(nextPageListener);
        if (btnSplitNextPage != null) btnSplitNextPage.setOnClickListener(nextPageListener);
        if (layoutPagination != null) layoutPagination.setOnClickListener(expandFoldedListener);
        if (tvSplitPageIndicator != null) tvSplitPageIndicator.setOnClickListener(expandFoldedListener);
    }

    void attachScrollListener(RecyclerView rvGrid) {
        if (rvGrid == null) return;
        // Auto-Fold floating pagination (bar Original & tombol 1:1 Split Bottom-Dock) saat scroll
        rvGrid.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrollStateChanged(@NonNull RecyclerView recyclerView, int newState) {
                super.onScrollStateChanged(recyclerView, newState);
                if (!isFloatingPaginationVisible()) return;

                if (newState == RecyclerView.SCROLL_STATE_DRAGGING || newState == RecyclerView.SCROLL_STATE_SETTLING) {
                    mainHandler.removeCallbacks(expandPaginationRunnable);
                    setPaginationFolded(true);
                } else if (newState == RecyclerView.SCROLL_STATE_IDLE) {
                    mainHandler.removeCallbacks(expandPaginationRunnable);
                    mainHandler.postDelayed(expandPaginationRunnable, 300);
                }
            }

            @Override
            public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                super.onScrolled(recyclerView, dx, dy);
                MainActivity.MainTab tab = host.getCurrentTab();
                if (!host.isTokusatsuMode && (tab == MainActivity.MainTab.MUSIM
                        || tab == MainActivity.MainTab.KATALOG || tab == MainActivity.MainTab.GENRE)) {
                    syncPaginationWithScroll(recyclerView);
                }
                if (!isFloatingPaginationVisible()) return;

                if (Math.abs(dy) > 6 && !isPaginationFolded) {
                    mainHandler.removeCallbacks(expandPaginationRunnable);
                    setPaginationFolded(true);
                }
            }
        });
    }

    /** Tab Musim/Katalog/Genre: kontrol halaman hanya tampil saat daftar sudah di dasar. */
    private void syncPaginationWithScroll(RecyclerView rvGrid) {
        if (!lastPaginationVisible) return;
        if (host.getCurrentTab() == MainActivity.MainTab.MUSIM
                && currentPage == 1 && !lastPaginationHasNext) return;
        boolean atBottom = rvGrid == null || !rvGrid.canScrollVertically(1);
        if (atBottom) {
            if (!isFloatingPaginationVisible()) {
                updatePaginationUI(lastPaginationCount, lastPaginationPageSize, lastPaginationHasNext);
            }
        } else if (isFloatingPaginationVisible()) {
            hideAllPaginationChrome();
        }
    }

    int getCurrentPage() {
        return currentPage;
    }

    void setCurrentPage(int page) {
        this.currentPage = page;
    }

    void resetPage() {
        this.currentPage = 1;
    }

    void decrementPage() {
        if (currentPage > 1) currentPage--;
    }

    boolean isLastPaginationVisible() {
        return lastPaginationVisible;
    }

    void setLastPaginationVisible(boolean visible) {
        this.lastPaginationVisible = visible;
    }

    int getLastPaginationPageSize() {
        return lastPaginationPageSize;
    }

    TextView getBtnPrevPage() {
        return btnPrevPage;
    }

    TextView getBtnNextPage() {
        return btnNextPage;
    }

    void restoreIfVisible() {
        if (lastPaginationVisible) {
            updatePaginationUI(lastPaginationCount, lastPaginationPageSize, lastPaginationHasNext);
        }
    }

    void applyTheme(boolean isTv, int accent, boolean isTensura, boolean isLiquidGlass, boolean isAero) {
        if (tvPageIndicator != null) {
            tvPageIndicator.setTextColor(accent);
        }
        if (isTv) {
            if (btnPrevPage != null) {
                AnimeThemeManager.applyBackgroundPreservingPadding(
                        btnPrevPage, AnimeThemeManager.createTvFocusDrawable(host, false));
            }
            if (btnNextPage != null) {
                AnimeThemeManager.applyBackgroundPreservingPadding(
                        btnNextPage, AnimeThemeManager.createTvFocusDrawable(host, false));
            }
            if (tvPageIndicator != null) {
                AnimeThemeManager.applyBackgroundPreservingPadding(
                        tvPageIndicator, AnimeThemeManager.createBadgeFrostDrawable(host));
            }
            return;
        }
        if (layoutPagination != null) {
            float d = host.getResources().getDisplayMetrics().density;
            layoutPagination.setElevation((isTensura || isLiquidGlass) ? 0f : 18f * d);
            AnimeThemeManager.applyBackgroundPreservingPadding(
                    layoutPagination, AnimeThemeManager.createPaginationBarDrawable(host));
        }
        if (btnPrevPage != null) {
            AnimeThemeManager.applyBackgroundPreservingPadding(
                    btnPrevPage, AnimeThemeManager.createPageButtonDrawable(host));
        }
        if (btnNextPage != null) {
            AnimeThemeManager.applyBackgroundPreservingPadding(
                    btnNextPage, AnimeThemeManager.createPageButtonDrawable(host));
        }
        if (tvPageIndicator != null) {
            AnimeThemeManager.applyBackgroundPreservingPadding(
                    tvPageIndicator, AnimeThemeManager.createPageIndicatorDrawable(host));
        }
        float splitElev = (isTensura || isLiquidGlass) ? 0f : 10f * host.getResources().getDisplayMetrics().density;
        int splitBtnColor = (isTensura || isLiquidGlass || isAero) ? 0xFFE8F4FF : 0xFFF1F5F9;
        if (btnSplitPrevPage != null) {
            btnSplitPrevPage.setElevation(splitElev);
            AnimeThemeManager.applyBackgroundPreservingPadding(
                    btnSplitPrevPage, AnimeThemeManager.createPerfectRatioPageDrawable(host, false));
            btnSplitPrevPage.setTextColor(splitBtnColor);
        }
        if (tvSplitPageIndicator != null) {
            tvSplitPageIndicator.setElevation(splitElev);
            AnimeThemeManager.applyBackgroundPreservingPadding(
                    tvSplitPageIndicator, AnimeThemeManager.createPerfectRatioPageDrawable(host, true));
            tvSplitPageIndicator.setTextColor(accent);
        }
        if (btnSplitNextPage != null) {
            btnSplitNextPage.setElevation(splitElev);
            AnimeThemeManager.applyBackgroundPreservingPadding(
                    btnSplitNextPage, AnimeThemeManager.createPerfectRatioPageDrawable(host, false));
            btnSplitNextPage.setTextColor(splitBtnColor);
        }
    }

    void applySplitSize(int splitSize) {
        for (TextView btn : new TextView[]{btnSplitPrevPage, tvSplitPageIndicator, btnSplitNextPage}) {
            if (btn != null && btn.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) btn.getLayoutParams();
                if (lp.width != splitSize || lp.height != splitSize) {
                    lp.width = splitSize;
                    lp.height = splitSize;
                    btn.setLayoutParams(lp);
                }
            }
        }
    }

    void applySplitBottomMargin(int splitBottom) {
        for (TextView btn : new TextView[]{btnSplitPrevPage, tvSplitPageIndicator, btnSplitNextPage}) {
            if (btn != null && btn.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) btn.getLayoutParams();
                if (lp.bottomMargin != splitBottom) {
                    lp.bottomMargin = splitBottom;
                    btn.setLayoutParams(lp);
                }
            }
        }
    }

    private boolean usesSplitPagination() {
        DeviceNav deviceNav = host.getDeviceNav();
        return !id.shisen.app.ui.player.PlayerKeys.isTv()
                && deviceNav != null
                && deviceNav.isUsingBottomDock()
                && tvSplitPageIndicator != null;
    }

    private boolean isFloatingPaginationVisible() {
        return usesSplitPagination()
                ? (tvSplitPageIndicator != null && tvSplitPageIndicator.getVisibility() == View.VISIBLE)
                : (layoutPagination != null && layoutPagination.getVisibility() == View.VISIBLE);
    }

    void hideAllPaginationChrome() {
        mainHandler.removeCallbacks(expandPaginationRunnable);
        isPaginationFolded = false;
        if (layoutPagination != null) {
            layoutPagination.animate().cancel();
            layoutPagination.setVisibility(View.GONE);
        }
        setSplitButtonsVisibility(View.GONE);
        DeviceNav deviceNav = host.getDeviceNav();
        if (deviceNav != null) deviceNav.syncFabPaginationOffset();
    }

    private void setSplitButtonsVisibility(int visibility) {
        TextView[] buttons = {btnSplitPrevPage, tvSplitPageIndicator, btnSplitNextPage};
        for (TextView btn : buttons) {
            if (btn != null) {
                btn.animate().cancel();
                btn.setVisibility(visibility);
                if (visibility == View.VISIBLE) {
                    btn.setScaleX(1.0f);
                    btn.setScaleY(1.0f);
                    btn.setTranslationY(0f);
                }
            }
        }
    }

    private void animateSplitSideButton(TextView btn, boolean folded, float expandedAlpha) {
        if (btn == null) return;
        btn.animate().cancel();
        if (folded) {
            btn.animate()
                    .alpha(0f)
                    .scaleX(0.72f)
                    .scaleY(0.72f)
                    .translationY(12f)
                    .setDuration(180)
                    .setInterpolator(new DecelerateInterpolator(1.6f))
                    .withEndAction(() -> {
                        if (isPaginationFolded) {
                            btn.setVisibility(View.INVISIBLE);
                        }
                    })
                    .start();
        } else {
            btn.setVisibility(View.VISIBLE);
            btn.animate()
                    .alpha(expandedAlpha)
                    .scaleX(1.0f)
                    .scaleY(1.0f)
                    .translationY(0f)
                    .setDuration(220)
                    .setInterpolator(new DecelerateInterpolator())
                    .start();
        }
    }

    void setPaginationFolded(boolean folded) {
        if (id.shisen.app.ui.player.PlayerKeys.isTv() || host.findViewById(R.id.layout_tv_side_rail) != null) {
            return;
        }
        if (usesSplitPagination()) {
            if (isPaginationFolded == folded || tvSplitPageIndicator == null || tvSplitPageIndicator.getVisibility() != View.VISIBLE) {
                return;
            }
            isPaginationFolded = folded;
            animateSplitSideButton(btnSplitPrevPage, folded, currentPage > 1 ? 1.0f : 0.35f);
            animateSplitSideButton(btnSplitNextPage, folded, lastPaginationHasNext ? 1.0f : 0.35f);
            tvSplitPageIndicator.animate().cancel();
            tvSplitPageIndicator.animate()
                    .alpha(folded ? 0.70f : 1.0f)
                    .scaleX(folded ? 0.90f : 1.0f)
                    .scaleY(folded ? 0.90f : 1.0f)
                    .setDuration(folded ? 180 : 220)
                    .setInterpolator(new DecelerateInterpolator())
                    .start();
            return;
        }
        if (isPaginationFolded == folded || layoutPagination == null || layoutPagination.getVisibility() != View.VISIBLE) {
            return;
        }
        isPaginationFolded = folded;

        Transition transition = new AutoTransition()
                .setDuration(200)
                .setInterpolator(new DecelerateInterpolator(1.6f));
        TransitionManager.beginDelayedTransition(layoutPagination, transition);

        if (folded) {
            if (btnPrevPage != null) btnPrevPage.setVisibility(View.GONE);
            if (btnNextPage != null) btnNextPage.setVisibility(View.GONE);
            layoutPagination.animate()
                    .alpha(0.72f)
                    .scaleX(0.96f)
                    .scaleY(0.96f)
                    .setDuration(200)
                    .setInterpolator(new DecelerateInterpolator())
                    .start();
        } else {
            if (btnPrevPage != null) {
                btnPrevPage.setVisibility(View.VISIBLE);
                boolean canPrev = currentPage > 1;
                btnPrevPage.setEnabled(canPrev);
                btnPrevPage.setAlpha(canPrev ? 1.0f : 0.4f);
            }
            if (btnNextPage != null) {
                btnNextPage.setVisibility(View.VISIBLE);
            }
            layoutPagination.animate()
                    .alpha(1.0f)
                    .scaleX(1.0f)
                    .scaleY(1.0f)
                    .setDuration(220)
                    .setInterpolator(new DecelerateInterpolator())
                    .start();
        }
    }

    void updatePaginationUI(int currentCount, int pageSize) {
        updatePaginationUI(currentCount, pageSize, currentCount >= pageSize);
    }

    void updatePaginationUI(int currentCount, int pageSize, boolean hasNextPage) {
        lastPaginationCount = currentCount;
        lastPaginationPageSize = pageSize;
        lastPaginationHasNext = hasNextPage;
        lastPaginationVisible = true;
        mainHandler.removeCallbacks(expandPaginationRunnable);
        isPaginationFolded = false;

        // Tab Musim, Katalog & Genre: kontrol halaman hanya muncul saat daftar sudah di dasar
        MainActivity.MainTab currentTab = host.getCurrentTab();
        if (!host.isTokusatsuMode && (currentTab == MainActivity.MainTab.MUSIM
                || currentTab == MainActivity.MainTab.KATALOG || currentTab == MainActivity.MainTab.GENRE)
                && host.rvGrid != null && host.rvGrid.canScrollVertically(1)) {
            hideAllPaginationChrome();
            return;
        }

        DeviceNav deviceNav = host.getDeviceNav();
        if (usesSplitPagination()) {
            if (layoutPagination != null) layoutPagination.setVisibility(View.GONE);
            if (deviceNav != null) deviceNav.syncFabPaginationOffset();
            setSplitButtonsVisibility(View.VISIBLE);
            if (btnSplitPrevPage != null) {
                boolean canPrev = currentPage > 1;
                btnSplitPrevPage.setEnabled(canPrev);
                btnSplitPrevPage.setAlpha(canPrev ? 1.0f : 0.35f);
            }
            if (tvSplitPageIndicator != null) {
                tvSplitPageIndicator.setText(String.valueOf(currentPage));
                tvSplitPageIndicator.setAlpha(1.0f);
            }
            if (btnSplitNextPage != null) {
                btnSplitNextPage.setEnabled(hasNextPage);
                btnSplitNextPage.setAlpha(hasNextPage ? 1.0f : 0.35f);
            }
            return;
        }

        setSplitButtonsVisibility(View.GONE);
        if (layoutPagination == null) return;
        layoutPagination.setVisibility(View.VISIBLE);
        layoutPagination.setAlpha(1.0f);
        if (deviceNav != null) deviceNav.syncFabPaginationOffset();
        if (tvPageIndicator != null) {
            tvPageIndicator.setText(host.getString(R.string.page_indicator_format, currentPage));
        }
        boolean prevLostFocus = false;
        boolean nextLostFocus = false;
        if (btnPrevPage != null) {
            btnPrevPage.setText(host.getString(R.string.page_prev));
            btnPrevPage.setVisibility(View.VISIBLE);
            boolean canPrev = currentPage > 1;
            prevLostFocus = !canPrev && btnPrevPage.hasFocus();
            btnPrevPage.setEnabled(canPrev);
            btnPrevPage.setFocusable(canPrev);
            btnPrevPage.setAlpha(canPrev ? 1.0f : 0.4f);
        }
        if (btnNextPage != null) {
            btnNextPage.setText(host.getString(R.string.page_next));
            btnNextPage.setVisibility(View.VISIBLE);
            nextLostFocus = !hasNextPage && btnNextPage.hasFocus();
            btnNextPage.setEnabled(hasNextPage);
            btnNextPage.setFocusable(hasNextPage);
            btnNextPage.setAlpha(hasNextPage ? 1.0f : 0.4f);
        }
        if (id.shisen.app.ui.player.PlayerKeys.isTv() && (prevLostFocus || nextLostFocus)) {
            if (!host.focusFirstGridItem()) {
                if (prevLostFocus && btnNextPage != null && btnNextPage.isFocusable()) {
                    btnNextPage.requestFocus();
                } else if (nextLostFocus && btnPrevPage != null && btnPrevPage.isFocusable()) {
                    btnPrevPage.requestFocus();
                }
            }
        }
    }
}
