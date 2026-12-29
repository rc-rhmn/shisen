package id.shisen.app.util;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.CompoundButton;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;

import id.shisen.app.R;

/**
 * Styler untuk dialog pemilih tema dan pemetaan ulang warna/surface dialog kustom
 * agar selaras dengan tema aktif.
 */
public final class ThemeDialogStyler {

    private ThemeDialogStyler() {}

    public static void showThemeSelectorDialog(Activity activity, Runnable onThemeChanged) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;

        Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        View view = LayoutInflater.from(activity).inflate(R.layout.dialog_anime_theme_selector, null);
        dialog.setContentView(view);
        SystemUiHelper.setupCustomDialogBounds(dialog, activity);
        applyCustomDialogTheme(view, activity);

        RadioGroup rgThemes = view.findViewById(R.id.rg_anime_themes);
        RadioButton rbNeonBlue = view.findViewById(R.id.rb_theme_neon_blue);
        RadioButton rbClassic = view.findViewById(R.id.rb_theme_classic);
        RadioButton rbTensura = view.findViewById(R.id.rb_theme_tensura);
        RadioButton rbLiquidGlass = view.findViewById(R.id.rb_theme_liquid_glass);
        RadioButton rbAero = view.findViewById(R.id.rb_theme_aero);
        RadioButton rbYorha = view.findViewById(R.id.rb_theme_yorha);
        RadioButton rbMagi = view.findViewById(R.id.rb_theme_magi);
        RadioButton rbSakura = view.findViewById(R.id.rb_theme_sakura);
        View btnClose = view.findViewById(R.id.btn_close_theme_dialog);

        String current = ThemePaletteRegistry.getTheme(activity);
        if (ThemePaletteRegistry.THEME_CLASSIC.equals(current) && rbClassic != null) {
            rbClassic.setChecked(true);
        } else if (ThemePaletteRegistry.THEME_TENSURA.equals(current) && rbTensura != null) {
            rbTensura.setChecked(true);
        } else if (ThemePaletteRegistry.THEME_LIQUID_GLASS.equals(current) && rbLiquidGlass != null) {
            rbLiquidGlass.setChecked(true);
        } else if (ThemePaletteRegistry.THEME_AERO.equals(current) && rbAero != null) {
            rbAero.setChecked(true);
        } else if (ThemePaletteRegistry.THEME_YORHA.equals(current) && rbYorha != null) {
            rbYorha.setChecked(true);
        } else if (ThemePaletteRegistry.THEME_MAGI.equals(current) && rbMagi != null) {
            rbMagi.setChecked(true);
        } else if (ThemePaletteRegistry.THEME_SAKURA.equals(current) && rbSakura != null) {
            rbSakura.setChecked(true);
        } else if (rbNeonBlue != null) {
            rbNeonBlue.setChecked(true);
        }

        rgThemes.setOnCheckedChangeListener((group, checkedId) -> {
            String selected = ThemePaletteRegistry.THEME_NEON_BLUE;
            if (checkedId == R.id.rb_theme_classic) {
                selected = ThemePaletteRegistry.THEME_CLASSIC;
            } else if (checkedId == R.id.rb_theme_tensura) {
                selected = ThemePaletteRegistry.THEME_TENSURA;
            } else if (checkedId == R.id.rb_theme_liquid_glass) {
                selected = ThemePaletteRegistry.THEME_LIQUID_GLASS;
            } else if (checkedId == R.id.rb_theme_aero) {
                selected = ThemePaletteRegistry.THEME_AERO;
            } else if (checkedId == R.id.rb_theme_yorha) {
                selected = ThemePaletteRegistry.THEME_YORHA;
            } else if (checkedId == R.id.rb_theme_magi) {
                selected = ThemePaletteRegistry.THEME_MAGI;
            } else if (checkedId == R.id.rb_theme_sakura) {
                selected = ThemePaletteRegistry.THEME_SAKURA;
            }

            ThemePaletteRegistry.setTheme(activity, selected);
            SystemUiHelper.applySystemBarsTheme(activity, selected);
            applyCustomDialogTheme(view, activity);
            HapticHelper.performClick(group);

            if (onThemeChanged != null) {
                onThemeChanged.run();
            }
        });

        if (btnClose != null) {
            btnClose.setOnClickListener(v -> {
                HapticHelper.performClick(v);
                dialog.dismiss();
            });
        }

        dialog.show();
    }

    public static void applyBackgroundPreservingPadding(View view, Drawable drawable) {
        if (view == null || drawable == null) return;
        int left = view.getPaddingLeft();
        int top = view.getPaddingTop();
        int right = view.getPaddingRight();
        int bottom = view.getPaddingBottom();
        view.setBackground(drawable);
        view.setPadding(left, top, right, bottom);
    }

    /** Memetakan warna statis Shinkai pada dialog XML kustom agar selaras dengan tema aktif. */
    public static void applyCustomDialogTheme(View root, Context context) {
        if (root == null || context == null) return;
        int accent = ThemePaletteRegistry.getPrimaryAccentColor(context);
        int surface = ThemePaletteRegistry.getSurfaceColor(context);
        int border = ThemePaletteRegistry.getBorderColor(context);
        int elevated = ThemePaletteRegistry.getElevatedColor(context);
        int voidColor = ThemePaletteRegistry.getVoidColor(context);

        View panel = root;
        if (panel instanceof android.widget.FrameLayout && ((ViewGroup) panel).getChildCount() > 0) {
            panel = ((ViewGroup) panel).getChildAt(0);
        }
        if (panel instanceof android.widget.ScrollView && ((ViewGroup) panel).getChildCount() > 0) {
            panel = ((ViewGroup) panel).getChildAt(0);
        }
        if (panel != null && panel.getBackground() != null) {
            applyBackgroundPreservingPadding(panel, ThemeDrawableFactory.createDialogFrostDrawable(context));
        }

        remapDialogChildren(panel, context, accent, surface, border, elevated, voidColor);
    }

    private static boolean isAnyThemeAccent(int c) {
        return c == 0xFF38BDF8 || c == 0xFFF59E0B || c == 0xFFFB7185 || c == 0xFF00F0FF || c == 0xFF10B981
                || c == 0xFF4DC3FF || c == 0xFF67E8F9 || c == 0xFF22D3EE || c == 0xFFA3E635
                || c == 0xFFE2D5B5 || c == 0xFFFF8FAB;
    }

    private static boolean isAnyThemeSurface(int c) {
        return c == 0xFF10162A || c == 0xFF191C22 || c == 0xFF1C1226 || c == 0xFF0E1424 || c == 0xFF0E211E
                || c == 0xC40A1B38 || c == 0x6B121E33 || c == 0xFF140E22 || c == 0xFF24221A
                || c == 0x8F0F4970 || c == 0x990F4B73 || c == 0xFF261322
                || c == 0xFF1C1B17 || c == 0x780D3856;
    }

    private static boolean isAnyThemeBorder(int c) {
        return c == 0xFF233252 || c == 0xFF2E3440 || c == 0xFF381D47 || c == 0xFF1E2C4A || c == 0xFF1B3D37 || c == 0xFF243859
                || c == 0x6638BDF8 || c == 0x59FFFFFF || c == 0xFF3B265E || c == 0x66A3E635 || c == 0xFF5E5847
                || c == 0x99E0F7FF || c == 0xAAE0F7FF || c == 0x73FFB3C6
                || c == 0xFF4E4A3E || c == 0x8CE0F7FF;
    }

    private static boolean isAnyThemeElevated(int c) {
        return c == 0xFF161F38 || c == 0xFF16233B || c == 0xFF21252D
                || c == ThemePaletteRegistry.blendArgb(0xFF10162A, 0xFF233252, 0.45f)
                || c == ThemePaletteRegistry.blendArgb(0xFF1C1226, 0xFF381D47, 0.45f)
                || c == ThemePaletteRegistry.blendArgb(0xFF0E1424, 0xFF1E2C4A, 0.45f)
                || c == ThemePaletteRegistry.blendArgb(0xFF0E211E, 0xFF1B3D37, 0.45f)
                || c == ThemePaletteRegistry.blendArgb(0xC40A1B38, 0x6638BDF8, 0.45f)
                || c == ThemePaletteRegistry.blendArgb(0x6B121E33, 0x59FFFFFF, 0.45f)
                || c == ThemePaletteRegistry.blendArgb(0xFF140E22, 0xFF3B265E, 0.45f)
                || c == ThemePaletteRegistry.blendArgb(0xFF140E22, 0x66A3E635, 0.45f)
                || c == ThemePaletteRegistry.blendArgb(0xFF24221A, 0xFF5E5847, 0.45f)
                || c == ThemePaletteRegistry.blendArgb(0x8F0F4970, 0x99E0F7FF, 0.45f)
                || c == ThemePaletteRegistry.blendArgb(0xFF261322, 0x73FFB3C6, 0.45f);
    }

    private static void remapDialogChildren(View view, Context context, int accent, int surface, int border, int elevated, int voidColor) {
        if (view == null) return;
        int id = view.getId();
        // Jangan ubah swatch pratinjau warna kartu tema di dialog pengaturan
        if (id == R.id.swatch_theme_neon_blue
                || id == R.id.swatch_theme_classic
                || id == R.id.swatch_theme_tensura || id == R.id.swatch_theme_liquid_glass
                || id == R.id.swatch_theme_aero || id == R.id.swatch_theme_yorha
                || id == R.id.swatch_theme_magi || id == R.id.swatch_theme_sakura) {
            return;
        }

        boolean sao = ThemePaletteRegistry.isMobileSaoEnabled();
        String layoutMode = AppSettings.getUiLayoutMode(context);
        float d = ThemePaletteRegistry.density(context);

        if (id == R.id.rb_theme_neon_blue
                || id == R.id.rb_theme_classic || id == R.id.rb_theme_tensura
                || id == R.id.rb_theme_liquid_glass || id == R.id.rb_theme_aero
                || id == R.id.rb_theme_yorha || id == R.id.rb_theme_magi
                || id == R.id.rb_theme_sakura) {
            boolean checked = (view instanceof CompoundButton) && ((CompoundButton) view).isChecked();
            applyBackgroundPreservingPadding(view, ThemeDrawableFactory.createModalItemSurfaceDrawable(context, checked, layoutMode));
            return;
        }

        if (view instanceof android.widget.Button) {
            android.widget.Button btn = (android.widget.Button) view;
            ColorStateList bgTint = btn.getBackgroundTintList();
            boolean isPrimaryAccent = (bgTint != null && isAnyThemeAccent(bgTint.getDefaultColor()))
                    || id == R.id.btn_apply_catalog_filter
                    || id == R.id.btn_apply_toku_filter
                    || id == R.id.btn_update_now
                    || id == R.id.btn_surprise_watch
                    || id == R.id.btn_save_ai_key
                    || id == R.id.btn_batch_confirm
                    || id == R.id.btn_sync_rescan;
            btn.setBackgroundTintList(null);
            btn.setStateListAnimator(null);
            if (btn instanceof com.google.android.material.button.MaterialButton) {
                com.google.android.material.button.MaterialButton mb = (com.google.android.material.button.MaterialButton) btn;
                mb.setStrokeWidth(0);
                mb.setCornerRadius(Math.round(ThemePaletteRegistry.getThemeCornerRadiusDp(context, 20f) * d));
                ColorStateList iconTint = mb.getIconTint();
                if (iconTint != null && isAnyThemeAccent(iconTint.getDefaultColor())) {
                    mb.setIconTint(ColorStateList.valueOf(accent));
                }
            }
            if (btn.getText().length() > 0 || bgTint != null) {
                int curTextColor = btn.getCurrentTextColor();
                boolean isDangerText = (curTextColor == 0xFFEF4444 || curTextColor == 0xFFF87171);
                applyBackgroundPreservingPadding(btn, ThemeDrawableFactory.createFrostedGlassButtonDrawable(context, isPrimaryAccent, isPrimaryAccent));
                btn.setTextColor(isPrimaryAccent ? ThemePaletteRegistry.getPrimaryButtonTextColor(context) : (isDangerText ? curTextColor : 0xFFF1F5F9));
            }
        } else if (view instanceof android.widget.EditText) {
            if (sao) {
                applyBackgroundPreservingPadding(view, ThemeDrawableFactory.createSaoRecessedInputDrawable(context));
            } else {
                applyBackgroundPreservingPadding(view, ThemeDrawableFactory.createSearchCapsuleDrawable(context));
            }
        } else if (!(view instanceof ViewGroup) && !(view instanceof TextView) && !(view instanceof ImageView)) {
            ViewGroup.LayoutParams lp = view.getLayoutParams();
            boolean isThinLine = lp != null && ((lp.height > 0 && lp.height <= Math.round(3f * d))
                    || (lp.width > 0 && lp.width <= Math.round(4f * d)));
            if (isThinLine) {
                Drawable bg = view.getBackground();
                if (bg instanceof android.graphics.drawable.ColorDrawable) {
                    int bgColor = ((android.graphics.drawable.ColorDrawable) bg).getColor();
                    if (isAnyThemeAccent(bgColor)) {
                        view.setBackgroundColor(accent);
                    } else if (isAnyThemeBorder(bgColor) || bgColor == 0xFF233252) {
                        view.setBackgroundColor(ThemePaletteRegistry.getBottomDockDividerColor(context));
                    }
                } else if (bg == null) {
                    view.setBackgroundColor(ThemePaletteRegistry.getBottomDockDividerColor(context));
                }
            }
        }

        if (view instanceof androidx.appcompat.widget.SwitchCompat) {
            androidx.appcompat.widget.SwitchCompat sw = (androidx.appcompat.widget.SwitchCompat) view;
            sw.setThumbTintList(ColorStateList.valueOf(accent));
            sw.setTrackTintList(ColorStateList.valueOf(elevated));
        } else if (view instanceof TextView && !(view instanceof android.widget.Button)) {
            TextView tv = (TextView) view;
            int cur = tv.getCurrentTextColor();
            if (isAnyThemeAccent(cur)) {
                tv.setTextColor(accent);
            } else if (cur == 0xFF0A0D18 || cur == 0xFF090D16 || cur == 0xFF0F0815 || cur == 0xFF060810 || cur == 0xFF06100E) {
                tv.setTextColor(ThemePaletteRegistry.getOnAccentTextColor(context));
            }
            if (tv instanceof CompoundButton) {
                ((CompoundButton) tv).setButtonTintList(ColorStateList.valueOf(accent));
            }
            // Pertahankan background drawable khusus untuk TextView badge/pill dialog
        } else if (view instanceof ImageView) {
            ImageView iv = (ImageView) view;
            ColorStateList tint = iv.getImageTintList();
            if (tint != null && isAnyThemeAccent(tint.getDefaultColor())) {
                iv.setImageTintList(ColorStateList.valueOf(accent));
            }
        } else if (view instanceof ProgressBar) {
            ProgressBar pb = (ProgressBar) view;
            pb.setIndeterminateTintList(ColorStateList.valueOf(accent));
            pb.setProgressTintList(ColorStateList.valueOf(accent));
            pb.setProgressBackgroundTintList(ColorStateList.valueOf(border));
        } else if (view instanceof ViewGroup && (view.getBackground() instanceof GradientDrawable || view.getBackground() instanceof StateListDrawable)) {
            if (id != R.id.card_theme_neon_blue
                    && id != R.id.card_theme_classic && id != R.id.card_theme_tensura
                    && id != R.id.card_theme_liquid_glass && id != R.id.card_theme_aero
                    && id != R.id.card_theme_yorha && id != R.id.card_theme_magi
                    && id != R.id.card_theme_sakura) {
                applyBackgroundPreservingPadding(view, ThemeDrawableFactory.createModalItemSurfaceDrawable(context, view.isSelected(), layoutMode));
            }
        } else if (view.getBackground() instanceof android.graphics.drawable.ColorDrawable) {
            int bgColor = ((android.graphics.drawable.ColorDrawable) view.getBackground()).getColor();
            if (isAnyThemeBorder(bgColor)) {
                view.setBackgroundColor(ThemePaletteRegistry.getBottomDockDividerColor(context));
            } else if (isAnyThemeElevated(bgColor)) {
                view.setBackgroundColor(sao && view instanceof TextView ? Color.TRANSPARENT : elevated);
            } else if (isAnyThemeSurface(bgColor)) {
                view.setBackgroundColor(sao ? Color.TRANSPARENT : surface);
            }
        }

        if (view instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) view;
            for (int i = 0; i < vg.getChildCount(); i++) {
                remapDialogChildren(vg.getChildAt(i), context, accent, surface, border, elevated, voidColor);
            }
        }
    }
}
