package id.shisen.app.data.subtitle;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import id.shisen.app.data.subtitle.AiSubtitleService.Provider;
import id.shisen.app.util.SecureStore;

/**
 * Konfigurasi provider LLM, preferensi model/prompt/key, pemetaan model legacy,
 * serta cooldown & rotasi model untuk layanan terjemahan AI.
 */
public final class AiProviderConfig {

    private static final String PREF_AI_NAME = "shisen_ai_preferences";
    private static final String OLD_SHORT_PROMPT_PREFIX = "Terjemahkan subtitle anime ini ke Bahasa Indonesia";
    private static final ConcurrentHashMap<String, Long> MODEL_COOLDOWN = new ConcurrentHashMap<>();

    private static final Set<String> DEPRECATED_MODELS = new HashSet<>(Arrays.asList(
            "mixtral-8x7b-32768", "llama-3.1-70b-versatile",
            "gemini-2.5-pro", "gemma4:31b", "gpt-oss:20b", "gpt-oss:120b", "llama3.2",
            "qwen2.5:7b", "deepseek/deepseek-chat",
            "gemini-3.8-flash", "gemini-4-argon"
    ));

    private static final Map<String, String> LEGACY_MODEL_UPGRADE = new HashMap<>();
    static {
        LEGACY_MODEL_UPGRADE.put("gemini-2.0-flash", "gemini-3.1-flash-lite");
        LEGACY_MODEL_UPGRADE.put("gemini-2.0-flash-lite", "gemini-3.1-flash-lite");
        LEGACY_MODEL_UPGRADE.put("gemini-1.5-flash", "gemini-3.1-flash-lite");
        LEGACY_MODEL_UPGRADE.put("gemini-1.5-flash-latest", "gemini-3.1-flash-lite");
        LEGACY_MODEL_UPGRADE.put("gemini-2.5-flash", "gemini-3.5-flash");
        LEGACY_MODEL_UPGRADE.put("gemini-2.5-flash-lite", "gemini-3.5-flash-lite");
        LEGACY_MODEL_UPGRADE.put("gemini-flash-latest", "gemini-3.5-flash");
    }

    private AiProviderConfig() {}

    public static Provider detectProvider(String keyOrUrl) {
        if (keyOrUrl == null) return Provider.GEMINI;
        String trimmed = keyOrUrl.trim();
        if (trimmed.startsWith("gsk_")) return Provider.GROQ;
        if (trimmed.startsWith("csk-")) return Provider.CEREBRAS;
        if (trimmed.startsWith("AQ.") || trimmed.startsWith("AIza") || trimmed.startsWith("AQ")) return Provider.GEMINI;
        if (trimmed.startsWith("sk-or-")) return Provider.OPENROUTER;
        if (trimmed.startsWith("nvapi-") || trimmed.startsWith("nvapi_")) return Provider.NVIDIA_NIM;
        if (trimmed.startsWith("sk-") || trimmed.startsWith("sk_")) return Provider.OPENAI;
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://") || trimmed.startsWith("ollama")) {
            return Provider.NVIDIA_NIM;
        }
        return Provider.GEMINI;
    }

    private static SharedPreferences getAiPrefs(Context context) {
        if (context == null) return null;
        Context appCtx = context.getApplicationContext() != null ? context.getApplicationContext() : context;
        return appCtx.getSharedPreferences(PREF_AI_NAME, Context.MODE_PRIVATE);
    }

    public static boolean isOldShortPrompt(String prompt) {
        return prompt != null && prompt.startsWith(OLD_SHORT_PROMPT_PREFIX);
    }

    public static boolean saveKey(Context context, String key) {
        if (context == null || key == null) return false;
        return SecureStore.getInstance(context).putString(AiSubtitleService.KEY_PREF_LLM, key.trim());
    }

    public static String getKey(Context context) {
        if (context == null) return "";
        return SecureStore.getInstance(context).getString(AiSubtitleService.KEY_PREF_LLM, "");
    }

    public static boolean clearKey(Context context) {
        if (context == null) return false;
        return SecureStore.getInstance(context).remove(AiSubtitleService.KEY_PREF_LLM);
    }

    public static boolean saveCustomPrompt(Context context, String prompt) {
        if (context == null) return false;
        SharedPreferences sp = getAiPrefs(context);
        if (prompt == null || prompt.trim().isEmpty()) {
            if (sp != null) sp.edit().remove(AiSubtitleService.KEY_PREF_CUSTOM_PROMPT).apply();
            return SecureStore.getInstance(context).remove(AiSubtitleService.KEY_PREF_CUSTOM_PROMPT);
        }
        if (sp != null) {
            sp.edit().putString(AiSubtitleService.KEY_PREF_CUSTOM_PROMPT, prompt.trim()).apply();
        }
        return SecureStore.getInstance(context).putString(AiSubtitleService.KEY_PREF_CUSTOM_PROMPT, prompt.trim());
    }

    public static String getCustomPrompt(Context context) {
        if (context == null) return "";
        SharedPreferences sp = getAiPrefs(context);
        String prompt = (sp != null && sp.contains(AiSubtitleService.KEY_PREF_CUSTOM_PROMPT))
                ? sp.getString(AiSubtitleService.KEY_PREF_CUSTOM_PROMPT, "")
                : SecureStore.getInstance(context).getString(AiSubtitleService.KEY_PREF_CUSTOM_PROMPT, "");
        if (prompt == null) return "";
        String trimmed = prompt.trim();
        if (trimmed.isEmpty()
                || trimmed.equals(AiSubtitleService.DEFAULT_FANSUB_PROMPT_ID.trim())
                || isOldShortPrompt(trimmed)) {
            return "";
        }
        return trimmed;
    }

    public static boolean clearCustomPrompt(Context context) {
        if (context == null) return false;
        SharedPreferences sp = getAiPrefs(context);
        if (sp != null) sp.edit().remove(AiSubtitleService.KEY_PREF_CUSTOM_PROMPT).apply();
        return SecureStore.getInstance(context).remove(AiSubtitleService.KEY_PREF_CUSTOM_PROMPT);
    }

    public static boolean saveModel(Context context, String model) {
        if (context == null) return false;
        SharedPreferences sp = getAiPrefs(context);
        if (model == null || model.trim().isEmpty()) {
            if (sp != null) sp.edit().remove(AiSubtitleService.KEY_PREF_MODEL).apply();
            return SecureStore.getInstance(context).remove(AiSubtitleService.KEY_PREF_MODEL);
        }
        if (sp != null) {
            sp.edit().putString(AiSubtitleService.KEY_PREF_MODEL, model.trim()).apply();
        }
        return SecureStore.getInstance(context).putString(AiSubtitleService.KEY_PREF_MODEL, model.trim());
    }

    public static String getModel(Context context) {
        if (context == null) return "";
        SharedPreferences sp = getAiPrefs(context);
        if (sp != null && sp.contains(AiSubtitleService.KEY_PREF_MODEL)) {
            return sp.getString(AiSubtitleService.KEY_PREF_MODEL, "");
        }
        return SecureStore.getInstance(context).getString(AiSubtitleService.KEY_PREF_MODEL, "");
    }

    public static boolean clearModel(Context context) {
        if (context == null) return false;
        SharedPreferences sp = getAiPrefs(context);
        if (sp != null) sp.edit().remove(AiSubtitleService.KEY_PREF_MODEL).apply();
        return SecureStore.getInstance(context).remove(AiSubtitleService.KEY_PREF_MODEL);
    }

    public static boolean isGemmaModel(String model) {
        if (model == null) return false;
        String m = model.toLowerCase();
        return m.contains("gemma") || m.contains("genma");
    }

    public static String getDefaultModel(Provider provider) {
        if (provider == null) return "gemini-3.1-flash-lite";
        switch (provider) {
            case CEREBRAS:
                return "llama3.3-70b";
            case GROQ:
                return "llama-3.3-70b-versatile";
            case NVIDIA_NIM:
                return "meta/llama-3.3-70b-instruct";
            case OPENAI:
                return "gpt-4o-mini";
            case OPENROUTER:
                return "google/gemini-2.0-flash-exp:free";
            case GEMINI:
            default:
                return "gemini-3.1-flash-lite";
        }
    }

    public static List<String> getAvailableModels(Provider provider) {
        List<String> list = new ArrayList<>();
        if (provider == null) return list;
        switch (provider) {
            case GEMINI:
                list.add("gemini-3.1-flash-lite");
                list.add("gemini-3.5-flash-lite");
                list.add("gemini-flash-lite-latest");
                list.add("gemini-3.5-flash");
                break;
            case GROQ:
                list.add("llama-3.3-70b-versatile");
                list.add("llama-3.1-8b-instant");
                list.add("gemma2-9b-it");
                list.add("openai/gpt-oss-120b");
                list.add("openai/gpt-oss-20b");
                break;
            case CEREBRAS:
                list.add("llama3.3-70b");
                list.add("llama3.1-8b");
                break;
            case NVIDIA_NIM:
                list.add("meta/llama-3.3-70b-instruct");
                list.add("nvidia/llama-3.1-nemotron-70b-instruct");
                list.add("deepseek-ai/deepseek-r1");
                break;
            case OPENROUTER:
                list.add("google/gemini-2.0-flash-exp:free");
                list.add("meta-llama/llama-3.3-70b-instruct:free");
                list.add("deepseek/deepseek-r1:free");
                list.add("qwen/qwen-2.5-coder-32b-instruct:free");
                list.add("mistralai/mistral-7b-instruct:free");
                break;
            case OPENAI:
                list.add("gpt-4o-mini");
                list.add("gpt-4o");
                list.add("o3-mini");
                break;
        }
        return list;
    }

    public static String getEffectiveModel(Provider provider, String customModel) {
        if (customModel != null && !customModel.trim().isEmpty()) {
            String trimmed = customModel.trim();
            if (DEPRECATED_MODELS.contains(trimmed)) {
                return getDefaultModel(provider);
            }
            if (provider == Provider.GEMINI) {
                String clean = trimmed.startsWith("models/") ? trimmed.substring(7).trim() : trimmed;
                if (clean.toLowerCase().contains("genma")) {
                    clean = clean.replaceAll("(?i)genma", "gemma");
                }
                if (LEGACY_MODEL_UPGRADE.containsKey(clean)) {
                    return LEGACY_MODEL_UPGRADE.get(clean);
                }
                return trimmed;
            }
            return trimmed;
        }
        return getDefaultModel(provider);
    }

    public static String getEffectiveModel(Context context, Provider provider) {
        return getEffectiveModel(provider, getModel(context));
    }

    public static Provider getActiveProvider(Context context) {
        return Provider.detect(getKey(context));
    }

    public static String getEndpointUrl(String customBaseUrl, Provider provider, String apiKey) {
        if (customBaseUrl != null && !customBaseUrl.isEmpty()) {
            return customBaseUrl.replaceAll("/+$", "") + "/chat/completions";
        }
        if (apiKey != null && (apiKey.startsWith("http://") || apiKey.startsWith("https://"))) {
            String base = apiKey.replaceAll("/+$", "");
            if (base.endsWith("/v1")) {
                return base + "/chat/completions";
            }
            return base + "/v1/chat/completions";
        }
        switch (provider) {
            case GROQ:
                return "https://api.groq.com/openai/v1/chat/completions";
            case CEREBRAS:
                return "https://api.cerebras.ai/v1/chat/completions";
            case NVIDIA_NIM:
                return "https://integrate.api.nvidia.com/v1/chat/completions";
            case OPENAI:
                return "https://api.openai.com/v1/chat/completions";
            case OPENROUTER:
                return "https://openrouter.ai/api/v1/chat/completions";
            case GEMINI:
            default:
                return "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions";
        }
    }

    public static void markModelCooldown(String model, long durationMs) {
        if (model == null || model.trim().isEmpty()) return;
        MODEL_COOLDOWN.put(model.trim(), System.currentTimeMillis() + Math.max(1000L, durationMs));
    }

    public static boolean isModelInCooldown(String model) {
        if (model == null || model.trim().isEmpty()) return false;
        Long until = MODEL_COOLDOWN.get(model.trim());
        if (until == null) return false;
        if (System.currentTimeMillis() >= until) {
            MODEL_COOLDOWN.remove(model.trim());
            return false;
        }
        return true;
    }

    public static void clearModelCooldowns() {
        MODEL_COOLDOWN.clear();
    }

    public static List<String> buildModelRotationChain(Provider provider, String primaryModel) {
        LinkedHashSet<String> healthy = new LinkedHashSet<>();
        LinkedHashSet<String> cooled = new LinkedHashSet<>();
        List<String> candidates = new ArrayList<>();
        if (primaryModel != null && !primaryModel.trim().isEmpty()) {
            candidates.add(primaryModel.trim());
        }
        candidates.addAll(getAvailableModels(provider));
        for (String m : candidates) {
            if (isModelInCooldown(m)) cooled.add(m);
            else healthy.add(m);
        }
        List<String> chain = new ArrayList<>(healthy);
        chain.addAll(cooled);
        return chain;
    }
}
