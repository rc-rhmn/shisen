package id.shisen.app.data.subtitle;

import android.content.Context;

import org.json.JSONArray;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import okhttp3.OkHttpClient;

/**
 * Ekstraktor glosarium istilah khusus episode (Stage 0) sebelum GTX+ agar istilah skill,
 * status efek, class/job, atau nama karakter tidak diterjemahkan secara harfiah.
 */
final class AiGlossaryExtractor {

    private AiGlossaryExtractor() {}

    static List<String> extractProtectedGlossarySync(AiSubtitleService service,
                                                     OkHttpClient httpClient,
                                                     Context context,
                                                     String sourceIdentifier,
                                                     String animeTitle,
                                                     List<SubtitleCue> enCues,
                                                     String model,
                                                     String apiKey,
                                                     boolean forceRefresh,
                                                     BooleanSupplier isCancelled) {
        LinkedHashSet<String> merged = new LinkedHashSet<>(SmartLexicon.CORE_PROTECTED_TERMS);
        if (enCues == null || enCues.isEmpty()) {
            return new ArrayList<>(merged);
        }
        if (isCancelled != null && isCancelled.getAsBoolean()) {
            return new ArrayList<>(merged);
        }

        File glossaryCache = resolveCacheFile(context, sourceIdentifier);
        if (!forceRefresh && loadCachedGlossary(glossaryCache, merged)) {
            return new ArrayList<>(merged);
        }

        List<String> candidates = SmartLexicon.extractCandidateTerms(enCues, 80);
        if (candidates.isEmpty()) {
            return new ArrayList<>(merged);
        }

        String activeKey = (apiKey != null && !apiKey.trim().isEmpty())
                ? apiKey.trim()
                : (context != null ? AiSubtitleService.getKey(context) : "");
        if (activeKey.isEmpty()) {
            return new ArrayList<>(merged);
        }

        AiSubtitleService.Provider provider = AiSubtitleService.Provider.detect(activeKey);
        String effectiveModel = (model != null && !model.trim().isEmpty())
                ? AiSubtitleService.getEffectiveModel(provider, model.trim())
                : (context != null ? AiSubtitleService.getEffectiveModel(context, provider) : AiSubtitleService.getDefaultModel(provider));
        boolean reasoning = AiSubtitleService.isReasoningModel(effectiveModel);
        boolean disableThinking = (provider == AiSubtitleService.Provider.GEMINI
                && !reasoning
                && !AiSubtitleService.isGemmaModel(effectiveModel));

        try {
            OkHttpClient quickClient = httpClient.newBuilder()
                    .connectTimeout(6, TimeUnit.SECONDS)
                    .readTimeout(10, TimeUnit.SECONDS)
                    .build();
            String endpointUrl = service.getEndpointUrl(provider, activeKey);
            String sysPrompt = buildGlossarySystemPrompt();
            String userBody = buildGlossaryUserBody(animeTitle, candidates);

            String resp = service.executeChatCompletion(
                    quickClient, endpointUrl, provider, activeKey, effectiveModel,
                    sysPrompt, userBody, 0.1, 512, reasoning, disableThinking);
            parseAndCacheGlossaryResponse(resp, glossaryCache, merged);
        } catch (Exception ignored) {
            // Gagal Stage 0 tidak boleh memblokir GTX+; tetap aman dengan CORE_PROTECTED_TERMS
        }
        return new ArrayList<>(merged);
    }

    private static File resolveCacheFile(Context context, String sourceIdentifier) {
        if (context == null || sourceIdentifier == null) return null;
        File cacheDir = new File(context.getCacheDir(), "sub_cache");
        if (!cacheDir.exists()) cacheDir.mkdirs();
        return new File(cacheDir, AiSubtitleCache.sha1(sourceIdentifier + "_glossary_v1") + ".json");
    }

    private static boolean loadCachedGlossary(File glossaryCache, LinkedHashSet<String> merged) {
        if (glossaryCache == null || !glossaryCache.exists() || glossaryCache.length() <= 0) {
            return false;
        }
        try {
            JSONArray arr = new JSONArray(AiSubtitleCache.readFile(glossaryCache));
            for (int i = 0; i < arr.length(); i++) {
                String term = arr.optString(i, "").trim();
                if (term.length() >= 2) merged.add(term);
            }
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    private static String buildGlossarySystemPrompt() {
        return "Kamu ekstraktor glosarium subtitle anime.\n"
                + "Dari daftar kandidat istilah di bawah, pilih HANYA istilah yang TIDAK BOLEH diterjemahkan harfiah oleh mesin penerjemah "
                + "(nama skill/jurus, status efek game seperti Stun/Buff/Debuff/Cooldown, class/job RPG, judul game/dunia, nama organisasi/guild, dan nama karakter/honorifik).\n"
                + "Output HANYA satu istilah per baris tanpa nomor, tanpa bullet, tanpa penjelasan.\n"
                + "Jika tidak ada yang perlu dijaga, balas: NONE";
    }

    private static String buildGlossaryUserBody(String animeTitle, List<String> candidates) {
        StringBuilder userBody = new StringBuilder();
        if (animeTitle != null && !animeTitle.trim().isEmpty()) {
            userBody.append("Anime: ").append(animeTitle.trim()).append("\n");
        }
        userBody.append("Kandidat istilah:\n");
        for (String c : candidates) {
            userBody.append("- ").append(c).append("\n");
        }
        return userBody.toString().trim();
    }

    private static void parseAndCacheGlossaryResponse(String resp, File glossaryCache, LinkedHashSet<String> merged) {
        if (resp == null || resp.trim().isEmpty() || "NONE".equalsIgnoreCase(resp.trim())) {
            return;
        }
        String cleaned = AiTlcRefiner.THINK_TAG_PATTERN.matcher(resp).replaceAll("");
        cleaned = AiTlcRefiner.CODE_BLOCK_PATTERN.matcher(cleaned).replaceAll("");
        List<String> extracted = new ArrayList<>();
        for (String rawLine : cleaned.split("\n")) {
            String line = rawLine.trim()
                    .replaceAll("^[-*•\\d.)|\\s]+", "")
                    .replaceAll("^[`\"']+|[`\"']+$", "")
                    .trim();
            if (line.length() < 2 || line.length() > 40) continue;
            String low = line.toLowerCase();
            if (low.equals("none") || low.equals("ok") || low.contains(":")) continue;
            if (!line.matches(".*[A-Za-z].*")) continue;
            merged.add(line);
            extracted.add(line);
        }
        if (glossaryCache != null && !extracted.isEmpty()) {
            try {
                AiSubtitleCache.writeFile(glossaryCache, new JSONArray(extracted).toString());
            } catch (Exception ignored) {}
        }
    }
}
