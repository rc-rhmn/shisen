package id.shisen.app.ui.dialog;

import android.app.Activity;
import androidx.appcompat.app.AlertDialog;
import android.content.Context;
import android.widget.Toast;

import id.shisen.app.R;
import id.shisen.app.util.AppSettings;
import id.shisen.app.util.HapticHelper;
import id.shisen.app.util.SystemUiHelper;

public class SettingsDialog {

    public interface StorageSummaryCallback {
        void onSummaryReady(String summary);
    }

    public static String formatStorageSummary(Context ctx, String storageType, long freeBytes, long usedBytes) {
        String label = AppSettings.STORAGE_SDCARD.equals(storageType)
                ? ctx.getString(R.string.storage_sdcard)
                : ctx.getString(R.string.storage_internal);
        String free = id.shisen.app.util.DownloadStorageHelper.formatBytes(freeBytes);
        String used = id.shisen.app.util.DownloadStorageHelper.formatBytes(usedBytes);
        return label + " · " + ctx.getString(R.string.storage_free_format, free, used);
    }

    /** Mengembalikan ringkasan storage dari cache RAM tanpa I/O atau traversal disk di UI thread. */
    public static String formatActiveStorageSummaryQuick(Context ctx) {
        String cachedType = id.shisen.app.util.DownloadStorageHelper.getCachedActiveTypeIfReady();
        long cachedFree = id.shisen.app.util.DownloadStorageHelper.getCachedFreeBytes();
        long cachedUsed = id.shisen.app.util.DownloadStorageHelper.getCachedUsedBytes();
        if (cachedType != null && cachedFree >= 0L && cachedUsed >= 0L) {
            return formatStorageSummary(ctx, cachedType, cachedFree, cachedUsed);
        }
        String prefType = AppSettings.getDownloadStorageType(ctx);
        String label = AppSettings.STORAGE_SDCARD.equals(prefType)
                ? ctx.getString(R.string.storage_sdcard)
                : ctx.getString(R.string.storage_internal);
        return label + " · …";
    }

    public static void loadActiveStorageSummaryAsync(Context ctx, StorageSummaryCallback callback) {
        if (ctx == null || callback == null) return;
        id.shisen.app.util.DownloadStorageHelper.loadStorageStatsAsync(ctx, (storageType, freeBytes, usedBytes) ->
                callback.onSummaryReady(formatStorageSummary(ctx, storageType, freeBytes, usedBytes)));
    }

    public static void showStorageLocationDialog(Activity activity, Runnable onUpdated) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;

        id.shisen.app.util.DownloadStorageHelper.runOnStorageIo(() -> {
            java.util.List<id.shisen.app.util.DownloadStorageHelper.StorageOption> options =
                    id.shisen.app.util.DownloadStorageHelper.getAvailableStorages(activity);
            String currentType = id.shisen.app.util.DownloadStorageHelper.getEffectiveStorageType(activity);

            String[] labels = new String[options.size()];
            for (int i = 0; i < options.size(); i++) {
                id.shisen.app.util.DownloadStorageHelper.StorageOption opt = options.get(i);
                String baseLabel;
                if (AppSettings.STORAGE_SDCARD.equals(opt.type)) {
                    baseLabel = opt.available
                            ? activity.getString(R.string.storage_sdcard)
                            : activity.getString(R.string.storage_sdcard_unavailable);
                } else {
                    baseLabel = activity.getString(R.string.storage_internal);
                }
                if (opt.available) {
                    baseLabel += " (" + id.shisen.app.util.DownloadStorageHelper.formatBytes(opt.availableBytes) + " free)";
                }
                if (opt.type.equals(currentType)) {
                    baseLabel = "✓ " + baseLabel;
                }
                labels[i] = baseLabel;
            }

            activity.runOnUiThread(() -> {
                if (activity.isFinishing() || activity.isDestroyed()) return;
                AlertDialog storageDialog = new AlertDialog.Builder(activity)
                        .setTitle(R.string.storage_title)
                        .setItems(labels, (d, which) -> {
                            id.shisen.app.util.DownloadStorageHelper.StorageOption picked = options.get(which);
                            if (!picked.available) {
                                Toast.makeText(activity, R.string.storage_sdcard_unavailable, Toast.LENGTH_SHORT).show();
                                return;
                            }
                            if (picked.type.equals(currentType)) return;

                            String targetLabel = AppSettings.STORAGE_SDCARD.equals(picked.type)
                                    ? activity.getString(R.string.storage_sdcard)
                                    : activity.getString(R.string.storage_internal);

                            id.shisen.app.util.DownloadStorageHelper.runOnStorageIo(() -> {
                                long usedBytes = id.shisen.app.util.DownloadStorageHelper.getUsedDownloadBytes(activity);
                                if (usedBytes <= 0L) {
                                    id.shisen.app.data.download.EpisodeDownloadManager edm =
                                            id.shisen.app.data.download.EpisodeDownloadManager.getInstance(activity);
                                    edm.releaseForMigration();
                                    AppSettings.setDownloadStorageType(activity, picked.type);
                                    edm.reinitAfterMigration(picked.type);
                                    activity.runOnUiThread(() -> {
                                        if (activity.isFinishing() || activity.isDestroyed()) return;
                                        Toast.makeText(activity, activity.getString(R.string.storage_migrate_success, targetLabel), Toast.LENGTH_SHORT).show();
                                        if (onUpdated != null) onUpdated.run();
                                    });
                                    return;
                                }
                                activity.runOnUiThread(() -> {
                                    if (activity.isFinishing() || activity.isDestroyed()) return;
                                    AlertDialog migrateDialog = new AlertDialog.Builder(activity)
                                            .setTitle(R.string.storage_migrate_title)
                                            .setMessage(activity.getString(R.string.storage_migrate_message,
                                                    id.shisen.app.util.DownloadStorageHelper.formatBytes(usedBytes), targetLabel))
                                            .setPositiveButton(R.string.storage_migrate_now, (md, mw) ->
                                                    executeStorageMigration(activity, currentType, picked.type, targetLabel, onUpdated))
                                            .setNegativeButton(R.string.dialog_cancel, null)
                                            .create();
                                    SystemUiHelper.setupDialogBounds(migrateDialog, activity);
                                    migrateDialog.show();
                                });
                            });
                        })
                        .setNegativeButton(R.string.dialog_close, null)
                        .create();
                SystemUiHelper.setupDialogBounds(storageDialog, activity);
                storageDialog.show();
            });
        });
    }

    private static void executeStorageMigration(Activity activity, String fromType, String toType,
                                                String targetLabel, Runnable onUpdated) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        AlertDialog progressDialog = new AlertDialog.Builder(activity)
                .setTitle(R.string.storage_title)
                .setMessage(activity.getString(R.string.storage_migrate_progress, 0))
                .setCancelable(false)
                .create();
        SystemUiHelper.setupDialogBounds(progressDialog, activity);
        progressDialog.show();

        new Thread(() -> {
            id.shisen.app.data.download.EpisodeDownloadManager edm =
                    id.shisen.app.data.download.EpisodeDownloadManager.getInstance(activity);
            edm.releaseForMigration();
            boolean ok = id.shisen.app.util.DownloadStorageHelper.migrateDownloads(
                    activity, fromType, toType,
                    new id.shisen.app.util.DownloadStorageHelper.MigrationCallback() {
                        @Override
                        public void onProgress(int percent, String currentItem) {
                            activity.runOnUiThread(() -> {
                                if (activity.isFinishing() || activity.isDestroyed()) return;
                                if (progressDialog.isShowing()) {
                                    progressDialog.setMessage(activity.getString(R.string.storage_migrate_progress, percent));
                                }
                            });
                        }

                        @Override
                        public void onComplete(boolean success, String errorMessage) {
                            edm.reinitAfterMigration(success ? toType : fromType);
                            activity.runOnUiThread(() -> {
                                if (activity.isFinishing() || activity.isDestroyed()) return;
                                if (progressDialog.isShowing()) progressDialog.dismiss();
                                if (success) {
                                    Toast.makeText(activity,
                                            activity.getString(R.string.storage_migrate_success, targetLabel),
                                            Toast.LENGTH_SHORT).show();
                                    if (onUpdated != null) onUpdated.run();
                                } else {
                                    Toast.makeText(activity,
                                            activity.getString(R.string.storage_migrate_failed,
                                                    errorMessage != null ? errorMessage : "Error"),
                                            Toast.LENGTH_LONG).show();
                                }
                            });
                        }
                    });
            if (!ok) {
                activity.runOnUiThread(() -> {
                    if (!activity.isFinishing() && !activity.isDestroyed() && progressDialog.isShowing()) {
                        progressDialog.dismiss();
                    }
                });
            }
        }).start();
    }
}
