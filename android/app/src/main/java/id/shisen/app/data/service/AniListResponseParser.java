package id.shisen.app.data.service;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TimeZone;

import id.shisen.app.data.model.Anime;

/**
 * Parser JSON untuk respons GraphQL AniList menjadi model Anime, jadwal tayang, dan relasi.
 */
public final class AniListResponseParser {

    private AniListResponseParser() {}

    public static String optSafeString(JSONObject obj, String key, String fallback) {
        if (obj == null || !obj.has(key) || obj.isNull(key)) {
            return fallback;
        }
        String val = obj.optString(key, fallback);
        if (val == null || "null".equalsIgnoreCase(val.trim())) {
            return fallback;
        }
        return val.trim();
    }

    public static String optSafeString(JSONArray arr, int index, String fallback) {
        if (arr == null || arr.isNull(index)) {
            return fallback;
        }
        String val = arr.optString(index, fallback);
        if (val == null || "null".equalsIgnoreCase(val.trim())) {
            return fallback;
        }
        return val.trim();
    }

    public static List<Anime> parseMediaArray(JSONObject pageObj) {
        List<Anime> list = new ArrayList<>();
        if (pageObj == null) return list;
        JSONArray mediaArr = pageObj.optJSONArray("media");
        if (mediaArr == null) return list;
        for (int i = 0; i < mediaArr.length(); i++) {
            JSONObject m = mediaArr.optJSONObject(i);
            if (m != null) {
                Anime a = parseMediaNode(m);
                if (a != null) {
                    list.add(a);
                }
            }
        }
        return list;
    }

    static boolean parseAiringSchedulePage(JSONObject root, List<Anime> acc, Set<Integer> seenIds) throws Exception {
        JSONObject pageObj = root.getJSONObject("data").getJSONObject("Page");
        JSONArray arr = pageObj.getJSONArray("airingSchedules");
        SimpleDateFormat sdf = new SimpleDateFormat("HH:mm 'WIB'", Locale.US);
        sdf.setTimeZone(TimeZone.getTimeZone("Asia/Jakarta"));
        for (int i = 0; i < arr.length(); i++) {
            JSONObject item = arr.getJSONObject(i);
            JSONObject media = item.optJSONObject("media");
            if (media == null) continue;
            Anime a = parseMediaNode(media);
            if (a != null && !seenIds.contains(a.id)) {
                seenIds.add(a.id);
                int ep = item.optInt("episode", 0);
                if (ep > 0) a.epsCounter = "Ep " + ep;
                long airingAt = item.optLong("airingAt", 0);
                if (airingAt > 0) {
                    a.airingDay = sdf.format(new Date(airingAt * 1000L));
                }
                acc.add(a);
            }
        }
        JSONObject pi = pageObj.optJSONObject("pageInfo");
        return pi != null && pi.optBoolean("hasNextPage", false);
    }

    public static Anime parseMediaNode(JSONObject m) {
        if (m == null) return null;
        Anime a = new Anime();
        a.id = m.optInt("id", 0);
        a.idMal = m.optInt("idMal", 0);
        a.isAdult = m.optBoolean("isAdult", false);

        JSONObject titleObj = m.optJSONObject("title");
        if (titleObj != null) {
            String eng = optSafeString(titleObj, "english", "");
            String rom = optSafeString(titleObj, "romaji", "");
            String nat = optSafeString(titleObj, "native", "");

            if (!eng.isEmpty()) {
                a.title = eng;
            } else if (!rom.isEmpty()) {
                a.title = rom;
            } else if (!nat.isEmpty()) {
                a.title = nat;
            } else {
                a.title = "Anime";
            }
            a.nativeTitle = nat;
            a.romajiTitle = !rom.isEmpty() ? rom : a.title;
        } else {
            a.title = "Anime";
            a.romajiTitle = "Anime";
        }

        a.slug = a.title.toLowerCase(Locale.US).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
        if (a.slug.isEmpty()) {
            a.slug = "anime-" + a.id;
        }
        if (!AniListClient.isAdultContentEnabled() && (a.title.toLowerCase(Locale.US).contains("hentai")
                || a.romajiTitle.toLowerCase(Locale.US).contains("hentai")
                || a.slug.contains("hentai"))) {
            return null;
        }

        a.banner = optSafeString(m, "bannerImage", "");
        JSONObject coverObj = m.optJSONObject("coverImage");
        if (coverObj != null) {
            a.poster = optSafeString(coverObj, "extraLarge",
                    optSafeString(coverObj, "large",
                            optSafeString(coverObj, "medium", "")));
        }
        if (a.poster == null || a.poster.isEmpty()) {
            a.poster = a.banner;
        }

        int rawScore = m.optInt("averageScore", 0);
        a.score = rawScore > 0 ? (rawScore / 10.0) : 0.0;
        a.popularity = m.optInt("popularity", 0);

        JSONArray synArr = m.optJSONArray("synonyms");
        if (synArr != null) {
            for (int i = 0; i < synArr.length(); i++) {
                String syn = optSafeString(synArr, i, "");
                if (!syn.isEmpty()) a.synonyms.add(syn);
            }
        }

        a.status = optSafeString(m, "status", "");
        a.format = optSafeString(m, "format", "TV");
        a.episodesCount = m.optInt("episodes", 0);
        a.season = optSafeString(m, "season", "");
        a.year = m.optInt("seasonYear", 0);
        a.synopsis = optSafeString(m, "description", "");

        // Next Airing Episode handling
        JSONObject nextEpObj = m.optJSONObject("nextAiringEpisode");
        if (nextEpObj != null) {
            a.nextAiringEpisode = nextEpObj.optInt("episode", 0);
            a.nextAiringTime = nextEpObj.optInt("timeUntilAiring", 0);
            a.airingAt = nextEpObj.optLong("airingAt", 0L);
            if (a.nextAiringEpisode > 1) {
                a.airedEpisodesCount = a.nextAiringEpisode - 1;
            } else if (a.nextAiringEpisode == 1) {
                a.airedEpisodesCount = 0;
            }
        } else if (("FINISHED".equalsIgnoreCase(a.status)
                || "RELEASING".equalsIgnoreCase(a.status)
                || "AIRING".equalsIgnoreCase(a.status)) && a.episodesCount > 0) {
            a.airedEpisodesCount = a.episodesCount;
        }

        boolean isOngoing = "RELEASING".equalsIgnoreCase(a.status) || "AIRING".equalsIgnoreCase(a.status);
        boolean isNotYetAired = "NOT_YET_RELEASED".equalsIgnoreCase(a.status) ||
                (isOngoing && a.nextAiringEpisode == 1 && a.airedEpisodesCount == 0);

        if (isNotYetAired) {
            a.epsCounter = "Belum Tayang";
        } else if (isOngoing) {
            if (a.airedEpisodesCount > 0) {
                if (a.episodesCount > 0) {
                    a.epsCounter = "Ep " + a.airedEpisodesCount + "/" + a.episodesCount;
                } else {
                    a.epsCounter = "Ep " + a.airedEpisodesCount;
                }
            } else {
                a.epsCounter = "Ongoing";
            }
        } else if ("FINISHED".equalsIgnoreCase(a.status)) {
            if (a.episodesCount > 0) {
                a.epsCounter = a.episodesCount + " Ep (Tamat)";
            } else if (a.airedEpisodesCount > 0) {
                a.epsCounter = a.airedEpisodesCount + " Ep (Tamat)";
            } else {
                a.epsCounter = "Tamat";
            }
        } else if (a.episodesCount > 0) {
            a.epsCounter = a.episodesCount + " Ep";
        } else {
            a.epsCounter = a.format != null ? a.format : "TV";
        }

        JSONArray gArr = m.optJSONArray("genres");
        if (gArr != null) {
            for (int i = 0; i < gArr.length(); i++) {
                String g = optSafeString(gArr, i, "");
                if (!AniListClient.isAdultContentEnabled() && "hentai".equalsIgnoreCase(g)) return null;
                if (!g.isEmpty()) {
                    a.genres.add(g);
                }
            }
        }

        JSONObject studiosObj = m.optJSONObject("studios");
        if (studiosObj != null) {
            JSONArray nodes = studiosObj.optJSONArray("nodes");
            if (nodes != null && nodes.length() > 0) {
                JSONObject studioNode = nodes.optJSONObject(0);
                if (studioNode != null) {
                    a.studio = optSafeString(studioNode, "name", "");
                }
            }
        }

        return a;
    }

    public static AniListClient.RelationsResult parseRelationsResponse(JSONObject root, int currentId) {
        AniListClient.RelationsResult result = new AniListClient.RelationsResult();
        if (root == null) return result;
        JSONObject data = root.optJSONObject("data");
        if (data == null) return result;
        JSONObject media = data.optJSONObject("Media");
        if (media == null) return result;

        int targetId = media.optInt("id", currentId);
        Set<Integer> seenIds = new HashSet<>();
        if (targetId > 0) seenIds.add(targetId);
        if (currentId > 0) seenIds.add(currentId);

        JSONObject relationsObj = media.optJSONObject("relations");
        if (relationsObj == null) return result;
        JSONArray edges = relationsObj.optJSONArray("edges");
        if (edges == null) return result;

        List<Anime> rawSeasons = new ArrayList<>();
        List<Anime> rawMovies = new ArrayList<>();

        for (int i = 0; i < edges.length(); i++) {
            JSONObject edge = edges.optJSONObject(i);
            if (edge == null) continue;
            String relType = optSafeString(edge, "relationType", "");
            JSONObject node = edge.optJSONObject("node");
            if (node == null) continue;

            int nid = node.optInt("id", 0);
            if (nid <= 0 || seenIds.contains(nid)) continue;

            String fmt = optSafeString(node, "format", "TV");
            if (!AniListRelationsFetcher.isAnimeFormat(fmt)) continue;

            Anime anime = parseMediaNode(node);
            if (anime == null) continue;

            seenIds.add(nid);
            anime.relationType = relType;
            AniListRelationsFetcher.assignRelationLabelAndAdd(
                    anime, fmt, relType, null, rawSeasons, rawMovies, false);

            // Check 2nd-hop relations under PREQUEL, SEQUEL, PARENT
            if ("PREQUEL".equalsIgnoreCase(relType) || "SEQUEL".equalsIgnoreCase(relType) || "PARENT".equalsIgnoreCase(relType)) {
                JSONObject subRels = node.optJSONObject("relations");
                if (subRels != null) {
                    JSONArray subEdges = subRels.optJSONArray("edges");
                    if (subEdges != null) {
                        for (int j = 0; j < subEdges.length(); j++) {
                            JSONObject subEdge = subEdges.optJSONObject(j);
                            if (subEdge == null) continue;
                            String subRelType = optSafeString(subEdge, "relationType", "");
                            JSONObject subNode = subEdge.optJSONObject("node");
                            if (subNode == null) continue;

                            int snid = subNode.optInt("id", 0);
                            if (snid <= 0 || seenIds.contains(snid)) continue;

                            String sfmt = optSafeString(subNode, "format", "TV");
                            if (!AniListRelationsFetcher.isAnimeFormat(sfmt)) continue;

                            boolean isRelevant = "PREQUEL".equalsIgnoreCase(subRelType) ||
                                    "SEQUEL".equalsIgnoreCase(subRelType) ||
                                    "PARENT".equalsIgnoreCase(subRelType) ||
                                    "ALTERNATIVE".equalsIgnoreCase(subRelType) ||
                                    "MOVIE".equalsIgnoreCase(sfmt);
                            if (!isRelevant) continue;

                            Anime subAnime = parseMediaNode(subNode);
                            if (subAnime == null) continue;

                            seenIds.add(snid);
                            subAnime.relationType = subRelType;
                            AniListRelationsFetcher.assignRelationLabelAndAdd(
                                    subAnime, sfmt, subRelType, relType, rawSeasons, rawMovies, true);
                        }
                    }
                }
            }
        }

        result.seasons.addAll(rawSeasons);
        result.movies.addAll(rawMovies);
        AniListRelationsFetcher.sortRelationsChronologically(result);
        return result;
    }
}
