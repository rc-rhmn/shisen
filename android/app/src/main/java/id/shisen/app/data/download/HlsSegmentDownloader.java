package id.shisen.app.data.download;

import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.TrackGroup;
import androidx.media3.common.TrackSelectionOverride;
import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.DataSpec;
import androidx.media3.datasource.TransferListener;
import androidx.media3.exoplayer.DefaultRenderersFactory;
import androidx.media3.exoplayer.offline.DownloadHelper;
import androidx.media3.exoplayer.offline.DownloadRequest;
import androidx.media3.exoplayer.offline.DownloadService;
import androidx.media3.exoplayer.source.TrackGroupArray;
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector;

import org.json.JSONObject;

import java.io.IOException;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import id.shisen.app.data.model.StreamSource;
import id.shisen.app.data.service.NetworkConfig;
import id.shisen.app.data.service.StreamResolver;

/**
 * Helper unduhan HLS (`.m3u8`), seleksi 1 varian resolusi + audio Jepang,
 * injeksi header per-host untuk playlist/segmen/key, dan resolusi kualitas stream.
 */
final class HlsSegmentDownloader {

    private static final String TAG = "HlsSegmentDownloader";

    interface HeaderFallbackProvider {
        Map<String, String> getLastActiveHeaders();
    }

    private HlsSegmentDownloader() {}

    static DataSource.Factory createHeaderInjectingFactory(
            DataSource.Factory baseFactory,
            Map<String, Map<String, String>> hostHeadersMap,
            HeaderFallbackProvider fallbackProvider) {
        return () -> {
            DataSource upstream = baseFactory.createDataSource();
            return new DataSource() {
                @Override
                public void addTransferListener(@NonNull TransferListener transferListener) {
                    upstream.addTransferListener(transferListener);
                }

                @Override
                public long open(@NonNull DataSpec dataSpec) throws IOException {
                    Map<String, String> mergedHeaders = new HashMap<>(dataSpec.httpRequestHeaders);
                    String host = dataSpec.uri.getHost() != null
                            ? dataSpec.uri.getHost().toLowerCase(Locale.US) : "";
                    Map<String, String> fallback = fallbackProvider != null
                            ? fallbackProvider.getLastActiveHeaders() : null;
                    Map<String, String> saved = resolveSavedHeadersForHost(hostHeadersMap, fallback, host);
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
                public int read(@NonNull byte[] buffer, int offset, int length) throws IOException {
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
                public void close() throws IOException {
                    upstream.close();
                }
            };
        };
    }

    /**
     * Memilih hanya 1 track video sesuai target resolusi user dan 1 audio utama Jepang pada playlist HLS multi-varian.
     */
    static void enqueueHlsSingleVariantDownload(
            Context appContext,
            Handler mainHandler,
            DataSource.Factory headerInjectingFactory,
            String id,
            Uri uri,
            String targetQuality,
            Runnable onDownloadsChanged,
            EpisodeDownloadManager.EnqueueCallback callback) {
        final int targetHeight = parseResolutionHeight(targetQuality);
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
                        DownloadRequest request;
                        try {
                            applyExplicitSingleTrackSelection(preparedHelper, params, targetHeight);
                            request = preparedHelper.getDownloadRequest(id, null);
                            Log.d(TAG, "HLS DownloadRequest siap: id=" + id + " targetH=" + targetHeight
                                    + " streamKeys=" + request.streamKeys.size());
                        } finally {
                            preparedHelper.release();
                        }
                        DownloadService.sendAddDownload(
                                appContext,
                                EpisodeDownloadService.class,
                                request,
                                false
                        );
                        if (onDownloadsChanged != null) onDownloadsChanged.run();
                        if (callback != null) callback.onResult(true, null);
                    }

                    @Override
                    public void onPrepareError(@NonNull DownloadHelper preparedHelper, @NonNull IOException e) {
                        Log.w(TAG, "DownloadHelper prepare gagal, fallback standar: " + e.getMessage());
                        preparedHelper.release();
                        sendFallbackHlsDownload(appContext, id, uri, onDownloadsChanged, callback);
                    }
                });
            } catch (Throwable e) {
                Log.w(TAG, "Gagal init DownloadHelper, fallback standar: " + e.getMessage());
                sendFallbackHlsDownload(appContext, id, uri, onDownloadsChanged, callback);
            }
        });
    }

    private static void sendFallbackHlsDownload(
            Context appContext,
            String id,
            Uri uri,
            Runnable onDownloadsChanged,
            EpisodeDownloadManager.EnqueueCallback callback) {
        DownloadRequest fallback = new DownloadRequest.Builder(id, uri)
                .setMimeType(MimeTypes.APPLICATION_M3U8)
                .build();
        DownloadService.sendAddDownload(
                appContext,
                EpisodeDownloadService.class,
                fallback,
                false
        );
        if (onDownloadsChanged != null) onDownloadsChanged.run();
        if (callback != null) callback.onResult(true, null);
    }

    /** Memilih 1 track video terbaik sesuai targetHeight (atau tertinggi jika 0) & 1 track audio Jepang. */
    static void applyExplicitSingleTrackSelection(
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

    /** Ekstrak tinggi resolusi (mis. "720p" -> 720, "auto" -> 0). */
    static int parseResolutionHeight(String qualityKey) {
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
    static String pickUrlForTargetQuality(StreamSource source, String targetQuality) {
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

    static Map<String, String> buildDownloadHeaders(
            String chosenUrl, String host, String provider, Map<String, String> sourceHeaders) {
        Map<String, String> headers = new HashMap<>();
        if (sourceHeaders != null) headers.putAll(sourceHeaders);
        String safeHost = host != null ? host.toLowerCase(Locale.US) : "";
        if (!headers.containsKey("Referer") || headers.get("Referer") == null || headers.get("Referer").isEmpty()) {
            headers.put("Referer", NetworkConfig.resolveAppropriateReferer(safeHost, provider, chosenUrl));
        }
        boolean isMiruroSource = provider != null && provider.toLowerCase(Locale.US).startsWith("miruro");
        if (!isMiruroSource && (!headers.containsKey("Origin") || headers.get("Origin") == null || headers.get("Origin").isEmpty())) {
            String ref = headers.get("Referer");
            if (ref != null && !ref.isEmpty()) {
                headers.put("Origin", ref.endsWith("/") ? ref.substring(0, ref.length() - 1) : ref);
            }
        }
        return headers;
    }

    static Map<String, String> resolveSavedHeadersForHost(
            Map<String, Map<String, String>> hostMap,
            Map<String, String> fallbackHeaders,
            String host) {
        if (hostMap != null && host != null && !host.isEmpty()) {
            Map<String, String> exact = hostMap.get(host);
            if (exact != null && !exact.isEmpty()) return exact;
            String base = extractBaseDomain(host);
            if (!base.isEmpty()) {
                for (Map.Entry<String, Map<String, String>> e : hostMap.entrySet()) {
                    if (e.getKey() != null && base.equals(extractBaseDomain(e.getKey()))
                            && e.getValue() != null && !e.getValue().isEmpty()) {
                        return e.getValue();
                    }
                }
            }
        }
        return (fallbackHeaders != null && !fallbackHeaders.isEmpty()) ? fallbackHeaders : null;
    }

    private static String extractBaseDomain(String host) {
        if (host == null || host.isEmpty()) return "";
        String[] parts = host.toLowerCase(Locale.US).split("\\.");
        if (parts.length < 2) return host.toLowerCase(Locale.US);
        return parts[parts.length - 2] + "." + parts[parts.length - 1];
    }

    static Map<String, String> parseHeadersJson(String json) {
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
