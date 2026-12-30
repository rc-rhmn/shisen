package id.shisen.app.util;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;

/**
 * Pabrik drawable prosedural untuk varian skin non-LiquidGlass/Tensura/SAO:
 * YoRHa, Eva-01 Magi HUD, Sakura, Classic, dan Frutiger Aero.
 */
final class SkinDrawableFactory {

    private SkinDrawableFactory() {}

    static Drawable createSkinHeaderDrawable(Context context) {
        if (!id.shisen.app.ui.player.PlayerKeys.isTv() && ThemePaletteRegistry.isAeroTheme(context)) {
            return buildAeroGelLayer(
                    0f,
                    new int[]{0xDE0E5A8A, 0x8A083656, 0x00062038},
                    Math.max(1, Math.round(ThemePaletteRegistry.density(context))),
                    0x55E0F7FF);
        }
        if (!id.shisen.app.ui.player.PlayerKeys.isTv()
                && (ThemePaletteRegistry.isYorhaTheme(context)
                || ThemePaletteRegistry.isMagiTheme(context)
                || ThemePaletteRegistry.isSakuraTheme(context))) {
            return new GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{
                            ThemePaletteRegistry.withAlpha(ThemePaletteRegistry.getSurfaceColor(context), 0xE6),
                            ThemePaletteRegistry.withAlpha(ThemePaletteRegistry.getVoidColor(context), 0x99),
                            0x00000000
                    });
        }
        return null;
    }

    static Drawable createSkinRootCanvasDrawable(Context context) {
        boolean isTv = id.shisen.app.ui.player.PlayerKeys.isTv();
        if (!isTv && ThemePaletteRegistry.isAeroTheme(context)) {
            return new AeroCanvasDrawable(ThemePaletteRegistry.density(context));
        }
        if (!isTv && ThemePaletteRegistry.isYorhaTheme(context)) {
            return new TacticalGridCanvasDrawable(ThemePaletteRegistry.density(context));
        }
        if (!isTv && ThemePaletteRegistry.isMagiTheme(context)) {
            return new MagiHexCanvasDrawable(ThemePaletteRegistry.density(context));
        }
        if (isTv && (ThemePaletteRegistry.isAeroTheme(context)
                || ThemePaletteRegistry.isYorhaTheme(context)
                || ThemePaletteRegistry.isMagiTheme(context))) {
            int voidCol = ThemePaletteRegistry.getVoidColor(context);
            return new GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{ThemePaletteRegistry.blendArgb(voidCol, ThemePaletteRegistry.getSurfaceColor(context), 0.35f), voidCol});
        }
        return null;
    }

    static Drawable createSkinSearchCapsuleDrawable(Context context) {
        float d = ThemePaletteRegistry.density(context);
        if (ThemePaletteRegistry.isAeroTheme(context)) {
            return buildAeroGelLayer(
                    20f * d,
                    new int[]{0x99124E78, 0x780A3352},
                    Math.max(1, Math.round(1.2f * d)),
                    0x99E0F7FF);
        }
        if (ThemePaletteRegistry.isYorhaTheme(context)
                || ThemePaletteRegistry.isMagiTheme(context)) {
            float radiusDp = ThemePaletteRegistry.isMagiTheme(context) ? 2f : 4f;
            return GlassDrawableFactory.createPillDrawable(
                    context, ThemePaletteRegistry.getSurfaceColor(context),
                    ThemePaletteRegistry.getBorderColor(context), 1.1f, radiusDp);
        }
        return null;
    }

    static float getSkinEpisodeTileRadiusDp(Context context) {
        if (ThemePaletteRegistry.isAeroTheme(context)) return 16f;
        if (ThemePaletteRegistry.isSakuraTheme(context)) return 15f;
        if (ThemePaletteRegistry.isYorhaTheme(context)) return 4f;
        if (ThemePaletteRegistry.isMagiTheme(context)) return 2f;
        if (ThemePaletteRegistry.isClassicTheme(context)) return 10f;
        return 0f;
    }

    static Drawable createAeroEpisodeTileDrawable(
            Context context, boolean isCurrent, boolean isWatched, float r, int strokePx,
            int accent, int surface, int hpGreen) {
        int[] bgColors = isCurrent
                ? new int[]{ThemePaletteRegistry.withAlpha(ThemePaletteRegistry.blendArgb(surface, accent, 0.42f), 0xCC),
                ThemePaletteRegistry.withAlpha(surface, 0xB8)}
                : (isWatched
                ? new int[]{ThemePaletteRegistry.withAlpha(ThemePaletteRegistry.blendArgb(surface, hpGreen, 0.18f), 0xA8),
                ThemePaletteRegistry.withAlpha(surface, 0x8F)}
                : new int[]{0x990E476E, 0x78082D47});
        int strokeCol = isCurrent ? accent : (isWatched ? ThemePaletteRegistry.withAlpha(hpGreen, 0x80) : 0x8CE0F7FF);
        return GlassDrawableFactory.wrapRipple(
                buildAeroGelLayer(r, bgColors, strokePx, strokeCol),
                ThemePaletteRegistry.withAlpha(accent, 0x40), r);
    }

    static Drawable createSkinChipDrawable(Context context, boolean isSelected) {
        float d = ThemePaletteRegistry.density(context);
        int accent = ThemePaletteRegistry.getPrimaryAccentColor(context);
        int surface = ThemePaletteRegistry.getSurfaceColor(context);
        int border = ThemePaletteRegistry.getBorderColor(context);
        int focusStrokePx = Math.max(2, Math.round(2f * d));
        if (ThemePaletteRegistry.isAeroTheme(context)) {
            float r = 18f * d;
            int[] cols = isSelected ? new int[]{0xFF34D399, 0xFF06B6D4} : new int[]{0x8A0E466E, 0x6B092D47};
            LayerDrawable normal = buildAeroGelLayer(
                    r, cols, Math.max(1, Math.round(1.1f * d)), isSelected ? 0xE6FFFFFF : 0x8CE0F7FF);
            LayerDrawable focused = buildAeroGelLayer(r, cols, focusStrokePx, isSelected ? Color.WHITE : accent);
            return GlassDrawableFactory.wrapFocusRipple(normal, focused, 0x45FFFFFF, r);
        }
        return null;
    }

    static Drawable createSkinMenuPillDrawable(Context context, boolean isActive) {
        float d = ThemePaletteRegistry.density(context);
        int accent = ThemePaletteRegistry.getPrimaryAccentColor(context);
        if (ThemePaletteRegistry.isAeroTheme(context)) {
            float r = 20f * d;
            LayerDrawable gel = buildAeroGelLayer(
                    r,
                    isActive ? new int[]{0xAA22D3EE, 0x800284C7} : new int[]{0x660E446B, 0x4D07253D},
                    Math.max(1, Math.round((isActive ? 1.4f : 1.0f) * d)),
                    isActive ? 0xE6FFFFFF : 0x73E0F7FF);
            return GlassDrawableFactory.wrapRipple(gel, 0x48FFFFFF, r);
        }
        if (ThemePaletteRegistry.isYorhaTheme(context)
                || ThemePaletteRegistry.isMagiTheme(context)) {
            float rDp = ThemePaletteRegistry.isMagiTheme(context) ? 2f : 4f;
            int sur = ThemePaletteRegistry.getSurfaceColor(context);
            Drawable pill = GlassDrawableFactory.createPillDrawable(
                    context,
                    isActive ? ThemePaletteRegistry.blendArgb(sur, accent, 0.16f) : sur,
                    isActive ? accent : ThemePaletteRegistry.getBorderColor(context),
                    isActive ? 1.3f : 1.0f,
                    rDp);
            return GlassDrawableFactory.wrapRipple(pill, ThemePaletteRegistry.withAlpha(accent, 0x38), rDp * d);
        }
        return null;
    }

    static Drawable createAeroModeSwitcherTrackDrawable(Context context) {
        if (!ThemePaletteRegistry.isAeroTheme(context)) return null;
        float d = ThemePaletteRegistry.density(context);
        return buildAeroGelLayer(
                20f * d,
                new int[]{0x660E446B, 0x4D07253D},
                Math.max(1, Math.round(1.0f * d)),
                0x73E0F7FF);
    }

    static Drawable createSkinFabTriggerDrawable(Context context) {
        float d = ThemePaletteRegistry.density(context);
        int accent = ThemePaletteRegistry.getPrimaryAccentColor(context);
        if (ThemePaletteRegistry.isAeroTheme(context)) {
            float r = 24f * d;
            LayerDrawable gel = buildAeroGelLayer(
                    r,
                    new int[]{0xCC22D3EE, 0xAA0284C7},
                    Math.max(2, Math.round(1.4f * d)),
                    0xD9FFFFFF);
            return GlassDrawableFactory.wrapRipple(gel, 0x55FFFFFF, r);
        }
        if (ThemePaletteRegistry.isYorhaTheme(context)
                || ThemePaletteRegistry.isMagiTheme(context)) {
            float rDp = ThemePaletteRegistry.isMagiTheme(context) ? 2f : 4f;
            Drawable box = GlassDrawableFactory.createPillDrawable(
                    context, ThemePaletteRegistry.getSurfaceColor(context), accent, 1.4f, rDp);
            return GlassDrawableFactory.wrapRipple(box, ThemePaletteRegistry.withAlpha(accent, 0x40), rDp * d);
        }
        return null;
    }

    static Drawable createSkinPaginationBarDrawable(Context context) {
        float d = ThemePaletteRegistry.density(context);
        if (ThemePaletteRegistry.isAeroTheme(context)) {
            return buildAeroGelLayer(
                    24f * d,
                    new int[]{0x8A0E466E, 0x6B092D47},
                    Math.max(1, Math.round(1.2f * d)),
                    0x8CE0F7FF);
        }
        if (ThemePaletteRegistry.isYorhaTheme(context)
                || ThemePaletteRegistry.isMagiTheme(context)) {
            float rDp = ThemePaletteRegistry.isMagiTheme(context) ? 2f : 4f;
            return GlassDrawableFactory.createPillDrawable(
                    context, ThemePaletteRegistry.getSurfaceColor(context),
                    ThemePaletteRegistry.getBorderColor(context), 1.1f, rDp);
        }
        return null;
    }

    static Drawable createSkinPerfectRatioPageDrawable(Context context, boolean isCenterIndicator) {
        float d = ThemePaletteRegistry.density(context);
        int accent = ThemePaletteRegistry.getPrimaryAccentColor(context);
        int surface = ThemePaletteRegistry.getSurfaceColor(context);
        if (ThemePaletteRegistry.isAeroTheme(context)) {
            float r = 22f * d;
            LayerDrawable gel = buildAeroGelLayer(
                    r,
                    isCenterIndicator ? new int[]{0xAA166396, 0x880B3B5E} : new int[]{0x880E466E, 0x6B092D47},
                    Math.max(1, Math.round((isCenterIndicator ? 1.3f : 1.1f) * d)),
                    isCenterIndicator ? 0xCCFFFFFF : 0x80E0F7FF);
            return isCenterIndicator ? gel : GlassDrawableFactory.wrapRipple(gel, 0x4DFFFFFF, r);
        }
        if (ThemePaletteRegistry.isYorhaTheme(context)
                || ThemePaletteRegistry.isMagiTheme(context)) {
            float rDp = ThemePaletteRegistry.isMagiTheme(context) ? 2f : 4f;
            Drawable tile = GlassDrawableFactory.createPillDrawable(
                    context,
                    isCenterIndicator ? ThemePaletteRegistry.getVoidColor(context) : surface,
                    isCenterIndicator ? accent : ThemePaletteRegistry.getBorderColor(context),
                    isCenterIndicator ? 1.3f : 1.0f,
                    rDp);
            return isCenterIndicator ? tile
                    : GlassDrawableFactory.wrapRipple(tile, ThemePaletteRegistry.withAlpha(accent, 0x38), rDp * d);
        }
        return null;
    }

    static Drawable createAeroBottomDockDrawable(Context context, String mode) {
        if (!ThemePaletteRegistry.isAeroTheme(context)) return null;
        float d = ThemePaletteRegistry.density(context);
        if (AppSettings.LAYOUT_COMPACT.equals(mode)) {
            float rPx = ThemePaletteRegistry.getThemeCornerRadiusDp(context, 24f) * d;
            return buildAeroGelLayer(
                    rPx,
                    new int[]{0xD90E476E, 0xC8062038},
                    Math.max(1, Math.round(1.3f * d)),
                    0x99E0F7FF);
        }
        boolean isShelf = AppSettings.LAYOUT_SHELF.equals(mode);
        return buildAeroGelLayer(
                0f,
                new int[]{isShelf ? 0xE80C466B : 0xF20B3D5E, 0xFA061E34},
                0,
                Color.TRANSPARENT);
    }

    static Drawable createAeroBottomDockItemIndicatorDrawable(Context context, float rPx, boolean isShelf) {
        if (!ThemePaletteRegistry.isAeroTheme(context)) return null;
        float d = ThemePaletteRegistry.density(context);
        return buildAeroGelLayer(
                rPx,
                new int[]{isShelf ? 0xBA22D3EE : 0xAA22D3EE, isShelf ? 0x850284C7 : 0x7A0284C7},
                Math.max(1, Math.round((isShelf ? 1.1f : 1.0f) * d)),
                isShelf ? 0xD9FFFFFF : 0xCCFFFFFF);
    }

    static Drawable createAeroModalItemSurfaceDrawable(Context context, float rDp) {
        if (!ThemePaletteRegistry.isAeroTheme(context)) return null;
        float d = ThemePaletteRegistry.density(context);
        return buildAeroGelLayer(
                rDp * d,
                new int[]{0x850E476E, 0x6B082D47},
                Math.max(1, Math.round(1.1f * d)),
                0x80E0F7FF);
    }

    static Drawable createSkinFoldedMenuPanelDrawable(Context context) {
        if (ThemePaletteRegistry.isAeroTheme(context)) {
            float d = ThemePaletteRegistry.density(context);
            return buildAeroGelLayer(
                    20f * d,
                    new int[]{0xC80E476E, 0xB0062038},
                    Math.max(1, Math.round(1.25f * d)),
                    0x99E0F7FF);
        }
        if (ThemePaletteRegistry.isYorhaTheme(context)
                || ThemePaletteRegistry.isMagiTheme(context)
                || ThemePaletteRegistry.isSakuraTheme(context)) {
            return GlassDrawableFactory.createPillDrawable(
                    context,
                    ThemePaletteRegistry.withAlpha(ThemePaletteRegistry.getSurfaceColor(context), 0xF2),
                    ThemePaletteRegistry.getBottomDockDividerColor(context),
                    1.1f,
                    ThemePaletteRegistry.getThemeCornerRadiusDp(context, 12f));
        }
        return null;
    }

    static Drawable createSkinPageIndicatorDrawable(Context context) {
        float d = ThemePaletteRegistry.density(context);
        if (ThemePaletteRegistry.isAeroTheme(context)) {
            return buildAeroGelLayer(
                    18f * d,
                    new int[]{0x9922D3EE, 0x660284C7},
                    Math.max(1, Math.round(1.2f * d)),
                    0xB3FFFFFF);
        }
        if (ThemePaletteRegistry.isYorhaTheme(context)
                || ThemePaletteRegistry.isMagiTheme(context)) {
            float rDp = ThemePaletteRegistry.getThemeCornerRadiusDp(context, 18f);
            return GlassDrawableFactory.createPillDrawable(
                    context,
                    ThemePaletteRegistry.getVoidColor(context),
                    ThemePaletteRegistry.getPrimaryAccentColor(context),
                    ThemePaletteRegistry.isMagiTheme(context) ? 1.4f : 1.2f,
                    rDp);
        }
        return null;
    }

    static Drawable createSkinPageButtonDrawable(Context context) {
        float d = ThemePaletteRegistry.density(context);
        int accent = ThemePaletteRegistry.getPrimaryAccentColor(context);
        if (ThemePaletteRegistry.isAeroTheme(context)) {
            LayerDrawable gel = buildAeroGelLayer(
                    18f * d,
                    new int[]{0x800E466E, 0x66092D47},
                    Math.max(1, Math.round(1.1f * d)),
                    0x80E0F7FF);
            return GlassDrawableFactory.wrapRipple(gel, 0x48FFFFFF, 18f * d);
        }
        if (ThemePaletteRegistry.isYorhaTheme(context)
                || ThemePaletteRegistry.isMagiTheme(context)) {
            float rDp = ThemePaletteRegistry.isMagiTheme(context) ? 2f : 4f;
            Drawable btn = GlassDrawableFactory.createPillDrawable(
                    context, ThemePaletteRegistry.getSurfaceColor(context),
                    ThemePaletteRegistry.getBorderColor(context), 1f, rDp);
            return GlassDrawableFactory.wrapRipple(btn, ThemePaletteRegistry.withAlpha(accent, 0x38), rDp * d);
        }
        return null;
    }

    static Drawable createSkinButtonDrawable(Context context, boolean isPrimaryAccent, boolean isActiveState) {
        float d = ThemePaletteRegistry.density(context);
        int accent = ThemePaletteRegistry.getPrimaryAccentColor(context);
        if (!id.shisen.app.ui.player.PlayerKeys.isTv() && ThemePaletteRegistry.isClassicTheme(context)) {
            float r = 22f * d;
            Drawable normal = isPrimaryAccent
                    ? GlassDrawableFactory.createPillDrawable(context, accent, accent, 0f, 22f)
                    : GlassDrawableFactory.createPillDrawable(
                    context,
                    isActiveState ? ThemePaletteRegistry.withAlpha(accent, 0x26) : 0xE610162A,
                    isActiveState ? accent : 0xFF233252,
                    isActiveState ? 1.2f : 1f, 22f);
            Drawable focused = GlassDrawableFactory.createPillDrawable(
                    context,
                    isPrimaryAccent ? accent : ThemePaletteRegistry.withAlpha(accent, 0x38),
                    isPrimaryAccent ? Color.WHITE : accent,
                    2.2f, 22f);
            return GlassDrawableFactory.wrapFocusRipple(
                    normal, focused,
                    isPrimaryAccent ? 0x40FFFFFF : ThemePaletteRegistry.withAlpha(accent, 0x38), r);
        }
        if (ThemePaletteRegistry.isAeroTheme(context)) {
            float r = 24f * d;
            int[] cols = isPrimaryAccent
                    ? new int[]{0xFF34D399, 0xFF06B6D4}
                    : (isActiveState ? new int[]{0x99166396, 0x780B3B5E} : new int[]{0x800D3B5C, 0x66062238});
            LayerDrawable normal = buildAeroGelLayer(
                    r, cols, Math.max(1, Math.round(1.2f * d)),
                    isPrimaryAccent ? 0xE6FFFFFF : (isActiveState ? 0xCC7DD3FC : 0x80E0F7FF));
            LayerDrawable focused = buildAeroGelLayer(
                    r, cols, Math.max(3, Math.round(2.2f * d)),
                    isPrimaryAccent ? Color.WHITE : accent);
            return GlassDrawableFactory.wrapFocusRipple(normal, focused, 0x4DFFFFFF, r);
        }
        if (ThemePaletteRegistry.isYorhaTheme(context)
                || ThemePaletteRegistry.isMagiTheme(context)) {
            float rDp = ThemePaletteRegistry.isMagiTheme(context) ? 2f : 4f;
            int sur = ThemePaletteRegistry.getSurfaceColor(context);
            Drawable normal = GlassDrawableFactory.createPillDrawable(
                    context,
                    isPrimaryAccent ? accent : (isActiveState ? ThemePaletteRegistry.blendArgb(sur, accent, 0.16f) : sur),
                    isPrimaryAccent ? accent : (isActiveState ? accent : ThemePaletteRegistry.getBorderColor(context)),
                    isActiveState ? 1.2f : 1.0f,
                    rDp);
            Drawable focused = GlassDrawableFactory.createPillDrawable(
                    context,
                    isPrimaryAccent ? accent : ThemePaletteRegistry.blendArgb(sur, accent, 0.28f),
                    isPrimaryAccent ? Color.WHITE : accent,
                    2.2f,
                    rDp);
            return GlassDrawableFactory.wrapFocusRipple(
                    normal, focused, ThemePaletteRegistry.withAlpha(accent, 0x38), rDp * d);
        }
        if (ThemePaletteRegistry.isSakuraTheme(context)) {
            float rDp = ThemePaletteRegistry.getThemeCornerRadiusDp(context, 16f);
            int sur = ThemePaletteRegistry.getSurfaceColor(context);
            Drawable normal = GlassDrawableFactory.createPillDrawable(
                    context,
                    isPrimaryAccent ? accent : (isActiveState ? ThemePaletteRegistry.blendArgb(sur, accent, 0.18f) : sur),
                    isPrimaryAccent ? accent : (isActiveState ? accent : ThemePaletteRegistry.getBorderColor(context)),
                    isActiveState ? 1.2f : 1.0f,
                    rDp);
            Drawable focused = GlassDrawableFactory.createPillDrawable(
                    context,
                    isPrimaryAccent ? ThemePaletteRegistry.blendArgb(accent, Color.WHITE, 0.14f)
                            : ThemePaletteRegistry.blendArgb(sur, accent, 0.28f),
                    isPrimaryAccent ? Color.WHITE : accent,
                    2.2f,
                    rDp);
            return GlassDrawableFactory.wrapFocusRipple(
                    normal, focused, ThemePaletteRegistry.withAlpha(accent, 0x40), rDp * d);
        }
        return null;
    }

    static Drawable createSkinIconButtonDrawable(Context context) {
        float d = ThemePaletteRegistry.density(context);
        int accent = ThemePaletteRegistry.getPrimaryAccentColor(context);
        if (ThemePaletteRegistry.isAeroTheme(context)) {
            float r = 16f * d;
            LayerDrawable gel = buildAeroGelLayer(
                    r,
                    new int[]{0x940E466E, 0x73092D47},
                    Math.max(1, Math.round(1.1f * d)),
                    0x80E0F7FF);
            return GlassDrawableFactory.wrapRipple(gel, 0x45FFFFFF, r);
        }
        if (ThemePaletteRegistry.isYorhaTheme(context)
                || ThemePaletteRegistry.isMagiTheme(context)) {
            float rDp = ThemePaletteRegistry.isMagiTheme(context) ? 2f : 4f;
            Drawable iconBox = GlassDrawableFactory.createPillDrawable(
                    context, ThemePaletteRegistry.getSurfaceColor(context),
                    ThemePaletteRegistry.getBorderColor(context), 1.1f, rDp);
            return GlassDrawableFactory.wrapRipple(iconBox, ThemePaletteRegistry.withAlpha(accent, 0x38), rDp * d);
        }
        return null;
    }

    static Drawable createAeroDialogPanelDrawable(Context context, float rDp) {
        if (!ThemePaletteRegistry.isAeroTheme(context)) return null;
        float d = ThemePaletteRegistry.density(context);
        return buildAeroGelLayer(
                rDp * d,
                new int[]{0xC80E476E, 0xB8062038},
                Math.max(1, Math.round(1.3f * d)),
                0x99E0F7FF);
    }

    static Drawable createSkinBadgeDrawable(Context context) {
        if (ThemePaletteRegistry.isAeroTheme(context)) {
            float d = ThemePaletteRegistry.density(context);
            return buildAeroGelLayer(
                    14f * d,
                    new int[]{0x990D4166, 0x78062038},
                    Math.max(1, Math.round(1f * d)),
                    0x80E0F7FF);
        }
        if (ThemePaletteRegistry.isYorhaTheme(context)
                || ThemePaletteRegistry.isMagiTheme(context)) {
            float rDp = ThemePaletteRegistry.getThemeCornerRadiusDp(context, 4f);
            int fill = ThemePaletteRegistry.isYorhaTheme(context)
                    ? ThemePaletteRegistry.withAlpha(ThemePaletteRegistry.getSurfaceColor(context), 0xE8)
                    : ThemePaletteRegistry.withAlpha(ThemePaletteRegistry.getVoidColor(context), 0xDE);
            return GlassDrawableFactory.createPillDrawable(
                    context, fill, ThemePaletteRegistry.getBorderColor(context),
                    ThemePaletteRegistry.isMagiTheme(context) ? 1.3f : 1f, rDp);
        }
        return null;
    }

    /** Lapisan gel glossy ala Frutiger Aero / Windows Vista dengan kilau putih lengkung dan rim aqua. */
    static LayerDrawable buildAeroGelLayer(float radius, int[] bgColors, int strokePx, int strokeColor) {
        GradientDrawable base = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, bgColors);
        base.setCornerRadius(radius);

        GradientDrawable gelShine = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x80FFFFFF, 0x33FFFFFF, 0x04FFFFFF, 0x14E0F7FF});
        gelShine.setCornerRadius(radius);
        if (strokePx > 0 && strokeColor != Color.TRANSPARENT) {
            gelShine.setStroke(strokePx, strokeColor);
        }
        return new LayerDrawable(new Drawable[]{base, gelShine});
    }

    /** Kanvas Frutiger Aero 2007: langit biru-aqua cerah + pita aurora emerald + orba kaca spekular. */
    private static final class AeroCanvasDrawable extends Drawable {
        private final float d;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private Shader skyShader;
        private Shader auroraTop;
        private Shader auroraBottom;

        AeroCanvasDrawable(float density) {
            this.d = Math.max(1f, density);
        }

        @Override
        protected void onBoundsChange(Rect b) {
            super.onBoundsChange(b);
            if (b.isEmpty()) return;
            float w = Math.max(1f, b.width());
            float h = Math.max(1f, b.height());
            skyShader = new LinearGradient(
                    0f, 0f, w * 0.45f, h,
                    new int[]{0xFF073B66, 0xFF0D698B, 0xFF0A4D6E, 0xFF062842},
                    new float[]{0f, 0.34f, 0.72f, 1f},
                    Shader.TileMode.CLAMP);
            auroraTop = new RadialGradient(
                    w * 0.82f, h * 0.14f, Math.max(w, h) * 0.58f,
                    new int[]{0x7834D399, 0x5238BDF8, 0x00073B66},
                    new float[]{0f, 0.46f, 1f},
                    Shader.TileMode.CLAMP);
            auroraBottom = new RadialGradient(
                    w * 0.16f, h * 0.78f, Math.max(w, h) * 0.56f,
                    new int[]{0x660EA5E9, 0x4514B8A6, 0x00062842},
                    new float[]{0f, 0.48f, 1f},
                    Shader.TileMode.CLAMP);
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.isEmpty()) return;
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(skyShader);
            canvas.drawRect(b, paint);
            for (Shader s : new Shader[]{auroraTop, auroraBottom}) {
                if (s != null) {
                    paint.setShader(s);
                    canvas.drawRect(b, paint);
                }
            }
            paint.setShader(null);
            // Orba kaca bokeh 3D khas Frutiger Aero
            float w = b.width();
            float h = b.height();
            float[][] bubbles = {
                    {0.15f, 0.19f, 44f}, {0.78f, 0.28f, 34f},
                    {0.62f, 0.68f, 52f}, {0.24f, 0.84f, 28f}, {0.86f, 0.82f, 22f}
            };
            for (float[] pt : bubbles) {
                float cx = b.left + w * pt[0];
                float cy = b.top + h * pt[1];
                float r = pt[2] * d;
                paint.setStyle(Paint.Style.FILL);
                paint.setShader(new RadialGradient(
                        cx - r * 0.25f, cy - r * 0.25f, r,
                        new int[]{0x38FFFFFF, 0x1AE0F7FF, 0x0838BDF8},
                        new float[]{0f, 0.55f, 1f},
                        Shader.TileMode.CLAMP));
                canvas.drawCircle(cx, cy, r, paint);
                paint.setShader(null);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(Math.max(1f, 1.2f * d));
                paint.setColor(0x52FFFFFF);
                canvas.drawCircle(cx, cy, r, paint);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(0x66FFFFFF);
                canvas.drawCircle(cx - r * 0.34f, cy - r * 0.34f, Math.max(2.2f, r * 0.19f), paint);
            }
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter cf) { paint.setColorFilter(cf); }
        @Override @SuppressWarnings("deprecation") public int getOpacity() { return PixelFormat.OPAQUE; }
    }

    /** Kanvas YoRHa Tactical HUD dengan kisi teknik dan tanda silang mikro. */
    private static final class TacticalGridCanvasDrawable extends Drawable {
        private final float d;
        private final Paint paint = new Paint();
        private BitmapShader shader;

        TacticalGridCanvasDrawable(float density) {
            this.d = Math.max(1f, density);
        }

        @Override
        public void draw(Canvas canvas) {
            if (shader == null) {
                int cell = Math.max(24, Math.round(28f * d));
                Bitmap bmp = Bitmap.createBitmap(cell, cell, Bitmap.Config.ARGB_8888);
                Canvas c = new Canvas(bmp);
                c.drawColor(0xFF11110E);
                Paint gp = new Paint();
                gp.setColor(0x1AE2D5B5);
                gp.setStrokeWidth(Math.max(1f, d * 0.8f));
                c.drawLine(0f, 0f, cell, 0f, gp);
                c.drawLine(0f, 0f, 0f, cell, gp);
                gp.setColor(0x38E2D5B5);
                c.drawRect(0f, 0f, Math.max(2f, 2.5f * d), Math.max(2f, 2.5f * d), gp);
                shader = new BitmapShader(bmp, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
                paint.setShader(shader);
            }
            canvas.drawRect(getBounds(), paint);
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter cf) { paint.setColorFilter(cf); }
        @Override @SuppressWarnings("deprecation") public int getOpacity() { return PixelFormat.OPAQUE; }
    }

    /** Kanvas Eva-01 Magi HUD: obsidian-violet gelap dengan kisi heksagonal & garis diagnostik bio-lime/violet. */
    private static final class MagiHexCanvasDrawable extends Drawable {
        private final float d;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private BitmapShader shader;

        MagiHexCanvasDrawable(float density) {
            this.d = Math.max(1f, density);
        }

        @Override
        public void draw(Canvas canvas) {
            if (shader == null) {
                float r = 16f * d;
                int w = Math.max(24, Math.round(3f * r));
                int h = Math.max(16, Math.round(1.73205f * r));
                Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                Canvas c = new Canvas(bmp);
                c.drawColor(0xFF090610);

                Paint hexPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
                hexPaint.setStyle(Paint.Style.STROKE);
                hexPaint.setStrokeWidth(Math.max(1f, 0.85f * d));
                hexPaint.setColor(0x26A855F7);

                float x0 = 0f;
                float x1 = w / 6f;
                float x2 = w * 0.5f;
                float x3 = w * (2f / 3f);
                float x4 = w;
                float yMid = h * 0.5f;

                c.drawLine(x0, yMid, x1, 0f, hexPaint);
                c.drawLine(x1, 0f, x2, 0f, hexPaint);
                c.drawLine(x2, 0f, x3, yMid, hexPaint);
                c.drawLine(x0, yMid, x1, h, hexPaint);
                c.drawLine(x1, h, x2, h, hexPaint);
                c.drawLine(x2, h, x3, yMid, hexPaint);
                c.drawLine(x3, yMid, x4, yMid, hexPaint);

                Paint limePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
                limePaint.setColor(0x36A3E635);
                float nodeR = Math.max(1f, 1.1f * d);
                c.drawCircle(x1, 0f, nodeR, limePaint);
                c.drawCircle(x3, yMid, nodeR, limePaint);

                shader = new BitmapShader(bmp, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
                paint.setShader(shader);
            }
            canvas.drawRect(getBounds(), paint);
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter cf) { paint.setColorFilter(cf); }
        @Override @SuppressWarnings("deprecation") public int getOpacity() { return PixelFormat.OPAQUE; }
    }
}
