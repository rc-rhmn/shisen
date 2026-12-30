package id.shisen.app.util;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.View;

import com.google.android.material.card.MaterialCardView;
import com.google.android.material.shape.CornerFamily;
import com.google.android.material.shape.RoundedCornerTreatment;
import com.google.android.material.shape.ShapeAppearanceModel;

/**
 * Pabrik drawable untuk frame kartu, scrim hero/poster, dan surface kartu settings
 * di seluruh varian tema Shisen.
 */
final class CardDrawableFactory {

    private CardDrawableFactory() {}

    static Drawable createTensuraPosterScrimDrawable() {
        return new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x00081834, 0x80081834, 0xEB081834}
        );
    }

    static Drawable createHeroHorizontalScrimDrawable(Context context) {
        if (context == null || ThemePaletteRegistry.isTensuraTheme(context)) {
            return createTensuraHeroHorizontalScrimDrawable();
        }
        int v = ThemePaletteRegistry.getVoidColor(context);
        return new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{ThemePaletteRegistry.withAlpha(v, 0xE6), ThemePaletteRegistry.withAlpha(v, 0x99), ThemePaletteRegistry.withAlpha(v, 0x1A)}
        );
    }

    static Drawable createHeroBottomScrimDrawable(Context context) {
        if (context == null || ThemePaletteRegistry.isTensuraTheme(context)) {
            return createFrostedHeroBottomScrimDrawable();
        }
        int v = ThemePaletteRegistry.getVoidColor(context);
        return new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{ThemePaletteRegistry.withAlpha(v, 0x00), ThemePaletteRegistry.withAlpha(v, 0x80), ThemePaletteRegistry.withAlpha(v, 0xD9)}
        );
    }

    static Drawable createTensuraHeroHorizontalScrimDrawable() {
        return new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xE606152D, 0x99081B38, 0x1A081B38}
        );
    }

    static Drawable createFrostedHeroBottomScrimDrawable() {
        return new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x00071122, 0x80071122, 0xD9071122}
        );
    }

    private static void ensureRoundedCornerFamily(MaterialCardView card) {
        ShapeAppearanceModel model = card.getShapeAppearanceModel();
        if (!(model.getTopRightCorner() instanceof RoundedCornerTreatment)
                || !(model.getBottomLeftCorner() instanceof RoundedCornerTreatment)) {
            card.setShapeAppearanceModel(
                    model.toBuilder().setAllCorners(CornerFamily.ROUNDED, card.getRadius()).build()
            );
        }
    }

    static void applyTensuraCardFrame(
            MaterialCardView card,
            Context context,
            boolean isHero) {
        if (card == null) return;
        ensureRoundedCornerFamily(card);
        float d = ThemePaletteRegistry.density(context);
        card.setRadius((isHero ? 16f : 14f) * d);
        card.setCardElevation(0f);
        card.setCardBackgroundColor(isHero ? 0xC4081A38 : 0xB8081834);
        card.setStrokeWidth(Math.max(1, Math.round((isHero ? 1.3f : 1.1f) * d)));
        card.setStrokeColor(isHero ? 0x884DC3FF : 0x664DC3FF);
        if (SaoDrawableFactory.isSaoAccentFrameForeground(card.getForeground())) {
            card.setForeground(null);
        }
    }

    static Drawable createLiquidGlassPosterScrimDrawable() {
        return new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x000A1322, 0x730B1526, 0xCC0D1829}
        );
    }

    static void applyLiquidGlassCardFrame(
            MaterialCardView card,
            Context context,
            boolean isHero) {
        if (card == null) return;
        ensureRoundedCornerFamily(card);
        float d = ThemePaletteRegistry.density(context);
        card.setRadius((isHero ? 18f : 16f) * d);
        card.setCardElevation(0f);
        if (!card.isFocused()) {
            card.setCardBackgroundColor(isHero ? 0x73121E33 : 0x6B121E33);
            card.setStrokeWidth(Math.max(1, Math.round(1.1f * d)));
            card.setStrokeColor(isHero ? 0x73FFFFFF : 0x59FFFFFF);
        }
        if (SaoDrawableFactory.isSaoAccentFrameForeground(card.getForeground())) {
            card.setForeground(null);
        }
    }

    static void applyClassicCardFrame(
            MaterialCardView card,
            Context context,
            boolean isHero) {
        if (card == null) return;
        ensureRoundedCornerFamily(card);
        float d = ThemePaletteRegistry.density(context);
        card.setRadius((isHero ? 16f : 12f) * d);
        card.setCardElevation((isHero ? 4f : 2f) * d);
        card.setCardBackgroundColor(0xFF10162A);
        card.setStrokeWidth(Math.max(1, Math.round(1f * d)));
        card.setStrokeColor(0xFF233252);
        if (SaoDrawableFactory.isSaoAccentFrameForeground(card.getForeground())) {
            card.setForeground(null);
        }
    }

    static void applyThemedCardFrame(
            MaterialCardView card,
            Context context,
            boolean isHero) {
        if (card == null || context == null) return;
        boolean isTv = id.shisen.app.ui.player.PlayerKeys.isTv();
        int surface = ThemePaletteRegistry.getSurfaceColor(context);
        int border = ThemePaletteRegistry.getBorderColor(context);
        if (!isTv && ThemePaletteRegistry.isMagiTheme(context)) {
            float d = ThemePaletteRegistry.density(context);
            float cutPx = (isHero ? 16f : 12f) * d;
            card.setShapeAppearanceModel(
                    card.getShapeAppearanceModel().toBuilder()
                            .setTopLeftCorner(CornerFamily.ROUNDED, 0f)
                            .setTopRightCorner(CornerFamily.CUT, cutPx)
                            .setBottomLeftCorner(CornerFamily.CUT, cutPx)
                            .setBottomRightCorner(CornerFamily.ROUNDED, 0f)
                            .build()
            );
            card.setCardElevation(0f);
            card.setCardBackgroundColor(surface);
            card.setStrokeWidth(Math.max(1, Math.round((isHero ? 1.5f : 1.15f) * d)));
            card.setStrokeColor(isHero ? 0xFFA3E635 : 0x66A3E635);
            if (SaoDrawableFactory.isSaoAccentFrameForeground(card.getForeground())) {
                card.setForeground(null);
            }
            return;
        }
        // Reset CornerFamily.CUT ke ROUNDED agar sudut terpotong tidak terbawa saat ganti tema
        ensureRoundedCornerFamily(card);
        if (ThemePaletteRegistry.isMobileSaoEnabled()) {
            SaoDrawableFactory.applySaoCardAccentFrame(card, context, surface, border, ThemePaletteRegistry.getPrimaryAccentColor(context), isHero);
        } else if (!isTv && ThemePaletteRegistry.isTensuraTheme(context)) {
            applyTensuraCardFrame(card, context, isHero);
        } else if (ThemePaletteRegistry.isLiquidGlassTheme(context)) {
            applyLiquidGlassCardFrame(card, context, isHero);
        } else if (!isTv && ThemePaletteRegistry.isClassicTheme(context)) {
            applyClassicCardFrame(card, context, isHero);
        } else if (!isTv && ThemePaletteRegistry.isAeroTheme(context)) {
            float d = ThemePaletteRegistry.density(context);
            card.setRadius((isHero ? 18f : 16f) * d);
            card.setCardElevation(0f);
            card.setCardBackgroundColor(isHero ? 0xA8125C8A : 0x990F4B73);
            card.setStrokeWidth(Math.max(1, Math.round(1.3f * d)));
            card.setStrokeColor(isHero ? 0xE0E0F7FF : 0xAAE0F7FF);
            if (SaoDrawableFactory.isSaoAccentFrameForeground(card.getForeground())) {
                card.setForeground(null);
            }
        } else if (!isTv && (ThemePaletteRegistry.isYorhaTheme(context) || ThemePaletteRegistry.isSakuraTheme(context))) {
            float d = ThemePaletteRegistry.density(context);
            float radDp = ThemePaletteRegistry.getThemeCornerRadiusDp(context, ThemePaletteRegistry.isSakuraTheme(context) ? (isHero ? 18f : 15f) : 4f);
            card.setRadius(radDp * d);
            card.setCardElevation(0f);
            card.setCardBackgroundColor(surface);
            card.setStrokeWidth(Math.max(1, Math.round((isHero ? 1.4f : 1.15f) * d)));
            card.setStrokeColor(isHero ? ThemePaletteRegistry.getPrimaryAccentColor(context) : border);
            if (SaoDrawableFactory.isSaoAccentFrameForeground(card.getForeground())) {
                card.setForeground(null);
            }
        } else {
            card.setCardBackgroundColor(surface);
            if (!card.isFocused()) {
                card.setStrokeColor(border);
            }
            if (SaoDrawableFactory.isSaoAccentFrameForeground(card.getForeground())) {
                card.setForeground(null);
            }
        }
    }

    static void applyThemedPosterVisuals(
            android.widget.ImageView posterView,
            View scrimView,
            Context context,
            float fadeRatio) {
        if (context == null) return;
        boolean isTv = id.shisen.app.ui.player.PlayerKeys.isTv();
        boolean sao = ThemePaletteRegistry.isMobileSaoEnabled();
        boolean tensura = !isTv && ThemePaletteRegistry.isTensuraTheme(context);
        boolean liquidGlass = !isTv && ThemePaletteRegistry.isLiquidGlassTheme(context);
        boolean aero = !isTv && ThemePaletteRegistry.isAeroTheme(context);

        if (posterView instanceof id.shisen.app.ui.widget.FadingPosterImageView) {
            ((id.shisen.app.ui.widget.FadingPosterImageView) posterView)
                    .setBottomFadeEnabled(tensura || liquidGlass || aero, fadeRatio);
        }
        if (scrimView != null) {
            if (tensura || liquidGlass || aero) {
                scrimView.setVisibility(View.GONE);
            } else {
                scrimView.setVisibility(View.VISIBLE);
                if (sao) {
                    scrimView.setBackground(SaoDrawableFactory.createSaoPosterScrimDrawable());
                } else {
                    int surf = ThemePaletteRegistry.getSurfaceColor(context);
                    scrimView.setBackground(new GradientDrawable(
                            GradientDrawable.Orientation.TOP_BOTTOM,
                            new int[]{0x00000000, ThemePaletteRegistry.withAlpha(surf, 0x88), surf}
                    ));
                }
            }
        }
    }

    static void applySettingsCardSurface(View card, Context context) {
        if (card == null || context == null) return;
        float d = ThemePaletteRegistry.density(context);
        int surface = ThemePaletteRegistry.getSurfaceColor(context);
        int border = ThemePaletteRegistry.getBorderColor(context);
        if (ThemePaletteRegistry.isMobileSaoEnabled()) {
            ThemeDialogStyler.applyBackgroundPreservingPadding(card,
                    GlassDrawableFactory.createPillDrawable(context, ThemePaletteRegistry.withAlpha(surface, 0xE6), ThemePaletteRegistry.withAlpha(border, 0xC8), 1f, 0f));
        } else if (ThemePaletteRegistry.isTensuraTheme(context)) {
            ThemeDialogStyler.applyBackgroundPreservingPadding(card,
                    GlassDrawableFactory.createPillDrawable(context, 0xB8081834, 0x664DC3FF, 1.1f, 12f));
        } else if (ThemePaletteRegistry.isLiquidGlassTheme(context)) {
            Drawable glass = GlassDrawableFactory.buildLiquidGlassLayer(
                    14f * d,
                    new int[]{0x73121E33, 0x590B1424},
                    Math.max(1, Math.round(1.1f * d)),
                    0x59FFFFFF);
            ThemeDialogStyler.applyBackgroundPreservingPadding(card, GlassDrawableFactory.wrapRipple(glass, ThemePaletteRegistry.withAlpha(ThemePaletteRegistry.getPrimaryAccentColor(context), 0x38), 14f * d));
        } else if (ThemePaletteRegistry.isAeroTheme(context)) {
            Drawable gel = GlassDrawableFactory.buildAeroGelLayer(
                    16f * d,
                    new int[]{0x940E476E, 0x780A3352},
                    Math.max(1, Math.round(1.2f * d)),
                    0x99E0F7FF);
            ThemeDialogStyler.applyBackgroundPreservingPadding(card, GlassDrawableFactory.wrapRipple(gel, ThemePaletteRegistry.withAlpha(ThemePaletteRegistry.getPrimaryAccentColor(context), 0x40), 16f * d));
        } else if (ThemePaletteRegistry.isYorhaTheme(context) || ThemePaletteRegistry.isMagiTheme(context)) {
            float rDp = ThemePaletteRegistry.isMagiTheme(context) ? 2f : 4f;
            ThemeDialogStyler.applyBackgroundPreservingPadding(card,
                    GlassDrawableFactory.wrapRipple(GlassDrawableFactory.createPillDrawable(context, surface, border, 1.1f, rDp),
                            ThemePaletteRegistry.withAlpha(ThemePaletteRegistry.getPrimaryAccentColor(context), 0x38), rDp * d));
        } else if (ThemePaletteRegistry.isSakuraTheme(context)) {
            float rDp = ThemePaletteRegistry.getThemeCornerRadiusDp(context, 15f);
            ThemeDialogStyler.applyBackgroundPreservingPadding(card,
                    GlassDrawableFactory.wrapRipple(GlassDrawableFactory.createPillDrawable(context, surface, border, 1.1f, rDp),
                            ThemePaletteRegistry.withAlpha(ThemePaletteRegistry.getPrimaryAccentColor(context), 0x38), rDp * d));
        } else {
            ThemeDialogStyler.applyBackgroundPreservingPadding(card,
                    GlassDrawableFactory.createPillDrawable(context, surface, border, 1f, 12f));
        }
    }
}
