package id.shisen.app.data.service;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import id.shisen.app.data.model.Anime;
import id.shisen.app.data.model.Episode;
import id.shisen.app.data.model.StreamSource;
import id.shisen.app.data.model.SubtitleTrack;
import id.shisen.app.util.TitleMatcher;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * Fallback Tier 4 berbasis Internet Archive (guest-only, direct MP4)
 * untuk judul klasik/langka seperti Tekken Chinmi yang absen di aggregator modern.
 */
public class InternetArchiveClient {

    public static final String ARCHIVE_BASE = "https://archive.org";
    private static final Pattern BRACKET_TAG_RE = Pattern.compile("\\[[^\\]]*]|\\([^)]*\\)");
    private static final Pattern YEAR_RE = Pattern.compile("\\b(?:19|20)\\d{2}\\b");
    private static final Pattern EXPLICIT_EP_RE = Pattern.compile("(?i)(?:ep(?:isode)?|e)[\\s._-]*0*(\\d{1,4})\\b");
    private static final Pattern JP_HASH_EP_RE = Pattern.compile("(?:第0*(\\d{1,4})話|#0*(\\d{1,4})(?=[\\s._\\]-]|$))");
    private static final Pattern SEPARATOR_EP_RE = Pattern.compile("(?:^|[\\s._-])0*(\\d{1,4})(?:v\\d+)?(?=[\\s._-]|$)");

    /** Pemetaan kurasi Archive.org Raw Original (audio Jepang) untuk judul yang sering hanya tersedia English Dub. */
    private static final String[][] CURATED_RAW_ARCHIVES = {
            {"tekken chinmi", "1988-chinmi__tv", "SubRoroTekkenChinmi15MASSIUploadTeam"},
            {"iron fist chinmi", "1988-chinmi__tv", "SubRoroTekkenChinmi15MASSIUploadTeam"},
            {"ghost stories", "gakkou-no-kaidan_202306"},
            {"gakkou no kaidan", "gakkou-no-kaidan_202306"},
            {"chousoku spinner", "18-d-chousoku-spinner-super-yo-yo"},
            {"super yoyo", "18-d-chousoku-spinner-super-yo-yo"},
            {"super yo yo", "18-d-chousoku-spinner-super-yo-yo"},
            {"fighting foodons", "bistro-recipe"},
            {"bistro recipe", "bistro-recipe"},
            {"kakutou ryouri densetsu", "bistro-recipe"},
            {"deltora quest", "deltoraquesttoransubs", "deltora-quest-episode-14-english-subbed_202306"},
            {"digimon adventure 02", "digimon-adventure-02-web-dl", "digimon-adventure-02-vol-1-12-2000-2001-japanese-vhs"},
            {"bakugan battle brawlers", "bakugan-japan-dvd-1"},
            {"bakugan", "bakugan-japan-dvd-1"},
            {"tenkai knights", "tenkai_knights_2014_japanese_dub"},
            {"mushrambo", "tv-japan-mushrambo-02-raw-dvd-640x-480-x-264-ac-3"},
            {"shinzo", "tv-japan-mushrambo-02-raw-dvd-640x-480-x-264-ac-3"},
            {"dinosaur king", "kodai-ouja-kyouryuu-king"},
            {"kodai ouja kyouryuu king", "kodai-ouja-kyouryuu-king"},
            {"idaten jump", "r-raws-idaten-jump-20-dvd-640x-480-x-264-10bit-aac-0-fe-1844-e_202110"},
            {"pokemon chronicles", "winx-bloom-1980-pocket-monsters-side-story-raw-480p"},
            {"pocket monsters side story", "winx-bloom-1980-pocket-monsters-side-story-raw-480p"},
            {"advanced generation", "stitchix-pokemon-pocket-monsters-advanced-generation-ag-001-193-raw"},
            {"diamond pearl", "nyaa-199859"},
            {"pocket monsters", "stitchix-pokemon-pocket-monsters-001-276-raw_202107"},
            {"pokemon", "stitchix-pokemon-pocket-monsters-001-276-raw_202107"},
            {"crayon shin chan", "158_20231208", "anime-time-crayon-shin-chan-movie-01-1993", "anime-time-crayon-shin-chan-movie-28-2020"}
    };

    private static final String[][] RAW_SEARCH_ALIASES = {
            {"ghost stories", "Gakkou no Kaidan"},
            {"super yoyo", "Chousoku Spinner"},
            {"super yo yo", "Chousoku Spinner"},
            {"fighting foodons", "Bistro Recipe"},
            {"monster rancher", "Monster Farm"},
            {"dinosaur king", "Kodai Ouja Kyouryuu King"},
            {"zatch bell", "Konjiki no Gash Bell"},
            {"shinzo", "Mushrambo"},
            {"pokemon chronicles", "Pocket Monsters Side Story"},
            {"digimon adventure 02", "Digimon Adventure Zero Two"},
            {"yu gi oh", "Yu-Gi-Oh! Duel Monsters"},
            {"pokemon", "Pocket Monsters"}
    };

    public interface Callback<T> {
        void onSuccess(T result);
        void onError(Throwable t);
    }

    public static void searchAndResolve(Anime anime, Episode episode, Callback<StreamSource> callback) {
        if (anime == null || episode == null) {
            callback.onError(new IllegalArgumentException("Anime atau episode kosong"));
            return;
        }
        HttpClientProvider.execute(() -> {
            try {
                List<String> terms = collectSearchTerms(anime);
                Set<String> identifiers = new LinkedHashSet<>(getCuratedIdentifiersForAnime(anime, episode.number));

                if (!terms.isEmpty() && !(isBakugan2007(anime) && !identifiers.isEmpty())) {
                    StringBuilder q = new StringBuilder("(");
                    for (int i = 0; i < terms.size(); i++) {
                        if (i > 0) q.append(" OR ");
                        q.append("\"").append(terms.get(i).replace("\"", "")).append("\"");
                    }
                    q.append(") AND mediatype:movies");

                    String searchUrl = ARCHIVE_BASE + "/advancedsearch.php?q=" + URLEncoder.encode(q.toString(), "UTF-8")
                            + "&fl[]=identifier,title,description,downloads&sort[]=downloads+desc&rows=8&output=json";
                    try {
                        String searchBody = fetchString(searchUrl);
                        identifiers.addAll(parseCandidateIdentifiers(searchBody, anime));
                    } catch (Exception ignored) {}
                }

                if (identifiers.isEmpty()) {
                    callback.onError(new IOException("Anime tidak ditemukan di Internet Archive"));
                    return;
                }

                for (String ident : identifiers) {
                    try {
                        String metaBody = fetchString(ARCHIVE_BASE + "/metadata/" + URLEncoder.encode(ident, "UTF-8"));
                        StreamSource source = resolveEpisodeFromMetadata(ident, metaBody, episode.number);
                        if (source != null && !source.url.isEmpty()) {
                            if (source.subtitles.isEmpty()) {
                                attachArchiveBundleSubtitles(ident, metaBody, episode.number, source);
                            }
                            callback.onSuccess(source);
                            return;
                        }
                    } catch (Exception ignored) {}
                }
                callback.onError(new IOException("Episode " + episode.number + " tidak ditemukan di Internet Archive"));
            } catch (Throwable t) {
                callback.onError(t);
            }
        });
    }

    public static boolean isBakugan2007(Anime anime) {
        if (anime == null) return false;
        String combined = ((anime.title != null ? anime.title : "") + " "
                + (anime.romajiTitle != null ? anime.romajiTitle : "") + " "
                + (anime.nativeTitle != null ? anime.nativeTitle : "")).toLowerCase(Locale.US);
        if (!combined.contains("bakugan") && !combined.contains("爆丸")) return false;
        return !combined.contains("new vestroia") && !combined.contains("gundalian")
                && !combined.contains("mechtanium") && !combined.contains("battle planet")
                && !combined.contains("geogan") && !combined.contains("armored alliance")
                && !combined.contains("evolutions") && !combined.contains("legends");
    }

    /** True jika sumber aggregator cenderung memutar English Dub padahal koleksi DVD Raw JP lengkap tersedia di Archive.org. */
    public static boolean shouldPreferRawArchiveOverAggregator(Anime anime) {
        return isBakugan2007(anime);
    }

    public static List<String> getCuratedIdentifiersForAnime(Anime anime) {
        return getCuratedIdentifiersForAnime(anime, 1);
    }

    public static List<String> getCuratedIdentifiersForAnime(Anime anime, int episodeNumber) {
        if (anime == null) return Collections.emptyList();
        if (isBakugan2007(anime) && episodeNumber >= 1 && episodeNumber <= 52) {
            int dvdIndex = ((episodeNumber - 1) / 4) + 1;
            return Collections.singletonList("bakugan-japan-dvd-" + dvdIndex);
        }
        String combined = ((anime.title != null ? anime.title : "") + " "
                + (anime.romajiTitle != null ? anime.romajiTitle : "") + " "
                + (anime.nativeTitle != null ? anime.nativeTitle : "")).toLowerCase(Locale.US)
                .replaceAll("[-_:]+", " ").replaceAll("\\s+", " ").trim();
        if (combined.isEmpty()) return Collections.emptyList();

        Set<String> matched = new LinkedHashSet<>();
        boolean isAg = combined.contains("advanced generation");
        boolean isDp = combined.contains("diamond pearl");
        boolean isSide = combined.contains("chronicles") || combined.contains("side story");
        for (String[] entry : CURATED_RAW_ARCHIVES) {
            if ((isAg || isDp || isSide) && ("pocket monsters".equals(entry[0]) || "pokemon".equals(entry[0]))) {
                continue;
            }
            if ("bakugan".equals(entry[0]) || "bakugan battle brawlers".equals(entry[0])) {
                continue;
            }
            if (combined.contains(entry[0])) {
                for (int i = 1; i < entry.length; i++) {
                    matched.add(entry[i]);
                }
            }
        }
        return new ArrayList<>(matched);
    }

    /** Mengembalikan alias judul Jepang/Romaji terkurasi untuk judul anime Barat/dub-heavy. */
    public static List<String> getRawSearchAliases(String raw) {
        if (raw == null || raw.trim().isEmpty()) return Collections.emptyList();
        String norm = raw.toLowerCase(Locale.US).replaceAll("[-_:]+", " ").replaceAll("\\s+", " ").trim();
        Set<String> aliases = new LinkedHashSet<>();
        for (String[] pair : RAW_SEARCH_ALIASES) {
            if (norm.contains(pair[0])) {
                aliases.add(pair[1]);
            }
        }
        return new ArrayList<>(aliases);
    }

    static List<String> collectSearchTerms(Anime anime) {
        Set<String> set = new LinkedHashSet<>();
        addTermWithAliases(set, anime.romajiTitle);
        addTermWithAliases(set, anime.title);
        if (anime.nativeTitle != null && !anime.nativeTitle.trim().isEmpty() && !"null".equalsIgnoreCase(anime.nativeTitle)) {
            set.add(anime.nativeTitle.trim());
        }
        return new ArrayList<>(set);
    }

    private static void addTermWithAliases(Set<String> out, String raw) {
        if (raw == null) return;
        String clean = TitleMatcher.cleanSearchQuery(raw).trim();
        if (!clean.isEmpty() && !"null".equalsIgnoreCase(clean)) {
            out.add(clean);
            out.addAll(getRawSearchAliases(clean));
        }
    }

    /** Urutkan identifier kandidat: prioritaskan rilis Raw/Audio Jepang & tolak berat rilisan Eng/Non-JP Dub. */
    public static List<String> parseCandidateIdentifiers(String searchJson, Anime anime) {
        List<ScoredId> scored = new ArrayList<>();
        try {
            JSONObject root = new JSONObject(searchJson);
            JSONObject resp = root.optJSONObject("response");
            JSONArray docs = resp != null ? resp.optJSONArray("docs") : null;
            if (docs == null) return Collections.emptyList();

            String primary = anime != null ? anime.getDisplayTitle("") : "";
            String secondary = anime != null ? anime.getSecondaryEnglishTitle() : "";
            for (int i = 0; i < docs.length(); i++) {
                JSONObject doc = docs.optJSONObject(i);
                if (doc == null) continue;
                String ident = doc.optString("identifier", "").trim();
                String title = doc.optString("title", "").trim();
                String desc = doc.optString("description", "");
                if (ident.isEmpty()) continue;

                Anime cand = new Anime();
                cand.title = title;
                cand.romajiTitle = title;
                String combined = title + " " + ident + " " + desc;
                int match = anime != null ? TitleMatcher.matchScore(anime, cand, primary, secondary) : 50;
                if (match < 40 && !containsAnyTerm(combined, anime)) {
                    continue;
                }

                String low = combined.toLowerCase(Locale.US);
                int pref = match * 10;
                if (low.contains("japanese audio") || low.contains("jp audio") || low.contains("japanese raw")) pref += 75;
                else if (low.contains("japanese")) pref += 55;
                if (low.contains("[raw]") || low.matches(".*\\braw\\b.*")) pref += 45;
                if (low.contains("undub")) pref += 45;
                if (low.contains("subbed") || low.contains("w/subs") || low.contains("dual audio")) pref += 25;

                // Penalti berat untuk rilisan dubbing Inggris / bahasa lain agar audio Jepang asli selalu didahulukan
                if (low.contains("english dub") || low.contains("eng dub") || low.contains("english language series")
                        || low.contains("4kids") || low.contains("southeast english") || low.contains("dubbing")
                        || low.contains("cartoon network") || low.contains("nelvana")
                        || low.contains("bakuganbattlebrawlerss1e51") || low.contains("norsk tale")
                        || low.contains("arabic dub") || low.contains("cantonese dub")
                        || low.contains("german dub") || low.contains("spanish dub") || low.contains("valencian dub")
                        || low.matches(".*\\bdubbed\\b.*")) {
                    pref -= 250;
                }
                if (low.contains("sub-roro") || low.contains("arabic") || low.contains("kor")) pref -= 30;
                scored.add(new ScoredId(ident, pref));
            }
        } catch (Exception ignored) {}

        Collections.sort(scored, (a, b) -> Integer.compare(b.score, a.score));
        List<String> out = new ArrayList<>(scored.size());
        for (ScoredId s : scored) out.add(s.id);
        return out;
    }

    private static boolean containsAnyTerm(String hay, Anime anime) {
        if (anime == null || hay == null) return false;
        String rawLow = hay.toLowerCase(Locale.US);
        String normHay = TitleMatcher.normalize(hay);
        for (String term : collectSearchTerms(anime)) {
            if (!term.isEmpty() && rawLow.contains(term.toLowerCase(Locale.US))) {
                return true;
            }
            String normTerm = TitleMatcher.normalize(term);
            if (!normTerm.isEmpty() && normHay.contains(normTerm)) return true;
        }
        return false;
    }

    /** Ekstrak URL MP4/MKV episode target & subtitle pendamping dari respons metadata Archive.org. */
    public static StreamSource resolveEpisodeFromMetadata(String identifier, String metadataJson, int targetEp) {
        if (identifier == null || identifier.isEmpty() || metadataJson == null || metadataJson.isEmpty()) return null;
        try {
            JSONObject root = new JSONObject(metadataJson);
            JSONArray files = root.optJSONArray("files");
            if (files == null) return null;

            String bestVideoName = null;
            int bestVideoScore = Integer.MIN_VALUE;
            List<String> subFiles = new ArrayList<>();

            // Pola khusus volume R2J bakugan-japan-dvd-1..13 (4 episode per DVD pada track 2..5 berdurasi ~23m)
            if (identifier.startsWith("bakugan-japan-dvd-") && targetEp >= 1 && targetEp <= 52) {
                int targetTrack = ((targetEp - 1) % 4) + 2;
                String trackSuffix = ")" + targetTrack + ".mp4";
                List<String> epLengthMp4s = new ArrayList<>();
                for (int i = 0; i < files.length(); i++) {
                    JSONObject f = files.optJSONObject(i);
                    if (f == null) continue;
                    String name = f.optString("name", "");
                    if (name.isEmpty() || name.contains(".thumbs/")) continue;
                    String low = name.toLowerCase(Locale.US);
                    if (low.endsWith(".srt") || low.endsWith(".vtt") || low.endsWith(".ass")) {
                        subFiles.add(name);
                        continue;
                    }
                    if (!low.endsWith(".mp4")) continue;
                    if (low.endsWith(trackSuffix)) {
                        bestVideoName = name;
                        break;
                    }
                    try {
                        double len = Double.parseDouble(f.optString("length", "0"));
                        if (len >= 1200.0 && len <= 1650.0) {
                            epLengthMp4s.add(name);
                        }
                    } catch (NumberFormatException ignored) {}
                }
                if (bestVideoName == null && !epLengthMp4s.isEmpty()) {
                    Collections.sort(epLengthMp4s);
                    int localIdx = (targetEp - 1) % 4;
                    if (localIdx < epLengthMp4s.size()) {
                        bestVideoName = epLengthMp4s.get(localIdx);
                    }
                }
            }

            if (bestVideoName == null) {
                for (int i = 0; i < files.length(); i++) {
                    JSONObject f = files.optJSONObject(i);
                    if (f == null) continue;
                    String name = f.optString("name", "");
                    if (name.isEmpty() || name.contains(".thumbs/")) continue;
                    String low = name.toLowerCase(Locale.US);

                    if (low.endsWith(".srt") || low.endsWith(".vtt") || low.endsWith(".ass")) {
                        int subEp = extractEpisodeNumber(name);
                        if (subEp == targetEp || (targetEp == 1 && subEp <= 0)) {
                            subFiles.add(name);
                        }
                        continue;
                    }

                    boolean isMp4 = low.endsWith(".mp4");
                    boolean isMkv = low.endsWith(".mkv");
                    if (!isMp4 && !isMkv) continue;

                    int epNum = extractEpisodeNumber(name);
                    if (epNum != targetEp) continue;

                    int score = isMp4 ? 100 : 50;
                    if (isMp4 && low.endsWith(".ia.mp4")) score -= 5;
                    if ("original".equalsIgnoreCase(f.optString("source", ""))) score += 20;
                    if (score > bestVideoScore) {
                        bestVideoScore = score;
                        bestVideoName = name;
                    }
                }
            }

            if (bestVideoName == null) return null;
            String videoUrl = buildDownloadUrl(identifier, bestVideoName);
            String qualityLabel = identifier.startsWith("bakugan-japan-dvd-") ? "DVD" : "SD";
            StreamSource source = new StreamSource(videoUrl, qualityLabel, "Internet Archive (" + identifier + ")", false);
            source.provider = "archive";
            source.audioType = "raw";
            for (String subName : subFiles) {
                String subUrl = buildDownloadUrl(identifier, subName);
                String lang = SubtitleTrack.inferLanguage(subName, "");
                if ("id".equals(lang) || "en".equals(lang) || "ja".equals(lang)) {
                    source.subtitles.add(new SubtitleTrack(subUrl, lang, subName, false, ARCHIVE_BASE + "/"));
                }
            }
            return source;
        } catch (Exception e) {
            return null;
        }
    }

    /** Ekstrak daftar subtitle dari arsip .rar/.zip via Archive.org View Archive (/download/{id}/{archive}/). */
    private static void attachArchiveBundleSubtitles(String identifier, String metadataJson, int targetEp, StreamSource target) {
        try {
            JSONObject root = new JSONObject(metadataJson);
            JSONArray files = root.optJSONArray("files");
            if (files == null) return;
            for (int i = 0; i < files.length(); i++) {
                JSONObject f = files.optJSONObject(i);
                if (f == null) continue;
                String name = f.optString("name", "");
                String low = name.toLowerCase(Locale.US);
                if (!low.endsWith(".rar") && !low.endsWith(".zip")) continue;
                String dirUrl = buildDownloadUrl(identifier, name) + "/";
                try {
                    String html = fetchString(dirUrl);
                    List<SubtitleTrack> found = parseViewArchiveHtml(html, name, targetEp);
                    if (!found.isEmpty()) {
                        target.subtitles.addAll(found);
                        return;
                    }
                } catch (Exception ignored) {}
            }
        } catch (Exception ignored) {}
    }

    /** Parser murni HTML Archive.org View Archive untuk menemukan berkas .srt/.ass/.vtt episode target. */
    public static List<SubtitleTrack> parseViewArchiveHtml(String html, String archiveName, int targetEp) {
        List<SubtitleTrack> tracks = new ArrayList<>();
        if (html == null || html.isEmpty()) return tracks;
        org.jsoup.nodes.Document doc = org.jsoup.Jsoup.parse(html);
        for (org.jsoup.nodes.Element a : doc.select("a[href]")) {
            String href = a.attr("href").trim();
            String label = a.text().trim();
            String check = (label + " " + href).toLowerCase(Locale.US);
            if (!check.contains(".srt") && !check.contains(".ass") && !check.contains(".vtt")) continue;

            int epNum = extractEpisodeNumber(label.isEmpty() ? href : label);
            if (epNum != targetEp && !(targetEp == 1 && epNum == 0)) continue;

            String fullUrl = href;
            if (fullUrl.startsWith("//")) {
                fullUrl = "https:" + fullUrl;
            } else if (fullUrl.startsWith("/")) {
                fullUrl = ARCHIVE_BASE + fullUrl;
            } else if (!fullUrl.startsWith("http")) {
                continue;
            }
            String displayName = !label.isEmpty() ? label : href;
            int slash = displayName.lastIndexOf('/');
            if (slash >= 0) displayName = displayName.substring(slash + 1);
            String lang = SubtitleTrack.inferLanguage((archiveName != null ? archiveName : "") + " " + displayName, "");
            if (!"id".equals(lang) && !"en".equals(lang) && !"ja".equals(lang)) continue;
            String prefix = "ja".equals(lang) ? "[JA] " : "id".equals(lang) ? "[ID] " : "[EN] ";
            tracks.add(new SubtitleTrack(fullUrl, lang, prefix + displayName, false, ARCHIVE_BASE + "/"));
        }
        return tracks;
    }

    /** Ekstrak nomor episode dari nama berkas Archive.org sambil mengabaikan tag CRC/codec/tahun. */
    public static int extractEpisodeNumber(String filename) {
        if (filename == null || filename.isEmpty()) return 0;
        String base = filename;
        int slash = base.lastIndexOf('/');
        if (slash >= 0) base = base.substring(slash + 1);
        int dot = base.lastIndexOf('.');
        if (dot > 0) base = base.substring(0, dot);

        // Cek nomor episode di dalam kurung kotak terlebih dahulu (mis. [01], [Tekken_Chinmi][01])
        Matcher bracketNum = Pattern.compile("\\[0*(\\d{1,3})]").matcher(base);
        while (bracketNum.find()) {
            try {
                int n = Integer.parseInt(bracketNum.group(1));
                if (n > 0 && n < 1900) return n;
            } catch (NumberFormatException ignored) {}
        }

        String cleaned = BRACKET_TAG_RE.matcher(base).replaceAll(" ");
        cleaned = YEAR_RE.matcher(cleaned).replaceAll(" ");

        Matcher mExp = EXPLICIT_EP_RE.matcher(cleaned);
        if (mExp.find()) {
            try { return Integer.parseInt(mExp.group(1)); } catch (NumberFormatException ignored) {}
        }

        Matcher mJpHash = JP_HASH_EP_RE.matcher(cleaned);
        if (mJpHash.find()) {
            String g = mJpHash.group(1) != null ? mJpHash.group(1) : mJpHash.group(2);
            if (g != null) {
                try {
                    int val = Integer.parseInt(g);
                    if (val > 0 && val < 1900) return val;
                } catch (NumberFormatException ignored) {}
            }
        }

        Matcher mSep = SEPARATOR_EP_RE.matcher(cleaned);
        int lastNum = 0;
        while (mSep.find()) {
            try {
                int val = Integer.parseInt(mSep.group(1));
                if (val > 0 && val < 1900) lastNum = val;
            } catch (NumberFormatException ignored) {}
        }
        return lastNum;
    }

    static String buildDownloadUrl(String identifier, String filePath) {
        String[] parts = filePath.split("/");
        StringBuilder sb = new StringBuilder(ARCHIVE_BASE).append("/download/").append(identifier);
        for (String p : parts) {
            try {
                sb.append("/").append(URLEncoder.encode(p, "UTF-8").replace("+", "%20"));
            } catch (Exception e) {
                sb.append("/").append(p);
            }
        }
        return sb.toString();
    }

    private static String fetchString(String url) throws IOException {
        OkHttpClient client = HttpClientProvider.getClient();
        Request req = new Request.Builder()
                .url(url)
                .header("User-Agent", HttpClientProvider.USER_AGENT)
                .build();
        try (Response resp = client.newCall(req).execute()) {
            if (!resp.isSuccessful() || resp.body() == null) {
                throw new IOException("Archive HTTP " + resp.code());
            }
            return resp.body().string();
        }
    }

    private static final class ScoredId {
        final String id;
        final int score;
        ScoredId(String id, int score) {
            this.id = id;
            this.score = score;
        }
    }
}
