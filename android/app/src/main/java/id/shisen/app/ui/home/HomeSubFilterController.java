package id.shisen.app.ui.home;

import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

import id.shisen.app.R;
import id.shisen.app.data.db.MenatapDatabase;
import id.shisen.app.util.AnimeThemeManager;
import id.shisen.app.util.AppSettings;
import id.shisen.app.util.HapticHelper;
import id.shisen.app.util.TvFocusHelper;

/** Pengelola contextual bar, chip sub-filter (Airing/Jadwal/Katalog/Genre), dan ringkasan filter MainActivity. */
class HomeSubFilterController {

    private final MainActivity host;
    private LinearLayout layoutContextualBar;
    private TextView tvContextualTitle;
    private TextView btnClearHistoryAll;
    private TextView btnTokuFilter;
    private HorizontalScrollView scrollSubFilters;
    private LinearLayout layoutSubChips;

    HomeSubFilterController(MainActivity host) {
        this.host = host;
    }

    void bindViews() {
        layoutContextualBar = host.findViewById(R.id.layout_contextual_bar);
        tvContextualTitle = host.findViewById(R.id.tv_contextual_title);
        btnClearHistoryAll = host.findViewById(R.id.btn_clear_history_all);
        btnTokuFilter = host.findViewById(R.id.btn_toku_filter);
        scrollSubFilters = host.findViewById(R.id.scroll_sub_filters);
        layoutSubChips = host.findViewById(R.id.layout_sub_chips);
    }

    LinearLayout getContextualBar() {
        return layoutContextualBar;
    }

    TextView getClearHistoryAllButton() {
        return btnClearHistoryAll;
    }

    TextView getTokuFilterButton() {
        return btnTokuFilter;
    }

    HorizontalScrollView getScrollSubFilters() {
        return scrollSubFilters;
    }

    LinearLayout getLayoutSubChips() {
        return layoutSubChips;
    }

    void applyTheme(boolean isTv, int accent, boolean isLiquidGlass, boolean isAero, boolean isClassic) {
        if (!isTv && layoutContextualBar != null) {
            if (host.findViewById(R.id.layout_tv_side_rail) != null) {
                layoutContextualBar.setBackgroundColor(Color.TRANSPARENT);
            } else {
                int voidC = AnimeThemeManager.getVoidColor(host);
                int ctxTop = AnimeThemeManager.withAlpha(voidC, isLiquidGlass ? 0x73 : (isAero ? 0x99 : (isClassic ? 0x80 : 0xB3)));
                int ctxBot = AnimeThemeManager.withAlpha(voidC, 0x00);
                GradientDrawable ctxBg = new GradientDrawable(
                        GradientDrawable.Orientation.TOP_BOTTOM,
                        new int[]{ctxTop, ctxBot});
                AnimeThemeManager.applyBackgroundPreservingPadding(layoutContextualBar, ctxBg);
            }
        }
        if (btnClearHistoryAll != null) {
            if (!isTv) {
                AnimeThemeManager.applyBackgroundPreservingPadding(
                        btnClearHistoryAll, AnimeThemeManager.createFrostedGlassButtonDrawable(host, false));
            }
            updateContextualActionButtonColor();
        }
        if (btnTokuFilter != null) {
            AnimeThemeManager.applyBackgroundPreservingPadding(
                    btnTokuFilter,
                    isTv ? AnimeThemeManager.createTvFocusDrawable(host, false)
                            : AnimeThemeManager.createFrostedGlassButtonDrawable(host, false));
            btnTokuFilter.setTextColor(accent);
        }
    }

    void applyLayoutPadding(int padH, int padV) {
        if (scrollSubFilters != null) {
            scrollSubFilters.setPadding(padH, padV, padH, padV);
        }
    }

    void hideAll() {
        if (scrollSubFilters != null) scrollSubFilters.setVisibility(View.GONE);
        if (layoutContextualBar != null) layoutContextualBar.setVisibility(View.GONE);
    }

    void showFolderHeader(String folderName, int total) {
        showHistoryOrFavoriteBar(false, total, false);
        if (layoutContextualBar != null) layoutContextualBar.setVisibility(View.VISIBLE);
        if (tvContextualTitle != null && folderName != null) {
            tvContextualTitle.setText(host.getString(R.string.label_favorites_folder_title, folderName, total));
        }
    }

    void showHistoryOrFavoriteBar(boolean isHistory, int total, boolean isEmpty) {
        layoutContextualBar.setVisibility(View.VISIBLE);
        if (isHistory) {
            tvContextualTitle.setText(host.getString(R.string.label_history_title, total));
            btnClearHistoryAll.setText(host.getString(R.string.action_clear_all));
            btnClearHistoryAll.setVisibility(isEmpty ? View.GONE : View.VISIBLE);
            updateContextualActionButtonColor();
        } else {
            tvContextualTitle.setText(host.getString(R.string.label_favorites_title, total));
            btnClearHistoryAll.setVisibility(View.GONE);
            if (btnTokuFilter != null) btnTokuFilter.setVisibility(View.GONE);
        }
    }

    void showSearchHeader(String query, String pageSuffix) {
        layoutContextualBar.setVisibility(View.VISIBLE);
        tvContextualTitle.setText(host.getString(R.string.label_search_results_title, query, pageSuffix));
        btnClearHistoryAll.setVisibility(View.GONE);
        if (btnTokuFilter != null) btnTokuFilter.setVisibility(View.GONE);
    }

    void showContextualBarForFeed(MainActivity.MainTab tab, String selectedGenre) {
        if (tab == MainActivity.MainTab.KATALOG) {
            layoutContextualBar.setVisibility(View.VISIBLE);
            tvContextualTitle.setText(getCatalogFilterSummary());
            // Fork: tombol reset teks di bar kontekstual Katalog disembunyikan; reset lewat dialog filter
            btnClearHistoryAll.setVisibility(View.GONE);
        } else if (tab == MainActivity.MainTab.GENRE) {
            layoutContextualBar.setVisibility(View.VISIBLE);
            tvContextualTitle.setText(host.getString(R.string.label_genre_title, selectedGenre.toUpperCase(Locale.US)));
            btnClearHistoryAll.setText(R.string.action_select_genre);
            btnClearHistoryAll.setVisibility(View.VISIBLE);
            updateContextualActionButtonColor();
        } else {
            layoutContextualBar.setVisibility(View.GONE);
        }
    }

    void updateSubFilterUI(Object focusChipTag) {
        layoutSubChips.removeAllViews();

        if (host.isTokusatsuMode()) {
            if (host.getCurrentTokuTab() == MainActivity.TokuTab.KATALOG) {
                layoutContextualBar.setVisibility(View.VISIBLE);
                tvContextualTitle.setText(getTokuFilterSummary());
                if (btnTokuFilter != null) {
                    btnTokuFilter.setVisibility(View.VISIBLE);
                }
                btnClearHistoryAll.setText(host.getString(R.string.action_reset));
                btnClearHistoryAll.setVisibility(isTokuFilterActive() ? View.VISIBLE : View.GONE);
                updateContextualActionButtonColor();
            } else {
                if (layoutContextualBar != null) {
                    layoutContextualBar.setVisibility(View.GONE);
                }
                if (btnTokuFilter != null) {
                    btnTokuFilter.setVisibility(View.GONE);
                }
            }
            scrollSubFilters.setVisibility(View.GONE);
            return;
        }
        if (btnTokuFilter != null) {
            btnTokuFilter.setVisibility(View.GONE);
        }

        MainActivity.MainTab currentTab = host.getCurrentTab();
        if (currentTab == MainActivity.MainTab.AIRING) {
            layoutContextualBar.setVisibility(View.GONE);
            scrollSubFilters.setVisibility(View.VISIBLE);

            String[] lanes = {"ALL", "CUR", "PREV", "LONG"};
            String[] laneLabels = {
                    host.getString(R.string.lane_all),
                    host.getString(R.string.lane_cur),
                    host.getString(R.string.lane_prev),
                    host.getString(R.string.lane_long)
            };
            for (int i = 0; i < lanes.length; i++) {
                final String l = lanes[i];
                boolean isSelected = l.equalsIgnoreCase(host.selectedAiringLane);

                TextView chip = createSubFilterChip(laneLabels[i], isSelected);
                chip.setTag(l);
                chip.setOnClickListener(v -> {
                    HapticHelper.performClick(v);
                    host.selectedAiringLane = l;
                    host.resetPaginationPage();
                    updateSubFilterUI(l);
                    host.loadCurrentFeed();
                });
                layoutSubChips.addView(chip);
            }
        } else if (currentTab == MainActivity.MainTab.JADWAL) {
            layoutContextualBar.setVisibility(View.GONE);
            scrollSubFilters.setVisibility(View.VISIBLE);

            Calendar wibNow = Calendar.getInstance(TimeZone.getTimeZone("Asia/Jakarta"));
            int todayWib = wibNow.get(Calendar.DAY_OF_WEEK);
            String[] dayNames = host.getDayNames();

            for (int i = 0; i < dayNames.length; i++) {
                final int calDay = MainActivity.DAYS_CALENDAR[i];
                boolean isSelected = (calDay == host.selectedDayOfWeek);
                String label = dayNames[i] + (calDay == todayWib ? host.getString(R.string.day_today_suffix) : "");

                TextView chip = createSubFilterChip(label, isSelected);
                chip.setTag(calDay);
                chip.setOnClickListener(v -> {
                    HapticHelper.performClick(v);
                    host.selectedDayOfWeek = calDay;
                    host.resetPaginationPage();
                    updateSubFilterUI(calDay);
                    host.loadCurrentFeed();
                });
                layoutSubChips.addView(chip);
            }
            addChipDivider();
            TextView chipSort = createSubFilterChip(host.getString(R.string.schedule_sort_rating), host.scheduleSortByRating);
            chipSort.setTag("rating");
            chipSort.setOnClickListener(v -> {
                HapticHelper.performClick(v);
                host.scheduleSortByRating = !host.scheduleSortByRating;
                AppSettings.setScheduleSortByRating(host, host.scheduleSortByRating);
                updateSubFilterUI("rating");
                host.loadCurrentFeed();
            });
            layoutSubChips.addView(chipSort);
        } else if (currentTab == MainActivity.MainTab.KATALOG) {
            layoutContextualBar.setVisibility(View.VISIBLE);
            tvContextualTitle.setText(getCatalogFilterSummary());
            btnClearHistoryAll.setText(isCatalogFilterActive()
                    ? host.getString(R.string.action_reset)
                    : host.getString(R.string.action_filter));
            btnClearHistoryAll.setVisibility(View.VISIBLE);
            updateContextualActionButtonColor();
            scrollSubFilters.setVisibility(View.VISIBLE);

            TextView btnFilterDialog = createSubFilterChip("⚙ " + host.getString(R.string.action_filter), isCatalogFilterActive());
            btnFilterDialog.setOnClickListener(v -> {
                HapticHelper.performClick(v);
                CatalogFilterDialogs.showCatalogFilterDialog(host);
            });
            layoutSubChips.addView(btnFilterDialog);

            TextView btnGenreQuick = createSubFilterChip(
                    host.getFilterCatalogGenre().isEmpty()
                            ? host.getString(R.string.action_select_genre)
                            : host.getFilterCatalogGenre(),
                    !host.getFilterCatalogGenre().isEmpty());
            btnGenreQuick.setOnClickListener(v -> {
                HapticHelper.performClick(v);
                CatalogFilterDialogs.showGenreSelectorDialog(host);
            });
            layoutSubChips.addView(btnGenreQuick);
            addChipDivider();

            String[] sorts = {"popularity", "score", "latest", "trending", "az", "most_favorite"};
            String[] sortLabels = {
                    host.getString(R.string.sort_popular),
                    host.getString(R.string.sort_score),
                    host.getString(R.string.sort_recent),
                    host.getString(R.string.sort_trending),
                    host.getString(R.string.sort_alpha),
                    host.getString(R.string.sort_favorites)
            };
            for (int i = 0; i < sorts.length; i++) {
                final String s = sorts[i];
                boolean isSelected = s.equalsIgnoreCase(host.getFilterCatalogSort());

                TextView chip = createSubFilterChip(sortLabels[i], isSelected);
                chip.setTag(s);
                chip.setOnClickListener(v -> {
                    HapticHelper.performClick(v);
                    host.setFilterCatalogSort(s);
                    host.resetPaginationPage();
                    updateSubFilterUI(s);
                    host.loadCurrentFeed();
                });
                layoutSubChips.addView(chip);
            }
        } else if (currentTab == MainActivity.MainTab.GENRE) {
            layoutContextualBar.setVisibility(View.VISIBLE);
            tvContextualTitle.setText(host.getString(R.string.label_genre_title, host.selectedGenre.toUpperCase(Locale.US)));
            btnClearHistoryAll.setText(host.getString(R.string.action_select_genre));
            btnClearHistoryAll.setVisibility(View.VISIBLE);
            updateContextualActionButtonColor();
            scrollSubFilters.setVisibility(View.VISIBLE);

            TextView btnPickGenre = createSubFilterChip("🔍 " + host.getString(R.string.action_select_genre), true);
            btnPickGenre.setOnClickListener(v -> {
                HapticHelper.performClick(v);
                CatalogFilterDialogs.showGenreSelectorDialog(host);
            });
            layoutSubChips.addView(btnPickGenre);
            addChipDivider();

            String[] quickGenres = {
                    "Action", "Adventure", "Comedy", "Drama", "Fantasy", "Isekai",
                    "Magic", "Mecha", "Romance", "Sci-Fi", "Slice of Life", "Sports",
                    "Supernatural", "Thriller", "Psychological", "Horror", "Mystery"
            };
            for (String genre : quickGenres) {
                boolean isSelected = genre.equalsIgnoreCase(host.selectedGenre);

                TextView chip = createSubFilterChip(genre, isSelected);
                chip.setTag(genre);
                chip.setOnClickListener(v -> {
                    HapticHelper.performClick(v);
                    host.selectedGenre = genre;
                    host.resetPaginationPage();
                    updateSubFilterUI(genre);
                    host.loadCurrentFeed();
                });
                layoutSubChips.addView(chip);
            }
        } else if (currentTab == MainActivity.MainTab.FAVORIT) {
            layoutContextualBar.setVisibility(View.VISIBLE);
            scrollSubFilters.setVisibility(View.VISIBLE);
            List<MenatapDatabase.BookmarkFolder> folders = MenatapDatabase.getInstance(host).getBookmarkFolders();
            boolean stillExists = false;
            for (MenatapDatabase.BookmarkFolder f : folders) {
                if (f.id == host.selectedBookmarkFolderId) {
                    stillExists = true;
                    break;
                }
            }
            if (!stillExists) host.selectedBookmarkFolderId = MenatapDatabase.DEFAULT_FOLDER_ID;
            for (MenatapDatabase.BookmarkFolder folder : folders) {
                final long fid = folder.id;
                String label = (folder.name != null ? folder.name : host.getString(R.string.folder_default))
                        + " (" + folder.count + ")";
                TextView chip = createSubFilterChip(label, fid == host.selectedBookmarkFolderId);
                chip.setTag(fid);
                chip.setOnClickListener(v -> {
                    HapticHelper.performClick(v);
                    host.selectedBookmarkFolderId = fid;
                    host.resetPaginationPage();
                    updateSubFilterUI(fid);
                    host.loadCurrentFeed();
                });
                if (fid != MenatapDatabase.DEFAULT_FOLDER_ID) {
                    chip.setOnLongClickListener(v -> {
                        HapticHelper.performSelection(v);
                        host.showFolderActionsDialog(folder);
                        return true;
                    });
                }
                layoutSubChips.addView(chip);
            }
            TextView chipNew = createSubFilterChip("+ " + host.getString(R.string.folder_new), false);
            chipNew.setTag("new_folder");
            chipNew.setOnClickListener(v -> {
                HapticHelper.performClick(v);
                host.showFolderNameDialog(null);
            });
            layoutSubChips.addView(chipNew);
        } else {
            if (layoutContextualBar != null) {
                layoutContextualBar.setVisibility(View.GONE);
            }
            scrollSubFilters.setVisibility(View.GONE);
        }

        if (focusChipTag != null && id.shisen.app.ui.player.PlayerKeys.isTv()) {
            for (int i = 0; i < layoutSubChips.getChildCount(); i++) {
                View child = layoutSubChips.getChildAt(i);
                if (child != null && focusChipTag.equals(child.getTag())) {
                    child.requestFocus();
                    break;
                }
            }
        }
    }

    private void addChipDivider() {
        float density = host.getResources().getDisplayMetrics().density;
        View div = new View(host);
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                (int) (1.5 * density),
                (int) (18 * density)
        );
        dLp.setMargins((int) (4 * density), 0, (int) (8 * density), 0);
        div.setLayoutParams(dLp);
        div.setBackgroundColor(AnimeThemeManager.getBorderColor(host));
        layoutSubChips.addView(div);
    }

    boolean isCatalogFilterActive() {
        return !"popularity".equals(host.getFilterCatalogSort()) ||
                !host.getFilterCatalogYear().isEmpty() ||
                !host.getFilterCatalogSeason().isEmpty() ||
                !host.getFilterCatalogMonth().isEmpty() ||
                !host.getFilterCatalogType().isEmpty() ||
                !host.getFilterCatalogStatus().isEmpty() ||
                !host.getFilterCatalogGenre().isEmpty();
    }

    String getCatalogFilterSummary() {
        List<String> parts = new ArrayList<>();
        String sort = host.getFilterCatalogSort();
        if ("score".equals(sort)) parts.add(host.getString(R.string.sort_score).toUpperCase(Locale.US));
        else if ("latest".equals(sort)) parts.add(host.getString(R.string.sort_recent).toUpperCase(Locale.US));
        else if ("trending".equals(sort)) parts.add(host.getString(R.string.sort_trending).toUpperCase(Locale.US));
        else if ("az".equals(sort)) parts.add(host.getString(R.string.sort_alpha).toUpperCase(Locale.US));
        else if ("most_favorite".equals(sort)) parts.add(host.getString(R.string.sort_favorites).toUpperCase(Locale.US));
        else parts.add(host.getString(R.string.sort_popular).toUpperCase(Locale.US));

        String genre = host.getFilterCatalogGenre();
        if (!genre.isEmpty()) parts.add(genre.toUpperCase(Locale.US));

        String year = host.getFilterCatalogYear();
        if (!year.isEmpty()) parts.add(year.toUpperCase(Locale.US));
        String season = host.getFilterCatalogSeason();
        if (!season.isEmpty()) {
            if ("spring".equals(season)) parts.add(host.getString(R.string.season_spring).toUpperCase(Locale.US));
            else if ("summer".equals(season)) parts.add(host.getString(R.string.season_summer).toUpperCase(Locale.US));
            else if ("fall".equals(season)) parts.add(host.getString(R.string.season_fall).toUpperCase(Locale.US));
            else if ("winter".equals(season)) parts.add(host.getString(R.string.season_winter).toUpperCase(Locale.US));
            else parts.add(season.toUpperCase(Locale.US));
        }
        String month = host.getFilterCatalogMonth();
        if (!month.isEmpty()) {
            int[] monthRes = {
                    0,
                    R.string.month_1, R.string.month_2, R.string.month_3, R.string.month_4,
                    R.string.month_5, R.string.month_6, R.string.month_7, R.string.month_8,
                    R.string.month_9, R.string.month_10, R.string.month_11, R.string.month_12
            };
            try {
                int mi = Integer.parseInt(month);
                if (mi >= 1 && mi <= 12) {
                    String raw = host.getString(monthRes[mi]);
                    int parenIdx = raw.indexOf(" (");
                    parts.add((parenIdx > 0 ? raw.substring(0, parenIdx) : raw).toUpperCase(Locale.US));
                }
            } catch (Exception ignored) {}
        }
        String type = host.getFilterCatalogType();
        if (!type.isEmpty()) parts.add(type.toUpperCase(Locale.US));
        String status = host.getFilterCatalogStatus();
        if (!status.isEmpty()) {
            parts.add("releasing".equals(status)
                    ? host.getString(R.string.status_airing).toUpperCase(Locale.US)
                    : host.getString(R.string.status_finished).toUpperCase(Locale.US));
        }
        return host.getString(R.string.badge_catalog).toUpperCase(Locale.US) + ": " + TextUtils.join(" · ", parts);
    }

    boolean isTokuFilterActive() {
        return !"Semua".equalsIgnoreCase(host.getSelectedTokuCategory()) ||
                !"ALL".equalsIgnoreCase(host.getSelectedTokuFormat()) ||
                !"ALL".equalsIgnoreCase(host.getSelectedTokuStatus());
    }

    private String getTokuFormatLabel(String format) {
        if ("TV".equalsIgnoreCase(format)) return host.getString(R.string.toku_format_series);
        if ("MOVIE".equalsIgnoreCase(format)) return host.getString(R.string.toku_format_movie);
        if ("SPECIAL".equalsIgnoreCase(format)) return host.getString(R.string.toku_format_special);
        return host.getString(R.string.toku_format_all);
    }

    private String getTokuStatusLabel(String status) {
        if ("ONGOING".equalsIgnoreCase(status)) return host.getString(R.string.toku_status_ongoing);
        if ("FINISHED".equalsIgnoreCase(status)) return host.getString(R.string.status_finished);
        return host.getString(R.string.toku_format_all);
    }

    String getTokuFilterSummary() {
        List<String> parts = new ArrayList<>();
        String cat = host.getSelectedTokuCategory();
        String fmt = host.getSelectedTokuFormat();
        String status = host.getSelectedTokuStatus();
        if (!"Semua".equalsIgnoreCase(cat)) {
            parts.add(cat.toUpperCase(Locale.US));
        }
        if (!"ALL".equalsIgnoreCase(fmt)) {
            parts.add(getTokuFormatLabel(fmt).toUpperCase(Locale.US));
        }
        if (!"ALL".equalsIgnoreCase(status)) {
            parts.add(getTokuStatusLabel(status).toUpperCase(Locale.US));
        }
        if (parts.isEmpty()) {
            parts.add(host.getString(R.string.toku_format_all).toUpperCase(Locale.US));
        }
        return host.getString(R.string.toku_badge_catalog).toUpperCase(Locale.US) + ": " + TextUtils.join(" · ", parts);
    }

    TextView createSubFilterChip(String text, boolean isSelected) {
        float density = host.getResources().getDisplayMetrics().density;
        TextView chip = new TextView(host);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        lp.setMarginEnd(Math.round(8f * density));
        chip.setLayoutParams(lp);
        chip.setMinHeight(Math.round(40f * density));
        chip.setMaxLines(1);
        chip.setEllipsize(TextUtils.TruncateAt.END);
        chip.setText(text);
        chip.setTextSize(11.5f);
        chip.setGravity(Gravity.CENTER);
        chip.setFocusable(true);
        chip.setClickable(true);
        TvFocusHelper.attachFocusScale(chip, 1.06f);

        chip.setSelected(isSelected);
        if (isSelected) {
            chip.setBackground(AnimeThemeManager.createChipDrawable(host, true));
            chip.setTextColor(AnimeThemeManager.getOnAccentTextColor(host));
            chip.setTypeface(null, Typeface.BOLD);
        } else {
            chip.setBackground(AnimeThemeManager.createChipDrawable(host, false));
            chip.setTextColor(AnimeThemeManager.isLiquidGlassTheme(host)
                    ? 0xFFDCEEFB
                    : ContextCompat.getColor(host, R.color.text_frost_subtle));
            chip.setTypeface(null, Typeface.NORMAL);
        }
        int padH = Math.round(12f * density);
        int padV = Math.round(8f * density);
        chip.setPadding(padH, padV, padH, padV);
        return chip;
    }

    void updateContextualActionButtonColor() {
        if (btnClearHistoryAll == null) return;
        boolean isHistoryDanger = host.isTokusatsuMode()
                ? (host.getCurrentTokuTab() == MainActivity.TokuTab.RIWAYAT)
                : (host.getCurrentTab() == MainActivity.MainTab.RIWAYAT);
        btnClearHistoryAll.setTextColor(isHistoryDanger ? 0xFFF87171 : AnimeThemeManager.getPrimaryAccentColor(host));
    }
}
