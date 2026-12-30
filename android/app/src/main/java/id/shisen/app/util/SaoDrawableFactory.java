package id.shisen.app.util;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;

/**
 * Pabrik drawable prosedural khusus tema SAO Mobile (honeycomb, chamfered, HUD,
 * accent frame, side rail, dan scrim detail).
 */
final class SaoDrawableFactory {

    private SaoDrawableFactory() {}

    static Drawable createSaoCanvasDrawable(Context context) {
        return new SaoHoneycombDrawable(ThemePaletteRegistry.density(context), ThemePaletteRegistry.getPrimaryAccentColor(context));
    }

    static Drawable createSaoPosterScrimDrawable() {
        int surf = ThemePaletteRegistry.getSaoSurfaceColor();
        return new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x00000000, ThemePaletteRegistry.withAlpha(surf, 0x80), surf}
        );
    }

    private static final class SaoHoneycombDrawable extends Drawable {
        private static float cachedDensity = -1f;
        private static int cachedAccent = 0;
        private static android.graphics.BitmapShader cachedShader;
        private final float d;
        private final int accentColor;
        private final android.graphics.Paint fillPaint = new android.graphics.Paint();

        SaoHoneycombDrawable(float density, int accentColor) {
            this.d = Math.max(1f, density);
            this.accentColor = accentColor;
        }

        private void ensureShader() {
            if (cachedShader != null && Math.abs(cachedDensity - d) < 0.01f && cachedAccent == accentColor) {
                fillPaint.setShader(cachedShader);
                return;
            }
            // Ukuran tile genap agar simpul heksagon berulang mulus tanpa celah
            int hexW = Math.max(24, Math.round(26f * d));
            if ((hexW & 1) != 0) hexW++;
            float ry = (float) (hexW / Math.sqrt(3.0));
            int tileH = Math.max(36, Math.round(3f * ry));
            if ((tileH & 1) != 0) tileH++;

            float hw = hexW / 2f;
            float segY = tileH / 3f;
            float halfH = tileH / 2f;

            android.graphics.Bitmap bmp = android.graphics.Bitmap.createBitmap(
                    hexW, tileH, android.graphics.Bitmap.Config.ARGB_8888);
            android.graphics.Canvas c = new android.graphics.Canvas(bmp);
            c.drawColor(ThemePaletteRegistry.getSaoVoidColor());

            android.graphics.Paint facetPaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            facetPaint.setStyle(android.graphics.Paint.Style.FILL);
            facetPaint.setColor(ThemePaletteRegistry.withAlpha(ThemePaletteRegistry.getSaoHoneycombFacetColor(accentColor), 0x59));
            facetPaint.setMaskFilter(new android.graphics.BlurMaskFilter(
                    Math.max(2f, 2.2f * d), android.graphics.BlurMaskFilter.Blur.NORMAL));

            android.graphics.Paint strokePaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            strokePaint.setStyle(android.graphics.Paint.Style.STROKE);
            strokePaint.setStrokeWidth(Math.max(1.2f, 1.15f * d));
            // Opacity rendah (~32%) agar pola beraksen tema tetap terasa tanpa mencuri fokus dari katalog
            strokePaint.setColor(ThemePaletteRegistry.withAlpha(ThemePaletteRegistry.getSaoHoneycombStrokeColor(accentColor), 0x52));
            strokePaint.setMaskFilter(new android.graphics.BlurMaskFilter(
                    Math.max(1.8f, 1.8f * d), android.graphics.BlurMaskFilter.Blur.NORMAL));

            // Sorot halus faset tengah + salinan horizontal periodik agar halo blur tanpa garis tile
            float[] facetX = {hw - hexW, hw, hw + hexW};
            for (float fx : facetX) {
                c.drawPath(buildHexPath(fx, halfH, hw, segY), facetPaint);
            }

            float[][] centers = {
                    {hw, halfH},
                    {-hw, halfH}, {hexW + hw, halfH},
                    {hw, -halfH}, {hw, tileH + halfH},
                    {0f, 0f}, {hexW, 0f},
                    {0f, tileH}, {hexW, tileH}
            };
            for (float[] pt : centers) {
                c.drawPath(buildHexPath(pt[0], pt[1], hw, segY), strokePaint);
            }

            cachedShader = new android.graphics.BitmapShader(
                    bmp, android.graphics.Shader.TileMode.REPEAT, android.graphics.Shader.TileMode.REPEAT);
            cachedDensity = d;
            cachedAccent = accentColor;
            fillPaint.setFilterBitmap(true);
            fillPaint.setShader(cachedShader);
        }

        private static android.graphics.Path buildHexPath(float cx, float cy, float hw, float ry) {
            android.graphics.Path p = new android.graphics.Path();
            p.moveTo(cx, cy - ry);
            p.lineTo(cx + hw, cy - ry * 0.5f);
            p.lineTo(cx + hw, cy + ry * 0.5f);
            p.lineTo(cx, cy + ry);
            p.lineTo(cx - hw, cy + ry * 0.5f);
            p.lineTo(cx - hw, cy - ry * 0.5f);
            p.close();
            return p;
        }

        @Override
        public void draw(android.graphics.Canvas canvas) {
            ensureShader();
            canvas.drawRect(getBounds(), fillPaint);
        }

        @Override
        public void setAlpha(int alpha) {
            fillPaint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(android.graphics.ColorFilter colorFilter) {
            fillPaint.setColorFilter(colorFilter);
        }

        @Override
        public int getOpacity() {
            return android.graphics.PixelFormat.OPAQUE;
        }
    }

    static Drawable createSaoHeaderBadgeDrawable(Context context) {
        if (!ThemePaletteRegistry.isMobileSaoEnabled()) {
            return GlassDrawableFactory.createSearchCapsuleDrawable(context);
        }
        int accent = ThemePaletteRegistry.getPrimaryAccentColor(context);
        return createSaoChamferedDrawable(
                context,
                ThemePaletteRegistry.withAlpha(ThemePaletteRegistry.getSaoVoidColor(), 0xD9),
                ThemePaletteRegistry.withAlpha(ThemePaletteRegistry.getSaoHairlineColor(), 0xCC),
                accent,
                5f,
                1f,
                false
        );
    }

    static Drawable createSaoHeaderSearchDrawable(Context context, boolean isInputTerminal) {
        if (!ThemePaletteRegistry.isMobileSaoEnabled()) {
            return GlassDrawableFactory.createSearchCapsuleDrawable(context);
        }
        int accent = ThemePaletteRegistry.getPrimaryAccentColor(context);
        int fill = isInputTerminal ? ThemePaletteRegistry.getSaoVoidColor() : ThemePaletteRegistry.getSaoSurfaceColor();
        int stroke = isInputTerminal ? ThemePaletteRegistry.withAlpha(accent, 0xCC) : ThemePaletteRegistry.withAlpha(ThemePaletteRegistry.getSaoHairlineColor(), 0xCC);
        return createSaoChamferedDrawable(context, fill, stroke, Color.TRANSPARENT, 6f, 1f, !isInputTerminal);
    }

    static Drawable createSaoChamferedDrawable(
            Context context,
            int fillColor,
            int strokeColor,
            int leftAccentColor,
            float bevelDp,
            float strokeDp,
            boolean withRipple) {
        float d = ThemePaletteRegistry.density(context);
        SaoChamferedDrawable base = new SaoChamferedDrawable(
                d, fillColor, strokeColor, leftAccentColor, bevelDp, strokeDp);
        if (!withRipple) return base;
        int accent = ThemePaletteRegistry.getPrimaryAccentColor(context);
        return new RippleDrawable(ColorStateList.valueOf(ThemePaletteRegistry.withAlpha(accent, 0x33)), base, null);
    }

    private static final class SaoChamferedDrawable extends Drawable {
        private final float d;
        private final int fillColor;
        private final int strokeColor;
        private final int leftAccentColor;
        private final float bevelPx;
        private final float strokePx;
        private final android.graphics.Paint fillPaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Paint strokePaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Path path = new android.graphics.Path();

        SaoChamferedDrawable(float density, int fillColor, int strokeColor, int leftAccentColor, float bevelDp, float strokeDp) {
            this.d = Math.max(1f, density);
            this.fillColor = fillColor;
            this.strokeColor = strokeColor;
            this.leftAccentColor = leftAccentColor;
            this.bevelPx = Math.max(0f, bevelDp) * this.d;
            this.strokePx = Math.max(0.8f, strokeDp * this.d);

            fillPaint.setStyle(android.graphics.Paint.Style.FILL);
            fillPaint.setColor(fillColor);

            strokePaint.setStyle(android.graphics.Paint.Style.STROKE);
            strokePaint.setStrokeWidth(strokePx);
            strokePaint.setColor(strokeColor);
        }

        @Override
        protected void onBoundsChange(android.graphics.Rect b) {
            super.onBoundsChange(b);
            path.reset();
            if (b.isEmpty()) return;
            float half = strokePx * 0.5f;
            float l = b.left + half;
            float t = b.top + half;
            float r = b.right - half;
            float bot = b.bottom - half;
            float c = Math.min(bevelPx, Math.min((r - l) * 0.4f, (bot - t) * 0.45f));

            if (leftAccentColor != Color.TRANSPARENT) {
                // Sisi kiri lurus untuk rail aksen vertikal, chamfer di sudut kanan atas & bawah
                path.moveTo(l, t);
                path.lineTo(r - c, t);
                path.lineTo(r, t + c);
                path.lineTo(r, bot);
                path.lineTo(l, bot);
                path.close();
            } else {
                // Chamfer diagonal kiri-atas & kanan-bawah
                path.moveTo(l + c, t);
                path.lineTo(r, t);
                path.lineTo(r, bot - c);
                path.lineTo(r - c, bot);
                path.lineTo(l, bot);
                path.lineTo(l, t + c);
                path.close();
            }
        }

        @Override
        public void draw(android.graphics.Canvas canvas) {
            android.graphics.Rect b = getBounds();
            if (b.isEmpty()) return;
            if (fillColor != Color.TRANSPARENT) {
                canvas.drawPath(path, fillPaint);
            }
            if (strokeColor != Color.TRANSPARENT) {
                canvas.drawPath(path, strokePaint);
            }
            if (leftAccentColor != Color.TRANSPARENT) {
                fillPaint.setColor(leftAccentColor);
                float railW = Math.max(2f, 2.2f * d);
                canvas.drawRect(b.left, b.top, b.left + railW, b.bottom, fillPaint);
                fillPaint.setColor(fillColor);
            }
        }

        @Override public void setAlpha(int alpha) { fillPaint.setAlpha(alpha); strokePaint.setAlpha(alpha); }
        @Override public void setColorFilter(android.graphics.ColorFilter cf) { fillPaint.setColorFilter(cf); strokePaint.setColorFilter(cf); }
        @Override @SuppressWarnings("deprecation") public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }

    /** Kanvas HUD header Sword Art Online: L-bracket, top hairline, dan slanted HP/Sync gauge strip. */
    static final class SaoHeaderHudDrawable extends Drawable {
        private final float d;
        private final int accentColor;
        private final int secondaryColor;
        private final int topInsetPx;
        private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Path trackPath = new android.graphics.Path();
        private final android.graphics.Path fillPath = new android.graphics.Path();
        private android.graphics.Shader bgShader;
        private android.graphics.Shader gaugeShader;

        SaoHeaderHudDrawable(float density, int accentColor, int secondaryColor, int topInsetPx) {
            this.d = Math.max(1f, density);
            this.accentColor = accentColor;
            this.secondaryColor = secondaryColor;
            this.topInsetPx = Math.max(0, topInsetPx);
        }

        @Override
        protected void onBoundsChange(android.graphics.Rect b) {
            super.onBoundsChange(b);
            if (b.isEmpty()) return;
            int voidColor = ThemePaletteRegistry.getSaoVoidColor();
            int hudTop = ThemePaletteRegistry.computeSaoHudTop(topInsetPx, b.height(), d);
            float tHud = Math.min(0.85f, (float) hudTop / Math.max(1f, b.height()));

            bgShader = new android.graphics.LinearGradient(
                    0f, b.top, 0f, b.bottom,
                    new int[]{voidColor, ThemePaletteRegistry.withAlpha(voidColor, 0xEB), ThemePaletteRegistry.withAlpha(0xFF151922, 0xCC), ThemePaletteRegistry.withAlpha(voidColor, 0x00)},
                    new float[]{0f, tHud, Math.min(0.95f, tHud + (1f - tHud) * 0.72f), 1f},
                    android.graphics.Shader.TileMode.CLAMP);

            float padH = 10f * d;
            float gaugeH = 3.2f * d;
            float gaugeBottom = b.bottom - 1.5f * d;
            float gaugeTop = gaugeBottom - gaugeH;
            float gaugeLeft = b.left + padH;
            float gaugeTrackW = Math.min((b.width() - padH * 2f) * 0.44f, 180f * d);
            float slant = gaugeH * 1.15f;

            trackPath.reset();
            trackPath.moveTo(gaugeLeft, gaugeTop);
            trackPath.lineTo(gaugeLeft + gaugeTrackW, gaugeTop);
            trackPath.lineTo(gaugeLeft + gaugeTrackW - slant, gaugeBottom);
            trackPath.lineTo(gaugeLeft, gaugeBottom);
            trackPath.close();

            float gaugeFillW = gaugeTrackW * 0.72f;
            fillPath.reset();
            fillPath.moveTo(gaugeLeft, gaugeTop);
            fillPath.lineTo(gaugeLeft + gaugeFillW, gaugeTop);
            fillPath.lineTo(gaugeLeft + gaugeFillW - slant, gaugeBottom);
            fillPath.lineTo(gaugeLeft, gaugeBottom);
            fillPath.close();

            gaugeShader = new android.graphics.LinearGradient(
                    gaugeLeft, gaugeTop, gaugeLeft + gaugeFillW, gaugeTop,
                    accentColor, ThemePaletteRegistry.getSaoHeaderGaugeEndColor(accentColor, secondaryColor),
                    android.graphics.Shader.TileMode.CLAMP);
        }

        @Override
        public void draw(android.graphics.Canvas canvas) {
            android.graphics.Rect b = getBounds();
            if (b.isEmpty()) return;

            paint.setShader(bgShader);
            paint.setStyle(android.graphics.Paint.Style.FILL);
            canvas.drawRect(b, paint);
            paint.setShader(null);

            int hudTop = ThemePaletteRegistry.computeSaoHudTop(topInsetPx, b.height(), d);
            float padH = 10f * d;
            float topRuleY = hudTop + 1f * d;
            float hairlineThick = Math.max(1f, 0.9f * d);

            // Garis pembatas tipis di bawah status bar + aksen blok kiri
            paint.setColor(ThemePaletteRegistry.withAlpha(ThemePaletteRegistry.getSaoHairlineColor(), 0x73));
            canvas.drawRect(b.left + padH, topRuleY, b.right - padH, topRuleY + hairlineThick, paint);
            paint.setColor(ThemePaletteRegistry.withAlpha(accentColor, 0xCC));
            canvas.drawRect(b.left + padH, topRuleY, b.left + padH + 28f * d, topRuleY + Math.max(1.5f, 1.4f * d), paint);

            // Siku L-bracket kiri-atas & kanan-atas zona HUD
            float arm = 7f * d;
            float bw = Math.max(1.4f, 1.3f * d);
            float bracketTop = hudTop + 3f * d;
            float lX = b.left + 6f * d;
            float rX = b.right - 6f * d;
            paint.setColor(ThemePaletteRegistry.withAlpha(accentColor, 0xD9));
            canvas.drawRect(lX, bracketTop, lX + arm, bracketTop + bw, paint);
            canvas.drawRect(lX, bracketTop, lX + bw, bracketTop + arm, paint);

            paint.setColor(ThemePaletteRegistry.withAlpha(accentColor, 0x99));
            canvas.drawRect(rX - arm, bracketTop, rX, bracketTop + bw, paint);
            canvas.drawRect(rX - bw, bracketTop, rX, bracketTop + arm, paint);

            // SAO Slanted HP/Sync Gauge Track + Active Gradient Fill
            paint.setColor(ThemePaletteRegistry.withAlpha(ThemePaletteRegistry.getSaoHairlineColor(), 0x99));
            canvas.drawPath(trackPath, paint);

            paint.setShader(gaugeShader);
            canvas.drawPath(fillPath, paint);
            paint.setShader(null);

            // Sekat segmen HP gauge ala SAO
            float gaugeH = 3.2f * d;
            float gaugeBottom = b.bottom - 1.5f * d;
            float gaugeTop = gaugeBottom - gaugeH;
            float gaugeLeft = b.left + padH;
            float gaugeTrackW = Math.min((b.width() - padH * 2f) * 0.44f, 180f * d);
            paint.setColor(ThemePaletteRegistry.getSaoVoidColor());
            float notchW = Math.max(1.2f, 1.2f * d);
            canvas.drawRect(gaugeLeft + gaugeTrackW * 0.24f, gaugeTop, gaugeLeft + gaugeTrackW * 0.24f + notchW, gaugeBottom, paint);
            canvas.drawRect(gaugeLeft + gaugeTrackW * 0.48f, gaugeTop, gaugeLeft + gaugeTrackW * 0.48f + notchW, gaugeBottom, paint);

            // Garis telemetri kanan + diamond pip
            float ruleStart = gaugeLeft + gaugeTrackW + 6f * d;
            float ruleEnd = b.right - padH - 6f * d;
            float ruleY = gaugeBottom - gaugeH * 0.5f;
            if (ruleEnd > ruleStart) {
                paint.setColor(ThemePaletteRegistry.withAlpha(ThemePaletteRegistry.getSaoHairlineColor(), 0xB3));
                canvas.drawRect(ruleStart, ruleY, ruleEnd, ruleY + hairlineThick, paint);
            }
            float pipR = 2.2f * d;
            float pipCx = b.right - padH - 1.5f * d;
            paint.setColor(accentColor);
            canvas.save();
            canvas.rotate(45f, pipCx, ruleY + hairlineThick * 0.5f);
            canvas.drawRect(pipCx - pipR, ruleY - pipR, pipCx + pipR, ruleY + pipR, paint);
            canvas.restore();
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(android.graphics.ColorFilter cf) { paint.setColorFilter(cf); }
        @Override @SuppressWarnings("deprecation") public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }

    static Drawable createSaoRecessedInputDrawable(Context context) {
        float d = ThemePaletteRegistry.density(context);
        float r = 0f;
        int accent = ThemePaletteRegistry.getPrimaryAccentColor(context);
        int hairline = ThemePaletteRegistry.getSaoHairlineColor();
        int voidSteel = ThemePaletteRegistry.getSaoVoidColor();

        StateListDrawable sld = new StateListDrawable();
        GradientDrawable focused = new GradientDrawable();
        focused.setCornerRadius(r);
        focused.setColor(voidSteel);
        focused.setStroke(Math.max(2, Math.round(1.4f * d)), accent);
        sld.addState(new int[]{android.R.attr.state_focused}, focused);

        GradientDrawable normal = new GradientDrawable();
        normal.setCornerRadius(r);
        normal.setColor(voidSteel);
        normal.setStroke(Math.max(1, Math.round(1f * d)), hairline);
        sld.addState(new int[]{}, normal);
        return sld;
    }

    static Drawable createSaoCircleBadgeDrawable(Context context, int fillColor, int ringColor, float strokeDp) {
        return createSaoSquareBadgeDrawable(context, fillColor, ringColor, strokeDp);
    }

    static Drawable createSaoSquareBadgeDrawable(Context context, int fillColor, int ringColor, float strokeDp) {
        float d = ThemePaletteRegistry.density(context);
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setCornerRadius(0f);
        gd.setColor(fillColor);
        if (strokeDp > 0f && ringColor != Color.TRANSPARENT) {
            gd.setStroke(Math.max(1, Math.round(strokeDp * d)), ringColor);
        }
        return gd;
    }

    static Drawable createSaoEpisodeTileDrawable(Context context, boolean isCurrent, boolean isWatched) {
        float d = ThemePaletteRegistry.density(context);
        float r = 0f;
        int accent = ThemePaletteRegistry.getPrimaryAccentColor(context);
        int surface = ThemePaletteRegistry.getSaoSurfaceColor();
        int hairline = ThemePaletteRegistry.getSaoHairlineColor();
        int hpGreen = 0xFF22C55E;

        int fill = isCurrent ? ThemePaletteRegistry.blendArgb(surface, accent, 0.16f) : surface;
        int stroke = isCurrent ? accent : ThemePaletteRegistry.withAlpha(hairline, 0xAA);

        GradientDrawable base = new GradientDrawable();
        base.setCornerRadius(r);
        base.setColor(fill);
        base.setStroke(Math.max(1, Math.round((isCurrent ? 1.2f : 0.9f) * d)), stroke);

        if (isWatched && !isCurrent) {
            base.setStroke(Math.max(1, Math.round(1f * d)), ThemePaletteRegistry.withAlpha(hpGreen, 0x80));
        }
        return GlassDrawableFactory.wrapRipple(base, ThemePaletteRegistry.withAlpha(accent, 0x30), r);
    }

    static boolean isSaoAccentFrameForeground(Drawable drawable) {
        return drawable instanceof SaoAccentFrameForegroundDrawable;
    }

    static void applySaoCardAccentFrame(
            com.google.android.material.card.MaterialCardView card,
            Context context,
            int surface,
            int border,
            int accent,
            boolean isHero) {
        if (card == null) return;
        float d = ThemePaletteRegistry.density(context);
        card.setRadius(0f);
        card.setCardElevation(0f);
        card.setCardBackgroundColor(surface);
        card.setStrokeWidth(Math.max(1, Math.round(d)));
        card.setStrokeColor(isHero ? ThemePaletteRegistry.withAlpha(accent, 0x59) : ThemePaletteRegistry.withAlpha(border, 0xB8));

        Drawable existing = card.getForeground();
        if (existing instanceof SaoAccentFrameForegroundDrawable) {
            ((SaoAccentFrameForegroundDrawable) existing).setAccentColor(accent);
            card.invalidate();
            return;
        }
        SaoAccentLinesDrawable accentLines = new SaoAccentLinesDrawable(d, accent, isHero);
        Drawable[] layers = existing != null ? new Drawable[]{accentLines, existing} : new Drawable[]{accentLines};
        card.setForeground(new SaoAccentFrameForegroundDrawable(layers, accentLines));
    }

    private static final class SaoAccentFrameForegroundDrawable extends LayerDrawable {
        private final SaoAccentLinesDrawable linesDrawable;

        SaoAccentFrameForegroundDrawable(Drawable[] layers, SaoAccentLinesDrawable linesDrawable) {
            super(layers);
            this.linesDrawable = linesDrawable;
        }

        void setAccentColor(int accent) {
            linesDrawable.setAccentColor(accent);
        }

        @Override
        public boolean getPadding(android.graphics.Rect padding) {
            if (padding != null) padding.set(0, 0, 0, 0);
            return false;
        }
    }

    private static final class SaoAccentLinesDrawable extends Drawable {
        private final float d;
        private final boolean isHero;
        private int accent;
        private final android.graphics.Paint paint = new android.graphics.Paint();

        SaoAccentLinesDrawable(float density, int accent, boolean isHero) {
            this.d = Math.max(1f, density);
            this.accent = accent;
            this.isHero = isHero;
        }

        void setAccentColor(int accent) {
            this.accent = accent;
        }

        @Override
        public void draw(android.graphics.Canvas canvas) {
            android.graphics.Rect b = getBounds();
            if (b.isEmpty()) return;

            float railW = Math.max(2f, (isHero ? 2.5f : 2f) * d);
            float armLen = (isHero ? 12f : 7f) * d;
            float bracketW = Math.max(1.5f, (isHero ? 1.8f : 1.4f) * d);

            // Garis aksen vertikal kiri khas System Menu SAO
            paint.setColor(ThemePaletteRegistry.withAlpha(accent, isHero ? 0xF2 : 0xD9));
            canvas.drawRect(b.left, b.top, b.left + railW, b.bottom, paint);

            // Siku corner bracket L kiri-atas & kanan-bawah
            paint.setColor(ThemePaletteRegistry.withAlpha(accent, isHero ? 0xFF : 0xE6));
            canvas.drawRect(b.left, b.top, b.left + armLen, b.top + bracketW, paint);
            canvas.drawRect(b.left, b.top, b.left + bracketW, b.top + armLen, paint);

            canvas.drawRect(b.right - armLen, b.bottom - bracketW, b.right, b.bottom, paint);
            canvas.drawRect(b.right - bracketW, b.bottom - armLen, b.right, b.bottom, paint);
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(android.graphics.ColorFilter cf) { paint.setColorFilter(cf); }
        @Override @SuppressWarnings("deprecation") public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }

    static Drawable createDetailHeroScrimDrawable(Context context) {
        if (ThemePaletteRegistry.isMobileSaoEnabled()) {
            int heroTint = ThemePaletteRegistry.getSaoDetailHeroTintColor(ThemePaletteRegistry.getPrimaryAccentColor(context));
            return new GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{0x00000000, ThemePaletteRegistry.withAlpha(heroTint, 0x55), ThemePaletteRegistry.withAlpha(heroTint, 0xCC), heroTint}
            );
        }
        int voidColor = ThemePaletteRegistry.getVoidColor(context);
        return new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x00000000, ThemePaletteRegistry.withAlpha(voidColor, 0x55), ThemePaletteRegistry.withAlpha(voidColor, 0xCC), voidColor}
        );
    }

    static Drawable createDetailScrollGradientDrawable(Context context) {
        int accent = ThemePaletteRegistry.getPrimaryAccentColor(context);
        return new DetailScrollGradientDrawable(
                ThemePaletteRegistry.density(context),
                ThemePaletteRegistry.getSaoDetailHeroTintColor(accent),
                ThemePaletteRegistry.getSaoDetailMidTintColor(accent),
                ThemePaletteRegistry.getSaoVoidColor());
    }

    static Drawable createSaoSideRailDrawable(Context context) {
        float d = ThemePaletteRegistry.density(context);
        if (ThemePaletteRegistry.isLiquidGlassTheme(context)) {
            GradientDrawable fill = new GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{0xB8101C30, 0xA608111E});
            GradientDrawable specularEdge = new GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{0x33FFFFFF, 0x66FFFFFF, 0x33FFFFFF});
            LayerDrawable ld = new LayerDrawable(new Drawable[]{fill, specularEdge});
            ld.setLayerGravity(1, android.view.Gravity.END | android.view.Gravity.FILL_VERTICAL);
            ld.setLayerWidth(1, Math.max(1, Math.round(d)));
            return ld;
        }
        boolean sao = ThemePaletteRegistry.isMobileSaoEnabled();
        GradientDrawable fill = new GradientDrawable();
        fill.setShape(GradientDrawable.RECTANGLE);
        fill.setColor(ThemePaletteRegistry.withAlpha(sao ? ThemePaletteRegistry.getSaoSurfaceColor() : ThemePaletteRegistry.getSurfaceColor(context), 0xFA));
        GradientDrawable hairline = new GradientDrawable();
        hairline.setShape(GradientDrawable.RECTANGLE);
        hairline.setColor(sao ? ThemePaletteRegistry.getSaoHairlineColor() : ThemePaletteRegistry.getBottomDockDividerColor(context));
        LayerDrawable ld = new LayerDrawable(new Drawable[]{fill, hairline});
        int borderPx = Math.max(1, Math.round(d));
        ld.setLayerInset(1, 0, 0, 0, 0);
        // Right border only: place hairline at right edge via gravity
        ld.setLayerGravity(1, android.view.Gravity.END | android.view.Gravity.FILL_VERTICAL);
        ld.setLayerWidth(1, borderPx);
        return ld;
    }

    static Drawable createDetailLandscapeScrimDrawable(Context context) {
        int v = ThemePaletteRegistry.getVoidColor(context);
        return new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{ThemePaletteRegistry.withAlpha(v, 0xFA), ThemePaletteRegistry.withAlpha(v, 0xC0), ThemePaletteRegistry.withAlpha(v, 0x38)}
        );
    }

    private static final class DetailScrollGradientDrawable extends Drawable {
        private final float d;
        private final int heroTint;
        private final int midTint;
        private final int voidColor;
        private final android.graphics.Paint paint = new android.graphics.Paint();

        DetailScrollGradientDrawable(float density, int heroTint, int midTint, int voidColor) {
            this.d = Math.max(1f, density);
            this.heroTint = heroTint;
            this.midTint = midTint;
            this.voidColor = voidColor;
        }

        @Override
        protected void onBoundsChange(android.graphics.Rect bounds) {
            super.onBoundsChange(bounds);
            float h = Math.max(1f, bounds.height());
            float t0 = Math.min(0.75f, (440f * d) / h);
            float tMid = t0 + (1f - t0) * 0.42f;
            float tLow = t0 + (1f - t0) * 0.78f;
            paint.setShader(new android.graphics.LinearGradient(
                    0f, 0f, 0f, h,
                    new int[]{heroTint, heroTint, ThemePaletteRegistry.withAlpha(midTint, 0xB8), ThemePaletteRegistry.withAlpha(voidColor, 0x33), ThemePaletteRegistry.withAlpha(voidColor, 0x00)},
                    new float[]{0f, t0, tMid, tLow, 1f},
                    android.graphics.Shader.TileMode.CLAMP));
        }

        @Override
        public void draw(android.graphics.Canvas canvas) {
            canvas.drawRect(getBounds(), paint);
        }

        @Override
        public void setAlpha(int alpha) {
            paint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(android.graphics.ColorFilter colorFilter) {
            paint.setColorFilter(colorFilter);
        }

        @Override
        @SuppressWarnings("deprecation")
        public int getOpacity() {
            return android.graphics.PixelFormat.TRANSLUCENT;
        }
    }
}
