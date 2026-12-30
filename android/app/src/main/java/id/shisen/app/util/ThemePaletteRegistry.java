package id.shisen.app.util;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;

import id.shisen.app.R;

/**
 * Registri konstanta tema, normalisasi key, cache tema aktif,
 * serta lookup warna, corner radius, dan utilitas metrik tema.
 */
public final class ThemePaletteRegistry {

    private static final String PREF_NAME = "menatap_theme_prefs";
    private static final String KEY_CURRENT_THEME = "current_anime_theme";

    public static final String THEME_NEON_BLUE = "neon_blue";
    public static final String THEME_CLASSIC = "classic";
    public static final String THEME_TENSURA = "tensura";
    public static final String THEME_LIQUID_GLASS = "liquid_glass";
    public static final String THEME_AERO = "aero";
    public static final String THEME_YORHA = "yorha";
    public static final String THEME_SAKURA = "sakura";
    public static final String THEME_MAGI = "magi";
    public static final String THEME_OLED_BW = "oled_bw";

    private static volatile boolean tensuraActiveCache = false;
    private static volatile boolean liquidGlassActiveCache = false;
    private static volatile boolean classicActiveCache = false;
    private static volatile boolean aeroActiveCache = false;
    private static volatile boolean yorhaActiveCache = false;
    private static volatile boolean sakuraActiveCache = false;
    private static volatile boolean magiActiveCache = false;
    private static volatile boolean oledActiveCache = false;
    private static volatile String cachedThemeKey = null;
    private static volatile int themeVersion = 1;

    private ThemePaletteRegistry() {}

    public static int getThemeVersion() {
        return themeVersion;
    }

    /** Aktifkan estetika SAO S1 (Aincrad Night-Clean) khusus Shisen Mobile untuk tema Biru Neon. */
    public static boolean isMobileSaoEnabled() {
        return !id.shisen.app.ui.player.PlayerKeys.isTv()
                && !tensuraActiveCache && !liquidGlassActiveCache && !classicActiveCache
                && !aeroActiveCache && !yorhaActiveCache
                && !sakuraActiveCache && !magiActiveCache && !oledActiveCache;
    }

    public static boolean isTensuraTheme() {
        return tensuraActiveCache;
    }

    public static boolean isTensuraTheme(Context context) {
        if (context != null) {
            return THEME_TENSURA.equals(getTheme(context));
        }
        return tensuraActiveCache;
    }

    public static boolean isLiquidGlassTheme() {
        return liquidGlassActiveCache;
    }

    public static boolean isLiquidGlassTheme(Context context) {
        if (context != null) {
            return THEME_LIQUID_GLASS.equals(getTheme(context));
        }
        return liquidGlassActiveCache;
    }

    public static boolean isClassicTheme() {
        return classicActiveCache;
    }

    public static boolean isClassicTheme(Context context) {
        if (context != null) {
            return THEME_CLASSIC.equals(getTheme(context));
        }
        return classicActiveCache;
    }

    public static boolean isAeroTheme(Context context) {
        return context != null ? THEME_AERO.equals(getTheme(context)) : aeroActiveCache;
    }

    public static boolean isYorhaTheme(Context context) {
        return context != null ? THEME_YORHA.equals(getTheme(context)) : yorhaActiveCache;
    }

    public static boolean isSakuraTheme(Context context) {
        return context != null ? THEME_SAKURA.equals(getTheme(context)) : sakuraActiveCache;
    }

    public static boolean isMagiTheme(Context context) {
        return context != null ? THEME_MAGI.equals(getTheme(context)) : magiActiveCache;
    }

    public static boolean isOledTheme(Context context) {
        return context != null ? THEME_OLED_BW.equals(getTheme(context)) : oledActiveCache;
    }

    private static void updateThemeCaches(String theme) {
        cachedThemeKey = theme;
        tensuraActiveCache = THEME_TENSURA.equals(theme);
        liquidGlassActiveCache = THEME_LIQUID_GLASS.equals(theme);
        classicActiveCache = THEME_CLASSIC.equals(theme);
        aeroActiveCache = THEME_AERO.equals(theme);
        yorhaActiveCache = THEME_YORHA.equals(theme);
        sakuraActiveCache = THEME_SAKURA.equals(theme);
        magiActiveCache = THEME_MAGI.equals(theme);
        oledActiveCache = THEME_OLED_BW.equals(theme);
    }

    static String normalizeThemeKey(String raw) {
        if (THEME_CLASSIC.equals(raw)
                || THEME_TENSURA.equals(raw) || THEME_LIQUID_GLASS.equals(raw)
                || THEME_AERO.equals(raw) || THEME_YORHA.equals(raw)
                || THEME_SAKURA.equals(raw) || THEME_MAGI.equals(raw)
                || THEME_OLED_BW.equals(raw)) {
            return raw;
        }
        // Migrasi otomatis tema lama yang dihapus ("aincrad", "catppuccin", "manga_ink", dll.) ke Biru Neon (Default)
        return THEME_NEON_BLUE;
    }

    public static String getTheme(Context context) {
        String cached = cachedThemeKey;
        if (cached != null) return cached;
        if (context == null) return THEME_NEON_BLUE;
        SharedPreferences sp = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        String theme = normalizeThemeKey(sp.getString(KEY_CURRENT_THEME, THEME_NEON_BLUE));
        updateThemeCaches(theme);
        return theme;
    }

    public static void setTheme(Context context, String themeKey) {
        if (context == null) return;
        String normalized = normalizeThemeKey(themeKey);
        boolean changed = !normalized.equals(cachedThemeKey);
        updateThemeCaches(normalized);
        if (changed) {
            themeVersion++;
        }
        SharedPreferences sp = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        sp.edit().putString(KEY_CURRENT_THEME, normalized).apply();
    }

    public static int getCanvasBackgroundResId(Context context) {
        return getCanvasBackgroundResIdForTheme(getTheme(context));
    }

    public static int getCanvasBackgroundResIdForTheme(String theme) {
        String normalized = normalizeThemeKey(theme);
        switch (normalized) {
            case THEME_TENSURA:
                return R.drawable.bg_tensura_canvas;
            case THEME_SAKURA:
                return R.drawable.bg_anime_canvas_sakura;
            case THEME_CLASSIC:
                return R.drawable.bg_anime_canvas_shinkai;
            case THEME_OLED_BW:
                return R.drawable.bg_oled_canvas;
            case THEME_LIQUID_GLASS:
            case THEME_AERO:
            case THEME_YORHA:
            case THEME_MAGI:
            case THEME_NEON_BLUE:
            default:
                return R.drawable.bg_anime_canvas_cyber;
        }
    }

    public static int getPrimaryAccentColor(Context context) {
        return getPrimaryAccentColorForTheme(getTheme(context));
    }

    public static int getPrimaryAccentColorForTheme(String theme) {
        String normalized = normalizeThemeKey(theme);
        switch (normalized) {
            case THEME_OLED_BW:
                return 0xFFFFFFFF;
            case THEME_CLASSIC:
                return 0xFF38BDF8;
            case THEME_TENSURA:
                return 0xFF4DC3FF;
            case THEME_LIQUID_GLASS:
                return 0xFF67E8F9;
            case THEME_AERO:
                return 0xFF22D3EE;
            case THEME_YORHA:
                return 0xFFE2D5B5;
            case THEME_SAKURA:
                return 0xFFFF8FAB;
            case THEME_MAGI:
                return 0xFFA3E635;
            case THEME_NEON_BLUE:
            default:
                return 0xFF00F0FF;
        }
    }

    public static int getSecondaryAccentColor(Context context) {
        return getSecondaryAccentColorForTheme(getTheme(context));
    }

    public static int getSecondaryAccentColorForTheme(String theme) {
        String normalized = normalizeThemeKey(theme);
        switch (normalized) {
            case THEME_OLED_BW:
                return 0xFF9CA3AF;
            case THEME_CLASSIC:
                return 0xFF818CF8;
            case THEME_TENSURA:
                return 0xFF38BDF8;
            case THEME_LIQUID_GLASS:
                return 0xFF38BDF8;
            case THEME_AERO:
                return 0xFF34D399;
            case THEME_YORHA:
                return 0xFFF59E0B;
            case THEME_SAKURA:
                return 0xFFF472B6;
            case THEME_MAGI:
                return 0xFFA855F7;
            case THEME_NEON_BLUE:
            default:
                return 0xFF38BDF8;
        }
    }

    public static int getSurfaceColor(Context context) {
        return getSurfaceColorForTheme(getTheme(context));
    }

    static boolean isSaoKeyForMobile(String normalizedTheme) {
        return !id.shisen.app.ui.player.PlayerKeys.isTv()
                && THEME_NEON_BLUE.equals(normalizedTheme);
    }

    public static int getSurfaceColorForTheme(String theme) {
        String normalized = normalizeThemeKey(theme);
        if (isSaoKeyForMobile(normalized)) return getSaoSurfaceColor();
        switch (normalized) {
            case THEME_OLED_BW:
                return 0xFF000000;
            case THEME_CLASSIC:
                return 0xFF10162A;
            case THEME_TENSURA:
                return 0xC40A1B38;
            case THEME_LIQUID_GLASS:
                return 0x6B121E33;
            case THEME_AERO:
                return 0x8F0F4970;
            case THEME_YORHA:
                return 0xFF24221A;
            case THEME_SAKURA:
                return 0xFF261322;
            case THEME_MAGI:
                return 0xFF140E22;
            case THEME_NEON_BLUE:
            default:
                return 0xFF0E1424;
        }
    }

    public static int getBorderColor(Context context) {
        return getBorderColorForTheme(getTheme(context));
    }

    public static int getBorderColorForTheme(String theme) {
        String normalized = normalizeThemeKey(theme);
        if (isSaoKeyForMobile(normalized)) return getSaoHairlineColor();
        switch (normalized) {
            case THEME_OLED_BW:
                return 0xFF262626;
            case THEME_CLASSIC:
                return 0xFF233252;
            case THEME_TENSURA:
                return 0x6638BDF8;
            case THEME_LIQUID_GLASS:
                return 0x59FFFFFF;
            case THEME_AERO:
                return 0x99E0F7FF;
            case THEME_YORHA:
                return 0xFF5E5847;
            case THEME_SAKURA:
                return 0x73FFB3C6;
            case THEME_MAGI:
                return 0x66A3E635;
            case THEME_NEON_BLUE:
            default:
                return 0xFF1E2C4A;
        }
    }

    public static int getVoidColor(Context context) {
        return getVoidColorForTheme(getTheme(context));
    }

    public static int getElevatedColor(Context context) {
        if (isMobileSaoEnabled()) return getSaoElevatedColor();
        return blendArgb(getSurfaceColor(context), getBorderColor(context), 0.45f);
    }

    public static int getVoidColorForTheme(String theme) {
        String normalized = normalizeThemeKey(theme);
        if (isSaoKeyForMobile(normalized)) return getSaoVoidColor();
        switch (normalized) {
            case THEME_OLED_BW:
                return 0xFF000000;
            case THEME_CLASSIC:
                return 0xFF0A0D18;
            case THEME_TENSURA:
                return 0xFF050E22;
            case THEME_LIQUID_GLASS:
                return 0xFF060B14;
            case THEME_AERO:
                return 0xFF061E34;
            case THEME_YORHA:
                return 0xFF11110E;
            case THEME_SAKURA:
                return 0xFF160B14;
            case THEME_MAGI:
                return 0xFF090610;
            case THEME_NEON_BLUE:
            default:
                return 0xFF060810;
        }
    }

    public static int getSaoVoidColor() {
        return 0xFF111317;
    }

    public static int getSaoSurfaceColor() {
        return 0xFF191C22;
    }

    public static int getSaoElevatedColor() {
        return 0xFF21252D;
    }

    public static int getSaoHairlineColor() {
        return 0xFF2E3440;
    }

    public static int withAlpha(int color, int alpha) {
        int clamped = Math.max(0, Math.min(255, alpha));
        return (color & 0x00FFFFFF) | ((clamped & 0xFF) << 24);
    }

    public static int blendArgb(int color1, int color2, float ratio) {
        float c = Math.max(0f, Math.min(1f, ratio));
        float inv = 1f - c;
        int a = Math.round(((color1 >>> 24) & 0xFF) * inv + ((color2 >>> 24) & 0xFF) * c);
        int r = Math.round(((color1 >>> 16) & 0xFF) * inv + ((color2 >>> 16) & 0xFF) * c);
        int g = Math.round(((color1 >>> 8) & 0xFF) * inv + ((color2 >>> 8) & 0xFF) * c);
        int b = Math.round((color1 & 0xFF) * inv + (color2 & 0xFF) * c);
        return ((a & 0xFF) << 24) | ((r & 0xFF) << 16) | ((g & 0xFF) << 8) | (b & 0xFF);
    }

    public static float density(Context context) {
        return context != null ? Math.max(1f, context.getResources().getDisplayMetrics().density) : 2f;
    }

    public static int getSaoHoneycombFacetColor(int accentColor) {
        return blendArgb(0xFF13161C, accentColor, 0.06f);
    }

    public static int getSaoHoneycombStrokeColor(int accentColor) {
        return blendArgb(0xFF1A1E26, accentColor, 0.20f);
    }

    public static int computeSaoHudTop(int topInsetPx, int totalHeightPx, float density) {
        float d = Math.max(1f, density);
        int minHudHeight = Math.round(40f * d);
        int maxTop = Math.max(0, totalHeightPx - minHudHeight);
        return Math.max(0, Math.min(topInsetPx, maxTop));
    }

    public static int getSaoHeaderGaugeEndColor(int accentColor, int secondaryColor) {
        return blendArgb(accentColor, secondaryColor, 0.45f);
    }

    /** Warna teks kontras di atas latar aksen solid (chip/badge) sesuai tema aktif. */
    public static int getOnAccentTextColor(Context context) {
        if (isSakuraTheme(context)) return 0xFF2B0918;
        return 0xFF080C14;
    }

    /** Warna teks kontras di atas tombol aksi utama tema aktif. */
    public static int getPrimaryButtonTextColor(Context context) {
        if (isLiquidGlassTheme(context)) return Color.WHITE;
        if (isSakuraTheme(context)) return 0xFF2B0918;
        return 0xFF080C14;
    }

    public static float getThemeCornerRadiusDp(Context context, float roundedDefaultDp) {
        if (!id.shisen.app.ui.player.PlayerKeys.isTv() && isMobileSaoEnabled()) return 0f;
        return getThemeCornerRadiusDpForTheme(getTheme(context), roundedDefaultDp);
    }

    public static float getThemeCornerRadiusDpForTheme(String theme, float roundedDefaultDp) {
        String n = normalizeThemeKey(theme);
        // Di TV tombol memakai gaya kapsul/frosted, jadi radius 0dp hanya untuk mobile SAO
        if (!id.shisen.app.ui.player.PlayerKeys.isTv() && THEME_NEON_BLUE.equals(n)) {
            return 0f;
        }
        if (THEME_MAGI.equals(n)) return 2f;
        if (THEME_YORHA.equals(n)) return 4f;
        if (THEME_SAKURA.equals(n)) return roundedDefaultDp >= 10f ? Math.max(roundedDefaultDp, 15f) : roundedDefaultDp;
        return roundedDefaultDp;
    }

    public static int getBottomDockDividerColor(Context context) {
        if (isMobileSaoEnabled()) return getSaoHairlineColor();
        if (isAeroTheme(context)) return 0x8CE0F7FF;
        if (isLiquidGlassTheme(context)) return 0x59FFFFFF;
        if (isTensuraTheme(context)) return 0x664DC3FF;
        if (isYorhaTheme(context)) return withAlpha(getPrimaryAccentColor(context), 0x80);
        if (isMagiTheme(context)) return 0x66A3E635;
        return withAlpha(getBorderColor(context), 0x80);
    }

    public static int getFoldedMenuScrimColor(Context context) {
        if (isMobileSaoEnabled()) return 0xC40E1014;
        if (isOledTheme(context)) return 0xB3000000;
        if (isTensuraTheme(context)) return 0xC8050E22;
        if (isLiquidGlassTheme(context)) return 0x4D040810;
        if (isAeroTheme(context)) return 0x78041729;
        if (isYorhaTheme(context)) return 0xBA11110E;
        if (isSakuraTheme(context)) return 0xBA160B14;
        if (isMagiTheme(context)) return 0xC4090610;
        return 0xB30A0D18;
    }

    public static int getSaoDetailHeroTintColor(int accentColor) {
        return blendArgb(getSaoVoidColor(), accentColor, 0.14f);
    }

    public static int getSaoDetailMidTintColor(int accentColor) {
        return blendArgb(getSaoVoidColor(), accentColor, 0.06f);
    }

    public static int getSystemBarColor(Context context) {
        return getSystemBarColorForTheme(context, getTheme(context));
    }

    public static int getSystemBarColorForTheme(Context context, String theme) {
        String normalized = normalizeThemeKey(theme);
        if (isSaoKeyForMobile(normalized)) {
            return getSaoVoidColor();
        }
        if (context == null) return Color.parseColor("#0A0D18");
        switch (normalized) {
            case THEME_OLED_BW:
                return 0xFF000000;
            case THEME_CLASSIC:
                return 0xFF0A0D18;
            case THEME_TENSURA:
                return 0xFF050E22;
            case THEME_LIQUID_GLASS:
                return 0xFF060B14;
            case THEME_AERO:
                return 0xFF061E34;
            case THEME_YORHA:
                return 0xFF11110E;
            case THEME_SAKURA:
                return 0xFF160B14;
            case THEME_MAGI:
                return 0xFF090610;
            case THEME_NEON_BLUE:
            default:
                return 0xFF060810;
        }
    }

    /** Buang cache tema lalu baca ulang dari SharedPreferences (dipakai setelah restore backup). */
    public static void reloadTheme(Context context) {
        cachedThemeKey = null;
        tensuraActiveCache = false;
        liquidGlassActiveCache = false;
        classicActiveCache = false;
        aeroActiveCache = false;
        yorhaActiveCache = false;
        sakuraActiveCache = false;
        magiActiveCache = false;
        oledActiveCache = false;
        themeVersion++;
        if (context != null) getTheme(context);
    }
}
