package id.shisen.app.ui;

import android.content.Context;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.ContextCompat;

import java.util.List;

import id.shisen.app.R;
import id.shisen.app.data.subtitle.AiSubtitleService;
import id.shisen.app.ui.player.PlayerKeys;
import id.shisen.app.util.AnimeThemeManager;
import id.shisen.app.util.HapticHelper;
import id.shisen.app.util.TvFocusHelper;

/** Helper bersama untuk pengikatan form BYOK AI subtitle dan chip model. */
public final class AiSubtitleUiHelper {

    private AiSubtitleUiHelper() {}

    /** Mengisi nilai awal form AI, memasang TextWatcher deteksi provider, dan tombol reset prompt. */
    public static void bindAiSettingsForm(
            Context context,
            EditText etKey,
            EditText etModel,
            EditText etPrompt,
            TextView tvStatus,
            LinearLayout layoutChips,
            View btnResetPrompt) {
        if (context == null || etKey == null) return;

        String currentKey = AiSubtitleService.getKey(context);
        if (currentKey != null && !currentKey.isEmpty()) {
            etKey.setText(currentKey);
            AiSubtitleService.Provider p = AiSubtitleService.Provider.detect(currentKey);
            if (tvStatus != null) {
                tvStatus.setText(context.getString(R.string.settings_ai_badge_active, p.displayName));
            }
        }

        AiSubtitleService.Provider activeProv = AiSubtitleService.getActiveProvider(context);
        String savedModel = AiSubtitleService.getModel(context);
        if (etModel != null) {
            etModel.setText(AiSubtitleService.getEffectiveModel(activeProv, savedModel));
        }
        if (etPrompt != null) {
            etPrompt.setText(AiSubtitleService.getCustomPrompt(context));
        }

        populateModelChips(layoutChips, context, activeProv, etModel);

        etKey.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                String input = s != null ? s.toString().trim() : "";
                AiSubtitleService.Provider p = AiSubtitleService.Provider.detect(input);
                if (tvStatus != null) {
                    if (!input.isEmpty()) {
                        tvStatus.setText(context.getString(R.string.settings_ai_badge_detected, p.displayName));
                    } else {
                        tvStatus.setText(R.string.settings_ai_badge_none);
                    }
                }
                populateModelChips(layoutChips, context, p, etModel);
                if (etModel != null && etModel.getText().toString().trim().isEmpty()) {
                    etModel.setText(AiSubtitleService.getDefaultModel(p));
                }
            }
        });

        if (btnResetPrompt != null && etPrompt != null) {
            btnResetPrompt.setOnClickListener(v -> {
                HapticHelper.performClick(v);
                etPrompt.setText("");
                AiSubtitleService.clearCustomPrompt(context);
                Toast.makeText(context, R.string.settings_toast_prompt_reset, Toast.LENGTH_SHORT).show();
            });
        }
    }

    /** Menghapus konfigurasi BYOK AI tersimpan dan mereset field UI ke default Gemini. */
    public static void clearAiSettings(
            Context context,
            EditText etKey,
            EditText etModel,
            EditText etPrompt,
            TextView tvStatus,
            LinearLayout layoutChips) {
        if (context == null) return;
        AiSubtitleService.clearKey(context);
        AiSubtitleService.clearModel(context);
        AiSubtitleService.clearCustomPrompt(context);

        if (etKey != null) etKey.setText("");
        if (etModel != null) {
            etModel.setText(AiSubtitleService.getDefaultModel(AiSubtitleService.Provider.GEMINI));
        }
        if (etPrompt != null) etPrompt.setText("");
        if (tvStatus != null) tvStatus.setText(R.string.settings_ai_badge_none);
        populateModelChips(layoutChips, context, AiSubtitleService.Provider.GEMINI, etModel);

        Toast.makeText(context, R.string.settings_toast_ai_cleared, Toast.LENGTH_SHORT).show();
    }

    /** Mengisi container chip dengan daftar model yang tersedia untuk provider terkait. */
    public static void populateModelChips(
            LinearLayout layout,
            Context context,
            AiSubtitleService.Provider provider,
            EditText etModel) {
        if (layout == null || context == null) return;
        layout.removeAllViews();

        List<String> models = AiSubtitleService.getAvailableModels(provider);
        String currentModel = etModel != null ? etModel.getText().toString().trim() : "";
        if (currentModel.isEmpty()) {
            currentModel = AiSubtitleService.getDefaultModel(provider);
        }

        float d = context.getResources().getDisplayMetrics().density;
        int padH = Math.round(12f * d);
        int padV = Math.round(8f * d);
        int minH = Math.round(40f * d);
        int marginEnd = Math.round(8f * d);
        for (String m : models) {
            TextView chip = new TextView(context);
            chip.setText(m);
            chip.setTextSize(11.5f);
            chip.setPadding(padH, padV, padH, padV);
            chip.setMinHeight(minH);
            chip.setGravity(Gravity.CENTER);
            chip.setMaxLines(1);
            chip.setEllipsize(android.text.TextUtils.TruncateAt.END);
            chip.setTypeface(chip.getTypeface(), android.graphics.Typeface.BOLD);
            chip.setFocusable(true);
            chip.setClickable(true);
            if (PlayerKeys.isTv()) {
                TvFocusHelper.attachFocusScale(chip, 1.05f);
            }

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            lp.setMargins(0, 0, marginEnd, 0);
            chip.setLayoutParams(lp);

            boolean isSelected = m.equalsIgnoreCase(currentModel);
            applyChipStyle(chip, context, isSelected);

            chip.setOnClickListener(v -> {
                HapticHelper.performSelection(v);
                if (etModel != null) {
                    etModel.setText(m);
                }
                AiSubtitleService.saveModel(context, m);
                for (int i = 0; i < layout.getChildCount(); i++) {
                    View child = layout.getChildAt(i);
                    if (child instanceof TextView) {
                        applyChipStyle((TextView) child, context, child == chip);
                    }
                }
            });

            layout.addView(chip);
        }
    }

    private static void applyChipStyle(TextView chip, Context context, boolean isSelected) {
        chip.setSelected(isSelected);
        AnimeThemeManager.applyBackgroundPreservingPadding(
                chip, AnimeThemeManager.createChipDrawable(context, isSelected));
        if (isSelected) {
            chip.setTextColor(AnimeThemeManager.getOnAccentTextColor(context));
        } else {
            chip.setTextColor(ContextCompat.getColor(context, R.color.text_frost_bright));
        }
    }
}
