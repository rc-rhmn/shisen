package id.shisen.app.ui.player;

import android.app.AlertDialog;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.ContextCompat;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;

import id.shisen.app.R;
import id.shisen.app.data.db.MenatapDatabase;
import id.shisen.app.data.model.SubtitleTrack;
import id.shisen.app.data.subtitle.AiSubtitleService;
import id.shisen.app.data.subtitle.AnimeToshoClient;
import id.shisen.app.data.subtitle.KitsunekkoClient;
import id.shisen.app.data.subtitle.OpenSubtitlesClient;
import id.shisen.app.data.subtitle.SubtitleCue;
import id.shisen.app.ui.AiSubtitleUiHelper;
import id.shisen.app.util.HapticHelper;
import id.shisen.app.util.SystemUiHelper;
import id.shisen.app.util.TvFocusHelper;

/** Mengelola dialog pemilihan sumber subtitle (track, AI subtitle, pencarian online, dan URL kustom). */
class PlayerSubSourceDialogs {

    private final PlayerActivity activity;

    PlayerSubSourceDialogs(PlayerActivity activity) {
        this.activity = activity;
    }

    void showSubtitleSelectorDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(activity);
        builder.setTitle(R.string.player_dialog_sub_title);

        activity.subtitleManager.setMovieContext(activity.isCurrentAnimeMovie());
        activity.subtitleManager.setRawFallbackContext(activity.isCurrentRawProvider());
        List<String> options = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();

        boolean isSubOn = activity.subtitleManager.isSubEnabled();
        String curLang = activity.subtitleManager.getActiveLanguage();
        String curEngine = activity.subtitleManager.getActiveEngine();

        String activeBadge = " " + activity.getString(R.string.player_badge_active);
        boolean isOffline = activity.currentStreamSource != null && "Offline".equals(activity.currentStreamSource.provider);

        if (isOffline) {
            String slug = activity.anime != null ? activity.anime.slug : "";
            int epNum = activity.getCurrentEpisodeNumberSafe();
            MenatapDatabase.DownloadRecord dlRec = !slug.isEmpty()
                    ? MenatapDatabase.getInstance(activity).getDownload(slug, epNum) : null;
            File[] files = activity.streamSourceController.resolveOfflineSubtitleFiles(slug, epNum, dlRec != null ? dlRec.subtitlePath : null);
            File aiFile = files[0];
            File idFile = files[1];
            File enFile = files[2];

            if (aiFile != null) {
                boolean isAiActive = isSubOn && "id".equals(curLang) && "ai".equals(curEngine);
                options.add("[AI] Bahasa Indonesia (Offline)" + (isAiActive ? activeBadge : ""));
                actions.add(() -> activity.loadLocalSubtitleFile(aiFile, "Bahasa Indonesia [AI Offline]", "id", "ai"));
            }
            if (idFile != null) {
                boolean isIdActive = isSubOn && "id".equals(curLang) && !"ai".equals(curEngine);
                options.add("[ID] Bahasa Indonesia (Offline)" + (isIdActive ? activeBadge : ""));
                actions.add(() -> activity.loadLocalSubtitleFile(idFile, "Bahasa Indonesia [Offline]", "id", "custom"));
            }
            if (enFile != null) {
                boolean isEnActive = isSubOn && "en".equals(curLang);
                options.add("[EN] English (Original · Offline)" + (isEnActive ? activeBadge : ""));
                actions.add(() -> activity.loadLocalSubtitleFile(enFile, "English (Original · Offline)", "en", "raw"));
            }
        } else {
            boolean isSmartIdSelected = isSubOn && "id".equals(curLang) && "smart_merge".equals(curEngine);
            options.add(activity.getString(R.string.player_sub_option_smart_id) + (isSmartIdSelected ? activeBadge : ""));
            actions.add(() -> {
                if (activity.currentStreamSource != null) {
                    activity.subtitleManager.setSubEnabled(true);
                    activity.subtitleManager.setMode("id", "smart_merge");
                    activity.subtitleManager.loadFromTracks(activity.currentStreamSource.subtitles, activity.getSafeAnimeTitle(), activity.getCurrentEpisodeNumberSafe(), false);
                }
            });

            boolean isAiSelected = isSubOn && "id".equals(curLang) && "ai".equals(curEngine);
            options.add(activity.getString(R.string.player_sub_option_ai) + (isAiSelected ? activeBadge : ""));
            actions.add(() -> {
                if (activity.currentStreamSource != null) {
                    activity.subtitleManager.setSubEnabled(true);
                    activity.subtitleManager.setMode("id", "ai");
                    activity.subtitleManager.loadAiOrMimicSubtitleFromTracks(activity.currentStreamSource.subtitles, activity.getSafeAnimeTitle(), activity.getCurrentEpisodeNumberSafe(), false);
                }
            });

            if (activity.currentStreamSource != null && activity.currentStreamSource.subtitles != null) {
                SubtitleTrack fullIdTrack = SubtitleTrack.findFullIndonesianTrack(activity.currentStreamSource.subtitles);
                SubtitleTrack forcedIdTrack = SubtitleTrack.findForcedIndonesianTrack(activity.currentStreamSource.subtitles);

                if (fullIdTrack != null) {
                    boolean isIdRawSelected = isSubOn && "id".equals(curLang) && "raw".equals(curEngine)
                            && fullIdTrack.label.equals(activity.subtitleManager.getActiveLabel());
                    options.add(activity.getString(R.string.player_sub_option_native_id) + (isIdRawSelected ? activeBadge : ""));
                    actions.add(() -> {
                        activity.subtitleManager.setSubEnabled(true);
                        activity.subtitleManager.setMode("id", "raw");
                        activity.subtitleManager.loadRawTrack(fullIdTrack.url, fullIdTrack.label, "id", fullIdTrack.referer);
                    });
                }

                if (forcedIdTrack != null) {
                    boolean isForcedSelected = isSubOn && "id".equals(curLang) && "raw".equals(curEngine)
                            && forcedIdTrack.label.equals(activity.subtitleManager.getActiveLabel());
                    options.add("[ID] Bahasa Indonesia (Tanda/Lirik Saja · Forced)" + (isForcedSelected ? activeBadge : ""));
                    actions.add(() -> {
                        activity.subtitleManager.setSubEnabled(true);
                        activity.subtitleManager.setMode("id", "raw");
                        activity.subtitleManager.loadRawTrack(forcedIdTrack.url, forcedIdTrack.label, "id", forcedIdTrack.referer);
                    });
                }
            }

            String aiKey = AiSubtitleService.getKey(activity);
            String aiLabel = (aiKey != null && !aiKey.isEmpty())
                    ? activity.getString(R.string.player_sub_option_ai_fmt, AiSubtitleService.Provider.detect(aiKey).displayName)
                    : activity.getString(R.string.player_sub_option_ai_default);
            options.add(aiLabel);
            actions.add(this::showAiSubtitleSettingsDialog);

            boolean isEnSelected = isSubOn && "en".equals(curLang) && "raw".equals(curEngine);
            options.add(activity.getString(R.string.player_sub_option_native_en) + (isEnSelected ? activeBadge : ""));
            actions.add(() -> {
                activity.subtitleManager.setMovieContext(activity.isCurrentAnimeMovie());
                activity.subtitleManager.setRawFallbackContext(activity.isCurrentRawProvider());
                activity.subtitleManager.setSubEnabled(true);
                activity.subtitleManager.setMode("en", "raw");
                if (activity.currentStreamSource != null) {
                    SubtitleTrack enTrack = SubtitleTrack.findEnglishTrack(activity.currentStreamSource.subtitles);
                    if (enTrack != null && SubtitleTrack.isAnyEnglish(enTrack)) {
                        activity.subtitleManager.loadRawTrack(enTrack.url, "English (Original)", "en", enTrack.referer);
                        return;
                    }
                }
                activity.subtitleManager.loadEnglishOnlineFallback(activity.getSafeAnimeTitle(), activity.getCurrentEpisodeNumberSafe());
            });

            if (activity.currentStreamSource != null && activity.currentStreamSource.subtitles != null) {
                for (SubtitleTrack st : activity.currentStreamSource.subtitles) {
                    if (SubtitleTrack.isIndonesian(st) || SubtitleTrack.isAnyEnglish(st)) continue;
                    options.add(st.label);
                    actions.add(() -> {
                        activity.subtitleManager.setSubEnabled(true);
                        activity.subtitleManager.setMode(st.lang, "raw");
                        activity.subtitleManager.loadRawTrack(st.url, st.label, st.lang, st.referer);
                    });
                }
            }

            if (isSubOn && "id".equals(curLang)) {
                if ("ai".equals(curEngine)) {
                    options.add(activity.getString(R.string.player_sub_option_refresh_ai));
                    actions.add(() -> {
                        Toast.makeText(activity, R.string.player_toast_retranslating, Toast.LENGTH_SHORT).show();
                        if (activity.currentStreamSource != null) {
                            activity.subtitleManager.loadAiOrMimicSubtitleFromTracks(activity.currentStreamSource.subtitles, activity.getSafeAnimeTitle(), activity.getCurrentEpisodeNumberSafe(), true);
                        }
                    });
                } else if ("smart_merge".equals(curEngine) && !activity.subtitleManager.getActiveLabel().contains("Official")) {
                    options.add(activity.getString(R.string.player_sub_option_refresh_gtx));
                    actions.add(() -> {
                        Toast.makeText(activity, R.string.player_toast_retranslating, Toast.LENGTH_SHORT).show();
                        if (activity.currentStreamSource != null) {
                            activity.subtitleManager.loadFromTracks(activity.currentStreamSource.subtitles, activity.getSafeAnimeTitle(), activity.getCurrentEpisodeNumberSafe(), true);
                        }
                    });
                }
            }

            options.add(activity.getString(R.string.player_sub_option_search_online));
            actions.add(this::showOpenSubtitlesSearchDialog);
        }

        options.add(activity.getString(R.string.player_sub_option_pick_local));
        actions.add(activity::openSubtitleFilePicker);

        if (!isOffline) {
            options.add(activity.getString(R.string.player_sub_option_custom_url));
            actions.add(this::showCustomSubtitleUrlDialog);
        }

        long curOff = activity.subtitleManager.getSubtitleOffsetMs();
        String offStr = curOff == 0L ? activity.getString(R.string.player_sub_offset_synced) : String.format(Locale.US, "%+.2fs", curOff / 1000.0);
        options.add(activity.getString(R.string.player_sub_option_sync_offset, offStr));
        actions.add(() -> activity.dialogsHelper.showSubtitleOffsetPicker());

        options.add(activity.getString(R.string.player_sub_option_appearance));
        actions.add(() -> activity.dialogsHelper.showSubtitleStyleDialog());

        options.add(activity.getString(R.string.player_sub_option_disable) + (!isSubOn ? activeBadge : ""));
        actions.add(() -> {
            activity.subtitleManager.setSubEnabled(false);
            if (activity.tvSubtitles != null) {
                activity.tvSubtitles.setText("");
                activity.tvSubtitles.setVisibility(View.GONE);
            }
            activity.btnPortraitSub.setText(R.string.player_sub_off_short);
            activity.btnPortraitSub.setAlpha(0.6f);
            activity.tvSubStatus.setText(R.string.player_sub_off);
            activity.updateExoSubButtonState(false);
        });

        builder.setItems(options.toArray(new String[0]), (dialog, which) -> {
            if (which >= 0 && which < actions.size()) {
                actions.get(which).run();
            }
        });
        builder.setNegativeButton(R.string.dialog_close, null);
        AlertDialog dialog = builder.create();
        activity.trackDialog(dialog);
        SystemUiHelper.setupDialogBounds(dialog, activity);
        dialog.show();
    }

    private void showOpenSubtitlesSearchDialog() {
        Toast.makeText(activity, R.string.player_toast_searching_subs, Toast.LENGTH_SHORT).show();
        String safeTitle = activity.getSafeAnimeTitle();
        int epNumber = activity.getCurrentEpisodeNumberSafe();

        final List<AnimeToshoClient.SubtitleSearchResult> atResults = new ArrayList<>();
        final List<OpenSubtitlesClient.SubtitleSearchResult> osResults = new ArrayList<>();
        final List<KitsunekkoClient.SubtitleSearchResult> kitResults = new ArrayList<>();
        final AtomicInteger pending = new AtomicInteger(3);
        final StringBuilder lastError = new StringBuilder();

        Runnable onFinished = () -> {
            if (pending.decrementAndGet() == 0) {
                activity.runOnUiThread(() -> {
                    if (activity.isFinishing() || activity.isDestroyed()) return;
                    if (atResults.isEmpty() && osResults.isEmpty() && kitResults.isEmpty()) {
                        String msg = lastError.length() > 0
                                ? lastError.toString()
                                : activity.getString(R.string.player_toast_subs_not_found);
                        Toast.makeText(activity, msg, Toast.LENGTH_LONG).show();
                        return;
                    }

                    List<String> labels = new ArrayList<>();
                    List<Runnable> itemActions = new ArrayList<>();

                    for (AnimeToshoClient.SubtitleSearchResult at : atResults) {
                        labels.add("[AnimeTosho] " + at.filename);
                        itemActions.add(() -> downloadAndApplyAnimeToshoSub(at.downloadUrl, at.filename));
                    }
                    for (OpenSubtitlesClient.SubtitleSearchResult os : osResults) {
                        labels.add("[OpenSubtitles] " + os.filename);
                        itemActions.add(() -> downloadAndApplyOpenSubtitlesSub(os.downloadUrl, os.filename));
                    }
                    for (KitsunekkoClient.SubtitleSearchResult kr : kitResults) {
                        labels.add("[Kitsunekko] " + kr.filename);
                        itemActions.add(() -> downloadAndApplyKitsunekkoSub(kr.downloadUrl, kr.filename, epNumber));
                    }

                    AlertDialog dialog = new AlertDialog.Builder(activity)
                            .setTitle(R.string.player_dialog_fansub_title)
                            .setItems(labels.toArray(new String[0]), (d, which) -> {
                                if (which >= 0 && which < itemActions.size()) {
                                    itemActions.get(which).run();
                                }
                            })
                            .setNegativeButton(R.string.dialog_cancel, null)
                            .create();
                    activity.trackDialog(dialog);
                    SystemUiHelper.setupDialogBounds(dialog, activity);
                    dialog.show();
                });
            }
        };

        final boolean isMovie = activity.isCurrentAnimeMovie();
        AnimeToshoClient.searchAsync(safeTitle, epNumber, isMovie, isMovie, new AnimeToshoClient.SearchCallback() {
            @Override
            public void onSuccess(List<AnimeToshoClient.SubtitleSearchResult> results) {
                if (results != null) synchronized (atResults) { atResults.addAll(results); }
                onFinished.run();
            }

            @Override
            public void onError(String error) {
                synchronized (lastError) { if (lastError.length() == 0 && error != null) lastError.append(error); }
                onFinished.run();
            }
        });

        OpenSubtitlesClient.searchAsync(safeTitle, epNumber, isMovie, isMovie ? "both" : "id", new OpenSubtitlesClient.SearchCallback() {
            @Override
            public void onSuccess(List<OpenSubtitlesClient.SubtitleSearchResult> results) {
                if (results != null) synchronized (osResults) { osResults.addAll(results); }
                onFinished.run();
            }

            @Override
            public void onError(String error) {
                synchronized (lastError) { if (lastError.length() == 0 && error != null) lastError.append(error); }
                onFinished.run();
            }
        });

        KitsunekkoClient.searchAsync(safeTitle, epNumber, true, new KitsunekkoClient.SearchCallback() {
            @Override
            public void onSuccess(List<KitsunekkoClient.SubtitleSearchResult> results) {
                if (results != null) synchronized (kitResults) { kitResults.addAll(results); }
                onFinished.run();
            }

            @Override
            public void onError(String error) {
                onFinished.run();
            }
        });
    }

    private void applyDownloadedCues(String prefix, String filename, List<SubtitleCue> cues) {
        activity.runOnUiThread(() -> {
            if (activity.isFinishing() || activity.isDestroyed() || activity.subtitleManager == null) return;
            activity.subtitleManager.setCustomCues(cues, prefix + " " + filename);
            Toast.makeText(activity, activity.getString(R.string.player_toast_sub_loaded, cues.size()), Toast.LENGTH_SHORT).show();
        });
    }

    private void downloadAndApplyKitsunekkoSub(String url, String filename, int epNumber) {
        Toast.makeText(activity, activity.getString(R.string.player_toast_downloading_sub, filename), Toast.LENGTH_SHORT).show();
        KitsunekkoClient.downloadAndParseAsync(url, epNumber, new KitsunekkoClient.DownloadCallback() {
            @Override
            public void onSuccess(List<SubtitleCue> cues) {
                applyDownloadedCues("[Kitsunekko]", filename, cues);
            }

            @Override
            public void onError(String error) {
                activity.runOnUiThread(() -> {
                    if (activity.isFinishing() || activity.isDestroyed()) return;
                    Toast.makeText(activity, error, Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private void downloadAndApplyAnimeToshoSub(String url, String filename) {
        Toast.makeText(activity, activity.getString(R.string.player_toast_downloading_sub, filename), Toast.LENGTH_SHORT).show();
        AnimeToshoClient.downloadAndParseAsync(url, new AnimeToshoClient.DownloadCallback() {
            @Override
            public void onSuccess(List<SubtitleCue> cues) {
                applyDownloadedCues("[AnimeTosho]", filename, cues);
            }

            @Override
            public void onError(String error) {
                activity.runOnUiThread(() -> {
                    if (activity.isFinishing() || activity.isDestroyed()) return;
                    Toast.makeText(activity, error, Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private void downloadAndApplyOpenSubtitlesSub(String url, String filename) {
        Toast.makeText(activity, activity.getString(R.string.player_toast_downloading_sub, filename), Toast.LENGTH_SHORT).show();
        OpenSubtitlesClient.downloadAndParseAsync(url, new OpenSubtitlesClient.DownloadCallback() {
            @Override
            public void onSuccess(List<SubtitleCue> cues) {
                applyDownloadedCues("[OpenSubtitles]", filename, cues);
            }

            @Override
            public void onError(String error) {
                activity.runOnUiThread(() -> {
                    if (activity.isFinishing() || activity.isDestroyed()) return;
                    Toast.makeText(activity, error, Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    void showCustomSubtitleUrlDialog() {
        AlertDialog.Builder b = new AlertDialog.Builder(activity);
        b.setTitle(R.string.player_dialog_custom_sub_title);
        final EditText input = new EditText(activity);
        input.setHint("https://example.com/sub.vtt atau .srt");
        input.setTextColor(ContextCompat.getColor(activity, R.color.text_frost_bright));
        input.setHintTextColor(ContextCompat.getColor(activity, R.color.text_frost_dim));
        input.setSingleLine(true);
        input.setPadding(40, 30, 40, 30);
        b.setView(input);

        b.setPositiveButton(R.string.dialog_load, (dialog, which) -> {
            String url = input.getText().toString().trim();
            if (!url.isEmpty()) {
                activity.subtitleManager.setSubEnabled(true);
                activity.subtitleManager.loadRawTrack(url, "Kustom URL", "custom");
            }
        });
        b.setNegativeButton(R.string.dialog_cancel, null);
        AlertDialog dialog = b.create();
        activity.trackDialog(dialog);
        SystemUiHelper.setupDialogBounds(dialog, activity);
        dialog.show();
    }

    void showAiSubtitleSettingsDialog() {
        View dialogView = LayoutInflater.from(activity).inflate(R.layout.dialog_ai_subtitle_settings, null);
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setView(dialogView)
                .create();
        activity.trackDialog(dialog);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }

        TextView tvBadge = dialogView.findViewById(R.id.tv_ai_provider_badge);
        EditText etKey = dialogView.findViewById(R.id.et_ai_api_key);
        LinearLayout layoutChips = dialogView.findViewById(R.id.layout_model_chips);
        EditText etModel = dialogView.findViewById(R.id.et_ai_model);
        EditText etCustomPrompt = dialogView.findViewById(R.id.et_ai_custom_prompt);
        TextView btnResetPrompt = dialogView.findViewById(R.id.btn_reset_ai_prompt);
        Button btnSave = dialogView.findViewById(R.id.btn_save_ai_key);
        Button btnClear = dialogView.findViewById(R.id.btn_clear_ai_key);
        ImageButton btnClose = dialogView.findViewById(R.id.btn_close_ai_dialog);

        AiSubtitleUiHelper.bindAiSettingsForm(
                activity, etKey, etModel, etCustomPrompt, tvBadge, layoutChips, btnResetPrompt);

        final Runnable autoSaveTask = () -> {
            String newKey = etKey.getText().toString().trim();
            if (!newKey.isEmpty()) {
                boolean saved = AiSubtitleService.saveKey(activity, newKey);
                if (!saved) {
                    Toast.makeText(activity, R.string.secure_store_failed, Toast.LENGTH_LONG).show();
                }
            }
            if (etCustomPrompt != null) {
                AiSubtitleService.saveCustomPrompt(activity, etCustomPrompt.getText().toString().trim());
            }
            if (etModel != null) {
                String modelText = etModel.getText().toString().trim();
                if (!modelText.isEmpty()) {
                    AiSubtitleService.saveModel(activity, modelText);
                }
            }
        };

        final boolean[] cleared = {false};
        dialog.setOnDismissListener(d -> {
            if (!cleared[0]) autoSaveTask.run();
        });

        btnSave.setOnClickListener(v -> {
            cleared[0] = false;
            autoSaveTask.run();
            String newKey = etKey.getText().toString().trim();
            AiSubtitleService.Provider p = !newKey.isEmpty()
                    ? AiSubtitleService.Provider.detect(newKey)
                    : AiSubtitleService.getActiveProvider(activity);
            Toast.makeText(activity, activity.getString(R.string.settings_toast_ai_saved, p.displayName), Toast.LENGTH_SHORT).show();
            dialog.dismiss();
        });

        btnClear.setOnClickListener(v -> {
            cleared[0] = true;
            AiSubtitleUiHelper.clearAiSettings(
                    activity, etKey, etModel, etCustomPrompt, tvBadge, layoutChips);
        });

        btnClose.setOnClickListener(v -> {
            if (!cleared[0]) autoSaveTask.run();
            dialog.dismiss();
        });

        if (PlayerKeys.isTv()) {
            if (btnClose != null) TvFocusHelper.attachFocusScale(btnClose, 1.1f);
            if (btnSave != null) {
                TvFocusHelper.attachFocusScale(btnSave, 1.05f);
                btnSave.post(btnSave::requestFocus);
            }
            if (btnClear != null) TvFocusHelper.attachFocusScale(btnClear, 1.05f);
            if (btnResetPrompt != null) TvFocusHelper.attachFocusScale(btnResetPrompt, 1.05f);
        }

        SystemUiHelper.setupCustomDialogBounds(dialog, activity);
        dialog.show();
    }
}
