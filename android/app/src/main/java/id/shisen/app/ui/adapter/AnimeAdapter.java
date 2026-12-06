package id.shisen.app.ui.adapter;

import android.content.Context;
import android.content.Intent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

import id.shisen.app.R;
import id.shisen.app.data.model.Anime;
import id.shisen.app.ui.detail.DetailActivity;
import id.shisen.app.util.HapticHelper;
import id.shisen.app.util.ImageLoader;

public class AnimeAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
    public static final int VIEW_TYPE_HERO = 0;
    public static final int VIEW_TYPE_CARD = 1;
    public static final int VIEW_TYPE_HEADER = 2;
    public static final int VIEW_TYPE_CONTINUE_ROW = 3;

    private final Context context;
    private final List<Anime> items = new ArrayList<>();
    private Anime heroAnime = null;

    public AnimeAdapter(Context context) {
        this.context = context;
    }

    public void setHeroAnime(Anime hero) {
        this.heroAnime = hero;
        notifyDataSetChanged();
    }

    public void setData(List<Anime> newItems) {
        items.clear();
        if (newItems != null) {
            items.addAll(newItems);
        }
        notifyDataSetChanged();
    }

    /**
     * Memperbarui feed (hero + grid items) secara atomik bebas kedipan.
     * Jika data identik dengan tampilan saat ini, operasi diabaikan (0 layout pass, 0 flicker).
     */
    public void updateFeed(Anime newHero, List<Anime> newItems) {
        if (isFeedIdentical(newHero, newItems)) {
            return;
        }

        this.heroAnime = newHero;
        this.items.clear();
        if (newItems != null) {
            this.items.addAll(newItems);
        }
        notifyDataSetChanged();
    }

    /**
     * Ganti hanya baris "Lanjut Tonton" bila item lain identik, supaya kembali dari player tidak
     * me-rebind seluruh grid. Return false bila struktur feed berubah (pakai updateFeed).
     */
    public boolean replaceContinueRow(List<Anime> newItems) {
        if (newItems == null || newItems.size() != items.size()) return false;
        int idx = -1;
        for (int i = 0; i < items.size(); i++) {
            Anime a = items.get(i);
            if (a != null && a.isContinueRow) {
                idx = i;
                break;
            }
        }
        if (idx < 0) return false;
        Anime incoming = newItems.get(idx);
        if (incoming == null || !incoming.isContinueRow) return false;
        for (int i = 0; i < items.size(); i++) {
            if (i == idx) continue;
            Anime a = items.get(i);
            Anime b = newItems.get(i);
            if (a != b && (a == null || !a.isVisuallyEquivalent(b))) return false;
        }
        if (!items.get(idx).isVisuallyEquivalent(incoming)) {
            items.set(idx, incoming);
            // Payload: holder yang sama dipakai ulang, posisi scroll horizontal tetap
            notifyItemChanged(heroAnime != null ? idx + 1 : idx, "continue_row");
        }
        return true;
    }

    public boolean isFeedIdentical(Anime newHero, List<Anime> newItems) {
        if (this.heroAnime == null && newHero != null) return false;
        if (this.heroAnime != null && newHero == null) return false;
        if (this.heroAnime != null && !this.heroAnime.isVisuallyEquivalent(newHero)) return false;

        int currentSize = this.items.size();
        int newSize = newItems != null ? newItems.size() : 0;
        if (currentSize != newSize) return false;

        if (newItems != null) {
            for (int i = 0; i < currentSize; i++) {
                Anime a = this.items.get(i);
                Anime b = newItems.get(i);
                if (a == null && b != null) return false;
                if (a != null && b == null) return false;
                if (a != null && !a.isVisuallyEquivalent(b)) return false;
            }
        }
        return true;
    }

    public void appendData(List<Anime> newItems) {
        if (newItems == null || newItems.isEmpty()) return;
        int startPos = items.size() + (heroAnime != null ? 1 : 0);
        items.addAll(newItems);
        notifyItemRangeInserted(startPos, newItems.size());
    }

    @Override
    public int getItemViewType(int position) {
        if (heroAnime != null && position == 0) {
            return VIEW_TYPE_HERO;
        }
        int actualPos = (heroAnime != null) ? position - 1 : position;
        if (actualPos >= 0 && actualPos < items.size()) {
            if (items.get(actualPos).isContinueRow) {
                return VIEW_TYPE_CONTINUE_ROW;
            }
            if (items.get(actualPos).isHeader) {
                return VIEW_TYPE_HEADER;
            }
        }
        return VIEW_TYPE_CARD;
    }

    @Override
    public int getItemCount() {
        int count = items.size();
        if (heroAnime != null) {
            count += 1;
        }
        return count;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        if (viewType == VIEW_TYPE_HERO) {
            View view = LayoutInflater.from(context).inflate(R.layout.item_netflix_hero, parent, false);
            return new HeroViewHolder(view);
        } else if (viewType == VIEW_TYPE_CONTINUE_ROW) {
            View view = LayoutInflater.from(context).inflate(R.layout.item_continue_row, parent, false);
            return new ContinueRowViewHolder(view, context);
        } else if (viewType == VIEW_TYPE_HEADER) {
            View view = LayoutInflater.from(context).inflate(R.layout.item_lane_header, parent, false);
            return new HeaderViewHolder(view);
        } else {
            View view = LayoutInflater.from(context).inflate(R.layout.item_anime_card, parent, false);
            return new AnimeViewHolder(view);
        }
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        int viewType = getItemViewType(position);
        if (viewType == VIEW_TYPE_HERO) {
            bindHero((HeroViewHolder) holder, heroAnime);
        } else if (viewType == VIEW_TYPE_CONTINUE_ROW) {
            int actualPos = (heroAnime != null) ? position - 1 : position;
            if (actualPos >= 0 && actualPos < items.size()) {
                bindContinueRow((ContinueRowViewHolder) holder, items.get(actualPos));
            }
        } else if (viewType == VIEW_TYPE_HEADER) {
            int actualPos = (heroAnime != null) ? position - 1 : position;
            if (actualPos >= 0 && actualPos < items.size()) {
                bindHeader((HeaderViewHolder) holder, items.get(actualPos));
            }
        } else {
            int actualPos = (heroAnime != null) ? position - 1 : position;
            if (actualPos >= 0 && actualPos < items.size()) {
                bindCard((AnimeViewHolder) holder, items.get(actualPos));
            }
        }
    }

    private void bindContinueRow(ContinueRowViewHolder holder, Anime row) {
        if (row == null) return;
        if (holder.header != null) {
            bindHeader(holder.header, Anime.createHeader(row.headerTitle, row.headerSubtitle));
        }
        holder.adapter.setData(row.rowItems);
    }

    private void bindHeader(HeaderViewHolder holder, Anime header) {
        if (header == null) return;
        int accent = id.shisen.app.util.AnimeThemeManager.getPrimaryAccentColor(context);
        int border = id.shisen.app.util.AnimeThemeManager.getBorderColor(context);
        if (holder.viewLaneIndicator != null) {
            holder.viewLaneIndicator.setBackgroundColor(accent);
        }
        if (holder.tvLaneTitle != null) {
            holder.tvLaneTitle.setTextColor(accent);
        }
        if (holder.itemView instanceof ViewGroup && ((ViewGroup) holder.itemView).getChildCount() > 1) {
            View divider = ((ViewGroup) holder.itemView).getChildAt(1);
            if (id.shisen.app.util.AnimeThemeManager.isMobileSaoEnabled()) {
                // Transisi mulus antar-seksi tanpa garis potong di mobile
                divider.setVisibility(View.GONE);
            } else {
                divider.setVisibility(View.VISIBLE);
                divider.setBackground(new android.graphics.drawable.GradientDrawable(
                        android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,
                        new int[]{id.shisen.app.util.AnimeThemeManager.withAlpha(accent, 0x80),
                                id.shisen.app.util.AnimeThemeManager.withAlpha(border, 0x66), 0x00000000}));
            }
        }
        if ("CUR".equalsIgnoreCase(header.headerType)) {
            String s = getLocalizedSeasonName(context, header.season);
            holder.tvLaneTitle.setText(context.getString(R.string.lane_header_current_season, s, header.year));
            holder.tvLaneSubtitle.setText(context.getString(R.string.lane_tag_current_season));
            holder.tvLaneSubtitle.setVisibility(View.VISIBLE);
        } else if ("PREV".equalsIgnoreCase(header.headerType)) {
            String s = getLocalizedSeasonName(context, header.season);
            holder.tvLaneTitle.setText(context.getString(R.string.lane_header_prev_season, s, header.year));
            holder.tvLaneSubtitle.setText(context.getString(R.string.lane_tag_prev_season));
            holder.tvLaneSubtitle.setVisibility(View.VISIBLE);
        } else if ("LONG".equalsIgnoreCase(header.headerType)) {
            holder.tvLaneTitle.setText(context.getString(R.string.lane_header_long_running));
            holder.tvLaneSubtitle.setText(context.getString(R.string.lane_tag_long_running));
            holder.tvLaneSubtitle.setVisibility(View.VISIBLE);
        } else {
            holder.tvLaneTitle.setText(header.headerTitle != null && !header.headerTitle.isEmpty() ? header.headerTitle : header.title);
            if (header.headerSubtitle != null && !header.headerSubtitle.isEmpty()) {
                holder.tvLaneSubtitle.setText(header.headerSubtitle);
                holder.tvLaneSubtitle.setVisibility(View.VISIBLE);
            } else {
                holder.tvLaneSubtitle.setVisibility(View.GONE);
            }
        }
    }

    public static String getLocalizedSeasonName(Context context, String season) {
        if (context == null || season == null) return "";
        if ("WINTER".equalsIgnoreCase(season)) return context.getString(R.string.season_winter);
        if ("SPRING".equalsIgnoreCase(season)) return context.getString(R.string.season_spring);
        if ("SUMMER".equalsIgnoreCase(season)) return context.getString(R.string.season_summer);
        if ("FALL".equalsIgnoreCase(season)) return context.getString(R.string.season_fall);
        return season;
    }

    public static String formatAiringSchedule(Context context, long airingAt) {
        if (airingAt <= 0L) return "";
        try {
            long airingMillis = airingAt * 1000L;
            TimeZone wibZone = TimeZone.getTimeZone("Asia/Jakarta");

            Calendar nowCal = Calendar.getInstance(wibZone);
            Calendar airCal = Calendar.getInstance(wibZone);
            airCal.setTimeInMillis(airingMillis);

            boolean isSameDay = nowCal.get(Calendar.YEAR) == airCal.get(Calendar.YEAR) &&
                    nowCal.get(Calendar.DAY_OF_YEAR) == airCal.get(Calendar.DAY_OF_YEAR);

            boolean isTomorrow = false;
            Calendar tomorrowCal = (Calendar) nowCal.clone();
            tomorrowCal.add(Calendar.DAY_OF_YEAR, 1);
            if (tomorrowCal.get(Calendar.YEAR) == airCal.get(Calendar.YEAR) &&
                    tomorrowCal.get(Calendar.DAY_OF_YEAR) == airCal.get(Calendar.DAY_OF_YEAR)) {
                isTomorrow = true;
            }

            java.text.SimpleDateFormat timeFmt = new java.text.SimpleDateFormat("HH:mm 'WIB'", Locale.US);
            timeFmt.setTimeZone(wibZone);
            String timeStr = timeFmt.format(new java.util.Date(airingMillis));

            if (isSameDay) {
                return context != null ? context.getString(R.string.schedule_today_format, timeStr) : ("Hari Ini, " + timeStr);
            } else if (isTomorrow) {
                return context != null ? context.getString(R.string.schedule_tomorrow_format, timeStr) : ("Besok, " + timeStr);
            } else {
                Locale userLocale = (context != null)
                        ? context.getResources().getConfiguration().locale
                        : Locale.getDefault();
                java.text.SimpleDateFormat dayFmt = new java.text.SimpleDateFormat("EEEE", userLocale);
                dayFmt.setTimeZone(wibZone);
                String dayStr = dayFmt.format(new java.util.Date(airingMillis));
                if (dayStr != null && !dayStr.isEmpty()) {
                    dayStr = Character.toUpperCase(dayStr.charAt(0)) + dayStr.substring(1);
                }
                return dayStr + ", " + timeStr;
            }
        } catch (Exception ignored) {
            return "";
        }
    }

    private void bindHero(HeroViewHolder holder, Anime anime) {
        if (anime == null) return;

        int accent = id.shisen.app.util.AnimeThemeManager.getPrimaryAccentColor(context);
        int surface = id.shisen.app.util.AnimeThemeManager.getSurfaceColor(context);
        int border = id.shisen.app.util.AnimeThemeManager.getBorderColor(context);
        boolean sao = id.shisen.app.util.AnimeThemeManager.isMobileSaoEnabled();
        boolean tensura = !id.shisen.app.ui.player.PlayerKeys.isTv()
                && id.shisen.app.util.AnimeThemeManager.isTensuraTheme(context);
        boolean liquidGlass = !id.shisen.app.ui.player.PlayerKeys.isTv()
                && id.shisen.app.util.AnimeThemeManager.isLiquidGlassTheme(context);
        boolean classic = !id.shisen.app.ui.player.PlayerKeys.isTv()
                && id.shisen.app.util.AnimeThemeManager.isClassicTheme(context);
        float d = context.getResources().getDisplayMetrics().density;
        if (holder.cardHero instanceof com.google.android.material.card.MaterialCardView) {
            id.shisen.app.util.AnimeThemeManager.applyThemedCardFrame(
                    (com.google.android.material.card.MaterialCardView) holder.cardHero, context, true);
        }
        if (holder.ivHeroSlimeAccent != null) {
            holder.ivHeroSlimeAccent.setVisibility(tensura ? View.VISIBLE : View.GONE);
        }
        if (holder.ivHeroBackdrop instanceof id.shisen.app.ui.widget.FadingPosterImageView) {
            ((id.shisen.app.ui.widget.FadingPosterImageView) holder.ivHeroBackdrop)
                    .setBottomFadeEnabled(tensura || liquidGlass, 0.42f);
        }
        if (holder.viewHeroScrimHorizontal != null) {
            if (tensura || liquidGlass) {
                holder.viewHeroScrimHorizontal.setBackground(
                        id.shisen.app.util.AnimeThemeManager.createTensuraHeroHorizontalScrimDrawable());
                holder.viewHeroScrimHorizontal.setVisibility(View.VISIBLE);
            } else {
                holder.viewHeroScrimHorizontal.setVisibility(View.GONE);
            }
        }
        if (holder.viewHeroScrim != null) {
            holder.viewHeroScrim.setVisibility(View.VISIBLE);
            if (sao) {
                holder.viewHeroScrim.setBackground(id.shisen.app.util.AnimeThemeManager.createSaoPosterScrimDrawable());
            } else if (tensura || liquidGlass) {
                holder.viewHeroScrim.setBackground(id.shisen.app.util.AnimeThemeManager.createFrostedHeroBottomScrimDrawable());
            } else {
                holder.viewHeroScrim.setBackgroundResource(R.drawable.bg_hero_gradient_scrim);
            }
        }
        if ((sao || tensura || liquidGlass || classic) && holder.layoutHeroTopChip != null) {
            id.shisen.app.util.AnimeThemeManager.applyBackgroundPreservingPadding(
                    holder.layoutHeroTopChip, id.shisen.app.util.AnimeThemeManager.createBadgeFrostDrawable(context));
        }
        if (holder.tvHeroTopRank != null) {
            holder.tvHeroTopRank.setTextColor(accent);
        }
        if (holder.tvHeroGenres != null) {
            holder.tvHeroGenres.setTextColor(tensura ? 0xFF7DD3FC : accent);
        }
        boolean darkInkPrimary = sao || tensura || classic;
        int playFgColor = darkInkPrimary ? 0xFF051224 : 0xFFF0FAFF;
        if (holder.btnHeroPlay != null) {
            if (holder.btnHeroPlay instanceof com.google.android.material.button.MaterialButton) {
                com.google.android.material.button.MaterialButton playMb =
                        (com.google.android.material.button.MaterialButton) holder.btnHeroPlay;
                playMb.setIconResource(R.drawable.ic_play);
                playMb.setIconSize(Math.round(15.5f * d));
                playMb.setIconPadding(Math.round(6f * d));
                playMb.setIconGravity(com.google.android.material.button.MaterialButton.ICON_GRAVITY_TEXT_START);
                playMb.setIconTint(android.content.res.ColorStateList.valueOf(playFgColor));
                playMb.setCornerRadius(sao ? 0 : Math.round(22f * d));
                playMb.setStrokeWidth(0);
            }
            holder.btnHeroPlay.setBackgroundTintList(null);
            holder.btnHeroPlay.setStateListAnimator(null);
            id.shisen.app.util.AnimeThemeManager.applyBackgroundPreservingPadding(
                    holder.btnHeroPlay,
                    id.shisen.app.util.AnimeThemeManager.createFrostedGlassButtonDrawable(context, true));
            holder.btnHeroPlay.setTextColor(playFgColor);
        }
        if (holder.btnHeroInfo instanceof com.google.android.material.button.MaterialButton) {
            com.google.android.material.button.MaterialButton infoBtn =
                    (com.google.android.material.button.MaterialButton) holder.btnHeroInfo;
            int infoFg = (sao || tensura || liquidGlass)
                    ? 0xFFE8F4FF
                    : androidx.core.content.ContextCompat.getColor(context, R.color.text_frost_bright);
            infoBtn.setIconResource(R.drawable.ic_info);
            infoBtn.setIconSize(Math.round(14.5f * d));
            infoBtn.setIconPadding(Math.round(6f * d));
            infoBtn.setIconGravity(com.google.android.material.button.MaterialButton.ICON_GRAVITY_TEXT_START);
            infoBtn.setIconTint(android.content.res.ColorStateList.valueOf(infoFg));
            infoBtn.setTextColor(infoFg);
            infoBtn.setBackgroundTintList(null);
            infoBtn.setCornerRadius(sao ? 0 : Math.round(22f * d));
            infoBtn.setStrokeWidth(0);
            infoBtn.setStateListAnimator(null);
            id.shisen.app.util.AnimeThemeManager.applyBackgroundPreservingPadding(
                    infoBtn,
                    id.shisen.app.util.AnimeThemeManager.createFrostedGlassButtonDrawable(context, false));
        }

        bindTitles(holder.tvHeroTitle, holder.tvHeroAltTitle, anime, "Anime Unggulan");

        if (anime.genres != null && !anime.genres.isEmpty()) {
            StringBuilder sb = new StringBuilder();
            int count = Math.min(3, anime.genres.size());
            for (int i = 0; i < count; i++) {
                sb.append(anime.genres.get(i).toUpperCase(Locale.US));
                if (i < count - 1) sb.append(" • ");
            }
            holder.tvHeroGenres.setText(sb.toString());
            holder.tvHeroGenres.setVisibility(View.VISIBLE);
        } else {
            holder.tvHeroGenres.setVisibility(View.GONE);
        }

        holder.tvHeroFormat.setText(anime.format != null ? anime.format : "TV");
        if (sao || tensura || liquidGlass || classic) {
            id.shisen.app.util.AnimeThemeManager.applyBackgroundPreservingPadding(
                    holder.tvHeroFormat, id.shisen.app.util.AnimeThemeManager.createBadgeFrostDrawable(context));
        }

        if (anime.score > 0) {
            holder.tvHeroScore.setVisibility(View.VISIBLE);
            holder.tvHeroScore.setText(String.format(Locale.US, "%.1f", anime.score));
            if (sao || tensura || liquidGlass || classic) {
                id.shisen.app.util.AnimeThemeManager.applyBackgroundPreservingPadding(
                        holder.tvHeroScore, id.shisen.app.util.AnimeThemeManager.createBadgeFrostDrawable(context));
            }
        } else {
            holder.tvHeroScore.setVisibility(View.GONE);
        }

        if (holder.tvHeroTrendingTag != null) {
            holder.tvHeroTrendingTag.setText(context.getString(R.string.hero_trending_today));
        }
        if (holder.btnHeroPlay != null) {
            holder.btnHeroPlay.setText(context.getString(R.string.hero_play_now));
        }
        if (holder.btnHeroInfo != null) {
            holder.btnHeroInfo.setText(context.getString(R.string.hero_info_detail));
        }

        String heroEps = getLocalizedHeroEps(context, anime);
        if (heroEps != null && !heroEps.isEmpty()) {
            if (anime.airingAt > 0L) {
                String sched = formatAiringSchedule(context, anime.airingAt);
                if (!sched.isEmpty()) {
                    heroEps = heroEps + " · " + sched;
                }
            }
            holder.tvHeroEps.setText(heroEps);
            holder.tvHeroEps.setVisibility(View.VISIBLE);
        } else {
            holder.tvHeroEps.setVisibility(View.GONE);
        }

        String heroImg = (anime.banner != null && !anime.banner.isEmpty() && !"null".equalsIgnoreCase(anime.banner))
                ? anime.banner : anime.poster;
        ImageLoader.load(heroImg, holder.ivHeroBackdrop);

        // Immediate click navigation to Detail
        View.OnClickListener openDetailAction = v -> {
            HapticHelper.performClick(v);
            Intent intent = new Intent(context, DetailActivity.class);
            intent.putExtra("anime", anime);
            context.startActivity(intent);
        };

        View.OnClickListener playHeroAction = v -> {
            HapticHelper.performClick(v);
            Intent intent = new Intent(context, DetailActivity.class);
            intent.putExtra("anime", anime);
            intent.putExtra("autoPlay", true);
            context.startActivity(intent);
        };

        holder.itemView.setOnClickListener(openDetailAction);
        holder.cardHero.setOnClickListener(openDetailAction);
        holder.btnHeroPlay.setOnClickListener(playHeroAction);
        holder.btnHeroInfo.setOnClickListener(openDetailAction);
    }

    private String buildSeasonYearMeta(Anime anime, boolean hasFormatBadge, String fallbackFormat) {
        String seasonStr = (anime.season != null && !anime.season.isEmpty() && !"null".equalsIgnoreCase(anime.season))
                ? getLocalizedSeasonName(context, anime.season)
                : "";
        String suffix = hasFormatBadge ? "" : (" · " + fallbackFormat);
        if (!seasonStr.isEmpty() && anime.year > 0) {
            return seasonStr + " " + anime.year + suffix;
        }
        if (anime.year > 0) {
            return anime.year + suffix;
        }
        return !seasonStr.isEmpty() ? (seasonStr + suffix) : fallbackFormat;
    }

    private void bindCard(AnimeViewHolder holder, Anime anime) {
        boolean sao = id.shisen.app.util.AnimeThemeManager.isMobileSaoEnabled();
        boolean tensura = !id.shisen.app.ui.player.PlayerKeys.isTv()
                && id.shisen.app.util.AnimeThemeManager.isTensuraTheme(context);
        boolean liquidGlass = !id.shisen.app.ui.player.PlayerKeys.isTv()
                && id.shisen.app.util.AnimeThemeManager.isLiquidGlassTheme(context);
        if (holder.cardAnime instanceof com.google.android.material.card.MaterialCardView) {
            id.shisen.app.util.AnimeThemeManager.applyThemedCardFrame(
                    (com.google.android.material.card.MaterialCardView) holder.cardAnime, context, false);
        }
        id.shisen.app.util.AnimeThemeManager.applyThemedPosterVisuals(
                holder.ivPoster, holder.viewPosterScrim, context, 0.45f);
        bindTitles(holder.tvTitle, holder.tvAltTitle, anime, "Anime");

        // Format meta string tanpa mengulang format (TV/ONA) bila badge format sudah tampil di poster
        boolean hasFormatBadge = anime.format != null && !anime.format.isEmpty();
        String fallbackFormat = hasFormatBadge ? anime.format : "Anime";
        String metaText;
        if (anime.lastPlayedEp > 0) {
            metaText = context.getString(R.string.card_last_played, anime.lastPlayedEp);
        } else if (anime.airingDay != null && !anime.airingDay.isEmpty()) {
            metaText = hasFormatBadge ? anime.airingDay : (anime.airingDay + " · " + fallbackFormat);
        } else if (anime.airingAt > 0L) {
            String schedule = formatAiringSchedule(context, anime.airingAt);
            if (!schedule.isEmpty()) {
                metaText = hasFormatBadge ? schedule : (schedule + " · " + fallbackFormat);
            } else {
                metaText = buildSeasonYearMeta(anime, hasFormatBadge, fallbackFormat);
            }
        } else {
            metaText = buildSeasonYearMeta(anime, hasFormatBadge, fallbackFormat);
        }
        holder.tvMeta.setText(metaText);

        // Format format badge
        if (hasFormatBadge) {
            holder.tvBadgeType.setVisibility(View.VISIBLE);
            holder.tvBadgeType.setText(anime.format.toUpperCase(Locale.US));
            id.shisen.app.util.AnimeThemeManager.applyBackgroundPreservingPadding(
                    holder.tvBadgeType, id.shisen.app.util.AnimeThemeManager.createBadgeFrostDrawable(context));
        } else {
            holder.tvBadgeType.setVisibility(View.GONE);
        }

        // Score badge (seragam di seluruh 5 tema)
        if (anime.score > 0) {
            holder.tvBadgeScore.setVisibility(View.VISIBLE);
            holder.tvBadgeScore.setText(String.format(Locale.US, "%.1f", anime.score));
            id.shisen.app.util.AnimeThemeManager.applyBackgroundPreservingPadding(
                    holder.tvBadgeScore, id.shisen.app.util.AnimeThemeManager.createBadgeFrostDrawable(context));
        } else {
            holder.tvBadgeScore.setVisibility(View.GONE);
        }

        // Episode counter / History / Localized Status badge
        String badge = getLocalizedBadge(context, anime);
        if (badge != null && !badge.isEmpty()) {
            holder.tvBadgeEp.setVisibility(View.VISIBLE);
            holder.tvBadgeEp.setText(badge);
            boolean isFinished = "FINISHED".equalsIgnoreCase(anime.status) || "TAMAT".equalsIgnoreCase(anime.status);
            if (isFinished) {
                if (sao || tensura || liquidGlass) {
                    id.shisen.app.util.AnimeThemeManager.applyBackgroundPreservingPadding(
                            holder.tvBadgeEp,
                            id.shisen.app.util.AnimeThemeManager.createPillDrawable(
                                    context, 0xD9064E3B, 0xFF10B981, 1f, (tensura || liquidGlass) ? 12f : 0f));
                } else {
                    holder.tvBadgeEp.setBackgroundResource(R.drawable.bg_badge_mint);
                }
            } else {
                id.shisen.app.util.AnimeThemeManager.applyBackgroundPreservingPadding(
                        holder.tvBadgeEp, id.shisen.app.util.AnimeThemeManager.createBadgeFrostDrawable(context));
            }
        } else {
            holder.tvBadgeEp.setVisibility(View.GONE);
        }

        // Load image
        ImageLoader.load(anime.poster, holder.ivPoster);

        // Direct and reliable click handling
        View.OnClickListener cardClickListener = v -> {
            HapticHelper.performClick(v);
            Intent intent = new Intent(context, DetailActivity.class);
            intent.putExtra("anime", anime);
            if (anime.isContinueItem) {
                intent.putExtra("autoPlay", true);
            }
            context.startActivity(intent);
        };

        holder.itemView.setOnClickListener(cardClickListener);
        if (holder.cardAnime != null) {
            holder.cardAnime.setOnClickListener(cardClickListener);
        }
    }

    public static class HeroViewHolder extends RecyclerView.ViewHolder {
        View cardHero, viewHeroScrim, viewHeroScrimHorizontal, layoutHeroTopChip;
        ImageView ivHeroBackdrop, ivHeroSlimeAccent;
        TextView tvHeroTopRank, tvHeroTrendingTag, tvHeroGenres, tvHeroTitle, tvHeroAltTitle, tvHeroFormat, tvHeroScore, tvHeroEps;
        Button btnHeroPlay, btnHeroInfo;

        public HeroViewHolder(@NonNull View itemView) {
            super(itemView);
            cardHero = itemView.findViewById(R.id.card_hero);
            viewHeroScrim = itemView.findViewById(R.id.view_hero_scrim);
            viewHeroScrimHorizontal = itemView.findViewById(R.id.view_hero_scrim_horizontal);
            layoutHeroTopChip = itemView.findViewById(R.id.layout_hero_top_chip);
            ivHeroBackdrop = itemView.findViewById(R.id.iv_hero_backdrop);
            ivHeroSlimeAccent = itemView.findViewById(R.id.iv_hero_slime_accent);
            tvHeroTopRank = itemView.findViewById(R.id.tv_hero_top_rank);
            tvHeroTrendingTag = itemView.findViewById(R.id.tv_hero_trending_tag);
            tvHeroGenres = itemView.findViewById(R.id.tv_hero_genres);
            tvHeroTitle = itemView.findViewById(R.id.tv_hero_title);
            tvHeroAltTitle = itemView.findViewById(R.id.tv_hero_alt_title);
            tvHeroFormat = itemView.findViewById(R.id.tv_hero_format);
            tvHeroScore = itemView.findViewById(R.id.tv_hero_score);
            tvHeroEps = itemView.findViewById(R.id.tv_hero_eps);
            btnHeroPlay = itemView.findViewById(R.id.btn_hero_play);
            btnHeroInfo = itemView.findViewById(R.id.btn_hero_info);
            if (cardHero != null) {
                cardHero.setFocusable(false);
            }
            if (btnHeroPlay != null) {
                btnHeroPlay.setFocusable(true);
                id.shisen.app.util.TvFocusHelper.attachFocusScale(btnHeroPlay, 1.05f);
            }
            if (btnHeroInfo != null) {
                btnHeroInfo.setFocusable(true);
                id.shisen.app.util.TvFocusHelper.attachFocusScale(btnHeroInfo, 1.05f);
            }
        }
    }

    public static class ContinueRowViewHolder extends RecyclerView.ViewHolder {
        final HeaderViewHolder header;
        final RecyclerView rvRow;
        final HistoryHorizontalAdapter adapter;

        public ContinueRowViewHolder(@NonNull View itemView, Context context) {
            super(itemView);
            View headerView = itemView.findViewById(R.id.continue_row_header);
            header = headerView != null ? new HeaderViewHolder(headerView) : null;
            rvRow = itemView.findViewById(R.id.rv_continue_row);
            rvRow.setLayoutManager(new androidx.recyclerview.widget.LinearLayoutManager(
                    context, androidx.recyclerview.widget.LinearLayoutManager.HORIZONTAL, false));
            rvRow.setNestedScrollingEnabled(false);
            rvRow.setItemAnimator(null);
            adapter = new HistoryHorizontalAdapter(context);
            rvRow.setAdapter(adapter);
        }
    }

    public static class HeaderViewHolder extends RecyclerView.ViewHolder {
        View viewLaneIndicator;
        TextView tvLaneTitle, tvLaneSubtitle;

        public HeaderViewHolder(@NonNull View itemView) {
            super(itemView);
            viewLaneIndicator = itemView.findViewById(R.id.view_lane_indicator);
            tvLaneTitle = itemView.findViewById(R.id.tv_lane_title);
            tvLaneSubtitle = itemView.findViewById(R.id.tv_lane_subtitle);
        }
    }

    public static class AnimeViewHolder extends RecyclerView.ViewHolder {
        View cardAnime, viewPosterScrim;
        ImageView ivPoster;
        TextView tvTitle, tvAltTitle, tvMeta, tvBadgeEp, tvBadgeScore, tvBadgeType;

        public AnimeViewHolder(@NonNull View itemView) {
            super(itemView);
            cardAnime = itemView.findViewById(R.id.card_anime);
            viewPosterScrim = itemView.findViewById(R.id.view_poster_scrim);
            ivPoster = itemView.findViewById(R.id.iv_poster);
            tvTitle = itemView.findViewById(R.id.tv_title);
            tvAltTitle = itemView.findViewById(R.id.tv_alt_title);
            tvMeta = itemView.findViewById(R.id.tv_meta);
            tvBadgeEp = itemView.findViewById(R.id.tv_badge_ep);
            tvBadgeScore = itemView.findViewById(R.id.tv_badge_score);
            tvBadgeType = itemView.findViewById(R.id.tv_badge_type);

            if (cardAnime instanceof com.google.android.material.card.MaterialCardView) {
                id.shisen.app.util.TvFocusHelper.attachCardFocus((com.google.android.material.card.MaterialCardView) cardAnime, 1.05f);
            }
        }
    }

    public static void bindTitles(TextView primary, TextView secondary, Anime anime, String fallback) {
        if (anime == null) return;
        if (primary != null) {
            primary.setText(anime.getDisplayTitle(fallback));
        }
        if (secondary != null) {
            String eng = anime.getSecondaryEnglishTitle();
            if (!eng.isEmpty()) {
                secondary.setText(eng);
                secondary.setVisibility(View.VISIBLE);
            } else {
                secondary.setVisibility(View.GONE);
            }
        }
    }

    public static String getLocalizedBadge(Context context, Anime anime) {
        if (anime == null || context == null) return "";
        if (anime.isLongRunning) {
            return context.getString(R.string.badge_long_running);
        }
        if (anime.lastPlayedEp > 0) {
            return "Ep " + anime.lastPlayedEp;
        }

        boolean isOngoing = "RELEASING".equalsIgnoreCase(anime.status) || "AIRING".equalsIgnoreCase(anime.status);
        boolean isNotYetAired = "NOT_YET_RELEASED".equalsIgnoreCase(anime.status) ||
                (isOngoing && anime.nextAiringEpisode == 1 && anime.airedEpisodesCount == 0);

        if (isNotYetAired) {
            return context.getString(R.string.badge_not_yet_aired);
        }
        if (isOngoing) {
            if (anime.airedEpisodesCount > 0) {
                if (anime.episodesCount > 0) {
                    return "Ep " + anime.airedEpisodesCount + "/" + anime.episodesCount;
                }
                return "Ep " + anime.airedEpisodesCount;
            }
            return context.getString(R.string.badge_ongoing);
        }
        if ("FINISHED".equalsIgnoreCase(anime.status) || "TAMAT".equalsIgnoreCase(anime.status)) {
            if (anime.episodesCount > 0) {
                return context.getString(R.string.card_episodes_finished_format, anime.episodesCount);
            }
            return context.getString(R.string.badge_finished);
        }
        if (anime.episodesCount > 0) {
            return context.getString(R.string.card_episodes_format, anime.episodesCount);
        }
        if (anime.format != null && !anime.format.isEmpty() && !"null".equalsIgnoreCase(anime.format)) {
            return anime.format.toUpperCase(Locale.US);
        }
        return "";
    }

    public static String getLocalizedHeroEps(Context context, Anime anime) {
        if (anime == null || context == null) return "";
        if (anime.episodesCount > 0) {
            boolean isFinished = "FINISHED".equalsIgnoreCase(anime.status) || "TAMAT".equalsIgnoreCase(anime.status);
            if (isFinished) {
                return context.getString(R.string.card_episodes_finished_format, anime.episodesCount);
            }
            return context.getString(R.string.card_episodes_format, anime.episodesCount);
        }
        return getLocalizedBadge(context, anime);
    }
}
