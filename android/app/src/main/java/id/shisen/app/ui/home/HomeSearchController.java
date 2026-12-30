package id.shisen.app.ui.home;

import android.content.Context;
import android.content.res.ColorStateList;
import android.os.Handler;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;

import id.shisen.app.R;
import id.shisen.app.ui.player.PlayerKeys;
import id.shisen.app.util.AnimeThemeManager;
import id.shisen.app.util.HapticHelper;
import id.shisen.app.util.MotionHelper;

/** Pengelola fluid searchbar, TextWatcher debounce, navigasi D-Pad search, dan keyboard. */
class HomeSearchController {

    private final MainActivity host;
    private final Handler mainHandler;

    private LinearLayout layoutTopNormal;
    private View btnSearchTrigger;
    private LinearLayout layoutTopSearchFluid;
    private ImageButton btnCollapseSearch;
    private EditText etSearch;
    private ImageView btnClearSearch;

    private Runnable searchDebounceRunnable;
    private boolean suppressSearchWatch = false;
    private boolean isSearchExpanded = false;

    HomeSearchController(MainActivity host, Handler mainHandler) {
        this.host = host;
        this.mainHandler = mainHandler;
    }

    void bindViews() {
        layoutTopNormal = host.findViewById(R.id.layout_top_normal);
        btnSearchTrigger = host.findViewById(R.id.btn_search_trigger);
        MotionHelper.attachLiquidGlassTouch(btnSearchTrigger);
        layoutTopSearchFluid = host.findViewById(R.id.layout_top_search_fluid);
        btnCollapseSearch = host.findViewById(R.id.btn_collapse_search);
        etSearch = host.findViewById(R.id.et_search);
        btnClearSearch = host.findViewById(R.id.btn_clear_search);
    }

    View getSearchTrigger() {
        return btnSearchTrigger;
    }

    boolean isExpanded() {
        return isSearchExpanded;
    }

    boolean hasQueryOrExpanded() {
        return isSearchExpanded || (etSearch != null && etSearch.getText().length() > 0);
    }

    String getQuery() {
        return etSearch != null ? etSearch.getText().toString().trim() : "";
    }

    String getRawQuery() {
        return etSearch != null ? etSearch.getText().toString() : "";
    }

    void updateHint(boolean isTokusatsuMode) {
        if (etSearch != null) {
            etSearch.setHint(isTokusatsuMode ? R.string.toku_search_hint : R.string.menu_search);
        }
    }

    void restoreQueryBeforeListeners(String savedSearch) {
        if (etSearch != null && !savedSearch.isEmpty()) {
            etSearch.setText(savedSearch);
            etSearch.setSelection(savedSearch.length());
        }
        if (btnClearSearch != null) {
            btnClearSearch.setVisibility(savedSearch.trim().isEmpty() ? View.GONE : View.VISIBLE);
        }
    }

    void restoreExpandedState(boolean wasSearchExpanded) {
        if (!wasSearchExpanded) return;
        isSearchExpanded = true;
        if (layoutTopNormal != null) layoutTopNormal.setVisibility(View.GONE);
        if (layoutTopSearchFluid != null) {
            layoutTopSearchFluid.setVisibility(View.VISIBLE);
            layoutTopSearchFluid.setAlpha(1.0f);
        }
    }

    void applyTheme(boolean isTv, boolean isLiquidGlassTheme, int accent, int headerIconTint) {
        if (btnSearchTrigger != null) {
            int searchIconTint = isLiquidGlassTheme ? headerIconTint : accent;
            if (btnSearchTrigger instanceof ImageView) {
                // Layout ikon polos (tanpa kapsul teks): cukup tint ikon
                ((ImageView) btnSearchTrigger).setImageTintList(ColorStateList.valueOf(searchIconTint));
            } else {
                if (btnSearchTrigger instanceof ViewGroup) {
                    ViewGroup triggerGroup = (ViewGroup) btnSearchTrigger;
                    for (int i = 0; i < triggerGroup.getChildCount(); i++) {
                        View child = triggerGroup.getChildAt(i);
                        if (child instanceof ImageView) {
                            ((ImageView) child).setImageTintList(ColorStateList.valueOf(searchIconTint));
                        }
                    }
                }
                AnimeThemeManager.applyBackgroundPreservingPadding(
                        btnSearchTrigger,
                        isTv ? AnimeThemeManager.createTvFocusDrawable(host, false)
                                : AnimeThemeManager.createSaoHeaderSearchDrawable(host, false));
            }
        }
        if (btnCollapseSearch != null) {
            btnCollapseSearch.setImageTintList(
                    ColorStateList.valueOf(isLiquidGlassTheme ? headerIconTint : accent));
            if (isTv) {
                AnimeThemeManager.applyBackgroundPreservingPadding(
                        btnCollapseSearch, AnimeThemeManager.createTvFocusDrawable(host, false));
            }
        }
        if (layoutTopSearchFluid != null) {
            layoutTopSearchFluid.setBackground(null);
            if (isTv) {
                View searchInputBox = host.findViewById(R.id.layout_search_input_box);
                AnimeThemeManager.applyBackgroundPreservingPadding(
                        searchInputBox != null ? searchInputBox : layoutTopSearchFluid,
                        AnimeThemeManager.createSearchCapsuleDrawable(host));
            } else if (layoutTopSearchFluid.getChildCount() > 1) {
                View searchInputBox = layoutTopSearchFluid.getChildAt(1);
                if (searchInputBox != null) {
                    AnimeThemeManager.applyBackgroundPreservingPadding(
                            searchInputBox, AnimeThemeManager.createSaoHeaderSearchDrawable(host, true));
                }
            }
        }
    }

    void setupListeners() {
        btnSearchTrigger.setOnClickListener(v -> {
            HapticHelper.performClick(v);
            expandFluidSearch();
        });

        btnCollapseSearch.setOnClickListener(v -> {
            HapticHelper.performClick(v);
            collapseFluidSearch();
        });

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                String q = s.toString().trim();
                btnClearSearch.setVisibility(q.isEmpty() ? View.GONE : View.VISIBLE);

                cancelPendingDebounce();
                if (suppressSearchWatch) return;
                if (!q.isEmpty() && q.length() >= 2) {
                    searchDebounceRunnable = () -> {
                        if (!host.isFinishing() && !host.isDestroyed()) {
                            host.performSearch(q);
                        }
                    };
                    mainHandler.postDelayed(searchDebounceRunnable, 500);
                } else if (before > 0 && q.isEmpty()) {
                    host.paginationController.resetPage();
                    host.updateTabsUI();
                    host.updateSubFilterUI();
                    host.loadCurrentFeed();
                }
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });

        btnClearSearch.setOnClickListener(v -> {
            HapticHelper.performClick(v);
            if (etSearch != null) {
                etSearch.requestFocus();
                etSearch.setText("");
            }
        });

        etSearch.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE) {
                String q = etSearch.getText().toString().trim();
                if (!q.isEmpty()) {
                    hideKeyboard();
                    host.focusGridOnNextLoad = true;
                    host.performSearch(q);
                }
                return true;
            }
            return false;
        });

        etSearch.setOnKeyListener((v, keyCode, event) -> {
            if (event.getAction() == KeyEvent.ACTION_DOWN) {
                if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                    hideKeyboard();
                    if (host.focusFirstGridItem()) {
                        return true;
                    }
                    if (host.rvGrid != null) {
                        return host.rvGrid.requestFocus();
                    }
                } else if (keyCode == KeyEvent.KEYCODE_DPAD_UP) {
                    return true;
                } else if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
                    int sel = etSearch.getSelectionStart();
                    if (sel <= 0 && btnCollapseSearch != null) {
                        btnCollapseSearch.requestFocus();
                        return true;
                    }
                } else if (keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER) {
                    String q = etSearch.getText().toString().trim();
                    if (!q.isEmpty()) {
                        hideKeyboard();
                        host.focusGridOnNextLoad = true;
                        host.performSearch(q);
                        return true;
                    }
                }
            }
            return false;
        });

        if (btnCollapseSearch != null) {
            btnCollapseSearch.setOnKeyListener((v, keyCode, event) -> {
                if (event.getAction() == KeyEvent.ACTION_DOWN) {
                    if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
                        etSearch.requestFocus();
                        return true;
                    } else if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                        hideKeyboard();
                        if (host.focusFirstGridItem()) {
                            return true;
                        }
                    } else if (keyCode == KeyEvent.KEYCODE_DPAD_UP) {
                        return true;
                    } else if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
                        if (host.deviceNav != null) {
                            View railSearch = host.findViewById(R.id.btn_search_trigger);
                            if (railSearch != null) {
                                railSearch.requestFocus();
                                return true;
                            }
                        }
                    }
                }
                return false;
            });
        }
    }

    void expandFluidSearch() {
        if (isSearchExpanded) return;
        isSearchExpanded = true;
        if (host.deviceNav != null) host.deviceNav.onTabChanged(host.getCurrentTab());

        layoutTopNormal.animate().cancel();
        layoutTopNormal.animate()
                .alpha(0f)
                .setDuration(150)
                .withEndAction(() -> layoutTopNormal.setVisibility(View.GONE))
                .start();

        layoutTopSearchFluid.animate().cancel();
        layoutTopSearchFluid.setVisibility(View.VISIBLE);
        layoutTopSearchFluid.setAlpha(0f);
        if (MotionHelper.isLiquidGlassMotionActive(host)) {
            layoutTopSearchFluid.setScaleX(0.94f);
            layoutTopSearchFluid.animate()
                    .alpha(1.0f)
                    .scaleX(1.0f)
                    .setDuration(420L)
                    .setInterpolator(MotionHelper.LIQUID_SPRING)
                    .withLayer()
                    .start();
            View searchBox = PlayerKeys.isTv()
                    ? host.findViewById(R.id.layout_search_input_box)
                    : (layoutTopSearchFluid.getChildCount() > 1
                            ? layoutTopSearchFluid.getChildAt(1)
                            : layoutTopSearchFluid);
            View sheenTarget = searchBox != null ? searchBox : layoutTopSearchFluid;
            sheenTarget.post(() -> MotionHelper.playGlassSheen(sheenTarget, true));
        } else {
            layoutTopSearchFluid.setScaleX(1.0f);
            layoutTopSearchFluid.animate().alpha(1.0f).setDuration(200).start();
        }

        etSearch.requestFocus();
        mainHandler.postDelayed(this::showKeyboard, 100);
    }

    void collapseFluidSearch() {
        collapseSearchInternal(true);
    }

    void collapseSearchInternal(boolean reloadIfCleared) {
        cancelPendingDebounce();
        boolean wasExpanded = isSearchExpanded;
        isSearchExpanded = false;
        hideKeyboard();

        String prevQuery = etSearch != null ? etSearch.getText().toString().trim() : "";
        if (etSearch != null && etSearch.getText().length() > 0) {
            suppressSearchWatch = true;
            etSearch.setText("");
            suppressSearchWatch = false;
        }

        if (wasExpanded && layoutTopSearchFluid != null && layoutTopNormal != null) {
            layoutTopSearchFluid.animate().cancel();
            layoutTopSearchFluid.animate()
                    .alpha(0f)
                    .setDuration(150)
                    .withEndAction(() -> {
                        layoutTopSearchFluid.setVisibility(View.GONE);
                        layoutTopSearchFluid.setScaleX(1.0f);
                    })
                    .start();

            layoutTopNormal.animate().cancel();
            layoutTopNormal.setVisibility(View.VISIBLE);
            layoutTopNormal.setAlpha(0f);
            layoutTopNormal.animate().alpha(1.0f).setDuration(200).start();
        }

        if (reloadIfCleared && !prevQuery.isEmpty()) {
            host.paginationController.resetPage();
            host.updateTabsUI();
            host.updateSubFilterUI();
            host.loadCurrentFeed();
        }

        if (wasExpanded && PlayerKeys.isTv()) {
            View activeNav = host.tabModeController.getActiveNavView();
            if (activeNav != null) {
                activeNav.post(activeNav::requestFocus);
            }
        }
    }

    void cancelPendingDebounce() {
        if (searchDebounceRunnable != null) {
            mainHandler.removeCallbacks(searchDebounceRunnable);
            searchDebounceRunnable = null;
        }
    }

    void showKeyboard() {
        if (host.isFinishing() || host.isDestroyed() || etSearch == null) return;
        InputMethodManager imm = (InputMethodManager) host.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.showSoftInput(etSearch, InputMethodManager.SHOW_IMPLICIT);
        }
    }

    void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) host.getSystemService(Context.INPUT_METHOD_SERVICE);
        View focus = host.getCurrentFocus();
        if (imm != null && focus != null) {
            imm.hideSoftInputFromWindow(focus.getWindowToken(), 0);
        }
    }

    /** Menangani navigasi D-Pad saat fluid searchbar aktif; return null jika tidak ditangani. */
    Boolean handleDispatchKeyEvent(int keyCode, View focus) {
        if (!isSearchExpanded) return null;
        if (focus == etSearch || focus == btnCollapseSearch || focus == btnClearSearch) {
            if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                hideKeyboard();
                if (host.focusFirstGridItem()) {
                    return true;
                }
                if (host.rvGrid != null) {
                    return host.rvGrid.requestFocus();
                }
            } else if (keyCode == KeyEvent.KEYCODE_DPAD_UP) {
                return true;
            }
        }
        if (keyCode == KeyEvent.KEYCODE_DPAD_UP && host.isFocusInTopGridRow(focus)) {
            if (etSearch != null && etSearch.requestFocus()) {
                return true;
            }
        }
        return null;
    }
}
