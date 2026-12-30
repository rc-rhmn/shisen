package id.shisen.app.util;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;

import androidx.core.content.ContextCompat;

/**
 * Pabrik drawable prosedural untuk kanvas akar, header, lapisan kaca/gel (Liquid Glass,
 * Frutiger Aero, Tensura), tombol frosted, dock, dialog, dan fokus TV.
 */
final class GlassDrawableFactory {

    private GlassDrawableFactory() {}

    static Drawable createAuroraHeaderDrawable(Context context) {
        return createAuroraHeaderDrawable(context, 0);
    }

    static Drawable createAuroraHeaderDrawable(Context context, int topInsetPx) {
        int accent = ThemePaletteRegistry.getPrimaryAccentColor(context);
        int secondary = ThemePaletteRegistry.getSecondaryAccentColor(context);
        if (ThemePaletteRegistry.isMobileSaoEnabled()) {
            return new SaoDrawableFactory.SaoHeaderHudDrawable(
                    ThemePaletteRegistry.density(context), accent, secondary, Math.max(0, topInsetPx));
        }
        if (!id.shisen.app.ui.player.PlayerKeys.isTv() && ThemePaletteRegistry.isTensuraTheme(context)) {
            return new TensuraHeaderDrawable(ThemePaletteRegistry.density(context), accent, Math.max(0, topInsetPx));
        }
        if (!id.shisen.app.ui.player.PlayerKeys.isTv() && ThemePaletteRegistry.isLiquidGlassTheme(context)) {
            return new LiquidGlassHeaderDrawable(ThemePaletteRegistry.density(context));
        }
        Drawable skinHeader = SkinDrawableFactory.createSkinHeaderDrawable(context);
        if (skinHeader != null) {
            return skinHeader;
        }
        return new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{ThemePaletteRegistry.withAlpha(accent, 0x2A), ThemePaletteRegistry.withAlpha(secondary, 0x12), 0x00000000}
        );
    }

    /** Header kaca azure tembus pandang dengan garis glow cyan di tepi bawah untuk tema Tensura. */
    private static final class TensuraHeaderDrawable extends Drawable {
        private final float d;
        private final int accentColor;
        private final int topInsetPx;
        private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private android.graphics.Shader bgShader;
        private android.graphics.Shader glowShader;

        TensuraHeaderDrawable(float density, int accentColor, int topInsetPx) {
            this.d = Math.max(1f, density);
            this.accentColor = accentColor;
            this.topInsetPx = Math.max(0, topInsetPx);
        }

        @Override
        protected void onBoundsChange(android.graphics.Rect b) {
            super.onBoundsChange(b);
            if (b.isEmpty()) return;
            bgShader = new android.graphics.LinearGradient(
                    0f, b.top, 0f, b.bottom,
                    new int[]{0xE0050E22, 0xCC081834, 0x800A1B38},
                    new float[]{0f, 0.55f, 1f},
                    android.graphics.Shader.TileMode.CLAMP);
            glowShader = new android.graphics.LinearGradient(
                    b.left, 0f, b.right, 0f,
                    new int[]{0x2238BDF8, 0xCC4DC3FF, 0xFF7DD3FC, 0x6638BDF8},
                    new float[]{0f, 0.25f, 0.55f, 1f},
                    android.graphics.Shader.TileMode.CLAMP);
        }

        @Override
        public void draw(android.graphics.Canvas canvas) {
            android.graphics.Rect b = getBounds();
            if (b.isEmpty()) return;
            paint.setShader(bgShader);
            paint.setStyle(android.graphics.Paint.Style.FILL);
            canvas.drawRect(b, paint);
            paint.setShader(glowShader);
            float lineH = Math.max(1.5f, 1.8f * d);
            canvas.drawRect(b.left + 10f * d, b.bottom - lineH, b.right - 10f * d, b.bottom, paint);
            paint.setShader(null);
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(android.graphics.ColorFilter cf) { paint.setColorFilter(cf); }
        @Override @SuppressWarnings("deprecation") public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }

    static Drawable createLiquidGlassCanvasDrawable(Context context) {
        return new LiquidGlassCanvasDrawable();
    }

    static Drawable createRootCanvasDrawable(Context context) {
        if (context == null) return new LiquidGlassCanvasDrawable();
        boolean isTv = id.shisen.app.ui.player.PlayerKeys.isTv();
        if (!isTv && ThemePaletteRegistry.isMobileSaoEnabled()) {
            return SaoDrawableFactory.createSaoCanvasDrawable(context);
        }
        if (ThemePaletteRegistry.isLiquidGlassTheme(context)) {
            return createLiquidGlassCanvasDrawable(context);
        }
        Drawable skinCanvas = SkinDrawableFactory.createSkinRootCanvasDrawable(context);
        if (skinCanvas != null) {
            return skinCanvas;
        }
        Drawable fallback = ContextCompat.getDrawable(context, ThemePaletteRegistry.getCanvasBackgroundResId(context));
        return fallback != null ? fallback : new android.graphics.drawable.ColorDrawable(ThemePaletteRegistry.getVoidColor(context));
    }

    private static final class LiquidGlassCanvasDrawable extends Drawable {
        private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private android.graphics.Shader orbTopLeft;
        private android.graphics.Shader orbCenterRight;
        private android.graphics.Shader orbBottomLeft;

        @Override
        protected void onBoundsChange(android.graphics.Rect b) {
            super.onBoundsChange(b);
            if (b.isEmpty()) return;
            float w = Math.max(1f, b.width());
            float h = Math.max(1f, b.height());
            orbTopLeft = new android.graphics.RadialGradient(
                    w * 0.18f, h * 0.14f, Math.max(w, h) * 0.54f,
                    new int[]{0x8C06B6D4, 0x452563EB, 0x00060B14},
                    new float[]{0f, 0.45f, 1f},
                    android.graphics.Shader.TileMode.CLAMP);
            orbCenterRight = new android.graphics.RadialGradient(
                    w * 0.88f, h * 0.46f, Math.max(w, h) * 0.58f,
                    new int[]{0x7A3B82F6, 0x408B5CF6, 0x00060B14},
                    new float[]{0f, 0.5f, 1f},
                    android.graphics.Shader.TileMode.CLAMP);
            orbBottomLeft = new android.graphics.RadialGradient(
                    w * 0.25f, h * 0.86f, Math.max(w, h) * 0.52f,
                    new int[]{0x7338BDF8, 0x38312E81, 0x00060B14},
                    new float[]{0f, 0.48f, 1f},
                    android.graphics.Shader.TileMode.CLAMP);
        }

        @Override
        public void draw(android.graphics.Canvas canvas) {
            android.graphics.Rect b = getBounds();
            if (b.isEmpty()) return;
            paint.setShader(null);
            paint.setColor(0xFF060B14);
            canvas.drawRect(b, paint);
            for (android.graphics.Shader s : new android.graphics.Shader[]{orbTopLeft, orbCenterRight, orbBottomLeft}) {
                if (s != null) {
                    paint.setShader(s);
                    canvas.drawRect(b, paint);
                }
            }
            paint.setShader(null);
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(android.graphics.ColorFilter cf) { paint.setColorFilter(cf); }
        @Override @SuppressWarnings("deprecation") public int getOpacity() { return android.graphics.PixelFormat.OPAQUE; }
    }

    /** Header Liquid Glass dengan kilau spekular atas dan garis kristal bawah. */
    private static final class LiquidGlassHeaderDrawable extends Drawable {
        private final float d;
        private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private android.graphics.Shader bgShader;
        private android.graphics.Shader bottomLineShader;

        LiquidGlassHeaderDrawable(float density) {
            this.d = Math.max(1f, density);
        }

        @Override
        protected void onBoundsChange(android.graphics.Rect b) {
            super.onBoundsChange(b);
            if (b.isEmpty()) return;
            bgShader = new android.graphics.LinearGradient(
                    0f, b.top, 0f, b.bottom,
                    new int[]{0x8014233C, 0x590D182B, 0x2E08101C},
                    new float[]{0f, 0.55f, 1f},
                    android.graphics.Shader.TileMode.CLAMP);
            bottomLineShader = new android.graphics.LinearGradient(
                    b.left, 0f, b.right, 0f,
                    new int[]{0x1AFFFFFF, 0x73FFFFFF, 0x1AFFFFFF},
                    new float[]{0f, 0.5f, 1f},
                    android.graphics.Shader.TileMode.CLAMP);
        }

        @Override
        public void draw(android.graphics.Canvas canvas) {
            android.graphics.Rect b = getBounds();
            if (b.isEmpty()) return;
            paint.setShader(bgShader);
            canvas.drawRect(b, paint);
            paint.setShader(null);
            float lineH = Math.max(1f, d);
            paint.setColor(0x33FFFFFF);
            canvas.drawRect(b.left, b.top, b.right, b.top + lineH, paint);
            paint.setShader(bottomLineShader);
            canvas.drawRect(b.left, b.bottom - lineH, b.right, b.bottom, paint);
            paint.setShader(null);
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(android.graphics.ColorFilter cf) { paint.setColorFilter(cf); }
        @Override @SuppressWarnings("deprecation") public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }

    static Drawable createLiquidGlassFloatingPanelDrawable(Context context) {
        float d = ThemePaletteRegistry.density(context);
        return buildLiquidGlassLayer(
                24f * d,
                new int[]{0x8516243B, 0x6B0B1322},
                Math.max(2, Math.round(1.25f * d)),
                0x73FFFFFF
        );
    }

    static Drawable createSearchCapsuleDrawable(Context context) {
        float d = ThemePaletteRegistry.density(context);
        if (ThemePaletteRegistry.isMobileSaoEnabled()) {
            return createPillDrawable(context, ThemePaletteRegistry.getSaoSurfaceColor(), ThemePaletteRegistry.withAlpha(ThemePaletteRegistry.getSaoHairlineColor(), 0xAA), 1f, 0f);
        }
        if (ThemePaletteRegistry.isTensuraTheme(context)) {
            return createPillDrawable(context, 0xB8081834, 0x6638BDF8, 1.1f, 20f);
        }
        if (ThemePaletteRegistry.isLiquidGlassTheme(context)) {
            return buildLiquidGlassLayer(
                    20f * d,
                    new int[]{0x5C16243A, 0x450B1424},
                    Math.max(1, Math.round(1.1f * d)),
                    0x5EFFFFFF
            );
        }
        Drawable skinCapsule = SkinDrawableFactory.createSkinSearchCapsuleDrawable(context);
        if (skinCapsule != null) {
            return skinCapsule;
        }
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setCornerRadius(18f * d);
        gd.setColor(ThemePaletteRegistry.getSurfaceColor(context));
        gd.setStroke(Math.max(1, (int) (1f * d)), ThemePaletteRegistry.getBorderColor(context));
        return gd;
    }

    static Drawable createMobileGlassEpisodeTileDrawable(Context context, boolean isCurrent, boolean isWatched) {
        float d = ThemePaletteRegistry.density(context);
        float r = ThemePaletteRegistry.isLiquidGlassTheme(context) ? 12f * d
                : (ThemePaletteRegistry.isTensuraTheme(context) ? 10f * d
                : SkinDrawableFactory.getSkinEpisodeTileRadiusDp(context) * d);
        int accent = ThemePaletteRegistry.getPrimaryAccentColor(context);
        int surface = ThemePaletteRegistry.getSurfaceColor(context);
        int hpGreen = 0xFF22C55E;

        int fillColor;
        int strokePx;
        int strokeColor;
        if (isCurrent) {
            fillColor = ThemePaletteRegistry.withAlpha(ThemePaletteRegistry.blendArgb(surface, accent, 0.35f), 0xB8);
            strokePx = Math.max(2, Math.round(1.5f * d));
            strokeColor = accent;
        } else if (isWatched) {
            fillColor = ThemePaletteRegistry.withAlpha(ThemePaletteRegistry.blendArgb(surface, hpGreen, 0.12f), 0x8A);
            strokePx = Math.max(1, Math.round(1.0f * d));
            strokeColor = ThemePaletteRegistry.withAlpha(hpGreen, 0x80);
        } else {
            fillColor = ThemePaletteRegistry.withAlpha(surface, 0x99);
            strokePx = Math.max(1, Math.round(1.0f * d));
            strokeColor = ThemePaletteRegistry.blendArgb(0x44FFFFFF, accent, 0.45f);
        }

        GradientDrawable flatGlass = new GradientDrawable();
        flatGlass.setShape(GradientDrawable.RECTANGLE);
        flatGlass.setCornerRadius(r);
        if (ThemePaletteRegistry.isAeroTheme(context)) {
            return SkinDrawableFactory.createAeroEpisodeTileDrawable(
                    context, isCurrent, isWatched, r, strokePx, accent, surface, hpGreen);
        }
        if (ThemePaletteRegistry.isLiquidGlassTheme(context)) {
            int[] bgColors = isCurrent
                    ? new int[]{ThemePaletteRegistry.withAlpha(ThemePaletteRegistry.blendArgb(surface, accent, 0.35f), 0xB8), ThemePaletteRegistry.withAlpha(surface, 0x8C)}
                    : (isWatched
                    ? new int[]{ThemePaletteRegistry.withAlpha(ThemePaletteRegistry.blendArgb(surface, hpGreen, 0.14f), 0x8A), ThemePaletteRegistry.withAlpha(surface, 0x73)}
                    : new int[]{0x6B121E33, 0x520B1424});
            return wrapRipple(buildLiquidGlassLayer(r, bgColors, strokePx, isCurrent ? accent : (isWatched ? ThemePaletteRegistry.withAlpha(hpGreen, 0x80) : 0x59FFFFFF)),
                    ThemePaletteRegistry.withAlpha(accent, 0x38), r);
        }
        if (!isCurrent && !isWatched && (ThemePaletteRegistry.isYorhaTheme(context) || ThemePaletteRegistry.isMagiTheme(context) || ThemePaletteRegistry.isSakuraTheme(context))) {
            strokeColor = ThemePaletteRegistry.getBorderColor(context);
        }
        flatGlass.setColor(fillColor);
        flatGlass.setStroke(strokePx, strokeColor);
        return wrapRipple(flatGlass, ThemePaletteRegistry.withAlpha(accent, 0x38), r);
    }

    static Drawable createChipDrawable(Context context, boolean isSelected) {
        float d = ThemePaletteRegistry.density(context);
        int accent = ThemePaletteRegistry.getPrimaryAccentColor(context);
        int surface = ThemePaletteRegistry.getSurfaceColor(context);
        int border = ThemePaletteRegistry.getBorderColor(context);
        int focusStrokePx = Math.max(2, Math.round(2f * d));
        if (ThemePaletteRegistry.isMobileSaoEnabled()) {
            int fill = isSelected ? accent : ThemePaletteRegistry.getSaoElevatedColor();
            int stroke = isSelected ? accent : ThemePaletteRegistry.getSaoHairlineColor();
            Drawable normal = createPillDrawable(context, fill, stroke, isSelected ? 0f : 1f, 0f);
            Drawable focused = createPillDrawable(context, isSelected ? accent : ThemePaletteRegistry.withAlpha(accent, 0x26), isSelected ? Color.WHITE : accent, 2f, 0f);
            return wrapFocusRipple(normal, focused, ThemePaletteRegistry.withAlpha(accent, 0x33), 0f);
        }
        Drawable skinChip = SkinDrawableFactory.createSkinChipDrawable(context, isSelected);
        if (skinChip != null) {
            return skinChip;
        }
        if (ThemePaletteRegistry.isLiquidGlassTheme(context)) {
            float r = 16f * d;
            int[] cols = isSelected
                    ? new int[]{ThemePaletteRegistry.withAlpha(accent, 0xD9), ThemePaletteRegistry.withAlpha(accent, 0xA6)}
                    : new int[]{0x6B121E33, 0x520B1424};
            LayerDrawable normal = buildLiquidGlassLayer(r, cols, Math.max(1, Math.round(1.1f * d)), isSelected ? accent : 0x59FFFFFF);
            LayerDrawable focused = buildLiquidGlassLayer(r, cols, focusStrokePx, isSelected ? Color.WHITE : accent);
            return wrapFocusRipple(normal, focused, ThemePaletteRegistry.withAlpha(accent, 0x38), r);
        }
        if (ThemePaletteRegistry.isTensuraTheme(context)) {
            float rDp = 16f;
            Drawable normal = createPillDrawable(context, isSelected ? accent : 0xB8081834, isSelected ? accent : 0x664DC3FF, isSelected ? 0f : 1.1f, rDp);
            Drawable focused = createPillDrawable(context, isSelected ? accent : ThemePaletteRegistry.withAlpha(accent, 0x2E), isSelected ? Color.WHITE : accent, 2f, rDp);
            return wrapFocusRipple(normal, focused, ThemePaletteRegistry.withAlpha(accent, 0x38), rDp * d);
        }
        float rDp = ThemePaletteRegistry.getThemeCornerRadiusDp(context, 16f);
        Drawable normal = createPillDrawable(context, isSelected ? accent : surface, isSelected ? accent : border, isSelected ? 0f : 1.1f, rDp);
        Drawable focused = createPillDrawable(context, isSelected ? accent : ThemePaletteRegistry.withAlpha(accent, 0x26), isSelected ? Color.WHITE : accent, 2f, rDp);
        return wrapFocusRipple(normal, focused, ThemePaletteRegistry.withAlpha(accent, 0x33), rDp * d);
    }

    static Drawable createMenuPillDrawable(Context context, boolean isActive) {
        float d = ThemePaletteRegistry.density(context);
        int accent = ThemePaletteRegistry.getPrimaryAccentColor(context);
        if (ThemePaletteRegistry.isMobileSaoEnabled()) {
            float r = 0f;
            int surface = ThemePaletteRegistry.getSaoSurfaceColor();
            int elevated = ThemePaletteRegistry.getSaoElevatedColor();
            int hairline = ThemePaletteRegistry.getSaoHairlineColor();
            GradientDrawable gd = new GradientDrawable();
            gd.setCornerRadius(r);
            if (isActive) {
                gd.setColor(ThemePaletteRegistry.blendArgb(elevated, accent, 0.14f));
                gd.setStroke(Math.max(1, Math.round(1.2f * d)), accent);
            } else {
                gd.setColor(surface);
                gd.setStroke(Math.max(1, Math.round(0.9f * d)), ThemePaletteRegistry.withAlpha(hairline, 0xB8));
            }
            return wrapRipple(gd, ThemePaletteRegistry.withAlpha(accent, 0x33), r);
        }
        if (ThemePaletteRegistry.isLiquidGlassTheme(context)) {
            float r = 18f * d;
            LayerDrawable glass = buildLiquidGlassLayer(
                    r,
                    isActive
                            ? new int[]{0x5267E8F9, 0x2E38BDF8}
                            : new int[]{0x2EFFFFFF, 0x14FFFFFF},
                    Math.max(1, Math.round((isActive ? 1.3f : 1.0f) * d)),
                    isActive ? 0xA6FFFFFF : 0x45FFFFFF
            );
            return wrapRipple(glass, 0x40FFFFFF, r);
        }
        Drawable skinPill = SkinDrawableFactory.createSkinMenuPillDrawable(context, isActive);
        if (skinPill != null) {
            return skinPill;
        }
        int surface = ThemePaletteRegistry.getSurfaceColor(context);
        int border = ThemePaletteRegistry.getBorderColor(context);

        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setCornerRadius(22f * d);
        if (isActive) {
            gd.setColor(ThemePaletteRegistry.withAlpha(ThemePaletteRegistry.blendArgb(surface, accent, 0.18f), 0xF5));
            gd.setStroke(Math.max(2, (int) (1.8f * d)), accent);
        } else {
            gd.setColor(ThemePaletteRegistry.withAlpha(surface, 0xEB));
            gd.setStroke(Math.max(1, (int) (1f * d)), border);
        }
        return wrapRipple(gd, ThemePaletteRegistry.withAlpha(accent, 0x33), 22f * d);
    }

    static Drawable createModeSwitcherTrackDrawable(Context context) {
        float d = ThemePaletteRegistry.density(context);
        if (ThemePaletteRegistry.isMobileSaoEnabled()) {
            return createPillDrawable(context, ThemePaletteRegistry.getSaoVoidColor(), ThemePaletteRegistry.withAlpha(ThemePaletteRegistry.getSaoHairlineColor(), 0xB8), 0.9f, 0f);
        }
        if (ThemePaletteRegistry.isLiquidGlassTheme(context)) {
            return buildLiquidGlassLayer(
                    18f * d,
                    new int[]{0x26FFFFFF, 0x10FFFFFF},
                    Math.max(1, Math.round(1.0f * d)),
                    0x45FFFFFF);
        }
        Drawable aeroTrack = SkinDrawableFactory.createAeroModeSwitcherTrackDrawable(context);
        if (aeroTrack != null) {
            return aeroTrack;
        }
        float rDp = ThemePaletteRegistry.getThemeCornerRadiusDp(context, 22f);
        int trackFill = ThemePaletteRegistry.withAlpha(ThemePaletteRegistry.blendArgb(ThemePaletteRegistry.getVoidColor(context), ThemePaletteRegistry.getSurfaceColor(context), 0.55f), 0xEB);
        return createPillDrawable(context, trackFill, ThemePaletteRegistry.getBorderColor(context), 1.0f, rDp);
    }

    static Drawable createFabTriggerDrawable(Context context) {
        float d = ThemePaletteRegistry.density(context);
        int accent = ThemePaletteRegistry.getPrimaryAccentColor(context);
        if (ThemePaletteRegistry.isMobileSaoEnabled()) {
            Drawable rect = createPillDrawable(context, ThemePaletteRegistry.getSaoSurfaceColor(), accent, 1.5f, 0f);
            return wrapRipple(rect, ThemePaletteRegistry.withAlpha(accent, 0x40), 0f);
        }
        if (ThemePaletteRegistry.isTensuraTheme(context)) {
            Drawable rect = createPillDrawable(context, 0xCC081834, ThemePaletteRegistry.withAlpha(accent, 0xCC), 1.4f, 12f);
            return wrapRipple(rect, ThemePaletteRegistry.withAlpha(accent, 0x4D), 12f * d);
        }
        if (ThemePaletteRegistry.isLiquidGlassTheme(context)) {
            float r = 24f * d;
            LayerDrawable glass = buildLiquidGlassLayer(
                    r,
                    new int[]{0x7A182A46, 0x590D182A},
                    Math.max(2, Math.round(1.3f * d)),
                    0x88FFFFFF
            );
            return wrapRipple(glass, 0x4DFFFFFF, r);
        }
        Drawable skinFab = SkinDrawableFactory.createSkinFabTriggerDrawable(context);
        if (skinFab != null) {
            return skinFab;
        }
        int surface = ThemePaletteRegistry.getSurfaceColor(context);

        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.OVAL);
        gd.setColor(ThemePaletteRegistry.withAlpha(surface, 0xE6));
        gd.setStroke(Math.max(2, (int) (1.5f * d)), ThemePaletteRegistry.withAlpha(accent, 0x88));

        GradientDrawable mask = new GradientDrawable();
        mask.setShape(GradientDrawable.OVAL);
        mask.setColor(Color.WHITE);
        return new RippleDrawable(ColorStateList.valueOf(ThemePaletteRegistry.withAlpha(accent, 0x4D)), gd, mask);
    }

    static Drawable createPaginationBarDrawable(Context context) {
        float d = ThemePaletteRegistry.density(context);
        if (ThemePaletteRegistry.isMobileSaoEnabled()) {
            return createPillDrawable(context, ThemePaletteRegistry.getSaoSurfaceColor(), ThemePaletteRegistry.getSaoHairlineColor(), 1f, 0f);
        }
        if (ThemePaletteRegistry.isTensuraTheme(context)) {
            return new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT);
        }
        if (ThemePaletteRegistry.isLiquidGlassTheme(context)) {
            return buildLiquidGlassLayer(
                    24f * d,
                    new int[]{0x66121F34, 0x4D0A1322},
                    Math.max(1, Math.round(1.1f * d)),
                    0x59FFFFFF
            );
        }
        Drawable skinBar = SkinDrawableFactory.createSkinPaginationBarDrawable(context);
        if (skinBar != null) {
            return skinBar;
        }
        int accent = ThemePaletteRegistry.getPrimaryAccentColor(context);
        int surface = ThemePaletteRegistry.getSurfaceColor(context);

        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setCornerRadius(24f * d);
        gd.setColor(ThemePaletteRegistry.withAlpha(surface, 0xE6));
        gd.setStroke(Math.max(2, (int) (1.5f * d)), ThemePaletteRegistry.withAlpha(accent, 0x80));
        return gd;
    }

    static Drawable createPerfectRatioPageDrawable(Context context, boolean isCenterIndicator) {
        float d = ThemePaletteRegistry.density(context);
        int accent = ThemePaletteRegistry.getPrimaryAccentColor(context);
        int surface = ThemePaletteRegistry.getSurfaceColor(context);
        if (ThemePaletteRegistry.isMobileSaoEnabled()) {
            Drawable tile = createPillDrawable(
                    context,
                    isCenterIndicator ? ThemePaletteRegistry.getSaoVoidColor() : ThemePaletteRegistry.withAlpha(ThemePaletteRegistry.getSaoSurfaceColor(), 0xE8),
                    isCenterIndicator ? ThemePaletteRegistry.withAlpha(accent, 0x99) : ThemePaletteRegistry.getSaoHairlineColor(),
                    isCenterIndicator ? 1.2f : 1f,
                    0f);
            return isCenterIndicator ? tile : wrapRipple(tile, ThemePaletteRegistry.withAlpha(accent, 0x38), 0f);
        }
        if (ThemePaletteRegistry.isTensuraTheme(context)) {
            Drawable tile = createPillDrawable(
                    context,
                    isCenterIndicator ? 0xE60D284D : 0xCC071630,
                    isCenterIndicator ? accent : 0x664DC3FF,
                    isCenterIndicator ? 1.3f : 1.1f,
                    12f);
            return isCenterIndicator ? tile : wrapRipple(tile, ThemePaletteRegistry.withAlpha(accent, 0x40), 12f * d);
        }
        if (ThemePaletteRegistry.isLiquidGlassTheme(context)) {
            float r = 22f * d;
            LayerDrawable glass = buildLiquidGlassLayer(
                    r,
                    isCenterIndicator ? new int[]{0x73182A48, 0x590F1B30} : new int[]{0x66121F34, 0x4D0A1322},
                    Math.max(1, Math.round((isCenterIndicator ? 1.3f : 1.1f) * d)),
                    isCenterIndicator ? 0x88FFFFFF : 0x59FFFFFF
            );
            return isCenterIndicator ? glass : wrapRipple(glass, 0x4DFFFFFF, r);
        }
        Drawable skinPage = SkinDrawableFactory.createSkinPerfectRatioPageDrawable(context, isCenterIndicator);
        if (skinPage != null) {
            return skinPage;
        }
        Drawable circle = createPillDrawable(
                context,
                ThemePaletteRegistry.withAlpha(surface, isCenterIndicator ? 0xF0 : 0xE6),
                ThemePaletteRegistry.withAlpha(accent, isCenterIndicator ? 0xAA : 0x73),
                isCenterIndicator ? 1.4f : 1.1f,
                22f);
        return isCenterIndicator ? circle : wrapRipple(circle, ThemePaletteRegistry.withAlpha(accent, 0x40), 22f * d);
    }

    static Drawable createBottomDockDrawable(Context context) {
        return createBottomDockDrawable(context, AppSettings.getUiLayoutMode(context));
    }

    static Drawable createBottomDockDrawable(Context context, String layoutMode) {
        String mode = AppSettings.normalizeUiLayoutMode(layoutMode);
        Drawable aeroDock = SkinDrawableFactory.createAeroBottomDockDrawable(context, mode);
        if (aeroDock != null) {
            return aeroDock;
        }
        if (AppSettings.LAYOUT_COMPACT.equals(mode)) {
            float d = ThemePaletteRegistry.density(context);
            float rDp = ThemePaletteRegistry.getThemeCornerRadiusDp(context, 24f);
            float rPx = rDp * d;
            if (ThemePaletteRegistry.isLiquidGlassTheme(context)) {
                return buildLiquidGlassLayer(
                        rPx,
                        new int[]{0xA6142238, 0x8C0A1220},
                        Math.max(1, Math.round(1.2f * d)),
                        0x73FFFFFF);
            }
            if (ThemePaletteRegistry.isTensuraTheme(context)) {
                return createPillDrawable(context, 0xE6081834, 0x884DC3FF, 1.2f, rDp);
            }
            if (ThemePaletteRegistry.isMobileSaoEnabled()) {
                return createPillDrawable(
                        context,
                        ThemePaletteRegistry.withAlpha(ThemePaletteRegistry.getSaoSurfaceColor(), 0xE6),
                        ThemePaletteRegistry.withAlpha(ThemePaletteRegistry.getPrimaryAccentColor(context), 0x73),
                        1.1f,
                        0f);
            }
            return createPillDrawable(
                    context,
                    ThemePaletteRegistry.withAlpha(ThemePaletteRegistry.getSurfaceColor(context), 0xE6),
                    ThemePaletteRegistry.getBottomDockDividerColor(context),
                    ThemePaletteRegistry.isMagiTheme(context) ? 1.4f : 1.1f,
                    rDp);
        }

        boolean isShelf = AppSettings.LAYOUT_SHELF.equals(mode);
        if (ThemePaletteRegistry.isLiquidGlassTheme(context)) {
            return buildLiquidGlassLayer(
                    0f,
                    new int[]{isShelf ? 0xA8122036 : 0xBF101C30, 0xCC08101C},
                    0,
                    Color.TRANSPARENT);
        }
        if (ThemePaletteRegistry.isTensuraTheme(context)) {
            return new GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{isShelf ? 0xDC081834 : 0xEE081834, 0xFA050E22});
        }
        if (ThemePaletteRegistry.isMobileSaoEnabled()) {
            return new GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{ThemePaletteRegistry.withAlpha(ThemePaletteRegistry.getSaoSurfaceColor(), 0xFA), ThemePaletteRegistry.withAlpha(ThemePaletteRegistry.getSaoVoidColor(), 0xFC)});
        }
        return new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{ThemePaletteRegistry.withAlpha(ThemePaletteRegistry.getSurfaceColor(context), isShelf ? 0xEA : 0xF8), ThemePaletteRegistry.withAlpha(ThemePaletteRegistry.getVoidColor(context), 0xFC)});
    }

    static Drawable createBottomDockItemIndicatorDrawable(Context context, String layoutMode) {
        String mode = AppSettings.normalizeUiLayoutMode(layoutMode);
        float d = ThemePaletteRegistry.density(context);
        int accent = ThemePaletteRegistry.getPrimaryAccentColor(context);

        if (AppSettings.LAYOUT_EDITORIAL.equals(mode)) {
            if (ThemePaletteRegistry.isLiquidGlassTheme(context)) {
                return buildLiquidGlassLayer(
                        ThemePaletteRegistry.getThemeCornerRadiusDp(context, 10f) * d,
                        new int[]{0x5267E8F9, 0x2E38BDF8},
                        Math.max(1, Math.round(1.1f * d)),
                        0x99FFFFFF);
            }
            float rDp = ThemePaletteRegistry.getThemeCornerRadiusDp(context, 4f);
            float rPx = rDp * d;
            GradientDrawable tintBg = new GradientDrawable();
            tintBg.setCornerRadius(rPx);
            tintBg.setColor(ThemePaletteRegistry.withAlpha(accent, ThemePaletteRegistry.isMagiTheme(context) ? 0x24 : 0x18));

            // Hindari garis lurus menabrak sudut membulat pada tema rounded
            if (rDp > 2f) {
                tintBg.setStroke(Math.max(1, Math.round(1.1f * d)), ThemePaletteRegistry.withAlpha(accent, 0x80));
                return tintBg;
            }

            GradientDrawable topRule = new GradientDrawable();
            topRule.setColor(accent);

            LayerDrawable layered = new LayerDrawable(new Drawable[]{tintBg, topRule});
            layered.setLayerGravity(1, android.view.Gravity.TOP);
            layered.setLayerHeight(1, Math.max(2, Math.round(2.5f * d)));
            return layered;
        }

        boolean isShelf = AppSettings.LAYOUT_SHELF.equals(mode);
        float rDp = ThemePaletteRegistry.getThemeCornerRadiusDp(context, isShelf ? 14f : 12f);
        float rPx = rDp * d;
        Drawable aeroInd = SkinDrawableFactory.createAeroBottomDockItemIndicatorDrawable(context, rPx, isShelf);
        if (aeroInd != null) {
            return aeroInd;
        }
        if (ThemePaletteRegistry.isLiquidGlassTheme(context)) {
            return buildLiquidGlassLayer(
                    rPx,
                    new int[]{isShelf ? 0x5967E8F9 : 0x4D67E8F9, isShelf ? 0x3338BDF8 : 0x2938BDF8},
                    Math.max(1, Math.round((isShelf ? 1.1f : 1.0f) * d)),
                    isShelf ? 0x99FFFFFF : 0x8CE0F7FF);
        }
        return createPillDrawable(
                context,
                ThemePaletteRegistry.withAlpha(accent, isShelf ? 0x2E : 0x26),
                ThemePaletteRegistry.withAlpha(accent, isShelf ? 0x8C : 0x73),
                isShelf ? 1.1f : 1.0f,
                rDp);
    }

    static Drawable createModalItemSurfaceDrawable(Context context, boolean selected, String layoutMode) {
        String mode = AppSettings.normalizeUiLayoutMode(layoutMode);
        if (selected) {
            return createBottomDockItemIndicatorDrawable(context, mode);
        }
        float d = ThemePaletteRegistry.density(context);
        boolean isCompact = AppSettings.LAYOUT_COMPACT.equals(mode);
        float rDp = ThemePaletteRegistry.getThemeCornerRadiusDp(context, isCompact ? 10f : 12f);
        Drawable aeroModal = SkinDrawableFactory.createAeroModalItemSurfaceDrawable(context, rDp);
        if (aeroModal != null) {
            return aeroModal;
        }
        if (ThemePaletteRegistry.isLiquidGlassTheme(context)) {
            return buildLiquidGlassLayer(
                    rDp * d,
                    new int[]{0x4D16243A, 0x380B1424},
                    Math.max(1, Math.round(1f * d)),
                    0x4DFFFFFF);
        }
        return createPillDrawable(
                context,
                ThemePaletteRegistry.withAlpha(ThemePaletteRegistry.getElevatedColor(context), 0xDC),
                ThemePaletteRegistry.getBottomDockDividerColor(context),
                1f,
                rDp);
    }

    static Drawable createFoldedMenuPanelDrawable(Context context) {
        if (ThemePaletteRegistry.isLiquidGlassTheme(context)) {
            return createLiquidGlassFloatingPanelDrawable(context);
        }
        return SkinDrawableFactory.createSkinFoldedMenuPanelDrawable(context);
    }

    static Drawable createPageIndicatorDrawable(Context context) {
        float d = ThemePaletteRegistry.density(context);
        if (ThemePaletteRegistry.isMobileSaoEnabled()) {
            return createPillDrawable(context, ThemePaletteRegistry.getSaoVoidColor(), ThemePaletteRegistry.withAlpha(ThemePaletteRegistry.getSaoHairlineColor(), 0x80), 1f, 0f);
        }
        if (ThemePaletteRegistry.isTensuraTheme(context)) {
            return createPillDrawable(context, 0xCC0D284D, 0xCC4DC3FF, 1.3f, 18f);
        }
        if (ThemePaletteRegistry.isLiquidGlassTheme(context)) {
            return buildLiquidGlassLayer(
                    18f * d,
                    new int[]{0x4D67E8F9, 0x2638BDF8},
                    Math.max(1, Math.round(1.1f * d)),
                    0x80FFFFFF
            );
        }
        Drawable skinInd = SkinDrawableFactory.createSkinPageIndicatorDrawable(context);
        if (skinInd != null) {
            return skinInd;
        }
        int accent = ThemePaletteRegistry.getPrimaryAccentColor(context);
        int surface = ThemePaletteRegistry.getSurfaceColor(context);

        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setCornerRadius(18f * d);
        gd.setColor(ThemePaletteRegistry.withAlpha(surface, 0xE6));
        gd.setStroke(Math.max(1, (int) (1.2f * d)), ThemePaletteRegistry.withAlpha(accent, 0x66));
        return gd;
    }

    static Drawable createPageButtonDrawable(Context context) {
        float d = ThemePaletteRegistry.density(context);
        int accent = ThemePaletteRegistry.getPrimaryAccentColor(context);
        if (ThemePaletteRegistry.isMobileSaoEnabled()) {
            Drawable btn = createPillDrawable(context, ThemePaletteRegistry.getSaoElevatedColor(), ThemePaletteRegistry.getSaoHairlineColor(), 1f, 0f);
            return wrapRipple(btn, ThemePaletteRegistry.withAlpha(accent, 0x38), 0f);
        }
        if (ThemePaletteRegistry.isTensuraTheme(context)) {
            Drawable pill = createPillDrawable(context, 0xCC071630, 0x664DC3FF, 1.1f, 18f);
            return wrapRipple(pill, ThemePaletteRegistry.withAlpha(accent, 0x4D), 18f * d);
        }
        if (ThemePaletteRegistry.isLiquidGlassTheme(context)) {
            LayerDrawable glass = buildLiquidGlassLayer(
                    18f * d,
                    new int[]{0x38FFFFFF, 0x1AFFFFFF},
                    Math.max(1, Math.round(1f * d)),
                    0x4DFFFFFF
            );
            return wrapRipple(glass, 0x40FFFFFF, 18f * d);
        }
        Drawable skinBtn = SkinDrawableFactory.createSkinPageButtonDrawable(context);
        if (skinBtn != null) {
            return skinBtn;
        }

        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setCornerRadius(20f * d);
        gd.setColor(ThemePaletteRegistry.withAlpha(accent, 0x1A));
        gd.setStroke(Math.max(1, (int) (1f * d)), ThemePaletteRegistry.withAlpha(accent, 0x40));
        return wrapRipple(gd, ThemePaletteRegistry.withAlpha(accent, 0x4D), 20f * d);
    }

    static Drawable createFrostedGlassButtonDrawable(Context context, boolean isPrimaryAccent, boolean isActiveState) {
        float d = ThemePaletteRegistry.density(context);
        int accent = ThemePaletteRegistry.getPrimaryAccentColor(context);
        if (ThemePaletteRegistry.isMobileSaoEnabled()) {
            float r = 0f;
            GradientDrawable gd = new GradientDrawable();
            gd.setCornerRadius(r);
            if (isPrimaryAccent) {
                gd.setColor(accent);
            } else if (isActiveState) {
                gd.setColor(ThemePaletteRegistry.blendArgb(ThemePaletteRegistry.getSaoSurfaceColor(), accent, 0.14f));
                gd.setStroke(Math.max(1, Math.round(1.2f * d)), accent);
            } else {
                gd.setColor(ThemePaletteRegistry.getSaoElevatedColor());
                gd.setStroke(Math.max(1, Math.round(1f * d)), ThemePaletteRegistry.getSaoHairlineColor());
            }
            return wrapRipple(gd, ThemePaletteRegistry.withAlpha(accent, 0x38), r);
        }
        if (ThemePaletteRegistry.isTensuraTheme(context)) {
            float r = 22f * d;
            Drawable normal;
            Drawable focused;
            if (isPrimaryAccent) {
                GradientDrawable gd = new GradientDrawable(
                        GradientDrawable.Orientation.LEFT_RIGHT,
                        new int[]{0xFF67E8F9, 0xFF4DC3FF, 0xFF38BDF8});
                gd.setCornerRadius(r);
                normal = gd;
                GradientDrawable fgd = new GradientDrawable(
                        GradientDrawable.Orientation.LEFT_RIGHT,
                        new int[]{0xFF67E8F9, 0xFF4DC3FF, 0xFF38BDF8});
                fgd.setCornerRadius(r);
                fgd.setStroke(Math.max(3, Math.round(2.2f * d)), Color.WHITE);
                focused = fgd;
            } else {
                normal = createPillDrawable(context, isActiveState ? ThemePaletteRegistry.withAlpha(accent, 0x38) : 0x99081834,
                        isActiveState ? accent : ThemePaletteRegistry.withAlpha(accent, 0x80), isActiveState ? 1.2f : 1.1f, 22f);
                focused = createPillDrawable(context, ThemePaletteRegistry.withAlpha(accent, 0x45), accent, 2.2f, 22f);
            }
            return wrapFocusRipple(normal, focused, isPrimaryAccent ? 0x40FFFFFF : ThemePaletteRegistry.withAlpha(accent, 0x40), r);
        }
        Drawable skinBtn = SkinDrawableFactory.createSkinButtonDrawable(context, isPrimaryAccent, isActiveState);
        if (skinBtn != null) {
            return skinBtn;
        }
        if (ThemePaletteRegistry.isLiquidGlassTheme(context)) {
            float radius = 24f * d;
            int[] normalColors = isPrimaryAccent
                    ? new int[]{0xB80EA5E9, 0x8F0284C7}
                    : (isActiveState
                    ? new int[]{0x7A163352, 0x5C0D1F38}
                    : new int[]{0x85121E33, 0x6B09111E});
            int normalStroke = isPrimaryAccent ? 0xCCFFFFFF : (isActiveState ? 0xCC67E8F9 : 0x73FFFFFF);
            int[] focusedColors = isPrimaryAccent
                    ? new int[]{0xD90EA5E9, 0xB80284C7}
                    : (isActiveState
                    ? new int[]{0x99193D63, 0x7A0E2440}
                    : new int[]{0xA6182B47, 0x850D1A2E});
            LayerDrawable normal = buildLiquidGlassLayer(
                    radius,
                    normalColors,
                    Math.max(1, Math.round((isPrimaryAccent ? 1.3f : 1.15f) * d)),
                    normalStroke);
            LayerDrawable focused = buildLiquidGlassLayer(
                    radius,
                    focusedColors,
                    Math.max(4, Math.round(2.4f * d)),
                    isPrimaryAccent ? Color.WHITE : 0xE6FFFFFF);
            return wrapFocusRipple(normal, focused, 0x4DFFFFFF, radius);
        }
        int surface = ThemePaletteRegistry.getSurfaceColor(context);
        float radius = 24f * d;

        LayerDrawable normal = buildGlassLayer(
                radius,
                isPrimaryAccent
                        ? new int[]{ThemePaletteRegistry.withAlpha(accent, 0x78), ThemePaletteRegistry.withAlpha(accent, 0x42)}
                        : (isActiveState
                        ? new int[]{ThemePaletteRegistry.withAlpha(accent, 0x38), ThemePaletteRegistry.withAlpha(surface, 0x99)}
                        : new int[]{ThemePaletteRegistry.withAlpha(surface, 0x99), ThemePaletteRegistry.withAlpha(ThemePaletteRegistry.getVoidColor(context), 0x88)}),
                Math.max(2, (int) (1.2f * d)),
                isPrimaryAccent ? ThemePaletteRegistry.withAlpha(accent, 0xE6) : (isActiveState ? ThemePaletteRegistry.withAlpha(accent, 0xAA) : 0x59FFFFFF)
        );
        LayerDrawable focused = buildGlassLayer(
                radius,
                isPrimaryAccent
                        ? new int[]{ThemePaletteRegistry.withAlpha(accent, 0x80), ThemePaletteRegistry.withAlpha(accent, 0x4D)}
                        : new int[]{ThemePaletteRegistry.withAlpha(accent, 0x4D), ThemePaletteRegistry.withAlpha(surface, 0xB3)},
                Math.max(4, (int) (2.5f * d)),
                isPrimaryAccent ? Color.WHITE : accent
        );

        return wrapFocusRipple(normal, focused, ThemePaletteRegistry.withAlpha(accent, 0x40), radius);
    }

    static Drawable createTvSettingsRowFocusDrawable(Context context) {
        int accent = ThemePaletteRegistry.getPrimaryAccentColor(context);
        float d = ThemePaletteRegistry.density(context);
        if (ThemePaletteRegistry.isLiquidGlassTheme(context)) {
            float r = 12f * d;
            Drawable normal = new GradientDrawable();
            Drawable focused = buildLiquidGlassLayer(
                    r,
                    new int[]{0x661A3659, 0x4D0F223B},
                    Math.max(2, Math.round(1.8f * d)),
                    0xD9FFFFFF);
            StateListDrawable sld = new StateListDrawable();
            sld.addState(new int[]{android.R.attr.state_focused}, focused);
            sld.addState(new int[]{}, normal);
            return wrapRipple(sld, 0x40FFFFFF, r);
        }
        Drawable normal = new GradientDrawable();
        Drawable focused = createPillDrawable(context, ThemePaletteRegistry.withAlpha(accent, 0x26), accent, 1.5f, 10f);
        StateListDrawable sld = new StateListDrawable();
        sld.addState(new int[]{android.R.attr.state_focused}, focused);
        sld.addState(new int[]{}, normal);
        return wrapRipple(sld, ThemePaletteRegistry.withAlpha(accent, 0x33), 10f * d);
    }

    static Drawable createFrostedGlassButtonDrawable(Context context, boolean isPrimaryAccent) {
        return createFrostedGlassButtonDrawable(context, isPrimaryAccent, isPrimaryAccent);
    }

    static Drawable createFrostedIconButtonDrawable(Context context) {
        float d = ThemePaletteRegistry.density(context);
        int accent = ThemePaletteRegistry.getPrimaryAccentColor(context);
        if (ThemePaletteRegistry.isMobileSaoEnabled()) {
            Drawable rect = createPillDrawable(
                    context, ThemePaletteRegistry.withAlpha(ThemePaletteRegistry.getSaoSurfaceColor(), 0xD9), ThemePaletteRegistry.getSaoHairlineColor(), 1.2f, 0f);
            return wrapRipple(rect, ThemePaletteRegistry.withAlpha(accent, 0x38), 0f);
        }
        if (ThemePaletteRegistry.isTensuraTheme(context)) {
            Drawable pill = createPillDrawable(context, 0xB8081834, 0x6638BDF8, 1.1f, 17f);
            return wrapRipple(pill, ThemePaletteRegistry.withAlpha(accent, 0x40), 17f * d);
        }
        Drawable skinIcon = SkinDrawableFactory.createSkinIconButtonDrawable(context);
        if (skinIcon != null) {
            return skinIcon;
        }
        if (ThemePaletteRegistry.isLiquidGlassTheme(context)) {
            float radius = 14f * d;
            LayerDrawable normal = buildLiquidGlassLayer(
                    radius,
                    new int[]{0x7A142238, 0x5C0A1322},
                    Math.max(1, Math.round(1.1f * d)),
                    0x6BFFFFFF);
            LayerDrawable focused = buildLiquidGlassLayer(
                    radius,
                    new int[]{0x99183454, 0x7A0F223B},
                    Math.max(3, Math.round(2.2f * d)),
                    0xE6FFFFFF);
            return wrapFocusRipple(normal, focused, 0x4DFFFFFF, radius);
        }
        int surface = ThemePaletteRegistry.getSurfaceColor(context);
        float radius = 12f * d;

        LayerDrawable normal = buildGlassLayer(
                radius,
                new int[]{ThemePaletteRegistry.withAlpha(surface, 0x8C), ThemePaletteRegistry.withAlpha(surface, 0x8C)},
                Math.max(1, (int) (1f * d)),
                0x40FFFFFF
        );
        LayerDrawable focused = buildGlassLayer(
                radius,
                new int[]{ThemePaletteRegistry.withAlpha(accent, 0x40), ThemePaletteRegistry.withAlpha(accent, 0x40)},
                Math.max(4, (int) (2.2f * d)),
                accent
        );

        return wrapFocusRipple(normal, focused, ThemePaletteRegistry.withAlpha(accent, 0x40), radius);
    }

    /** Lapisan Liquid Glass ala Apple: lensa bening dengan kilau spekular diagonal dan pantulan refraksi. */
    static LayerDrawable buildGlassLayer(float radius, int[] bgColors, int strokePx, int strokeColor) {
        GradientDrawable base = new GradientDrawable(GradientDrawable.Orientation.TL_BR, bgColors);
        base.setCornerRadius(radius);

        GradientDrawable sheen = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{0x45FFFFFF, 0x14FFFFFF, 0x00FFFFFF, 0x22FFFFFF}
        );
        sheen.setCornerRadius(radius);
        if (strokePx > 0 && strokeColor != Color.TRANSPARENT) {
            sheen.setStroke(strokePx, strokeColor);
        }
        return new LayerDrawable(new Drawable[]{base, sheen});
    }

    /** Lapisan kaca 3-lapis khusus LiquidGlass: bodi TL_BR + kilau diagonal + bevel spekular atas/kiri. */
    static LayerDrawable buildLiquidGlassLayer(float radius, int[] bgColors, int strokePx, int strokeColor) {
        GradientDrawable base = new GradientDrawable(GradientDrawable.Orientation.TL_BR, bgColors);
        base.setCornerRadius(radius);

        GradientDrawable sheen = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{0x30FFFFFF, 0x0CFFFFFF, 0x00FFFFFF, 0x1EFFFFFF}
        );
        sheen.setCornerRadius(radius);

        GradientDrawable bevel = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x66FFFFFF, 0x16FFFFFF, 0x00FFFFFF, 0x00FFFFFF}
        );
        bevel.setCornerRadius(radius);
        if (strokePx > 0 && strokeColor != Color.TRANSPARENT) {
            bevel.setStroke(strokePx, strokeColor);
        }
        return new LayerDrawable(new Drawable[]{base, sheen, bevel});
    }

    /** Delegasi ke {@link SkinDrawableFactory#buildAeroGelLayer} untuk kompatibilitas pemanggil internal. */
    static LayerDrawable buildAeroGelLayer(float radius, int[] bgColors, int strokePx, int strokeColor) {
        return SkinDrawableFactory.buildAeroGelLayer(radius, bgColors, strokePx, strokeColor);
    }

    static Drawable wrapFocusRipple(Drawable normal, Drawable focused, int rippleColor, float cornerRadiusPx) {
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_focused}, focused);
        states.addState(new int[]{}, normal);
        return wrapRipple(states, rippleColor, cornerRadiusPx);
    }

    static Drawable wrapRipple(Drawable content, int rippleColor, float cornerRadiusPx) {
        GradientDrawable mask = new GradientDrawable();
        mask.setShape(GradientDrawable.RECTANGLE);
        mask.setCornerRadius(cornerRadiusPx);
        mask.setColor(Color.WHITE);
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), content, mask);
    }

    static Drawable createPillDrawable(Context context, int fillColor, int strokeColor, float strokeDp, float radiusDp) {
        float d = ThemePaletteRegistry.density(context);
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(fillColor);
        if (strokeDp > 0 && strokeColor != Color.TRANSPARENT) {
            gd.setStroke(Math.max(1, (int) (strokeDp * d)), strokeColor);
        }
        gd.setCornerRadius(radiusDp * d);
        return gd;
    }

    static Drawable createDialogFrostDrawable(Context context) {
        String mode = AppSettings.getUiLayoutMode(context);
        boolean isTv = id.shisen.app.ui.player.PlayerKeys.isTv();
        boolean isEditorial = !isTv && AppSettings.LAYOUT_EDITORIAL.equals(mode);
        boolean isCompact = !isTv && AppSettings.LAYOUT_COMPACT.equals(mode);
        boolean isShelf = !isTv && AppSettings.LAYOUT_SHELF.equals(mode);
        float d = ThemePaletteRegistry.density(context);
        float rDp = ThemePaletteRegistry.getThemeCornerRadiusDp(context, isShelf ? 20f : (isCompact ? 14f : 16f));

        Drawable panel;
        if (ThemePaletteRegistry.isMobileSaoEnabled()) {
            panel = createPillDrawable(context, ThemePaletteRegistry.getSaoSurfaceColor(), ThemePaletteRegistry.withAlpha(ThemePaletteRegistry.getSaoHairlineColor(), 0xB3), 1f, 0f);
        } else if (ThemePaletteRegistry.isLiquidGlassTheme(context)) {
            panel = buildLiquidGlassLayer(
                    rDp * d,
                    new int[]{0xBD121E33, 0xA609111E},
                    Math.max(1, Math.round((isCompact ? 1.1f : 1.3f) * d)),
                    0x7AFFFFFF);
        } else if (ThemePaletteRegistry.isAeroTheme(context)) {
            panel = SkinDrawableFactory.createAeroDialogPanelDrawable(context, rDp);
        } else {
            int strokeColor = (isShelf || (isEditorial && rDp > 2f))
                    ? ThemePaletteRegistry.withAlpha(ThemePaletteRegistry.getPrimaryAccentColor(context), 0x80)
                    : ThemePaletteRegistry.getBottomDockDividerColor(context);
            panel = createPillDrawable(
                    context,
                    ThemePaletteRegistry.withAlpha(ThemePaletteRegistry.getSurfaceColor(context), 0xF5),
                    strokeColor,
                    ThemePaletteRegistry.isMagiTheme(context) ? 1.4f : (isCompact ? 1.0f : 1.2f),
                    rDp);
        }

        if (isEditorial && rDp <= 2f) {
            GradientDrawable topRule = new GradientDrawable();
            topRule.setColor(ThemePaletteRegistry.getPrimaryAccentColor(context));
            LayerDrawable editorialPanel = new LayerDrawable(new Drawable[]{panel, topRule});
            editorialPanel.setLayerGravity(1, android.view.Gravity.TOP);
            editorialPanel.setLayerHeight(1, Math.max(2, Math.round(2.5f * d)));
            return editorialPanel;
        }
        return panel;
    }

    static Drawable createBadgeFrostDrawable(Context context) {
        if (ThemePaletteRegistry.isMobileSaoEnabled()) {
            return createPillDrawable(context, ThemePaletteRegistry.withAlpha(ThemePaletteRegistry.getSaoVoidColor(), 0xCC), ThemePaletteRegistry.withAlpha(ThemePaletteRegistry.getSaoHairlineColor(), 0x99), 1f, 0f);
        }
        if (ThemePaletteRegistry.isTensuraTheme(context)) {
            return createPillDrawable(context, 0xCC06142B, 0x664DC3FF, 1f, 12f);
        }
        if (ThemePaletteRegistry.isLiquidGlassTheme(context)) {
            float d = ThemePaletteRegistry.density(context);
            return buildLiquidGlassLayer(
                    12f * d,
                    new int[]{0x66121E33, 0x4D091220},
                    Math.max(1, Math.round(1f * d)),
                    0x52FFFFFF
            );
        }
        Drawable skinBadge = SkinDrawableFactory.createSkinBadgeDrawable(context);
        if (skinBadge != null) {
            return skinBadge;
        }
        return createPillDrawable(context, ThemePaletteRegistry.withAlpha(ThemePaletteRegistry.getVoidColor(context), 0xCC), ThemePaletteRegistry.getBorderColor(context), 1f, 6f);
    }

    static Drawable createDialogItemSelectorDrawable(Context context) {
        int accent = ThemePaletteRegistry.getPrimaryAccentColor(context);
        float d = ThemePaletteRegistry.density(context);
        float r = ThemePaletteRegistry.getThemeCornerRadiusDp(context, 10f) * d;
        StateListDrawable sld = new StateListDrawable();

        GradientDrawable pressed = new GradientDrawable();
        pressed.setColor(ThemePaletteRegistry.withAlpha(accent, 0x4D));
        pressed.setStroke(Math.max(1, (int) d), accent);
        pressed.setCornerRadius(r);
        sld.addState(new int[]{android.R.attr.state_pressed}, pressed);

        int[] focusAttrs = {
                android.R.attr.state_focused,
                android.R.attr.state_selected,
                android.R.attr.state_checked,
                android.R.attr.state_activated
        };
        for (int attr : focusAttrs) {
            GradientDrawable st = new GradientDrawable();
            st.setColor(ThemePaletteRegistry.withAlpha(accent, 0x26));
            st.setStroke(Math.max(1, (int) (1.2f * d)), accent);
            st.setCornerRadius(r);
            sld.addState(new int[]{attr}, st);
        }

        GradientDrawable normal = new GradientDrawable();
        normal.setColor(Color.TRANSPARENT);
        sld.addState(new int[]{}, normal);
        return sld;
    }

    static Drawable createRippleSeekDrawable(Context context, boolean isLeft) {
        int accent = ThemePaletteRegistry.getPrimaryAccentColor(context);
        float d = ThemePaletteRegistry.density(context);
        if (ThemePaletteRegistry.isMobileSaoEnabled()) {
            GradientDrawable gd = new GradientDrawable();
            gd.setCornerRadius(0f);
            gd.setColor(ThemePaletteRegistry.withAlpha(accent, 0x26));
            gd.setStroke(Math.max(1, (int) d), ThemePaletteRegistry.withAlpha(accent, 0x40));
            return gd;
        }
        float r = 120f * d;
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(ThemePaletteRegistry.withAlpha(accent, 0x26));
        gd.setStroke(Math.max(1, (int) d), ThemePaletteRegistry.withAlpha(accent, 0x40));
        gd.setCornerRadii(isLeft
                ? new float[]{0f, 0f, r, r, r, r, 0f, 0f}
                : new float[]{r, r, 0f, 0f, 0f, 0f, r, r});
        return gd;
    }

    static Drawable createExoButtonDrawable(Context context, boolean isCenterPlay) {
        int accent = ThemePaletteRegistry.getPrimaryAccentColor(context);
        int surface = ThemePaletteRegistry.getSurfaceColor(context);
        int voidColor = ThemePaletteRegistry.getVoidColor(context);
        float d = ThemePaletteRegistry.density(context);
        boolean sao = ThemePaletteRegistry.isMobileSaoEnabled();
        // Hilangkan border kotak di tombol play/pause center ExoPlayer agar tampil bersih di Mobile
        int shape = (sao && !isCenterPlay) ? GradientDrawable.RECTANGLE : GradientDrawable.OVAL;
        StateListDrawable sld = new StateListDrawable();

        GradientDrawable focused = new GradientDrawable();
        focused.setShape(shape);
        focused.setColor(ThemePaletteRegistry.blendArgb(surface, accent, 0.12f));
        focused.setStroke(Math.max(2, (int) (2f * d)), accent);
        sld.addState(new int[]{android.R.attr.state_focused}, focused);

        GradientDrawable pressed = new GradientDrawable();
        pressed.setShape(shape);
        pressed.setColor(ThemePaletteRegistry.withAlpha(accent, 0x33));
        sld.addState(new int[]{android.R.attr.state_pressed}, pressed);

        GradientDrawable normal = new GradientDrawable();
        normal.setShape(shape);
        if (!sao) {
            normal.setColor(ThemePaletteRegistry.withAlpha(voidColor, isCenterPlay ? 0xB8 : 0x52));
            normal.setStroke(Math.max(1, (int) d),
                    isCenterPlay ? ThemePaletteRegistry.withAlpha(accent, 0x55) : ThemePaletteRegistry.withAlpha(Color.WHITE, 0x24));
        } else {
            normal.setColor(Color.TRANSPARENT);
        }
        sld.addState(new int[]{}, normal);
        return sld;
    }

    static Drawable createTvFocusDrawable(Context context, boolean isNavRail) {
        int accent = ThemePaletteRegistry.getPrimaryAccentColor(context);
        float d = ThemePaletteRegistry.density(context);
        if (ThemePaletteRegistry.isLiquidGlassTheme(context)) {
            float r = (isNavRail ? 14f : 12f) * d;
            StateListDrawable sld = new StateListDrawable();
            sld.addState(new int[]{android.R.attr.state_pressed},
                    buildLiquidGlassLayer(r, new int[]{0x7367E8F9, 0x4D38BDF8}, Math.max(2, Math.round(1.5f * d)), 0xCCFFFFFF));
            if (isNavRail) {
                sld.addState(new int[]{android.R.attr.state_focused, android.R.attr.state_selected},
                        buildLiquidGlassLayer(r, new int[]{0x7A67E8F9, 0x5238BDF8}, Math.max(3, Math.round(2.4f * d)), 0xE6FFFFFF));
            }
            sld.addState(new int[]{android.R.attr.state_focused},
                    buildLiquidGlassLayer(r, new int[]{0x661C3B63, 0x4D0F2340},
                            Math.max(3, Math.round((isNavRail ? 2.4f : 2.2f) * d)), 0xD9FFFFFF));
            if (isNavRail) {
                sld.addState(new int[]{android.R.attr.state_selected},
                        buildLiquidGlassLayer(r, new int[]{0x4D67E8F9, 0x2938BDF8}, Math.max(1, Math.round(1.2f * d)), 0xCC67E8F9));
            }
            if (isNavRail) {
                GradientDrawable idle = new GradientDrawable();
                idle.setColor(Color.TRANSPARENT);
                idle.setCornerRadius(r);
                sld.addState(new int[]{}, idle);
            } else {
                sld.addState(new int[]{},
                        buildLiquidGlassLayer(r, new int[]{0x66121E33, 0x4D0A1322}, Math.max(1, Math.round(1.1f * d)), 0x59FFFFFF));
            }
            return sld;
        }
        float r = (isNavRail ? 12f : 10f) * d;
        StateListDrawable sld = new StateListDrawable();

        // 1. Pressed State
        GradientDrawable pressed = new GradientDrawable();
        pressed.setColor(ThemePaletteRegistry.withAlpha(accent, 0x4D));
        pressed.setStroke(Math.max(1, (int) (1.5f * d)), accent);
        pressed.setCornerRadius(r);
        sld.addState(new int[]{android.R.attr.state_pressed}, pressed);

        // 2. Focused & Selected (Peak Luminous Glass State for Rail)
        if (isNavRail) {
            GradientDrawable focusedSelected = new GradientDrawable();
            focusedSelected.setColor(ThemePaletteRegistry.withAlpha(accent, 0x55));
            focusedSelected.setStroke(Math.max(2, (int) (2.5f * d)), Color.WHITE);
            focusedSelected.setCornerRadius(r);
            sld.addState(new int[]{android.R.attr.state_focused, android.R.attr.state_selected}, focusedSelected);
        }

        // 3. Focused Only (Radiant Halo)
        GradientDrawable focused = new GradientDrawable();
        focused.setColor(ThemePaletteRegistry.withAlpha(accent, 0x38));
        focused.setStroke(Math.max(2, (int) ((isNavRail ? 2.5f : 2.2f) * d)), accent);
        focused.setCornerRadius(r);
        sld.addState(new int[]{android.R.attr.state_focused}, focused);

        // 4. Selected Only (Active Tab in Rail)
        if (isNavRail) {
            GradientDrawable selected = new GradientDrawable();
            selected.setColor(ThemePaletteRegistry.withAlpha(accent, 0x24));
            selected.setStroke(Math.max(1, (int) (1.2f * d)), accent);
            selected.setCornerRadius(r);
            sld.addState(new int[]{android.R.attr.state_selected}, selected);
        }

        // 5. Idle / Normal State
        GradientDrawable normal = new GradientDrawable();
        if (isNavRail) {
            normal.setColor(Color.TRANSPARENT);
        } else {
            // Frosted translucent glass pill for TV buttons
            normal.setColor(ThemePaletteRegistry.withAlpha(ThemePaletteRegistry.getSurfaceColor(context), 0x66));
            normal.setStroke(Math.max(1, (int) (1f * d)), ThemePaletteRegistry.withAlpha(ThemePaletteRegistry.getBorderColor(context), 0x99));
        }
        normal.setCornerRadius(r);
        sld.addState(new int[]{}, normal);
        return sld;
    }
}
