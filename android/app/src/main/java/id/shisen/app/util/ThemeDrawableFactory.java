package id.shisen.app.util;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.view.View;

/**
 * Facade pabrik drawable prosedural dan helper frame kartu/surface bertema
 * untuk seluruh varian tema Shisen.
 * Mendelegasikan implementasi ke {@link SaoDrawableFactory}, {@link GlassDrawableFactory},
 * dan {@link CardDrawableFactory}.
 */
public final class ThemeDrawableFactory {

    private ThemeDrawableFactory() {}

    /** Kanvas Gray Night Honeycomb bergaya SAO Mobile beraksen warna tema aktif via BitmapShader tiling. */
    public static Drawable createSaoCanvasDrawable(Context context) {
        return SaoDrawableFactory.createSaoCanvasDrawable(context);
    }

    /** Gradien scrim bawah poster agar menyatu ke latar kartu #191C22 tanpa garis navy. */
    public static Drawable createSaoPosterScrimDrawable() {
        return SaoDrawableFactory.createSaoPosterScrimDrawable();
    }

    /** Header atas HUD ala Sword Art Online (Mobile) atau aurora gradient (TV). */
    public static Drawable createAuroraHeaderDrawable(Context context) {
        return GlassDrawableFactory.createAuroraHeaderDrawable(context);
    }

    public static Drawable createAuroraHeaderDrawable(Context context, int topInsetPx) {
        return GlassDrawableFactory.createAuroraHeaderDrawable(context, topInsetPx);
    }

    /** Badge kategori aktif pada header SAO (rail vertikal kiri + sudut kanan-atas chamfered 45°). */
    public static Drawable createSaoHeaderBadgeDrawable(Context context) {
        return SaoDrawableFactory.createSaoHeaderBadgeDrawable(context);
    }

    /** Kapsul trigger & terminal pencarian pada header SAO (sudut chamfered 45°). */
    public static Drawable createSaoHeaderSearchDrawable(Context context, boolean isInputTerminal) {
        return SaoDrawableFactory.createSaoHeaderSearchDrawable(context, isInputTerminal);
    }

    /** Bentuk poligon chamfered 45° khas UI Aincrad SAO untuk header emblem, badge, dan trigger search. */
    public static Drawable createSaoChamferedDrawable(
            Context context,
            int fillColor,
            int strokeColor,
            int leftAccentColor,
            float bevelDp,
            float strokeDp,
            boolean withRipple) {
        return SaoDrawableFactory.createSaoChamferedDrawable(
                context, fillColor, strokeColor, leftAccentColor, bevelDp, strokeDp, withRipple);
    }

    /** Kanvas Liquid Glass: latar obsidian-slate dengan orb cahaya cyan & indigo agar kaca bening tampak membiaskan warna. */
    public static Drawable createLiquidGlassCanvasDrawable(Context context) {
        return GlassDrawableFactory.createLiquidGlassCanvasDrawable(context);
    }

    /** Kanvas akar tunggal (Single Entry Point) untuk semua tema aktif pada Activity root. */
    public static Drawable createRootCanvasDrawable(Context context) {
        return GlassDrawableFactory.createRootCanvasDrawable(context);
    }

    public static Drawable createLiquidGlassFloatingPanelDrawable(Context context) {
        return GlassDrawableFactory.createLiquidGlassFloatingPanelDrawable(context);
    }

    public static Drawable createSearchCapsuleDrawable(Context context) {
        return GlassDrawableFactory.createSearchCapsuleDrawable(context);
    }

    public static Drawable createSaoRecessedInputDrawable(Context context) {
        return SaoDrawableFactory.createSaoRecessedInputDrawable(context);
    }

    public static Drawable createSaoCircleBadgeDrawable(Context context, int fillColor, int ringColor, float strokeDp) {
        return SaoDrawableFactory.createSaoCircleBadgeDrawable(context, fillColor, ringColor, strokeDp);
    }

    public static Drawable createSaoSquareBadgeDrawable(Context context, int fillColor, int ringColor, float strokeDp) {
        return SaoDrawableFactory.createSaoSquareBadgeDrawable(context, fillColor, ringColor, strokeDp);
    }

    public static Drawable createSaoEpisodeTileDrawable(Context context, boolean isCurrent, boolean isWatched) {
        return SaoDrawableFactory.createSaoEpisodeTileDrawable(context, isCurrent, isWatched);
    }

    /** Tile episode flat frosted glass 0dp (atau rounded 10dp/12dp untuk Classic/Tensura/Liquid Glass). */
    public static Drawable createMobileGlassEpisodeTileDrawable(Context context, boolean isCurrent, boolean isWatched) {
        return GlassDrawableFactory.createMobileGlassEpisodeTileDrawable(context, isCurrent, isWatched);
    }

    /** Gradien scrim bawah poster untuk tema Tensura agar menyatu ke kaca azure #0A1B38. */
    public static Drawable createTensuraPosterScrimDrawable() {
        return CardDrawableFactory.createTensuraPosterScrimDrawable();
    }

    /** Scrim horizontal kiri->kanan untuk Hero Banner sesuai tema aktif. */
    public static Drawable createHeroHorizontalScrimDrawable(Context context) {
        return CardDrawableFactory.createHeroHorizontalScrimDrawable(context);
    }

    /** Scrim vignette bawah halus untuk Hero Banner sesuai tema aktif. */
    public static Drawable createHeroBottomScrimDrawable(Context context) {
        return CardDrawableFactory.createHeroBottomScrimDrawable(context);
    }

    /** Scrim horizontal kiri->kanan untuk Hero Banner Tensura agar teks kiri terbaca jelas di atas poster. */
    public static Drawable createTensuraHeroHorizontalScrimDrawable() {
        return CardDrawableFactory.createTensuraHeroHorizontalScrimDrawable();
    }

    /** Scrim vignette bawah halus agar teks metadata & tombol Hero tetap kontras di tema Tensura/Liquid Glass. */
    public static Drawable createFrostedHeroBottomScrimDrawable() {
        return CardDrawableFactory.createFrostedHeroBottomScrimDrawable();
    }

    /** Menerapkan frame rounded translucent azure glass + stroke cyan ala tema Tensura pada MaterialCardView. */
    public static void applyTensuraCardFrame(
            com.google.android.material.card.MaterialCardView card,
            Context context,
            boolean isHero) {
        CardDrawableFactory.applyTensuraCardFrame(card, context, isHero);
    }

    /** Scrim poster untuk tema Liquid Glass agar teks kartu bersih di atas kaca bening. */
    public static Drawable createLiquidGlassPosterScrimDrawable() {
        return CardDrawableFactory.createLiquidGlassPosterScrimDrawable();
    }

    /** Menerapkan frame kaca spekular Liquid Glass pada MaterialCardView. */
    public static void applyLiquidGlassCardFrame(
            com.google.android.material.card.MaterialCardView card,
            Context context,
            boolean isHero) {
        CardDrawableFactory.applyLiquidGlassCardFrame(card, context, isHero);
    }

    /** Memulihkan frame kartu Nordic Cold-Frost build awal Shisen (12dp/16dp rounded). */
    public static void applyClassicCardFrame(
            com.google.android.material.card.MaterialCardView card,
            Context context,
            boolean isHero) {
        CardDrawableFactory.applyClassicCardFrame(card, context, isHero);
    }

    /** Menerapkan frame kartu seragam sesuai 5 tema aktif di seluruh view & adapter (Single Source of Truth). */
    public static void applyThemedCardFrame(
            com.google.android.material.card.MaterialCardView card,
            Context context,
            boolean isHero) {
        CardDrawableFactory.applyThemedCardFrame(card, context, isHero);
    }

    /** Menyatukan gradasi scrim bawah & efek pudar poster (Tensura/Liquid Glass) di semua kartu. */
    public static void applyThemedPosterVisuals(
            android.widget.ImageView posterView,
            View scrimView,
            Context context,
            float fadeRatio) {
        CardDrawableFactory.applyThemedPosterVisuals(posterView, scrimView, context, fadeRatio);
    }

    /** Menyelaraskan kartu opsi pada Dedicated Settings View dengan bentuk & border tema aktif. */
    public static void applySettingsCardSurface(View card, Context context) {
        CardDrawableFactory.applySettingsCardSurface(card, context);
    }

    /** Menerapkan aksen garis vertikal kiri & siku L-bracket ala System Menu SAO pada MaterialCardView (0dp). */
    public static void applySaoCardAccentFrame(
            com.google.android.material.card.MaterialCardView card,
            Context context,
            int surface,
            int border,
            int accent,
            boolean isHero) {
        SaoDrawableFactory.applySaoCardAccentFrame(card, context, surface, border, accent, isHero);
    }

    public static Drawable createChipDrawable(Context context, boolean isSelected) {
        return GlassDrawableFactory.createChipDrawable(context, isSelected);
    }

    public static Drawable createMenuPillDrawable(Context context, boolean isActive) {
        return GlassDrawableFactory.createMenuPillDrawable(context, isActive);
    }

    /** Latar track kontainer switcher mode (tanpa ripple) mengikuti permukaan & border tema aktif. */
    public static Drawable createModeSwitcherTrackDrawable(Context context) {
        return GlassDrawableFactory.createModeSwitcherTrackDrawable(context);
    }

    public static Drawable createFabTriggerDrawable(Context context) {
        return GlassDrawableFactory.createFabTriggerDrawable(context);
    }

    public static Drawable createPaginationBarDrawable(Context context) {
        return GlassDrawableFactory.createPaginationBarDrawable(context);
    }

    /** Drawable individual tombol navigasi halaman rasio 1:1 (Left / Center / Right) selaras 5 tema. */
    public static Drawable createPerfectRatioPageDrawable(Context context, boolean isCenterIndicator) {
        return GlassDrawableFactory.createPerfectRatioPageDrawable(context, isCenterIndicator);
    }

    /** Drawable dedicated bottom navbar yang adaptif mengikuti 9 tema dan 3 layout alternatif Mobile. */
    public static Drawable createBottomDockDrawable(Context context) {
        return GlassDrawableFactory.createBottomDockDrawable(context);
    }

    public static Drawable createBottomDockDrawable(Context context, String layoutMode) {
        return GlassDrawableFactory.createBottomDockDrawable(context, layoutMode);
    }

    /** Drawable indikator item aktif bottom navbar sesuai gaya 3 layout alternatif + 9 tema. */
    public static Drawable createBottomDockItemIndicatorDrawable(Context context, String layoutMode) {
        return GlassDrawableFactory.createBottomDockItemIndicatorDrawable(context, layoutMode);
    }

    public static Drawable createModalItemSurfaceDrawable(Context context, boolean selected, String layoutMode) {
        return GlassDrawableFactory.createModalItemSurfaceDrawable(context, selected, layoutMode);
    }

    public static Drawable createFoldedMenuPanelDrawable(Context context) {
        return GlassDrawableFactory.createFoldedMenuPanelDrawable(context);
    }

    public static Drawable createPageIndicatorDrawable(Context context) {
        return GlassDrawableFactory.createPageIndicatorDrawable(context);
    }

    public static Drawable createPageButtonDrawable(Context context) {
        return GlassDrawableFactory.createPageButtonDrawable(context);
    }

    public static Drawable createDetailHeroScrimDrawable(Context context) {
        return SaoDrawableFactory.createDetailHeroScrimDrawable(context);
    }

    /**
     * Gradasi vertikal panel Detail Portrait Mobile: menyambung solid di akhir wallpaper 440dp lalu
     * memudar transparan penuh ke paling bawah agar latar honeycomb blur terlihat paling jelas.
     */
    public static Drawable createDetailScrollGradientDrawable(Context context) {
        return SaoDrawableFactory.createDetailScrollGradientDrawable(context);
    }

    /** Latar sidebar kiri landscape Mobile (adaptif mengikuti tema aktif + hairline kanan). */
    public static Drawable createSaoSideRailDrawable(Context context) {
        return SaoDrawableFactory.createSaoSideRailDrawable(context);
    }

    public static Drawable createDetailLandscapeScrimDrawable(Context context) {
        return SaoDrawableFactory.createDetailLandscapeScrimDrawable(context);
    }

    public static Drawable createFrostedGlassButtonDrawable(Context context, boolean isPrimaryAccent, boolean isActiveState) {
        return GlassDrawableFactory.createFrostedGlassButtonDrawable(context, isPrimaryAccent, isActiveState);
    }

    /** Background baris setting fokus TV (transparan normal, glow+border aksen saat menerima fokus D-pad). */
    public static Drawable createTvSettingsRowFocusDrawable(Context context) {
        return GlassDrawableFactory.createTvSettingsRowFocusDrawable(context);
    }

    public static Drawable createFrostedGlassButtonDrawable(Context context, boolean isPrimaryAccent) {
        return GlassDrawableFactory.createFrostedGlassButtonDrawable(context, isPrimaryAccent);
    }

    public static Drawable createFrostedIconButtonDrawable(Context context) {
        return GlassDrawableFactory.createFrostedIconButtonDrawable(context);
    }

    public static Drawable createPillDrawable(Context context, int fillColor, int strokeColor, float strokeDp, float radiusDp) {
        return GlassDrawableFactory.createPillDrawable(context, fillColor, strokeColor, strokeDp, radiusDp);
    }

    public static Drawable createDialogFrostDrawable(Context context) {
        return GlassDrawableFactory.createDialogFrostDrawable(context);
    }

    public static Drawable createBadgeFrostDrawable(Context context) {
        return GlassDrawableFactory.createBadgeFrostDrawable(context);
    }

    public static Drawable createDialogItemSelectorDrawable(Context context) {
        return GlassDrawableFactory.createDialogItemSelectorDrawable(context);
    }

    public static Drawable createRippleSeekDrawable(Context context, boolean isLeft) {
        return GlassDrawableFactory.createRippleSeekDrawable(context, isLeft);
    }

    public static Drawable createExoButtonDrawable(Context context, boolean isCenterPlay) {
        return GlassDrawableFactory.createExoButtonDrawable(context, isCenterPlay);
    }

    public static Drawable createTvFocusDrawable(Context context, boolean isNavRail) {
        return GlassDrawableFactory.createTvFocusDrawable(context, isNavRail);
    }
}
