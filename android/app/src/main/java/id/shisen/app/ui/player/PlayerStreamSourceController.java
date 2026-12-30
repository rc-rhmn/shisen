package id.shisen.app.ui.player;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.util.Log;
import android.view.View;
import android.widget.Toast;

import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.PlaybackParameters;
import androidx.media3.datasource.DefaultDataSource;
import androidx.media3.datasource.cache.CacheDataSource;
import androidx.media3.datasource.okhttp.OkHttpDataSource;
import androidx.media3.exoplayer.offline.Download;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import id.shisen.app.R;
import id.shisen.app.data.db.MenatapDatabase;
import id.shisen.app.data.download.EpisodeDownloadManager;
import id.shisen.app.data.model.Episode;
import id.shisen.app.data.model.StreamSource;
import id.shisen.app.data.model.SubtitleTrack;
import id.shisen.app.data.service.HttpClientProvider;
import id.shisen.app.data.service.NetworkConfig;
import id.shisen.app.data.service.StreamResolver;
import id.shisen.app.data.subtitle.AiSubtitleService;
import id.shisen.app.data.subtitle.SubtitleCue;
import id.shisen.app.data.subtitle.SubtitleParser;
import id.shisen.app.util.AppSettings;
import id.shisen.app.util.DownloadStorageHelper;
import okhttp3.OkHttpClient;

/** Mengelola resolusi stream online/offline, server switching, auto-retry failover, serta persiapan ExoPlayer MediaSource. */
class PlayerStreamSourceController {

    private static final String TAG = "PlayerStreamSource";

    private final PlayerActivity activity;
    private int streamRetryAttempts = 0;
    private int serverFailoverCount = 0;
    private int streamLoadSeq = 0;

    PlayerStreamSourceController(PlayerActivity activity) {
        this.activity = activity;
    }

    void resetRetryCounters() {
        streamRetryAttempts = 0;
        serverFailoverCount = 0;
    }

    void updatePortraitServerButton() {
        if (activity.btnPortraitServer == null) return;
        String key = activity.preferredServer != null ? activity.preferredServer : "miruro";
        String label = "miruro".equalsIgnoreCase(key) ? "Miruro"
                : ("hianimes_se".equalsIgnoreCase(key) ? "HI.SE"
                : ("hianime".equalsIgnoreCase(key) ? "HiAnime"
                : ("anichan".equalsIgnoreCase(key) ? "AniChan"
                : ("otakudesu".equalsIgnoreCase(key) ? "Otakudesu"
                : key.toUpperCase(Locale.US)))));
        activity.btnPortraitServer.setText(label);
    }

    void playEpisode(int index) {
        playEpisodeWithServer(index, activity.preferredServer, -1);
    }

    void playEpisode(int index, long explicitResumeMs) {
        playEpisodeWithServer(index, activity.preferredServer, explicitResumeMs);
    }

    void playEpisodeWithServer(int index, String server) {
        serverFailoverCount = 0;
        streamRetryAttempts = 0;
        playEpisodeWithServer(index, server, -1);
    }

    void playEpisodeWithServer(int index, String server, long explicitResumeMs) {
        playEpisodeWithServer(index, server, explicitResumeMs, true);
    }

    void playEpisodeWithServer(int index, String server, long explicitResumeMs, boolean allowOffline) {
        if (index < 0 || index >= activity.episodeList.size()) return;
        activity.currentIndex = index;
        activity.episodePanelController.updateNextPrevButtons();
        activity.preferredServer = server != null ? server : "miruro";
        updatePortraitServerButton();
        Episode ep = activity.episodeList.get(index);

        String displayTitle = activity.anime.getDisplayTitle();
        activity.tvPortraitAnimeTitle.setText(displayTitle);
        activity.tvPlayerTitle.setText(displayTitle + " · Ep " + ep.number);
        activity.tvPortraitCurrentEp.setText("Episode " + ep.number + " · Menghubungkan (" + activity.preferredServer.toUpperCase() + ")...");
        activity.episodePanelController.onEpisodePlaying(ep.number, index);

        if (activity.tvBufferingText != null) activity.tvBufferingText.setText(R.string.player_preparing_stream);
        activity.layoutController.updateBufferingLayoutPosition(activity.isControllerVisible);
        if (activity.layoutBuffering != null) activity.layoutBuffering.setVisibility(View.VISIBLE);
        if (activity.btnPortraitSub != null) {
            if (AppSettings.SUB_LANG_OFF.equalsIgnoreCase(AppSettings.getDefaultSubtitleLang(activity))) {
                activity.btnPortraitSub.setText(R.string.player_sub_off_short);
                activity.btnPortraitSub.setAlpha(0.6f);
            } else {
                activity.btnPortraitSub.setText("Sub: ...");
                activity.btnPortraitSub.setAlpha(0.85f);
            }
        }
        activity.aniSkipController.resetForNewEpisode();

        if (activity.player != null) {
            activity.player.stop();
        }

        // Reset subtitle cues & pending load callback for new episode
        activity.subtitleSyncController.clearForNewEpisode();

        final int reqSeq = ++streamLoadSeq;
        if (allowOffline && tryPlayOfflineEpisode(ep, explicitResumeMs)) {
            return;
        }
        resolveOnlineStream(ep, reqSeq, explicitResumeMs);
    }

    private boolean tryPlayOfflineEpisode(Episode ep, long explicitResumeMs) {
        if (activity.anime == null || activity.anime.slug == null || activity.anime.slug.isEmpty()) {
            return false;
        }
        EpisodeDownloadManager edm = EpisodeDownloadManager.getInstance(activity);
        Download media3Dl = edm.getCompletedMedia3Download(activity.anime.slug, ep.number);
        MenatapDatabase.DownloadRecord offlineRec =
                MenatapDatabase.getInstance(activity).getDownload(activity.anime.slug, ep.number);
        boolean hasLocalFileUrl = offlineRec != null
                && offlineRec.status == MenatapDatabase.DownloadRecord.STATUS_COMPLETED
                && isLocalMediaUri(offlineRec.streamUrl);
        if ((media3Dl != null && media3Dl.request != null && media3Dl.request.uri != null) || hasLocalFileUrl) {
            String offlineUrl = (offlineRec != null && offlineRec.streamUrl != null && !offlineRec.streamUrl.isEmpty())
                    ? offlineRec.streamUrl
                    : media3Dl.request.uri.toString();
            boolean isHlsOffline = offlineRec != null
                    ? offlineRec.isHls
                    : (media3Dl != null && MimeTypes.APPLICATION_M3U8.equals(media3Dl.request.mimeType));
            Map<String, String> offlineHeaders = offlineRec != null
                    ? EpisodeDownloadManager.parseHeadersJson(offlineRec.headersJson)
                    : null;
            StreamSource offlineSource = buildOfflineStreamSource(offlineUrl, isHlsOffline, offlineHeaders);
            activity.currentStreamSource = offlineSource;
            activity.applySavedSyncSettingsForSource(offlineSource);
            activity.tvPortraitCurrentEp.setText("Episode " + ep.number + " · Offline");
            activity.tvSubStatus.setText("Offline Cache");
            startExoPlayback(offlineSource, ep, explicitResumeMs, media3Dl);
            loadLocalOfflineSubtitleForEpisode(
                    activity.anime.slug,
                    ep.number,
                    offlineRec != null ? offlineRec.subtitlePath : null);
            return true;
        }
        if (offlineRec != null && offlineRec.status == MenatapDatabase.DownloadRecord.STATUS_COMPLETED
                && !isNetworkConnected()) {
            if (activity.layoutBuffering != null) activity.layoutBuffering.setVisibility(View.GONE);
            String offlineErr = activity.getString(R.string.player_toast_offline_failed, "Cache offline tidak ditemukan");
            if (PlayerKeys.isTv()) {
                activity.dialogsHelper.showTvStreamErrorDialog(offlineErr);
            } else {
                Toast.makeText(activity, offlineErr, Toast.LENGTH_LONG).show();
            }
            return true;
        }
        return false;
    }

    private void resolveOnlineStream(Episode ep, int reqSeq, long explicitResumeMs) {
        StreamResolver.resolveWithServer(activity.anime, ep, activity.preferredServer, new StreamResolver.Callback() {
            @Override
            public void onSuccess(StreamSource source) {
                activity.runOnUiThread(() -> {
                    if (reqSeq != streamLoadSeq || activity.isFinishing() || activity.isDestroyed()) return;
                    activity.currentStreamSource = source;
                    activity.applySavedSyncSettingsForSource(source);
                    String audioLabel = "dub".equalsIgnoreCase(source.audioType)
                            ? " [ENG DUB]"
                            : ("raw".equalsIgnoreCase(source.audioType) ? " [JP RAW]" : "");
                    activity.tvPortraitCurrentEp.setText("Episode " + ep.number + " · " + source.server + audioLabel);
                    activity.tvSubStatus.setText("Server: " + source.server + audioLabel + (source.subtitles.isEmpty() ? " (Hardsub/Ext)" : " (Multi-Sub)"));

                    // Sinkronkan daftar episode lokal dari PlaybackDataHolder jika sudah diperkaya
                    if (PlaybackDataHolder.hasData()) {
                        List<Episode> enriched = PlaybackDataHolder.getEpisodes();
                        if (enriched != null && enriched.size() == activity.episodeList.size()) {
                            activity.episodeList.clear();
                            activity.episodeList.addAll(enriched);
                            activity.episodePanelController.onEpisodesEnriched(ep.number);
                        }
                    }
                    updatePortraitServerButton();

                    startExoPlayback(source, ep, explicitResumeMs);

                    // Beri prioritas throughput 400ms pertama untuk ExoPlayer mengunduh manifest & chunk video awal
                    // sebelum SubtitleManager memulai pencarian/translasi fansub di background
                    activity.subtitleSyncController.scheduleDelayedSubtitleLoad(
                            () -> loadDefaultSubtitle(source.subtitles, activity.getSafeAnimeTitle(), ep.number),
                            400);
                });
            }

            @Override
            public void onError(Throwable t) {
                activity.runOnUiThread(() -> {
                    if (reqSeq != streamLoadSeq || activity.isFinishing() || activity.isDestroyed()) return;
                    if (activity.layoutBuffering != null) activity.layoutBuffering.setVisibility(View.GONE);
                    String raw = t.getMessage() != null ? t.getMessage() : "";
                    String errMsg = raw.contains("CLEARTEXT")
                            ? "Sumber ini hanya HTTP tanpa enkripsi — diblokir oleh kebijakan keamanan."
                            : "Gagal memuat stream:\n" + raw;
                    if (PlayerKeys.isTv()) {
                        activity.dialogsHelper.showTvStreamErrorDialog(errMsg);
                    } else {
                        Toast.makeText(activity, errMsg, Toast.LENGTH_LONG).show();
                    }
                });
            }
        });
    }

    void handlePlaybackError(PlaybackException error) {
        if (activity.layoutBuffering != null) activity.layoutBuffering.setVisibility(View.GONE);
        Throwable cause = error.getCause();
        String msg = cause != null ? cause.getMessage() : error.getMessage();

        if (activity.currentStreamSource != null && "Offline".equals(activity.currentStreamSource.provider)) {
            streamRetryAttempts = 0;
            String offlineErr = activity.getString(R.string.player_toast_offline_failed, msg != null ? msg : "Unknown");
            if (PlayerKeys.isTv()) {
                activity.dialogsHelper.showTvStreamErrorDialog(offlineErr);
            } else {
                Toast.makeText(activity, offlineErr, Toast.LENGTH_LONG).show();
            }
            return;
        }

        boolean isBadHttpStatus = error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS;
        boolean isConnectionOrSslError = error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED
                || error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT
                || isBadHttpStatus
                || (msg != null && (
                msg.contains("Connection reset")
                        || msg.contains("Failed to connect to")
                        || msg.contains("SSLHandshakeException")
                        || msg.contains("SSL handshake aborted")
                        || msg.contains("I/O error during system call")
                        || msg.contains("Socket is closed")
                        || msg.contains("Socket closed")
                        || msg.contains("Software caused connection abort")
                        || msg.contains("Broken pipe")
        ));

        if (activity.player != null && !activity.isFinishing() && isConnectionOrSslError && streamRetryAttempts < 3) {
            streamRetryAttempts++;
            long currentPos = activity.player.getCurrentPosition();

            // Failover otomatis antar tier provider jika stream saat ini terblokir/gagal (HTTP 403 langsung failover)
            if ((isBadHttpStatus || streamRetryAttempts >= 2) && serverFailoverCount < 3
                    && activity.currentIndex >= 0 && activity.currentIndex < activity.episodeList.size()) {
                serverFailoverCount++;
                streamRetryAttempts = 0;
                String fallbackServer = "anichan";
                if (activity.preferredServer == null || "miruro".equalsIgnoreCase(activity.preferredServer)
                        || "auto".equalsIgnoreCase(activity.preferredServer)) {
                    fallbackServer = "hianime";
                } else if ("anichan".equalsIgnoreCase(activity.preferredServer)) {
                    fallbackServer = "otakudesu";
                } else if ("otakudesu".equalsIgnoreCase(activity.preferredServer)) {
                    fallbackServer = "hianimes_se";
                }
                Toast.makeText(activity, "Koneksi terganggu, beralih ke server alternatif...", Toast.LENGTH_SHORT).show();
                playEpisodeWithServer(activity.currentIndex, fallbackServer, currentPos > 0 ? currentPos : -1, false);
                return;
            }

            activity.player.prepare();
            if (currentPos > 0) {
                activity.player.seekTo(currentPos);
            }
            activity.player.play();
            return;
        }

        // Fallback otomatis ke resolusi lebih rendah jika hardware decoder TV / perangkat gagal memutar 1080p
        boolean isCodecOrRendererError = error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED
                || error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED
                || (msg != null && (msg.contains("Decoder") || msg.contains("MediaCodec") || msg.contains("renderer")));
        if (activity.player != null && !activity.isFinishing() && isCodecOrRendererError && streamRetryAttempts < 2) {
            streamRetryAttempts++;
            activity.engineController.applyHlsTrackSelection("720p");
            activity.player.prepare();
            activity.player.play();
            Toast.makeText(activity, "Menyesuaikan video ke 720p untuk kompatibilitas perangkat...", Toast.LENGTH_SHORT).show();
            return;
        }
        streamRetryAttempts = 0;
        String finalMsg = activity.getString(R.string.player_toast_stream_failed, msg);
        if (PlayerKeys.isTv()) {
            activity.dialogsHelper.showTvStreamErrorDialog(finalMsg);
        } else {
            Toast.makeText(activity, finalMsg, Toast.LENGTH_LONG).show();
        }
    }

    boolean isCurrentAnimeMovie() {
        return activity.anime != null && "MOVIE".equalsIgnoreCase(activity.anime.format);
    }

    boolean isCurrentRawProvider() {
        return activity.currentStreamSource != null && ("archive".equalsIgnoreCase(activity.currentStreamSource.provider)
                || "raw".equalsIgnoreCase(activity.currentStreamSource.audioType));
    }

    boolean isTokuplaySource(StreamSource source) {
        return (source != null && "tokuplay".equalsIgnoreCase(source.provider))
                || (activity.anime != null && activity.anime.slug != null && activity.anime.slug.startsWith("tokuplay:"));
    }

    /** Mengembalikan file subtitle lokal {aiFile, idFile, enFile} untuk episode offline. */
    File[] resolveOfflineSubtitleFiles(String slug, int epNumber, String dbSubtitlePath) {
        File aiFile = null;
        File idFile = null;
        File enFile = null;

        if (dbSubtitlePath != null && !dbSubtitlePath.isEmpty()) {
            File f = new File(dbSubtitlePath);
            if (f.isFile()) {
                String n = f.getName().toLowerCase(Locale.US);
                if (n.endsWith(".ai.vtt")) aiFile = f;
                else if (n.endsWith(".en.vtt")) enFile = f;
                else idFile = f;
            }
        }
        if (slug != null && !slug.isEmpty()) {
            String dlId = MenatapDatabase.buildDownloadId(slug, epNumber);
            File fAi = DownloadStorageHelper.getSubtitleFile(activity, dlId, ".ai.vtt");
            File fId = DownloadStorageHelper.getSubtitleFile(activity, dlId, ".vtt");
            File fEn = DownloadStorageHelper.getSubtitleFile(activity, dlId, ".en.vtt");
            if (aiFile == null && fAi.isFile()) aiFile = fAi;
            if (idFile == null && fId.isFile()) idFile = fId;
            if (enFile == null && fEn.isFile()) enFile = fEn;
        }
        return new File[]{aiFile, idFile, enFile};
    }

    private void loadLocalOfflineSubtitleForEpisode(String slug, int epNumber, String dbSubtitlePath) {
        if (activity.subtitleManager == null) return;
        String defaultLang = AppSettings.getDefaultSubtitleLang(activity);
        if (AppSettings.SUB_LANG_OFF.equalsIgnoreCase(defaultLang)) {
            activity.subtitleManager.setSubEnabled(false);
            if (activity.btnPortraitSub != null) {
                activity.btnPortraitSub.setText(R.string.player_sub_off_short);
                activity.btnPortraitSub.setAlpha(0.6f);
            }
            if (activity.tvSubStatus != null) {
                activity.tvSubStatus.setText(R.string.player_sub_off);
            }
            return;
        }

        File[] files = resolveOfflineSubtitleFiles(slug, epNumber, dbSubtitlePath);
        File aiFile = files[0];
        File idFile = files[1];
        File enFile = files[2];

        File chosenFile = null;
        String label = "Bahasa Indonesia [Offline]";
        String lang = "id";
        String engine = "custom";

        if (AppSettings.SUB_LANG_EN.equalsIgnoreCase(defaultLang)) {
            if (enFile != null) {
                chosenFile = enFile;
                label = "English (Original · Offline)";
                lang = "en";
                engine = "raw";
            } else if (idFile != null) {
                chosenFile = idFile;
            } else if (aiFile != null) {
                chosenFile = aiFile;
                label = "Bahasa Indonesia [AI Offline]";
                engine = "ai";
            }
        } else {
            String aiKey = AiSubtitleService.getKey(activity);
            boolean hasAiKey = aiKey != null && !aiKey.trim().isEmpty();
            if (hasAiKey && aiFile != null) {
                chosenFile = aiFile;
                label = "Bahasa Indonesia [AI Offline]";
                engine = "ai";
            } else if (idFile != null) {
                chosenFile = idFile;
            } else if (aiFile != null) {
                chosenFile = aiFile;
                label = "Bahasa Indonesia [AI Offline]";
                engine = "ai";
            } else if (enFile != null) {
                chosenFile = enFile;
                label = "English (Original · Offline)";
                lang = "en";
                engine = "raw";
            }
        }

        if (chosenFile != null) {
            loadLocalSubtitleFile(chosenFile, label, lang, engine);
        }
    }

    void loadLocalSubtitleFile(File f, String label, String lang, String engine) {
        if (f == null || !f.isFile() || activity.subtitleManager == null) return;
        activity.subtitleManager.setSubEnabled(true);
        activity.subtitleManager.setMode(lang, engine);
        new Thread(() -> {
            try {
                byte[] bytes = Files.readAllBytes(f.toPath());
                String raw = new String(bytes, StandardCharsets.UTF_8);
                List<SubtitleCue> cues = SubtitleParser.parse(raw);
                if (!cues.isEmpty()) {
                    activity.runOnUiThread(() -> {
                        if (activity.isActivityRunning && activity.subtitleManager != null) {
                            activity.subtitleManager.setCustomCues(cues, label, lang, engine);
                        }
                    });
                }
            } catch (Throwable e) {
                Log.w(TAG, "Gagal memuat subtitle tambahan", e);
            }
        }).start();
    }

    private void loadDefaultSubtitle(List<SubtitleTrack> subtitles, String title, int episodeNumber) {
        if (!activity.isActivityRunning || activity.subtitleManager == null) return;
        // Tokuplay sudah Sub Indo hardsub; bypass SmartSub paksa dan hanya muat softsub jika tersedia
        if (isTokuplaySource(activity.currentStreamSource)) {
            if (subtitles != null && !subtitles.isEmpty()) {
                SubtitleTrack chosen = subtitles.get(0);
                for (SubtitleTrack st : subtitles) {
                    if (st != null && st.lang != null && ("id".equalsIgnoreCase(st.lang)
                            || st.lang.toLowerCase(Locale.US).contains("indo"))) {
                        chosen = st;
                        break;
                    }
                }
                activity.subtitleManager.setSubEnabled(true);
                activity.subtitleManager.setMode(chosen.lang != null ? chosen.lang : "id", "raw");
                activity.subtitleManager.loadRawTrack(chosen.url, chosen.label, chosen.lang, chosen.referer);
                return;
            }
            activity.subtitleManager.setSubEnabled(false);
            if (activity.btnPortraitSub != null) {
                activity.btnPortraitSub.setText(R.string.player_sub_off_short);
                activity.btnPortraitSub.setAlpha(0.6f);
            }
            if (activity.tvSubStatus != null) {
                activity.tvSubStatus.setText(R.string.player_sub_hardsub_id);
            }
            activity.enforceExoSubButtonReady();
            return;
        }
        boolean isMovie = isCurrentAnimeMovie();
        boolean isRaw = isCurrentRawProvider();
        activity.subtitleManager.setMovieContext(isMovie);
        activity.subtitleManager.setRawFallbackContext(isRaw);
        String defaultLang = AppSettings.getDefaultSubtitleLang(activity);
        if (AppSettings.SUB_LANG_OFF.equalsIgnoreCase(defaultLang)) {
            activity.subtitleManager.setSubEnabled(false);
            if (activity.btnPortraitSub != null) {
                activity.btnPortraitSub.setText(R.string.player_sub_off_short);
                activity.btnPortraitSub.setAlpha(0.6f);
            }
            if (activity.tvSubStatus != null) {
                activity.tvSubStatus.setText(R.string.player_sub_off);
            }
            activity.enforceExoSubButtonReady();
            return;
        }

        activity.subtitleManager.setSubEnabled(true);
        if (AppSettings.SUB_LANG_EN.equals(defaultLang)) {
            SubtitleTrack enTrack = subtitles != null ? SubtitleTrack.findEnglishTrack(subtitles) : null;
            if (enTrack != null && SubtitleTrack.isAnyEnglish(enTrack)) {
                activity.subtitleManager.setMode("en", "raw");
                activity.subtitleManager.loadRawTrack(enTrack.url, "English (Original)", "en", enTrack.referer);
                return;
            }
            if (isMovie || isRaw) {
                activity.subtitleManager.loadEnglishOnlineFallback(title, episodeNumber);
                return;
            }
        }

        activity.subtitleManager.setMode("id", "smart_merge");
        activity.subtitleManager.loadFromTracks(subtitles, title, episodeNumber, false);
    }

    static boolean isLocalMediaUri(String url) {
        if (url == null) return false;
        String lower = url.trim().toLowerCase(Locale.US);
        return lower.startsWith("file://") || lower.startsWith("content://");
    }

    static StreamSource buildOfflineStreamSource(String offlineUrl, boolean isHlsOffline, Map<String, String> headers) {
        StreamSource offlineSource = new StreamSource(offlineUrl, "Offline", "Offline", isHlsOffline);
        offlineSource.provider = "Offline";
        if (headers != null && !headers.isEmpty()) {
            offlineSource.headers = headers;
        }
        // Pertahankan provider="Offline" agar seluruh jalur pemutaran offline tetap aktif;
        // tandai audioType="raw" untuk archive.org agar fallback subtitle raw tetap dikenali.
        if (offlineUrl != null && offlineUrl.contains("archive.org")) {
            offlineSource.audioType = "raw";
        }
        return offlineSource;
    }

    private boolean isNetworkConnected() {
        try {
            ConnectivityManager cm =
                    (ConnectivityManager) activity.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return true;
            Network active = cm.getActiveNetwork();
            if (active == null) return false;
            NetworkCapabilities caps = cm.getNetworkCapabilities(active);
            return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
        } catch (Throwable e) {
            Log.d(TAG, "Gagal memeriksa status jaringan", e);
            return true;
        }
    }

    void startExoPlayback(StreamSource source, Episode ep) {
        startExoPlayback(source, ep, -1, null);
    }

    void startExoPlayback(StreamSource source, Episode ep, long explicitResumeMs) {
        startExoPlayback(source, ep, explicitResumeMs, null);
    }

    private void startExoPlayback(StreamSource source, Episode ep, long explicitResumeMs,
                                  Download preloadedDownload) {
        if (activity.player == null) return;

        boolean isLocalUri = isLocalMediaUri(source != null ? source.url : null);
        boolean isOfflinePlayback = isLocalUri || (source != null && "Offline".equals(source.provider));
        Download completedDl = preloadedDownload;
        if (completedDl == null && isOfflinePlayback && !isLocalUri && activity.anime != null && ep != null) {
            completedDl = EpisodeDownloadManager.getInstance(activity)
                    .getCompletedMedia3Download(activity.anime.slug, ep.number);
        }

        DefaultMediaSourceFactory msFactory;
        if (isLocalUri) {
            msFactory = new DefaultMediaSourceFactory(new DefaultDataSource.Factory(activity));
        } else if (completedDl != null) {
            CacheDataSource.Factory cacheDataSourceFactory =
                    new CacheDataSource.Factory()
                            .setCache(EpisodeDownloadManager.getInstance(activity).getCache())
                            .setCacheWriteDataSinkFactory(null)
                            .setFlags(CacheDataSource.FLAG_BLOCK_ON_CACHE);
            msFactory = new DefaultMediaSourceFactory(cacheDataSourceFactory);
        } else {
            Map<String, String> headers = new HashMap<>();
            headers.put("User-Agent", HttpClientProvider.USER_AGENT);
            if (source != null && source.headers != null) {
                for (Map.Entry<String, String> entry : source.headers.entrySet()) {
                    String k = entry.getKey();
                    String v = entry.getValue();
                    if (k == null || v == null || v.isEmpty()) continue;
                    if ("user-agent".equalsIgnoreCase(k)) {
                        headers.put("User-Agent", v);
                    } else if ("referer".equalsIgnoreCase(k)) {
                        headers.put("Referer", v);
                    } else if ("origin".equalsIgnoreCase(k)) {
                        headers.put("Origin", v);
                    } else {
                        headers.put(k, v);
                    }
                }
            }

            String host = "";
            try {
                if (source != null && source.url != null) {
                    Uri u = Uri.parse(source.url);
                    host = u.getHost() != null ? u.getHost().toLowerCase(Locale.US) : "";
                }
            } catch (Exception e) {
                Log.d(TAG, "Gagal mem-parsing host stream", e);
            }

            boolean isTokuplay = isTokuplaySource(source);
            String referer = headers.get("Referer");
            if ((referer == null || referer.isEmpty()) && source != null && source.url != null) {
                referer = isTokuplay
                        ? "https://tokuplay.xyz/"
                        : NetworkConfig.resolveAppropriateReferer(host, source.provider, source.url);
                headers.put("Referer", referer);
            }
            boolean isMiruroSource = source != null && source.provider != null
                    && source.provider.toLowerCase(Locale.US).startsWith("miruro");
            if (!isMiruroSource && referer != null && (!headers.containsKey("Origin") || headers.get("Origin") == null || headers.get("Origin").isEmpty())) {
                String origin = referer.endsWith("/") ? referer.substring(0, referer.length() - 1) : referer;
                headers.put("Origin", origin);
            }

            DefaultBandwidthMeter bandwidthMeter = DefaultBandwidthMeter.getSingletonInstance(activity);
            OkHttpClient okClient = HttpClientProvider.getClient();
            OkHttpDataSource.Factory okHttpFactory = new OkHttpDataSource.Factory(okClient)
                    .setUserAgent(headers.get("User-Agent"))
                    .setDefaultRequestProperties(headers)
                    .setTransferListener(bandwidthMeter);

            CacheDataSource.Factory cacheDataSourceFactory =
                    new CacheDataSource.Factory()
                            .setCache(EpisodeDownloadManager.getInstance(activity).getCache())
                            .setCacheWriteDataSinkFactory(null)
                            .setUpstreamDataSourceFactory(okHttpFactory);
            msFactory = new DefaultMediaSourceFactory(cacheDataSourceFactory);
        }

        MediaItem.Builder mediaItemBuilder;
        if (completedDl != null) {
            mediaItemBuilder = completedDl.request.toMediaItem().buildUpon();
            if ((completedDl.request.mimeType == null || completedDl.request.mimeType.isEmpty())
                    && source != null && source.isHls) {
                mediaItemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8);
            }
        } else {
            if (source == null || source.url == null) {
                Toast.makeText(activity, "Sumber stream tidak tersedia", Toast.LENGTH_LONG).show();
                return;
            }
            mediaItemBuilder = new MediaItem.Builder().setUri(Uri.parse(source.url));
            if (source.isHls) {
                mediaItemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8);
            }
        }

        MediaMetadata.Builder metaBuilder = new MediaMetadata.Builder();
        if (ep != null) {
            metaBuilder.setTitle(ep.title != null && !ep.title.isEmpty() ? ep.title : "Episode " + ep.number);
        }
        if (activity.anime != null) {
            metaBuilder.setArtist(activity.anime.getDisplayTitle());
            if (!isOfflinePlayback && activity.anime.poster != null && !activity.anime.poster.isEmpty()) {
                metaBuilder.setArtworkUri(Uri.parse(activity.anime.poster));
            }
        }
        mediaItemBuilder.setMediaMetadata(metaBuilder.build());

        long seekTargetMs = 0;
        boolean shouldPromptResume = false;
        MenatapDatabase.PlaybackProgress resumeProg = null;

        if (explicitResumeMs >= 0) {
            seekTargetMs = explicitResumeMs;
        } else if (activity.anime != null && ep != null) {
            MenatapDatabase.PlaybackProgress prog = activity.historySyncHelper.getResumeProgress(activity.anime.slug, ep.number);
            if (prog != null && prog.shouldResume()) {
                shouldPromptResume = true;
                resumeProg = prog;
            }
        }

        MediaItem mediaItem = mediaItemBuilder.build();
        activity.engineController.lastAppliedQualityKey = "";
        activity.player.setTrackSelectionParameters(
                activity.player.getTrackSelectionParameters().buildUpon()
                        .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
                        .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
                        .clearVideoSizeConstraints()
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, isOfflinePlayback)
                        .setPreferredAudioLanguages("ja", "jpn", "jp")
                        .build()
        );
        activity.player.setMediaSource(msFactory.createMediaSource(mediaItem));
        activity.player.setPlaybackParameters(new PlaybackParameters(activity.currentSpeed));
        activity.player.prepare();

        String savedQuality = activity.getSharedPreferences("menatap_player_prefs", Context.MODE_PRIVATE)
                .getString("pref_quality", "auto");
        if (isOfflinePlayback) {
            activity.engineController.setQualityButtonsText("Offline");
        } else if (!PlayerKeys.isTv() && source != null && source.qualityUrls != null && source.qualityUrls.size() >= 2
                && source.quality != null && !source.quality.isEmpty()) {
            activity.engineController.setQualityButtonsText(source.quality);
        } else if (savedQuality != null && !"auto".equalsIgnoreCase(savedQuality)) {
            String qUpper = savedQuality.toUpperCase(Locale.US);
            activity.engineController.setQualityButtonsText(qUpper.contains("P") ? qUpper : qUpper + "p");
        } else {
            activity.engineController.setQualityButtonsText("Auto");
        }
        if (!isOfflinePlayback) {
            activity.engineController.applyHlsTrackSelection(savedQuality);
        }

        if (shouldPromptResume && resumeProg != null) {
            activity.dialogsHelper.showResumeConfirmationDialog(resumeProg.progressMs, resumeProg.getFormattedTime(), ep.number);
        } else {
            if (seekTargetMs > 0) {
                activity.player.seekTo(seekTargetMs);
            }
            activity.player.play();
        }

        // Init Skip Times from StreamSource (Intro/Outro tagging)
        activity.aniSkipController.loadSkipTimes(source, ep, isOfflinePlayback, isTokuplaySource(source));
    }
}
