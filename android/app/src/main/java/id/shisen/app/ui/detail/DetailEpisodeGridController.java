package id.shisen.app.ui.detail;

import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Handler;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;

import id.shisen.app.R;
import id.shisen.app.data.db.MenatapDatabase;
import id.shisen.app.data.download.EpisodeDownloadManager;
import id.shisen.app.data.model.Anime;
import id.shisen.app.data.model.Episode;
import id.shisen.app.util.AnimeThemeManager;
import id.shisen.app.ui.adapter.EpisodeAdapter;
import id.shisen.app.ui.dialog.DownloadSelectionDialog;
import id.shisen.app.util.HapticHelper;
import id.shisen.app.util.SystemUiHelper;
import id.shisen.app.util.TvFocusHelper;

/** Pengelola RecyclerView episode, tab rentang (100/chunk), dialog aksi episode, dan refresh status unduhan. */
class DetailEpisodeGridController {

    static final int RANGE_CHUNK_SIZE = 100;

    private final DetailActivity host;
    private final Handler mainHandler;
    private final ExecutorService dbIo;

    private int selectedRangeIndex = 0;
    private boolean hasExplicitRangeSelection = false;

    DetailEpisodeGridController(DetailActivity host, Handler mainHandler, ExecutorService dbIo) {
        this.host = host;
        this.mainHandler = mainHandler;
        this.dbIo = dbIo;
    }

    int getSelectedRangeIndex() {
        return selectedRangeIndex;
    }

    void setupEpisodeRecycler(RecyclerView rvEpisodes, int spanCount) {
        boolean listMode = id.shisen.app.util.AppSettings.isEpisodeListMode(host);
        EpisodeAdapter episodeAdapter = new EpisodeAdapter(host);
        episodeAdapter.setListMode(listMode);
        host.setEpisodeAdapter(episodeAdapter);
        GridLayoutManager glm = new GridLayoutManager(host, listMode ? 1 : spanCount);
        rvEpisodes.setLayoutManager(glm);
        rvEpisodes.setAdapter(episodeAdapter);

        episodeAdapter.setListener((episode, position) -> host.launchPlayerForEpisode(episode));
        episodeAdapter.setLongClickListener((episode, position) -> showEpisodeActionDialog(episode));
    }

    void toggleEpisodeViewMode(
            RecyclerView rvEpisodes,
            EpisodeAdapter episodeAdapter,
            int gridSpanCount,
            com.google.android.material.button.MaterialButton btnToggle) {
        boolean nextListMode = !id.shisen.app.util.AppSettings.isEpisodeListMode(host);
        id.shisen.app.util.AppSettings.setEpisodeListMode(host, nextListMode);
        if (rvEpisodes != null && rvEpisodes.getLayoutManager() instanceof GridLayoutManager) {
            ((GridLayoutManager) rvEpisodes.getLayoutManager()).setSpanCount(nextListMode ? 1 : gridSpanCount);
        }
        if (episodeAdapter != null) {
            episodeAdapter.setListMode(nextListMode);
        }
        updateViewModeButtonIcon(btnToggle, nextListMode);
        if (nextListMode) {
            maybeLoadEpisodeMetadata(episodeAdapter);
        }
    }

    void updateViewModeButtonIcon(com.google.android.material.button.MaterialButton btnToggle, boolean listMode) {
        if (btnToggle != null) {
            btnToggle.setIconResource(listMode ? R.drawable.ic_tab_catalog : R.drawable.ic_menu);
        }
    }

    void maybeLoadEpisodeMetadata(EpisodeAdapter episodeAdapter) {
        if (!id.shisen.app.util.AppSettings.isEpisodeListMode(host) || episodeAdapter == null) return;
        Anime anime = host.getAnime();
        if (anime == null || anime.anilistId <= 0) return;
        final int targetId = anime.anilistId;
        id.shisen.app.data.service.AniListClient.fetchEpisodeMetadata(targetId, meta -> {
            if (meta == null || meta.isEmpty()) return;
            mainHandler.post(() -> {
                if (host.isFinishing() || host.isDestroyed()) return;
                Anime current = host.getAnime();
                if (current == null || current.anilistId != targetId) return;
                EpisodeAdapter activeAdapter = host.getEpisodeAdapter();
                if (activeAdapter != null) {
                    activeAdapter.applyEpisodeMetadata(meta);
                }
                EpisodeAdapter.applyMetadataToList(host.getAllEpisodeList(), meta);
            });
        });
    }

    void refreshDownloadStates(EpisodeAdapter episodeAdapter, Anime anime) {
        if (episodeAdapter == null || anime == null || anime.slug == null) return;
        final String slug = anime.slug;
        dbIo.execute(() -> {
            List<MenatapDatabase.DownloadRecord> list =
                    MenatapDatabase.getInstance(host).getDownloadsByAnime(slug);
            Map<Integer, MenatapDatabase.DownloadRecord> map = new HashMap<>();
            for (MenatapDatabase.DownloadRecord rec : list) {
                map.put(rec.epNumber, rec);
            }
            mainHandler.post(() -> {
                if (!host.isFinishing() && !host.isDestroyed() && host.getEpisodeAdapter() != null) {
                    host.getEpisodeAdapter().setDownloadMap(map);
                }
            });
        });
    }

    void showEpisodeActionDialog(Episode ep) {
        Anime anime = host.getAnime();
        if (ep == null || anime == null || host.isFinishing() || host.isDestroyed()) return;
        final String dlId = MenatapDatabase.buildDownloadId(anime.slug, ep.number);
        dbIo.execute(() -> {
            MenatapDatabase.DownloadRecord rec = MenatapDatabase.getInstance(host).getDownloadById(dlId);
            mainHandler.post(() -> {
                if (host.isFinishing() || host.isDestroyed()) return;
                showEpisodeActionDialogWithRecord(anime, ep, dlId, rec);
            });
        });
    }

    private void showEpisodeActionDialogWithRecord(Anime anime, Episode ep, String dlId, MenatapDatabase.DownloadRecord rec) {

        List<String> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();

        if (rec != null && rec.status == MenatapDatabase.DownloadRecord.STATUS_COMPLETED) {
            labels.add(host.getString(R.string.download_action_play));
            actions.add(() -> host.launchPlayerForEpisode(ep));
            labels.add(host.getString(R.string.download_action_delete));
            actions.add(() -> {
                EpisodeDownloadManager.getInstance(host).removeDownload(dlId);
                Toast.makeText(host, host.getString(R.string.download_toast_deleted, ep.number), Toast.LENGTH_SHORT).show();
            });
        } else if (rec != null && (rec.status == MenatapDatabase.DownloadRecord.STATUS_DOWNLOADING
                || rec.status == MenatapDatabase.DownloadRecord.STATUS_QUEUED)) {
            labels.add(host.getString(R.string.download_action_pause));
            actions.add(() -> EpisodeDownloadManager.getInstance(host).pauseDownload(dlId));
            labels.add(host.getString(R.string.download_action_delete));
            actions.add(() -> EpisodeDownloadManager.getInstance(host).removeDownload(dlId));
        } else if (rec != null && rec.status == MenatapDatabase.DownloadRecord.STATUS_PAUSED) {
            labels.add(host.getString(R.string.download_action_resume));
            actions.add(() -> EpisodeDownloadManager.getInstance(host).resumeDownload(dlId));
            labels.add(host.getString(R.string.download_action_delete));
            actions.add(() -> EpisodeDownloadManager.getInstance(host).removeDownload(dlId));
        } else {
            labels.add(host.getString(R.string.download_action_download));
            actions.add(() -> DownloadSelectionDialog.showSingleQualityPicker(host, anime, ep));
        }

        AlertDialog epActionDialog = new AlertDialog.Builder(host)
                .setTitle("Episode " + ep.number)
                .setItems(labels.toArray(new String[0]), (d, which) -> {
                    if (which >= 0 && which < actions.size()) {
                        actions.get(which).run();
                    }
                })
                .create();
        SystemUiHelper.setupDialogBounds(epActionDialog, host);
        epActionDialog.show();
    }

    void setupRangesAndBind(
            HorizontalScrollView scrollEpisodeRanges,
            LinearLayout layoutEpisodeRanges,
            RecyclerView rvEpisodes,
            EpisodeAdapter episodeAdapter,
            List<Episode> allEpisodeList,
            List<Episode> episodeList,
            int lastWatchedEp,
            View btnBatchDownload,
            View btnPlayPrimary,
            View btnBookmark) {
        if (allEpisodeList.size() <= 50) {
            if (scrollEpisodeRanges != null) scrollEpisodeRanges.setVisibility(View.GONE);
            episodeList.clear();
            episodeList.addAll(allEpisodeList);
            episodeAdapter.setData(episodeList);
            return;
        }
        if (scrollEpisodeRanges != null) scrollEpisodeRanges.setVisibility(View.VISIBLE);
        int chunkCount = (int) Math.ceil((double) allEpisodeList.size() / RANGE_CHUNK_SIZE);
        if (!hasExplicitRangeSelection || selectedRangeIndex < 0 || selectedRangeIndex >= chunkCount) {
            selectedRangeIndex = 0;
            if (lastWatchedEp > 0) {
                for (int i = 0; i < chunkCount; i++) {
                    int startNum = i * RANGE_CHUNK_SIZE + 1;
                    int endNum = Math.min((i + 1) * RANGE_CHUNK_SIZE, allEpisodeList.size());
                    if (lastWatchedEp >= startNum && lastWatchedEp <= endNum) {
                        selectedRangeIndex = i;
                        break;
                    }
                }
            }
        }
        renderRangeTabs(
                scrollEpisodeRanges, layoutEpisodeRanges, rvEpisodes, episodeAdapter,
                allEpisodeList, episodeList, chunkCount, btnBatchDownload, btnPlayPrimary, btnBookmark);
        applyDisplayedEpisodesForRange(selectedRangeIndex, episodeAdapter, allEpisodeList, episodeList);
    }

    void refreshTabTheme(LinearLayout layoutEpisodeRanges) {
        if (layoutEpisodeRanges == null) return;
        for (int i = 0; i < layoutEpisodeRanges.getChildCount(); i++) {
            View child = layoutEpisodeRanges.getChildAt(i);
            if (child instanceof TextView) {
                updateTabVisualState((TextView) child, child.isSelected());
            }
        }
    }

    private void renderRangeTabs(
            HorizontalScrollView scrollEpisodeRanges,
            LinearLayout layoutEpisodeRanges,
            RecyclerView rvEpisodes,
            EpisodeAdapter episodeAdapter,
            List<Episode> allEpisodeList,
            List<Episode> episodeList,
            int chunkCount,
            View btnBatchDownload,
            View btnPlayPrimary,
            View btnBookmark) {
        if (layoutEpisodeRanges == null) return;
        layoutEpisodeRanges.removeAllViews();
        float density = host.getResources().getDisplayMetrics().density;
        int padH = Math.round(14f * density);
        int padV = Math.round(8f * density);
        int minH = Math.round(40f * density);
        int marginH = Math.round(4f * density);

        for (int i = 0; i < chunkCount; i++) {
            final int rangeIdx = i;
            int startEp = i * RANGE_CHUNK_SIZE + 1;
            int endEp = Math.min((i + 1) * RANGE_CHUNK_SIZE, allEpisodeList.size());

            TextView tab = new TextView(host);
            tab.setText(startEp + " - " + endEp);
            tab.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            tab.setTypeface(Typeface.create("sans-serif-bold", Typeface.BOLD));
            tab.setGravity(Gravity.CENTER);
            tab.setMinHeight(minH);
            tab.setMaxLines(1);
            tab.setEllipsize(TextUtils.TruncateAt.END);
            tab.setPadding(padH, padV, padH, padV);
            tab.setFocusable(true);
            tab.setClickable(true);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            lp.setMargins(marginH, 0, marginH, 0);
            tab.setLayoutParams(lp);

            updateTabVisualState(tab, rangeIdx == selectedRangeIndex);

            tab.setOnClickListener(v -> {
                HapticHelper.performClick(v);
                selectEpisodeRange(rangeIdx, layoutEpisodeRanges, rvEpisodes, episodeAdapter, allEpisodeList, episodeList);
            });

            View.OnFocusChangeListener scrollListener = (v, hasFocus) -> {
                if (hasFocus && scrollEpisodeRanges != null) {
                    int scrollX = v.getLeft() - (scrollEpisodeRanges.getWidth() / 2) + (v.getWidth() / 2);
                    scrollEpisodeRanges.smoothScrollTo(Math.max(0, scrollX), 0);
                }
            };

            if (id.shisen.app.ui.player.PlayerKeys.isTv()) {
                TvFocusHelper.attachFocusScale(tab, 1.06f);
                View.OnFocusChangeListener scaleListener = tab.getOnFocusChangeListener();
                tab.setOnFocusChangeListener((v, hasFocus) -> {
                    if (scaleListener != null) scaleListener.onFocusChange(v, hasFocus);
                    scrollListener.onFocusChange(v, hasFocus);
                });
                tab.setOnKeyListener((v, keyCode, event) -> {
                    if (event.getAction() == KeyEvent.ACTION_DOWN) {
                        if (keyCode == KeyEvent.KEYCODE_DPAD_UP) {
                            if (btnBatchDownload != null && btnBatchDownload.getVisibility() == View.VISIBLE
                                    && btnBatchDownload.requestFocus()) {
                                return true;
                            }
                            if (btnPlayPrimary != null && btnPlayPrimary.requestFocus()) {
                                return true;
                            }
                        } else if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT && rangeIdx == 0) {
                            if (btnBookmark != null && btnBookmark.requestFocus()) {
                                return true;
                            } else if (btnPlayPrimary != null && btnPlayPrimary.requestFocus()) {
                                return true;
                            }
                        } else if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                            if (rvEpisodes != null && rvEpisodes.getChildCount() > 0) {
                                View first = rvEpisodes.getChildAt(0);
                                if (first != null && first.requestFocus()) {
                                    return true;
                                }
                            }
                        }
                    }
                    return false;
                });
            } else {
                tab.setOnFocusChangeListener(scrollListener);
            }

            layoutEpisodeRanges.addView(tab);
        }
    }

    void updateTabVisualState(TextView tab, boolean isSelected) {
        tab.setSelected(isSelected);
        if (AnimeThemeManager.isLiquidGlassTheme(host)) {
            tab.setTextColor(isSelected ? AnimeThemeManager.getOnAccentTextColor(host) : 0xFFDCEEFB);
            AnimeThemeManager.applyBackgroundPreservingPadding(tab, AnimeThemeManager.createChipDrawable(host, isSelected));
            return;
        }
        float density = host.getResources().getDisplayMetrics().density;
        int accent = AnimeThemeManager.getPrimaryAccentColor(host);
        int surface = AnimeThemeManager.getSurfaceColor(host);
        int border = AnimeThemeManager.getBorderColor(host);

        float tabRadius = AnimeThemeManager.getThemeCornerRadiusDp(host, 8f) * density;
        GradientDrawable focused = new GradientDrawable();
        focused.setShape(GradientDrawable.RECTANGLE);
        focused.setCornerRadius(tabRadius);
        focused.setColor(AnimeThemeManager.withAlpha(accent, 0x4D));
        focused.setStroke(Math.max(3, (int) (2.2f * density)), isSelected ? Color.WHITE : accent);

        GradientDrawable normal = new GradientDrawable();
        normal.setShape(GradientDrawable.RECTANGLE);
        normal.setCornerRadius(tabRadius);
        if (isSelected) {
            normal.setColor(AnimeThemeManager.withAlpha(accent, 0x33));
            normal.setStroke((int) (1.5f * density), accent);
            tab.setTextColor(accent);
        } else {
            normal.setColor(AnimeThemeManager.withAlpha(surface, 0xB3));
            normal.setStroke((int) (1f * density), border);
            tab.setTextColor(ContextCompat.getColor(host, R.color.text_frost_subtle));
        }

        StateListDrawable sld = new StateListDrawable();
        sld.addState(new int[]{android.R.attr.state_focused}, focused);
        sld.addState(new int[]{}, normal);
        AnimeThemeManager.applyBackgroundPreservingPadding(tab, sld);
    }

    void selectEpisodeRange(
            int rangeIdx,
            LinearLayout layoutEpisodeRanges,
            RecyclerView rvEpisodes,
            EpisodeAdapter episodeAdapter,
            List<Episode> allEpisodeList,
            List<Episode> episodeList) {
        selectedRangeIndex = rangeIdx;
        hasExplicitRangeSelection = true;
        if (layoutEpisodeRanges != null) {
            for (int i = 0; i < layoutEpisodeRanges.getChildCount(); i++) {
                View child = layoutEpisodeRanges.getChildAt(i);
                if (child instanceof TextView) {
                    updateTabVisualState((TextView) child, i == selectedRangeIndex);
                }
            }
        }
        applyDisplayedEpisodesForRange(selectedRangeIndex, episodeAdapter, allEpisodeList, episodeList);
        if (rvEpisodes != null) {
            rvEpisodes.scrollToPosition(0);
        }
    }

    private void applyDisplayedEpisodesForRange(
            int rangeIdx,
            EpisodeAdapter episodeAdapter,
            List<Episode> allEpisodeList,
            List<Episode> episodeList) {
        episodeList.clear();
        int start = rangeIdx * RANGE_CHUNK_SIZE;
        int end = Math.min(start + RANGE_CHUNK_SIZE, allEpisodeList.size());
        if (start < allEpisodeList.size()) {
            for (int i = start; i < end; i++) {
                episodeList.add(allEpisodeList.get(i));
            }
        }
        episodeAdapter.setData(episodeList);
    }

    String getActiveRangeLabel(List<Episode> allEpisodeList, List<Episode> episodeList) {
        if (allEpisodeList.size() <= RANGE_CHUNK_SIZE || episodeList.isEmpty()) return "";
        int startEp = selectedRangeIndex * RANGE_CHUNK_SIZE + 1;
        int endEp = Math.min((selectedRangeIndex + 1) * RANGE_CHUNK_SIZE, allEpisodeList.size());
        return startEp + " - " + endEp;
    }
}
