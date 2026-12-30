package id.shisen.app.ui.player;

import android.util.Log;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import id.shisen.app.data.db.MenatapDatabase;
import id.shisen.app.data.model.Episode;

/** Mengelola sinkronisasi riwayat/progres tontonan dan status watched episode di MenatapDatabase. */
class PlayerHistorySyncHelper {

    private static final String TAG = "PlayerHistorySync";
    static final ExecutorService dbExecutor = Executors.newSingleThreadExecutor();

    private final PlayerActivity activity;
    private long lastHistorySaveTime = 0;
    private long lastHistorySavePosition = -1;

    PlayerHistorySyncHelper(PlayerActivity activity) {
        this.activity = activity;
    }

    void executeDb(Runnable task) {
        if (task != null) {
            dbExecutor.execute(task);
        }
    }

    MenatapDatabase.PlaybackProgress getResumeProgress(String slug, int epNumber) {
        if (slug == null || slug.isEmpty()) return null;
        return MenatapDatabase.getInstance(activity).getEpisodeProgress(slug, epNumber);
    }

    void clearEpisodeProgressAsync(String slug, int epNumber) {
        if (slug == null || slug.isEmpty()) return;
        dbExecutor.execute(() -> {
            try {
                MenatapDatabase.getInstance(activity.getApplicationContext()).clearEpisodeProgress(slug, epNumber);
            } catch (Throwable e) {
                Log.w(TAG, "Gagal menghapus progres episode: " + slug + " ep " + epNumber, e);
            }
        });
    }

    void saveCurrentPlayback() {
        saveCurrentPlayback(false);
    }

    void saveCurrentPlayback(boolean force) {
        try {
            if (activity.player == null || activity.anime == null
                    || activity.episodeList.isEmpty() || activity.currentIndex >= activity.episodeList.size()) {
                return;
            }
            Episode ep = activity.episodeList.get(activity.currentIndex);
            final long pos = activity.player.getCurrentPosition();
            long durVal = activity.player.getDuration();
            if (durVal <= 0) durVal = 1;
            final long dur = durVal;

            PlaybackDataHolder.setPositionMs(pos);

            long now = System.currentTimeMillis();
            // Debounce disk SQLite writes: write at most once every 10s unless forced (e.g. pause/stop/episode change)
            if (!force && (now - lastHistorySaveTime < 10000) && Math.abs(pos - lastHistorySavePosition) < 10000) {
                return;
            }
            lastHistorySaveTime = now;
            lastHistorySavePosition = pos;

            final String slug = activity.anime.slug;
            final String title = activity.anime.getDisplayTitle();
            final String poster = activity.anime.poster;
            final int epNum = ep.number;
            dbExecutor.execute(() -> {
                try {
                    MenatapDatabase.getInstance(activity.getApplicationContext())
                            .saveHistory(slug, title, poster, epNum, pos, dur);
                } catch (Throwable e) {
                    Log.w(TAG, "Gagal menyimpan riwayat tontonan: " + slug + " ep " + epNum, e);
                }
            });

            if (!ep.isWatched) {
                ep.isWatched = true;
            }
            activity.episodePanelController.updateEpisodeProgress(epNum, pos, dur);
        } catch (Throwable e) {
            Log.w(TAG, "Gagal sinkronisasi progres pemutaran", e);
        }
    }
}
