package id.shisen.app.data.subtitle;

import android.content.Context;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Helper pencarian dan fallback subtitle eksternal (AnimeTosho, OpenSubtitles, Kitsunekko)
 * serta orkestrasi Smart Merge + gap-fill GTX untuk SubtitleManager.
 */
final class ExternalSubtitleSearchHelper {

    interface ExternalSubCallback {
        void onResult(List<SubtitleCue> cues, String label, String syntheticUrl, String lang);
    }

    private ExternalSubtitleSearchHelper() {}

    static boolean isSaneDialogueSubtitle(List<SubtitleCue> cues, boolean isMovie) {
        if (cues == null || cues.isEmpty()) return false;
        return isMovie || cues.size() >= 12;
    }

    /**
     * Pencarian Tier 1 AnimeTosho -> fallback OpenSubtitles -> fallback GTX dengan Smart Merge.
     */
    static void searchAnimeToshoAndMerge(SubtitleManager manager,
                                         List<SubtitleCue> finalSrcCues,
                                         String title,
                                         int episode,
                                         String sourceUrl,
                                         String sourceLang,
                                         int loadId,
                                         boolean forceRefresh) {
        AnimeToshoClient.searchAsync(title, episode, manager.isMovieContext(), false, new AnimeToshoClient.SearchCallback() {
            @Override
            public void onSuccess(List<AnimeToshoClient.SubtitleSearchResult> results) {
                if (!manager.isLoadCurrent(loadId)) return;
                if (results != null && !results.isEmpty()) {
                    tryAnimeToshoCandidate(manager, results, 0, finalSrcCues, title, episode, sourceUrl, sourceLang, loadId, forceRefresh);
                } else {
                    runOpenSubtitlesFallback(manager, finalSrcCues, title, episode, sourceUrl, sourceLang, loadId, forceRefresh);
                }
            }

            @Override
            public void onError(String error) {
                if (!manager.isLoadCurrent(loadId)) return;
                runOpenSubtitlesFallback(manager, finalSrcCues, title, episode, sourceUrl, sourceLang, loadId, forceRefresh);
            }
        });
    }

    private static void tryAnimeToshoCandidate(SubtitleManager manager,
                                               List<AnimeToshoClient.SubtitleSearchResult> results,
                                               int idx,
                                               List<SubtitleCue> finalSrcCues,
                                               String title,
                                               int episode,
                                               String sourceUrl,
                                               String sourceLang,
                                               int loadId,
                                               boolean forceRefresh) {
        if (!manager.isLoadCurrent(loadId)) return;
        int limit = Math.min(results.size(), 3);
        if (idx >= limit) {
            runOpenSubtitlesFallback(manager, finalSrcCues, title, episode, sourceUrl, sourceLang, loadId, forceRefresh);
            return;
        }
        AnimeToshoClient.downloadAndParseAsync(results.get(idx).downloadUrl, new AnimeToshoClient.DownloadCallback() {
            @Override
            public void onSuccess(List<SubtitleCue> atCues) {
                if (!manager.isLoadCurrent(loadId)) return;
                if (SubtitleLanguageGuard.looksMalay(atCues) || !isSaneDialogueSubtitle(atCues, manager.isMovieContext())) {
                    tryAnimeToshoCandidate(manager, results, idx + 1, finalSrcCues, title, episode, sourceUrl, sourceLang, loadId, forceRefresh);
                    return;
                }
                List<SubtitleCue> cleanedCues = mergeAndCleanCandidate(
                        manager.getContext(), finalSrcCues, atCues, sourceLang, false);
                if (cleanedCues == null) {
                    tryAnimeToshoCandidate(manager, results, idx + 1, finalSrcCues, title, episode, sourceUrl, sourceLang, loadId, forceRefresh);
                    return;
                }
                manager.applyExternalIndonesianResult(loadId, cleanedCues, "Bahasa Indonesia [Fansub & Merge]");
            }

            @Override
            public void onError(String error) {
                tryAnimeToshoCandidate(manager, results, idx + 1, finalSrcCues, title, episode, sourceUrl, sourceLang, loadId, forceRefresh);
            }
        });
    }

    private static void runOpenSubtitlesFallback(SubtitleManager manager,
                                                 List<SubtitleCue> enCues,
                                                 String title,
                                                 int episode,
                                                 String sourceUrl,
                                                 String sourceLang,
                                                 int loadId,
                                                 boolean forceRefresh) {
        if (!manager.isLoadCurrent(loadId)) return;
        manager.notifyLoading("Mencari di OpenSubtitles...");
        OpenSubtitlesClient.searchAsync(title, episode, manager.isMovieContext(), "id", new OpenSubtitlesClient.SearchCallback() {
            @Override
            public void onSuccess(List<OpenSubtitlesClient.SubtitleSearchResult> results) {
                if (!manager.isLoadCurrent(loadId)) return;
                if (results != null && !results.isEmpty()) {
                    tryOpenSubtitlesCandidate(manager, results, 0, enCues, title, episode, sourceUrl, sourceLang, loadId, forceRefresh);
                } else if (enCues.isEmpty()) {
                    resolveOnlineSourceThenGtx(manager, title, episode, loadId, forceRefresh);
                } else {
                    manager.runGtxFallbackFromHelper(enCues, sourceUrl, sourceLang, loadId, forceRefresh);
                }
            }

            @Override
            public void onError(String error) {
                if (!manager.isLoadCurrent(loadId)) return;
                if (enCues.isEmpty()) {
                    resolveOnlineSourceThenGtx(manager, title, episode, loadId, forceRefresh);
                } else {
                    manager.runGtxFallbackFromHelper(enCues, sourceUrl, sourceLang, loadId, forceRefresh);
                }
            }
        });
    }

    private static void tryOpenSubtitlesCandidate(SubtitleManager manager,
                                                  List<OpenSubtitlesClient.SubtitleSearchResult> results,
                                                  int idx,
                                                  List<SubtitleCue> enCues,
                                                  String title,
                                                  int episode,
                                                  String sourceUrl,
                                                  String sourceLang,
                                                  int loadId,
                                                  boolean forceRefresh) {
        if (!manager.isLoadCurrent(loadId)) return;
        int limit = Math.min(results.size(), 3);
        if (idx >= limit) {
            if (enCues.isEmpty()) {
                resolveOnlineSourceThenGtx(manager, title, episode, loadId, forceRefresh);
            } else {
                manager.runGtxFallbackFromHelper(enCues, sourceUrl, sourceLang, loadId, forceRefresh);
            }
            return;
        }
        OpenSubtitlesClient.downloadAndParseAsync(results.get(idx).downloadUrl, new OpenSubtitlesClient.DownloadCallback() {
            @Override
            public void onSuccess(List<SubtitleCue> osCues) {
                if (!manager.isLoadCurrent(loadId)) return;
                if (SubtitleLanguageGuard.looksMalay(osCues) || !isSaneDialogueSubtitle(osCues, manager.isMovieContext())) {
                    tryOpenSubtitlesCandidate(manager, results, idx + 1, enCues, title, episode, sourceUrl, sourceLang, loadId, forceRefresh);
                    return;
                }
                List<SubtitleCue> cleanedCues = mergeAndCleanCandidate(
                        manager.getContext(), enCues, osCues, sourceLang, true);
                if (cleanedCues == null) {
                    tryOpenSubtitlesCandidate(manager, results, idx + 1, enCues, title, episode, sourceUrl, sourceLang, loadId, forceRefresh);
                    return;
                }
                manager.applyExternalIndonesianResult(loadId, cleanedCues, "Bahasa Indonesia [OpenSubtitles & Merge]");
            }

            @Override
            public void onError(String error) {
                tryOpenSubtitlesCandidate(manager, results, idx + 1, enCues, title, episode, sourceUrl, sourceLang, loadId, forceRefresh);
            }
        });
    }

    /**
     * Menggabungkan cue sumber dengan kandidat eksternal + gap-fill GTX (hanya jika terjemahan valid).
     * Mengembalikan null jika rasio kecocokan tidak valid agar pemanggil mencoba kandidat berikutnya.
     */
    private static List<SubtitleCue> mergeAndCleanCandidate(Context context,
                                                            List<SubtitleCue> refCues,
                                                            List<SubtitleCue> extCues,
                                                            String sourceLang,
                                                            boolean adjustOpenSubtitlesPronouns) {
        List<SubtitleCue> baseCues;
        if (!refCues.isEmpty()) {
            long offset = SubtitleMergeEngine.estimateOptimalOffset(refCues, extCues);
            Map<Integer, String> translatedGaps = new HashMap<>();
            if ("en".equalsIgnoreCase(sourceLang)) {
                List<int[]> unmatched = SubtitleMergeEngine.findUnmatchedBuiltinIndices(refCues, extCues, offset);
                if (!unmatched.isEmpty() && unmatched.size() <= 180) {
                    List<SubtitleCue> gapCues = new ArrayList<>(unmatched.size());
                    List<Integer> gapIndices = new ArrayList<>(unmatched.size());
                    for (int[] pair : unmatched) {
                        gapIndices.add(pair[0]);
                        gapCues.add(refCues.get(pair[0]));
                    }
                    List<String> trTexts = GtxTranslator.translateBatchSync(context, gapCues);
                    for (int g = 0; g < gapIndices.size(); g++) {
                        if (g < trTexts.size() && !SmartLexicon.isLikelyUntranslatedEnglish(gapCues.get(g).text, trTexts.get(g))) {
                            translatedGaps.put(gapIndices.get(g), trTexts.get(g));
                        }
                    }
                }
            }
            SubtitleMergeEngine.MergeResult mr = SubtitleMergeEngine.merge(refCues, extCues, offset, translatedGaps);
            if (!SubtitleMergeEngine.isMatchValid(mr, refCues.size(), extCues.size())) {
                return null;
            }
            baseCues = mr.mergedCues;
        } else {
            baseCues = extCues;
        }

        List<SubtitleCue> targetCues = adjustOpenSubtitlesPronouns
                ? SmartLexicon.automateOpenSubtitlesPronouns(baseCues, "id", 2, 10.0)
                : baseCues;
        List<SubtitleCue> cleanedCues = new ArrayList<>(targetCues.size());
        for (SubtitleCue c : targetCues) {
            cleanedCues.add(new SubtitleCue(c.startMs, c.endMs, SmartLexicon.applyUniversalLexicon(c.text)));
        }
        return cleanedCues;
    }

    /**
     * Memuat subtitle Indonesia online saat stream tidak membawa track bawaan.
     */
    static void searchOnlineIdAndLoad(SubtitleManager manager,
                                        String title,
                                        int episode,
                                        int loadId,
                                        boolean forceRefresh) {
        manager.notifyLoading("Mencari subtitle online (AnimeTosho/OpenSubtitles/Kitsunekko)...");
        AnimeToshoClient.searchAsync(title, episode, manager.isMovieContext(), false, new AnimeToshoClient.SearchCallback() {
            @Override
            public void onSuccess(List<AnimeToshoClient.SubtitleSearchResult> idRes) {
                if (!manager.isLoadCurrent(loadId)) return;
                if (idRes != null && !idRes.isEmpty()) {
                    tryOnlineIdAnimeToshoCandidate(manager, idRes, 0, title, episode, loadId, forceRefresh);
                } else {
                    fallbackOnlineIdOpenSubtitles(manager, title, episode, loadId, forceRefresh);
                }
            }

            @Override
            public void onError(String error) {
                if (!manager.isLoadCurrent(loadId)) return;
                fallbackOnlineIdOpenSubtitles(manager, title, episode, loadId, forceRefresh);
            }
        });
    }

    private static void tryOnlineIdAnimeToshoCandidate(SubtitleManager manager,
                                                       List<AnimeToshoClient.SubtitleSearchResult> idRes,
                                                       int idx,
                                                       String title,
                                                       int episode,
                                                       int loadId,
                                                       boolean forceRefresh) {
        if (!manager.isLoadCurrent(loadId)) return;
        if (idx >= Math.min(idRes.size(), 3)) {
            fallbackOnlineIdOpenSubtitles(manager, title, episode, loadId, forceRefresh);
            return;
        }
        AnimeToshoClient.downloadAndParseAsync(idRes.get(idx).downloadUrl, new AnimeToshoClient.DownloadCallback() {
            @Override
            public void onSuccess(List<SubtitleCue> cues) {
                if (!manager.isLoadCurrent(loadId)) return;
                if (SubtitleLanguageGuard.looksMalay(cues) || !isSaneDialogueSubtitle(cues, manager.isMovieContext())) {
                    tryOnlineIdAnimeToshoCandidate(manager, idRes, idx + 1, title, episode, loadId, forceRefresh);
                    return;
                }
                List<SubtitleCue> cleanedCues = new ArrayList<>(cues.size());
                for (SubtitleCue c : cues) {
                    cleanedCues.add(new SubtitleCue(c.startMs, c.endMs, SmartLexicon.applyUniversalLexicon(c.text)));
                }
                manager.applyExternalIndonesianResult(loadId, cleanedCues, "Bahasa Indonesia [AnimeTosho]");
            }

            @Override
            public void onError(String err) {
                tryOnlineIdAnimeToshoCandidate(manager, idRes, idx + 1, title, episode, loadId, forceRefresh);
            }
        });
    }

    private static void fallbackOnlineIdOpenSubtitles(SubtitleManager manager,
                                                      String title,
                                                      int episode,
                                                      int loadId,
                                                      boolean forceRefresh) {
        if (!manager.isLoadCurrent(loadId)) return;
        OpenSubtitlesClient.searchAsync(title, episode, manager.isMovieContext(), "id", new OpenSubtitlesClient.SearchCallback() {
            @Override
            public void onSuccess(List<OpenSubtitlesClient.SubtitleSearchResult> osId) {
                if (!manager.isLoadCurrent(loadId)) return;
                if (osId != null && !osId.isEmpty()) {
                    tryOnlineIdOpenSubtitlesCandidate(manager, osId, 0, title, episode, loadId, forceRefresh);
                } else {
                    resolveOnlineSourceThenGtx(manager, title, episode, loadId, forceRefresh);
                }
            }

            @Override
            public void onError(String err) {
                if (!manager.isLoadCurrent(loadId)) return;
                resolveOnlineSourceThenGtx(manager, title, episode, loadId, forceRefresh);
            }
        });
    }

    private static void tryOnlineIdOpenSubtitlesCandidate(SubtitleManager manager,
                                                          List<OpenSubtitlesClient.SubtitleSearchResult> osId,
                                                          int idx,
                                                          String title,
                                                          int episode,
                                                          int loadId,
                                                          boolean forceRefresh) {
        if (!manager.isLoadCurrent(loadId)) return;
        if (idx >= Math.min(osId.size(), 3)) {
            resolveOnlineSourceThenGtx(manager, title, episode, loadId, forceRefresh);
            return;
        }
        OpenSubtitlesClient.downloadAndParseAsync(osId.get(idx).downloadUrl, new OpenSubtitlesClient.DownloadCallback() {
            @Override
            public void onSuccess(List<SubtitleCue> cues) {
                if (!manager.isLoadCurrent(loadId)) return;
                if (SubtitleLanguageGuard.looksMalay(cues) || !isSaneDialogueSubtitle(cues, manager.isMovieContext())) {
                    tryOnlineIdOpenSubtitlesCandidate(manager, osId, idx + 1, title, episode, loadId, forceRefresh);
                    return;
                }
                List<SubtitleCue> pronounAdjusted = SmartLexicon.automateOpenSubtitlesPronouns(cues, "id", 2, 10.0);
                List<SubtitleCue> cleanedCues = new ArrayList<>(pronounAdjusted.size());
                for (SubtitleCue c : pronounAdjusted) {
                    cleanedCues.add(new SubtitleCue(c.startMs, c.endMs, SmartLexicon.applyUniversalLexicon(c.text)));
                }
                manager.applyExternalIndonesianResult(loadId, cleanedCues, "Bahasa Indonesia [OpenSubtitles]");
            }

            @Override
            public void onError(String err) {
                tryOnlineIdOpenSubtitlesCandidate(manager, osId, idx + 1, title, episode, loadId, forceRefresh);
            }
        });
    }

    private static void resolveOnlineSourceThenGtx(SubtitleManager manager,
                                                 String title,
                                                 int episode,
                                                 int loadId,
                                                 boolean forceRefresh) {
        if (!manager.isLoadCurrent(loadId)) return;
        resolveExternalSourceCues(title, episode, manager.isMovieContext(), manager.isRawFallbackContext(),
                (srcCues, sourceLabel, sourceUrl, resolvedLang) ->
                        manager.onExternalSourceForGtx(loadId, srcCues, sourceUrl, resolvedLang, forceRefresh));
    }

    static void resolveExternalSourceCues(String title,
                                          int episode,
                                          boolean isMovie,
                                          boolean includeJapanese,
                                          ExternalSubCallback cb) {
        String safeKey = "ext_src://" + (isMovie ? "movie/" : "series/")
                + (title != null ? title.toLowerCase(Locale.US).trim() : "") + "/" + episode;
        OpenSubtitlesClient.searchAsync(title, episode, isMovie, "en", new OpenSubtitlesClient.SearchCallback() {
            @Override
            public void onSuccess(List<OpenSubtitlesClient.SubtitleSearchResult> osRes) {
                if (osRes != null && !osRes.isEmpty()) {
                    OpenSubtitlesClient.downloadAndParseAsync(osRes.get(0).downloadUrl, new OpenSubtitlesClient.DownloadCallback() {
                        @Override
                        public void onSuccess(List<SubtitleCue> cues) {
                            cb.onResult(cues, "English [OpenSubtitles]", safeKey, "en");
                        }

                        @Override
                        public void onError(String err) {
                            tryAnimeToshoEnglish(title, episode, isMovie, includeJapanese, safeKey, cb);
                        }
                    });
                } else {
                    tryAnimeToshoEnglish(title, episode, isMovie, includeJapanese, safeKey, cb);
                }
            }

            @Override
            public void onError(String error) {
                tryAnimeToshoEnglish(title, episode, isMovie, includeJapanese, safeKey, cb);
            }
        });
    }

    private static void tryAnimeToshoEnglish(String title,
                                             int episode,
                                             boolean isMovie,
                                             boolean includeJapanese,
                                             String safeKey,
                                             ExternalSubCallback cb) {
        AnimeToshoClient.searchAsync(title, episode, isMovie, true, new AnimeToshoClient.SearchCallback() {
            @Override
            public void onSuccess(List<AnimeToshoClient.SubtitleSearchResult> atRes) {
                if (atRes != null && !atRes.isEmpty()) {
                    AnimeToshoClient.downloadAndParseAsync(atRes.get(0).downloadUrl, new AnimeToshoClient.DownloadCallback() {
                        @Override
                        public void onSuccess(List<SubtitleCue> cues) {
                            cb.onResult(cues, "English [AnimeTosho]", safeKey, "en");
                        }

                        @Override
                        public void onError(String err) {
                            tryKitsunekkoFallback(title, episode, includeJapanese, safeKey, cb);
                        }
                    });
                } else {
                    tryKitsunekkoFallback(title, episode, includeJapanese, safeKey, cb);
                }
            }

            @Override
            public void onError(String error) {
                tryKitsunekkoFallback(title, episode, includeJapanese, safeKey, cb);
            }
        });
    }

    private static void tryKitsunekkoFallback(String title,
                                              int episode,
                                              boolean includeJapanese,
                                              String safeKey,
                                              ExternalSubCallback cb) {
        KitsunekkoClient.searchAsync(title, episode, includeJapanese, new KitsunekkoClient.SearchCallback() {
            @Override
            public void onSuccess(List<KitsunekkoClient.SubtitleSearchResult> kRes) {
                if (kRes != null && !kRes.isEmpty()) {
                    KitsunekkoClient.SubtitleSearchResult pick = kRes.get(0);
                    String lang = (pick.lang != null && !pick.lang.isEmpty()) ? pick.lang : "en";
                    String lbl = ("ja".equals(lang) ? "Japanese" : "English") + " [Kitsunekko]";
                    KitsunekkoClient.downloadAndParseAsync(pick.downloadUrl, episode, new KitsunekkoClient.DownloadCallback() {
                        @Override
                        public void onSuccess(List<SubtitleCue> cues) {
                            cb.onResult(cues, lbl, safeKey + "_" + lang, lang);
                        }

                        @Override
                        public void onError(String error) {
                            cb.onResult(null, "", safeKey, "en");
                        }
                    });
                } else {
                    cb.onResult(null, "", safeKey, "en");
                }
            }

            @Override
            public void onError(String error) {
                cb.onResult(null, "", safeKey, "en");
            }
        });
    }
}
