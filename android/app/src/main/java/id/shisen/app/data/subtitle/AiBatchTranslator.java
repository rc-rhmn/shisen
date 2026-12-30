package id.shisen.app.data.subtitle;

import android.content.Context;
import android.util.Log;

import id.shisen.app.data.service.HttpClientProvider;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

import okhttp3.OkHttpClient;

/**
 * Mesin penerjemahan subtitle batch berbasis LLM dengan failover hybrid GTX.
 */
final class AiBatchTranslator {

    private static final String TAG = "AiBatchTranslator";

    private AiBatchTranslator() {}

    static void translateCuesAsync(AiSubtitleService service,
                                   OkHttpClient httpClient,
                                   Context context,
                                   String sourceIdentifier,
                                   List<SubtitleCue> cues,
                                   String customPrompt,
                                   String model,
                                   String apiKey,
                                   boolean forceRefresh,
                                   BooleanSupplier isCancelled,
                                   AiSubtitleService.TranslateCuesCallback callback) {
        if (cues == null || cues.isEmpty()) {
            if (callback != null) callback.onError("Tidak ada cue subtitle untuk diterjemahkan");
            return;
        }

        final String activeKey = (apiKey != null && !apiKey.trim().isEmpty())
                ? apiKey.trim()
                : (context != null ? AiSubtitleService.getKey(context) : "");

        if (activeKey.isEmpty()) {
            if (callback != null) callback.onError("Kunci API LLM belum dikonfigurasi");
            return;
        }

        final AiSubtitleService.Provider provider = AiSubtitleService.Provider.detect(activeKey);
        final String effectiveModel = (model != null && !model.trim().isEmpty())
                ? model.trim()
                : (context != null ? AiSubtitleService.getEffectiveModel(context, provider) : AiSubtitleService.getDefaultModel(provider));

        final String effectivePrompt = (customPrompt != null && !customPrompt.trim().isEmpty())
                ? customPrompt.trim()
                : (context != null ? AiSubtitleService.getCustomPrompt(context) : AiSubtitleService.DEFAULT_FANSUB_PROMPT_ID);

        HttpClientProvider.execute(() -> {
            try {
                if (isCancelled != null && isCancelled.getAsBoolean()) return;

                // 1. Cek Disk Cache
                File cacheFile = null;
                if (context != null) {
                    File cacheDir = new File(context.getCacheDir(), "sub_cache");
                    if (!cacheDir.exists()) cacheDir.mkdirs();

                    String cacheKey = AiSubtitleCache.sha1(sourceIdentifier + "_" + effectiveModel + "_ai_id");
                    cacheFile = new File(cacheDir, cacheKey + ".json");
                }

                if (!forceRefresh && cacheFile != null && cacheFile.exists() && cacheFile.length() > 0) {
                    try {
                        String jsonStr = AiSubtitleCache.readFile(cacheFile);
                        List<SubtitleCue> cachedCues = AiSubtitleCache.deserializeCues(jsonStr);
                        if (!cachedCues.isEmpty() && !AiSubtitleService.containsDominantArabicScript(cachedCues)
                                && !AiSubtitleService.hasExcessiveUntranslatedEnglish(cues, cachedCues)) {
                            if (callback != null && (isCancelled == null || !isCancelled.getAsBoolean())) {
                                callback.onSuccess(cachedCues);
                            }
                            return;
                        } else if (!cachedCues.isEmpty()) {
                            // Hapus cache korup (Arab atau masih tercampur banyak English)
                            cacheFile.delete();
                        }
                    } catch (Exception e) {
                        Log.d(TAG, "Gagal membaca cache AI batch", e);
                    }
                }

                // 2. Batched Cue Translation
                int totalCues = cues.size();
                int batchSize = 40;
                List<SubtitleCue> translatedAll = new ArrayList<>(totalCues);
                String endpointUrl = service.getEndpointUrl(provider, activeKey);

                for (int lo = 0; lo < totalCues; lo += batchSize) {
                    if (isCancelled != null && isCancelled.getAsBoolean()) return;
                    int hi = Math.min(lo + batchSize, totalCues);
                    List<SubtitleCue> batchCues = cues.subList(lo, hi);

                    // Konteks 4 baris sebelumnya
                    List<String> contextLines = new ArrayList<>();
                    int ctxStart = Math.max(0, lo - 4);
                    for (int c = ctxStart; c < lo; c++) {
                        contextLines.add(AiSubtitleService.prepLine(cues.get(c).text));
                    }

                    // Baris-baris batch
                    Map<Integer, String> batchResults = new HashMap<>();
                    try {
                        String responseContent = callBatchCompletion(
                                service, httpClient, endpointUrl, provider, activeKey, effectiveModel,
                                effectivePrompt, contextLines, batchCues
                        );
                        batchResults = AiTlcRefiner.parseIdLines(responseContent, batchCues.size());
                    } catch (Exception e) {
                        // Jika batch gagal, batchResults akan kosong dan ditangani oleh hybrid GTX
                    }

                    // Hybrid GTX fallback untuk cue yang kosong atau masih berupa gema bahasa Inggris
                    List<SubtitleCue> missingCues = new ArrayList<>();
                    List<Integer> missingIndices = new ArrayList<>();
                    for (int i = 0; i < batchCues.size(); i++) {
                        int cueId = i + 1;
                        String cand = batchResults.get(cueId);
                        if (cand != null) {
                            cand = AiSubtitleService.stripTrailingSourceEcho(cand, AiSubtitleService.prepLine(batchCues.get(i).text));
                            batchResults.put(cueId, cand);
                        }
                        if (cand == null || cand.trim().isEmpty()
                                || SmartLexicon.isLikelyUntranslatedEnglish(batchCues.get(i).text, cand)) {
                            missingCues.add(batchCues.get(i));
                            missingIndices.add(cueId);
                        }
                    }

                    if (!missingCues.isEmpty()) {
                        try {
                            List<String> gtxTexts = GtxTranslator.translateBatchSync(context, missingCues);
                            for (int m = 0; m < missingIndices.size(); m++) {
                                int cueId = missingIndices.get(m);
                                String gtxVal = (m < gtxTexts.size()) ? gtxTexts.get(m) : "";
                                if (gtxVal != null && !gtxVal.trim().isEmpty()
                                        && !SmartLexicon.isLikelyUntranslatedEnglish(missingCues.get(m).text, gtxVal)) {
                                    batchResults.put(cueId, gtxVal);
                                } else if (!batchResults.containsKey(cueId) || batchResults.get(cueId) == null || batchResults.get(cueId).trim().isEmpty()) {
                                    batchResults.put(cueId, !gtxVal.trim().isEmpty() ? gtxVal : missingCues.get(m).text);
                                }
                            }
                        } catch (Exception e) {
                            for (int m = 0; m < missingIndices.size(); m++) {
                                int cueId = missingIndices.get(m);
                                if (!batchResults.containsKey(cueId) || batchResults.get(cueId) == null || batchResults.get(cueId).trim().isEmpty()) {
                                    batchResults.put(cueId, missingCues.get(m).text);
                                }
                            }
                        }
                    }

                    // Gabungkan hasil batch ke list utama
                    for (int i = 0; i < batchCues.size(); i++) {
                        int cueId = i + 1;
                        SubtitleCue orig = batchCues.get(i);
                        String text = batchResults.get(cueId);
                        if (text == null || text.trim().isEmpty()) {
                            text = orig.text;
                        }
                        String sanitized = SmartLexicon.sanitizeFansubId(text, false);
                        translatedAll.add(new SubtitleCue(orig.startMs, orig.endMs, sanitized));
                    }

                    if (callback != null) {
                        callback.onProgress(translatedAll.size(), totalCues);
                    }
                }

                if (isCancelled != null && isCancelled.getAsBoolean()) return;

                if (translatedAll.isEmpty()) {
                    if (callback != null) callback.onError("Gagal menerjemahkan subtitle");
                    return;
                }

                // 3. Simpan ke Cache Disk HANYA jika bersih dari kontaminasi Arab maupun English berlebih
                if (cacheFile != null && !AiSubtitleService.containsDominantArabicScript(translatedAll)
                        && !AiSubtitleService.hasExcessiveUntranslatedEnglish(cues, translatedAll)) {
                    try {
                        AiSubtitleCache.writeFile(cacheFile, AiSubtitleCache.serializeCues(translatedAll));
                    } catch (Exception e) {
                        Log.w(TAG, "Gagal menulis cache AI batch", e);
                    }
                }

                if (callback != null) {
                    callback.onSuccess(translatedAll);
                }
            } catch (Exception e) {
                if (callback != null) {
                    callback.onError(e.getMessage() != null ? e.getMessage() : "Kesalahan tidak diketahui");
                }
            }
        });
    }

    static String callBatchCompletion(AiSubtitleService service,
                                      OkHttpClient httpClient,
                                      String endpointUrl,
                                      AiSubtitleService.Provider provider,
                                      String apiKey,
                                      String model,
                                      String systemPrompt,
                                      List<String> contextLines,
                                      List<SubtitleCue> batchCues) throws Exception {
        List<Integer> ids = new ArrayList<>(batchCues.size());
        for (int i = 0; i < batchCues.size(); i++) {
            ids.add(i + 1);
        }
        return callBatchCompletion(service, httpClient, endpointUrl, provider, apiKey, model, systemPrompt, contextLines, batchCues, ids);
    }

    static String callBatchCompletion(AiSubtitleService service,
                                      OkHttpClient client,
                                      String endpointUrl,
                                      AiSubtitleService.Provider provider,
                                      String apiKey,
                                      String model,
                                      String systemPrompt,
                                      List<String> contextLines,
                                      List<SubtitleCue> batchCues,
                                      List<Integer> pendingIds) throws Exception {
        StringBuilder userBody = new StringBuilder();
        if (contextLines != null && !contextLines.isEmpty()) {
            userBody.append("Konteks (baris sebelumnya, JANGAN diterjemahkan, hanya untuk pemahaman):\n");
            for (String ctx : contextLines) {
                userBody.append("- ").append(ctx).append("\n");
            }
            userBody.append("\n");
        }

        userBody.append("Terjemahkan ").append(pendingIds.size()).append(" baris berikut:\n");
        for (int id : pendingIds) {
            int idx = id - 1;
            if (idx >= 0 && idx < batchCues.size()) {
                userBody.append(id).append("|").append(AiSubtitleService.prepLine(batchCues.get(idx).text)).append("\n");
            }
        }

        String userPrompt = userBody.toString().trim();
        boolean isReasoning = model != null && model.contains("gpt-oss");
        if (isReasoning) {
            userPrompt = "JANGAN sertakan penalaran/thinking. Langsung keluarkan format N|terjemahan secara ringkas.\n\n" + userPrompt;
        }
        int maxTokens = Math.min(8192, Math.max(1024, pendingIds.size() * 75 + 500));
        return service.executeChatCompletion(client, endpointUrl, provider, apiKey, model,
                systemPrompt, userPrompt, 0.3, maxTokens, isReasoning, false);
    }
}
