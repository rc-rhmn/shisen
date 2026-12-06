package id.shisen.app.data.download;

import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.TrackGroup;
import androidx.media3.common.TrackSelectionOverride;
import androidx.media3.database.DatabaseProvider;
import androidx.media3.database.StandaloneDatabaseProvider;
import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.DataSpec;
import androidx.media3.datasource.cache.Cache;
import androidx.media3.datasource.cache.NoOpCacheEvictor;
import androidx.media3.datasource.cache.SimpleCache;
import androidx.media3.datasource.okhttp.OkHttpDataSource;
import androidx.media3.exoplayer.DefaultRenderersFactory;
import androidx.media3.exoplayer.offline.Download;
import androidx.media3.exoplayer.offline.DownloadCursor;
import androidx.media3.exoplayer.offline.DownloadHelper;
import androidx.media3.exoplayer.offline.DownloadManager;
import androidx.media3.exoplayer.offline.DownloadRequest;
import androidx.media3.exoplayer.offline.DownloadService;
import androidx.media3.exoplayer.source.TrackGroupArray;
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import id.shisen.app.data.db.MenatapDatabase;
import id.shisen.app.data.db.MenatapDatabase.DownloadRecord;
import id.shisen.app.data.model.Anime;
import id.shisen.app.data.model.Episode;
import id.shisen.app.data.model.StreamSource;
import id.shisen.app.data.model.SubtitleTrack;
import id.shisen.app.data.service.HttpClientProvider;
import id.shisen.app.data.service.NetworkConfig;
import id.shisen.app.data.service.StreamResolver;
import id.shisen.app.data.subtitle.GtxTranslator;
import id.shisen.app.data.subtitle.SubtitleCue;
import id.shisen.app.data.subtitle.SubtitleParser;
import id.shisen.app.util.AppSettings;
import id.shisen.app.util.DownloadStorageHelper;
import okhttp3.Request;
import okhttp3.Response;

/**
 * Orkestrator unduhan episode offline berbasis Media3 DownloadManager + SimpleCache.
 * Menangani resolusi stream, penyimpanan subtitle lokal (.vtt), sinkronisasi SQLite,
 * serta pelepasan cache saat migrasi storage.
 */
public class EpisodeDownloadManager {

    private static final String TAG = "EpisodeDownloadManager";
    private static final int STOP_REASON_PAUSED = 1;

    private static volatile EpisodeDownloadManager instance;

    private final Context appContext;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService ioExecutor = Executors.newFixedThreadPool(2);
    // Resolusi stream batch diproses satu per satu agar agregator tidak terkena rate-limit
    private final ExecutorService batchResolveExecutor = Executors.newSingleThreadExecutor();
    private final CopyOnWriteArrayList<DownloadListener> listeners = new CopyOnWriteArrayList<>();
    private final Map<String, Map<String, String>> hostHeadersMap = new ConcurrentHashMap<>();

    private DatabaseProvider databaseProvider;
    private SimpleCache downloadCache;
    private DataSource.Factory headerInjectingFactory;
    private DownloadManager media3DownloadManager;
    private volatile boolean initialized = false;
    private volatile boolean isPollingProgress = false;

    private final Runnable progressPollRunnable = new Runnable() {
        @Override
        public void run() {
            if (!initialized || media3DownloadManager == null) {
                isPollingProgress = false;
                return;
            }
            List<Download> current = media3DownloadManager.getCurrentDownloads();
            if (current.isEmpty()) {
                isPollingProgress = false;
                return;
            }
            for (Download d : current) {
                syncDownloadToDb(d);
            }
            notifyListeners();
            mainHandler.postDelayed(this, 1000L);
        }
    };

    private void ensureProgressPolling() {
        mainHandler.post(() -> {
            if (isPollingProgress || !initialized || media3DownloadManager == null) return;
            if (!media3DownloadManager.getCurrentDownloads().isEmpty()) {
                isPollingProgress = true;
                mainHandler.postDelayed(progressPollRunnable, 1000L);
            }
        });
    }

    public interface DownloadListener {
        void onDownloadsChanged();
    }

    public interface EnqueueCallback {
        void onResult(boolean started, String message);
    }

    public static EpisodeDownloadManager getInstance(Context context) {
        if (instance == null) {
            synchronized (EpisodeDownloadManager.class) {
                if (instance == null) {
                    instance = new EpisodeDownloadManager(context.getApplicationContext());
                }
            }
        }
        return instance;
    }

    private EpisodeDownloadManager(Context context) {
        this.appContext = context;
        ensureInitializedAsync();
    }

    /** Memastikan Media3 SimpleCache & DownloadManager diinisialisasi di background thread tanpa memblokir UI. */
    public void ensureInitializedAsync() {
        if (initialized) return;
        ioExecutor.execute(() -> {
            boolean didInit = false;
            synchronized (this) {
                if (!initialized) {
                    initLocked();
                    didInit = true;
                }
            }
            if (didInit) {
                notifyListeners();
            }
        });
    }

    private synchronized void initLocked() {
        if (initialized) return;
        loadPersistedHeaders();

        File cacheDir = DownloadStorageHelper.getMediaCacheDir(appContext);
        databaseProvider = new StandaloneDatabaseProvider(appContext);
        downloadCache = new SimpleCache(cacheDir, new NoOpCacheEvictor(), databaseProvider);

        OkHttpDataSource.Factory baseOkHttp = new OkHttpDataSource.Factory(HttpClientProvider.getClient())
                .setUserAgent(HttpClientProvider.USER_AGENT);

        headerInjectingFactory = () -> {
            DataSource upstream = baseOkHttp.createDataSource();
            return new DataSource() {
                @Override
                public void addTransferListener(@NonNull androidx.media3.datasource.TransferListener transferListener) {
                    upstream.addTransferListener(transferListener);
                }

                @Override
                public long open(@NonNull DataSpec dataSpec) throws java.io.IOException {
                    Map<String, String> mergedHeaders = new HashMap<>(dataSpec.httpRequestHeaders);
                    String host = dataSpec.uri.getHost() != null
                            ? dataSpec.uri.getHost().toLowerCase(Locale.US) : "";
                    Map<String, String> saved = hostHeadersMap.get(host);
                    if (saved != null) {
                        for (Map.Entry<String, String> e : saved.entrySet()) {
                            if (!mergedHeaders.containsKey(e.getKey())) {
                                mergedHeaders.put(e.getKey(), e.getValue());
                            }
                        }
                    }
                    if (!mergedHeaders.containsKey("Referer")) {
                        String ref = NetworkConfig.resolveAppropriateReferer(host, "", dataSpec.uri.toString());
                        mergedHeaders.put("Referer", ref);
                    }
                    DataSpec patched = dataSpec.buildUpon().setHttpRequestHeaders(mergedHeaders).build();
                    return upstream.open(patched);
                }

                @Override
                public int read(@NonNull byte[] buffer, int offset, int length) throws java.io.IOException {
                    return upstream.read(buffer, offset, length);
                }

                @Override
                public Uri getUri() {
                    return upstream.getUri();
                }

                @Override
                public Map<String, List<String>> getResponseHeaders() {
                    return upstream.getResponseHeaders();
                }

                @Override
                public void close() throws java.io.IOException {
                    upstream.close();
                }
            };
        };

        media3DownloadManager = new DownloadManager(
                appContext,
                databaseProvider,
                downloadCache,
                headerInjectingFactory,
                Executors.newFixedThreadPool(2)
        );
        media3DownloadManager.setMaxParallelDownloads(2);
        media3DownloadManager.addListener(new DownloadManager.Listener() {
            @Override
            public void onDownloadChanged(@NonNull DownloadManager downloadManager,
                                          @NonNull Download download,
                                          Exception finalException) {
                syncDownloadToDb(download);
                notifyListeners();
                if (download.state == Download.STATE_DOWNLOADING || download.state == Download.STATE_QUEUED) {
                    ensureProgressPolling();
                }
            }

            @Override
            public void onDownloadRemoved(@NonNull DownloadManager downloadManager, @NonNull Download download) {
                MenatapDatabase.getInstance(appContext).deleteDownload(download.request.id);
                notifyListeners();
            }
        });

        syncAllExistingFromMedia3();
        initialized = true;
        ensureProgressPolling();
    }

    public synchronized DownloadManager getMedia3DownloadManager() {
        if (!initialized) initLocked();
        return media3DownloadManager;
    }

    public synchronized Cache getCache() {
        if (!initialized) initLocked();
        return downloadCache;
    }

    /** Mengambil objek Download Media3 yang sudah selesai penuh agar pemutar offline memakai streamKeys & cache key persis. */
    public synchronized Download getCompletedMedia3Download(String slug, int epNumber) {
        if (slug == null || slug.isEmpty()) return null;
        if (!initialized) initLocked();
        if (media3DownloadManager == null) return null;
        try {
            String id = MenatapDatabase.buildDownloadId(slug, epNumber);
            Download d = media3DownloadManager.getDownloadIndex().getDownload(id);
            if (d != null && d.state == Download.STATE_COMPLETED) {
                return d;
            }
        } catch (Throwable e) {
            Log.w(TAG, "Gagal membaca indeks unduhan Media3: " + e.getMessage());
        }
        return null;
    }

    public void addListener(DownloadListener listener) {
        if (listener != null && !listeners.contains(listener)) {
            listeners.add(listener);
        }
        ensureInitializedAsync();
    }

    public void removeListener(DownloadListener listener) {
        listeners.remove(listener);
    }

    private void notifyListeners() {
        mainHandler.post(() -> {
            for (DownloadListener l : listeners) {
                try {
                    l.onDownloadsChanged();
                } catch (Throwable ignored) {}
            }
        });
    }

    public interface BatchEnqueueCallback {
        void onBatchQueued(int queuedCount, int skippedCount);
    }

    public void enqueueDownload(Anime anime, Episode episode, EnqueueCallback callback) {
        enqueueDownload(anime, episode, AppSettings.getPreferredDownloadQuality(appContext), callback);
    }

    public void enqueueDownload(Anime anime, Episode episode, String targetQuality, EnqueueCallback callback) {
        if (anime == null || episode == null) {
            if (callback != null) mainHandler.post(() -> callback.onResult(false, "Data episode tidak valid"));
            return;
        }
        String resolvedQuality = AppSettings.normalizeDownloadQuality(targetQuality);
        String id = MenatapDatabase.buildDownloadId(anime.slug, episode.number);
        DownloadRecord existing = MenatapDatabase.getInstance(appContext).getDownloadById(id);
        if (existing != null && existing.status == DownloadRecord.STATUS_COMPLETED) {
            if (callback != null) mainHandler.post(() -> callback.onResult(false, "Episode sudah diunduh"));
            return;
        }

        upsertPendingRecord(anime, episode, id);
        notifyListeners();

        StreamResolver.resolve(anime, episode, new StreamResolver.Callback() {
            @Override
            public void onSuccess(StreamSource source) {
                if (source == null || source.url == null || source.url.isEmpty()) {
                    MenatapDatabase.getInstance(appContext).updateDownloadState(
                            id, DownloadRecord.STATUS_FAILED, 0, 0, 0);
                    notifyListeners();
                    if (callback != null) mainHandler.post(() -> callback.onResult(false, "Stream tidak ditemukan"));
                    return;
                }
                ioExecutor.execute(() -> startMedia3Download(anime, episode, source, id, resolvedQuality, callback));
            }

            @Override
            public void onError(Throwable t) {
                MenatapDatabase.getInstance(appContext).updateDownloadState(
                        id, DownloadRecord.STATUS_FAILED, 0, 0, 0);
                notifyListeners();
                String msg = (t != null && t.getMessage() != null) ? t.getMessage() : "Gagal resolve stream";
                if (callback != null) mainHandler.post(() -> callback.onResult(false, msg));
            }
        });
    }

    /** Mengantrekan beberapa episode sekaligus secara berurutan dengan target resolusi pilihan pengguna. */
    public void enqueueBatchDownloads(Anime anime, List<Episode> episodes, String targetQuality, BatchEnqueueCallback callback) {
        if (anime == null || episodes == null || episodes.isEmpty()) {
            if (callback != null) mainHandler.post(() -> callback.onBatchQueued(0, 0));
            return;
        }
        String resolvedQuality = AppSettings.normalizeDownloadQuality(targetQuality);
        MenatapDatabase db = MenatapDatabase.getInstance(appContext);
        List<Episode> eligible = new ArrayList<>();
        final int[] skippedArr = {0};
        db.runInTransaction(() -> {
            for (Episode ep : episodes) {
                if (ep == null) continue;
                String id = MenatapDatabase.buildDownloadId(anime.slug, ep.number);
                DownloadRecord existing = db.getDownloadById(id);
                if (existing != null && (existing.status == DownloadRecord.STATUS_COMPLETED
                        || existing.status == DownloadRecord.STATUS_DOWNLOADING
                        || existing.status == DownloadRecord.STATUS_QUEUED)) {
                    skippedArr[0]++;
                    continue;
                }
                upsertPendingRecord(anime, ep, id);
                eligible.add(ep);
            }
        });
        int skipped = skippedArr[0];
        if (!eligible.isEmpty()) {
            notifyListeners();
        }
        if (callback != null) {
            final int qCount = eligible.size();
            final int sCount = skipped;
            mainHandler.post(() -> callback.onBatchQueued(qCount, sCount));
        }

        for (Episode ep : eligible) {
            final String dlId = MenatapDatabase.buildDownloadId(anime.slug, ep.number);
            batchResolveExecutor.execute(() -> {
                DownloadRecord current = MenatapDatabase.getInstance(appContext).getDownloadById(dlId);
                if (current == null || current.status == DownloadRecord.STATUS_COMPLETED) {
                    return;
                }
                final java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(1);
                StreamResolver.resolve(anime, ep, new StreamResolver.Callback() {
                    @Override
                    public void onSuccess(StreamSource source) {
                        if (source == null || source.url == null || source.url.isEmpty()) {
                            MenatapDatabase.getInstance(appContext).updateDownloadState(
                                    dlId, DownloadRecord.STATUS_FAILED, 0, 0, 0);
                            notifyListeners();
                        } else {
                            startMedia3Download(anime, ep, source, dlId, resolvedQuality, null);
                        }
                        latch.countDown();
                    }

                    @Override
                    public void onError(Throwable t) {
                        MenatapDatabase.getInstance(appContext).updateDownloadState(
                                dlId, DownloadRecord.STATUS_FAILED, 0, 0, 0);
                        notifyListeners();
                        latch.countDown();
                    }
                });
                try {
                    latch.await(25, java.util.concurrent.TimeUnit.SECONDS);
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                }
            });
        }
    }

    private void upsertPendingRecord(Anime anime, Episode episode, String id) {
        DownloadRecord pending = new DownloadRecord();
        pending.id = id;
        pending.slug = anime.slug;
        pending.animeTitle = anime.title;
        pending.poster = anime.poster;
        pending.epNumber = episode.number;
        pending.epTitle = episode.title != null && !episode.title.isEmpty()
                ? episode.title : "Episode " + episode.number;
        pending.status = DownloadRecord.STATUS_QUEUED;
        pending.progress = 0;
        pending.storageType = DownloadStorageHelper.getEffectiveStorageType(appContext);
        MenatapDatabase.getInstance(appContext).upsertDownload(pending);
    }

    private void startMedia3Download(Anime anime, Episode episode, StreamSource source,
                                     String id, String targetQuality, EnqueueCallback callback) {
        try {
            boolean isHls = source.isHls || (source.url != null && source.url.contains(".m3u8"));
            String chosenUrl = isHls ? source.url : pickUrlForTargetQuality(source, targetQuality);
            if (chosenUrl == null || chosenUrl.isEmpty()) chosenUrl = source.url;

            Map<String, String> headers = new HashMap<>();
            if (source.headers != null) headers.putAll(source.headers);
            Uri uri = Uri.parse(chosenUrl);
            String host = uri.getHost() != null ? uri.getHost().toLowerCase(Locale.US) : "";
            if (!headers.containsKey("Referer") || headers.get("Referer") == null || headers.get("Referer").isEmpty()) {
                headers.put("Referer", NetworkConfig.resolveAppropriateReferer(host, source.provider, chosenUrl));
            }
            if (!headers.containsKey("Origin") || headers.get("Origin") == null || headers.get("Origin").isEmpty()) {
                String ref = headers.get("Referer");
                if (ref != null && !ref.isEmpty()) {
                    headers.put("Origin", ref.endsWith("/") ? ref.substring(0, ref.length() - 1) : ref);
                }
            }
            if (!host.isEmpty()) {
                hostHeadersMap.put(host, headers);
            }

            JSONObject headersJson = new JSONObject();
            for (Map.Entry<String, String> e : headers.entrySet()) {
                headersJson.put(e.getKey(), e.getValue());
            }

            // Unduh subtitle terbaik ke file .vtt lokal (jika tersedia)
            String localSubPath = downloadBestSubtitle(anime.slug, episode.number, source, headers.get("Referer"));

            DownloadRecord rec = new DownloadRecord();
            rec.id = id;
            rec.slug = anime.slug;
            rec.animeTitle = anime.title;
            rec.poster = anime.poster;
            rec.epNumber = episode.number;
            rec.epTitle = episode.title != null && !episode.title.isEmpty()
                    ? episode.title : "Episode " + episode.number;
            rec.streamUrl = chosenUrl;
            rec.headersJson = headersJson.toString();
            rec.isHls = isHls || chosenUrl.contains(".m3u8");
            rec.subtitlePath = localSubPath != null ? localSubPath : "";
            rec.status = DownloadRecord.STATUS_QUEUED;
            rec.progress = 0;
            rec.storageType = DownloadStorageHelper.getEffectiveStorageType(appContext);
            MenatapDatabase.getInstance(appContext).upsertDownload(rec);

            String mimeType = rec.isHls ? MimeTypes.APPLICATION_M3U8 : MimeTypes.VIDEO_MP4;
            if (rec.isHls) {
                enqueueHlsSingleVariantDownload(id, uri, targetQuality, callback);
                return;
            }
            DownloadRequest request = new DownloadRequest.Builder(id, uri)
                    .setMimeType(mimeType)
                    .build();

            DownloadService.sendAddDownload(
                    appContext,
                    EpisodeDownloadService.class,
                    request,
                    false
            );
            notifyListeners();
            if (callback != null) {
                mainHandler.post(() -> callback.onResult(true, null));
            }
        } catch (Throwable e) {
            Log.e(TAG, "Gagal memulai download: " + e.getMessage(), e);
            MenatapDatabase.getInstance(appContext).updateDownloadState(
                    id, DownloadRecord.STATUS_FAILED, 0, 0, 0);
            notifyListeners();
            if (callback != null) {
                mainHandler.post(() -> callback.onResult(false, e.getMessage()));
            }
        }
    }

    /** Ekstrak tinggi resolusi (mis. "720p" -> 720, "auto" -> 0). */
    public static int parseResolutionHeight(String qualityKey) {
        if (qualityKey == null || qualityKey.trim().isEmpty()) return 0;
        String digits = qualityKey.replaceAll("[^0-9]", "");
        if (digits.isEmpty()) return 0;
        try {
            int val = Integer.parseInt(digits);
            return val > 0 ? val : 0;
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    /** Pilih URL terbaik untuk sumber non-ABR (qualityUrls) sesuai resolusi pilihan user. */
    public static String pickUrlForTargetQuality(StreamSource source, String targetQuality) {
        if (source == null) return "";
        String fallback = source.url != null ? source.url : "";
        if (source.qualityUrls == null || source.qualityUrls.isEmpty()) {
            return fallback;
        }
        int targetH = parseResolutionHeight(targetQuality);
        String bestAtOrBelow = null;
        int bestAtOrBelowH = -1;
        String bestAbove = null;
        int bestAboveH = Integer.MAX_VALUE;
        String highestUrl = null;
        int highestH = -1;

        for (Map.Entry<String, String> entry : source.qualityUrls.entrySet()) {
            String url = entry.getValue();
            if (url == null || url.trim().isEmpty()) continue;
            int h = parseResolutionHeight(entry.getKey());
            if (h > highestH) {
                highestH = h;
                highestUrl = url;
            }
            if (targetH > 0 && h > 0) {
                if (h <= targetH && h > bestAtOrBelowH) {
                    bestAtOrBelowH = h;
                    bestAtOrBelow = url;
                } else if (h > targetH && h < bestAboveH) {
                    bestAboveH = h;
                    bestAbove = url;
                }
            }
        }
        if (targetH <= 0) {
            return highestUrl != null ? highestUrl : fallback;
        }
        if (bestAtOrBelow != null) return bestAtOrBelow;
        if (bestAbove != null) return bestAbove;
        return fallback;
    }

    /**
     * Memilih hanya 1 track video sesuai target resolusi user dan 1 audio utama Jepang pada playlist HLS multi-varian.
     */
    private void enqueueHlsSingleVariantDownload(String id, Uri uri, String targetQuality, EnqueueCallback callback) {
        final int targetHeight = parseResolutionHeight(targetQuality);
        synchronized (this) {
            if (!initialized) initLocked();
        }
        mainHandler.post(() -> {
            try {
                MediaItem mediaItem = new MediaItem.Builder()
                        .setUri(uri)
                        .setMimeType(MimeTypes.APPLICATION_M3U8)
                        .build();
                DefaultTrackSelector.Parameters.Builder paramBuilder = new DefaultTrackSelector.Parameters.Builder(appContext)
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                        .setPreferredAudioLanguages("ja", "jpn", "jp");
                if (targetHeight > 0) {
                    int maxW = targetHeight >= 1080 ? 1920
                            : targetHeight >= 720 ? 1280
                            : targetHeight >= 480 ? 854 : 640;
                    paramBuilder.setMaxVideoSize(maxW, targetHeight);
                } else {
                    paramBuilder.setForceHighestSupportedBitrate(true);
                }
                DefaultTrackSelector.Parameters params = paramBuilder.build();

                DownloadHelper helper = DownloadHelper.forMediaItem(
                        mediaItem,
                        params,
                        new DefaultRenderersFactory(appContext),
                        headerInjectingFactory
                );
                helper.prepare(new DownloadHelper.Callback() {
                    @Override
                    public void onPrepared(@NonNull DownloadHelper preparedHelper) {
                        applyExplicitSingleTrackSelection(preparedHelper, params, targetHeight);
                        DownloadRequest request = preparedHelper.getDownloadRequest(id, null);
                        Log.d(TAG, "HLS DownloadRequest siap: id=" + id + " targetH=" + targetHeight
                                + " streamKeys=" + request.streamKeys.size());
                        preparedHelper.release();
                        DownloadService.sendAddDownload(
                                appContext,
                                EpisodeDownloadService.class,
                                request,
                                false
                        );
                        notifyListeners();
                        if (callback != null) callback.onResult(true, null);
                    }

                    @Override
                    public void onPrepareError(@NonNull DownloadHelper preparedHelper, @NonNull java.io.IOException e) {
                        Log.w(TAG, "DownloadHelper prepare gagal, fallback standar: " + e.getMessage());
                        preparedHelper.release();
                        DownloadRequest fallback = new DownloadRequest.Builder(id, uri)
                                .setMimeType(MimeTypes.APPLICATION_M3U8)
                                .build();
                        DownloadService.sendAddDownload(
                                appContext,
                                EpisodeDownloadService.class,
                                fallback,
                                false
                        );
                        notifyListeners();
                        if (callback != null) callback.onResult(true, null);
                    }
                });
            } catch (Throwable e) {
                Log.w(TAG, "Gagal init DownloadHelper, fallback standar: " + e.getMessage());
                DownloadRequest fallback = new DownloadRequest.Builder(id, uri)
                        .setMimeType(MimeTypes.APPLICATION_M3U8)
                        .build();
                DownloadService.sendAddDownload(
                        appContext,
                        EpisodeDownloadService.class,
                        fallback,
                        false
                );
                notifyListeners();
                if (callback != null) callback.onResult(true, null);
            }
        });
    }

    /** Memilih 1 track video terbaik sesuai targetHeight (atau tertinggi jika 0) & 1 track audio Jepang. */
    private static void applyExplicitSingleTrackSelection(
            DownloadHelper helper,
            DefaultTrackSelector.Parameters baseParams,
            int targetHeight) {
        int periodCount = helper.getPeriodCount();
        for (int p = 0; p < periodCount; p++) {
            TrackGroupArray groups = helper.getTrackGroups(p);
            TrackGroup bestAtOrBelowGroup = null;
            int bestAtOrBelowIndex = -1;
            int bestAtOrBelowHeight = -1;
            int bestAtOrBelowBitrate = -1;

            TrackGroup bestAboveGroup = null;
            int bestAboveIndex = -1;
            int bestAboveHeight = Integer.MAX_VALUE;
            int bestAboveBitrate = -1;

            TrackGroup highestGroup = null;
            int highestIndex = -1;
            int highestScore = -1;

            TrackGroup firstAudioGroup = null;
            int firstAudioIndex = -1;
            TrackGroup jpAudioGroup = null;
            int jpAudioIndex = -1;

            for (int g = 0; g < groups.length; g++) {
                TrackGroup tg = groups.get(g);
                for (int t = 0; t < tg.length; t++) {
                    Format f = tg.getFormat(t);
                    if (MimeTypes.isVideo(f.sampleMimeType)) {
                        int h = Math.max(0, f.height);
                        int br = Math.max(0, f.bitrate);
                        int score = (h * 100_000) + (br / 1000);
                        if (score > highestScore) {
                            highestScore = score;
                            highestGroup = tg;
                            highestIndex = t;
                        }
                        if (targetHeight > 0 && h > 0) {
                            if (h <= targetHeight) {
                                if (h > bestAtOrBelowHeight || (h == bestAtOrBelowHeight && br > bestAtOrBelowBitrate)) {
                                    bestAtOrBelowHeight = h;
                                    bestAtOrBelowBitrate = br;
                                    bestAtOrBelowGroup = tg;
                                    bestAtOrBelowIndex = t;
                                }
                            } else {
                                if (h < bestAboveHeight || (h == bestAboveHeight && br > bestAboveBitrate)) {
                                    bestAboveHeight = h;
                                    bestAboveBitrate = br;
                                    bestAboveGroup = tg;
                                    bestAboveIndex = t;
                                }
                            }
                        }
                    } else if (MimeTypes.isAudio(f.sampleMimeType)) {
                        if (firstAudioGroup == null) {
                            firstAudioGroup = tg;
                            firstAudioIndex = t;
                        }
                        if (jpAudioGroup == null
                                && StreamResolver.isJapaneseAudioTrack(f.language, f.label)) {
                            jpAudioGroup = tg;
                            jpAudioIndex = t;
                        }
                    }
                }
            }

            TrackGroup chosenVideoGroup = targetHeight > 0
                    ? (bestAtOrBelowGroup != null ? bestAtOrBelowGroup : (bestAboveGroup != null ? bestAboveGroup : highestGroup))
                    : highestGroup;
            int chosenVideoIndex = targetHeight > 0
                    ? (bestAtOrBelowGroup != null ? bestAtOrBelowIndex : (bestAboveGroup != null ? bestAboveIndex : highestIndex))
                    : highestIndex;

            if (chosenVideoGroup != null) {
                DefaultTrackSelector.Parameters.Builder b = baseParams.buildUpon()
                        .clearOverrides()
                        .setPreferredAudioLanguages("ja", "jpn", "jp")
                        .addOverride(new TrackSelectionOverride(chosenVideoGroup, chosenVideoIndex));
                TrackGroup chosenAudioGroup = jpAudioGroup != null ? jpAudioGroup : firstAudioGroup;
                int chosenAudioIndex = jpAudioGroup != null ? jpAudioIndex : firstAudioIndex;
                if (chosenAudioGroup != null) {
                    b.addOverride(new TrackSelectionOverride(chosenAudioGroup, chosenAudioIndex));
                }
                helper.replaceTrackSelections(p, b.build());
            }
        }
    }

    private String downloadBestSubtitle(String slug, int epNumber, StreamSource source, String referer) {
        if (source == null || source.subtitles == null || source.subtitles.isEmpty()) return null;
        SubtitleTrack chosen = null;
        boolean needTranslateToId = false;

        for (SubtitleTrack t : source.subtitles) {
            if (t == null || t.url == null || t.url.isEmpty()) continue;
            String lang = t.lang != null ? t.lang.toLowerCase(Locale.US) : "";
            String label = t.label != null ? t.label.toLowerCase(Locale.US) : "";
            if (lang.startsWith("id") || lang.contains("ind") || label.contains("indonesia")) {
                chosen = t;
                break;
            }
        }
        if (chosen == null) {
            for (SubtitleTrack t : source.subtitles) {
                if (t == null || t.url == null || t.url.isEmpty()) continue;
                String lang = t.lang != null ? t.lang.toLowerCase(Locale.US) : "";
                String label = t.label != null ? t.label.toLowerCase(Locale.US) : "";
                if (lang.startsWith("en") || label.contains("english")) {
                    chosen = t;
                    needTranslateToId = AppSettings.SUB_LANG_ID.equalsIgnoreCase(AppSettings.getDefaultSubtitleLang(appContext));
                    break;
                }
            }
        }
        if (chosen == null) chosen = source.subtitles.get(0);
        if (chosen == null || chosen.url == null || chosen.url.isEmpty()) return null;

        try {
            Request.Builder rb = new Request.Builder()
                    .url(chosen.url)
                    .header("User-Agent", HttpClientProvider.USER_AGENT);
            if (referer != null && !referer.isEmpty()) rb.header("Referer", referer);

            try (Response resp = HttpClientProvider.getClient().newCall(rb.build()).execute()) {
                if (!resp.isSuccessful() || resp.body() == null) return null;
                String raw = resp.body().string();
                List<SubtitleCue> cues = SubtitleParser.parse(raw);
                if (cues.isEmpty()) return null;

                if (needTranslateToId) {
                    try {
                        List<String> translated = GtxTranslator.translateBatchSync(appContext, cues);
                        if (translated != null && translated.size() == cues.size()) {
                            for (int i = 0; i < cues.size(); i++) {
                                String tr = translated.get(i);
                                if (tr != null && !tr.trim().isEmpty()) {
                                    cues.get(i).text = tr;
                                }
                            }
                        }
                    } catch (Throwable ignored) {
                        // Simpan versi English jika GTX gagal agar offline tetap punya subtitle
                    }
                }

                String vtt = serializeToVtt(cues);
                File subDir = DownloadStorageHelper.getSubtitlesDir(appContext);
                File out = new File(subDir, MenatapDatabase.buildDownloadId(slug, epNumber) + ".vtt");
                try (FileOutputStream fos = new FileOutputStream(out)) {
                    fos.write(vtt.getBytes(StandardCharsets.UTF_8));
                }
                return out.getAbsolutePath();
            }
        } catch (Throwable e) {
            Log.w(TAG, "Gagal simpan subtitle lokal: " + e.getMessage());
            return null;
        }
    }

    private static String serializeToVtt(List<SubtitleCue> cues) {
        StringBuilder sb = new StringBuilder("WEBVTT\n\n");
        for (SubtitleCue c : cues) {
            sb.append(formatVttTime(c.startMs)).append(" --> ").append(formatVttTime(c.endMs)).append('\n');
            sb.append(c.text != null ? c.text : "").append("\n\n");
        }
        return sb.toString();
    }

    private static String formatVttTime(long ms) {
        long safe = Math.max(0L, ms);
        long hours = safe / 3_600_000L;
        long mins = (safe % 3_600_000L) / 60_000L;
        long secs = (safe % 60_000L) / 1000L;
        long millis = safe % 1000L;
        return String.format(Locale.US, "%02d:%02d:%02d.%03d", hours, mins, secs, millis);
    }

    public void pauseDownload(String id) {
        if (id == null) return;
        DownloadService.sendSetStopReason(appContext, EpisodeDownloadService.class, id, STOP_REASON_PAUSED, false);
        MenatapDatabase.DownloadRecord rec = MenatapDatabase.getInstance(appContext).getDownloadById(id);
        if (rec != null) {
            MenatapDatabase.getInstance(appContext).updateDownloadState(
                    id, DownloadRecord.STATUS_PAUSED, rec.progress, rec.bytesDownloaded, rec.totalBytes);
            notifyListeners();
        }
    }

    public void resumeDownload(String id) {
        if (id == null) return;
        DownloadService.sendSetStopReason(appContext, EpisodeDownloadService.class, id, Download.STOP_REASON_NONE, false);
        MenatapDatabase.DownloadRecord rec = MenatapDatabase.getInstance(appContext).getDownloadById(id);
        if (rec != null) {
            MenatapDatabase.getInstance(appContext).updateDownloadState(
                    id, DownloadRecord.STATUS_QUEUED, rec.progress, rec.bytesDownloaded, rec.totalBytes);
            notifyListeners();
        }
    }

    public void removeDownload(String id) {
        if (id == null) return;
        DownloadService.sendRemoveDownload(appContext, EpisodeDownloadService.class, id, false);
        ioExecutor.execute(() -> {
            DownloadRecord rec = MenatapDatabase.getInstance(appContext).getDownloadById(id);
            if (rec != null && rec.subtitlePath != null && !rec.subtitlePath.isEmpty()) {
                File f = new File(rec.subtitlePath);
                if (f.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    f.delete();
                }
            }
            MenatapDatabase.getInstance(appContext).deleteDownload(id);
            DownloadStorageHelper.invalidateUsedBytesCache();
            notifyListeners();
        });
    }

    private void syncDownloadToDb(Download d) {
        int mappedStatus;
        switch (d.state) {
            case Download.STATE_COMPLETED:
                mappedStatus = DownloadRecord.STATUS_COMPLETED;
                break;
            case Download.STATE_DOWNLOADING:
            case Download.STATE_RESTARTING:
                mappedStatus = DownloadRecord.STATUS_DOWNLOADING;
                break;
            case Download.STATE_STOPPED:
                mappedStatus = DownloadRecord.STATUS_PAUSED;
                break;
            case Download.STATE_FAILED:
                mappedStatus = DownloadRecord.STATUS_FAILED;
                break;
            case Download.STATE_REMOVING:
                return;
            default:
                mappedStatus = DownloadRecord.STATUS_QUEUED;
                break;
        }
        int pct = d.getPercentDownloaded() >= 0
                ? Math.round(d.getPercentDownloaded())
                : (mappedStatus == DownloadRecord.STATUS_COMPLETED ? 100 : 0);
        long bytes = d.getBytesDownloaded();
        long total = d.contentLength > 0 ? d.contentLength : bytes;
        if (mappedStatus == DownloadRecord.STATUS_COMPLETED) {
            DownloadStorageHelper.invalidateUsedBytesCache();
        }
        MenatapDatabase.getInstance(appContext).updateDownloadState(
                d.request.id, mappedStatus, pct, bytes, total);
    }

    private void syncAllExistingFromMedia3() {
        try (DownloadCursor cursor = media3DownloadManager.getDownloadIndex().getDownloads()) {
            MenatapDatabase.getInstance(appContext).runInTransaction(() -> {
                while (cursor.moveToNext()) {
                    syncDownloadToDb(cursor.getDownload());
                }
            });
        } catch (Throwable e) {
            Log.w(TAG, "Sinkronisasi awal download gagal: " + e.getMessage());
        }
    }

    private void loadPersistedHeaders() {
        List<DownloadRecord> all = MenatapDatabase.getInstance(appContext).getAllDownloads();
        for (DownloadRecord rec : all) {
            if (rec.streamUrl == null || rec.streamUrl.isEmpty() || rec.headersJson == null) continue;
            try {
                String host = Uri.parse(rec.streamUrl).getHost();
                if (host == null || host.isEmpty()) continue;
                JSONObject obj = new JSONObject(rec.headersJson);
                Map<String, String> map = new HashMap<>();
                Iterator<String> keys = obj.keys();
                while (keys.hasNext()) {
                    String k = keys.next();
                    map.put(k, obj.optString(k, ""));
                }
                hostHeadersMap.put(host.toLowerCase(Locale.US), map);
            } catch (Throwable ignored) {}
        }
    }

    /**
     * Dipanggil sebelum migrasi storage: melepas SimpleCache & DownloadManager agar folder tidak terkunci.
     */
    public synchronized void releaseForMigration() {
        if (!initialized) return;
        mainHandler.removeCallbacks(progressPollRunnable);
        isPollingProgress = false;
        try {
            if (media3DownloadManager != null) {
                media3DownloadManager.pauseDownloads();
                media3DownloadManager.release();
                media3DownloadManager = null;
            }
        } catch (Throwable ignored) {}
        try {
            if (downloadCache != null) {
                downloadCache.release();
                downloadCache = null;
            }
        } catch (Throwable ignored) {}
        initialized = false;
    }

    /**
     * Dipanggil setelah migrasi storage selesai: perbarui path subtitle & inisialisasi ulang cache di root baru.
     */
    public synchronized void reinitAfterMigration(String newStorageType) {
        File newSubDir = DownloadStorageHelper.getSubtitlesDir(appContext);
        List<DownloadRecord> all = MenatapDatabase.getInstance(appContext).getAllDownloads();
        for (DownloadRecord rec : all) {
            if (rec.subtitlePath != null && !rec.subtitlePath.isEmpty()) {
                File oldName = new File(rec.subtitlePath);
                File moved = new File(newSubDir, oldName.getName());
                if (moved.exists()) {
                    MenatapDatabase.getInstance(appContext).updateDownloadSubtitlePath(rec.id, moved.getAbsolutePath());
                }
            }
        }
        MenatapDatabase.getInstance(appContext).updateAllDownloadsStorageType(newStorageType);
        DownloadStorageHelper.invalidateUsedBytesCache();
        initLocked();
        notifyListeners();
    }

    public static Map<String, String> parseHeadersJson(String json) {
        Map<String, String> map = new HashMap<>();
        if (json == null || json.isEmpty()) return map;
        try {
            JSONObject obj = new JSONObject(json);
            Iterator<String> keys = obj.keys();
            while (keys.hasNext()) {
                String k = keys.next();
                map.put(k, obj.optString(k, ""));
            }
        } catch (Throwable ignored) {}
        return map;
    }
}
