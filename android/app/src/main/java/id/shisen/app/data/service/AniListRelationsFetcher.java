package id.shisen.app.data.service;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import id.shisen.app.data.model.Anime;

/**
 * Orkestrasi pengambilan relasi franchise anime 2-hop, deduplikasi, dan pengurutan kronologis.
 */
public final class AniListRelationsFetcher {

    private AniListRelationsFetcher() {}

    private static String buildRelationsQuery() {
        return "query ($id: Int, $search: String) { " +
                "  Media(id: $id, search: $search, type: ANIME" + AniListClient.adultFilterClause() + ") { " +
                "    id " +
                "    title { romaji english native } " +
                "    format " +
                "    relations { " +
                "      edges { " +
                "        relationType " +
                "        node { " +
                "          id idMal isAdult title { romaji english native } coverImage { extraLarge large medium } " +
                "          bannerImage averageScore status format episodes season seasonYear " +
                "          description(asHtml: false) genres studios(isMain: true) { nodes { name } } " +
                "          nextAiringEpisode { episode airingAt timeUntilAiring } " +
                "        } " +
                "      } " +
                "    } " +
                "  } " +
                "}";
    }

    public static void getRelations(int animeId, String searchTitle, AniListClient.Callback<AniListClient.RelationsResult> callback) {
        if (animeId <= 0 && (searchTitle == null || searchTitle.trim().isEmpty())) {
            callback.onSuccess(new AniListClient.RelationsResult());
            return;
        }

        try {
            JSONObject variables = new JSONObject();
            if (animeId > 0) {
                variables.put("id", animeId);
            } else {
                variables.put("search", searchTitle.trim());
            }

            JSONObject body = new JSONObject();
            body.put("query", buildRelationsQuery());
            body.put("variables", variables);

            AniListClient.executePostCustom(body.toString(), new AniListClient.Callback<JSONObject>() {
                @Override
                public void onSuccess(JSONObject root) {
                    try {
                        AniListClient.RelationsResult result = AniListResponseParser.parseRelationsResponse(root, animeId);
                        callback.onSuccess(result);

                        // Enrich asinkron dengan traversal franchise hop-2 via GraphQL aliases
                        fetchSecondHopRelations(result, animeId, callback);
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

    private static void fetchSecondHopRelations(
            AniListClient.RelationsResult result,
            int originalAnimeId,
            AniListClient.Callback<AniListClient.RelationsResult> callback) {
        if (result == null) return;
        // Salin list hop-1 agar UI/cache yang menerima hop-1 tidak terkena ConcurrentModificationException
        AniListClient.RelationsResult enriched = new AniListClient.RelationsResult();
        enriched.seasons.addAll(result.seasons);
        enriched.movies.addAll(result.movies);

        List<Integer> candidateIds = new ArrayList<>();
        Set<Integer> existingIds = new HashSet<>();
        if (originalAnimeId > 0) existingIds.add(originalAnimeId);

        for (Anime a : enriched.seasons) {
            existingIds.add(a.id);
            if (("PREQUEL".equalsIgnoreCase(a.relationType) || "SEQUEL".equalsIgnoreCase(a.relationType) || "PARENT".equalsIgnoreCase(a.relationType))
                    && a.id > 0 && !candidateIds.contains(a.id)) {
                candidateIds.add(a.id);
                if (candidateIds.size() >= 3) break;
            }
        }
        for (Anime a : enriched.movies) {
            existingIds.add(a.id);
            if (("PREQUEL".equalsIgnoreCase(a.relationType) || "SEQUEL".equalsIgnoreCase(a.relationType))
                    && a.id > 0 && !candidateIds.contains(a.id)) {
                candidateIds.add(a.id);
                if (candidateIds.size() >= 3) break;
            }
        }

        if (candidateIds.isEmpty()) return;

        try {
            StringBuilder queryBuilder = new StringBuilder("query { ");
            for (int i = 0; i < candidateIds.size(); i++) {
                queryBuilder.append("m").append(i).append(": Media(id: ").append(candidateIds.get(i))
                        .append(", type: ANIME").append(AniListClient.adultFilterClause()).append(") { ")
                        .append("relations { edges { relationType node { ")
                        .append("id idMal isAdult title { romaji english native } coverImage { extraLarge large medium } ")
                        .append("bannerImage averageScore status format episodes season seasonYear ")
                        .append("description(asHtml: false) genres studios(isMain: true) { nodes { name } } ")
                        .append("nextAiringEpisode { episode airingAt timeUntilAiring } ")
                        .append("} } } } ");
            }
            queryBuilder.append("}");

            JSONObject body = new JSONObject();
            body.put("query", queryBuilder.toString());

            AniListClient.executePostCustom(body.toString(), new AniListClient.Callback<JSONObject>() {
                @Override
                public void onSuccess(JSONObject hopRoot) {
                    try {
                        JSONObject data = hopRoot != null ? hopRoot.optJSONObject("data") : null;
                        if (data == null) return;

                        boolean added = false;
                        for (int i = 0; i < candidateIds.size(); i++) {
                            JSONObject mObj = data.optJSONObject("m" + i);
                            if (mObj == null) continue;
                            JSONObject relObj = mObj.optJSONObject("relations");
                            if (relObj == null) continue;
                            JSONArray edges = relObj.optJSONArray("edges");
                            if (edges == null) continue;

                            for (int j = 0; j < edges.length(); j++) {
                                JSONObject edge = edges.optJSONObject(j);
                                if (edge == null) continue;
                                String relType = AniListResponseParser.optSafeString(edge, "relationType", "");
                                JSONObject node = edge.optJSONObject("node");
                                if (node == null) continue;

                                int nid = node.optInt("id", 0);
                                if (nid <= 0 || existingIds.contains(nid)) continue;

                                String fmt = AniListResponseParser.optSafeString(node, "format", "TV");
                                if (!isAnimeFormat(fmt)) continue;

                                boolean isRelevant = "PREQUEL".equalsIgnoreCase(relType) ||
                                        "SEQUEL".equalsIgnoreCase(relType) ||
                                        "PARENT".equalsIgnoreCase(relType) ||
                                        "ALTERNATIVE".equalsIgnoreCase(relType) ||
                                        "MOVIE".equalsIgnoreCase(fmt);
                                if (!isRelevant) continue;

                                Anime subAnime = AniListResponseParser.parseMediaNode(node);
                                if (subAnime == null) continue;

                                existingIds.add(nid);
                                subAnime.relationType = relType;
                                assignRelationLabelAndAdd(
                                        subAnime, fmt, relType, null, enriched.seasons, enriched.movies, true);
                                added = true;
                            }
                        }

                        if (added) {
                            sortRelationsChronologically(enriched);
                            callback.onSuccess(enriched);
                        }
                    } catch (Throwable ignored) {}
                }

                @Override
                public void onError(Throwable t) {
                    // Hop-1 sudah terkirim; abaikan error background hop-2
                }
            });
        } catch (Throwable ignored) {}
    }

    static void assignRelationLabelAndAdd(
            Anime anime,
            String fmt,
            String relType,
            String parentRelType,
            List<Anime> seasonsOut,
            List<Anime> moviesOut,
            boolean isSecondHop) {
        if ("MOVIE".equalsIgnoreCase(fmt)) {
            String moviePart = extractMoviePart(anime.title, anime.romajiTitle);
            if (moviePart != null) {
                anime.relationLabel = moviePart;
            } else if ("PREQUEL".equalsIgnoreCase(relType)) {
                anime.relationLabel = "Prekuel Film";
            } else if ("SEQUEL".equalsIgnoreCase(relType)) {
                anime.relationLabel = "Sekuel Film";
            } else {
                anime.relationLabel = "Movie";
            }
            moviesOut.add(anime);
            return;
        }

        int explicitSeason = extractExplicitSeasonNumber(anime.title, anime.romajiTitle);
        if (explicitSeason > 1) {
            anime.relationLabel = "Season " + explicitSeason;
        } else if (isSecondHop && explicitSeason == 1) {
            anime.relationLabel = "Season 1";
        } else if (parentRelType != null && "PREQUEL".equalsIgnoreCase(relType) && "PREQUEL".equalsIgnoreCase(parentRelType)) {
            anime.relationLabel = "Season 1";
        } else if ("PREQUEL".equalsIgnoreCase(relType)) {
            anime.relationLabel = "Prekuel";
        } else if ("SEQUEL".equalsIgnoreCase(relType)) {
            anime.relationLabel = "Sekuel";
        } else if ("PARENT".equalsIgnoreCase(relType)) {
            anime.relationLabel = "Seri Utama";
        } else if ("SIDE_STORY".equalsIgnoreCase(relType)) {
            anime.relationLabel = "Side Story";
        } else if ("SPIN_OFF".equalsIgnoreCase(relType)) {
            anime.relationLabel = "Spin-Off";
        } else if ("OVA".equalsIgnoreCase(fmt)) {
            anime.relationLabel = "OVA";
        } else if ("SPECIAL".equalsIgnoreCase(fmt)) {
            anime.relationLabel = "Spesial";
        } else {
            anime.relationLabel = "Terkait";
        }
        seasonsOut.add(anime);
    }

    static boolean isAnimeFormat(String fmt) {
        if (fmt == null) return false;
        String f = fmt.toUpperCase(Locale.US);
        return f.equals("TV") || f.equals("TV_SHORT") || f.equals("MOVIE") ||
                f.equals("OVA") || f.equals("ONA") || f.equals("SPECIAL");
    }

    private static int extractExplicitSeasonNumber(String title, String romaji) {
        String[] titles = {title, romaji};
        Pattern p1 = Pattern.compile("(?i)\\b(\\d+)(?:nd|rd|th|st)?\\s*season\\b");
        Pattern p2 = Pattern.compile("(?i)\\bseason\\s*(\\d+)\\b");
        Pattern p3 = Pattern.compile("(?i)\\bpart\\s*(\\d+)\\b");
        Pattern p4 = Pattern.compile("(?i)\\bs(\\d+)\\b");

        for (String t : titles) {
            if (t == null || t.isEmpty()) continue;
            Matcher m = p1.matcher(t);
            if (m.find()) {
                try { return Integer.parseInt(m.group(1)); } catch (Exception ignored) {}
            }
            m = p2.matcher(t);
            if (m.find()) {
                try { return Integer.parseInt(m.group(1)); } catch (Exception ignored) {}
            }
            m = p3.matcher(t);
            if (m.find()) {
                try { return Integer.parseInt(m.group(1)); } catch (Exception ignored) {}
            }
            m = p4.matcher(t);
            if (m.find()) {
                try { return Integer.parseInt(m.group(1)); } catch (Exception ignored) {}
            }
        }
        return 0;
    }

    private static String extractMoviePart(String title, String romaji) {
        String[] titles = {title, romaji};
        Pattern pPart = Pattern.compile("(?i)\\bpart\\s*(\\d+)\\b");
        Pattern pMovie = Pattern.compile("(?i)\\bmovie\\s*(\\d+)\\b");

        for (String t : titles) {
            if (t == null || t.isEmpty()) continue;
            Matcher m = pPart.matcher(t);
            if (m.find()) return "Part " + m.group(1);
            m = pMovie.matcher(t);
            if (m.find()) return "Movie " + m.group(1);
        }
        return null;
    }

    private static int relationRank(String rel) {
        if ("PREQUEL".equalsIgnoreCase(rel)) return 1;
        if ("PARENT".equalsIgnoreCase(rel)) return 2;
        if ("SEQUEL".equalsIgnoreCase(rel)) return 3;
        if ("ALTERNATIVE".equalsIgnoreCase(rel)) return 4;
        if ("SIDE_STORY".equalsIgnoreCase(rel)) return 5;
        if ("SPIN_OFF".equalsIgnoreCase(rel)) return 6;
        return 7;
    }

    public static void sortRelationsChronologically(AniListClient.RelationsResult result) {
        if (result == null) return;
        Comparator<Anime> comparator = new Comparator<Anime>() {
            @Override
            public int compare(Anime a, Anime b) {
                int yA = a.year > 0 ? a.year : 9999;
                int yB = b.year > 0 ? b.year : 9999;
                if (yA != yB) return Integer.compare(yA, yB);
                return Integer.compare(relationRank(a.relationType), relationRank(b.relationType));
            }
        };

        Collections.sort(result.seasons, comparator);
        if (!result.seasons.isEmpty()) {
            Anime first = result.seasons.get(0);
            if ("Prekuel".equals(first.relationLabel) && first.year > 0) {
                first.relationLabel = "Season 1";
            }
        }

        Collections.sort(result.movies, comparator);
    }
}
