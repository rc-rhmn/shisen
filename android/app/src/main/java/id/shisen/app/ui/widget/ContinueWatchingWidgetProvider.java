package id.shisen.app.ui.widget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.widget.RemoteViews;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

import id.shisen.app.R;
import id.shisen.app.data.db.MenatapDatabase;
import id.shisen.app.data.model.Anime;
import id.shisen.app.ui.detail.DetailActivity;
import id.shisen.app.util.AppSettings;

/**
 * Widget home screen "Lanjut Tonton": maks. 3 anime terakhir dari tabel history.
 * Tap satu baris -> DetailActivity dengan autoPlay (lanjut ke pemutar).
 */
public class ContinueWatchingWidgetProvider extends AppWidgetProvider {

    private static final int MAX_ITEMS = 3;
    private static final int THUMB_W = 132;
    private static final int THUMB_H = 176;
    private static final long DEFAULT_EPISODE_MS = 1_440_000L;

    private static final int[] ROW_IDS = {
            R.id.widget_row_1, R.id.widget_row_2, R.id.widget_row_3
    };
    private static final int[] THUMB_IDS = {
            R.id.widget_thumb_1, R.id.widget_thumb_2, R.id.widget_thumb_3
    };
    private static final int[] NAME_IDS = {
            R.id.widget_name_1, R.id.widget_name_2, R.id.widget_name_3
    };
    private static final int[] META_IDS = {
            R.id.widget_meta_1, R.id.widget_meta_2, R.id.widget_meta_3
    };
    private static final int[] PROGRESS_IDS = {
            R.id.widget_progress_1, R.id.widget_progress_2, R.id.widget_progress_3
    };

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        if (context == null || appWidgetManager == null || appWidgetIds == null || appWidgetIds.length == 0) {
            return;
        }
        final Context app = context.getApplicationContext();
        final PendingResult pending = goAsync();
        new Thread(() -> {
            try {
                RemoteViews views = buildViews(app);
                for (int id : appWidgetIds) {
                    if (id != AppWidgetManager.INVALID_APPWIDGET_ID) {
                        appWidgetManager.updateAppWidget(id, views);
                    }
                }
            } catch (Throwable ignored) {
            } finally {
                pending.finish();
            }
        }, "shisen-widget-update").start();
    }

    /** Minta semua instance widget memperbarui diri (dipanggil dari activity). */
    public static void requestUpdate(Context context) {
        if (context == null) return;
        try {
            Context app = context.getApplicationContext();
            AppWidgetManager mgr = AppWidgetManager.getInstance(app);
            int[] ids = mgr.getAppWidgetIds(new ComponentName(app, ContinueWatchingWidgetProvider.class));
            if (ids == null || ids.length == 0) return;
            Intent intent = new Intent(app, ContinueWatchingWidgetProvider.class);
            intent.setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE);
            intent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids);
            app.sendBroadcast(intent);
        } catch (Throwable ignored) {}
    }

    private static RemoteViews buildViews(Context app) {
        RemoteViews views = new RemoteViews(app.getPackageName(), R.layout.widget_continue_watching);
        List<Anime> items = new ArrayList<>();
        try {
            List<Anime> raw = MenatapDatabase.getInstance(app).getContinueWatchingList(MAX_ITEMS);
            if (raw != null) {
                items.addAll(AppSettings.filterSafe(app, raw));
            }
        } catch (Throwable ignored) {}
        if (items.size() > MAX_ITEMS) items = new ArrayList<>(items.subList(0, MAX_ITEMS));

        boolean empty = items.isEmpty();
        views.setViewVisibility(R.id.widget_empty, empty ? android.view.View.VISIBLE : android.view.View.GONE);

        for (int i = 0; i < MAX_ITEMS; i++) {
            if (i >= items.size()) {
                views.setViewVisibility(ROW_IDS[i], android.view.View.GONE);
                continue;
            }
            Anime anime = items.get(i);
            views.setViewVisibility(ROW_IDS[i], android.view.View.VISIBLE);
            views.setTextViewText(NAME_IDS[i], anime.getDisplayTitle());

            int progress = progressPercent(anime);
            String meta = app.getString(R.string.widget_ep_format, Math.max(0, anime.lastPlayedEp));
            if (progress > 0) {
                meta = meta + " · " + app.getString(R.string.widget_progress_format, progress);
            }
            views.setTextViewText(META_IDS[i], meta);
            views.setProgressBar(PROGRESS_IDS[i], 100, progress, false);

            Bitmap thumb = loadThumb(app, anime.poster);
            if (thumb != null) {
                views.setImageViewBitmap(THUMB_IDS[i], thumb);
            }

            Intent open = new Intent(app, DetailActivity.class);
            open.putExtra("anime", anime);
            open.putExtra("autoPlay", true);
            open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent pi = PendingIntent.getActivity(
                    app,
                    7000 + (anime.slug != null ? anime.slug.hashCode() : i),
                    open,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            views.setOnClickPendingIntent(ROW_IDS[i], pi);
        }
        return views;
    }

    private static int progressPercent(Anime anime) {
        if (anime == null || anime.lastPlayedProgressMs <= 0) return 0;
        long duration = anime.lastPlayedDurationMs > 0 ? anime.lastPlayedDurationMs : DEFAULT_EPISODE_MS;
        return (int) Math.min(100, Math.max(3, (anime.lastPlayedProgressMs * 100) / duration));
    }

    /** Unduh poster ke cache widget lalu decode ke ukuran thumbnail. */
    private static Bitmap loadThumb(Context app, String url) {
        if (url == null || url.isEmpty() || "null".equalsIgnoreCase(url)) return null;
        File dir = new File(app.getCacheDir(), "widget_posters");
        if (!dir.exists() && !dir.mkdirs()) {
            // Tetap lanjut: cache gagal ditulis, bitmap diambil dari jaringan saja
        }
        File cached = new File(dir, Integer.toHexString(url.hashCode()) + ".img");
        if (cached.exists()) {
            Bitmap bmp = decodeScaled(cached, THUMB_W, THUMB_H);
            if (bmp != null) return bmp;
            // File rusak: hapus lalu unduh ulang
            //noinspection ResultOfMethodCallIgnored
            cached.delete();
        }
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setConnectTimeout(6000);
            conn.setReadTimeout(8000);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("User-Agent", "Shisen/1.0");
            if (conn.getResponseCode() != 200) return null;
            File tmp = new File(dir, cached.getName() + ".tmp");
            try (InputStream in = conn.getInputStream();
                 FileOutputStream out = new FileOutputStream(tmp)) {
                byte[] buf = new byte[8 * 1024];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            }
            if (!tmp.renameTo(cached)) {
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
                return null;
            }
            return decodeScaled(cached, THUMB_W, THUMB_H);
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static Bitmap decodeScaled(File file, int reqW, int reqH) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getAbsolutePath(), bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
            int sample = 1;
            while (bounds.outWidth / (sample * 2) >= reqW && bounds.outHeight / (sample * 2) >= reqH) {
                sample *= 2;
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            opts.inPreferredConfig = Bitmap.Config.RGB_565;
            return BitmapFactory.decodeFile(file.getAbsolutePath(), opts);
        } catch (Throwable ignored) {
            return null;
        }
    }
}
