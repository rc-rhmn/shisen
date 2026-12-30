package id.shisen.app.ui.player;

import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.media3.common.PlaybackParameters;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;

import id.shisen.app.R;
import id.shisen.app.data.model.Episode;
import id.shisen.app.data.subtitle.SubtitleCue;
import id.shisen.app.data.model.SubtitleTrack;
import id.shisen.app.data.subtitle.AiSubtitleService;
import id.shisen.app.data.subtitle.AnimeToshoClient;
import id.shisen.app.data.subtitle.AudioSpeechSyncEngine;
import id.shisen.app.data.subtitle.KitsunekkoClient;
import id.shisen.app.data.subtitle.OpenSubtitlesClient;
import id.shisen.app.util.AnimeThemeManager;
import id.shisen.app.util.AppSettings;
import id.shisen.app.util.HapticHelper;
import id.shisen.app.util.SystemUiHelper;

/** Mengelola seluruh dialog dan bottom sheet di PlayerActivity (subtitle, server, kualitas, speed, sleep timer, quick settings). */
class PlayerDialogsHelper {

    private static final double FPS_RATE_25_TO_23976 = 23.976 / 25.0;
    private static final double FPS_RATE_23976_TO_25 = 25.0 / 23.976;
    private static final long MAX_SUB_OFFSET_MS = 120_000L;

    private final PlayerActivity activity;
    final PlayerSubSourceDialogs subSourceDialogs;

    PlayerDialogsHelper(PlayerActivity activity) {
        this.activity = activity;
        this.subSourceDialogs = new PlayerSubSourceDialogs(activity);
    }

    void showResumeConfirmationDialog(long resumeMs, String formattedTime, int epNumber) {
        if (activity.isFinishing()) return;
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle(R.string.player_dialog_resume_title)
                .setMessage(activity.getString(R.string.player_dialog_resume_message, epNumber, formattedTime))
                .setPositiveButton(activity.getString(R.string.player_dialog_resume_action_resume, formattedTime), (d, which) -> {
                    if (activity.player != null) {
                        activity.player.seekTo(resumeMs);
                        activity.player.play();
                        Toast.makeText(activity, activity.getString(R.string.player_toast_resumed, formattedTime), Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(R.string.player_dialog_resume_action_restart, (d, which) -> {
                    if (activity.player != null) {
                        activity.player.seekTo(0);
                        activity.player.play();
                    }
                    if (activity.anime != null && activity.anime.slug != null) {
                        activity.historySyncHelper.clearEpisodeProgressAsync(activity.anime.slug, epNumber);
                    }
                })
                .setOnCancelListener(d -> {
                    if (activity.player != null) {
                        activity.player.seekTo(resumeMs);
                        activity.player.play();
                    }
                })
                .create();
        activity.trackDialog(dialog);
        SystemUiHelper.setupDialogBounds(dialog, activity);
        dialog.show();
    }

    void showQualityDialog() {
        if (PlayerKeys.isTv()) {
            showTvLegacyQualityDialog();
            return;
        }
        // 1. Jika sumber non-ABR menyediakan mirror URL per resolusi (mis. Otakudesu 720p/480p/360p)
        if (activity.currentStreamSource != null && activity.currentStreamSource.qualityUrls != null
                && activity.currentStreamSource.qualityUrls.size() >= 2) {
            List<String> labels = new ArrayList<>(activity.currentStreamSource.qualityUrls.keySet());
            int selectedIndex = 0;
            String curQ = activity.currentStreamSource.quality != null ? activity.currentStreamSource.quality : "";
            for (int i = 0; i < labels.size(); i++) {
                if (labels.get(i).equalsIgnoreCase(curQ)) {
                    selectedIndex = i;
                    break;
                }
            }
            AlertDialog dialog = new AlertDialog.Builder(activity)
                    .setTitle(R.string.player_dialog_quality_title)
                    .setSingleChoiceItems(labels.toArray(new CharSequence[0]), selectedIndex, (d, which) -> {
                        String chosenKey = labels.get(which);
                        String chosenUrl = activity.currentStreamSource.qualityUrls.get(chosenKey);
                        if (chosenUrl != null && !chosenUrl.isEmpty() && activity.player != null
                                && activity.currentIndex >= 0 && activity.currentIndex < activity.episodeList.size()) {
                            long resumeMs = activity.player.getCurrentPosition();
                            activity.currentStreamSource.url = chosenUrl;
                            activity.currentStreamSource.quality = chosenKey;
                            activity.currentStreamSource.isHls = chosenUrl.contains(".m3u8");
                            activity.engineController.setQualityButtonsText(chosenKey);
                            activity.streamSourceController.startExoPlayback(activity.currentStreamSource, activity.episodeList.get(activity.currentIndex), resumeMs);
                            Toast.makeText(activity, activity.getString(R.string.player_toast_quality_changed, chosenKey), Toast.LENGTH_SHORT).show();
                        }
                        d.dismiss();
                    })
                    .setNegativeButton(R.string.dialog_cancel, null)
                    .create();
            activity.trackDialog(dialog);
            SystemUiHelper.setupDialogBounds(dialog, activity);
            dialog.show();
            return;
        }

        // 2. Periksa varian resolusi HLS nyata yang didukung perangkat
        List<Integer> availableHeights = activity.engineController.getSupportedVideoHeights();
        List<CharSequence> qualitiesList = new ArrayList<>();
        List<String> keysList = new ArrayList<>();

        if (availableHeights.size() == 1) {
            int singleH = availableHeights.get(0);
            qualitiesList.add(activity.getString(R.string.player_quality_single_item, singleH));
            keysList.add("auto");
        } else if (availableHeights.size() >= 2) {
            int activeH = activity.engineController.getActiveVideoHeight();
            qualitiesList.add(activeH > 0
                    ? activity.getString(R.string.player_quality_auto_active_item, activeH)
                    : activity.getString(R.string.player_quality_auto_item));
            keysList.add("auto");
            for (int h : availableHeights) {
                String label = h >= 1080 ? activity.getString(R.string.player_quality_1080_item)
                        : h >= 720 ? activity.getString(R.string.player_quality_720_item)
                        : h >= 480 ? activity.getString(R.string.player_quality_480_item)
                        : h >= 360 ? activity.getString(R.string.player_quality_360_item)
                        : (h + "p");
                if (h != 1080 && h != 720 && h != 480 && h != 360) {
                    label = h + "p";
                }
                qualitiesList.add(label);
                keysList.add(String.valueOf(h));
            }
        } else {
            Collections.addAll(qualitiesList,
                    activity.getString(R.string.player_quality_auto_item),
                    activity.getString(R.string.player_quality_1080_item),
                    activity.getString(R.string.player_quality_720_item),
                    activity.getString(R.string.player_quality_480_item),
                    activity.getString(R.string.player_quality_360_item));
            Collections.addAll(keysList, "auto", "1080", "720", "480", "360");
        }

        String savedQuality = activity.getSharedPreferences("menatap_player_prefs", Context.MODE_PRIVATE)
                .getString("pref_quality", "auto");
        int selectedIndex = 0;
        if (availableHeights.size() != 1 && savedQuality != null) {
            for (int i = 0; i < keysList.size(); i++) {
                if (savedQuality.toLowerCase(Locale.US).contains(keysList.get(i))) {
                    selectedIndex = i;
                    break;
                }
            }
        }

        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle(R.string.player_dialog_quality_title)
                .setSingleChoiceItems(qualitiesList.toArray(new CharSequence[0]), selectedIndex, (d, which) -> {
                    String key = keysList.get(which);
                    String label = availableHeights.size() == 1
                            ? (availableHeights.get(0) + "p")
                            : ("auto".equals(key) ? "Auto" : (key + "p"));
                    activity.engineController.setQualityButtonsText(label);
                    activity.engineController.applyHlsTrackSelection(key);
                    activity.getSharedPreferences("menatap_player_prefs", Context.MODE_PRIVATE)
                            .edit().putString("pref_quality", key).apply();
                    Toast.makeText(activity, activity.getString(R.string.player_toast_quality_changed, label), Toast.LENGTH_SHORT).show();
                    d.dismiss();
                })
                .setNegativeButton(R.string.dialog_cancel, null)
                .create();
        activity.trackDialog(dialog);
        SystemUiHelper.setupDialogBounds(dialog, activity);
        dialog.show();
    }

    private void showTvLegacyQualityDialog() {
        CharSequence[] qualities = {
                activity.getString(R.string.player_quality_auto_item),
                activity.getString(R.string.player_quality_1080_item),
                activity.getString(R.string.player_quality_720_item),
                activity.getString(R.string.player_quality_480_item),
                activity.getString(R.string.player_quality_360_item)
        };
        String[] qKeys = {"auto", "1080", "720", "480", "360"};

        int selectedIndex = 0;
        String cur = activity.btnQuality.getText().toString();
        for (int i = 0; i < qKeys.length; i++) {
            if (cur.toLowerCase().contains(qKeys[i])) {
                selectedIndex = i;
                break;
            }
        }

        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle(R.string.player_dialog_quality_title)
                .setSingleChoiceItems(qualities, selectedIndex, (d, which) -> {
                    String key = qKeys[which];
                    String label = qualities[which].toString().split(" ")[0];
                    activity.engineController.setQualityButtonsText(label);
                    activity.engineController.applyHlsTrackSelection(key);
                    activity.getSharedPreferences("menatap_player_prefs", Context.MODE_PRIVATE)
                            .edit().putString("pref_quality", key).apply();
                    Toast.makeText(activity, activity.getString(R.string.player_toast_quality_changed, label), Toast.LENGTH_SHORT).show();
                    d.dismiss();
                })
                .setNegativeButton(R.string.dialog_cancel, null)
                .create();
        activity.trackDialog(dialog);
        SystemUiHelper.setupDialogBounds(dialog, activity);
        dialog.show();
    }

    void showServerSelectorDialog() {
        int miruroResId = activity.getResources().getIdentifier("player_server_miruro_item", "string", activity.getPackageName());
        CharSequence miruroLabel = miruroResId != 0 ? activity.getString(miruroResId) : "Miruro (Auto)";
        CharSequence[] servers = {
                miruroLabel,
                activity.getString(R.string.player_server_hianime_item),
                activity.getString(R.string.player_server_hianimes_se_item),
                activity.getString(R.string.player_server_anichan_item),
                activity.getString(R.string.player_server_otakudesu_item),
                activity.getString(R.string.player_server_archive_item)
        };
        String[] serverKeys = {"miruro", "hianime", "hianimes_se", "anichan", "otakudesu", "archive"};

        int selectedIdx = 0;
        for (int i = 0; i < serverKeys.length; i++) {
            if (serverKeys[i].equalsIgnoreCase(activity.preferredServer)) {
                selectedIdx = i;
                break;
            }
        }

        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle(R.string.player_dialog_server_title)
                .setSingleChoiceItems(servers, selectedIdx, (d, which) -> {
                    activity.preferredServer = serverKeys[which];
                    d.dismiss();
                    Toast.makeText(activity, activity.getString(R.string.player_toast_server_switching, servers[which].toString().split(" ")[0]), Toast.LENGTH_SHORT).show();
                    if (!activity.episodeList.isEmpty() && activity.currentIndex < activity.episodeList.size()) {
                        activity.playEpisodeWithServer(activity.currentIndex, activity.preferredServer, -1, false);
                    }
                })
                .setNegativeButton(R.string.dialog_cancel, null)
                .create();
        activity.trackDialog(dialog);
        SystemUiHelper.setupDialogBounds(dialog, activity);
        dialog.show();
    }

    void showTvStreamErrorDialog(String message) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("Stream Bermasalah")
                .setMessage(message)
                .setPositiveButton("Coba Lagi", (d, w) -> {
                    if (!activity.episodeList.isEmpty() && activity.currentIndex < activity.episodeList.size()) {
                        activity.playEpisodeWithServer(activity.currentIndex, activity.preferredServer, -1, true);
                    }
                })
                .setNeutralButton("Ganti Server", (d, w) -> showServerSelectorDialog())
                .setNegativeButton("Kembali", (d, w) -> activity.finish())
                .create();
        activity.trackDialog(dialog);
        SystemUiHelper.setupDialogBounds(dialog, activity);
        dialog.show();
    }

    void showTvEpisodeSelectorDialog() {
        if (activity.episodeList.isEmpty()) return;
        CharSequence[] items = new CharSequence[activity.episodeList.size()];
        for (int i = 0; i < activity.episodeList.size(); i++) {
            Episode ep = activity.episodeList.get(i);
            items[i] = "Episode " + ep.number + (i == activity.currentIndex ? " " + activity.getString(R.string.player_badge_active) : "");
        }
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("Pilih Episode")
                .setSingleChoiceItems(items, activity.currentIndex, (d, which) -> {
                    d.dismiss();
                    if (which >= 0 && which < activity.episodeList.size() && which != activity.currentIndex) {
                        activity.playEpisodeWithServer(which, activity.preferredServer);
                    }
                })
                .setNegativeButton(R.string.dialog_cancel, null)
                .create();
        activity.trackDialog(dialog);
        SystemUiHelper.setupDialogBounds(dialog, activity);
        dialog.show();
    }

    void showSpeedDialog() {
        CharSequence[] speeds = {"0.5x", "0.75x", activity.getString(R.string.player_speed_normal_item), "1.25x", "1.5x", "2.0x"};
        float[] speedVals = {0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f};

        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle(R.string.player_dialog_speed_title)
                .setItems(speeds, (d, which) -> {
                    activity.currentSpeed = speedVals[which];
                    if (activity.player != null) {
                        activity.player.setPlaybackParameters(new PlaybackParameters(activity.currentSpeed));
                    }
                    String label = String.format(Locale.US, "%.1fx", activity.currentSpeed);
                    activity.btnPortraitSpeed.setText(label);
                    activity.btnSpeed.setText(label);
                    d.dismiss();
                })
                .create();
        activity.trackDialog(dialog);
        SystemUiHelper.setupDialogBounds(dialog, activity);
        dialog.show();
    }

    void showSubtitleSelectorDialog() {
        subSourceDialogs.showSubtitleSelectorDialog();
    }

    private String getSubtitleSizeLabel(String size, boolean isTv) {
        if (isTv) {
            return activity.getString(PlayerActivity.TV_SUB_SIZE_RES[PlayerActivity.findSizeIndex(PlayerActivity.TV_SUB_SIZE_KEYS, size, 2)]);
        }
        return activity.getString(PlayerActivity.MOBILE_SUB_SIZE_RES[PlayerActivity.findSizeIndex(PlayerActivity.MOBILE_SUB_SIZE_KEYS, size, 1)]);
    }

    void showSubtitleStyleDialog() {
        SharedPreferences sp = activity.getSharedPreferences("menatap_player_prefs", Context.MODE_PRIVATE);
        boolean isTv = PlayerKeys.isTv();
        String defaultSize = PlayerActivity.getDefaultSubtitleSizeKey(isTv);
        String curPos = sp.getString("sub_pos", "low");
        String curBg = sp.getString("sub_bg", "subtle");
        String curSize = sp.getString("sub_size", defaultSize);

        String posLabel = "low".equals(curPos) ? activity.getString(R.string.player_sub_pos_low)
                : ("mid".equals(curPos) ? activity.getString(R.string.player_sub_pos_mid) : activity.getString(R.string.player_sub_pos_high));
        String bgLabel = "transparent".equals(curBg) ? activity.getString(R.string.player_sub_bg_transparent)
                : ("subtle".equals(curBg) ? activity.getString(R.string.player_sub_bg_subtle)
                : ("medium".equals(curBg) ? activity.getString(R.string.player_sub_bg_medium) : activity.getString(R.string.player_sub_bg_dark)));
        String sizeLabel = getSubtitleSizeLabel(curSize, isTv);

        long curOff = activity.subtitleManager.getSubtitleOffsetMs();
        String offLabel = curOff == 0L ? activity.getString(R.string.player_sub_offset_synced) : String.format(Locale.US, "%+.2fs", curOff / 1000.0);

        String[] menu = new String[]{
                activity.getString(R.string.player_sub_style_pos_fmt, posLabel),
                activity.getString(R.string.player_sub_style_bg_fmt, bgLabel),
                activity.getString(R.string.player_sub_style_size_fmt, sizeLabel),
                activity.getString(R.string.player_sub_style_offset_fmt, offLabel),
                activity.getString(R.string.player_sub_reset_default)
        };

        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle(R.string.player_dialog_sub_style_title)
                .setItems(menu, (d, which) -> {
                    if (which == 0) {
                        showPositionPicker(sp);
                    } else if (which == 1) {
                        showBackgroundPicker(sp);
                    } else if (which == 2) {
                        showSizePicker(sp);
                    } else if (which == 3) {
                        showSubtitleOffsetPicker();
                    } else if (which == 4) {
                        activity.subtitleManager.setSubtitleOffsetMs(0L);
                        sp.edit().putString("sub_pos", "low").putString("sub_bg", "subtle").putString("sub_size", defaultSize).apply();
                        activity.layoutController.applySubtitleStyle();
                        Toast.makeText(activity, R.string.player_toast_sub_style_reset, Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(R.string.dialog_close, null)
                .create();
        activity.trackDialog(dialog);
        SystemUiHelper.setupDialogBounds(dialog, activity);
        dialog.show();
    }

    private void showPositionPicker(SharedPreferences sp) {
        String[] options = {
                activity.getString(R.string.player_sub_pos_low),
                activity.getString(R.string.player_sub_pos_mid),
                activity.getString(R.string.player_sub_pos_high)
        };
        String cur = sp.getString("sub_pos", "low");
        int checked = "high".equals(cur) ? 2 : ("mid".equals(cur) ? 1 : 0);

        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle(R.string.player_dialog_sub_pos_title)
                .setSingleChoiceItems(options, checked, (d, which) -> {
                    String val = which == 2 ? "high" : (which == 1 ? "mid" : "low");
                    sp.edit().putString("sub_pos", val).apply();
                    activity.layoutController.applySubtitleStyle();
                    d.dismiss();
                })
                .setNegativeButton(R.string.dialog_cancel, null)
                .create();
        activity.trackDialog(dialog);
        SystemUiHelper.setupDialogBounds(dialog, activity);
        dialog.show();
    }

    private void showBackgroundPicker(SharedPreferences sp) {
        String[] options = {
                activity.getString(R.string.player_sub_bg_transparent),
                activity.getString(R.string.player_sub_bg_subtle),
                activity.getString(R.string.player_sub_bg_medium),
                activity.getString(R.string.player_sub_bg_dark)
        };
        String cur = sp.getString("sub_bg", "subtle");
        int checked = "dark".equals(cur) ? 3 : ("medium".equals(cur) ? 2 : ("transparent".equals(cur) ? 0 : 1));

        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle(R.string.player_dialog_sub_bg_title)
                .setSingleChoiceItems(options, checked, (d, which) -> {
                    String val = which == 3 ? "dark" : (which == 2 ? "medium" : (which == 0 ? "transparent" : "subtle"));
                    sp.edit().putString("sub_bg", val).apply();
                    activity.layoutController.applySubtitleStyle();
                    d.dismiss();
                })
                .setNegativeButton(R.string.dialog_cancel, null)
                .create();
        activity.trackDialog(dialog);
        SystemUiHelper.setupDialogBounds(dialog, activity);
        dialog.show();
    }

    private void showSizePicker(SharedPreferences sp) {
        boolean isTv = PlayerKeys.isTv();
        String[] keys = isTv ? PlayerActivity.TV_SUB_SIZE_KEYS : PlayerActivity.MOBILE_SUB_SIZE_KEYS;
        int[] resIds = isTv ? PlayerActivity.TV_SUB_SIZE_RES : PlayerActivity.MOBILE_SUB_SIZE_RES;
        String[] options = new String[resIds.length];
        for (int i = 0; i < resIds.length; i++) {
            options[i] = activity.getString(resIds[i]);
        }
        String defaultSize = PlayerActivity.getDefaultSubtitleSizeKey(isTv);
        String cur = sp.getString("sub_size", defaultSize);
        int checked = PlayerActivity.findSizeIndex(keys, cur, isTv ? 2 : 1);

        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle(R.string.player_dialog_sub_size_title)
                .setSingleChoiceItems(options, checked, (d, which) -> {
                    String val = (which >= 0 && which < keys.length) ? keys[which] : defaultSize;
                    sp.edit().putString("sub_size", val).apply();
                    activity.layoutController.applySubtitleStyle();
                    d.dismiss();
                })
                .setNegativeButton(R.string.dialog_cancel, null)
                .create();
        activity.trackDialog(dialog);
        SystemUiHelper.setupDialogBounds(dialog, activity);
        dialog.show();
    }

    String formatOffsetSeconds(long offsetMs) {
        if (offsetMs == 0L) return "0.00s";
        return String.format(Locale.US, "%+.2fs", offsetMs / 1000.0);
    }

    void refreshSyncDialogLiveState() {
        if (activity.tvActiveSyncOffset != null && activity.subtitleManager != null) {
            activity.tvActiveSyncOffset.setText(formatOffsetSeconds(activity.subtitleManager.getSubtitleOffsetMs()));
        }
        if (activity.tvActiveSyncStatus != null) {
            boolean autoOn = AppSettings.isSubtitleAutoSyncEnabled(activity);
            if (!autoOn) {
                activity.tvActiveSyncStatus.setText(R.string.player_sync_status_off);
            } else if (activity.manualSyncOverride) {
                activity.tvActiveSyncStatus.setText(R.string.player_sync_status_manual);
            } else if (activity.audioSyncEngine != null && activity.audioSyncEngine.getLastCorrelation() >= 0.34) {
                activity.tvActiveSyncStatus.setText(activity.getString(R.string.player_sync_status_locked, activity.audioSyncEngine.getLastCorrelation()));
            } else {
                activity.tvActiveSyncStatus.setText(R.string.player_sync_status_listening);
            }
        }
    }

    void showSubtitleOffsetPicker() {
        if (activity.subtitleManager == null) return;
        View view = LayoutInflater.from(activity).inflate(R.layout.dialog_subtitle_sync, null);
        Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(view);
        activity.trackDialog(dialog);
        AnimeThemeManager.applyCustomDialogTheme(view, activity);

        activity.tvActiveSyncOffset = view.findViewById(R.id.tv_sync_offset_value);
        activity.tvActiveSyncStatus = view.findViewById(R.id.tv_sync_status);
        ImageView ivIcon = view.findViewById(R.id.iv_sync_header_icon);
        int accent = AnimeThemeManager.getPrimaryAccentColor(activity);
        if (ivIcon != null) ivIcon.setImageTintList(ColorStateList.valueOf(accent));

        View btnClose = view.findViewById(R.id.btn_sync_close);
        Button btnM10 = view.findViewById(R.id.btn_sync_m10);
        Button btnM2 = view.findViewById(R.id.btn_sync_m2);
        Button btnM05 = view.findViewById(R.id.btn_sync_m05);
        Button btnReset = view.findViewById(R.id.btn_sync_reset);
        Button btnP05 = view.findViewById(R.id.btn_sync_p05);
        Button btnP2 = view.findViewById(R.id.btn_sync_p2);
        Button btnP10 = view.findViewById(R.id.btn_sync_p10);
        Button btnFpsNormal = view.findViewById(R.id.btn_sync_fps_normal);
        Button btnFps25To23 = view.findViewById(R.id.btn_sync_fps_pal_to_ntsc);
        Button btnFps23To25 = view.findViewById(R.id.btn_sync_fps_ntsc_to_pal);
        com.google.android.material.switchmaterial.SwitchMaterial switchAuto = view.findViewById(R.id.switch_sub_auto_sync);
        Button btnRescan = view.findViewById(R.id.btn_sync_rescan);

        Runnable refreshFpsButtons = () -> {
            double r = activity.subtitleManager.getSubtitleRateScale();
            int defColor = androidx.core.content.ContextCompat.getColor(activity, R.color.text_frost_bright);
            btnFpsNormal.setTextColor(Math.abs(r - 1.0) < 0.005 ? accent : defColor);
            btnFps25To23.setTextColor(Math.abs(r - FPS_RATE_25_TO_23976) < 0.005 ? accent : defColor);
            btnFps23To25.setTextColor(Math.abs(r - FPS_RATE_23976_TO_25) < 0.005 ? accent : defColor);
        };

        View.OnClickListener stepAction = v -> {
            HapticHelper.performClick(v);
            long delta = 0L;
            int id = v.getId();
            if (id == R.id.btn_sync_m10) delta = -10_000L;
            else if (id == R.id.btn_sync_m2) delta = -2_000L;
            else if (id == R.id.btn_sync_m05) delta = -500L;
            else if (id == R.id.btn_sync_p05) delta = 500L;
            else if (id == R.id.btn_sync_p2) delta = 2_000L;
            else if (id == R.id.btn_sync_p10) delta = 10_000L;

            long next = (id == R.id.btn_sync_reset)
                    ? 0L
                    : Math.max(-MAX_SUB_OFFSET_MS, Math.min(MAX_SUB_OFFSET_MS, activity.subtitleManager.getSubtitleOffsetMs() + delta));
            activity.manualSyncOverride = (id != R.id.btn_sync_reset);
            if (activity.audioSyncEngine != null) {
                activity.audioSyncEngine.setCurrentAppliedOffsetMs(next);
                if (activity.manualSyncOverride) {
                    activity.audioSyncEngine.setActive(false);
                } else {
                    activity.subtitleSyncController.updateAudioSyncForLoadedSubtitles();
                }
            }
            activity.subtitleManager.setSubtitleOffsetMs(next);
            activity.saveCurrentSyncPrefs();
            refreshSyncDialogLiveState();
        };

        btnM10.setOnClickListener(stepAction);
        btnM2.setOnClickListener(stepAction);
        btnM05.setOnClickListener(stepAction);
        btnReset.setOnClickListener(stepAction);
        btnP05.setOnClickListener(stepAction);
        btnP2.setOnClickListener(stepAction);
        btnP10.setOnClickListener(stepAction);

        View.OnClickListener fpsAction = v -> {
            HapticHelper.performClick(v);
            double rate = 1.0;
            if (v.getId() == R.id.btn_sync_fps_pal_to_ntsc) rate = FPS_RATE_25_TO_23976;
            else if (v.getId() == R.id.btn_sync_fps_ntsc_to_pal) rate = FPS_RATE_23976_TO_25;
            activity.subtitleManager.setSubtitleRateScale(rate);
            if (activity.audioSyncEngine != null) {
                activity.audioSyncEngine.setSubtitleTimeline(activity.subtitleManager.getActiveCuesSnapshot(), rate);
            }
            activity.saveCurrentSyncPrefs();
            refreshFpsButtons.run();
        };
        btnFpsNormal.setOnClickListener(fpsAction);
        btnFps25To23.setOnClickListener(fpsAction);
        btnFps23To25.setOnClickListener(fpsAction);

        switchAuto.setChecked(AppSettings.isSubtitleAutoSyncEnabled(activity));
        switchAuto.setOnCheckedChangeListener((buttonView, isChecked) -> {
            AppSettings.setSubtitleAutoSyncEnabled(activity, isChecked);
            if (isChecked) {
                activity.manualSyncOverride = false;
                activity.subtitleSyncController.updateAudioSyncForLoadedSubtitles();
            } else if (activity.audioSyncEngine != null) {
                activity.audioSyncEngine.setActive(false);
            }
            refreshSyncDialogLiveState();
        });

        btnRescan.setOnClickListener(v -> {
            HapticHelper.performClick(v);
            activity.manualSyncOverride = false;
            AppSettings.setSubtitleAutoSyncEnabled(activity, true);
            switchAuto.setChecked(true);
            if (activity.audioSyncEngine != null) {
                activity.audioSyncEngine.setSubtitleTimeline(activity.subtitleManager.getActiveCuesSnapshot(), activity.subtitleManager.getSubtitleRateScale());
                activity.audioSyncEngine.setActive(true);
                activity.historySyncHelper.executeDb(() -> {
                    AudioSpeechSyncEngine.EvaluationResult res = activity.audioSyncEngine.evaluateNow(true);
                    activity.runOnUiThread(() -> {
                        if (activity.isFinishing() || activity.isDestroyed()) return;
                        if (res.confident) {
                            activity.subtitleManager.setSubtitleOffsetMs(res.bestOffsetMs);
                            activity.saveCurrentSyncPrefs();
                            Toast.makeText(activity, activity.getString(R.string.player_sync_toast_applied,
                                    formatOffsetSeconds(res.bestOffsetMs)), Toast.LENGTH_SHORT).show();
                        } else if (res.observedBins < 180) {
                            int sec = res.observedBins / 10;
                            Toast.makeText(activity, activity.getString(R.string.player_sync_toast_rescan_waiting, sec), Toast.LENGTH_SHORT).show();
                        } else {
                            Toast.makeText(activity, activity.getString(R.string.player_sync_toast_rescan_no_match, res.bestCorrelation), Toast.LENGTH_SHORT).show();
                        }
                        refreshSyncDialogLiveState();
                    });
                });
            }
            refreshSyncDialogLiveState();
        });

        btnClose.setOnClickListener(v -> dialog.dismiss());
        dialog.setOnDismissListener(d -> {
            activity.tvActiveSyncOffset = null;
            activity.tvActiveSyncStatus = null;
        });

        refreshSyncDialogLiveState();
        refreshFpsButtons.run();

        if (PlayerKeys.isTv()) {
            View[] focusables = {btnClose, btnM10, btnM2, btnM05, btnReset, btnP05, btnP2, btnP10,
                    btnFpsNormal, btnFps25To23, btnFps23To25, switchAuto, btnRescan};
            for (View f : focusables) {
                id.shisen.app.util.TvFocusHelper.attachFocusScale(f, 1.06f);
            }
            btnReset.post(btnReset::requestFocus);
        }

        Window win = dialog.getWindow();
        if (win != null) {
            win.setBackgroundDrawableResource(android.R.color.transparent);
            win.setDimAmount(0.48f);
        }
        SystemUiHelper.setupCustomDialogBounds(dialog, activity);
        dialog.show();
    }

    void showPlayerUnifiedSettingsDialog() {
        if (activity.activeQsDialog != null && activity.activeQsDialog.isShowing()) {
            activity.activeQsDialog.dismiss();
        }
        String subLabel = activity.subtitleManager.isSubEnabled()
                ? activity.subtitleManager.getActiveLanguage().toUpperCase(Locale.US)
                : activity.getString(R.string.player_status_disabled);
        long curOff = activity.subtitleManager.getSubtitleOffsetMs();
        String offsetLabel = curOff == 0L ? "0.0s" : String.format(Locale.US, "%+.2fs", curOff / 1000.0);
        String qualityLabel = activity.btnQuality != null && activity.btnQuality.getText() != null ? activity.btnQuality.getText().toString() : "Auto";
        String serverLabel = "hianimes_se".equalsIgnoreCase(activity.preferredServer) ? "HIANIMES.SE" : activity.preferredServer.toUpperCase(Locale.US);
        String speedLabel = activity.btnSpeed != null && activity.btnSpeed.getText() != null ? activity.btnSpeed.getText().toString() : "1.0x";
        String aspectLabel = activity.btnAspect != null && activity.btnAspect.getText() != null ? activity.btnAspect.getText().toString() : "Fit";

        boolean isTv = PlayerKeys.isTv();
        boolean isLandscape = activity.layoutController.isLandscapeLayoutActive();

        View sheetView = LayoutInflater.from(activity).inflate(R.layout.dialog_player_quick_settings, null);
        Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(sheetView);
        activity.activeQsDialog = dialog;
        dialog.setOnDismissListener(d -> {
            if (activity.activeQsDialog == d) activity.activeQsDialog = null;
            activity.tvSleepTimerRowValue = null;
        });
        activity.trackDialog(dialog);

        AnimeThemeManager.applyCustomDialogTheme(sheetView, activity);
        View handle = sheetView.findViewById(R.id.view_qs_handle);
        if (handle != null) {
            handle.setVisibility(isLandscape ? View.GONE : View.VISIBLE);
        }
        if (!isLandscape) {
            final int origL = sheetView.getPaddingLeft();
            final int origT = sheetView.getPaddingTop();
            final int origR = sheetView.getPaddingRight();
            final int origB = sheetView.getPaddingBottom();
            ViewCompat.setOnApplyWindowInsetsListener(sheetView, (v, wi) -> {
                Insets nav = wi.getInsets(WindowInsetsCompat.Type.navigationBars());
                v.setPadding(origL, origT, origR, origB + nav.bottom);
                return wi;
            });
        }
        ImageView headerIcon = sheetView.findViewById(R.id.iv_qs_header_icon);
        int accent = AnimeThemeManager.getPrimaryAccentColor(activity);
        if (headerIcon != null) headerIcon.setImageTintList(ColorStateList.valueOf(accent));

        View btnClose = sheetView.findViewById(R.id.btn_qs_close);
        if (btnClose != null) {
            btnClose.setOnClickListener(v -> {
                HapticHelper.performClick(v);
                dialog.dismiss();
            });
        }

        LinearLayout container = sheetView.findViewById(R.id.layout_qs_items);
        if (container != null) {
            addQuickSettingRow(container, dialog, R.drawable.ic_subtitles, activity.getString(R.string.player_qs_sub_track), subLabel, this::showSubtitleSelectorDialog);
            addQuickSettingRow(container, dialog, R.drawable.ic_tune, activity.getString(R.string.settings_sub_style_title),
                    getSubtitleSizeLabel(AppSettings.getSubtitleSize(activity, isTv), isTv), this::showSubtitleStyleDialog);
            addQuickSettingRow(container, dialog, R.drawable.ic_speed, activity.getString(R.string.player_qs_sub_offset), offsetLabel, this::showSubtitleOffsetPicker);
            addQuickSettingRow(container, dialog, R.drawable.ic_tune, activity.getString(R.string.player_qs_quality), qualityLabel, this::showQualityDialog);
            addQuickSettingRow(container, dialog, R.drawable.ic_server, activity.getString(R.string.player_qs_server), serverLabel, this::showServerSelectorDialog);
            addQuickSettingRow(container, dialog, R.drawable.ic_speed, activity.getString(R.string.player_qs_speed), speedLabel, this::showSpeedDialog);
            boolean autoNextOn = AppSettings.isAutoNextEpisodeEnabled(activity);
            addQuickSettingRow(container, dialog, R.drawable.ic_skip_next, activity.getString(R.string.player_qs_auto_next),
                    activity.getString(autoNextOn ? R.string.label_enabled : R.string.label_disabled), () -> {
                        boolean next = !AppSettings.isAutoNextEpisodeEnabled(activity);
                        AppSettings.setAutoNextEpisodeEnabled(activity, next);
                        Toast.makeText(activity, activity.getString(R.string.player_toast_auto_next,
                                activity.getString(next ? R.string.label_enabled : R.string.label_disabled)), Toast.LENGTH_SHORT).show();
                    });
            View sleepRow = addQuickSettingRow(container, dialog, R.drawable.ic_speed,
                    activity.getString(R.string.player_qs_sleep_timer), getSleepTimerStatusLabel(), this::showSleepTimerDialog);
            activity.tvSleepTimerRowValue = sleepRow.findViewById(R.id.tv_qs_row_value);
            if (isLandscape) {
                addQuickSettingRow(container, dialog, R.drawable.ic_fullscreen, activity.getString(R.string.player_qs_aspect), aspectLabel, activity::cycleAspectRatio);
            }
            if (isTv && activity.episodeList.size() > 1) {
                addQuickSettingRow(container, dialog, R.drawable.ic_menu, activity.getString(R.string.player_qs_episodes),
                        (activity.currentIndex + 1) + "/" + activity.episodeList.size(), this::showTvEpisodeSelectorDialog);
            } else if (!isTv && activity.isPipSupported()) {
                addQuickSettingRow(container, dialog, R.drawable.ic_pip, activity.getString(R.string.player_qs_pip), "PiP", activity.pipHelper::enterPipMode);
            }
        }

        Window win = dialog.getWindow();
        if (win != null) {
            win.setBackgroundDrawableResource(android.R.color.transparent);
            win.setDimAmount(0.48f);
            WindowManager.LayoutParams lp = win.getAttributes();
            if (isLandscape) {
                lp.gravity = Gravity.END;
                lp.width = (int) activity.layoutController.dpToPx(340);
                lp.height = WindowManager.LayoutParams.MATCH_PARENT;
            } else {
                lp.gravity = Gravity.BOTTOM;
                int screenW = activity.getResources().getDisplayMetrics().widthPixels;
                lp.width = Math.min(screenW, (int) activity.layoutController.dpToPx(520));
                lp.height = WindowManager.LayoutParams.WRAP_CONTENT;
            }
            win.setAttributes(lp);
        }

        dialog.show();
        if (isTv && container != null && container.getChildCount() > 0) {
            View first = container.getChildAt(0);
            if (first != null) first.post(first::requestFocus);
        }
    }

    private View addQuickSettingRow(LinearLayout container,
                                    Dialog parentDialog,
                                    int iconRes,
                                    String label,
                                    String value,
                                    Runnable action) {
        View row = LayoutInflater.from(activity).inflate(R.layout.item_player_quick_setting, container, false);
        AnimeThemeManager.applyBackgroundPreservingPadding(row, AnimeThemeManager.createDialogItemSelectorDrawable(activity));
        int accent = AnimeThemeManager.getPrimaryAccentColor(activity);

        ImageView iv = row.findViewById(R.id.iv_qs_row_icon);
        TextView tvLabel = row.findViewById(R.id.tv_qs_row_label);
        TextView tvValue = row.findViewById(R.id.tv_qs_row_value);

        if (iv != null) {
            iv.setImageResource(iconRes);
            iv.setImageTintList(ColorStateList.valueOf(accent));
        }
        if (tvLabel != null) tvLabel.setText(label);
        if (tvValue != null) {
            if (value == null || value.isEmpty()) {
                tvValue.setVisibility(View.GONE);
            } else {
                tvValue.setText(value);
                tvValue.setTextColor(accent);
                AnimeThemeManager.applyBackgroundPreservingPadding(
                        tvValue, AnimeThemeManager.createBadgeFrostDrawable(activity));
            }
        }
        if (PlayerKeys.isTv()) {
            id.shisen.app.util.TvFocusHelper.attachFocusScale(row, 1.03f);
        }
        row.setOnClickListener(v -> {
            HapticHelper.performSelection(v);
            parentDialog.dismiss();
            if (action != null) action.run();
        });
        container.addView(row);
        return row;
    }

    void showSleepTimerDialog() {
        boolean isTv = PlayerKeys.isTv();
        boolean isLandscape = activity.layoutController.isLandscapeLayoutActive();

        View sheetView = LayoutInflater.from(activity).inflate(R.layout.dialog_player_quick_settings, null);
        Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(sheetView);
        activity.trackDialog(dialog);

        AnimeThemeManager.applyCustomDialogTheme(sheetView, activity);
        View handle = sheetView.findViewById(R.id.view_qs_handle);
        if (handle != null) {
            handle.setVisibility(isLandscape ? View.GONE : View.VISIBLE);
        }
        if (!isLandscape) {
            final int origL = sheetView.getPaddingLeft();
            final int origT = sheetView.getPaddingTop();
            final int origR = sheetView.getPaddingRight();
            final int origB = sheetView.getPaddingBottom();
            ViewCompat.setOnApplyWindowInsetsListener(sheetView, (v, wi) -> {
                Insets nav = wi.getInsets(WindowInsetsCompat.Type.navigationBars());
                v.setPadding(origL, origT, origR, origB + nav.bottom);
                return wi;
            });
        }
        ImageView headerIcon = sheetView.findViewById(R.id.iv_qs_header_icon);
        int accent = AnimeThemeManager.getPrimaryAccentColor(activity);
        if (headerIcon != null) {
            headerIcon.setImageResource(R.drawable.ic_speed);
            headerIcon.setImageTintList(ColorStateList.valueOf(accent));
        }
        TextView tvTitle = sheetView.findViewById(R.id.tv_qs_title);
        if (tvTitle != null) tvTitle.setText(R.string.player_qs_sleep_timer);

        View btnClose = sheetView.findViewById(R.id.btn_qs_close);
        if (btnClose != null) {
            btnClose.setOnClickListener(v -> {
                HapticHelper.performClick(v);
                dialog.dismiss();
            });
        }

        LinearLayout container = sheetView.findViewById(R.id.layout_qs_items);
        if (container != null) {
            int[] presets = {0, 15, 30, 45, 60, -1};
            String activeBadge = activity.getString(R.string.player_badge_active);
            for (int preset : presets) {
                String label;
                if (preset == 0) label = activity.getString(R.string.player_sleep_off);
                else if (preset == -1) label = activity.getString(R.string.player_sleep_end_of_ep);
                else label = activity.getString(R.string.player_sleep_minutes, preset);

                boolean isActive = (preset == activity.sleepTimerPresetMinutes)
                        && (preset == 0 || (preset == -1 && activity.sleepTimerEndOfEpisode) || activity.sleepTimerEndElapsedMs > 0L);
                String val = isActive
                        ? (preset > 0 ? formatSleepRemaining(Math.max(0L, activity.sleepTimerEndElapsedMs - android.os.SystemClock.elapsedRealtime())) : activeBadge)
                        : "";
                addQuickSettingRow(container, dialog, R.drawable.ic_speed, label, val, () -> activity.applySleepTimer(preset));
            }
        }

        Window win = dialog.getWindow();
        if (win != null) {
            win.setBackgroundDrawableResource(android.R.color.transparent);
            win.setDimAmount(0.48f);
            WindowManager.LayoutParams lp = win.getAttributes();
            if (isLandscape) {
                lp.gravity = Gravity.END;
                lp.width = (int) activity.layoutController.dpToPx(340);
                lp.height = WindowManager.LayoutParams.MATCH_PARENT;
            } else {
                lp.gravity = Gravity.BOTTOM;
                int screenW = activity.getResources().getDisplayMetrics().widthPixels;
                lp.width = Math.min(screenW, (int) activity.layoutController.dpToPx(520));
                lp.height = WindowManager.LayoutParams.WRAP_CONTENT;
            }
            win.setAttributes(lp);
        }

        dialog.show();
        if (isTv && container != null && container.getChildCount() > 0) {
            View first = container.getChildAt(0);
            if (first != null) first.post(first::requestFocus);
        }
    }

    String getSleepTimerStatusLabel() {
        if (activity.sleepTimerEndOfEpisode) {
            return activity.getString(R.string.player_sleep_end_of_ep);
        }
        if (activity.sleepTimerEndElapsedMs > 0L) {
            long rem = Math.max(0L, activity.sleepTimerEndElapsedMs - android.os.SystemClock.elapsedRealtime());
            return formatSleepRemaining(rem);
        }
        return activity.getString(R.string.player_sleep_off);
    }

    String formatSleepRemaining(long remainingMs) {
        long totalSec = (remainingMs + 999L) / 1000L;
        long mins = totalSec / 60L;
        long secs = totalSec % 60L;
        return String.format(Locale.US, "%02d:%02d", mins, secs);
    }
}
