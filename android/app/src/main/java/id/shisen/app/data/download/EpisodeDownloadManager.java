package id.shisen.app.data.download;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.Toast;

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
import androidx.media3.exoplayer.scheduler.Requirements;
import androidx.media3.exoplayer.source.TrackGroupArray;
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

import id.shisen.app.R;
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
    private final CopyOnWriteArrayList<DownloadListener> listeners = new CopyOnWriteArrayList<>();
    private final Map<String, Map<String, String>> hostHeadersMap = new ConcurrentHashMap<>();

    // Antrean persisten: payload resolve per id (SharedPreferences) supaya stream dicari tepat saat
    // giliran unduh (URL tidak keburu kedaluwarsa) dan antrean bertahan walau proses app mati.
    private static final String PREFS_QUEUE = "shisen_download_queue";
    /** Slot aktif = 2 unduhan berjalan (batas Media3) + 1 yang sudah siap. */
    private static final int MAX_ACTIVE_DOWNLOADS = 3;
    private static final long RESOLVE_TIMEOUT_MS = 120_000L;
    private static final int MAX_AUTO_RETRY = 1;
    private final ExecutorService subtitleExecutor = Executors.newSingleThreadExecutor();
    private final Set<String> resolvingIds = Collections.newSetFromMap(new ConcurrentHashMap<>());
    private final Runnable pumpRunnable = this::pumpQueue;
    private final List<Integer> failedEpisodes = new ArrayList<>();
    private String lastFailureReason;
    private final Runnable failureToastRunnable = this::flushFailureToast;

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

    public interface BatchEnqueueCallback {
        void onFinished(int started, int skipped, int failed, String lastError);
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
        initLocked();
        recoverQueueOnStart();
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
        applyRequirementsLocked();
        media3DownloadManager.addListener(new DownloadManager.Listener() {
            @Override
            public void onInitialized(@NonNull DownloadManager downloadManager) {
                schedulePump();
            }

            @Override
            public void onDownloadChanged(@NonNull DownloadManager downloadManager,
                                          @NonNull Download download,
                                          Exception finalException) {
                syncDownloadToDb(download);
                handleTerminalState(download, finalException);
                notifyListeners();
                if (download.state == Download.STATE_DOWNLOADING || download.state == Download.STATE_QUEUED) {
                    ensureProgressPolling();
                }
                schedulePump();
            }

            @Override
            public void onDownloadRemoved(@NonNull DownloadManager downloadManager, @NonNull Download download) {
                MenatapDatabase.getInstance(appContext).deleteDownload(download.request.id);
                removePayload(download.request.id);
                notifyListeners();
                schedulePump();
            }

            @Override
            public void onRequirementsStateChanged(@NonNull DownloadManager downloadManager,
                                                   @NonNull Requirements requirements,
                                                   int notMetRequirements) {
                if (notMetRequirements == 0) schedulePump();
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

    /** Terapkan syarat jaringan unduhan (Wi-Fi only) ke Media3 DownloadManager. */
    public void applyDownloadRequirements() {
        synchronized (this) {
            if (!initialized || media3DownloadManager == null) return;
            applyRequirementsLocked();
        }
    }

    private void applyRequirementsLocked() {
        if (media3DownloadManager == null) return;
        int requirement = AppSettings.isWifiOnlyDownload(appContext)
                ? Requirements.NETWORK_UNMETERED
                : Requirements.NETWORK;
        media3DownloadManager.setRequirements(new Requirements(requirement));
    }

    /**
     * Cek cepat sebelum enqueue. Disamakan dengan Media3 Requirements.NETWORK_UNMETERED yang memakai
     * isActiveNetworkMetered (bukan jenis transport), supaya hotspot/Wi-Fi berkuota tidak lolos antre
     * lalu tertahan tanpa batas.
     */
    private boolean isOnUnmeteredNetwork() {
        try {
            ConnectivityManager cm = (ConnectivityManager) appContext.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return true;
            Network network = cm.getActiveNetwork();
            if (network == null) return false;
            NetworkCapabilities caps = cm.getNetworkCapabilities(network);
            if (caps == null || !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return false;
            return !cm.isActiveNetworkMetered();
        } catch (Throwable t) {
            return true;
        }
    }

    /** Pilih URL unduhan sesuai preferensi kualitas; fallback ke URL utama. */
    private String pickDownloadUrl(StreamSource source) {
        if (source == null) return null;
        String pref = AppSettings.getDownloadQuality(appContext);
        if (pref == null || pref.isEmpty()
                || AppSettings.DOWNLOAD_QUALITY_AUTO.equalsIgnoreCase(pref)
                || source.qualityUrls == null || source.qualityUrls.isEmpty()) {
            return source.url;
        }
        int target = parseHeight(pref);
        if (target <= 0) return source.url;

        String bestKey = null;
        int bestDiff = Integer.MAX_VALUE;
        for (Map.Entry<String, String> e : source.qualityUrls.entrySet()) {
            if (e.getValue() == null || e.getValue().trim().isEmpty()) continue;
            int height = parseHeight(e.getKey());
            if (height <= 0) continue;
            int diff = Math.abs(height - target);
            if (diff < bestDiff) {
                bestDiff = diff;
                bestKey = e.getKey();
            }
        }
        return bestKey != null ? source.qualityUrls.get(bestKey) : source.url;
    }

    private static int parseHeight(String value) {
        if (value == null) return -1;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d{3,4})").matcher(value);
        return m.find() ? Integer.parseInt(m.group(1)) : -1;
    }

    public void addListener(DownloadListener listener) {
        if (listener != null && !listeners.contains(listener)) {
            listeners.add(listener);
        }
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

    public void enqueueDownload(Anime anime, Episode episode, EnqueueCallback callback) {
        if (anime == null || episode == null) {
            if (callback != null) mainHandler.post(() -> callback.onResult(false, "Data episode tidak valid"));
            return;
        }
        if (AppSettings.isWifiOnlyDownload(appContext) && !isOnUnmeteredNetwork()) {
            if (callback != null) mainHandler.post(() ->
                    callback.onResult(false, appContext.getString(R.string.download_wifi_required)));
            return;
        }
        String id = MenatapDatabase.buildDownloadId(anime.slug, episode.number);
        DownloadRecord existing = MenatapDatabase.getInstance(appContext).getDownloadById(id);
        if (existing != null && existing.status == DownloadRecord.STATUS_COMPLETED) {
            if (callback != null) mainHandler.post(() -> callback.onResult(false, "Episode sudah diunduh"));
            return;
        }
        if (resolvingIds.contains(id)) {
            // Stream episode ini sedang dicari; jangan resolve ganda
            if (callback != null) mainHandler.post(() -> callback.onResult(false, null));
            return;
        }

        // Tandai antrean awal di DB agar UI langsung merespons. Payload ikut disimpan supaya
        // unduhan bisa dilanjutkan atau diulang (resolve ulang) walau proses app sempat mati.
        resolvingIds.add(id);
        try {
            queuePrefs().edit()
                    .putString(id, buildPayload(anime, episode, System.currentTimeMillis()).toString())
                    .apply();
        } catch (Throwable t) {
            Log.w(TAG, "Payload antrean gagal disimpan: " + t.getMessage());
        }
        MenatapDatabase.getInstance(appContext).upsertDownload(buildPendingRecord(id, anime, episode));
        notifyListeners();
        runResolveJob(anime, episode, id, callback);
    }

    /**
     * Masukkan beberapa episode ke antrean persisten. Stream tiap episode baru dicari saat gilirannya
     * tiba (maks. {@link #MAX_ACTIVE_DOWNLOADS} aktif), jadi URL tidak keburu kedaluwarsa dan antrean
     * tetap berlanjut walau app sempat ditutup.
     */
    public void enqueueBatch(Anime anime, List<Episode> episodes, BatchEnqueueCallback callback) {
        if (anime == null || episodes == null || episodes.isEmpty()) {
            if (callback != null) callback.onFinished(0, 0, 0, null);
            return;
        }
        MenatapDatabase db = MenatapDatabase.getInstance(appContext);
        SharedPreferences.Editor editor = queuePrefs().edit();
        long base = System.currentTimeMillis();
        int added = 0;
        int skipped = 0;
        int failed = 0;
        for (Episode ep : episodes) {
            if (ep == null) continue;
            String id = MenatapDatabase.buildDownloadId(anime.slug, ep.number);
            DownloadRecord existing = db.getDownloadById(id);
            if (resolvingIds.contains(id) || (existing != null
                    && (existing.status == DownloadRecord.STATUS_COMPLETED
                    || existing.status == DownloadRecord.STATUS_QUEUED
                    || existing.status == DownloadRecord.STATUS_DOWNLOADING
                    || existing.status == DownloadRecord.STATUS_PAUSED))) {
                skipped++;
                continue;
            }
            try {
                editor.putString(id, buildPayload(anime, ep, base + added).toString());
            } catch (Throwable t) {
                failed++;
                continue;
            }
            db.upsertDownload(buildPendingRecord(id, anime, ep));
            added++;
        }
        editor.apply();
        notifyListeners();
        schedulePump();
        if (callback != null) {
            final int a = added;
            final int s = skipped;
            final int f = failed;
            mainHandler.post(() -> callback.onFinished(a, s, f, null));
        }
    }

    /** True jika unduhan sedang tertahan syarat jaringan (mis. Wi-Fi only di jaringan berkuota). */
    public boolean isWaitingForNetwork() {
        DownloadManager dm = media3DownloadManager;
        if (initialized && dm != null) return dm.getNotMetRequirements() != 0;
        return AppSettings.isWifiOnlyDownload(appContext) && !isOnUnmeteredNetwork();
    }

    private DownloadRecord buildPendingRecord(String id, Anime anime, Episode episode) {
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
        return pending;
    }

    /** Resolve stream lalu serahkan ke Media3. Callback bisa datang dari thread mana pun. */
    private void resolveAndStart(Anime anime, Episode episode, String id, EnqueueCallback callback) {
        try {
            StreamResolver.resolve(anime, episode, new StreamResolver.Callback() {
                @Override
                public void onSuccess(StreamSource source) {
                    if (source == null || source.url == null || source.url.isEmpty()) {
                        callback.onResult(false, "Stream tidak ditemukan");
                        return;
                    }
                    ioExecutor.execute(() -> startMedia3Download(anime, episode, source, id, callback));
                }

                @Override
                public void onError(Throwable t) {
                    callback.onResult(false, (t != null && t.getMessage() != null)
                            ? t.getMessage() : "Gagal resolve stream");
                }
            });
        } catch (Throwable t) {
            callback.onResult(false, t.getMessage() != null ? t.getMessage() : "Gagal resolve stream");
        }
    }

    /**
     * Resolve + serah ke Media3 dengan watchdog: kalau resolver tidak pernah memanggil balik, item
     * dinyatakan gagal setelah {@link #RESOLVE_TIMEOUT_MS} dan antrean lanjut ke episode berikutnya.
     */
    private void runResolveJob(Anime anime, Episode episode, String id, EnqueueCallback userCallback) {
        resolvingIds.add(id);
        final AtomicBoolean done = new AtomicBoolean(false);
        final Runnable timeout = () -> {
            if (!done.compareAndSet(false, true)) return;
            finishResolveJob(id, episode.number, false,
                    appContext.getString(R.string.download_resolve_timeout), userCallback);
        };
        mainHandler.postDelayed(timeout, RESOLVE_TIMEOUT_MS);
        resolveAndStart(anime, episode, id, (started, message) -> mainHandler.post(() -> {
            if (!done.compareAndSet(false, true)) return;
            mainHandler.removeCallbacks(timeout);
            finishResolveJob(id, episode.number, started, message, userCallback);
        }));
    }

    private void finishResolveJob(String id, int epNumber, boolean started, String message,
                                  EnqueueCallback userCallback) {
        resolvingIds.remove(id);
        MenatapDatabase db = MenatapDatabase.getInstance(appContext);
        DownloadRecord rec = db.getDownloadById(id);
        if (rec == null) {
            // Dihapus user saat stream masih dicari
            removePayload(id);
        } else {
            setPayloadArmed(id, false);
            if (!started) {
                if (rec.status != DownloadRecord.STATUS_FAILED) {
                    db.updateDownloadState(id, DownloadRecord.STATUS_FAILED, 0, 0, 0);
                }
                if (userCallback == null) reportFailure(epNumber, message);
            }
        }
        notifyListeners();
        if (userCallback != null) userCallback.onResult(started, rec != null ? message : null);
        schedulePump();
    }

    private void startMedia3Download(Anime anime, Episode episode, StreamSource source,
                                     String id, EnqueueCallback callback) {
        try {
            DownloadRecord existing = MenatapDatabase.getInstance(appContext).getDownloadById(id);
            if (existing == null || existing.status == DownloadRecord.STATUS_FAILED) {
                // Dihapus user, atau sudah dinyatakan gagal (timeout) saat stream masih dicari
                if (callback != null) mainHandler.post(() -> callback.onResult(false, null));
                return;
            }
            // Dijeda user saat stream dicari: tetap didaftarkan ke Media3, tapi dalam keadaan berhenti
            boolean pausedByUser = existing.status == DownloadRecord.STATUS_PAUSED;
            int stopReason = pausedByUser ? STOP_REASON_PAUSED : Download.STOP_REASON_NONE;

            Map<String, String> headers = new HashMap<>();
            if (source.headers != null) headers.putAll(source.headers);
            String downloadUrl = pickDownloadUrl(source);
            if (downloadUrl == null || downloadUrl.isEmpty()) downloadUrl = source.url;
            Uri uri = Uri.parse(downloadUrl);
            String host = uri.getHost() != null ? uri.getHost().toLowerCase(Locale.US) : "";
            if (!headers.containsKey("Referer") || headers.get("Referer") == null || headers.get("Referer").isEmpty()) {
                headers.put("Referer", NetworkConfig.resolveAppropriateReferer(host, source.provider, downloadUrl));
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

            DownloadRecord rec = new DownloadRecord();
            rec.id = id;
            rec.slug = anime.slug;
            rec.animeTitle = anime.title;
            rec.poster = anime.poster;
            rec.epNumber = episode.number;
            rec.epTitle = episode.title != null && !episode.title.isEmpty()
                    ? episode.title : "Episode " + episode.number;
            rec.streamUrl = downloadUrl;
            rec.headersJson = headersJson.toString();
            // Mirror kualitas bisa beda tipe dari stream utama (embed HLS + mirror MP4): tentukan dari URL terpilih
            boolean usingMirror = !downloadUrl.equals(source.url);
            rec.isHls = usingMirror
                    ? downloadUrl.contains(".m3u8")
                    : (source.isHls || downloadUrl.contains(".m3u8"));
            rec.subtitlePath = existing.subtitlePath != null ? existing.subtitlePath : "";
            rec.status = pausedByUser ? DownloadRecord.STATUS_PAUSED : DownloadRecord.STATUS_QUEUED;
            rec.progress = 0;
            rec.storageType = DownloadStorageHelper.getEffectiveStorageType(appContext);
            MenatapDatabase.getInstance(appContext).upsertDownload(rec);

            // Subtitle (termasuk terjemahan GTX) diproses terpisah supaya tidak menahan antrean video
            scheduleSubtitleDownload(anime.slug, episode.number, source, headers.get("Referer"), id);

            String mimeType = rec.isHls ? MimeTypes.APPLICATION_M3U8 : MimeTypes.VIDEO_MP4;
            if (rec.isHls) {
                enqueueHlsSingleVariantDownload(id, uri, stopReason, callback);
                return;
            }
            DownloadRequest request = new DownloadRequest.Builder(id, uri)
                    .setMimeType(mimeType)
                    .build();

            DownloadService.sendAddDownload(
                    appContext,
                    EpisodeDownloadService.class,
                    request,
                    stopReason,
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

    /**
     * Memilih hanya 1 track video kualitas tertinggi dan 1 audio utama pada playlist HLS multi-varian
     * agar ukuran unduhan hemat tanpa menurunkan kualitas visual asli.
     */
    private void enqueueHlsSingleVariantDownload(String id, Uri uri, int stopReason, EnqueueCallback callback) {
        mainHandler.post(() -> {
            try {
                if (!initialized) initLocked();
                MediaItem mediaItem = new MediaItem.Builder()
                        .setUri(uri)
                        .setMimeType(MimeTypes.APPLICATION_M3U8)
                        .build();
                DefaultTrackSelector.Parameters params = new DefaultTrackSelector.Parameters.Builder(appContext)
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                        .setForceHighestSupportedBitrate(true)
                        .build();

                DownloadHelper helper = DownloadHelper.forMediaItem(
                        mediaItem,
                        params,
                        new DefaultRenderersFactory(appContext),
                        headerInjectingFactory
                );
                helper.prepare(new DownloadHelper.Callback() {
                    @Override
                    public void onPrepared(@NonNull DownloadHelper preparedHelper) {
                        if (isCanceledOrStale(id)) {
                            preparedHelper.release();
                            if (callback != null) callback.onResult(false, null);
                            return;
                        }
                        DownloadRequest request = preparedHelper.getDownloadRequest(id, null);
                        if (request.streamKeys.isEmpty()) {
                            applyExplicitSingleTrackSelection(preparedHelper, params);
                            request = preparedHelper.getDownloadRequest(id, null);
                        }
                        Log.d(TAG, "HLS DownloadRequest siap: id=" + id + " streamKeys=" + request.streamKeys.size());
                        preparedHelper.release();
                        DownloadService.sendAddDownload(
                                appContext,
                                EpisodeDownloadService.class,
                                request,
                                stopReason,
                                false
                        );
                        notifyListeners();
                        if (callback != null) callback.onResult(true, null);
                    }

                    @Override
                    public void onPrepareError(@NonNull DownloadHelper preparedHelper, @NonNull java.io.IOException e) {
                        Log.w(TAG, "DownloadHelper prepare gagal, fallback standar: " + e.getMessage());
                        preparedHelper.release();
                        if (isCanceledOrStale(id)) {
                            if (callback != null) callback.onResult(false, null);
                            return;
                        }
                        DownloadRequest fallback = new DownloadRequest.Builder(id, uri)
                                .setMimeType(MimeTypes.APPLICATION_M3U8)
                                .build();
                        DownloadService.sendAddDownload(
                                appContext,
                                EpisodeDownloadService.class,
                                fallback,
                                stopReason,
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
                        stopReason,
                        false
                );
                notifyListeners();
                if (callback != null) callback.onResult(true, null);
            }
        });
    }

    /** Fallback eksplisit memilih 1 track video tertinggi & 1 track audio jika mapper default kosong. */
    private static void applyExplicitSingleTrackSelection(
            DownloadHelper helper,
            DefaultTrackSelector.Parameters baseParams) {
        int periodCount = helper.getPeriodCount();
        for (int p = 0; p < periodCount; p++) {
            TrackGroupArray groups = helper.getTrackGroups(p);
            TrackGroup bestVideoGroup = null;
            int bestVideoIndex = -1;
            int bestScore = -1;
            TrackGroup firstAudioGroup = null;
            int firstAudioIndex = -1;

            for (int g = 0; g < groups.length; g++) {
                TrackGroup tg = groups.get(g);
                for (int t = 0; t < tg.length; t++) {
                    Format f = tg.getFormat(t);
                    if (MimeTypes.isVideo(f.sampleMimeType)) {
                        int score = (Math.max(0, f.height) * 100_000) + Math.max(0, f.bitrate / 1000);
                        if (score > bestScore) {
                            bestScore = score;
                            bestVideoGroup = tg;
                            bestVideoIndex = t;
                        }
                    } else if (firstAudioGroup == null && MimeTypes.isAudio(f.sampleMimeType)) {
                        firstAudioGroup = tg;
                        firstAudioIndex = t;
                    }
                }
            }

            if (bestVideoGroup != null) {
                DefaultTrackSelector.Parameters.Builder b = baseParams.buildUpon()
                        .clearOverrides()
                        .addOverride(new TrackSelectionOverride(bestVideoGroup, bestVideoIndex));
                if (firstAudioGroup != null) {
                    b.addOverride(new TrackSelectionOverride(firstAudioGroup, firstAudioIndex));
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
        MenatapDatabase db = MenatapDatabase.getInstance(appContext);
        DownloadRecord rec = db.getDownloadById(id);
        if (rec != null && rec.status == DownloadRecord.STATUS_FAILED) {
            // Coba lagi: resolve ulang (URL segar) bila payload ada; kalau tidak, ulangi request Media3 lama
            boolean retrying = rearmPayload(id) || restartFromMedia3Index(id);
            if (!retrying) return;
            db.updateDownloadState(id, DownloadRecord.STATUS_QUEUED, 0, 0, 0);
            notifyListeners();
            schedulePump();
            return;
        }
        DownloadService.sendSetStopReason(appContext, EpisodeDownloadService.class, id, Download.STOP_REASON_NONE, false);
        if (rec != null) {
            db.updateDownloadState(
                    id, DownloadRecord.STATUS_QUEUED, rec.progress, rec.bytesDownloaded, rec.totalBytes);
            notifyListeners();
        }
        schedulePump();
    }

    public void removeDownload(String id) {
        if (id == null) return;
        DownloadRecord rec = MenatapDatabase.getInstance(appContext).getDownloadById(id);
        if (rec != null && rec.subtitlePath != null && !rec.subtitlePath.isEmpty()) {
            File f = new File(rec.subtitlePath);
            if (f.exists()) {
                //noinspection ResultOfMethodCallIgnored
                f.delete();
            }
        }
        removePayload(id);
        DownloadService.sendRemoveDownload(appContext, EpisodeDownloadService.class, id, false);
        MenatapDatabase.getInstance(appContext).deleteDownload(id);
        notifyListeners();
        schedulePump();
    }

    // ===== Antrean persisten =====

    /**
     * Dipanggil saat app dibuka: lanjutkan antrean/unduhan tertunda (mis. app sempat ditutup paksa).
     * Pengecekan di background supaya tidak membebani startup bila antrean kosong.
     */
    public static void resumePendingWorkAsync(Context context) {
        if (instance != null || context == null) return;
        final Context app = context.getApplicationContext();
        new Thread(() -> {
            try {
                boolean pending = !app.getSharedPreferences(PREFS_QUEUE, Context.MODE_PRIVATE).getAll().isEmpty();
                if (!pending) {
                    for (DownloadRecord rec : MenatapDatabase.getInstance(app).getAllDownloads()) {
                        if (rec.status == DownloadRecord.STATUS_QUEUED
                                || rec.status == DownloadRecord.STATUS_DOWNLOADING) {
                            pending = true;
                            break;
                        }
                    }
                }
                if (pending) getInstance(app);
            } catch (Throwable t) {
                Log.w(TAG, "Gagal melanjutkan antrean unduhan: " + t.getMessage());
            }
        }, "shisen-download-resume").start();
    }

    private SharedPreferences queuePrefs() {
        return appContext.getSharedPreferences(PREFS_QUEUE, Context.MODE_PRIVATE);
    }

    /** Data minimum untuk resolve ulang episode: field ringan Anime + identitas Episode. */
    private static JSONObject buildPayload(Anime anime, Episode episode, long order) throws Exception {
        JSONObject a = anime.toJson();
        a.remove("synopsis");
        a.remove("genres");
        a.remove("banner");
        JSONObject e = new JSONObject();
        e.put("number", episode.number);
        e.put("title", episode.title != null ? episode.title : "");
        e.put("slug", episode.slug != null ? episode.slug : "");
        e.put("ep_id", episode.epId != null ? episode.epId : "");
        e.put("provider", episode.provider != null ? episode.provider : "");
        e.put("url", episode.url != null ? episode.url : "");
        JSONObject root = new JSONObject();
        root.put("anime", a);
        root.put("episode", e);
        root.put("armed", true);
        root.put("retries", 0);
        root.put("t", order);
        return root;
    }

    private JSONObject readPayload(String id) {
        String raw = id != null ? queuePrefs().getString(id, null) : null;
        if (raw == null) return null;
        try {
            return new JSONObject(raw);
        } catch (Throwable t) {
            return null;
        }
    }

    private void writePayload(String id, JSONObject payload) {
        queuePrefs().edit().putString(id, payload.toString()).apply();
    }

    private void setPayloadArmed(String id, boolean armed) {
        JSONObject p = readPayload(id);
        if (p == null) return;
        try {
            p.put("armed", armed);
        } catch (Throwable t) {
            return;
        }
        writePayload(id, p);
    }

    /** Coba lagi manual: aktifkan payload dan reset jatah retry otomatis. */
    private boolean rearmPayload(String id) {
        JSONObject p = readPayload(id);
        if (p == null) return false;
        try {
            p.put("armed", true);
            p.put("retries", 0);
        } catch (Throwable t) {
            return false;
        }
        writePayload(id, p);
        return true;
    }

    /** Retry otomatis setelah Media3 gagal (biasanya URL kedaluwarsa), maks. {@link #MAX_AUTO_RETRY} kali. */
    private boolean armForAutoRetry(String id) {
        JSONObject p = readPayload(id);
        if (p == null) return false;
        int retries = p.optInt("retries", 0);
        if (retries >= MAX_AUTO_RETRY) return false;
        try {
            p.put("armed", true);
            p.put("retries", retries + 1);
        } catch (Throwable t) {
            return false;
        }
        writePayload(id, p);
        return true;
    }

    private void removePayload(String id) {
        if (id == null) return;
        SharedPreferences prefs = queuePrefs();
        if (prefs.contains(id)) prefs.edit().remove(id).apply();
    }

    private static Anime payloadAnime(JSONObject p) {
        try {
            JSONObject a = p.optJSONObject("anime");
            Anime anime = a != null ? Anime.fromJson(a) : null;
            return anime != null && anime.slug != null && !anime.slug.isEmpty() ? anime : null;
        } catch (Throwable t) {
            return null;
        }
    }

    private static Episode payloadEpisode(JSONObject p) {
        JSONObject e = p.optJSONObject("episode");
        if (e == null) return null;
        Episode ep = new Episode(e.optInt("number", 0));
        ep.title = e.optString("title", "");
        ep.slug = e.optString("slug", "");
        ep.epId = e.optString("ep_id", "");
        ep.provider = e.optString("provider", "");
        ep.url = e.optString("url", "");
        return ep;
    }

    /** Record dihapus user atau sudah dinyatakan gagal (timeout) sebelum sempat masuk Media3. */
    private boolean isCanceledOrStale(String id) {
        DownloadRecord rec = MenatapDatabase.getInstance(appContext).getDownloadById(id);
        return rec == null || rec.status == DownloadRecord.STATUS_FAILED;
    }

    /** Ulangi request Media3 yang tersimpan (untuk unduhan lama tanpa payload). */
    private boolean restartFromMedia3Index(String id) {
        try {
            Download d = getMedia3DownloadManager().getDownloadIndex().getDownload(id);
            if (d == null) return false;
            DownloadService.sendAddDownload(appContext, EpisodeDownloadService.class, d.request, false);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private void schedulePump() {
        mainHandler.removeCallbacks(pumpRunnable);
        mainHandler.postDelayed(pumpRunnable, 300L);
    }

    /** Jalankan item antrean berikutnya bila ada slot kosong. Selalu di main thread. */
    private void pumpQueue() {
        if (!initialized) return;
        DownloadManager dm = media3DownloadManager;
        if (dm == null) return;
        if (!dm.isInitialized()) {
            // onInitialized bisa terlewat bila manager dibuat dari thread background: cek ulang sebentar lagi
            mainHandler.postDelayed(pumpRunnable, 500L);
            return;
        }
        if (dm.getNotMetRequirements() != 0) return;        // tunggu jaringan/Wi-Fi; onRequirementsStateChanged memicu ulang

        int active = resolvingIds.size();
        Set<String> inMedia3 = new HashSet<>();
        for (Download d : dm.getCurrentDownloads()) {
            inMedia3.add(d.request.id);
            if (d.state == Download.STATE_QUEUED || d.state == Download.STATE_DOWNLOADING
                    || d.state == Download.STATE_RESTARTING) {
                active++;
            }
        }
        if (active >= MAX_ACTIVE_DOWNLOADS) return;

        List<Map.Entry<String, JSONObject>> armed = new ArrayList<>();
        for (Map.Entry<String, ?> entry : queuePrefs().getAll().entrySet()) {
            if (!(entry.getValue() instanceof String)) continue;
            try {
                JSONObject p = new JSONObject((String) entry.getValue());
                if (p.optBoolean("armed", false)) {
                    armed.add(new java.util.AbstractMap.SimpleEntry<>(entry.getKey(), p));
                }
            } catch (Throwable ignored) {}
        }
        if (armed.isEmpty()) return;
        Collections.sort(armed, (x, y) -> Long.compare(x.getValue().optLong("t", 0L), y.getValue().optLong("t", 0L)));

        MenatapDatabase db = MenatapDatabase.getInstance(appContext);
        boolean changed = false;
        for (Map.Entry<String, JSONObject> entry : armed) {
            if (active >= MAX_ACTIVE_DOWNLOADS) break;
            String id = entry.getKey();
            if (resolvingIds.contains(id) || inMedia3.contains(id)) continue;
            DownloadRecord rec = db.getDownloadById(id);
            if (rec == null || rec.status == DownloadRecord.STATUS_COMPLETED) {
                removePayload(id);
                continue;
            }
            if (rec.status == DownloadRecord.STATUS_PAUSED) continue;
            Anime anime = payloadAnime(entry.getValue());
            Episode episode = payloadEpisode(entry.getValue());
            if (anime == null || episode == null) {
                removePayload(id);
                db.updateDownloadState(id, DownloadRecord.STATUS_FAILED, 0, 0, 0);
                changed = true;
                continue;
            }
            if (rec.status != DownloadRecord.STATUS_QUEUED) {
                db.updateDownloadState(id, DownloadRecord.STATUS_QUEUED, 0, 0, 0);
                changed = true;
            }
            active++;
            runResolveJob(anime, episode, id, null);
        }
        if (changed) notifyListeners();
    }

    private void handleTerminalState(Download download, Exception finalException) {
        String id = download.request.id;
        if (download.state == Download.STATE_COMPLETED) {
            removePayload(id);
        } else if (download.state == Download.STATE_FAILED) {
            if (armForAutoRetry(id)) {
                // URL stream bisa kedaluwarsa selama antre/unduh: resolve ulang sekali secara otomatis
                MenatapDatabase.getInstance(appContext).updateDownloadState(
                        id, DownloadRecord.STATUS_QUEUED, 0, 0, 0);
            } else {
                DownloadRecord rec = MenatapDatabase.getInstance(appContext).getDownloadById(id);
                if (rec != null) {
                    reportFailure(rec.epNumber, finalException != null ? finalException.getMessage() : null);
                }
            }
        }
    }

    /** Pulihkan antrean setelah proses app dimatikan: lanjutkan item tertunda, tandai yang terputus. */
    private void recoverQueueOnStart() {
        boolean media3HasWork = false;
        try {
            MenatapDatabase db = MenatapDatabase.getInstance(appContext);
            Set<String> inMedia3 = new HashSet<>();
            try (DownloadCursor cursor = media3DownloadManager.getDownloadIndex().getDownloads()) {
                while (cursor.moveToNext()) {
                    Download d = cursor.getDownload();
                    inMedia3.add(d.request.id);
                    if (d.state == Download.STATE_QUEUED || d.state == Download.STATE_DOWNLOADING
                            || d.state == Download.STATE_RESTARTING) {
                        media3HasWork = true;
                    }
                }
            }
            Set<String> orphanPayloads = new HashSet<>(queuePrefs().getAll().keySet());
            for (DownloadRecord rec : db.getAllDownloads()) {
                orphanPayloads.remove(rec.id);
                JSONObject p = readPayload(rec.id);
                if (rec.status == DownloadRecord.STATUS_COMPLETED) {
                    if (p != null) removePayload(rec.id);
                    continue;
                }
                if (p != null && p.optBoolean("armed", false)) {
                    if (rec.status == DownloadRecord.STATUS_FAILED) {
                        db.updateDownloadState(rec.id, DownloadRecord.STATUS_QUEUED, 0, 0, 0);
                    }
                    continue;
                }
                boolean pending = rec.status == DownloadRecord.STATUS_QUEUED
                        || rec.status == DownloadRecord.STATUS_DOWNLOADING;
                if (pending && !inMedia3.contains(rec.id)) {
                    // Terputus sebelum sempat masuk Media3: resolve ulang bila payload ada
                    if (p != null) {
                        setPayloadArmed(rec.id, true);
                    } else {
                        db.updateDownloadState(rec.id, DownloadRecord.STATUS_FAILED,
                                rec.progress, rec.bytesDownloaded, rec.totalBytes);
                    }
                }
            }
            for (String orphan : orphanPayloads) removePayload(orphan);
        } catch (Throwable t) {
            Log.w(TAG, "Pemulihan antrean gagal: " + t.getMessage());
        }
        if (media3HasWork) {
            // DownloadManager Media3 mulai dalam keadaan dijeda sampai DownloadService berjalan
            try {
                DownloadService.start(appContext, EpisodeDownloadService.class);
            } catch (Throwable t) {
                Log.w(TAG, "DownloadService belum bisa dimulai: " + t.getMessage());
            }
        }
        notifyListeners();
        schedulePump();
    }

    private void scheduleSubtitleDownload(String slug, int epNumber, StreamSource source,
                                          String referer, String id) {
        if (source == null || source.subtitles == null || source.subtitles.isEmpty()) return;
        subtitleExecutor.execute(() -> {
            String path = downloadBestSubtitle(slug, epNumber, source, referer);
            if (path == null) return;
            MenatapDatabase db = MenatapDatabase.getInstance(appContext);
            if (db.getDownloadById(id) == null) {
                // Unduhan dihapus saat subtitle diproses: jangan tinggalkan file yatim
                //noinspection ResultOfMethodCallIgnored
                new File(path).delete();
                return;
            }
            db.updateDownloadSubtitlePath(id, path);
            notifyListeners();
        });
    }

    /** Kumpulkan kegagalan yang berdekatan jadi satu toast supaya tidak membanjiri layar. Main thread. */
    private void reportFailure(int epNumber, String reason) {
        if (!failedEpisodes.contains(epNumber)) failedEpisodes.add(epNumber);
        if (reason != null && !reason.trim().isEmpty()) lastFailureReason = reason.trim();
        mainHandler.removeCallbacks(failureToastRunnable);
        mainHandler.postDelayed(failureToastRunnable, 2500L);
    }

    private void flushFailureToast() {
        if (failedEpisodes.isEmpty()) return;
        Collections.sort(failedEpisodes);
        StringBuilder eps = new StringBuilder("Ep ");
        for (int i = 0; i < failedEpisodes.size(); i++) {
            if (i > 0) eps.append(", ");
            eps.append(failedEpisodes.get(i));
        }
        String reason = lastFailureReason != null
                ? lastFailureReason : appContext.getString(R.string.download_status_failed);
        failedEpisodes.clear();
        lastFailureReason = null;
        try {
            Toast.makeText(appContext,
                    appContext.getString(R.string.download_failed_episodes, eps.toString(), reason),
                    Toast.LENGTH_LONG).show();
        } catch (Throwable ignored) {}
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
        MenatapDatabase.getInstance(appContext).updateDownloadState(
                d.request.id, mappedStatus, pct, bytes, total);
    }

    private void syncAllExistingFromMedia3() {
        try (DownloadCursor cursor = media3DownloadManager.getDownloadIndex().getDownloads()) {
            while (cursor.moveToNext()) {
                syncDownloadToDb(cursor.getDownload());
            }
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
        mainHandler.removeCallbacks(pumpRunnable);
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
        initLocked();
        notifyListeners();
        schedulePump();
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
