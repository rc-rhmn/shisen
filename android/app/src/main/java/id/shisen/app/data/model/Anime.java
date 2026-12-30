package id.shisen.app.data.model;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

public class Anime implements Serializable {
    public int id;
    public int idMal = 0;
    public int anilistId = 0;
    public String slug = "";
    public String title = "";
    public String romajiTitle = "";
    public String nativeTitle = "";
    public String poster = "";
    public String banner = "";
    public double score = 0.0;
    public String status = "";
    public String format = "TV";
    public int episodesCount = 0;
    public int airedEpisodesCount = 0;
    public int nextAiringEpisode = 0;
    public int nextAiringTime = 0;
    public long airingAt = 0L; // UNIX epoch timestamp dalam detik rilis episode berikutnya
    public String airingDay = "";
    public String epsCounter = "";
    public String season = "";
    public int year = 0;
    public String synopsis = "";
    public List<String> genres = new ArrayList<>();
    public List<String> synonyms = new ArrayList<>();
    public int popularity = 0;
    public String studio = "";
    public boolean isAdult = false;
    public boolean isFavorite = false;
    /** Penanda in-app: ada episode terbaru yang belum ditonton (hanya diisi di tab Favorit). */
    public boolean isNewEpisode = false;
    public int lastPlayedEp = 0;
    public long lastPlayedProgressMs = 0;
    public String lastPlayedAt = "";
    /** Durasi episode terakhir yang ditonton (ms), untuk bar progres "Lanjut Tonton". */
    public long lastPlayedDurationMs = 0;
    /** Item penanda baris horizontal "Lanjut Tonton" di home; isinya ada di {@link #rowItems}. */
    public boolean isContinueRow = false;
    /** Item penanda baris horizontal "Episode Baru" di home; isinya ada di {@link #rowItems}. */
    public boolean isEpisodeRow = false;
    public transient List<Anime> rowItems = null;

    // Dual-Lane Header & Long-Running support
    public boolean isHeader = false;
    public String headerType = "";
    public String headerTitle = "";
    public String headerSubtitle = "";
    public boolean isLongRunning = false;

    // Franchise Relations support (Seasons & Movies)
    public String relationType = "";
    public String relationLabel = "";

    private transient String cachedPlainSynopsis = null;

    public Anime() {}

    /** Judul utama untuk UI: prioritaskan Romaji, lalu fallback ke title/default. */
    public String getDisplayTitle() {
        return getDisplayTitle("Anime");
    }

    public String getDisplayTitle(String fallback) {
        if (romajiTitle != null && !romajiTitle.trim().isEmpty() && !"null".equalsIgnoreCase(romajiTitle.trim())) {
            return romajiTitle.trim();
        }
        if (title != null && !title.trim().isEmpty() && !"null".equalsIgnoreCase(title.trim())) {
            return title.trim();
        }
        return fallback != null ? fallback : "Anime";
    }

    /** Subjudul English bila berbeda dari judul Romaji utama. */
    public String getSecondaryEnglishTitle() {
        String primary = getDisplayTitle("");
        if (title != null && !title.trim().isEmpty() && !"null".equalsIgnoreCase(title.trim())
                && !title.trim().equalsIgnoreCase(primary)) {
            return title.trim();
        }
        return "";
    }

    public static Anime createHeader(String title, String subtitle) {
        Anime a = new Anime();
        a.isHeader = true;
        a.headerTitle = title;
        a.headerSubtitle = subtitle;
        a.title = title;
        a.slug = "header_" + (title != null ? title.hashCode() : 0);
        return a;
    }

    public static Anime createContinueRow(String title, String subtitle, List<Anime> items) {
        Anime a = new Anime();
        a.isContinueRow = true;
        a.headerTitle = title;
        a.headerSubtitle = subtitle;
        a.title = title;
        a.slug = "continue_row";
        a.rowItems = items != null ? new ArrayList<>(items) : new ArrayList<>();
        return a;
    }

    public static Anime createEpisodeRow(String title, String subtitle, List<Anime> items) {
        Anime a = new Anime();
        a.isEpisodeRow = true;
        a.headerTitle = title;
        a.headerSubtitle = subtitle;
        a.title = title;
        a.slug = "episode_row";
        a.rowItems = items != null ? new ArrayList<>(items) : new ArrayList<>();
        return a;
    }

    public static Anime createLaneHeader(String type, String season, int year, String fallbackTitle, String fallbackTag) {
        Anime a = new Anime();
        a.isHeader = true;
        a.headerType = type != null ? type : "";
        a.season = season != null ? season : "";
        a.year = year;
        a.headerTitle = fallbackTitle != null ? fallbackTitle : "";
        a.headerSubtitle = fallbackTag != null ? fallbackTag : "";
        a.title = a.headerTitle;
        a.slug = "header_" + a.headerType + "_" + (a.headerTitle.hashCode());
        return a;
    }

    private static String safeStr(JSONObject json, String key, String fallback) {
        if (json == null || !json.has(key) || json.isNull(key)) return fallback;
        String s = json.optString(key, fallback);
        if (s == null || "null".equalsIgnoreCase(s.trim())) return fallback;
        return s.trim();
    }

    public static Anime fromJson(JSONObject json) {
        Anime a = new Anime();
        if (json == null) return a;
        a.id = json.optInt("id", 0);
        a.idMal = json.optInt("id_mal", 0);
        a.anilistId = json.optInt("anilist_id", a.id);
        a.slug = safeStr(json, "slug", safeStr(json, "id", ""));
        a.title = safeStr(json, "title", "Anime");
        a.romajiTitle = safeStr(json, "romaji_title", a.title);
        a.nativeTitle = safeStr(json, "native_title", "");
        a.poster = safeStr(json, "poster", "");
        a.banner = safeStr(json, "banner", "");
        a.score = json.optDouble("score", 0.0);
        a.status = safeStr(json, "status", "");
        a.format = safeStr(json, "type", safeStr(json, "format", "TV"));
        a.episodesCount = json.optInt("eps", json.optInt("episodes", 0));
        a.airedEpisodesCount = json.optInt("aired_eps", 0);
        a.nextAiringEpisode = json.optInt("next_ep", 0);
        a.nextAiringTime = json.optInt("time_until_airing", 0);
        a.airingAt = json.optLong("airing_at", 0L);
        a.airingDay = safeStr(json, "airing_day", "");
        a.epsCounter = safeStr(json, "eps_counter", "");
        a.season = safeStr(json, "season", "");
        a.year = json.optInt("year", 0);
        a.synopsis = safeStr(json, "synopsis", "");
        a.studio = safeStr(json, "studio", "");
        a.relationType = safeStr(json, "relation_type", "");
        a.relationLabel = safeStr(json, "relation_label", "");
        a.isHeader = json.optBoolean("is_header", false);
        a.headerType = safeStr(json, "header_type", "");
        a.headerTitle = safeStr(json, "header_title", "");
        a.headerSubtitle = safeStr(json, "header_subtitle", "");
        a.isLongRunning = json.optBoolean("is_long_running", false);
        a.isAdult = json.optBoolean("is_adult", false);
        a.popularity = json.optInt("popularity", 0);

        JSONArray synArr = json.optJSONArray("synonyms");
        if (synArr != null) {
            for (int i = 0; i < synArr.length(); i++) {
                String s = synArr.optString(i, "");
                if (s != null && !s.isEmpty() && !"null".equalsIgnoreCase(s)) {
                    a.synonyms.add(s.trim());
                }
            }
        }
        
        JSONArray gArr = json.optJSONArray("genres");
        if (gArr != null) {
            for (int i = 0; i < gArr.length(); i++) {
                String g = gArr.optString(i, "");
                if (g != null && !g.isEmpty() && !"null".equalsIgnoreCase(g)) {
                    a.genres.add(g.trim());
                }
            }
        }
        return a;
    }

    public JSONObject toJson() {
        JSONObject json = new JSONObject();
        try {
            json.put("id", id);
            json.put("id_mal", idMal);
            json.put("anilist_id", anilistId > 0 ? anilistId : id);
            json.put("slug", slug);
            json.put("title", title);
            json.put("romaji_title", romajiTitle);
            json.put("native_title", nativeTitle);
            json.put("poster", poster);
            json.put("banner", banner);
            json.put("score", score);
            json.put("status", status);
            json.put("type", format);
            json.put("eps", episodesCount);
            json.put("aired_eps", airedEpisodesCount);
            json.put("next_ep", nextAiringEpisode);
            json.put("time_until_airing", nextAiringTime);
            json.put("airing_at", airingAt);
            json.put("airing_day", airingDay);
            json.put("eps_counter", epsCounter);
            json.put("season", season);
            json.put("year", year);
            json.put("synopsis", synopsis);
            json.put("studio", studio);
            json.put("relation_type", relationType);
            json.put("relation_label", relationLabel);
            json.put("is_header", isHeader);
            json.put("header_type", headerType);
            json.put("header_title", headerTitle);
            json.put("header_subtitle", headerSubtitle);
            json.put("is_long_running", isLongRunning);
            json.put("is_adult", isAdult);
            json.put("popularity", popularity);
            JSONArray synArr = new JSONArray();
            for (String s : synonyms) {
                synArr.put(s);
            }
            json.put("synonyms", synArr);
            JSONArray gArr = new JSONArray();
            for (String g : genres) {
                gArr.put(g);
            }
            json.put("genres", gArr);
        } catch (Exception ignored) {}
        return json;
    }

    /**
     * Melengkapi field metadata yang kosong dari objek sumber (misal untuk item Favorit/Riwayat).
     */
    public void mergeMetadataFrom(Anime src) {
        if (src == null || src == this) return;
        if (this.id <= 0 && src.id > 0) this.id = src.id;
        if (this.anilistId <= 0 && src.anilistId > 0) this.anilistId = src.anilistId;
        if (this.idMal <= 0 && src.idMal > 0) this.idMal = src.idMal;
        if ((this.romajiTitle == null || this.romajiTitle.isEmpty()) && src.romajiTitle != null) this.romajiTitle = src.romajiTitle;
        if ((this.nativeTitle == null || this.nativeTitle.isEmpty()) && src.nativeTitle != null) this.nativeTitle = src.nativeTitle;
        if ((this.poster == null || this.poster.isEmpty()) && src.poster != null) this.poster = src.poster;
        if ((this.banner == null || this.banner.isEmpty()) && src.banner != null) this.banner = src.banner;
        if (this.score <= 0.0 && src.score > 0.0) this.score = src.score;
        if ((this.status == null || this.status.isEmpty()) && src.status != null) this.status = src.status;
        if ((this.format == null || this.format.isEmpty()) && src.format != null) this.format = src.format;
        if (this.episodesCount <= 0 && src.episodesCount > 0) this.episodesCount = src.episodesCount;
        if (src.airedEpisodesCount > this.airedEpisodesCount) this.airedEpisodesCount = src.airedEpisodesCount;
        if (this.nextAiringEpisode <= 0 && src.nextAiringEpisode > 0) this.nextAiringEpisode = src.nextAiringEpisode;
        if (this.airingAt <= 0L && src.airingAt > 0L) {
            this.airingAt = src.airingAt;
            this.nextAiringTime = src.nextAiringTime;
        }
        if ((this.epsCounter == null || this.epsCounter.isEmpty() || "-".equals(this.epsCounter)) && src.epsCounter != null && !src.epsCounter.isEmpty()) {
            this.epsCounter = src.epsCounter;
        }
        if ((this.season == null || this.season.isEmpty()) && src.season != null) this.season = src.season;
        if (this.year <= 0 && src.year > 0) this.year = src.year;
        if ((this.synopsis == null || this.synopsis.isEmpty()) && src.synopsis != null) {
            this.synopsis = src.synopsis;
            this.cachedPlainSynopsis = null;
        }
        if ((this.studio == null || this.studio.isEmpty()) && src.studio != null) this.studio = src.studio;
        if (src.isAdult) this.isAdult = true;
        if (src.popularity > this.popularity) this.popularity = src.popularity;
        if ((this.synonyms == null || this.synonyms.isEmpty()) && src.synonyms != null && !src.synonyms.isEmpty()) {
            this.synonyms = new ArrayList<>(src.synonyms);
        }
        if ((this.genres == null || this.genres.isEmpty()) && src.genres != null && !src.genres.isEmpty()) {
            this.genres = new ArrayList<>(src.genres);
        }
    }

    private static boolean rowItemsEquivalent(List<Anime> a, List<Anime> b) {
        if (a == b) return true;
        if (a == null || b == null || a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) {
            Anime x = a.get(i);
            Anime y = b.get(i);
            if (x == y) continue;
            if (x == null || y == null || !x.isVisuallyEquivalent(y)
                    || x.lastPlayedEp != y.lastPlayedEp
                    || x.lastPlayedProgressMs != y.lastPlayedProgressMs
                    || x.lastPlayedDurationMs != y.lastPlayedDurationMs
                    || !java.util.Objects.equals(x.banner, y.banner)) {
                return false;
            }
        }
        return true;
    }

    /** Mengembalikan sinopsis bersih bebas tag HTML dan di-cache agar scroll Editorial bebas stutter. */
    public String getPlainSynopsis() {
        if (cachedPlainSynopsis != null) return cachedPlainSynopsis;
        if (synopsis == null || synopsis.isEmpty() || "null".equalsIgnoreCase(synopsis)) {
            cachedPlainSynopsis = "";
            return "";
        }
        String clean = stripHtmlFast(synopsis);
        cachedPlainSynopsis = clean;
        return clean;
    }

    public static String stripHtmlFast(String raw) {
        if (raw == null || raw.isEmpty()) return "";
        StringBuilder sb = new StringBuilder(raw.length());
        boolean inTag = false;
        boolean lastWasSpace = true;
        int n = raw.length();
        for (int i = 0; i < n; i++) {
            char c = raw.charAt(i);
            if (c == '<') {
                inTag = true;
                if (!lastWasSpace) {
                    sb.append(' ');
                    lastWasSpace = true;
                }
                continue;
            }
            if (inTag) {
                if (c == '>') inTag = false;
                continue;
            }
            if (c == '&') {
                int semi = raw.indexOf(';', i + 1);
                if (semi > i && semi - i <= 8) {
                    String ent = raw.substring(i + 1, semi);
                    char mapped = decodeCommonHtmlEntity(ent);
                    if (mapped != 0) {
                        if (mapped == ' ') {
                            if (!lastWasSpace) {
                                sb.append(' ');
                                lastWasSpace = true;
                            }
                        } else {
                            sb.append(mapped);
                            lastWasSpace = false;
                        }
                        i = semi;
                        continue;
                    }
                }
            }
            if (c == '\n' || c == '\r' || c == '\t' || c == ' ') {
                if (!lastWasSpace) {
                    sb.append(' ');
                    lastWasSpace = true;
                }
            } else {
                sb.append(c);
                lastWasSpace = false;
            }
        }
        int end = sb.length();
        while (end > 0 && sb.charAt(end - 1) == ' ') end--;
        return sb.substring(0, end);
    }

    private static char decodeCommonHtmlEntity(String ent) {
        if ("amp".equals(ent)) return '&';
        if ("quot".equals(ent)) return '"';
        if ("#39".equals(ent) || "apos".equals(ent) || "#039".equals(ent) || "rsquo".equals(ent) || "lsquo".equals(ent)) return '\'';
        if ("lt".equals(ent)) return '<';
        if ("gt".equals(ent)) return '>';
        if ("nbsp".equals(ent)) return ' ';
        if ("mdash".equals(ent) || "ndash".equals(ent)) return '-';
        return 0;
    }

    /**
     * Membandingkan apakah dua objek Anime memiliki representasi visual yang sama persis
     * untuk mencegah rebind/flicker yang tidak perlu di RecyclerView Adapter.
     */
    public boolean isVisuallyEquivalent(Anime o) {
        if (o == null) return false;
        if (this == o) return true;
        return this.id == o.id &&
                Double.compare(this.score, o.score) == 0 &&
                this.airedEpisodesCount == o.airedEpisodesCount &&
                this.nextAiringEpisode == o.nextAiringEpisode &&
                this.isHeader == o.isHeader &&
                this.isLongRunning == o.isLongRunning &&
                this.isNewEpisode == o.isNewEpisode &&
                this.isContinueRow == o.isContinueRow &&
                this.isEpisodeRow == o.isEpisodeRow &&
                rowItemsEquivalent(this.rowItems, o.rowItems) &&
                java.util.Objects.equals(this.slug, o.slug) &&
                java.util.Objects.equals(this.title, o.title) &&
                java.util.Objects.equals(this.poster, o.poster) &&
                java.util.Objects.equals(this.status, o.status) &&
                java.util.Objects.equals(this.epsCounter, o.epsCounter) &&
                java.util.Objects.equals(this.airingDay, o.airingDay) &&
                java.util.Objects.equals(this.headerTitle, o.headerTitle) &&
                java.util.Objects.equals(this.headerSubtitle, o.headerSubtitle);
    }
}
