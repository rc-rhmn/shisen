package id.shisen.app.data.service;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

import id.shisen.app.data.cache.FeedCache;
import id.shisen.app.data.db.MenatapDatabase;
import id.shisen.app.data.model.Anime;
import id.shisen.app.util.AppSettings;

/**
 * Pelacak episode baru untuk daftar Favorit (in-app saja, tanpa background worker).
 * Data episode terbaru diambil dari AniList saat aplikasi dibuka, lalu dibandingkan
 * dengan episode tertinggi yang sudah ditonton pengguna.
 */
public final class FavoriteEpisodeUpdater {

    private static final String TAG = "FavoriteEpisodeUpdater";
    private static final String PREFS = "shisen_fav_updates";
    private static final String KEY_LAST_REFRESH = "last_refresh_ms";
    private static final long REFRESH_INTERVAL_MS = 10L * 60_000L;
    private static final AtomicBoolean inFlight = new AtomicBoolean(false);

    private FavoriteEpisodeUpdater() {}

    public static boolean isNewEpisode(int latestEpisode, int lastWatchedEpisode) {
        return latestEpisode > 0 && latestEpisode > Math.max(0, lastWatchedEpisode);
    }

    public static boolean isAiringStatus(String status) {
        return "RELEASING".equalsIgnoreCase(status) || "AIRING".equalsIgnoreCase(status);
    }

    /** Aturan label "Episode Baru": seri yang sedang tayang dan episode terbarunya belum ditonton. */
    public static boolean isNewEpisodeFor(Anime anime, int lastWatchedEpisode) {
        if (anime == null) return false;
        if ("MOVIE".equalsIgnoreCase(anime.format)) return false;
        if (!isAiringStatus(anime.status)) return false;
        return isNewEpisode(anime.airedEpisodesCount, lastWatchedEpisode);
    }

    /** Isi flag isNewEpisode untuk daftar Anime yang sudah di-hydrate (thread non-UI). */
    public static void applyNewFlags(Context context, List<Anime> list) {
        if (context == null || list == null || list.isEmpty()) return;
        MenatapDatabase db = MenatapDatabase.getInstance(context);
        for (Anime a : list) {
            if (a == null) continue;
            a.isNewEpisode = isNewEpisodeFor(a, db.getMaxWatchedEpisode(a.slug));
        }
    }

    public static boolean hasNewEpisodes(Context context) {
        if (context == null) return false;
        MenatapDatabase db = MenatapDatabase.getInstance(context);
        List<Anime> bookmarks = db.getBookmarkList();
        for (Anime a : bookmarks) {
            if (isNewEpisodeFor(a, db.getMaxWatchedEpisode(a.slug))) return true;
        }
        return false;
    }

    /**
     * Daftar anime Favorit yang punya episode baru, siap dipakai section "Episode Baru"
     * di tab Musim. Metadata di-hydrate dan filter Safe Mode ikut diterapkan.
     */
    public static List<Anime> getNewEpisodes(Context context, int limit) {
        List<Anime> out = new ArrayList<>();
        if (context == null || limit <= 0) return out;
        MenatapDatabase db = MenatapDatabase.getInstance(context);
        int candidates = Math.max(limit * 2, 20);
        for (Anime a : db.getBookmarkList()) {
            if (a == null) continue;
            if (!isNewEpisodeFor(a, db.getMaxWatchedEpisode(a.slug))) continue;
            a.isNewEpisode = true;
            out.add(a);
            if (out.size() >= candidates) break;
        }
        if (out.isEmpty()) return out;
        try {
            FeedCache.getInstance(context).hydrateAnimeList(out);
            for (Anime a : out) {
                a.isNewEpisode = isNewEpisodeFor(a, db.getMaxWatchedEpisode(a.slug));
            }
            out = AppSettings.filterSafe(context, out);
        } catch (Throwable ignored) {}
        if (out == null) return new ArrayList<>();
        if (out.size() > limit) out = new ArrayList<>(out.subList(0, limit));
        return out;
    }

    /**
     * Satu request AniList (di-chunk 50 ID) untuk memperbarui latest_ep semua bookmark.
     * Dibatasi sekali per 10 menit dan single-flight agar tidak menumpuk request.
     */
    public static void refreshIfStale(Context context, Runnable onComplete) {
        if (context == null) return;
        final Context app = context.getApplicationContext();
        final SharedPreferences prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        long last = prefs.getLong(KEY_LAST_REFRESH, 0L);
        long now = System.currentTimeMillis();
        if (now - last < REFRESH_INTERVAL_MS) return;
        if (!inFlight.compareAndSet(false, true)) return;
        prefs.edit().putLong(KEY_LAST_REFRESH, now).apply();

        Thread refreshThread = new Thread(() -> {
            try {
                List<Anime> bookmarks = MenatapDatabase.getInstance(app).getBookmarkList();
                List<Integer> ids = new ArrayList<>();
                for (Anime a : bookmarks) {
                    if (a.anilistId > 0) ids.add(a.anilistId);
                }
                if (ids.isEmpty()) {
                    inFlight.set(false);
                    return;
                }
                AniListClient.getMediaLatestEpisodes(ids,
                        new AniListClient.Callback<Map<Integer, AniListClient.LatestEpisodeInfo>>() {
                    @Override
                    public void onSuccess(Map<Integer, AniListClient.LatestEpisodeInfo> result) {
                        try {
                            if (result != null && !result.isEmpty()) {
                                MenatapDatabase db = MenatapDatabase.getInstance(app);
                                for (Map.Entry<Integer, AniListClient.LatestEpisodeInfo> e : result.entrySet()) {
                                    AniListClient.LatestEpisodeInfo info = e.getValue();
                                    if (info == null) continue;
                                    db.updateBookmarkLatestEpisode(e.getKey(), info.latestEpisode, info.status);
                                }
                            }
                        } catch (Throwable t) {
                            Log.w(TAG, "Gagal menyimpan episode favorit: " + t.getMessage());
                        }
                        finish(onComplete);
                    }

                    @Override
                    public void onError(Throwable t) {
                        Log.w(TAG, "Gagal mengambil episode favorit: " + (t != null ? t.getMessage() : ""));
                        finish(null);
                    }
                });
            } catch (Throwable t) {
                Log.w(TAG, "Thread refresh gagal: " + t.getMessage());
                finish(null);
            }
        }, "shisen-fav-episodes");
        refreshThread.start();
    }

    private static void finish(Runnable onComplete) {
        inFlight.set(false);
        if (onComplete != null) {
            new Handler(Looper.getMainLooper()).post(onComplete);
        }
    }
}
