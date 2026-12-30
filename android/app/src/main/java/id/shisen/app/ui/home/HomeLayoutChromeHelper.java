package id.shisen.app.ui.home;

import android.text.TextUtils;
import android.util.TypedValue;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.recyclerview.widget.GridLayoutManager;

import id.shisen.app.R;
import id.shisen.app.ui.adapter.AnimeAdapter;
import id.shisen.app.ui.player.PlayerKeys;
import id.shisen.app.util.AppSettings;

/** Pengelola tata letak chrome Mobile, kepadatan header portrait, sinkronisasi adapter, & span RecyclerView. */
class HomeLayoutChromeHelper {

    private final MainActivity host;

    HomeLayoutChromeHelper(MainActivity host) {
        this.host = host;
    }

    /** Menyesuaikan tipografi header, jarak, & tombol split sesuai 4 mode tata letak Mobile. */
    void applyLayoutModeChrome() {
        if (PlayerKeys.isTv()) return;
        String mode = AppSettings.getUiLayoutMode(host);
        boolean isEditorial = AppSettings.LAYOUT_EDITORIAL.equals(mode);
        boolean isCompact = AppSettings.LAYOUT_COMPACT.equals(mode);
        boolean isShelf = AppSettings.LAYOUT_SHELF.equals(mode);
        boolean hasSidebar = host.findViewById(R.id.layout_tv_side_rail) != null;
        float d = host.getResources().getDisplayMetrics().density;

        if (host.tvAppLogo != null && !hasSidebar) {
            host.tvAppLogo.setTextSize(TypedValue.COMPLEX_UNIT_SP,
                    isEditorial ? 17f : (isCompact ? 14.5f : 16f));
            host.tvAppLogo.setLetterSpacing(isEditorial ? 0.16f : (isCompact ? 0.06f : (isShelf ? 0.09f : 0.10f)));
        }
        if (host.tvAppLogoKanji != null && !hasSidebar) {
            boolean hasKanji = !TextUtils.isEmpty(host.getString(R.string.app_logo_kanji));
            int screenWidthDp = Math.round(host.getResources().getDisplayMetrics().widthPixels / d);
            host.tvAppLogoKanji.setVisibility((!isCompact && hasKanji && screenWidthDp >= 350) ? View.VISIBLE : View.GONE);
        }
        if (!hasSidebar) {
            int screenWidthDp = Math.round(host.getResources().getDisplayMetrics().widthPixels / d);
            updatePortraitHeaderCompactness(screenWidthDp, d);
        }
        if (host.tvCurrentMenuBadge != null) {
            host.tvCurrentMenuBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP,
                    isEditorial ? 9.5f : (isCompact ? 8.5f : 9f));
            host.tvCurrentMenuBadge.setLetterSpacing(isEditorial ? 0.09f : (isCompact ? 0.04f : 0.06f));
        }
        host.subFilterController.applyLayoutPadding(
                Math.round(12f * d),
                Math.round((isCompact ? 2f : (isEditorial || isShelf ? 6f : 5f)) * d));
        host.paginationController.applySplitSize(Math.round(44f * d));
    }

    /** Mencegah overflow header portrait pada layar sempit (320-399dp) dengan tombol cari ikon ringkas. */
    void updatePortraitHeaderCompactness(int availWidthDp, float density) {
        View btnSearchTrigger = host.searchController.getSearchTrigger();
        if (btnSearchTrigger == null || PlayerKeys.isTv()) return;
        if (!(btnSearchTrigger instanceof android.view.ViewGroup)) return; // ikon polos tanpa label
        boolean showSearchLabel = availWidthDp >= 400;
        android.view.ViewGroup triggerGroup = (android.view.ViewGroup) btnSearchTrigger;
        for (int i = 0; i < triggerGroup.getChildCount(); i++) {
            View child = triggerGroup.getChildAt(i);
            if (child instanceof TextView) {
                child.setVisibility(showSearchLabel ? View.VISIBLE : View.GONE);
            }
        }
        int padH = Math.round((showSearchLabel ? 8f : 0f) * density);
        int padV = Math.round(6f * density);
        if (btnSearchTrigger.getPaddingLeft() != padH || btnSearchTrigger.getPaddingTop() != padV) {
            btnSearchTrigger.setPadding(padH, padV, padH, padV);
        }
    }

    void syncAdapterLayoutMode(boolean clearPool) {
        if (PlayerKeys.isTv() || host.gridAdapter == null) return;
        if (clearPool && host.rvGrid != null) {
            host.rvGrid.getRecycledViewPool().clear();
        }
        if (host.rvGrid != null && host.rvGrid.getLayoutManager() instanceof GridLayoutManager) {
            GridLayoutManager glm = (GridLayoutManager) host.rvGrid.getLayoutManager();
            int nextSpan = calculateGridSpan();
            if (glm.getSpanCount() != nextSpan) {
                glm.setSpanCount(nextSpan);
            }
        }
        host.gridAdapter.setLayoutMode(
                AppSettings.getUiLayoutMode(host),
                host.shouldAllowSwimlanesForCurrentFeed());
    }

    int calculateGridSpan() {
        float density = host.getResources().getDisplayMetrics().density;
        int widthDp = (int) (host.getResources().getDisplayMetrics().widthPixels / density);
        if (host.deviceNav != null) {
            return host.deviceNav.getGridSpan(widthDp);
        }
        if (widthDp >= 920) return 5;
        if (widthDp >= 640) return 4;
        if (widthDp >= 480) return 3;
        return 2;
    }

    void setupRecyclerView() {
        if (host.gridAdapter == null) {
            host.gridAdapter = new AnimeAdapter(host);
        }
        host.gridAdapter.setOnSwimlaneMoreClickListener(tag -> {
            if ("schedule".equals(tag)) {
                host.selectMenuItem(MainActivity.MainTab.JADWAL);
            } else if ("airing".equals(tag)) {
                host.selectMenuItem(MainActivity.MainTab.AIRING);
            } else {
                host.selectMenuItem(MainActivity.MainTab.KATALOG);
            }
        });
        host.gridAdapter.setOnAnimeLongClickListener(anime -> {
            if (host.currentTab == MainActivity.MainTab.FAVORIT && anime != null) {
                host.showMoveToFolderDialog(anime);
            }
        });
        host.gridAdapter.setLayoutMode(
                AppSettings.getUiLayoutMode(host),
                host.shouldAllowSwimlanesForCurrentFeed());
        int gridSpan = calculateGridSpan();
        GridLayoutManager glm = new GridLayoutManager(host, gridSpan);
        glm.setSpanSizeLookup(new GridLayoutManager.SpanSizeLookup() {
            @Override
            public int getSpanSize(int position) {
                int type = host.gridAdapter.getItemViewType(position);
                if (type == AnimeAdapter.VIEW_TYPE_HERO
                        || type == AnimeAdapter.VIEW_TYPE_HEADER
                        || type == AnimeAdapter.VIEW_TYPE_SWIMLANE
                        || type == AnimeAdapter.VIEW_TYPE_CONTINUE_ROW
                        || type == AnimeAdapter.VIEW_TYPE_EPISODE_ROW) {
                    return glm.getSpanCount();
                }
                return 1;
            }
        });
        host.rvGrid.setLayoutManager(glm);
        host.rvGrid.setItemViewCacheSize(12);
        host.rvGrid.setAdapter(host.gridAdapter);
        host.applyMotionPreference();

        host.paginationController.attachScrollListener(host.rvGrid);
    }
}
