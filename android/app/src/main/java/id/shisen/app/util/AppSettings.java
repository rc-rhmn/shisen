package id.shisen.app.util;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import id.shisen.app.data.model.Anime;

public class AppSettings {

    private static final String PREFS_NAME = "menatap_app_settings";
    public static final String KEY_SAFE_MODE = "safe_mode_enabled";
    public static final String KEY_HAPTIC_ENABLED = "haptic_enabled";
    public static final String KEY_DEFAULT_SUB_LANG = "pref_default_sub_lang";
    public static final String KEY_DOWNLOAD_STORAGE_TYPE = "pref_download_storage_type";
    public static final String KEY_DOWNLOAD_QUALITY = "pref_download_quality";
    public static final String KEY_DOWNLOAD_WIFI_ONLY = "pref_download_wifi_only";

    public static final String DOWNLOAD_QUALITY_AUTO = "auto";

    public static final String STORAGE_INTERNAL = "internal";
    public static final String STORAGE_SDCARD = "sdcard";

    public static final String SUB_LANG_ID = "id";
    public static final String SUB_LANG_EN = "en";
    public static final String SUB_LANG_OFF = "off";

    public static final String PLAYER_PREFS_NAME = "menatap_player_prefs";
    public static final String KEY_AUTO_SKIP = "pref_auto_skip";
    public static final String KEY_SUB_POS = "sub_pos";
    public static final String KEY_SUB_BG = "sub_bg";
    public static final String KEY_SUB_SIZE = "sub_size";

    private static final Set<String> ADULT_TAGS = new HashSet<>(Arrays.asList(
            "ecchi", "erotica", "magical-sex-shift", "sexual-violence", "nudity"
    ));

    private static SharedPreferences getPrefs(Context context) {
        if (context == null) return null;
        Context appCtx = context.getApplicationContext() != null ? context.getApplicationContext() : context;
        return appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static boolean isHapticEnabled(Context context) {
        SharedPreferences sp = getPrefs(context);
        return sp == null || sp.getBoolean(KEY_HAPTIC_ENABLED, true);
    }

    public static void setHapticEnabled(Context context, boolean enabled) {
        SharedPreferences sp = getPrefs(context);
        if (sp != null) {
            sp.edit().putBoolean(KEY_HAPTIC_ENABLED, enabled).apply();
        }
    }

    public static boolean isSafeMode(Context context) {
        SharedPreferences sp = getPrefs(context);
        return sp == null || sp.getBoolean(KEY_SAFE_MODE, true);
    }

    public static void setSafeMode(Context context, boolean enabled) {
        SharedPreferences sp = getPrefs(context);
        if (sp != null) {
            sp.edit().putBoolean(KEY_SAFE_MODE, enabled).apply();
        }
    }

    public static String getDefaultSubtitleLang(Context context) {
        SharedPreferences sp = getPrefs(context);
        return sp != null ? sp.getString(KEY_DEFAULT_SUB_LANG, SUB_LANG_ID) : SUB_LANG_ID;
    }

    public static void setDefaultSubtitleLang(Context context, String lang) {
        SharedPreferences sp = getPrefs(context);
        if (sp != null) {
            sp.edit().putString(KEY_DEFAULT_SUB_LANG, lang != null ? lang : SUB_LANG_ID).apply();
        }
    }

    public static boolean isSafeQuery(Context context, String query) {
        return isSafeQuery(query, isSafeMode(context));
    }

    public static boolean isSafeQuery(String query, boolean safeMode) {
        if (query == null) return true;
        String q = query.trim().toLowerCase(Locale.US);
        // Hentai is always blocked regardless of Safe Mode
        if (q.contains("hentai")) return false;

        if (safeMode) {
            for (String tag : ADULT_TAGS) {
                if (q.contains(tag)) return false;
            }
        }
        return true;
    }

    public static boolean isSafeAnime(Context context, Anime anime) {
        return isSafeAnime(anime, isSafeMode(context));
    }

    public static boolean isSafeAnime(Anime anime, boolean safeMode) {
        if (anime == null) return false;

        // Blacklist Hentai 100% permanen
        if (anime.genres != null) {
            for (String g : anime.genres) {
                if (g != null && "hentai".equalsIgnoreCase(g.trim())) {
                    return false;
                }
            }
        }
        String t = (anime.title != null ? anime.title : "").toLowerCase(Locale.US);
        String s = (anime.slug != null ? anime.slug : "").toLowerCase(Locale.US);
        if (t.contains("hentai") || s.contains("hentai")) {
            return false;
        }

        // Jika Safe Mode nonaktif, izinkan konten ecchi / erotica
        if (!safeMode) {
            return true;
        }

        // Jika Safe Mode aktif, saring konten isAdult, ecchi, erotica, dan adult tags
        if (anime.isAdult) {
            return false;
        }
        if (anime.genres != null) {
            for (String g : anime.genres) {
                if (g != null && ADULT_TAGS.contains(g.trim().toLowerCase(Locale.US))) {
                    return false;
                }
            }
        }

        for (String tag : ADULT_TAGS) {
            if (t.contains(tag) || s.contains(tag)) {
                return false;
            }
        }

        return true;
    }

    public static List<Anime> filterSafe(Context context, List<Anime> list) {
        return filterSafe(list, isSafeMode(context));
    }

    public static List<Anime> filterSafe(List<Anime> list, boolean safeMode) {
        if (list == null) return new ArrayList<>();
        List<Anime> filtered = new ArrayList<>();
        for (Anime a : list) {
            if (isSafeAnime(a, safeMode)) {
                filtered.add(a);
            }
        }
        return filtered;
    }

    public static String getDownloadStorageType(Context context) {
        SharedPreferences sp = getPrefs(context);
        return sp != null ? sp.getString(KEY_DOWNLOAD_STORAGE_TYPE, STORAGE_INTERNAL) : STORAGE_INTERNAL;
    }

    public static void setDownloadStorageType(Context context, String storageType) {
        SharedPreferences sp = getPrefs(context);
        if (sp != null) {
            sp.edit().putString(KEY_DOWNLOAD_STORAGE_TYPE,
                    STORAGE_SDCARD.equals(storageType) ? STORAGE_SDCARD : STORAGE_INTERNAL).apply();
        }
    }

    /** Kualitas unduhan: "auto", "1080p", "720p", atau "480p". */
    public static String getDownloadQuality(Context context) {
        SharedPreferences sp = getPrefs(context);
        return sp != null ? sp.getString(KEY_DOWNLOAD_QUALITY, DOWNLOAD_QUALITY_AUTO) : DOWNLOAD_QUALITY_AUTO;
    }

    public static void setDownloadQuality(Context context, String quality) {
        SharedPreferences sp = getPrefs(context);
        if (sp != null) {
            sp.edit().putString(KEY_DOWNLOAD_QUALITY,
                    quality != null && !quality.trim().isEmpty() ? quality.trim() : DOWNLOAD_QUALITY_AUTO).apply();
        }
    }

    public static boolean isWifiOnlyDownload(Context context) {
        SharedPreferences sp = getPrefs(context);
        return sp != null && sp.getBoolean(KEY_DOWNLOAD_WIFI_ONLY, false);
    }

    public static void setWifiOnlyDownload(Context context, boolean enabled) {
        SharedPreferences sp = getPrefs(context);
        if (sp != null) {
            sp.edit().putBoolean(KEY_DOWNLOAD_WIFI_ONLY, enabled).apply();
        }
    }

    public static SharedPreferences getPlayerPrefs(Context context) {
        if (context == null) return null;
        Context appCtx = context.getApplicationContext() != null ? context.getApplicationContext() : context;
        return appCtx.getSharedPreferences(PLAYER_PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static String getDefaultSubtitleSizeKey(boolean isTv) {
        return isTv ? "large" : "medium";
    }

    public static boolean isAutoSkipEnabled(Context context) {
        SharedPreferences sp = getPlayerPrefs(context);
        return sp != null && sp.getBoolean(KEY_AUTO_SKIP, false);
    }

    public static void setAutoSkipEnabled(Context context, boolean enabled) {
        SharedPreferences sp = getPlayerPrefs(context);
        if (sp != null) {
            sp.edit().putBoolean(KEY_AUTO_SKIP, enabled).apply();
        }
    }

    public static String getSubtitlePos(Context context) {
        SharedPreferences sp = getPlayerPrefs(context);
        return sp != null ? sp.getString(KEY_SUB_POS, "low") : "low";
    }

    public static void setSubtitlePos(Context context, String pos) {
        SharedPreferences sp = getPlayerPrefs(context);
        if (sp != null) {
            sp.edit().putString(KEY_SUB_POS, pos != null ? pos : "low").apply();
        }
    }

    public static String getSubtitleBg(Context context) {
        SharedPreferences sp = getPlayerPrefs(context);
        return sp != null ? sp.getString(KEY_SUB_BG, "subtle") : "subtle";
    }

    public static void setSubtitleBg(Context context, String bg) {
        SharedPreferences sp = getPlayerPrefs(context);
        if (sp != null) {
            sp.edit().putString(KEY_SUB_BG, bg != null ? bg : "subtle").apply();
        }
    }

    public static String getSubtitleSize(Context context, boolean isTv) {
        String def = getDefaultSubtitleSizeKey(isTv);
        SharedPreferences sp = getPlayerPrefs(context);
        return sp != null ? sp.getString(KEY_SUB_SIZE, def) : def;
    }

    public static void setSubtitleSize(Context context, String size) {
        SharedPreferences sp = getPlayerPrefs(context);
        if (sp != null) {
            sp.edit().putString(KEY_SUB_SIZE, size != null ? size : "medium").apply();
        }
    }

    public static void resetSubtitleStyle(Context context, boolean isTv) {
        SharedPreferences sp = getPlayerPrefs(context);
        if (sp != null) {
            sp.edit()
                    .putString(KEY_SUB_POS, "low")
                    .putString(KEY_SUB_BG, "subtle")
                    .putString(KEY_SUB_SIZE, getDefaultSubtitleSizeKey(isTv))
                    .apply();
        }
    }
}
