package id.shisen.app.data.subtitle;

import android.content.Context;
import android.util.Log;

import id.shisen.app.data.service.HttpClientProvider;

import java.io.File;
import java.net.SocketTimeoutException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import okhttp3.OkHttpClient;

/**
 * Mesin penyempurnaan subtitle TLC (Translation Check) paralel untuk menyelaraskan draf GTX+
 * menjadi dialog fansub Indonesia yang alami.
 */
final class AiTlcRefiner {

    private static final String TAG = "AiTlcRefiner";
    private static final Pattern ID_LINE_PATTERN = Pattern.compile("^\\s*(?:\\*\\*)?(\\d{1,4})(?:\\*\\*)?\\s*[|｜]\\s?(.*)$");
    static final Pattern THINK_TAG_PATTERN = Pattern.compile("<think>.*?</think>", Pattern.DOTALL | Pattern.CASE_INSENSITIVE);
    static final Pattern CODE_BLOCK_PATTERN = Pattern.compile("```[a-zA-Z]*");
    private static final Pattern ALPHABETIC_PATTERN = Pattern.compile("[A-Za-z\\u00C0-\\u024F\\u3040-\\u30FF\\u4E00-\\u9FFF]");
    private static final Pattern TLC_PREFIX_PATTERN = Pattern.compile("^(?:\\[(?:ID|DRAFT|FINAL)\\]|(?:ID|DRAFT|FINAL)\\s*:|->|=>)\\s*", Pattern.CASE_INSENSITIVE);
    private static final Pattern TLC_NOOP_PATTERN = Pattern.compile("^(?:0\\s*[|｜]\\s*)?(?:OK|NONE|GOOD|ALL\\s+OK|TIDAK\\s+ADA)[.!]*$", Pattern.CASE_INSENSITIVE);

    private AiTlcRefiner() {}

    static String buildTlcSystemPrompt(String customPrompt) {
        return buildTlcSystemPrompt(customPrompt, null);
    }

    static String buildTlcSystemPrompt(String customPrompt, List<String> episodeGlossary) {
        StringBuilder sb = new StringBuilder(AiSubtitleService.EMBEDDED_INSTANT_AI_PROMPT_ID);
        if (episodeGlossary != null && !episodeGlossary.isEmpty()) {
            sb.append("\n\n[EPISODE PROTECTED TERMS (NEVER TRANSLATE LITERALLY)]:\n");
            int limit = Math.min(60, episodeGlossary.size());
            for (int i = 0; i < limit; i++) {
                if (i > 0) sb.append(", ");
                sb.append(episodeGlossary.get(i));
            }
        }
        if (customPrompt != null) {
            String cp = customPrompt.trim();
            if (!cp.isEmpty()
                    && !cp.equals(AiSubtitleService.DEFAULT_FANSUB_PROMPT_ID.trim())
                    && !AiProviderConfig.isOldShortPrompt(cp)) {
                sb.append("\n\n[USER CUSTOM INSTRUCTIONS (HIGH PRIORITY ADD-ON)]:\n")
                        .append(cp)
                        .append("\nIkuti instruksi tambahan di atas tanpa melanggar [OUTPUT FORMAT] (N|teks_final untuk semua baris).");
            }
        }
        return sb.toString();
    }

    static boolean isTlcNoopOk(String content) {
        if (content == null) return false;
        String cleaned = THINK_TAG_PATTERN.matcher(content).replaceAll("");
        cleaned = CODE_BLOCK_PATTERN.matcher(cleaned).replaceAll("").trim();
        return TLC_NOOP_PATTERN.matcher(cleaned).matches();
    }

    /**
     * Mem-parsing respons N|teks terjemahan selaras Tatap (_parse_id_lines).
     */
    static Map<Integer, String> parseIdLines(String content, int maxId) {
        Map<Integer, String> out = new HashMap<>();
        if (content == null || content.isEmpty()) return out;

        String text = THINK_TAG_PATTERN.matcher(content).replaceAll("");
        text = CODE_BLOCK_PATTERN.matcher(text).replaceAll("");

        String[] lines = text.split("\n");
        for (String line : lines) {
            Matcher m = ID_LINE_PATTERN.matcher(line);
            if (!m.matches()) continue;

            int id;
            try {
                id = Integer.parseInt(m.group(1));
            } catch (Exception e) {
                continue;
            }

            String t = m.group(2).trim();
            int dblIdx = t.lastIndexOf("||");
            if (dblIdx >= 0) {
                String left = t.substring(0, dblIdx).trim();
                String right = t.substring(dblIdx + 2).trim();
                t = (right.isEmpty() || (!left.isEmpty()
                        && SmartLexicon.isLikelyUntranslatedEnglish("", right)
                        && !SmartLexicon.isLikelyUntranslatedEnglish("", left)))
                        ? left : right;
            } else if (t.contains("|") || t.contains("｜")) {
                String[] parts = t.split("[|｜]");
                if (parts.length >= 2) {
                    String left = parts[0].trim();
                    String right = parts[parts.length - 1].trim();
                    t = (right.isEmpty() || (!left.isEmpty()
                            && SmartLexicon.isLikelyUntranslatedEnglish("", right)
                            && !SmartLexicon.isLikelyUntranslatedEnglish("", left)))
                            ? left : right;
                }
            }
            t = TLC_PREFIX_PATTERN.matcher(t).replaceFirst("").trim();

            // Pulihkan token <br> menjadi baris baru
            t = t.replaceAll("(?i)\\s*<br\\s*/?>\\s*", "\n").trim();

            if (id >= 1 && id <= maxId && !out.containsKey(id) && !t.isEmpty()) {
                out.put(id, t);
            }
        }
        return out;
    }

    static void refineWithTlcAsync(AiSubtitleService service,
                                   OkHttpClient httpClient,
                                   Context context,
                                   String sourceIdentifier,
                                   List<SubtitleCue> enCues,
                                   List<SubtitleCue> draftCues,
                                   List<String> episodeGlossary,
                                   String customPrompt,
                                   String model,
                                   String apiKey,
                                   boolean forceRefresh,
                                   BooleanSupplier isCancelled,
                                   AiSubtitleService.TranslateCuesCallback callback) {
        if (enCues == null || enCues.isEmpty()) {
            if (callback != null) callback.onError("Tidak ada cue subtitle untuk disempurnakan");
            return;
        }
        if (draftCues == null || draftCues.size() != enCues.size()) {
            service.translateCuesAsync(context, sourceIdentifier, enCues, customPrompt, model, apiKey, forceRefresh, isCancelled, callback);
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
                ? AiSubtitleService.getEffectiveModel(provider, model.trim())
                : (context != null ? AiSubtitleService.getEffectiveModel(context, provider) : AiSubtitleService.getDefaultModel(provider));
        final String rawCustom = (customPrompt != null) ? customPrompt : (context != null ? AiSubtitleService.getCustomPrompt(context) : "");
        final String tlcPrompt = buildTlcSystemPrompt(rawCustom, episodeGlossary);

        HttpClientProvider.execute(() -> {
            ExecutorService pool = null;
            try {
                if (isCancelled != null && isCancelled.getAsBoolean()) return;

                File cacheFile = AiSubtitleCache.getInstantAiCacheFile(context, sourceIdentifier, effectiveModel, rawCustom);
                if (!forceRefresh && cacheFile != null && cacheFile.exists() && cacheFile.length() > 0) {
                    try {
                        List<SubtitleCue> cached = AiSubtitleCache.deserializeCues(AiSubtitleCache.readFile(cacheFile));
                        if (cached.size() == enCues.size() && !AiSubtitleService.containsDominantArabicScript(cached)
                                && !AiSubtitleService.hasExcessiveUntranslatedEnglish(enCues, cached)) {
                            if (callback != null && (isCancelled == null || !isCancelled.getAsBoolean())) {
                                callback.onSuccess(cached);
                            }
                            return;
                        } else if (!cached.isEmpty()) {
                            cacheFile.delete();
                        }
                    } catch (Exception e) {
                        Log.d(TAG, "Gagal membaca cache AI TLC", e);
                    }
                }

                final boolean targetReasoning = AiSubtitleService.isReasoningModel(effectiveModel);
                final int reqTimeoutSec = targetReasoning ? 120 : 25;
                final OkHttpClient tlcClient = httpClient.newBuilder()
                        .connectTimeout(10, TimeUnit.SECONDS)
                        .readTimeout(reqTimeoutSec, TimeUnit.SECONDS)
                        .build();
                final String endpointUrl = service.getEndpointUrl(provider, activeKey);
                final List<String> modelChain = AiSubtitleService.buildModelRotationChain(provider, effectiveModel);
                if (modelChain.isEmpty()) modelChain.add(effectiveModel);

                final int totalCues = enCues.size();
                final List<SubtitleCue> workingCues = Collections.synchronizedList(new ArrayList<>(totalCues));
                for (SubtitleCue dc : draftCues) {
                    workingCues.add(new SubtitleCue(dc.startMs, dc.endMs, dc.text));
                }

                int batchSize = AiSubtitleService.getProviderBatchSize(provider);
                if (targetReasoning && batchSize > 25) batchSize = 20;

                List<int[]> ranges = new ArrayList<>();
                for (int lo = 0; lo < totalCues; lo += batchSize) {
                    ranges.add(new int[]{lo, Math.min(totalCues, lo + batchSize)});
                }

                final int conc = targetReasoning ? 1 : Math.min(AiSubtitleService.getProviderConcurrency(provider), Math.max(1, ranges.size()));
                pool = Executors.newFixedThreadPool(conc);

                final AtomicInteger completedCues = new AtomicInteger(0);
                final AtomicInteger refinedCount = new AtomicInteger(0);
                final AtomicInteger okOrNoopBatches = new AtomicInteger(0);
                final AtomicInteger skippedTotal = new AtomicInteger(0);
                final AtomicInteger activeModelIdx = new AtomicInteger(0);
                final String[] lastError = new String[]{"Semua model AI gagal merespons"};

                List<Callable<Void>> tasks = new ArrayList<>(ranges.size());
                for (int[] range : ranges) {
                    final int lo = range[0];
                    final int hi = range[1];
                    tasks.add(() -> {
                        if (isCancelled != null && isCancelled.getAsBoolean()) return null;

                        // Pertahankan ID relatif batch (1..hi-lo) sambil melewati cue non-alfabet persis Tatap
                        List<Integer> pendingIds = new ArrayList<>();
                        for (int idx = lo; idx < hi; idx++) {
                            String enTxt = AiSubtitleService.prepLine(enCues.get(idx).text);
                            String draftTxt = AiSubtitleService.prepLine(draftCues.get(idx).text);
                            if (!draftTxt.isEmpty() && !ALPHABETIC_PATTERN.matcher(enTxt).find()) {
                                skippedTotal.incrementAndGet();
                            } else {
                                pendingIds.add((idx - lo) + 1);
                            }
                        }

                        if (pendingIds.isEmpty()) {
                            okOrNoopBatches.incrementAndGet();
                        } else {
                            List<String> contextLines = new ArrayList<>();
                            int ctxStart = Math.max(0, lo - 4);
                            for (int c = ctxStart; c < lo; c++) {
                                contextLines.add(AiSubtitleService.prepLine(enCues.get(c).text) + " -> " + AiSubtitleService.prepLine(draftCues.get(c).text));
                            }

                            List<Integer> remainingIds = new ArrayList<>(pendingIds);
                            boolean acceptedAnyInBatch = false;
                            int maxAttempts = Math.max(2, modelChain.size());
                            for (int attempt = 0; attempt < maxAttempts && !remainingIds.isEmpty(); attempt++) {
                                if (isCancelled != null && isCancelled.getAsBoolean()) return null;
                                int tryIdx = activeModelIdx.get() % modelChain.size();
                                String tryModel = modelChain.get(tryIdx);
                                try {
                                    String respContent = callTlcCompletion(
                                            service, tlcClient, endpointUrl, provider, activeKey, tryModel,
                                            tlcPrompt, contextLines, enCues, draftCues, lo, remainingIds);
                                    Map<Integer, String> parsed = parseIdLines(respContent, hi - lo);
                                    if (!parsed.isEmpty()) {
                                        List<Integer> nextRemaining = new ArrayList<>();
                                        for (int id : remainingIds) {
                                            int globalIdx = lo + id - 1;
                                            String enTxt = enCues.get(globalIdx).text;
                                            String rawVal = parsed.get(id);
                                            if (rawVal != null) {
                                                String cleanedVal = AiSubtitleService.stripTrailingSourceEcho(rawVal, AiSubtitleService.prepLine(enTxt));
                                                if (!SmartLexicon.isLikelyUntranslatedEnglish(enTxt, cleanedVal)) {
                                                    SubtitleCue orig = workingCues.get(globalIdx);
                                                    workingCues.set(globalIdx, new SubtitleCue(orig.startMs, orig.endMs, cleanedVal));
                                                    refinedCount.incrementAndGet();
                                                    acceptedAnyInBatch = true;
                                                } else if (SmartLexicon.isLikelyUntranslatedEnglish(enTxt, workingCues.get(globalIdx).text)) {
                                                    nextRemaining.add(id);
                                                }
                                            } else if (SmartLexicon.isLikelyUntranslatedEnglish(enTxt, workingCues.get(globalIdx).text)) {
                                                nextRemaining.add(id);
                                            }
                                        }
                                        remainingIds = nextRemaining;
                                        if (remainingIds.isEmpty()) {
                                            okOrNoopBatches.incrementAndGet();
                                            break;
                                        }
                                        lastError[0] = tryModel + ": sebagian baris masih bahasa Inggris";
                                        activeModelIdx.compareAndSet(tryIdx, (tryIdx + 1) % modelChain.size());
                                    } else if (isTlcNoopOk(respContent)) {
                                        List<Integer> stillEnglish = new ArrayList<>();
                                        for (int id : remainingIds) {
                                            int globalIdx = lo + id - 1;
                                            if (SmartLexicon.isLikelyUntranslatedEnglish(
                                                    enCues.get(globalIdx).text, workingCues.get(globalIdx).text)) {
                                                stillEnglish.add(id);
                                            }
                                        }
                                        remainingIds = stillEnglish;
                                        if (remainingIds.isEmpty()) {
                                            okOrNoopBatches.incrementAndGet();
                                            break;
                                        }
                                        lastError[0] = tryModel + ": respon 0|OK ditolak karena masih ada baris Inggris";
                                        activeModelIdx.compareAndSet(tryIdx, (tryIdx + 1) % modelChain.size());
                                    } else {
                                        lastError[0] = tryModel + ": respon kosong / format tidak sesuai";
                                        activeModelIdx.compareAndSet(tryIdx, (tryIdx + 1) % modelChain.size());
                                    }
                                } catch (Exception e) {
                                    String err = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
                                    lastError[0] = tryModel + ": " + err;
                                    long cooldown = (err.contains("HTTP 402") || err.contains("HTTP 404")) ? 1_800_000L : 180_000L;
                                    if (e instanceof SocketTimeoutException
                                            || err.contains("HTTP 429") || err.contains("HTTP 500")
                                            || err.contains("HTTP 502") || err.contains("HTTP 503")
                                            || err.contains("HTTP 504") || err.contains("HTTP 402")
                                            || err.contains("HTTP 404")) {
                                        AiSubtitleService.markModelCooldown(tryModel, cooldown);
                                    }
                                    activeModelIdx.compareAndSet(tryIdx, (tryIdx + 1) % modelChain.size());
                                }
                            }

                            // Fallback GTX terarah jika masih ada cue Inggris yang lolos seluruh percobaan LLM
                            if (!remainingIds.isEmpty()) {
                                List<Integer> stuckGlobalIndices = new ArrayList<>();
                                List<SubtitleCue> stuckEnCues = new ArrayList<>();
                                for (int id : remainingIds) {
                                    int globalIdx = lo + id - 1;
                                    if (SmartLexicon.isLikelyUntranslatedEnglish(
                                            enCues.get(globalIdx).text, workingCues.get(globalIdx).text)) {
                                        stuckGlobalIndices.add(globalIdx);
                                        stuckEnCues.add(enCues.get(globalIdx));
                                    }
                                }
                                if (!stuckEnCues.isEmpty()) {
                                    try {
                                        List<String> gtxFixed = GtxTranslator.translateBatchSync(context, stuckEnCues);
                                        for (int k = 0; k < stuckGlobalIndices.size() && k < gtxFixed.size(); k++) {
                                            int gIdx = stuckGlobalIndices.get(k);
                                            String fixed = gtxFixed.get(k);
                                            if (fixed != null && !fixed.trim().isEmpty()
                                                    && !SmartLexicon.isLikelyUntranslatedEnglish(enCues.get(gIdx).text, fixed)) {
                                                SubtitleCue orig = workingCues.get(gIdx);
                                                workingCues.set(gIdx, new SubtitleCue(orig.startMs, orig.endMs, fixed));
                                                acceptedAnyInBatch = true;
                                            }
                                        }
                                    } catch (Exception e) {
                                        Log.w(TAG, "Fallback GTX per-batch TLC gagal", e);
                                    }
                                }
                            }
                            if (!remainingIds.isEmpty() && acceptedAnyInBatch) {
                                okOrNoopBatches.incrementAndGet();
                            }
                        }

                        int done = Math.min(totalCues, completedCues.addAndGet(hi - lo));
                        if (callback != null && (isCancelled == null || !isCancelled.getAsBoolean())) {
                            callback.onProgress(done, totalCues);
                            if (okOrNoopBatches.get() > 0) {
                                synchronized (workingCues) {
                                    callback.onPartialSuccess(new ArrayList<>(workingCues), refinedCount.get());
                                }
                            }
                        }
                        return null;
                    });
                }

                List<Future<Void>> futures = pool.invokeAll(tasks);
                for (Future<Void> f : futures) {
                    f.get();
                }

                if (isCancelled != null && isCancelled.getAsBoolean()) return;
                if (okOrNoopBatches.get() == 0 && skippedTotal.get() < totalCues) {
                    if (callback != null) callback.onError(lastError[0]);
                    return;
                }

                List<SubtitleCue> snapshot;
                synchronized (workingCues) {
                    snapshot = new ArrayList<>(workingCues);
                }

                // Retry GTX terakhir untuk cue yang masih berbahasa Inggris sebelum finalisasi
                List<Integer> finalStuckIndices = new ArrayList<>();
                List<SubtitleCue> finalStuckCues = new ArrayList<>();
                int cueLimit = Math.min(enCues.size(), snapshot.size());
                for (int i = 0; i < cueLimit; i++) {
                    String enTxt = AiSubtitleService.prepLine(enCues.get(i).text);
                    if (ALPHABETIC_PATTERN.matcher(enTxt).find()
                            && SmartLexicon.isLikelyUntranslatedEnglish(enCues.get(i).text, snapshot.get(i).text)) {
                        finalStuckIndices.add(i);
                        finalStuckCues.add(enCues.get(i));
                    }
                }
                if (!finalStuckCues.isEmpty()) {
                    try {
                        List<String> gtxFinal = GtxTranslator.translateBatchSync(context, finalStuckCues);
                        for (int k = 0; k < finalStuckIndices.size() && k < gtxFinal.size(); k++) {
                            int gIdx = finalStuckIndices.get(k);
                            String fixed = gtxFinal.get(k);
                            if (fixed != null && !fixed.trim().isEmpty()
                                    && !SmartLexicon.isLikelyUntranslatedEnglish(enCues.get(gIdx).text, fixed)) {
                                SubtitleCue orig = snapshot.get(gIdx);
                                snapshot.set(gIdx, new SubtitleCue(orig.startMs, orig.endMs, fixed));
                            }
                        }
                    } catch (Exception e) {
                        Log.w(TAG, "Retry GTX akhir TLC gagal", e);
                    }
                }
                if (isCancelled != null && isCancelled.getAsBoolean()) return;

                List<SubtitleCue> finalCues = SmartLexicon.sanitizeCuesWithContext(snapshot, "fansub", 3, 15.0);
                if (cacheFile != null && okOrNoopBatches.get() > 0 && !AiSubtitleService.containsDominantArabicScript(finalCues)
                        && !AiSubtitleService.hasExcessiveUntranslatedEnglish(enCues, finalCues)) {
                    try {
                        AiSubtitleCache.writeFile(cacheFile, AiSubtitleCache.serializeCues(finalCues));
                    } catch (Exception e) {
                        Log.w(TAG, "Gagal menulis cache AI TLC", e);
                    }
                }
                if (callback != null) {
                    callback.onSuccess(finalCues);
                }
            } catch (Exception e) {
                if (callback != null) {
                    callback.onError(e.getMessage() != null ? e.getMessage() : "Kesalahan AI TLC");
                }
            } finally {
                if (pool != null) pool.shutdownNow();
            }
        });
    }

    static String callTlcCompletion(AiSubtitleService service,
                                    OkHttpClient client,
                                    String endpointUrl,
                                    AiSubtitleService.Provider provider,
                                    String apiKey,
                                    String model,
                                    String systemPrompt,
                                    List<String> contextLines,
                                    List<SubtitleCue> enCues,
                                    List<SubtitleCue> draftCues,
                                    int lo,
                                    List<Integer> pendingIds) throws Exception {
        StringBuilder userBody = new StringBuilder();
        if (contextLines != null && !contextLines.isEmpty()) {
            userBody.append("Konteks (baris sebelumnya, JANGAN diubah/dikeluarkan, hanya untuk pemahaman):\n");
            for (String ctx : contextLines) {
                userBody.append("- ").append(ctx).append("\n");
            }
            userBody.append("\n");
        }
        userBody.append("Terjemahkan & haluskan ").append(pendingIds.size()).append(" baris berikut ke dialog fansub Indonesia alami (format input N|teks_sumber || draf_gtx). ")
                .append("WAJIB keluarkan semua baris N|teks_final sesuai makna English, JANGAN ikuti kalimat kaku draf GTX:\n");
        for (int id : pendingIds) {
            int globalIdx = lo + id - 1;
            String enLine = AiSubtitleService.prepLine(enCues.get(globalIdx).text);
            String draftLine = AiSubtitleService.prepLine(draftCues.get(globalIdx).text);
            String shownDraft = SmartLexicon.isLikelyUntranslatedEnglish(enCues.get(globalIdx).text, draftCues.get(globalIdx).text)
                    ? "[BELUM DITERJEMAHKAN]"
                    : draftLine;
            userBody.append(id).append("|")
                    .append(enLine)
                    .append(" || ")
                    .append(shownDraft)
                    .append("\n");
        }

        String userPrompt = userBody.toString().trim();
        boolean reasoning = AiSubtitleService.isReasoningModel(model);
        int maxTokens;
        if (reasoning) {
            userPrompt = "JANGAN sertakan penalaran/thinking panjang. Langsung keluarkan format N|terjemahan secara ringkas.\n\n" + userPrompt;
            maxTokens = Math.min(8192, Math.max(3072, pendingIds.size() * 90 + 2500));
        } else {
            maxTokens = Math.min(8192, Math.max(1024, pendingIds.size() * 70 + 400));
        }
        boolean disableGeminiThinking = (provider == AiSubtitleService.Provider.GEMINI && !reasoning && !AiSubtitleService.isGemmaModel(model));
        return service.executeChatCompletion(client, endpointUrl, provider, apiKey, model,
                systemPrompt, userPrompt, 0.25, maxTokens, reasoning, disableGeminiThinking);
    }
}
