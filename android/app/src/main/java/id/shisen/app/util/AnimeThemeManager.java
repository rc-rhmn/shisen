package id.shisen.app.util;

import android.app.Activity;
import android.content.Context;
import android.graphics.drawable.Drawable;
import android.view.View;

import id.shisen.app.R;

/**
 * Facade manajemen tema aplikasi Shisen.
 * Mendelegasikan registri palet ke {@link ThemePaletteRegistry},
 * pembuatan drawable prosedural ke {@link ThemeDrawableFactory},
 * dan styling dialog ke {@link ThemeDialogStyler}.
 */
public class AnimeThemeManager {

    public static final String THEME_NEON_BLUE = ThemePaletteRegistry.THEME_NEON_BLUE;
    public static final String THEME_CLASSIC = ThemePaletteRegistry.THEME_CLASSIC;
    public static final String THEME_TENSURA = ThemePaletteRegistry.THEME_TENSURA;
    public static final String THEME_LIQUID_GLASS = ThemePaletteRegistry.THEME_LIQUID_GLASS;
    public static final String THEME_AERO = ThemePaletteRegistry.THEME_AERO;
    public static final String THEME_YORHA = ThemePaletteRegistry.THEME_YORHA;
    public static final String THEME_SAKURA = ThemePaletteRegistry.THEME_SAKURA;
    public static final String THEME_MAGI = ThemePaletteRegistry.THEME_MAGI;
    public static final String THEME_OLED_BW = ThemePaletteRegistry.THEME_OLED_BW;

    public static int getThemeVersion() {
        return ThemePaletteRegistry.getThemeVersion();
    }

    public static boolean isMobileSaoEnabled() {
        return ThemePaletteRegistry.isMobileSaoEnabled();
    }

    public static boolean isTensuraTheme() {
        return ThemePaletteRegistry.isTensuraTheme();
    }

    public static boolean isTensuraTheme(Context context) {
        return ThemePaletteRegistry.isTensuraTheme(context);
    }

    public static boolean isLiquidGlassTheme() {
        return ThemePaletteRegistry.isLiquidGlassTheme();
    }

    public static boolean isLiquidGlassTheme(Context context) {
        return ThemePaletteRegistry.isLiquidGlassTheme(context);
    }

    public static boolean isClassicTheme() {
        return ThemePaletteRegistry.isClassicTheme();
    }

    public static boolean isClassicTheme(Context context) {
        return ThemePaletteRegistry.isClassicTheme(context);
    }

    public static boolean isAeroTheme(Context context) {
        return ThemePaletteRegistry.isAeroTheme(context);
    }

    public static boolean isYorhaTheme(Context context) {
        return ThemePaletteRegistry.isYorhaTheme(context);
    }

    public static boolean isSakuraTheme(Context context) {
        return ThemePaletteRegistry.isSakuraTheme(context);
    }

    public static boolean isMagiTheme(Context context) {
        return ThemePaletteRegistry.isMagiTheme(context);
    }

    public static boolean isOledTheme(Context context) {
        return ThemePaletteRegistry.isOledTheme(context);
    }

    public static int getOledCanvasBackgroundResId() {
        return R.drawable.bg_oled_canvas;
    }

    public static void reloadTheme(Context context) {
        ThemePaletteRegistry.reloadTheme(context);
    }

    public static String getTheme(Context context) {
        return ThemePaletteRegistry.getTheme(context);
    }

    public static void setTheme(Context context, String themeKey) {
        ThemePaletteRegistry.setTheme(context, themeKey);
    }

    public static int getCanvasBackgroundResId(Context context) {
        return ThemePaletteRegistry.getCanvasBackgroundResId(context);
    }

    public static int getCanvasBackgroundResIdForTheme(String theme) {
        return ThemePaletteRegistry.getCanvasBackgroundResIdForTheme(theme);
    }

    public static int getPrimaryAccentColor(Context context) {
        return ThemePaletteRegistry.getPrimaryAccentColor(context);
    }

    public static int getPrimaryAccentColorForTheme(String theme) {
        return ThemePaletteRegistry.getPrimaryAccentColorForTheme(theme);
    }

    public static int getSecondaryAccentColor(Context context) {
        return ThemePaletteRegistry.getSecondaryAccentColor(context);
    }

    public static int getSecondaryAccentColorForTheme(String theme) {
        return ThemePaletteRegistry.getSecondaryAccentColorForTheme(theme);
    }

    public static int getSurfaceColor(Context context) {
        return ThemePaletteRegistry.getSurfaceColor(context);
    }

    public static int getSurfaceColorForTheme(String theme) {
        return ThemePaletteRegistry.getSurfaceColorForTheme(theme);
    }

    public static int getBorderColor(Context context) {
        return ThemePaletteRegistry.getBorderColor(context);
    }

    public static int getBorderColorForTheme(String theme) {
        return ThemePaletteRegistry.getBorderColorForTheme(theme);
    }

    public static int getVoidColor(Context context) {
        return ThemePaletteRegistry.getVoidColor(context);
    }

    public static int getElevatedColor(Context context) {
        return ThemePaletteRegistry.getElevatedColor(context);
    }

    public static int getVoidColorForTheme(String theme) {
        return ThemePaletteRegistry.getVoidColorForTheme(theme);
    }

    public static int getSaoVoidColor() {
        return ThemePaletteRegistry.getSaoVoidColor();
    }

    public static int getSaoSurfaceColor() {
        return ThemePaletteRegistry.getSaoSurfaceColor();
    }

    public static int getSaoElevatedColor() {
        return ThemePaletteRegistry.getSaoElevatedColor();
    }

    public static int getSaoHairlineColor() {
        return ThemePaletteRegistry.getSaoHairlineColor();
    }

    public static int withAlpha(int color, int alpha) {
        return ThemePaletteRegistry.withAlpha(color, alpha);
    }

    public static int blendArgb(int color1, int color2, float ratio) {
        return ThemePaletteRegistry.blendArgb(color1, color2, ratio);
    }

    public static int getSaoHoneycombFacetColor(int accentColor) {
        return ThemePaletteRegistry.getSaoHoneycombFacetColor(accentColor);
    }

    public static int getSaoHoneycombStrokeColor(int accentColor) {
        return ThemePaletteRegistry.getSaoHoneycombStrokeColor(accentColor);
    }

    public static Drawable createSaoCanvasDrawable(Context context) {
        return ThemeDrawableFactory.createSaoCanvasDrawable(context);
    }

    public static Drawable createSaoPosterScrimDrawable() {
        return ThemeDrawableFactory.createSaoPosterScrimDrawable();
    }

    public static Drawable createAuroraHeaderDrawable(Context context) {
        return ThemeDrawableFactory.createAuroraHeaderDrawable(context);
    }

    public static Drawable createAuroraHeaderDrawable(Context context, int topInsetPx) {
        return ThemeDrawableFactory.createAuroraHeaderDrawable(context, topInsetPx);
    }

    public static int computeSaoHudTop(int topInsetPx, int totalHeightPx, float density) {
        return ThemePaletteRegistry.computeSaoHudTop(topInsetPx, totalHeightPx, density);
    }

    public static int getSaoHeaderGaugeEndColor(int accentColor, int secondaryColor) {
        return ThemePaletteRegistry.getSaoHeaderGaugeEndColor(accentColor, secondaryColor);
    }

    public static Drawable createSaoHeaderBadgeDrawable(Context context) {
        return ThemeDrawableFactory.createSaoHeaderBadgeDrawable(context);
    }

    public static Drawable createSaoHeaderSearchDrawable(Context context, boolean isInputTerminal) {
        return ThemeDrawableFactory.createSaoHeaderSearchDrawable(context, isInputTerminal);
    }

    public static Drawable createSaoChamferedDrawable(
            Context context,
            int fillColor,
            int strokeColor,
            int leftAccentColor,
            float bevelDp,
            float strokeDp,
            boolean withRipple) {
        return ThemeDrawableFactory.createSaoChamferedDrawable(
                context, fillColor, strokeColor, leftAccentColor, bevelDp, strokeDp, withRipple);
    }

    public static Drawable createLiquidGlassCanvasDrawable(Context context) {
        return ThemeDrawableFactory.createLiquidGlassCanvasDrawable(context);
    }

    public static Drawable createRootCanvasDrawable(Context context) {
        return ThemeDrawableFactory.createRootCanvasDrawable(context);
    }

    public static int getOnAccentTextColor(Context context) {
        return ThemePaletteRegistry.getOnAccentTextColor(context);
    }

    public static int getPrimaryButtonTextColor(Context context) {
        return ThemePaletteRegistry.getPrimaryButtonTextColor(context);
    }

    public static Drawable createLiquidGlassFloatingPanelDrawable(Context context) {
        return ThemeDrawableFactory.createLiquidGlassFloatingPanelDrawable(context);
    }

    public static Drawable createSearchCapsuleDrawable(Context context) {
        return ThemeDrawableFactory.createSearchCapsuleDrawable(context);
    }

    public static Drawable createSaoRecessedInputDrawable(Context context) {
        return ThemeDrawableFactory.createSaoRecessedInputDrawable(context);
    }

    public static Drawable createSaoCircleBadgeDrawable(Context context, int fillColor, int ringColor, float strokeDp) {
        return ThemeDrawableFactory.createSaoCircleBadgeDrawable(context, fillColor, ringColor, strokeDp);
    }

    public static Drawable createSaoSquareBadgeDrawable(Context context, int fillColor, int ringColor, float strokeDp) {
        return ThemeDrawableFactory.createSaoSquareBadgeDrawable(context, fillColor, ringColor, strokeDp);
    }

    public static Drawable createSaoEpisodeTileDrawable(Context context, boolean isCurrent, boolean isWatched) {
        return ThemeDrawableFactory.createSaoEpisodeTileDrawable(context, isCurrent, isWatched);
    }

    public static Drawable createMobileGlassEpisodeTileDrawable(Context context, boolean isCurrent, boolean isWatched) {
        return ThemeDrawableFactory.createMobileGlassEpisodeTileDrawable(context, isCurrent, isWatched);
    }

    public static Drawable createTensuraPosterScrimDrawable() {
        return ThemeDrawableFactory.createTensuraPosterScrimDrawable();
    }

    public static Drawable createHeroHorizontalScrimDrawable(Context context) {
        return ThemeDrawableFactory.createHeroHorizontalScrimDrawable(context);
    }

    public static Drawable createHeroBottomScrimDrawable(Context context) {
        return ThemeDrawableFactory.createHeroBottomScrimDrawable(context);
    }

    public static Drawable createTensuraHeroHorizontalScrimDrawable() {
        return ThemeDrawableFactory.createTensuraHeroHorizontalScrimDrawable();
    }

    public static Drawable createFrostedHeroBottomScrimDrawable() {
        return ThemeDrawableFactory.createFrostedHeroBottomScrimDrawable();
    }

    public static void applyTensuraCardFrame(
            com.google.android.material.card.MaterialCardView card,
            Context context,
            boolean isHero) {
        ThemeDrawableFactory.applyTensuraCardFrame(card, context, isHero);
    }

    public static Drawable createLiquidGlassPosterScrimDrawable() {
        return ThemeDrawableFactory.createLiquidGlassPosterScrimDrawable();
    }

    public static void applyLiquidGlassCardFrame(
            com.google.android.material.card.MaterialCardView card,
            Context context,
            boolean isHero) {
        ThemeDrawableFactory.applyLiquidGlassCardFrame(card, context, isHero);
    }

    public static void applyClassicCardFrame(
            com.google.android.material.card.MaterialCardView card,
            Context context,
            boolean isHero) {
        ThemeDrawableFactory.applyClassicCardFrame(card, context, isHero);
    }

    public static void applyThemedCardFrame(
            com.google.android.material.card.MaterialCardView card,
            Context context,
            boolean isHero) {
        ThemeDrawableFactory.applyThemedCardFrame(card, context, isHero);
    }

    public static void applyThemedPosterVisuals(
            android.widget.ImageView posterView,
            View scrimView,
            Context context,
            float fadeRatio) {
        ThemeDrawableFactory.applyThemedPosterVisuals(posterView, scrimView, context, fadeRatio);
    }

    public static void applySettingsCardSurface(View card, Context context) {
        ThemeDrawableFactory.applySettingsCardSurface(card, context);
    }

    public static void applySaoCardAccentFrame(
            com.google.android.material.card.MaterialCardView card,
            Context context,
            int surface,
            int border,
            int accent,
            boolean isHero) {
        ThemeDrawableFactory.applySaoCardAccentFrame(card, context, surface, border, accent, isHero);
    }

    public static Drawable createChipDrawable(Context context, boolean isSelected) {
        return ThemeDrawableFactory.createChipDrawable(context, isSelected);
    }

    public static Drawable createMenuPillDrawable(Context context, boolean isActive) {
        return ThemeDrawableFactory.createMenuPillDrawable(context, isActive);
    }

    public static Drawable createModeSwitcherTrackDrawable(Context context) {
        return ThemeDrawableFactory.createModeSwitcherTrackDrawable(context);
    }

    public static Drawable createFabTriggerDrawable(Context context) {
        return ThemeDrawableFactory.createFabTriggerDrawable(context);
    }

    public static Drawable createPaginationBarDrawable(Context context) {
        return ThemeDrawableFactory.createPaginationBarDrawable(context);
    }

    public static Drawable createPerfectRatioPageDrawable(Context context, boolean isCenterIndicator) {
        return ThemeDrawableFactory.createPerfectRatioPageDrawable(context, isCenterIndicator);
    }

    public static float getThemeCornerRadiusDp(Context context, float roundedDefaultDp) {
        return ThemePaletteRegistry.getThemeCornerRadiusDp(context, roundedDefaultDp);
    }

    public static float getThemeCornerRadiusDpForTheme(String theme, float roundedDefaultDp) {
        return ThemePaletteRegistry.getThemeCornerRadiusDpForTheme(theme, roundedDefaultDp);
    }

    public static Drawable createBottomDockDrawable(Context context) {
        return ThemeDrawableFactory.createBottomDockDrawable(context);
    }

    public static Drawable createBottomDockDrawable(Context context, String layoutMode) {
        return ThemeDrawableFactory.createBottomDockDrawable(context, layoutMode);
    }

    public static int getBottomDockDividerColor(Context context) {
        return ThemePaletteRegistry.getBottomDockDividerColor(context);
    }

    public static Drawable createBottomDockItemIndicatorDrawable(Context context, String layoutMode) {
        return ThemeDrawableFactory.createBottomDockItemIndicatorDrawable(context, layoutMode);
    }

    public static Drawable createModalItemSurfaceDrawable(Context context, boolean selected, String layoutMode) {
        return ThemeDrawableFactory.createModalItemSurfaceDrawable(context, selected, layoutMode);
    }

    public static Drawable createFoldedMenuPanelDrawable(Context context) {
        return ThemeDrawableFactory.createFoldedMenuPanelDrawable(context);
    }

    public static int getFoldedMenuScrimColor(Context context) {
        return ThemePaletteRegistry.getFoldedMenuScrimColor(context);
    }

    public static Drawable createPageIndicatorDrawable(Context context) {
        return ThemeDrawableFactory.createPageIndicatorDrawable(context);
    }

    public static Drawable createPageButtonDrawable(Context context) {
        return ThemeDrawableFactory.createPageButtonDrawable(context);
    }

    public static int getSaoDetailHeroTintColor(int accentColor) {
        return ThemePaletteRegistry.getSaoDetailHeroTintColor(accentColor);
    }

    public static int getSaoDetailMidTintColor(int accentColor) {
        return ThemePaletteRegistry.getSaoDetailMidTintColor(accentColor);
    }

    public static Drawable createDetailHeroScrimDrawable(Context context) {
        return ThemeDrawableFactory.createDetailHeroScrimDrawable(context);
    }

    public static Drawable createDetailScrollGradientDrawable(Context context) {
        return ThemeDrawableFactory.createDetailScrollGradientDrawable(context);
    }

    public static Drawable createSaoSideRailDrawable(Context context) {
        return ThemeDrawableFactory.createSaoSideRailDrawable(context);
    }

    public static Drawable createDetailLandscapeScrimDrawable(Context context) {
        return ThemeDrawableFactory.createDetailLandscapeScrimDrawable(context);
    }

    public static Drawable createFrostedGlassButtonDrawable(Context context, boolean isPrimaryAccent, boolean isActiveState) {
        return ThemeDrawableFactory.createFrostedGlassButtonDrawable(context, isPrimaryAccent, isActiveState);
    }

    public static Drawable createTvSettingsRowFocusDrawable(Context context) {
        return ThemeDrawableFactory.createTvSettingsRowFocusDrawable(context);
    }

    public static Drawable createFrostedGlassButtonDrawable(Context context, boolean isPrimaryAccent) {
        return ThemeDrawableFactory.createFrostedGlassButtonDrawable(context, isPrimaryAccent);
    }

    public static Drawable createFrostedIconButtonDrawable(Context context) {
        return ThemeDrawableFactory.createFrostedIconButtonDrawable(context);
    }

    public static int getSystemBarColor(Context context) {
        return ThemePaletteRegistry.getSystemBarColor(context);
    }

    public static int getSystemBarColorForTheme(Context context, String theme) {
        return ThemePaletteRegistry.getSystemBarColorForTheme(context, theme);
    }

    public static void showThemeSelectorDialog(Activity activity, Runnable onThemeChanged) {
        ThemeDialogStyler.showThemeSelectorDialog(activity, onThemeChanged);
    }

    public static void applyBackgroundPreservingPadding(View view, Drawable drawable) {
        ThemeDialogStyler.applyBackgroundPreservingPadding(view, drawable);
    }

    public static Drawable createPillDrawable(Context context, int fillColor, int strokeColor, float strokeDp, float radiusDp) {
        return ThemeDrawableFactory.createPillDrawable(context, fillColor, strokeColor, strokeDp, radiusDp);
    }

    public static Drawable createDialogFrostDrawable(Context context) {
        return ThemeDrawableFactory.createDialogFrostDrawable(context);
    }

    public static Drawable createBadgeFrostDrawable(Context context) {
        return ThemeDrawableFactory.createBadgeFrostDrawable(context);
    }

    public static Drawable createDialogItemSelectorDrawable(Context context) {
        return ThemeDrawableFactory.createDialogItemSelectorDrawable(context);
    }

    public static Drawable createRippleSeekDrawable(Context context, boolean isLeft) {
        return ThemeDrawableFactory.createRippleSeekDrawable(context, isLeft);
    }

    public static Drawable createExoButtonDrawable(Context context, boolean isCenterPlay) {
        return ThemeDrawableFactory.createExoButtonDrawable(context, isCenterPlay);
    }

    public static Drawable createTvFocusDrawable(Context context, boolean isNavRail) {
        return ThemeDrawableFactory.createTvFocusDrawable(context, isNavRail);
    }

    public static void applyCustomDialogTheme(View root, Context context) {
        ThemeDialogStyler.applyCustomDialogTheme(root, context);
    }
}
