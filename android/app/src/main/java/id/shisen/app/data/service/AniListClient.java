package id.shisen.app.data.service;

import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import id.shisen.app.data.model.Anime;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

public class AniListClient {
    private static final String TAG = "AniListClient";
    private static final String ANILIST_URL = "https://graphql.anilist.co";
    private static final MediaType JSON_MEDIA = MediaType.get("application/json; charset=utf-8");

    public interface Callback<T> {
        void onSuccess(T result);
        void onError(Throwable t);
    }

    public interface PagedCallback<T> {
        void onSuccess(T result, boolean hasNextPage, int total);
        void onError(Throwable t);
    }

    private static volatile boolean safeModeEnabled = true;
    private static volatile boolean adultContentEnabled = false;

    public static void setAdultContentEnabled(boolean enabled) {
        adultContentEnabled = enabled;
    }

    public static boolean isAdultContentEnabled() {
        return adultContentEnabled;
    }

    private static String stripHentaiClause(String query) {
        if (query == null) return null;
        return query.replace(", genre_not_in: [\"Hentai\"]", "");
    }

    public static void setSafeModeEnabled(boolean enabled) {
        safeModeEnabled = enabled;
    }

    public static boolean isSafeModeEnabled() {
        return safeModeEnabled;
    }

    static String adultFilterClause() {
        return safeModeEnabled ? ", isAdult: false" : "";
    }

    private static final String MEDIA_FIELDS =
            "id idMal isAdult title { romaji english native } coverImage { extraLarge large medium } " +
            "bannerImage averageScore popularity status format episodes duration season seasonYear " +
            "description(asHtml: false) synonyms genres studios(isMain: true) { nodes { name } } " +
            "nextAiringEpisode { episode airingAt timeUntilAiring }";

    public static class SeasonPair {
        public final String season; // "WINTER", "SPRING", "SUMMER", "FALL"
        public final int year;
        public SeasonPair(String season, int year) {
            this.season = season;
            this.year = year;
        }
    }

    public static class RelationsResult {
        public final List<Anime> seasons = new ArrayList<>();
        public final List<Anime> movies = new ArrayList<>();
    }

    public static SeasonPair getCurrentSeasonPair() {
        Calendar cal = Calendar.getInstance();
        int month = cal.get(Calendar.MONTH); // 0-based: 0=Jan..11=Dec
        int year = cal.get(Calendar.YEAR);
        String season;
        if (month >= 0 && month <= 2) season = "WINTER";
        else if (month >= 3 && month <= 5) season = "SPRING";
        else if (month >= 6 && month <= 8) season = "SUMMER";
        else season = "FALL";
        return new SeasonPair(season, year);
    }

    public static SeasonPair getPreviousSeasonPair(SeasonPair cur) {
        String[] order = {"WINTER", "SPRING", "SUMMER", "FALL"};
        int idx = 0;
        for (int i = 0; i < order.length; i++) {
            if (order[i].equalsIgnoreCase(cur.season)) {
                idx = i;
                break;
            }
        }
        if (idx == 0) {
            return new SeasonPair("FALL", cur.year - 1);
        } else {
            return new SeasonPair(order[idx - 1], cur.year);
        }
    }

    public static boolean isLongRunning(Anime anime) {
        if (anime == null) return false;
        // If an anime has a defined seasonal episode count (1-30 eps), it is a seasonal anime, not infinite
        if (anime.episodesCount > 0 && anime.episodesCount <= 30) {
            return false;
        }
        if (anime.episodesCount > 30 || anime.airedEpisodesCount > 30) {
            return true;
        }
        String t = (anime.title != null ? anime.title : "").toLowerCase(Locale.US);
        String r = (anime.romajiTitle != null ? anime.romajiTitle : "").toLowerCase(Locale.US);
        String s = (anime.slug != null ? anime.slug : "").toLowerCase(Locale.US);

        String[] known = {
            "one-piece", "one piece", "detective conan", "case closed", "pokemon",
            "crayon shin-chan", "shin-chan", "doraemon", "chibi maruko-chan", "chibi-maruko",
            "boruto", "sazae-san", "sazae", "yu-gi-oh"
        };
        for (String k : known) {
            if (t.contains(k) || r.contains(k) || s.contains(k)) {
                return true;
            }
        }
        if (anime.episodesCount == 0 && anime.year > 0 && anime.year < Calendar.getInstance().get(Calendar.YEAR) - 1) {
            return true;
        }
        return false;
    }

    /**
     * Beranda: Anime yang tayang pada musim saat ini (Current Season Airing).
     * Mengecualikan serial panjang berkelanjutan dan anime dari musim sebelumnya/mendatang agar Beranda murni anime musiman aktif.
     */
    public static void getCurrentSeasonAiring(int page, int perPage, PagedCallback<List<Anime>> callback) {
        SeasonPair cur = getCurrentSeasonPair();
        String query = String.format(Locale.US,
                "query ($page: Int, $perPage: Int) { " +
                "Page(page: $page, perPage: $perPage) { " +
                "pageInfo { hasNextPage total currentPage } " +
                "media(season: %s, seasonYear: %d, status_not: NOT_YET_RELEASED, sort: POPULARITY_DESC, type: ANIME%s, genre_not_in: [\"Hentai\"]) { " +
                MEDIA_FIELDS + " } } }", cur.season, cur.year, adultFilterClause());

        executePagedQuery(query, page, perPage, new PagedCallback<List<Anime>>() {
            @Override
            public void onSuccess(List<Anime> result, boolean hasNextPage, int total) {
                List<Anime> seasonalOnly = new ArrayList<>();
                if (result != null) {
                    for (Anime a : result) {
                        if (a == null) continue;
                        // Strict season isolation: must strictly belong to current season & year
                        boolean isStrictCurrentSeason = cur.season.equalsIgnoreCase(a.season) && cur.year == a.year;
                        if (isStrictCurrentSeason && !isLongRunning(a)) {
                            seasonalOnly.add(a);
                        }
                    }
                }
                callback.onSuccess(seasonalOnly, hasNextPage, total);
            }

            @Override
            public void onError(Throwable t) {
                // Fallback ke seasonal umum jika kueri spesifik gagal
                getSeasonal(cur.season, cur.year, page, perPage, new Callback<List<Anime>>() {
                    @Override
                    public void onSuccess(List<Anime> fallbackResult) {
                        List<Anime> seasonalOnly = new ArrayList<>();
                        if (fallbackResult != null) {
                            for (Anime a : fallbackResult) {
                                if (a == null) continue;
                                boolean isStrictCurrentSeason = cur.season.equalsIgnoreCase(a.season) && cur.year == a.year;
                                if (isStrictCurrentSeason && !isLongRunning(a)) {
                                    seasonalOnly.add(a);
                                }
                            }
                        }
                        callback.onSuccess(seasonalOnly, false, seasonalOnly.size());
                    }

                    @Override
                    public void onError(Throwable fallbackError) {
                        callback.onError(fallbackError);
                    }
                });
            }
        });
    }

    public static void getCurrentSeasonAiring(int page, int perPage, Callback<List<Anime>> callback) {
        getCurrentSeasonAiring(page, perPage, new PagedCallback<List<Anime>>() {
            @Override
            public void onSuccess(List<Anime> result, boolean hasNextPage, int total) {
                callback.onSuccess(result);
            }

            @Override
            public void onError(Throwable t) {
                callback.onError(t);
            }
        });
    }

    /**
     * Masih Tayang (Airing): List anime sedang tayang (releasing) kontinu yang dipisahkan
     * secara terstruktur menjadi 3 jalur yang saling terisolasi:
     * 1. Musim Berjalan (Current Season Ongoing)
     * 2. Lanjutan Musim Sebelumnya (Previous Season Carry-over)
     * 3. Serial Panjang Berkelanjutan (Continuous On-Going)
     */
    public static void getMasihTayangDualLane(int page, int perPage, String filterLane, PagedCallback<List<Anime>> callback) {
        SeasonPair cur = getCurrentSeasonPair();
        SeasonPair prev = getPreviousSeasonPair(cur);

        // 1. Jalur Musim Sebelumnya (PREV / PREVIOUS): Kueri langsung ke katalog musim sebelumnya (100% akurat & isolasi ketat)
        if ("PREV".equalsIgnoreCase(filterLane) || "PREVIOUS".equalsIgnoreCase(filterLane)) {
            String query = String.format(Locale.US,
                    "query GetPreviousSeason($page: Int, $perPage: Int) { " +
                    "Page(page: $page, perPage: $perPage) { " +
                    "pageInfo { hasNextPage total currentPage } " +
                    "media(season: %s, seasonYear: %d, sort: POPULARITY_DESC, type: ANIME%s, genre_not_in: [\"Hentai\"]) { " +
                    MEDIA_FIELDS + " } } }", prev.season, prev.year, adultFilterClause());

            executePagedQuery(query, page, perPage, new PagedCallback<List<Anime>>() {
                @Override
                public void onSuccess(List<Anime> list, boolean hasNextPage, int total) {
                    List<Anime> result = new ArrayList<>();
                    if (list != null) {
                        for (Anime a : list) {
                            if (a == null) continue;
                            if (prev.season.equalsIgnoreCase(a.season) && prev.year == a.year && !isLongRunning(a)) {
                                result.add(a);
                            }
                        }
                    }
                    callback.onSuccess(result, hasNextPage, total);
                }

                @Override
                public void onError(Throwable t) {
                    callback.onError(t);
                }
            });
            return;
        }

        // 2. Jalur Musim Berjalan (CUR / CURRENT): Kueri langsung anime yang tayang pada musim aktif
        if ("CUR".equalsIgnoreCase(filterLane) || "CURRENT".equalsIgnoreCase(filterLane)) {
            String query = String.format(Locale.US,
                    "query GetCurrentSeasonAiring($page: Int, $perPage: Int) { " +
                    "Page(page: $page, perPage: $perPage) { " +
                    "pageInfo { hasNextPage total currentPage } " +
                    "media(season: %s, seasonYear: %d, status: RELEASING, sort: POPULARITY_DESC, type: ANIME%s, genre_not_in: [\"Hentai\"]) { " +
                    MEDIA_FIELDS + " } } }", cur.season, cur.year, adultFilterClause());

            executePagedQuery(query, page, perPage, new PagedCallback<List<Anime>>() {
                @Override
                public void onSuccess(List<Anime> list, boolean hasNextPage, int total) {
                    List<Anime> result = new ArrayList<>();
                    if (list != null) {
                        for (Anime a : list) {
                            if (a == null) continue;
                            if (cur.season.equalsIgnoreCase(a.season) && cur.year == a.year && !isLongRunning(a)) {
                                result.add(a);
                            }
                        }
                    }
                    callback.onSuccess(result, hasNextPage, total);
                }

                @Override
                public void onError(Throwable t) {
                    callback.onError(t);
                }
            });
            return;
        }

        // 3. Jalur Serial Panjang Berkelanjutan (LONG): Kueri anime status RELEASING berdurasi panjang/tahunan
        if ("LONG".equalsIgnoreCase(filterLane)) {
            String query = "query GetLongRunning($page: Int, $perPage: Int) { " +
                    "Page(page: $page, perPage: $perPage) { " +
                    "pageInfo { hasNextPage total currentPage } " +
                    "media(status: RELEASING, sort: POPULARITY_DESC, type: ANIME" + adultFilterClause() + ", genre_not_in: [\"Hentai\"]) { " +
                    MEDIA_FIELDS + " } } }";

            executePagedQuery(query, page, perPage, new PagedCallback<List<Anime>>() {
                @Override
                public void onSuccess(List<Anime> list, boolean hasNextPage, int total) {
                    List<Anime> result = new ArrayList<>();
                    if (list != null) {
                        for (Anime a : list) {
                            if (a == null) continue;
                            if (isLongRunning(a)) {
                                a.isLongRunning = true;
                                result.add(a);
                            }
                        }
                    }
                    callback.onSuccess(result, hasNextPage, total);
                }

                @Override
                public void onError(Throwable t) {
                    callback.onError(t);
                }
            });
            return;
        }

        // 4. Default / ALL (Semua 3 Jalur): Tampilan 3-Jalur terstruktur dalam 1 kueri multi-node efisien
        String adultClause = adultFilterClause();
        String query = String.format(Locale.US,
                "query GetMasihTayangAll($page: Int) { " +
                "cur: Page(page: $page, perPage: 20) { " +
                "  pageInfo { hasNextPage total currentPage } " +
                "  media(season: %s, seasonYear: %d, status: RELEASING, sort: POPULARITY_DESC, type: ANIME%s, genre_not_in: [\"Hentai\"]) { " +
                MEDIA_FIELDS + " } } " +
                "prev: Page(page: $page, perPage: 20) { " +
                "  pageInfo { hasNextPage total currentPage } " +
                "  media(season: %s, seasonYear: %d, sort: POPULARITY_DESC, type: ANIME%s, genre_not_in: [\"Hentai\"]) { " +
                MEDIA_FIELDS + " } } " +
                "longMedia: Page(page: $page, perPage: 25) { " +
                "  pageInfo { hasNextPage total currentPage } " +
                "  media(status: RELEASING, sort: POPULARITY_DESC, type: ANIME%s, genre_not_in: [\"Hentai\"]) { " +
                MEDIA_FIELDS + " } } }",
                cur.season, cur.year, adultClause, prev.season, prev.year, adultClause, adultClause);

        try {
            JSONObject variables = new JSONObject();
            variables.put("page", page);
            JSONObject body = new JSONObject();
            body.put("query", query);
            body.put("variables", variables);

            executePostCustom(body.toString(), new Callback<JSONObject>() {
                @Override
                public void onSuccess(JSONObject root) {
                    try {
                        JSONObject data = root != null ? root.optJSONObject("data") : null;
                        JSONObject curPageObj = data != null ? data.optJSONObject("cur") : null;
                        JSONObject prevPageObj = data != null ? data.optJSONObject("prev") : null;
                        JSONObject longPageObj = data != null ? data.optJSONObject("longMedia") : null;

                        List<Anime> currentSeasonList = parseMediaArray(curPageObj);
                        List<Anime> prevSeasonList = parseMediaArray(prevPageObj);
                        List<Anime> rawLongList = parseMediaArray(longPageObj);

                        List<Anime> longRunningList = new ArrayList<>();
                        Set<Integer> seenIds = new HashSet<>();
                        for (Anime a : currentSeasonList) seenIds.add(a.id);
                        for (Anime a : prevSeasonList) seenIds.add(a.id);

                        for (Anime a : rawLongList) {
                            if (a == null || seenIds.contains(a.id)) continue;
                            if (isLongRunning(a)) {
                                a.isLongRunning = true;
                                seenIds.add(a.id);
                                longRunningList.add(a);
                            } else if (!(cur.season.equalsIgnoreCase(a.season) && cur.year == a.year)) {
                                // Carry-over 2+ musim atau Donghua/ONA ongoing tanpa seasonYear agar tidak hilang
                                seenIds.add(a.id);
                                prevSeasonList.add(a);
                            }
                        }

                        String lang = Locale.getDefault().getLanguage();
                        boolean isJa = "ja".equalsIgnoreCase(lang);
                        boolean isEn = "en".equalsIgnoreCase(lang);
                        boolean isEs = "es".equalsIgnoreCase(lang);

                        String curSeasonLabel = isJa ? toJaSeason(cur.season) : (isEs ? toEsSeason(cur.season) : cur.season);
                        String prevSeasonLabel = isJa ? toJaSeason(prev.season) : (isEs ? toEsSeason(prev.season) : prev.season);

                        String h1Title = isJa ? ("今期アニメ (" + curSeasonLabel + " " + cur.year + ")") :
                                (isEs ? ("ANIME DE LA TEMPORADA ACTUAL (" + curSeasonLabel + " " + cur.year + ")") :
                                (isEn ? ("CURRENT SEASON ANIME (" + cur.season + " " + cur.year + ")") :
                                        ("ANIME MUSIM BERJALAN (" + cur.season + " " + cur.year + ")")));
                        String h1Tag = isJa ? "放送中" : (isEs ? "EN EMISIÓN" : (isEn ? "AIRING NOW" : "SEDANG TAYANG"));

                        String h2Title = isJa ? ("前期アニメ (" + prevSeasonLabel + " " + prev.year + ")") :
                                (isEs ? ("ANIME DE LA TEMPORADA ANTERIOR (" + prevSeasonLabel + " " + prev.year + ")") :
                                (isEn ? ("PREVIOUS SEASON ANIME (" + prev.season + " " + prev.year + ")") :
                                        ("ANIME MUSIM SEBELUMNYA (" + prev.season + " " + prev.year + ")")));
                        String h2Tag = isJa ? "前期枠" : (isEs ? "TEMPORADA ANTERIOR" : (isEn ? "PREV SEASON" : "MUSIM LALU"));

                        String h3Title = isJa ? "長期連載枠" : (isEs ? "SERIES DE LARGA DURACIÓN CONTINUAS" : (isEn ? "CONTINUOUS LONG-RUNNING SERIES" : "SERIAL PANJANG BERKELANJUTAN"));
                        String h3Tag = isJa ? "定番作品" : (isEs ? "LARGA DURACIÓN" : (isEn ? "LONG RUNNING" : "SERIAL PANJANG"));

                        List<Anime> result = new ArrayList<>();
                        if (!currentSeasonList.isEmpty()) {
                            result.add(Anime.createLaneHeader("CUR", cur.season, cur.year, h1Title, h1Tag));
                            result.addAll(currentSeasonList);
                        }
                        if (!prevSeasonList.isEmpty()) {
                            result.add(Anime.createLaneHeader("PREV", prev.season, prev.year, h2Title, h2Tag));
                            result.addAll(prevSeasonList);
                        }
                        if (!longRunningList.isEmpty()) {
                            result.add(Anime.createLaneHeader("LONG", "", 0, h3Title, h3Tag));
                            result.addAll(longRunningList);
                        }

                        JSONObject curInfo = curPageObj != null ? curPageObj.optJSONObject("pageInfo") : null;
                        boolean hasNext = curInfo != null && curInfo.optBoolean("hasNextPage", false);
                        int total = curInfo != null ? curInfo.optInt("total", 0) : result.size();

                        callback.onSuccess(result, hasNext, total);
                    } catch (Exception e) {
                        callback.onError(e);
                    }
                }

                @Override
                public void onError(Throwable t) {
                    callback.onError(t);
                }
            });
        } catch (Exception e) {
            callback.onError(e);
        }
    }

    public static void getMasihTayangDualLane(int page, int perPage, String filterLane, Callback<List<Anime>> callback) {
        getMasihTayangDualLane(page, perPage, filterLane, new PagedCallback<List<Anime>>() {
            @Override
            public void onSuccess(List<Anime> result, boolean hasNextPage, int total) {
                callback.onSuccess(result);
            }

            @Override
            public void onError(Throwable t) {
                callback.onError(t);
            }
        });
    }

    public static List<Anime> parseMediaArray(JSONObject pageObj) {
        return AniListResponseParser.parseMediaArray(pageObj);
    }

    public static void getSeasonal(String season, int year, int page, int perPage, Callback<List<Anime>> callback) {
        if (season == null || season.isEmpty()) {
            season = getCurrentSeason();
        }
        if (year <= 0) {
            year = Calendar.getInstance().get(Calendar.YEAR);
        }
        String query = String.format(Locale.US,
                "query ($page: Int, $perPage: Int) { " +
                "Page(page: $page, perPage: $perPage) { " +
                "pageInfo { hasNextPage total currentPage } " +
                "media(season: %s, seasonYear: %d, sort: POPULARITY_DESC, type: ANIME%s, genre_not_in: [\"Hentai\"]) { " +
                MEDIA_FIELDS + " } } }", season.toUpperCase(), year, adultFilterClause());
        executePagedQuery(query, page, perPage, callback);
    }

    public static void getTrending(int page, int perPage, Callback<List<Anime>> callback) {
        String query = "query ($page: Int, $perPage: Int) { " +
                "Page(page: $page, perPage: $perPage) { " +
                "pageInfo { hasNextPage total currentPage } " +
                "media(sort: TRENDING_DESC, type: ANIME" + adultFilterClause() + ", genre_not_in: [\"Hentai\"]) { " +
                MEDIA_FIELDS + " } } }";
        executePagedQuery(query, page, perPage, callback);
    }

    public static void getPopular(int page, int perPage, Callback<List<Anime>> callback) {
        String query = "query ($page: Int, $perPage: Int) { " +
                "Page(page: $page, perPage: $perPage) { " +
                "pageInfo { hasNextPage total currentPage } " +
                "media(sort: POPULARITY_DESC, type: ANIME" + adultFilterClause() + ", genre_not_in: [\"Hentai\"]) { " +
                MEDIA_FIELDS + " } } }";
        executePagedQuery(query, page, perPage, callback);
    }

    private static final Set<String> ANILIST_OFFICIAL_GENRES = new HashSet<>(Arrays.asList(
            "action", "adventure", "comedy", "drama", "ecchi", "fantasy", "horror",
            "mahou shoujo", "mecha", "music", "mystery", "psychological", "romance",
            "sci-fi", "slice of life", "sports", "supernatural", "thriller", "hentai"
    ));

    public static void getCatalog(String format, String sort, int page, int perPage, Callback<List<Anime>> callback) {
        getCatalogCrossFiltered(sort, "", "", "", format, "", page, perPage, callback);
    }

    /* package */ static String buildCatalogFilters(String year, String season, String month, String type, String status) {
        StringBuilder filters = new StringBuilder();
        if (type != null && !type.trim().isEmpty() && !"ALL".equalsIgnoreCase(type.trim())) {
            filters.append(", format: ").append(type.trim().toUpperCase(Locale.US));
        }
        if (status != null && !status.trim().isEmpty() && !"ALL".equalsIgnoreCase(status.trim())) {
            if ("releasing".equalsIgnoreCase(status) || "airing".equalsIgnoreCase(status)) {
                filters.append(", status: RELEASING");
            } else if ("completed".equalsIgnoreCase(status)) {
                filters.append(", status: FINISHED");
            }
        }
        boolean hasSeason = season != null && !season.trim().isEmpty() && !"ALL".equalsIgnoreCase(season.trim());
        if (hasSeason) {
            filters.append(", season: ").append(season.trim().toUpperCase(Locale.US));
        }

        if (year != null && !year.trim().isEmpty()) {
            String y = year.trim();
            if (y.matches("\\d{4}")) {
                if (month != null && !month.trim().isEmpty()) {
                    try {
                        int m = Integer.parseInt(month.trim());
                        if (m >= 1 && m <= 12) {
                            int yInt = Integer.parseInt(y);
                            // AniList startDate_greater/lesser bersifat eksklusif (< dan >)
                            int start = yInt * 10000 + m * 100;
                            int end = (m == 12) ? (yInt + 1) * 10000 + 101 : yInt * 10000 + (m + 1) * 100 + 1;
                            filters.append(", startDate_greater: ").append(start).append(", startDate_lesser: ").append(end);
                        } else if (hasSeason) {
                            filters.append(", seasonYear: ").append(y);
                        } else {
                            int yInt = Integer.parseInt(y);
                            filters.append(", startDate_greater: ").append(yInt - 1).append("1231, startDate_lesser: ").append(yInt + 1).append("0101");
                        }
                    } catch (Exception e) {
                        if (hasSeason) {
                            filters.append(", seasonYear: ").append(y);
                        } else {
                            int yInt = Integer.parseInt(y);
                            filters.append(", startDate_greater: ").append(yInt - 1).append("1231, startDate_lesser: ").append(yInt + 1).append("0101");
                        }
                    }
                } else if (hasSeason) {
                    filters.append(", seasonYear: ").append(y);
                } else {
                    // Pakai startDate agar Movie/OVA/Special/ONA tanpa seasonYear tetap muncul
                    int yInt = Integer.parseInt(y);
                    filters.append(", startDate_greater: ").append(yInt - 1).append("1231, startDate_lesser: ").append(yInt + 1).append("0101");
                }
            } else if ("2015-2019".equals(y)) {
                filters.append(", startDate_greater: 20141231, startDate_lesser: 20200101");
            } else if ("2010-2014".equals(y)) {
                filters.append(", startDate_greater: 20091231, startDate_lesser: 20150101");
            } else if ("2000-2009".equals(y)) {
                filters.append(", startDate_greater: 19991231, startDate_lesser: 20100101");
            } else if (y.startsWith("<") || y.contains("2000")) {
                filters.append(", startDate_lesser: 20000101");
            }
        }
        return filters.toString();
    }

    private static String buildCatalogGenreClause(String genre) {
        if (genre == null) return "";
        String trimmed = genre.trim();
        if (trimmed.isEmpty()) return "";
        String clean = mapGenreAlias(trimmed);
        boolean official = ANILIST_OFFICIAL_GENRES.contains(clean.toLowerCase(Locale.US));
        String escaped = clean.replace("\\", "\\\\").replace("\"", "\\\"");
        return (official ? ", genre: \"" : ", tag: \"") + escaped + "\"";
    }

    public static void getCatalogCrossFiltered(String sort, String year, String season, String month, String type, String status, int page, int perPage, PagedCallback<List<Anime>> callback) {
        getCatalogCrossFiltered(sort, year, season, month, type, status, "", page, perPage, callback);
    }

    public static void getCatalogCrossFiltered(String sort, String year, String season, String month, String type, String status, String genre, int page, int perPage, PagedCallback<List<Anime>> callback) {
        String sortOrder = "POPULARITY_DESC";
        if ("score".equalsIgnoreCase(sort)) sortOrder = "SCORE_DESC";
        else if ("latest".equalsIgnoreCase(sort)) sortOrder = "START_DATE_DESC";
        else if ("trending".equalsIgnoreCase(sort)) sortOrder = "TRENDING_DESC";
        else if ("az".equalsIgnoreCase(sort)) sortOrder = "TITLE_ROMAJI";
        else if ("most_favorite".equalsIgnoreCase(sort)) sortOrder = "FAVOURITES_DESC";

        String filters = buildCatalogFilters(year, season, month, type, status);
        String genreClause = buildCatalogGenreClause(genre);

        String query = String.format(Locale.US,
                "query ($page: Int, $perPage: Int) { " +
                "Page(page: $page, perPage: $perPage) { " +
                "pageInfo { hasNextPage total currentPage } " +
                "media(sort: %s, type: ANIME%s, genre_not_in: [\"Hentai\"]%s%s) { " +
                MEDIA_FIELDS + " } } }", sortOrder, adultFilterClause(), genreClause, filters);
        executePagedQuery(query, page, perPage, callback);
    }

    public static void getCatalogCrossFiltered(String sort, String year, String season, String month, String type, String status, int page, int perPage, Callback<List<Anime>> callback) {
        getCatalogCrossFiltered(sort, year, season, month, type, status, page, perPage, new PagedCallback<List<Anime>>() {
            @Override
            public void onSuccess(List<Anime> result, boolean hasNextPage, int total) {
                callback.onSuccess(result);
            }

            @Override
            public void onError(Throwable t) {
                callback.onError(t);
            }
        });
    }

    private static String mapGenreAlias(String genre) {
        if (genre == null) return "";
        String lower = genre.trim().toLowerCase(Locale.US);
        switch (lower) {
            case "shoujo ai": return "Girls Love";
            case "shounen ai": return "Boys Love";
            case "idols (female)":
            case "idols (male)": return "Idol";
            case "dementia": return "Avant Garde";
            case "organized crime": return "Crime";
            case "action & adventure": return "Action";
            case "sci-fi & fantasy": return "Sci-Fi";
            default: return genre.trim();
        }
    }

    public static void getByGenre(String genre, int page, int perPage, PagedCallback<List<Anime>> callback) {
        if (genre == null || genre.trim().isEmpty()) {
            getPopular(page, perPage, new Callback<List<Anime>>() {
                @Override
                public void onSuccess(List<Anime> result) {
                    callback.onSuccess(result, result != null && result.size() >= perPage, result != null ? result.size() : 0);
                }

                @Override
                public void onError(Throwable t) {
                    callback.onError(t);
                }
            });
            return;
        }
        String clean = mapGenreAlias(genre);
        boolean isOfficialGenre = ANILIST_OFFICIAL_GENRES.contains(clean.toLowerCase(Locale.US));

        String query;
        if (isOfficialGenre) {
            query = "query ($page: Int, $perPage: Int, $genre: String) { " +
                    "Page(page: $page, perPage: $perPage) { " +
                    "pageInfo { hasNextPage total currentPage } " +
                    "media(genre: $genre, sort: POPULARITY_DESC, type: ANIME" + adultFilterClause() + ", genre_not_in: [\"Hentai\"]) { " +
                    MEDIA_FIELDS + " } } }";
        } else {
            query = "query ($page: Int, $perPage: Int, $tag: String) { " +
                    "Page(page: $page, perPage: $perPage) { " +
                    "pageInfo { hasNextPage total currentPage } " +
                    "media(tag: $tag, sort: POPULARITY_DESC, type: ANIME" + adultFilterClause() + ", genre_not_in: [\"Hentai\"]) { " +
                    MEDIA_FIELDS + " } } }";
        }

        if (adultContentEnabled) query = stripHentaiClause(query);

        try {
            JSONObject variables = new JSONObject();
            variables.put("page", page);
            variables.put("perPage", perPage);
            if (isOfficialGenre) {
                variables.put("genre", clean);
            } else {
                variables.put("tag", clean);
            }

            JSONObject body = new JSONObject();
            body.put("query", query);
            body.put("variables", variables);

            executePostPaged(body.toString(), callback);
        } catch (Exception e) {
            callback.onError(e);
        }
    }

    public static void getByGenre(String genre, int page, int perPage, Callback<List<Anime>> callback) {
        getByGenre(genre, page, perPage, new PagedCallback<List<Anime>>() {
            @Override
            public void onSuccess(List<Anime> result, boolean hasNextPage, int total) {
                callback.onSuccess(result);
            }

            @Override
            public void onError(Throwable t) {
                callback.onError(t);
            }
        });
    }

    public static void getSchedule(int targetDayOfWeek, Callback<List<Anime>> callback) {
        // targetDayOfWeek: Calendar.MONDAY .. Calendar.SUNDAY
        HttpClientProvider.execute(() -> {
            try {
                TimeZone wibTz = TimeZone.getTimeZone("Asia/Jakarta");
                Calendar cal = Calendar.getInstance(wibTz);
                cal.set(Calendar.HOUR_OF_DAY, 0);
                cal.set(Calendar.MINUTE, 0);
                cal.set(Calendar.SECOND, 0);
                cal.set(Calendar.MILLISECOND, 0);

                int currentDay = cal.get(Calendar.DAY_OF_WEEK);
                int dayDiff = targetDayOfWeek - currentDay;
                cal.add(Calendar.DAY_OF_YEAR, dayDiff);

                long startEpoch = cal.getTimeInMillis() / 1000;
                long endEpoch = startEpoch + 86400 - 1;

                fetchSchedulePage(startEpoch, endEpoch, 1, 3, new ArrayList<>(), new HashSet<>(), callback);
            } catch (Exception e) {
                callback.onError(e);
            }
        });
    }

    /** Info episode terbaru satu anime dari AniList (untuk penanda Episode Baru di Favorit). */
    public static class LatestEpisodeInfo {
        public final int latestEpisode;
        public final String status;
        public LatestEpisodeInfo(int latestEpisode, String status) {
            this.latestEpisode = latestEpisode;
            this.status = status != null ? status : "";
        }
        public boolean isAiring() {
            return "RELEASING".equalsIgnoreCase(status) || "AIRING".equalsIgnoreCase(status);
        }
    }

    /**
     * Ambil episode terbaru yang sudah tayang untuk sekumpulan AniList ID.
     * Dibatasi 50 ID per request (batas Page AniList).
     */
    public static void getMediaLatestEpisodes(List<Integer> ids, Callback<Map<Integer, LatestEpisodeInfo>> callback) {
        if (ids == null || ids.isEmpty()) {
            callback.onSuccess(new HashMap<>());
            return;
        }
        LinkedHashSet<Integer> unique = new LinkedHashSet<>();
        for (Integer id : ids) {
            if (id != null && id > 0) unique.add(id);
        }
        if (unique.isEmpty()) {
            callback.onSuccess(new HashMap<>());
            return;
        }
        fetchLatestEpisodeChunk(new ArrayList<>(unique), 0, new HashMap<>(), callback);
    }

    private static void fetchLatestEpisodeChunk(List<Integer> ids, int offset,
                                                Map<Integer, LatestEpisodeInfo> acc,
                                                Callback<Map<Integer, LatestEpisodeInfo>> callback) {
        int end = Math.min(offset + 50, ids.size());
        List<Integer> chunk = ids.subList(offset, end);
        try {
            String query = "query ($ids: [Int]) { Page(page: 1, perPage: 50) { " +
                    "media(id_in: $ids, type: ANIME) { id status episodes nextAiringEpisode { episode } } } }";
            JSONArray idsArr = new JSONArray();
            for (Integer id : chunk) idsArr.put(id);
            JSONObject variables = new JSONObject();
            variables.put("ids", idsArr);
            JSONObject body = new JSONObject();
            body.put("query", query);
            body.put("variables", variables);

            executePostCustom(body.toString(), new Callback<JSONObject>() {
                @Override
                public void onSuccess(JSONObject root) {
                    try {
                        JSONObject data = root != null ? root.optJSONObject("data") : null;
                        JSONObject pageObj = data != null ? data.optJSONObject("Page") : null;
                        JSONArray arr = pageObj != null ? pageObj.optJSONArray("media") : null;
                        if (arr != null) {
                            for (int i = 0; i < arr.length(); i++) {
                                JSONObject m = arr.optJSONObject(i);
                                if (m == null) continue;
                                int id = m.optInt("id", 0);
                                if (id <= 0) continue;
                                String status = optSafeString(m, "status", "");
                                int episodes = m.optInt("episodes", 0);
                                int nextEp = 0;
                                JSONObject nextObj = m.optJSONObject("nextAiringEpisode");
                                if (nextObj != null) nextEp = nextObj.optInt("episode", 0);
                                acc.put(id, new LatestEpisodeInfo(computeLatestEpisode(status, episodes, nextEp), status));
                            }
                        }
                        if (end < ids.size()) {
                            fetchLatestEpisodeChunk(ids, end, acc, callback);
                        } else {
                            callback.onSuccess(acc);
                        }
                    } catch (Exception e) {
                        if (!acc.isEmpty()) callback.onSuccess(acc);
                        else callback.onError(e);
                    }
                }

                @Override
                public void onError(Throwable t) {
                    if (!acc.isEmpty()) callback.onSuccess(acc);
                    else callback.onError(t);
                }
            });
        } catch (Exception e) {
            if (!acc.isEmpty()) callback.onSuccess(acc);
            else callback.onError(e);
        }
    }

    /** Hitung episode terakhir yang sudah tayang dari data AniList. */
    static int computeLatestEpisode(String status, int episodes, int nextEpisode) {
        if (nextEpisode > 0) return Math.max(0, nextEpisode - 1);
        if ("FINISHED".equalsIgnoreCase(status) && episodes > 0) return episodes;
        return 0;
    }

    private static void fetchSchedulePage(long startEpoch, long endEpoch, int page, int maxPages,
                                          List<Anime> acc, Set<Integer> seenIds, Callback<List<Anime>> callback) {
        try {
            String query = String.format(Locale.US,
                    "query { Page(page: %d, perPage: 50) { " +
                    "pageInfo { hasNextPage } " +
                    "airingSchedules(airingAt_greater: %d, airingAt_lesser: %d) { " +
                    "episode airingAt media { %s } } } }",
                    page, startEpoch, endEpoch, MEDIA_FIELDS);

            JSONObject body = new JSONObject();
            body.put("query", query);

            executePostCustom(body.toString(), new Callback<JSONObject>() {
                @Override
                public void onSuccess(JSONObject root) {
                    try {
                        boolean hasNext = AniListResponseParser.parseAiringSchedulePage(root, acc, seenIds);
                        if (hasNext && page < maxPages) {
                            fetchSchedulePage(startEpoch, endEpoch, page + 1, maxPages, acc, seenIds, callback);
                        } else {
                            callback.onSuccess(acc);
                        }
                    } catch (Exception e) {
                        if (!acc.isEmpty()) callback.onSuccess(acc);
                        else callback.onError(e);
                    }
                }

                @Override
                public void onError(Throwable t) {
                    if (!acc.isEmpty()) callback.onSuccess(acc);
                    else callback.onError(t);
                }
            });
        } catch (Exception e) {
            if (!acc.isEmpty()) callback.onSuccess(acc);
            else callback.onError(e);
        }
    }

    public static void search(String keyword, int page, int perPage, PagedCallback<List<Anime>> callback) {
        String query = "query ($page: Int, $perPage: Int, $search: String) { " +
                "Page(page: $page, perPage: $perPage) { " +
                "pageInfo { hasNextPage total currentPage } " +
                "media(search: $search, sort: SEARCH_MATCH, type: ANIME" + adultFilterClause() + ", genre_not_in: [\"Hentai\"]) { " +
                MEDIA_FIELDS + " } } }";

        try {
            JSONObject variables = new JSONObject();
            variables.put("page", page);
            variables.put("perPage", perPage);
            variables.put("search", keyword);

            JSONObject body = new JSONObject();
            body.put("query", query);
            body.put("variables", variables);

            executePostPaged(body.toString(), callback);
        } catch (Exception e) {
            callback.onError(e);
        }
    }

    public static void search(String keyword, int page, int perPage, Callback<List<Anime>> callback) {
        search(keyword, page, perPage, new PagedCallback<List<Anime>>() {
            @Override
            public void onSuccess(List<Anime> result, boolean hasNextPage, int total) {
                callback.onSuccess(result);
            }

            @Override
            public void onError(Throwable t) {
                callback.onError(t);
            }
        });
    }

    public static void getRelations(int animeId, String searchTitle, Callback<RelationsResult> callback) {
        AniListRelationsFetcher.getRelations(animeId, searchTitle, callback);
    }

    public static RelationsResult parseRelationsResponse(JSONObject root, int currentId) {
        return AniListResponseParser.parseRelationsResponse(root, currentId);
    }

    public static void sortRelationsChronologically(RelationsResult result) {
        AniListRelationsFetcher.sortRelationsChronologically(result);
    }

    private static void executePagedQuery(String query, int page, int perPage, PagedCallback<List<Anime>> callback) {
        try {
            if (adultContentEnabled) query = stripHentaiClause(query);
            JSONObject variables = new JSONObject();
            variables.put("page", page);
            variables.put("perPage", perPage);

            JSONObject body = new JSONObject();
            body.put("query", query);
            body.put("variables", variables);

            executePostPaged(body.toString(), callback);
        } catch (Exception e) {
            callback.onError(e);
        }
    }

    private static void executePagedQuery(String query, int page, int perPage, Callback<List<Anime>> callback) {
        executePagedQuery(query, page, perPage, new PagedCallback<List<Anime>>() {
            @Override
            public void onSuccess(List<Anime> result, boolean hasNextPage, int total) {
                callback.onSuccess(result);
            }

            @Override
            public void onError(Throwable t) {
                callback.onError(t);
            }
        });
    }

    private static void executePostPaged(String jsonBody, PagedCallback<List<Anime>> callback) {
        executePostCustom(jsonBody, new Callback<JSONObject>() {
            @Override
            public void onSuccess(JSONObject root) {
                try {
                    JSONObject data = root != null ? root.optJSONObject("data") : null;
                    JSONObject pageObj = data != null ? data.optJSONObject("Page") : null;
                    if (pageObj == null) {
                        callback.onSuccess(new ArrayList<>(), false, 0);
                        return;
                    }
                    JSONArray mediaArr = pageObj.optJSONArray("media");
                    JSONObject pageInfo = pageObj.optJSONObject("pageInfo");
                    boolean hasNextPage = pageInfo != null && pageInfo.optBoolean("hasNextPage", false);
                    int total = pageInfo != null ? pageInfo.optInt("total", 0) : 0;

                    List<Anime> list = new ArrayList<>();
                    if (mediaArr != null) {
                        for (int i = 0; i < mediaArr.length(); i++) {
                            JSONObject m = mediaArr.optJSONObject(i);
                            if (m != null) {
                                Anime anime = parseMediaNode(m);
                                if (anime != null) list.add(anime);
                            }
                        }
                    }
                    callback.onSuccess(list, hasNextPage, total);
                } catch (Exception e) {
                    callback.onError(e);
                }
            }

            @Override
            public void onError(Throwable t) {
                callback.onError(t);
            }
        });
    }

    static void executePostCustom(String jsonBody, Callback<JSONObject> callback) {
        final long now = System.currentTimeMillis();
        CachedGraphResponse cached = postCache.get(jsonBody);

        // 1. Jika cache masih segar (< 5 menit) atau sedang masa cooldown rate-limit (429), gunakan cache instan
        if (cached != null && ((now - cached.timestampMs) < POST_CACHE_TTL_MS || now < cooldownUntilMs)) {
            callback.onSuccess(cached.data);
            return;
        }

        // 2. Deduplikasi request POST identik yang sedang berjalan bersamaan (In-Flight Coalescing)
        synchronized (inFlightPost) {
            List<Callback<JSONObject>> listeners = inFlightPost.get(jsonBody);
            if (listeners != null) {
                listeners.add(callback);
                return;
            }
            List<Callback<JSONObject>> newList = new ArrayList<>();
            newList.add(callback);
            inFlightPost.put(jsonBody, newList);
        }

        OkHttpClient client = HttpClientProvider.getClient();
        RequestBody reqBody = RequestBody.create(jsonBody, JSON_MEDIA);
        Request request = new Request.Builder()
                .url(ANILIST_URL)
                .post(reqBody)
                .header("User-Agent", HttpClientProvider.USER_AGENT)
                .build();

        client.newCall(request).enqueue(new okhttp3.Callback() {
            @Override
            public void onFailure(okhttp3.Call call, IOException e) {
                if (cached != null) {
                    dispatchPostSuccess(jsonBody, cached.data);
                } else {
                    dispatchPostError(jsonBody, e);
                }
            }

            @Override
            public void onResponse(okhttp3.Call call, Response response) throws IOException {
                try (response) {
                    handleRateLimitHeaders(
                            response.code(),
                            response.header("Retry-After"),
                            response.header("X-RateLimit-Remaining"),
                            System.currentTimeMillis()
                    );
                    if (!response.isSuccessful()) {
                        if (cached != null) {
                            dispatchPostSuccess(jsonBody, cached.data);
                        } else {
                            dispatchPostError(jsonBody, new IOException("AniList HTTP error: " + response.code()));
                        }
                        return;
                    }
                    if (response.body() == null) {
                        if (cached != null) {
                            dispatchPostSuccess(jsonBody, cached.data);
                        } else {
                            dispatchPostError(jsonBody, new IOException("Empty response body from AniList"));
                        }
                        return;
                    }
                    String respStr = response.body().string();
                    JSONObject root = new JSONObject(respStr);
                    postCache.put(jsonBody, new CachedGraphResponse(root, System.currentTimeMillis()));
                    dispatchPostSuccess(jsonBody, root);
                } catch (Exception e) {
                    if (cached != null) {
                        dispatchPostSuccess(jsonBody, cached.data);
                    } else {
                        dispatchPostError(jsonBody, e);
                    }
                }
            }
        });
    }

    private static final long POST_CACHE_TTL_MS = 5L * 60_000L;
    private static volatile long cooldownUntilMs = 0L;
    private static final Map<String, List<Callback<JSONObject>>> inFlightPost = new ConcurrentHashMap<>();
    private static final Map<String, CachedGraphResponse> postCache = Collections.synchronizedMap(
            new LinkedHashMap<String, CachedGraphResponse>(64, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, CachedGraphResponse> eldest) {
                    return size() > 60;
                }
            }
    );

    private static class CachedGraphResponse {
        final JSONObject data;
        final long timestampMs;
        CachedGraphResponse(JSONObject data, long timestampMs) {
            this.data = data;
            this.timestampMs = timestampMs;
        }
    }

    public static void handleRateLimitHeaders(int code, String retryAfterHeader, String remainingHeader, long nowMs) {
        long retrySec = 0L;
        if (retryAfterHeader != null && !retryAfterHeader.trim().isEmpty()) {
            try {
                retrySec = Long.parseLong(retryAfterHeader.trim());
            } catch (NumberFormatException ignored) {}
        }
        int remaining = Integer.MAX_VALUE;
        if (remainingHeader != null && !remainingHeader.trim().isEmpty()) {
            try {
                remaining = Integer.parseInt(remainingHeader.trim());
            } catch (NumberFormatException ignored) {}
        }

        if (code == 429) {
            long waitSec = retrySec > 0 ? retrySec : 60L;
            cooldownUntilMs = Math.max(cooldownUntilMs, nowMs + (waitSec * 1000L));
        } else if (remaining <= 2) {
            long waitSec = retrySec > 0 ? retrySec : 15L;
            cooldownUntilMs = Math.max(cooldownUntilMs, nowMs + (waitSec * 1000L));
        }
    }

    public static long getCooldownUntilMs() {
        return cooldownUntilMs;
    }

    public static void resetCooldownForTest() {
        cooldownUntilMs = 0L;
    }

    private static void dispatchPostSuccess(String jsonBody, JSONObject result) {
        List<Callback<JSONObject>> callbacks;
        synchronized (inFlightPost) {
            callbacks = inFlightPost.remove(jsonBody);
        }
        if (callbacks != null) {
            for (Callback<JSONObject> cb : callbacks) {
                try {
                    cb.onSuccess(result);
                } catch (Throwable t) {
                    Log.w(TAG, "Callback onSuccess AniList melempar error", t);
                }
            }
        }
    }

    private static void dispatchPostError(String jsonBody, Throwable error) {
        List<Callback<JSONObject>> callbacks;
        synchronized (inFlightPost) {
            callbacks = inFlightPost.remove(jsonBody);
        }
        if (callbacks != null) {
            for (Callback<JSONObject> cb : callbacks) {
                try {
                    cb.onError(error);
                } catch (Throwable t) {
                    Log.w(TAG, "Callback onError AniList melempar error", t);
                }
            }
        }
    }

    public static String optSafeString(JSONObject obj, String key, String fallback) {
        return AniListResponseParser.optSafeString(obj, key, fallback);
    }

    public static String optSafeString(JSONArray arr, int index, String fallback) {
        return AniListResponseParser.optSafeString(arr, index, fallback);
    }

    public static Anime parseMediaNode(JSONObject m) {
        return AniListResponseParser.parseMediaNode(m);
    }

    public static String getCurrentSeason() {
        int month = Calendar.getInstance().get(Calendar.MONTH);
        if (month >= 0 && month <= 2) return "WINTER";
        if (month >= 3 && month <= 5) return "SPRING";
        if (month >= 6 && month <= 8) return "SUMMER";
        return "FALL";
    }

    private static String toEsSeason(String season) {
        if (season == null) return "";
        if ("WINTER".equalsIgnoreCase(season)) return "INVIERNO";
        if ("SPRING".equalsIgnoreCase(season)) return "PRIMAVERA";
        if ("SUMMER".equalsIgnoreCase(season)) return "VERANO";
        if ("FALL".equalsIgnoreCase(season)) return "OTOÑO";
        return season;
    }

    private static String toJaSeason(String season) {
        if (season == null) return "";
        if ("WINTER".equalsIgnoreCase(season)) return "冬";
        if ("SPRING".equalsIgnoreCase(season)) return "春";
        if ("SUMMER".equalsIgnoreCase(season)) return "夏";
        if ("FALL".equalsIgnoreCase(season)) return "秋";
        return season;
    }

    public static final class EpisodeMeta {
        public final int number;
        public final String title;
        public final String thumbnailUrl;

        public EpisodeMeta(int number, String title, String thumbnailUrl) {
            this.number = number;
            this.title = title != null ? title : "";
            this.thumbnailUrl = thumbnailUrl != null ? thumbnailUrl : "";
        }
    }

    public interface EpisodeMetaCallback {
        void onResult(Map<Integer, EpisodeMeta> metadata);
    }

    private static final ConcurrentHashMap<Integer, Map<Integer, EpisodeMeta>> EPISODE_META_CACHE = new ConcurrentHashMap<>();
    private static final Pattern STREAMING_EP_NUM_PATTERN = Pattern.compile("(?:Episode|Ep\\.?|#)?\\s*(\\d+)", Pattern.CASE_INSENSITIVE);

    /** Mengambil thumbnail & judul episode dari AniList streamingEpisodes dengan fallback otomatis ke AniZip. */
    public static void fetchEpisodeMetadata(int anilistId, EpisodeMetaCallback callback) {
        if (callback == null) return;
        if (anilistId <= 0) {
            callback.onResult(Collections.emptyMap());
            return;
        }
        Map<Integer, EpisodeMeta> cached = EPISODE_META_CACHE.get(anilistId);
        if (cached != null) {
            callback.onResult(cached);
            return;
        }
        String query = String.format(Locale.US,
                "query { Media(id: %d, type: ANIME) { streamingEpisodes { title thumbnail } } }",
                anilistId);
        String jsonBody;
        try {
            jsonBody = new JSONObject().put("query", query).toString();
        } catch (Exception e) {
            fetchAniZipEpisodeMetadata(anilistId, callback);
            return;
        }
        executePostCustom(jsonBody, new Callback<JSONObject>() {
            @Override
            public void onSuccess(JSONObject root) {
                JSONArray arr = null;
                if (root != null) {
                    JSONObject data = root.optJSONObject("data");
                    JSONObject media = data != null ? data.optJSONObject("Media") : null;
                    if (media != null) {
                        arr = media.optJSONArray("streamingEpisodes");
                    }
                }
                Map<Integer, EpisodeMeta> parsed = parseStreamingEpisodesJson(arr);
                if (!parsed.isEmpty()) {
                    EPISODE_META_CACHE.put(anilistId, parsed);
                    callback.onResult(parsed);
                } else {
                    fetchAniZipEpisodeMetadata(anilistId, callback);
                }
            }

            @Override
            public void onError(Throwable t) {
                fetchAniZipEpisodeMetadata(anilistId, callback);
            }
        });
    }

    private static void fetchAniZipEpisodeMetadata(int anilistId, EpisodeMetaCallback callback) {
        Request request = new Request.Builder()
                .url("https://api.ani.zip/mappings?anilist_id=" + anilistId)
                .header("User-Agent", HttpClientProvider.USER_AGENT)
                .build();
        HttpClientProvider.getClient().newCall(request).enqueue(new okhttp3.Callback() {
            @Override
            public void onFailure(okhttp3.Call call, IOException e) {
                callback.onResult(Collections.emptyMap());
            }

            @Override
            public void onResponse(okhttp3.Call call, Response response) throws IOException {
                try (response) {
                    if (!response.isSuccessful() || response.body() == null) {
                        callback.onResult(Collections.emptyMap());
                        return;
                    }
                    JSONObject root = new JSONObject(response.body().string());
                    Map<Integer, EpisodeMeta> parsed = parseAniZipEpisodesJson(root);
                    EPISODE_META_CACHE.put(anilistId, parsed);
                    callback.onResult(parsed);
                } catch (Exception e) {
                    callback.onResult(Collections.emptyMap());
                }
            }
        });
    }

    static Map<Integer, EpisodeMeta> parseStreamingEpisodesJson(JSONArray arr) {
        if (arr == null || arr.length() == 0) return Collections.emptyMap();
        Map<Integer, EpisodeMeta> map = new LinkedHashMap<>();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject item = arr.optJSONObject(i);
            if (item == null) continue;
            String rawTitle = optSafeString(item, "title", "").trim();
            String thumb = optSafeString(item, "thumbnail", "").trim();
            if (thumb.isEmpty()) continue;
            int epNum = -1;
            String cleanTitle = "";
            Matcher m = STREAMING_EP_NUM_PATTERN.matcher(rawTitle);
            if (m.find()) {
                try {
                    epNum = Integer.parseInt(m.group(1));
                } catch (NumberFormatException ignored) {}
                String rest = rawTitle.substring(m.end()).trim();
                if (rest.startsWith("-") || rest.startsWith(":") || rest.startsWith("·")) {
                    rest = rest.substring(1).trim();
                }
                cleanTitle = rest;
            }
            if (epNum > 0 && !map.containsKey(epNum)) {
                map.put(epNum, new EpisodeMeta(epNum, cleanTitle, thumb));
            }
        }
        return map;
    }

    static Map<Integer, EpisodeMeta> parseAniZipEpisodesJson(JSONObject root) {
        if (root == null) return Collections.emptyMap();
        JSONObject episodesObj = root.optJSONObject("episodes");
        if (episodesObj == null) return Collections.emptyMap();
        Map<Integer, EpisodeMeta> map = new LinkedHashMap<>();
        JSONArray names = episodesObj.names();
        if (names == null) return Collections.emptyMap();
        for (int i = 0; i < names.length(); i++) {
            String key = names.optString(i, "").trim();
            int epNum;
            try {
                epNum = Integer.parseInt(key);
            } catch (NumberFormatException e) {
                continue;
            }
            if (epNum <= 0) continue;
            JSONObject epObj = episodesObj.optJSONObject(key);
            if (epObj == null) continue;
            String thumb = optSafeString(epObj, "image", "").trim();
            if (thumb.isEmpty()) continue;
            String title = "";
            JSONObject titleObj = epObj.optJSONObject("title");
            if (titleObj != null) {
                title = optSafeString(titleObj, "en", "").trim();
                if (title.isEmpty()) {
                    title = optSafeString(titleObj, "x-jat", "").trim();
                }
            }
            map.put(epNum, new EpisodeMeta(epNum, title, thumb));
        }
        return map;
    }
}
