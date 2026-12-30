package id.shisen.app.data.subtitle;

import android.util.Log;

import id.shisen.app.data.service.HttpClientProvider;
import id.shisen.app.util.TitleMatcher;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import org.json.JSONArray;
import org.json.JSONObject;

import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

public class OpenSubtitlesClient {

    private static final String TAG = "OpenSubtitlesClient";

    public static class SubtitleSearchResult {
        public String fileId;
        public String filename;
        public String downloadUrl;
        public int downloads;

        public SubtitleSearchResult(String fileId, String filename, String downloadUrl, int downloads) {
            this.fileId = fileId;
            this.filename = filename;
            this.downloadUrl = downloadUrl;
            this.downloads = downloads;
        }
    }

    public interface SearchCallback {
        void onSuccess(List<SubtitleSearchResult> results);
        void onError(String error);
    }

    public interface DownloadCallback {
        void onSuccess(List<SubtitleCue> cues);
        void onError(String error);
    }

    public static void searchIndonesianAsync(String title, int episode, SearchCallback callback) {
        searchAsync(title, episode, false, "id", callback);
    }

    public static void searchAsync(String title, int episode, boolean isMovie, String langMode, SearchCallback callback) {
        HttpClientProvider.execute(() -> {
            try {
                int season = TitleMatcher.extractSeasonNumber(title);
                OkHttpClient client = HttpClientProvider.getClient().newBuilder()
                        .connectTimeout(3, TimeUnit.SECONDS)
                        .readTimeout(3, TimeUnit.SECONDS)
                        .build();
                String cleanTitle = cleanAnimeTitle(title);
                String[] imdbMatch = resolveImdbMatch(client, cleanTitle, isMovie);

                List<SubtitleSearchResult> results = new ArrayList<>();
                if (imdbMatch != null && !imdbMatch[0].isEmpty()) {
                    String imdbId = imdbMatch[0];
                    String matchedName = imdbMatch[1];
                    boolean fellBackToBase = "1".equals(imdbMatch[2]);
                    if (!isMovie && season == 1 && (fellBackToBase || cleanTitle.contains(":") || cleanTitle.contains(" - ")
                            || (!matchedName.isEmpty() && TitleMatcher.normalize(matchedName).length() < TitleMatcher.normalize(cleanTitle).length()))) {
                        int resolvedSeason = resolveAniListSeason(client, cleanTitle);
                        if (resolvedSeason > 1) {
                            season = resolvedSeason;
                        } else if (fellBackToBase || resolvedSeason < 1) {
                            // Jangan query :1:episode.json untuk sequel/arc yang season aslinya tidak terkonfirmasi
                            if (callback != null) callback.onSuccess(results);
                            return;
                        }
                    }
                    // Movie memakai /subtitles/movie/{imdbId}.json; series memakai /subtitles/series/{imdbId}:S:E.json
                    String stremioUrl = isMovie
                            ? "https://opensubtitles-v3.strem.io/subtitles/movie/" + imdbId + ".json"
                            : "https://opensubtitles-v3.strem.io/subtitles/series/" + imdbId + ":" + season + ":" + episode + ".json";
                    Request req = new Request.Builder()
                            .url(stremioUrl)
                            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/124.0.0.0")
                            .build();

                    try (Response resp = client.newCall(req).execute()) {
                        if (resp.isSuccessful() && resp.body() != null) {
                            results.addAll(parseStremioSubtitles(resp.body().string(), langMode));
                        }
                    } catch (Exception e) {
                        Log.w(TAG, "Gagal mengambil subtitle OpenSubtitles Stremio", e);
                    }
                }

                if (callback != null) {
                    callback.onSuccess(results);
                }
            } catch (Exception e) {
                if (callback != null) callback.onError("Gagal mencari OpenSubtitles: " + e.getMessage());
            }
        });
    }

    public static List<SubtitleSearchResult> parseStremioSubtitles(String jsonStr, String langMode) {
        List<SubtitleSearchResult> idList = new ArrayList<>();
        List<SubtitleSearchResult> enList = new ArrayList<>();
        if (jsonStr == null || jsonStr.isEmpty()) return idList;
        try {
            JSONObject json = new JSONObject(jsonStr);
            JSONArray subs = json.optJSONArray("subtitles");
            if (subs == null) return idList;
            boolean wantId = "id".equalsIgnoreCase(langMode) || "both".equalsIgnoreCase(langMode);
            boolean wantEn = "en".equalsIgnoreCase(langMode) || "eng".equalsIgnoreCase(langMode) || "both".equalsIgnoreCase(langMode);
            for (int i = 0; i < subs.length(); i++) {
                JSONObject sub = subs.optJSONObject(i);
                if (sub == null) continue;
                String lang = sub.optString("lang", "").toLowerCase(Locale.US);
                String fileId = sub.optString("id", String.valueOf(i));
                String dlUrl = sub.optString("url", "");
                if (dlUrl.isEmpty()) continue;

                boolean isId = "id".equals(lang) || "ind".equals(lang) || "indonesian".equals(lang);
                boolean isEn = "en".equals(lang) || "eng".equals(lang) || "english".equals(lang);
                if (wantId && isId) {
                    idList.add(new SubtitleSearchResult(fileId, "[ID] OpenSubtitles #" + fileId, dlUrl, 100));
                } else if (wantEn && isEn) {
                    enList.add(new SubtitleSearchResult(fileId, "[EN] OpenSubtitles #" + fileId, dlUrl, 90));
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "Gagal mengurai JSON OpenSubtitles", e);
        }
        idList.addAll(enList);
        return idList;
    }

    public static void downloadAndParseAsync(String downloadUrl, DownloadCallback callback) {
        HttpClientProvider.execute(() -> {
            try {
                OkHttpClient client = HttpClientProvider.getClient();
                Request req = new Request.Builder()
                        .url(downloadUrl)
                        .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/124.0.0.0")
                        .header("Referer", "https://opensubtitles.org/")
                        .build();

                try (Response resp = client.newCall(req).execute()) {
                    if (!resp.isSuccessful() || resp.body() == null) {
                        if (callback != null) callback.onError("Gagal mengunduh subtitle OpenSubtitles: HTTP " + resp.code());
                        return;
                    }

                    String rawContent = resp.body().string();
                    List<SubtitleCue> cues = SubtitleParser.parse(rawContent);
                    if (cues.isEmpty()) {
                        if (callback != null) callback.onError("Subtitle OpenSubtitles kosong");
                        return;
                    }

                    // Hapus watermark/iklan dan terapkan leksikon universal
                    List<SubtitleCue> cleanCues = SmartLexicon.sanitizeAdsAndWatermarks(cues);
                    for (SubtitleCue c : cleanCues) {
                        c.text = SmartLexicon.applyUniversalLexicon(c.text);
                    }

                    if (callback != null) callback.onSuccess(cleanCues);
                }
            } catch (Exception e) {
                if (callback != null) callback.onError("Error mengunduh OpenSubtitles: " + e.getMessage());
            }
        });
    }

    private static String[] resolveImdbMatch(OkHttpClient client, String cleanTitle, boolean isMovie) {
        String[] direct = queryCinemetaImdbMatch(client, cleanTitle, isMovie);
        if (direct != null) return direct;
        // Fallback base title sebelum ':' atau ' - ' untuk arc sequel (mis. "Tokyo Revengers: Tenjiku-hen")
        int sep = cleanTitle.indexOf(':');
        if (sep < 0) sep = cleanTitle.indexOf(" - ");
        if (sep > 2) {
            String baseTitle = cleanTitle.substring(0, sep).trim();
            if (!baseTitle.isEmpty()) {
                String[] base = queryCinemetaImdbMatch(client, baseTitle, isMovie);
                if (base != null) {
                    return new String[]{base[0], base[1], "1"};
                }
            }
        }
        return null;
    }

    private static String[] queryCinemetaImdbMatch(OkHttpClient client, String queryTitle, boolean isMovie) {
        String catalogType = isMovie ? "movie" : "series";
        try {
            String cinemetaUrl = "https://v3-cinemeta.strem.io/catalog/" + catalogType + "/top/search=" + URLEncoder.encode(queryTitle, "UTF-8") + ".json";
            Request req = new Request.Builder().url(cinemetaUrl).build();
            try (Response resp = client.newCall(req).execute()) {
                if (resp.isSuccessful() && resp.body() != null) {
                    JSONObject json = new JSONObject(resp.body().string());
                    JSONArray metas = json.optJSONArray("metas");
                    if (metas != null && metas.length() > 0) {
                        for (int i = 0; i < Math.min(metas.length(), 4); i++) {
                            JSONObject m = metas.getJSONObject(i);
                            String imdb = m.optString("imdb_id", m.optString("id", ""));
                            String name = m.optString("name", "");
                            if (imdb.startsWith("tt")) {
                                if (name.isEmpty() || TitleMatcher.isTitleMatch(queryTitle, name)) {
                                    return new String[]{imdb, name, "0"};
                                }
                            }
                        }
                    }
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "Gagal query Cinemeta IMDb", e);
        }
        return null;
    }

    /** Hitung kedalaman season TV (1 + jumlah PREQUEL TV/TV_SHORT, maks 4 hop) via AniList. */
    private static int resolveAniListSeason(OkHttpClient client, String searchTitle) {
        if (searchTitle == null || searchTitle.isEmpty()) return -1;
        try {
            String searchQuery = "query ($search: String) { Media(search: $search, type: ANIME) { id relations { edges { relationType node { id format } } } } }";
            JSONObject vars = new JSONObject().put("search", searchTitle);
            JSONObject media = queryAniListMedia(client, searchQuery, vars);
            if (media == null) return -1;

            int season = 1;
            java.util.Set<Integer> visited = new java.util.HashSet<>();
            int curId = media.optInt("id", 0);
            if (curId > 0) visited.add(curId);

            String hopQuery = "query ($id: Int) { Media(id: $id, type: ANIME) { relations { edges { relationType node { id format } } } } }";
            for (int hop = 0; hop < 4 && media != null; hop++) {
                int prevId = findTvPrequelId(media);
                if (prevId <= 0 || !visited.add(prevId)) break;
                season++;
                media = queryAniListMedia(client, hopQuery, new JSONObject().put("id", prevId));
            }
            return season;
        } catch (Exception e) {
            Log.d(TAG, "Gagal menentukan season via AniList", e);
            return -1;
        }
    }

    private static JSONObject queryAniListMedia(OkHttpClient client, String query, JSONObject variables) {
        try {
            JSONObject payload = new JSONObject().put("query", query).put("variables", variables);
            okhttp3.RequestBody body = okhttp3.RequestBody.create(
                    payload.toString(), okhttp3.MediaType.parse("application/json; charset=utf-8"));
            Request req = new Request.Builder().url("https://graphql.anilist.co").post(body).build();
            try (Response resp = client.newCall(req).execute()) {
                if (resp.isSuccessful() && resp.body() != null) {
                    JSONObject root = new JSONObject(resp.body().string());
                    JSONObject data = root.optJSONObject("data");
                    return data != null ? data.optJSONObject("Media") : null;
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "Gagal query AniList Media", e);
        }
        return null;
    }

    private static int findTvPrequelId(JSONObject media) {
        JSONObject rels = media.optJSONObject("relations");
        JSONArray edges = rels != null ? rels.optJSONArray("edges") : null;
        if (edges == null) return 0;
        for (int i = 0; i < edges.length(); i++) {
            JSONObject edge = edges.optJSONObject(i);
            if (edge == null || !"PREQUEL".equalsIgnoreCase(edge.optString("relationType"))) continue;
            JSONObject node = edge.optJSONObject("node");
            if (node == null) continue;
            String fmt = node.optString("format", "");
            if ("TV".equalsIgnoreCase(fmt) || "TV_SHORT".equalsIgnoreCase(fmt)) {
                int id = node.optInt("id", 0);
                if (id > 0) return id;
            }
        }
        return 0;
    }

    private static String cleanAnimeTitle(String title) {
        if (title == null) return "";
        String t = title.replaceAll("(?i)\\b(season\\s*\\d+|\\d+(?:nd|rd|th|st)\\s*season|part\\s*\\d+|cour\\s*\\d+|s\\d+)\\b", "");
        t = t.replaceAll("\\([^)]*\\)", " ");
        t = t.replaceAll("\\[[^\\]]*\\]", " ");
        return t.replaceAll("\\s+", " ").trim();
    }
}
