package id.shisen.app.ui.home;

import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import id.shisen.app.R;
import id.shisen.app.data.service.TokuplayClient;
import id.shisen.app.ui.player.PlayerKeys;
import id.shisen.app.util.AnimeThemeManager;
import id.shisen.app.util.AppSettings;
import id.shisen.app.util.HapticHelper;
import id.shisen.app.util.TvFocusHelper;

/** Dialog filter katalog (Anime & Tokusatsu), pemilih genre, serta daftar genre Tatap. */
public final class CatalogFilterDialogs {

    private CatalogFilterDialogs() {}

    public static class GenreItem {
        public final String title;
        public final String slug;

        public GenreItem(String title, String slug) {
            this.title = title;
            this.slug = slug;
        }
    }

    // Complete 90+ Genre List (Full Tatap Parity, Zero-Tolerance Hentai)
    public static final List<GenreItem> TATAP_GENRES = Arrays.asList(
            new GenreItem("Action", "action"),
            new GenreItem("Action & Adventure", "action-adventure"),
            new GenreItem("Adult Cast", "adult-cast"),
            new GenreItem("Adventure", "adventure"),
            new GenreItem("Animation", "animation"),
            new GenreItem("Anthropomorphic", "anthropomorphic"),
            new GenreItem("Avant Garde", "avant-garde"),
            new GenreItem("Award Winning", "award-winning"),
            new GenreItem("Boys Love", "boys-love"),
            new GenreItem("Cars", "cars"),
            new GenreItem("CGDCT", "cgdct"),
            new GenreItem("Childcare", "childcare"),
            new GenreItem("Combat Sports", "combat-sports"),
            new GenreItem("Comedy", "comedy"),
            new GenreItem("Crossdressing", "crossdressing"),
            new GenreItem("Delinquents", "delinquents"),
            new GenreItem("Dementia", "dementia"),
            new GenreItem("Demons", "demons"),
            new GenreItem("Detective", "detective"),
            new GenreItem("Drama", "drama"),
            new GenreItem("Ecchi", "ecchi"),
            new GenreItem("Educational", "educational"),
            new GenreItem("Fantasy", "fantasy"),
            new GenreItem("Gag Humor", "gag-humor"),
            new GenreItem("Game", "game"),
            new GenreItem("Girls Love", "girls-love"),
            new GenreItem("Gore", "gore"),
            new GenreItem("Gourmet", "gourmet"),
            new GenreItem("Harem", "harem"),
            new GenreItem("High Stakes Game", "high-stakes-game"),
            new GenreItem("Historical", "historical"),
            new GenreItem("Horror", "horror"),
            new GenreItem("Idols (Female)", "idols-female"),
            new GenreItem("Idols (Male)", "idols-male"),
            new GenreItem("Isekai", "isekai"),
            new GenreItem("Iyashikei", "iyashikei"),
            new GenreItem("Josei", "josei"),
            new GenreItem("Kids", "kids"),
            new GenreItem("Love Polygon", "love-polygon"),
            new GenreItem("Love Status Quo", "love-status-quo"),
            new GenreItem("Magic", "magic"),
            new GenreItem("Mahou Shoujo", "mahou-shoujo"),
            new GenreItem("Martial Arts", "martial-arts"),
            new GenreItem("Mecha", "mecha"),
            new GenreItem("Medical", "medical"),
            new GenreItem("Military", "military"),
            new GenreItem("Music", "music"),
            new GenreItem("Mystery", "mystery"),
            new GenreItem("Mythology", "mythology"),
            new GenreItem("Organized Crime", "organized-crime"),
            new GenreItem("Otaku Culture", "otaku-culture"),
            new GenreItem("Parody", "parody"),
            new GenreItem("Performing Arts", "performing-arts"),
            new GenreItem("Pets", "pets"),
            new GenreItem("Police", "police"),
            new GenreItem("Psychological", "psychological"),
            new GenreItem("Racing", "racing"),
            new GenreItem("Reincarnation", "reincarnation"),
            new GenreItem("Reverse Harem", "reverse-harem"),
            new GenreItem("Romance", "romance"),
            new GenreItem("Samurai", "samurai"),
            new GenreItem("School", "school"),
            new GenreItem("Sci-Fi", "sci-fi"),
            new GenreItem("Sci-Fi & Fantasy", "sci-fi-fantasy"),
            new GenreItem("Seinen", "seinen"),
            new GenreItem("Shoujo", "shoujo"),
            new GenreItem("Shoujo Ai", "shoujo-ai"),
            new GenreItem("Shounen", "shounen"),
            new GenreItem("Shounen Ai", "shounen-ai"),
            new GenreItem("Showbiz", "showbiz"),
            new GenreItem("Slice of Life", "slice-of-life"),
            new GenreItem("Space", "space"),
            new GenreItem("Sports", "sports"),
            new GenreItem("Strategy Game", "strategy-game"),
            new GenreItem("Supernatural", "supernatural"),
            new GenreItem("Super Power", "super-power"),
            new GenreItem("Survival", "survival"),
            new GenreItem("Suspense", "suspense"),
            new GenreItem("Team Sports", "team-sports"),
            new GenreItem("Thriller", "thriller"),
            new GenreItem("Time Travel", "time-travel"),
            new GenreItem("Urban Fantasy", "urban-fantasy"),
            new GenreItem("Vampire", "vampire"),
            new GenreItem("Video Game", "video-game"),
            new GenreItem("Villainess", "villainess"),
            new GenreItem("Visual Arts", "visual-arts"),
            new GenreItem("Workplace", "workplace")
    );

    public static String getGenreSlug(String genreTitle) {
        if (genreTitle == null) return "";
        for (GenreItem item : TATAP_GENRES) {
            if (item.title.equalsIgnoreCase(genreTitle)) {
                return item.slug;
            }
        }
        return genreTitle.toLowerCase(Locale.US).trim().replace(" ", "-");
    }

    public static void showTokuCatalogFilterDialog(MainActivity host, String initialSection) {
        if (host == null || host.isFinishing() || host.isDestroyed()) return;
        Dialog dialog = new Dialog(host);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_toku_filter);
        host.setupDialogWindowBounds(dialog);

        final String[] tempCat = new String[]{host.getSelectedTokuCategory()};
        final String[] tempFmt = new String[]{host.getSelectedTokuFormat()};
        final String[] tempStatus = new String[]{host.getSelectedTokuStatus()};

        interface TokuChipAction {
            void onSelect(String val);
        }

        float d = host.getResources().getDisplayMetrics().density;
        int marginEndPx = (int) (6 * d);
        int onAccent = AnimeThemeManager.getOnAccentTextColor(host);
        int subtleText = ContextCompat.getColor(host, R.color.text_frost_subtle);

        class TokuGroupHelper {
            View bind(LinearLayout container, String[] values, String[] labels, String current, TokuChipAction action) {
                if (container == null) return null;
                container.removeAllViews();
                View firstView = null;
                for (int i = 0; i < values.length; i++) {
                    final int idx = i;
                    boolean selected = values[i].equalsIgnoreCase(current);
                    TextView chip = host.createSubFilterChip(labels[i], selected);
                    chip.setSelected(selected);
                    chip.setFocusable(true);
                    chip.setClickable(true);
                    TvFocusHelper.attachFocusScale(chip, 1.05f);
                    LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) chip.getLayoutParams();
                    lp.setMargins(0, 0, marginEndPx, 0);
                    chip.setLayoutParams(lp);
                    chip.setOnClickListener(v -> {
                        HapticHelper.performClick(v);
                        for (int j = 0; j < container.getChildCount(); j++) {
                            View child = container.getChildAt(j);
                            if (child instanceof TextView) {
                                TextView tv = (TextView) child;
                                boolean nowSel = (j == idx);
                                tv.setSelected(nowSel);
                                AnimeThemeManager.applyBackgroundPreservingPadding(
                                        tv, AnimeThemeManager.createChipDrawable(host, nowSel));
                                tv.setTextColor(nowSel ? onAccent : subtleText);
                            }
                        }
                        action.onSelect(values[idx]);
                    });
                    container.addView(chip);
                    if (i == 0) firstView = chip;
                }
                return firstView;
            }
        }
        TokuGroupHelper helper = new TokuGroupHelper();

        List<String> hostCats = host.getTokuCategories();
        List<String> catList = hostCats.isEmpty() ? TokuplayClient.DEFAULT_CATEGORIES : hostCats;
        boolean catFound = false;
        for (String c : catList) {
            if (c != null && c.equalsIgnoreCase(tempCat[0])) {
                tempCat[0] = c;
                catFound = true;
                break;
            }
        }
        if (!catFound) {
            tempCat[0] = "Semua";
        }
        String[] catVals = catList.toArray(new String[0]);
        String[] catLabels = new String[catVals.length];
        for (int i = 0; i < catVals.length; i++) {
            catLabels[i] = "Semua".equalsIgnoreCase(catVals[i]) ? host.getString(R.string.toku_format_all) : catVals[i];
        }
        View firstFranchise = helper.bind(dialog.findViewById(R.id.group_toku_franchise), catVals, catLabels, tempCat[0], val -> tempCat[0] = val);

        String[] fmtVals = {"ALL", "TV", "MOVIE", "SPECIAL"};
        String[] fmtLabels = {
                host.getString(R.string.toku_format_all),
                host.getString(R.string.toku_format_series),
                host.getString(R.string.toku_format_movie),
                host.getString(R.string.toku_format_special)
        };
        View firstFormat = helper.bind(dialog.findViewById(R.id.group_toku_format), fmtVals, fmtLabels, tempFmt[0], val -> tempFmt[0] = val);

        String[] statusVals = {"ALL", "ONGOING", "FINISHED"};
        String[] statusLabels = {
                host.getString(R.string.toku_format_all),
                host.getString(R.string.toku_status_ongoing),
                host.getString(R.string.status_finished)
        };
        View firstStatus = helper.bind(dialog.findViewById(R.id.group_toku_status), statusVals, statusLabels, tempStatus[0], val -> tempStatus[0] = val);

        View btnClose = dialog.findViewById(R.id.btn_close_toku_dialog);
        View btnReset = dialog.findViewById(R.id.btn_reset_toku_filter);
        View btnApply = dialog.findViewById(R.id.btn_apply_toku_filter);

        bindDialogCloseButton(host, dialog, btnClose);

        if (btnReset != null) {
            btnReset.setOnClickListener(v -> {
                HapticHelper.performClick(v);
                dialog.dismiss();
                host.resetTokuFilterAndReload();
            });
        }

        if (btnApply != null) {
            btnApply.setOnClickListener(v -> {
                HapticHelper.performClick(v);
                dialog.dismiss();
                host.applyTokuFilter(tempCat[0], tempFmt[0], tempStatus[0]);
            });
        }

        if (PlayerKeys.isTv()) {
            if (btnClose != null) TvFocusHelper.attachFocusScale(btnClose, 1.05f);
            if (btnReset != null) TvFocusHelper.attachFocusScale(btnReset, 1.05f);
            if (btnApply != null) TvFocusHelper.attachFocusScale(btnApply, 1.05f);
            View targetFocus = "format".equals(initialSection) ? firstFormat
                    : ("status".equals(initialSection) ? firstStatus : firstFranchise);
            if (targetFocus != null) {
                targetFocus.post(targetFocus::requestFocus);
            }
        }

        dialog.show();
    }

    public static void showCatalogFilterDialog(MainActivity host) {
        if (host == null || host.isFinishing() || host.isDestroyed()) return;
        Dialog dialog = new Dialog(host);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_catalog_filter);
        host.setupDialogWindowBounds(dialog);

        final String[] tempSort = new String[]{host.getFilterCatalogSort()};
        final String[] tempYear = new String[]{host.getFilterCatalogYear()};
        final String[] tempSeason = new String[]{host.getFilterCatalogSeason()};
        final String[] tempMonth = new String[]{host.getFilterCatalogMonth()};
        final String[] tempType = new String[]{host.getFilterCatalogType()};
        final String[] tempStatus = new String[]{host.getFilterCatalogStatus()};

        interface ChipSelectAction {
            void onSelect(String val);
        }

        class ChipGroupHelper {
            void bind(int[] ids, String[] values, String current, ChipSelectAction action) {
                for (int i = 0; i < ids.length; i++) {
                    final int idx = i;
                    TextView chip = dialog.findViewById(ids[i]);
                    if (chip == null) continue;
                    chip.setFocusable(true);
                    chip.setClickable(true);
                    TvFocusHelper.attachFocusScale(chip, 1.05f);
                    boolean selected = values[i].equals(current);
                    int onAccent = AnimeThemeManager.getOnAccentTextColor(host);
                    int subtleText = ContextCompat.getColor(host, R.color.text_frost_subtle);
                    chip.setSelected(selected);
                    AnimeThemeManager.applyBackgroundPreservingPadding(chip, AnimeThemeManager.createChipDrawable(host, selected));
                    chip.setTextColor(selected ? onAccent : subtleText);
                    if (chip.getCompoundDrawables()[0] != null) {
                        chip.setCompoundDrawableTintList(ColorStateList.valueOf(selected ? onAccent : subtleText));
                    }
                    chip.setOnClickListener(v -> {
                        HapticHelper.performClick(v);
                        int onAccentClick = AnimeThemeManager.getOnAccentTextColor(host);
                        for (int j = 0; j < ids.length; j++) {
                            TextView c = dialog.findViewById(ids[j]);
                            if (c != null) {
                                boolean nowSel = (j == idx);
                                c.setSelected(nowSel);
                                AnimeThemeManager.applyBackgroundPreservingPadding(c, AnimeThemeManager.createChipDrawable(host, nowSel));
                                c.setTextColor(nowSel ? onAccentClick : subtleText);
                                if (c.getCompoundDrawables()[0] != null) {
                                    c.setCompoundDrawableTintList(ColorStateList.valueOf(nowSel ? onAccentClick : subtleText));
                                }
                            }
                        }
                        action.onSelect(values[idx]);
                    });
                }
            }
        }
        ChipGroupHelper helper = new ChipGroupHelper();

        int[] sortIds = new int[]{
                R.id.chip_sort_pop, R.id.chip_sort_score, R.id.chip_sort_latest,
                R.id.chip_sort_trending, R.id.chip_sort_az, R.id.chip_sort_fav
        };
        String[] sortVals = new String[]{"popularity", "score", "latest", "trending", "az", "most_favorite"};
        helper.bind(sortIds, sortVals, tempSort[0], val -> tempSort[0] = val);

        int currentYear = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR);
        int[] yearIds = new int[]{
                R.id.chip_year_all,
                R.id.chip_year_slot_0, R.id.chip_year_slot_1, R.id.chip_year_slot_2,
                R.id.chip_year_slot_3, R.id.chip_year_slot_4, R.id.chip_year_slot_5, R.id.chip_year_slot_6,
                R.id.chip_year_2015_2019, R.id.chip_year_2010_2014, R.id.chip_year_2000_2009, R.id.chip_year_classic
        };
        String[] yearVals = new String[]{
                "",
                String.valueOf(currentYear), String.valueOf(currentYear - 1), String.valueOf(currentYear - 2),
                String.valueOf(currentYear - 3), String.valueOf(currentYear - 4), String.valueOf(currentYear - 5),
                String.valueOf(currentYear - 6),
                "2015-2019", "2010-2014", "2000-2009", "<2000"
        };
        for (int i = 0; i < 7; i++) {
            TextView slot = dialog.findViewById(yearIds[1 + i]);
            if (slot != null) slot.setText(yearVals[1 + i]);
        }
        helper.bind(yearIds, yearVals, tempYear[0], val -> tempYear[0] = val);

        int[] seasonIds = new int[]{
                R.id.chip_season_all, R.id.chip_season_spring, R.id.chip_season_summer,
                R.id.chip_season_fall, R.id.chip_season_winter
        };
        String[] seasonVals = new String[]{"", "spring", "summer", "fall", "winter"};
        helper.bind(seasonIds, seasonVals, tempSeason[0], val -> tempSeason[0] = val);

        int[] monthIds = new int[]{
                R.id.chip_month_all, R.id.chip_month_1, R.id.chip_month_2, R.id.chip_month_3,
                R.id.chip_month_4, R.id.chip_month_5, R.id.chip_month_6, R.id.chip_month_7,
                R.id.chip_month_8, R.id.chip_month_9, R.id.chip_month_10, R.id.chip_month_11, R.id.chip_month_12
        };
        String[] monthVals = new String[]{"", "1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11", "12"};
        helper.bind(monthIds, monthVals, tempMonth[0], val -> tempMonth[0] = val);

        int[] typeIds = new int[]{
                R.id.chip_type_all, R.id.chip_type_tv, R.id.chip_type_movie,
                R.id.chip_type_ova, R.id.chip_type_ona, R.id.chip_type_special
        };
        String[] typeVals = new String[]{"", "tv", "movie", "ova", "ona", "special"};
        helper.bind(typeIds, typeVals, tempType[0], val -> tempType[0] = val);

        int[] statusIds = new int[]{
                R.id.chip_status_all, R.id.chip_status_airing, R.id.chip_status_completed
        };
        String[] statusVals = new String[]{"", "releasing", "completed"};
        helper.bind(statusIds, statusVals, tempStatus[0], val -> tempStatus[0] = val);

        View btnClose = dialog.findViewById(R.id.btn_close_catalog_dialog);
        View btnReset = dialog.findViewById(R.id.btn_reset_catalog_filter);
        View btnApply = dialog.findViewById(R.id.btn_apply_catalog_filter);

        bindDialogCloseButton(host, dialog, btnClose);

        if (btnReset != null) {
            btnReset.setOnClickListener(v -> {
                HapticHelper.performClick(v);
                dialog.dismiss();
                host.resetCatalogFilterAndReload();
            });
        }

        if (btnApply != null) {
            btnApply.setOnClickListener(v -> {
                HapticHelper.performClick(v);
                dialog.dismiss();
                host.applyCatalogFilter(tempSort[0], tempYear[0], tempSeason[0], tempMonth[0], tempType[0], tempStatus[0]);
            });
        }

        if (PlayerKeys.isTv()) {
            if (btnClose != null) TvFocusHelper.attachFocusScale(btnClose, 1.05f);
            if (btnReset != null) TvFocusHelper.attachFocusScale(btnReset, 1.05f);
            if (btnApply != null) TvFocusHelper.attachFocusScale(btnApply, 1.05f);
            View firstChip = dialog.findViewById(R.id.chip_sort_pop);
            if (firstChip != null) {
                firstChip.post(firstChip::requestFocus);
            }
        }

        dialog.show();
    }

    public static void showGenreSelectorDialog(MainActivity host) {
        if (host == null || host.isFinishing() || host.isDestroyed()) return;
        Dialog dialog = new Dialog(host);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_genre_selector);
        host.setupDialogWindowBounds(dialog);

        EditText etFilter = dialog.findViewById(R.id.et_filter_genre);
        RecyclerView rvGenres = dialog.findViewById(R.id.rv_genres);
        Button btnClose = dialog.findViewById(R.id.btn_close_genre_dialog);
        Button btnDismiss = dialog.findViewById(R.id.btn_dismiss_genre);
        Button btnReset = dialog.findViewById(R.id.btn_reset_genre_filter);

        rvGenres.setLayoutManager(new GridLayoutManager(host, 2));
        GenreChipAdapter genreAdapter = new GenreChipAdapter((slug, title) -> {
            dialog.dismiss();
            if (host.getCurrentTab() == MainActivity.MainTab.KATALOG) {
                // Cross-filter katalog: genre jadi filter tambahan, bukan pindah tab
                host.setFilterCatalogGenre(title);
                host.resetPaginationPage();
                host.subFilterController.updateSubFilterUI(null);
                host.loadCurrentFeed();
            } else {
                host.applyGenreFilter(title);
            }
        });
        rvGenres.setAdapter(genreAdapter);
        boolean safeMode = AppSettings.isSafeMode(host);
        boolean adult = AppSettings.isAdultContentEnabled(host);
        List<GenreItem> visibleGenres = new ArrayList<>();
        for (GenreItem item : TATAP_GENRES) {
            if ("hentai".equalsIgnoreCase(item.slug)) {
                if (adult) visibleGenres.add(item);
            } else if (!safeMode || adult || !"ecchi".equalsIgnoreCase(item.slug)) {
                visibleGenres.add(item);
            }
        }
        genreAdapter.setData(visibleGenres);

        bindDialogCloseButton(host, dialog, btnClose);
        if (btnDismiss != null) {
            btnDismiss.setOnClickListener(v -> {
                HapticHelper.performClick(v);
                dialog.dismiss();
            });
        }
        if (btnReset != null) {
            btnReset.setOnClickListener(v -> {
                HapticHelper.performClick(v);
                dialog.dismiss();
                if (host.getCurrentTab() == MainActivity.MainTab.KATALOG) {
                    host.setFilterCatalogGenre("");
                    host.resetPaginationPage();
                    host.subFilterController.updateSubFilterUI(null);
                    host.loadCurrentFeed();
                } else {
                    host.resetGenreFilterAndReload();
                }
            });
        }

        if (etFilter != null) {
            etFilter.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                    genreAdapter.filter(s != null ? s.toString() : "");
                }

                @Override
                public void afterTextChanged(Editable s) {}
            });
        }

        if (PlayerKeys.isTv()) {
            if (btnClose != null) TvFocusHelper.attachFocusScale(btnClose, 1.05f);
            if (btnDismiss != null) TvFocusHelper.attachFocusScale(btnDismiss, 1.05f);
            if (btnReset != null) TvFocusHelper.attachFocusScale(btnReset, 1.05f);
            rvGenres.post(() -> {
                RecyclerView.ViewHolder firstVh = rvGenres.findViewHolderForAdapterPosition(0);
                if (firstVh != null && firstVh.itemView.requestFocus()) {
                    return;
                }
                rvGenres.requestFocus();
            });
        }

        dialog.setOnDismissListener(d -> host.notifyGenreDialogDismissed());
        dialog.show();
    }

    private static void bindDialogCloseButton(MainActivity host, Dialog dialog, View btnClose) {
        if (btnClose == null) return;
        AnimeThemeManager.applyBackgroundPreservingPadding(
                btnClose,
                PlayerKeys.isTv()
                        ? AnimeThemeManager.createTvFocusDrawable(host, false)
                        : AnimeThemeManager.createFrostedIconButtonDrawable(host));
        btnClose.setOnClickListener(v -> {
            HapticHelper.performClick(v);
            dialog.dismiss();
        });
    }

    public static class GenreChipAdapter extends RecyclerView.Adapter<GenreChipAdapter.ViewHolder> {
        private final List<GenreItem> allGenres = new ArrayList<>();
        private final List<GenreItem> filteredList = new ArrayList<>();
        private final OnGenreClickListener listener;

        public interface OnGenreClickListener {
            void onGenreClick(String slug, String title);
        }

        public GenreChipAdapter(OnGenreClickListener listener) {
            this.listener = listener;
        }

        public void setData(List<GenreItem> data) {
            allGenres.clear();
            filteredList.clear();
            if (data != null) {
                allGenres.addAll(data);
                filteredList.addAll(data);
            }
            notifyDataSetChanged();
        }

        public void filter(String query) {
            filteredList.clear();
            if (query == null || query.trim().isEmpty()) {
                filteredList.addAll(allGenres);
            } else {
                String q = query.toLowerCase(Locale.US).trim();
                for (GenreItem item : allGenres) {
                    if (item.title.toLowerCase(Locale.US).contains(q) || item.slug.toLowerCase(Locale.US).contains(q)) {
                        filteredList.add(item);
                    }
                }
            }
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_genre_chip, parent, false);
            return new ViewHolder(v);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            GenreItem item = filteredList.get(position);
            holder.tvName.setText(item.title);
            holder.tvName.setBackgroundColor(Color.TRANSPARENT);
            holder.tvName.setTextColor(0xFFF1F5F9);
            AnimeThemeManager.applyBackgroundPreservingPadding(
                    holder.itemView,
                    AnimeThemeManager.createChipDrawable(holder.itemView.getContext(), false));
            holder.itemView.setOnClickListener(v -> {
                HapticHelper.performClick(v);
                if (listener != null) listener.onGenreClick(item.slug, item.title);
            });
        }

        @Override
        public int getItemCount() {
            return filteredList.size();
        }

        static class ViewHolder extends RecyclerView.ViewHolder {
            TextView tvName;

            ViewHolder(@NonNull View itemView) {
                super(itemView);
                tvName = itemView.findViewById(R.id.tv_genre_name);
                TvFocusHelper.attachFocusScale(itemView, 1.05f);
            }
        }
    }
}
