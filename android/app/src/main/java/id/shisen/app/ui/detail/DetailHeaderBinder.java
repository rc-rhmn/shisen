package id.shisen.app.ui.detail;

import android.content.res.ColorStateList;
import android.os.Handler;
import android.text.Html;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;

import java.util.Locale;

import id.shisen.app.R;
import id.shisen.app.data.model.Anime;
import id.shisen.app.data.subtitle.GtxTranslator;
import id.shisen.app.util.AnimeThemeManager;
import id.shisen.app.ui.adapter.AnimeAdapter;
import id.shisen.app.util.ImageLoader;
import id.shisen.app.util.LocaleHelper;

/** Pengikat metadata header anime, sinopsis terjemahan GTX, detail pills, dan status UI bookmark DetailActivity. */
class DetailHeaderBinder {

    private final DetailActivity host;
    private final Handler mainHandler;

    private String lastSynopsisSource = null;
    private String lastSynopsisTargetLang = null;
    private int synopsisBindSeq = 0;

    DetailHeaderBinder(DetailActivity host, Handler mainHandler) {
        this.host = host;
        this.mainHandler = mainHandler;
    }

    void retranslateSynopsisIfNeeded() {
        if (lastSynopsisSource != null && !lastSynopsisSource.isEmpty()) {
            String activeTarget = GtxTranslator.toGtxTargetLang(LocaleHelper.getLanguage(host));
            if (!activeTarget.equals(lastSynopsisTargetLang)) {
                bindSynopsis(lastSynopsisSource);
            }
        }
    }

    void bindAnimeData(
            Anime anime,
            ImageView ivPoster,
            ImageView ivBackdrop,
            TextView tvTitle,
            TextView tvRomaji,
            TextView tvMeta,
            TextView tvSchedule,
            TextView tvGenres,
            ViewGroup chipGroupMeta,
            ViewGroup chipGroupGenres,
            TextView tvSynopsis,
            Button btnBookmark,
            boolean isBookmarked) {
        if (anime == null) return;

        // 1. Character Cover Poster: Prioritas mutlak poster resmi yang memfokuskan visual pada karakter anime terkait
        String characterCoverUrl = (anime.poster != null && !anime.poster.isEmpty() && !"null".equalsIgnoreCase(anime.poster))
                ? anime.poster : anime.banner;
        if (ivPoster != null && characterCoverUrl != null) {
            ImageLoader.load(characterCoverUrl, ivPoster);
        }

        // 2. Ambient Backdrop: Gunakan banner lanskap bila ada, atau fallback ke poster karakter dengan efek ambient
        String backdropUrl = (anime.banner != null && !anime.banner.isEmpty() && !"null".equalsIgnoreCase(anime.banner))
                ? anime.banner : characterCoverUrl;
        if (ivBackdrop != null && backdropUrl != null) {
            ImageLoader.load(backdropUrl, ivBackdrop);
        }

        // 3. Judul Utama (Romaji)
        tvTitle.setText(anime.getDisplayTitle());

        // 4. Subjudul English & Judul Asli Jepang (Kanji/Katakana)
        StringBuilder subTitle = new StringBuilder();
        String engSub = anime.getSecondaryEnglishTitle();
        if (!engSub.isEmpty()) {
            subTitle.append(engSub);
        }
        if (anime.nativeTitle != null && !anime.nativeTitle.isEmpty() && !"null".equalsIgnoreCase(anime.nativeTitle)) {
            if (subTitle.length() > 0) subTitle.append(" • ");
            subTitle.append(anime.nativeTitle);
        }

        if (subTitle.length() > 0) {
            tvRomaji.setText(subTitle.toString());
            tvRomaji.setVisibility(View.VISIBLE);
        } else {
            tvRomaji.setVisibility(View.GONE);
        }

        StringBuilder meta = new StringBuilder();
        if (anime.season != null && !anime.season.isEmpty() && !"null".equalsIgnoreCase(anime.season)) {
            meta.append(AnimeAdapter.getLocalizedSeasonName(host, anime.season)).append(" ");
            if (anime.year > 0) meta.append(anime.year).append(" · ");
        } else if (anime.year > 0) {
            meta.append(anime.year).append(" · ");
        }

        meta.append(anime.format != null ? anime.format : "TV");

        boolean isNotYet = "NOT_YET_RELEASED".equalsIgnoreCase(anime.status) ||
                (("RELEASING".equalsIgnoreCase(anime.status) || "AIRING".equalsIgnoreCase(anime.status))
                        && anime.nextAiringEpisode == 1 && anime.airedEpisodesCount == 0);

        if (anime.airedEpisodesCount > 0) {
            meta.append(" · ").append(host.getString(R.string.detail_aired_format, anime.airedEpisodesCount));
            if (anime.episodesCount > 0) {
                meta.append(" ").append(host.getString(R.string.detail_total_format, anime.episodesCount));
            }
        } else if (isNotYet) {
            meta.append(" · ").append(host.getString(R.string.detail_not_aired));
            if (anime.episodesCount > 0) {
                meta.append(" ").append(host.getString(R.string.detail_planned_format, anime.episodesCount));
            }
        } else if (anime.episodesCount > 0) {
            meta.append(" · ").append(anime.episodesCount).append(" ").append(host.getString(R.string.detail_episode_word));
        } else {
            String badge = AnimeAdapter.getLocalizedBadge(host, anime);
            if (badge != null && !badge.isEmpty()) {
                meta.append(" · ").append(badge);
            } else if (anime.epsCounter != null && !anime.epsCounter.isEmpty() && !"null".equalsIgnoreCase(anime.epsCounter)) {
                meta.append(" · ").append(anime.epsCounter);
            }
        }

        if (anime.score > 0) {
            meta.append(String.format(Locale.US, " · ★ %.1f", anime.score));
        }

        if (tvMeta != null) {
            tvMeta.setText(meta.toString());
            if (chipGroupMeta == null) {
                tvMeta.setVisibility(meta.length() > 0 ? View.VISIBLE : View.GONE);
            }
        }

        if (tvSchedule != null) {
            if (anime.airingAt > 0L) {
                String schedStr = AnimeAdapter.formatAiringSchedule(host, anime.airingAt);
                if (!schedStr.isEmpty()) {
                    if (anime.nextAiringEpisode > 0) {
                        tvSchedule.setText(host.getString(R.string.detail_airing_schedule_format, anime.nextAiringEpisode, schedStr));
                    } else {
                        tvSchedule.setText(host.getString(R.string.detail_airing_schedule_no_ep_format, schedStr));
                    }
                    tvSchedule.setVisibility(View.VISIBLE);
                } else {
                    tvSchedule.setVisibility(View.GONE);
                }
            } else {
                tvSchedule.setVisibility(View.GONE);
            }
        }

        if (anime.genres != null && !anime.genres.isEmpty()) {
            StringBuilder gb = new StringBuilder();
            int c = Math.min(4, anime.genres.size());
            for (int i = 0; i < c; i++) {
                gb.append(anime.genres.get(i));
                if (i < c - 1) gb.append(" • ");
            }
            if (tvGenres != null) tvGenres.setText(gb.toString());
        } else if (tvGenres != null) {
            tvGenres.setText("");
        }

        renderDetailPills(anime, tvMeta, chipGroupMeta, chipGroupGenres);

        if (anime.synopsis != null && !anime.synopsis.isEmpty() && !"null".equalsIgnoreCase(anime.synopsis)) {
            String clean = Html.fromHtml(anime.synopsis, Html.FROM_HTML_MODE_LEGACY).toString().trim();
            bindSynopsis(clean);
        } else {
            lastSynopsisSource = null;
            lastSynopsisTargetLang = null;
            tvSynopsis.setText(R.string.detail_synopsis_empty);
        }

        applyBookmarkUiState(btnBookmark, anime, isBookmarked);
    }

    void bindSynopsis(String cleanSynopsis) {
        TextView tvSynopsis = host.findViewById(R.id.tv_detail_synopsis);
        if (tvSynopsis == null) return;
        String targetLang = GtxTranslator.toGtxTargetLang(LocaleHelper.getLanguage(host));
        lastSynopsisSource = cleanSynopsis;
        lastSynopsisTargetLang = targetLang;
        final int bindSeq = ++synopsisBindSeq;

        if ("en".equals(targetLang)) {
            tvSynopsis.setText(cleanSynopsis);
            return;
        }

        String cached = GtxTranslator.getCachedText(host, cleanSynopsis, targetLang);
        if (cached != null && !cached.isEmpty()) {
            tvSynopsis.setText(cached);
            return;
        }

        tvSynopsis.setText(cleanSynopsis);
        GtxTranslator.translateTextAsync(host, cleanSynopsis, targetLang, new GtxTranslator.TextTranslateCallback() {
            @Override
            public void onSuccess(String translatedText) {
                mainHandler.post(() -> {
                    if (host.isFinishing() || host.isDestroyed() || bindSeq != synopsisBindSeq) return;
                    TextView targetView = host.findViewById(R.id.tv_detail_synopsis);
                    if (targetView != null && translatedText != null && !translatedText.isEmpty()) {
                        targetView.setText(translatedText);
                    }
                });
            }

            @Override
            public void onError() {
                // Pertahankan fallback sinopsis asli jika offline/gagal
            }
        });
    }

    void renderDetailPills(Anime anime, TextView tvMeta, ViewGroup chipGroupMeta, ViewGroup chipGroupGenres) {
        if (anime == null) return;
        boolean compact = !id.shisen.app.ui.player.PlayerKeys.isTv()
                && host.getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        int accent = AnimeThemeManager.getPrimaryAccentColor(host);
        int surface = AnimeThemeManager.getSurfaceColor(host);
        int border = AnimeThemeManager.getBorderColor(host);
        int brightText = ContextCompat.getColor(host, R.color.text_frost_bright);
        int subtleText = ContextCompat.getColor(host, R.color.text_frost_subtle);
        int gold = ContextCompat.getColor(host, R.color.star_gold);
        float radiusDp = AnimeThemeManager.getThemeCornerRadiusDp(host, 12f);

        if (chipGroupMeta != null) {
            chipGroupMeta.removeAllViews();
            StringBuilder seasonBuilder = new StringBuilder();
            if (anime.season != null && !anime.season.isEmpty() && !"null".equalsIgnoreCase(anime.season)) {
                seasonBuilder.append(AnimeAdapter.getLocalizedSeasonName(host, anime.season));
            }
            if (anime.year > 0) {
                if (seasonBuilder.length() > 0) seasonBuilder.append(" ");
                seasonBuilder.append(anime.year);
            }
            if (seasonBuilder.length() > 0) {
                addDetailPill(chipGroupMeta, seasonBuilder.toString(),
                        brightText, AnimeThemeManager.withAlpha(surface, 0xD9),
                        AnimeThemeManager.withAlpha(border, 0xC0), radiusDp, false, compact);
            }

            String formatLabel = (anime.format != null && !anime.format.isEmpty()) ? anime.format : "TV";
            addDetailPill(chipGroupMeta, formatLabel,
                    accent, AnimeThemeManager.withAlpha(accent, 0x1F),
                    AnimeThemeManager.withAlpha(accent, 0x7A), radiusDp, true, compact);

            boolean isNotYet = "NOT_YET_RELEASED".equalsIgnoreCase(anime.status) ||
                    (("RELEASING".equalsIgnoreCase(anime.status) || "AIRING".equalsIgnoreCase(anime.status))
                            && anime.nextAiringEpisode == 1 && anime.airedEpisodesCount == 0);
            String epLabel = null;
            if (anime.airedEpisodesCount > 0) {
                epLabel = host.getString(R.string.detail_aired_format, anime.airedEpisodesCount);
                if (anime.episodesCount > 0) {
                    epLabel += " " + host.getString(R.string.detail_total_format, anime.episodesCount);
                }
            } else if (isNotYet) {
                epLabel = host.getString(R.string.detail_not_aired);
                if (anime.episodesCount > 0) {
                    epLabel += " " + host.getString(R.string.detail_planned_format, anime.episodesCount);
                }
            } else if (anime.episodesCount > 0) {
                epLabel = anime.episodesCount + " " + host.getString(R.string.detail_episode_word);
            } else {
                String badge = AnimeAdapter.getLocalizedBadge(host, anime);
                if (badge != null && !badge.isEmpty()) {
                    epLabel = badge;
                } else if (anime.epsCounter != null && !anime.epsCounter.isEmpty() && !"null".equalsIgnoreCase(anime.epsCounter)) {
                    epLabel = anime.epsCounter;
                }
            }
            if (epLabel != null && !epLabel.isEmpty()) {
                addDetailPill(chipGroupMeta, epLabel,
                        brightText, AnimeThemeManager.withAlpha(surface, 0xCC),
                        AnimeThemeManager.withAlpha(border, 0xAA), radiusDp, false, compact);
            }

            if (anime.score > 0) {
                addDetailPill(chipGroupMeta, String.format(Locale.US, "★ %.1f", anime.score),
                        gold, AnimeThemeManager.withAlpha(gold, 0x22),
                        AnimeThemeManager.withAlpha(gold, 0x80), radiusDp, true, compact);
            }
            chipGroupMeta.setVisibility(chipGroupMeta.getChildCount() > 0 ? View.VISIBLE : View.GONE);
        } else if (tvMeta != null) {
            tvMeta.setVisibility(View.VISIBLE);
        }

        if (chipGroupGenres != null) {
            chipGroupGenres.removeAllViews();
            if (anime.genres != null && !anime.genres.isEmpty()) {
                int count = Math.min(4, anime.genres.size());
                int genreFill = AnimeThemeManager.withAlpha(surface, 0xB8);
                int genreStroke = AnimeThemeManager.withAlpha(border, 0x88);
                int genreText = AnimeThemeManager.isLiquidGlassTheme(host) ? 0xFFDCEEFB : subtleText;
                for (int i = 0; i < count; i++) {
                    String g = anime.genres.get(i);
                    if (g != null && !g.trim().isEmpty()) {
                        addDetailPill(chipGroupGenres, g.trim(), genreText, genreFill, genreStroke,
                                radiusDp, false, compact);
                    }
                }
            }
            chipGroupGenres.setVisibility(chipGroupGenres.getChildCount() > 0 ? View.VISIBLE : View.GONE);
        }
    }

    private void addDetailPill(ViewGroup container, String text, int textColor,
                               int fillColor, int strokeColor, float radiusDp,
                               boolean bold, boolean compact) {
        if (container == null || text == null || text.isEmpty()) return;
        float d = host.getResources().getDisplayMetrics().density;
        TextView pill = new TextView(host);
        pill.setText(text);
        pill.setTextColor(textColor);
        boolean isTv = id.shisen.app.ui.player.PlayerKeys.isTv();
        float textSp = isTv ? 12.5f : (compact ? 10.5f : 11.5f);
        pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSp);
        pill.setTypeface(null, bold ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
        pill.setMaxLines(1);
        pill.setSingleLine(true);
        pill.setEllipsize(TextUtils.TruncateAt.END);
        int padH = Math.round((compact ? 9f : 11f) * d);
        int padV = Math.round((compact ? 4.5f : 6f) * d);
        pill.setPadding(padH, padV, padH, padV);
        pill.setBackground(AnimeThemeManager.isLiquidGlassTheme(host)
                ? AnimeThemeManager.createBadgeFrostDrawable(host)
                : AnimeThemeManager.createPillDrawable(host, fillColor, strokeColor, 1f, radiusDp));
        container.addView(pill);
    }

    void applyBookmarkUiState(Button btnBookmark, Anime anime, boolean bookmarked) {
        if (btnBookmark == null || anime == null) return;
        int accent = AnimeThemeManager.getPrimaryAccentColor(host);
        int fgColor = bookmarked ? accent : ContextCompat.getColor(host, R.color.text_frost_bright);
        float d = host.getResources().getDisplayMetrics().density;
        btnBookmark.setBackgroundTintList(null);
        btnBookmark.setStateListAnimator(null);
        if (btnBookmark instanceof MaterialButton) {
            MaterialButton bmMb = (MaterialButton) btnBookmark;
            bmMb.setCornerRadius(Math.round(AnimeThemeManager.getThemeCornerRadiusDp(host, 22f) * d));
            bmMb.setStrokeWidth(0);
            bmMb.setIconResource(bookmarked ? R.drawable.ic_star_filled : R.drawable.ic_star_outline);
            bmMb.setIconTint(ColorStateList.valueOf(fgColor));
        }
        AnimeThemeManager.applyBackgroundPreservingPadding(
                btnBookmark, DetailActivity.ensureTvFocusRing(host, AnimeThemeManager.createFrostedGlassButtonDrawable(host, false, bookmarked), false, 22f));
        btnBookmark.setText(host.getString(bookmarked ? R.string.detail_saved : R.string.detail_favorite));
        btnBookmark.setTextColor(fgColor);
    }
}
