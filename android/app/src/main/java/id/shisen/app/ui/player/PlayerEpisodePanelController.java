package id.shisen.app.ui.player;

import android.widget.Toast;

import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import id.shisen.app.R;
import id.shisen.app.data.db.MenatapDatabase;
import id.shisen.app.data.download.EpisodeDownloadManager;
import id.shisen.app.data.model.Episode;
import id.shisen.app.ui.adapter.EpisodeAdapter;

/** Mengelola daftar episode portrait, status unduhan/progres, pengurutan, dan navigasi next/prev episode. */
class PlayerEpisodePanelController {

    private final PlayerActivity activity;
    private EpisodeAdapter episodeAdapter;
    boolean isSortAscending = true;
    private final EpisodeDownloadManager.DownloadListener portraitDownloadListener = this::refreshPortraitDownloads;

    PlayerEpisodePanelController(PlayerActivity activity) {
        this.activity = activity;
    }

    static int calculatePortraitEpisodeSpan(int widthPixels, float density) {
        float safeDensity = Math.max(1.0f, density);
        int widthDp = (int) (widthPixels / safeDensity);
        if (widthDp >= 900) return 6;
        if (widthDp >= 600) return 5;
        return 4;
    }

    void setupPortraitRecycler() {
        episodeAdapter = new EpisodeAdapter(activity);
        if (!PlayerKeys.isTv()) {
            episodeAdapter.setListMode(true);
            activity.rvPortraitEpisodes.setLayoutManager(new LinearLayoutManager(activity));
            activity.rvPortraitEpisodes.setAdapter(episodeAdapter);
        }

        // Mark watched state, progress & download badge (batch lookup)
        String slug = activity.anime != null ? activity.anime.slug : "";
        MenatapDatabase db = MenatapDatabase.getInstance(activity);
        Set<Integer> watchedSet = db.getWatchedEpisodeNumbers(slug);
        for (Episode ep : activity.episodeList) {
            ep.isWatched = watchedSet.contains(ep.number);
        }
        episodeAdapter.setProgressMap(db.getEpisodeProgressMap(slug));
        episodeAdapter.setData(activity.episodeList);
        refreshPortraitDownloads();
        activity.tvPortraitEpCount.setText(activity.getString(R.string.player_episodes_title) + " (" + activity.episodeList.size() + ")");

        episodeAdapter.setListener((episode, position) -> activity.playEpisode(position));
    }

    void refreshPortraitDownloads() {
        if (episodeAdapter == null || activity.anime == null || activity.anime.slug == null) return;
        activity.mainHandler.post(() -> {
            if (activity.isFinishing() || activity.isDestroyed() || episodeAdapter == null) return;
            List<MenatapDatabase.DownloadRecord> records =
                    MenatapDatabase.getInstance(activity).getDownloadsByAnime(activity.anime.slug);
            Map<Integer, MenatapDatabase.DownloadRecord> dlMap = new HashMap<>();
            for (MenatapDatabase.DownloadRecord r : records) {
                dlMap.put(r.epNumber, r);
            }
            episodeAdapter.setDownloadMap(dlMap);
        });
    }

    void registerDownloadListener() {
        EpisodeDownloadManager.getInstance(activity).addListener(portraitDownloadListener);
    }

    void unregisterDownloadListener() {
        EpisodeDownloadManager.getInstance(activity).removeListener(portraitDownloadListener);
    }

    void syncProgressMap() {
        if (episodeAdapter != null && activity.anime != null && activity.anime.slug != null) {
            episodeAdapter.setProgressMap(MenatapDatabase.getInstance(activity).getEpisodeProgressMap(activity.anime.slug));
        }
    }

    void onEpisodePlaying(int epNumber, int index) {
        if (episodeAdapter != null) {
            episodeAdapter.setCurrentPlayingNumber(epNumber);
        }
        if (activity.rvPortraitEpisodes != null) {
            activity.rvPortraitEpisodes.smoothScrollToPosition(index);
        }
    }

    void onEpisodesEnriched(int epNumber) {
        if (!isSortAscending) {
            Collections.reverse(activity.episodeList);
        }
        if (episodeAdapter != null) {
            episodeAdapter.setData(activity.episodeList);
            episodeAdapter.setCurrentPlayingNumber(epNumber);
            int newIdx = episodeAdapter.findPositionByNumber(epNumber);
            if (newIdx != -1) activity.currentIndex = newIdx;
        }
    }

    void onNewIntentEpisodes() {
        isSortAscending = true;
        if (episodeAdapter != null) {
            episodeAdapter.setData(activity.episodeList);
            syncProgressMap();
        }
        refreshPortraitDownloads();
        if (activity.tvPortraitEpCount != null) {
            activity.tvPortraitEpCount.setText(activity.getString(R.string.player_episodes_title) + " (" + activity.episodeList.size() + ")");
        }
    }

    void updateEpisodeProgress(int epNum, long pos, long dur) {
        if (episodeAdapter != null && (activity.rvPortraitEpisodes == null || !activity.rvPortraitEpisodes.isComputingLayout())) {
            episodeAdapter.updateEpisodeProgress(epNum, pos, dur);
        }
    }

    void updatePortraitSpan(int widthPixels, float density) {
        if (activity.rvPortraitEpisodes != null && activity.rvPortraitEpisodes.getLayoutManager() instanceof GridLayoutManager) {
            int span = calculatePortraitEpisodeSpan(widthPixels, density);
            ((GridLayoutManager) activity.rvPortraitEpisodes.getLayoutManager()).setSpanCount(span);
            if (episodeAdapter != null) {
                episodeAdapter.notifyDataSetChanged();
            }
        }
    }

    void toggleEpisodeSort() {
        int currentEpNumber = (activity.currentIndex >= 0 && activity.currentIndex < activity.episodeList.size())
                ? activity.episodeList.get(activity.currentIndex).number : -1;
        isSortAscending = !isSortAscending;
        activity.btnPortraitSort.setText(isSortAscending ? R.string.player_order_asc : R.string.player_order_desc);
        Collections.reverse(activity.episodeList);
        episodeAdapter.setData(activity.episodeList);
        if (currentEpNumber != -1) {
            int newIdx = episodeAdapter.findPositionByNumber(currentEpNumber);
            if (newIdx != -1) activity.currentIndex = newIdx;
            episodeAdapter.setCurrentPlayingNumber(currentEpNumber);
        }
        updateNextPrevButtons();
    }

    int getNextEpisodeIndex() {
        if (activity.episodeList.isEmpty() || activity.currentIndex < 0 || activity.currentIndex >= activity.episodeList.size()) return -1;
        Episode curr = activity.episodeList.get(activity.currentIndex);
        for (int i = 0; i < activity.episodeList.size(); i++) {
            if (activity.episodeList.get(i).number == curr.number + 1) {
                return i;
            }
        }
        if (isSortAscending) {
            return (activity.currentIndex + 1 < activity.episodeList.size()) ? activity.currentIndex + 1 : -1;
        } else {
            return (activity.currentIndex - 1 >= 0) ? activity.currentIndex - 1 : -1;
        }
    }

    int getPrevEpisodeIndex() {
        if (activity.episodeList.isEmpty() || activity.currentIndex < 0 || activity.currentIndex >= activity.episodeList.size()) return -1;
        Episode curr = activity.episodeList.get(activity.currentIndex);
        for (int i = 0; i < activity.episodeList.size(); i++) {
            if (activity.episodeList.get(i).number == curr.number - 1) {
                return i;
            }
        }
        if (isSortAscending) {
            return (activity.currentIndex - 1 >= 0) ? activity.currentIndex - 1 : -1;
        } else {
            return (activity.currentIndex + 1 < activity.episodeList.size()) ? activity.currentIndex + 1 : -1;
        }
    }

    void playNextEpisode() {
        int nextIndex = getNextEpisodeIndex();
        if (nextIndex != -1) {
            Toast.makeText(activity, R.string.player_toast_next_ep, Toast.LENGTH_SHORT).show();
            activity.playEpisode(nextIndex);
        }
    }

    void playPrevEpisode() {
        int prevIndex = getPrevEpisodeIndex();
        if (prevIndex != -1) {
            Toast.makeText(activity, R.string.player_toast_prev_ep, Toast.LENGTH_SHORT).show();
            activity.playEpisode(prevIndex);
        }
    }

    void updateNextPrevButtons() {
        int nextIdx = getNextEpisodeIndex();
        int prevIdx = getPrevEpisodeIndex();
        if (activity.btnExoNext != null) {
            activity.btnExoNext.setEnabled(nextIdx != -1);
            activity.btnExoNext.setAlpha(nextIdx != -1 ? 1.0f : 0.35f);
            activity.btnExoNext.setFocusable(nextIdx != -1);
        }
        if (activity.btnExoPrev != null) {
            activity.btnExoPrev.setEnabled(prevIdx != -1);
            activity.btnExoPrev.setAlpha(prevIdx != -1 ? 1.0f : 0.35f);
            activity.btnExoPrev.setFocusable(prevIdx != -1);
        }
    }
}
