package id.shisen.app.data.subtitle;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;

import id.shisen.app.data.subtitle.AiSubtitleService.Provider;

/**
 * Manajemen disk cache untuk hasil terjemahan & glossary subtitle AI.
 */
public final class AiSubtitleCache {

    private AiSubtitleCache() {}

    public static boolean hasInstantAiCache(Context context, String sourceIdentifier, String model) {
        return hasInstantAiCache(context, sourceIdentifier, model, null);
    }

    public static boolean hasInstantAiCache(Context context, String sourceIdentifier, String model, String customPrompt) {
        if (context == null || sourceIdentifier == null) return false;
        Provider provider = AiProviderConfig.getActiveProvider(context);
        String effectiveModel = (model != null && !model.trim().isEmpty())
                ? model.trim()
                : AiProviderConfig.getEffectiveModel(context, provider);
        String activePrompt = (customPrompt != null) ? customPrompt : AiProviderConfig.getCustomPrompt(context);
        File cacheFile = getInstantAiCacheFile(context, sourceIdentifier, effectiveModel, activePrompt);
        return cacheFile != null && cacheFile.exists() && cacheFile.length() > 0;
    }

    public static File getInstantAiCacheFile(Context context, String sourceIdentifier, String effectiveModel, String customPrompt) {
        if (context == null) return null;
        File cacheDir = new File(context.getCacheDir(), "sub_cache");
        if (!cacheDir.exists()) cacheDir.mkdirs();
        String promptHash = sha1(customPrompt != null ? customPrompt.trim() : "");
        String cacheKey = sha1(sourceIdentifier + "|" + effectiveModel + "|" + promptHash + "_instant_ai_id_v8");
        return new File(cacheDir, cacheKey + ".json");
    }

    public static String sha1(String text) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            byte[] bytes = md.digest(text.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : bytes) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            return String.valueOf(text.hashCode());
        }
    }

    public static String readFile(File f) throws Exception {
        try (FileInputStream fis = new FileInputStream(f);
             ByteArrayOutputStream bos = new ByteArrayOutputStream((int) Math.min(f.length(), 65536))) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = fis.read(buffer)) != -1) {
                bos.write(buffer, 0, read);
            }
            return bos.toString("UTF-8");
        }
    }

    public static void writeFile(File f, String content) throws Exception {
        try (FileOutputStream fos = new FileOutputStream(f)) {
            fos.write(content.getBytes(StandardCharsets.UTF_8));
        }
    }

    public static String serializeCues(List<SubtitleCue> cues) {
        JSONArray arr = new JSONArray();
        for (SubtitleCue c : cues) {
            try {
                JSONObject obj = new JSONObject();
                obj.put("s", c.startMs);
                obj.put("e", c.endMs);
                obj.put("t", c.text);
                arr.put(obj);
            } catch (Exception ignored) {}
        }
        return arr.toString();
    }

    public static List<SubtitleCue> deserializeCues(String json) {
        List<SubtitleCue> list = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(json);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.getJSONObject(i);
                list.add(new SubtitleCue(obj.getLong("s"), obj.getLong("e"), obj.getString("t")));
            }
        } catch (Exception ignored) {}
        return list;
    }
}
