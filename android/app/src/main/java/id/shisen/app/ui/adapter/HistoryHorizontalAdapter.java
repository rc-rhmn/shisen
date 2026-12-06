package id.shisen.app.ui.adapter;

import android.content.Context;
import android.content.Intent;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

import id.shisen.app.R;
import id.shisen.app.data.model.Anime;
import id.shisen.app.ui.detail.DetailActivity;
import id.shisen.app.util.HapticHelper;
import id.shisen.app.util.ImageLoader;

public class HistoryHorizontalAdapter extends RecyclerView.Adapter<HistoryHorizontalAdapter.HistoryViewHolder> {

    private final Context context;
    private final List<Anime> items = new ArrayList<>();

    public HistoryHorizontalAdapter(Context context) {
        this.context = context;
    }

    public void setData(List<Anime> newItems) {
        items.clear();
        if (newItems != null) {
            items.addAll(newItems);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public HistoryViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.item_history_card_h, parent, false);
        return new HistoryViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull HistoryViewHolder holder, int position) {
        Anime anime = items.get(position);
        int accent = id.shisen.app.util.AnimeThemeManager.getPrimaryAccentColor(context);
        int elevated = id.shisen.app.util.AnimeThemeManager.getElevatedColor(context);

        if (holder.cardHistory instanceof com.google.android.material.card.MaterialCardView) {
            id.shisen.app.util.AnimeThemeManager.applyThemedCardFrame(
                    (com.google.android.material.card.MaterialCardView) holder.cardHistory, context, false);
        }
        if (holder.ivHistoryPlay != null) {
            id.shisen.app.util.AnimeThemeManager.applyBackgroundPreservingPadding(
                    holder.ivHistoryPlay, id.shisen.app.util.AnimeThemeManager.createBadgeFrostDrawable(context));
        }
        if (holder.tvEp != null) {
            id.shisen.app.util.AnimeThemeManager.applyBackgroundPreservingPadding(
                    holder.tvEp, id.shisen.app.util.AnimeThemeManager.createBadgeFrostDrawable(context));
            holder.tvEp.setTextColor(accent);
        }
        if (holder.pbProgress != null) {
            holder.pbProgress.setProgressTintList(android.content.res.ColorStateList.valueOf(accent));
            holder.pbProgress.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(elevated));
        }

        AnimeAdapter.bindTitles(holder.tvTitle, holder.tvAltTitle, anime, "Anime");

        if (anime.lastPlayedEp > 0) {
            holder.tvEp.setText("Ep " + anime.lastPlayedEp);
        } else {
            holder.tvEp.setText(R.string.history_start);
        }

        // Persentase tonton episode terakhir; tanpa durasi tersimpan, asumsikan episode 24 menit
        int progress = 0;
        if (anime.lastPlayedProgressMs > 0) {
            long duration = anime.lastPlayedDurationMs > 0 ? anime.lastPlayedDurationMs : 1_440_000L;
            progress = (int) Math.min(100, Math.max(3, (anime.lastPlayedProgressMs * 100) / duration));
        }
        holder.pbProgress.setProgress(progress);

        String image = (anime.banner != null && !anime.banner.isEmpty() && !"null".equalsIgnoreCase(anime.banner))
                ? anime.banner : anime.poster;
        ImageLoader.load(image, holder.ivThumb);

        // Kartu (MaterialCardView) clickable sendiri, jadi listener dipasang di kartu juga
        View.OnClickListener open = v -> {
            HapticHelper.performClick(v);
            Intent intent = new Intent(context, DetailActivity.class);
            intent.putExtra("anime", anime);
            intent.putExtra("autoPlay", true);
            context.startActivity(intent);
        };
        holder.itemView.setOnClickListener(open);
        if (holder.cardHistory != null) {
            holder.cardHistory.setOnClickListener(open);
            if (id.shisen.app.ui.player.PlayerKeys.isTv()) {
                // Fokus D-pad seragam dengan kartu katalog (skala + stroke aksen)
                if (holder.cardHistory instanceof com.google.android.material.card.MaterialCardView) {
                    id.shisen.app.util.TvFocusHelper.attachCardFocus(
                            (com.google.android.material.card.MaterialCardView) holder.cardHistory, 1.05f);
                }
            } else {
                attachSpringTouch(holder.cardHistory);
            }
        }
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    private void attachSpringTouch(View v) {
        v.setOnTouchListener((view, event) -> {
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    view.animate().scaleX(0.95f).scaleY(0.95f).setDuration(120).start();
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    view.animate().scaleX(1.0f).scaleY(1.0f).setDuration(220)
                            .setInterpolator(new OvershootInterpolator(1.8f)).start();
                    break;
            }
            return false;
        });
    }

    static class HistoryViewHolder extends RecyclerView.ViewHolder {
        View cardHistory;
        ImageView ivThumb;
        ImageView ivHistoryPlay;
        TextView tvEp;
        TextView tvTitle;
        TextView tvAltTitle;
        ProgressBar pbProgress;

        public HistoryViewHolder(@NonNull View itemView) {
            super(itemView);
            cardHistory = itemView.findViewById(R.id.card_history);
            ivThumb = itemView.findViewById(R.id.iv_history_thumb);
            ivHistoryPlay = itemView.findViewById(R.id.iv_history_play);
            tvEp = itemView.findViewById(R.id.tv_history_ep);
            tvTitle = itemView.findViewById(R.id.tv_history_title);
            tvAltTitle = itemView.findViewById(R.id.tv_history_alt_title);
            pbProgress = itemView.findViewById(R.id.pb_history_progress);
        }
    }
}
