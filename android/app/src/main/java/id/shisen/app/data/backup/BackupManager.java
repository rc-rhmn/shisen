package id.shisen.app.data.backup;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import id.shisen.app.data.db.MenatapDatabase;

/**
 * Backup & restore data lokal ke file JSON di {@code Download/Shisen/}.
 *
 * Isi backup: bookmarks (Favorit), history, watched_eps, watch_progress, dan tiga
 * SharedPreferences (pengaturan aplikasi, pemutar, tema). Tabel downloads dan cache
 * tidak ikut karena file medianya tidak dibackup; prefs berisi API key AI juga sengaja
 * tidak ikut supaya file backup di folder publik tidak memuat rahasia.
 */
public final class BackupManager {

    public static final int SCHEMA_VERSION = 1;
    public static final String BACKUP_DIR_NAME = "Shisen";
    public static final String FILE_PREFIX = "shisen-backup-";
    private static final String APP_TAG = "shisen";

    private static final String[] TABLES = {"bookmarks", "bookmark_folders", "history", "watched_eps", "watch_progress"};
    // Nama file SharedPreferences (sengaja literal: konstanta aslinya private di kelas masing-masing)
    private static final String[] PREF_FILES = {
            "menatap_app_settings",
            "menatap_player_prefs",
            "menatap_theme_prefs"
    };

    private static final int MAX_BACKUP_BYTES = 8 * 1024 * 1024;

    private BackupManager() {}

    /** Hasil restore: jumlah baris yang dipulihkan per jenis data. */
    public static final class RestoreResult {
        public int bookmarks;
        public int history;
        public int watchedEps;
        public int watchProgress;
        public int prefs;
    }

    /** Nama file default, mis. {@code shisen-backup-20261215-0930.json}. */
    public static String defaultFileName() {
        return defaultFileName(System.currentTimeMillis());
    }

    static String defaultFileName(long nowMs) {
        String stamp = new SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(new Date(nowMs));
        return FILE_PREFIX + stamp + ".json";
    }

    /** Serialisasi seluruh data backup ke JSON (format terbaca, UTF-8). */
    public static String exportJson(Context context) throws Exception {
        Context app = context.getApplicationContext() != null ? context.getApplicationContext() : context;
        JSONObject root = new JSONObject();
        root.put("app", APP_TAG);
        root.put("schema", SCHEMA_VERSION);
        root.put("created_at", System.currentTimeMillis());
        root.put("created_at_text", new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date()));
        root.put("version", versionName(app));

        SQLiteDatabase db = MenatapDatabase.getInstance(app).getReadableDatabase();
        JSONObject tables = new JSONObject();
        for (String table : TABLES) {
            tables.put(table, dumpTable(db, table));
        }
        root.put("tables", tables);

        JSONObject prefs = new JSONObject();
        for (String file : PREF_FILES) {
            SharedPreferences sp = app.getSharedPreferences(file, Context.MODE_PRIVATE);
            prefs.put(file, prefsToJson(sp.getAll()));
        }
        root.put("prefs", prefs);
        return root.toString(2);
    }

    /**
     * Tulis backup ke {@code Download/Shisen/}. Android 10+ memakai MediaStore tanpa izin;
     * Android 7-9 butuh izin penyimpanan (dicek pemanggil).
     *
     * @return path tampilan relatif, mis. {@code Download/Shisen/shisen-backup-....json}
     */
    public static String writeBackupFile(Context context, String fileName, String json) throws Exception {
        byte[] data = json.getBytes(StandardCharsets.UTF_8);
        String display = Environment.DIRECTORY_DOWNLOADS + "/" + BACKUP_DIR_NAME + "/" + fileName;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContentResolver resolver = context.getContentResolver();
            ContentValues cv = new ContentValues();
            cv.put(MediaStore.MediaColumns.DISPLAY_NAME, fileName);
            cv.put(MediaStore.MediaColumns.MIME_TYPE, "application/json");
            cv.put(MediaStore.MediaColumns.RELATIVE_PATH,
                    Environment.DIRECTORY_DOWNLOADS + "/" + BACKUP_DIR_NAME);
            cv.put(MediaStore.MediaColumns.IS_PENDING, 1);
            Uri uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
            if (uri == null) throw new IOException("MediaStore menolak membuat file backup");
            try (OutputStream os = resolver.openOutputStream(uri)) {
                if (os == null) throw new IOException("Tidak bisa menulis file backup");
                os.write(data);
            } catch (Exception e) {
                try {
                    resolver.delete(uri, null, null);
                } catch (Throwable ignored) {}
                throw e;
            }
            ContentValues done = new ContentValues();
            done.put(MediaStore.MediaColumns.IS_PENDING, 0);
            resolver.update(uri, done, null, null);
            return display;
        }
        File dir = new File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                BACKUP_DIR_NAME);
        if (!dir.exists() && !dir.mkdirs()) throw new IOException("Folder backup tidak bisa dibuat");
        File out = new File(dir, fileName);
        try (FileOutputStream fos = new FileOutputStream(out)) {
            fos.write(data);
        }
        return display;
    }

    /** Fallback Android 7-9 saat izin penyimpanan ditolak: simpan di folder aplikasi. */
    public static String writeBackupFileInternal(Context context, String fileName, String json) throws Exception {
        File base = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
        if (base == null) base = context.getFilesDir();
        File dir = new File(base, BACKUP_DIR_NAME);
        if (!dir.exists() && !dir.mkdirs()) throw new IOException("Folder backup tidak bisa dibuat");
        File out = new File(dir, fileName);
        try (FileOutputStream fos = new FileOutputStream(out)) {
            fos.write(json.getBytes(StandardCharsets.UTF_8));
        }
        return out.getAbsolutePath();
    }

    /** Baca teks file backup dari URI SAF (dibatasi 8 MB). */
    public static String readText(Context context, Uri uri) throws Exception {
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            if (in == null) throw new IOException("File backup tidak bisa dibaca");
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[16 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) {
                if (bos.size() + n > MAX_BACKUP_BYTES) throw new IOException("File backup terlalu besar");
                bos.write(buf, 0, n);
            }
            return new String(bos.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    /** Cek cepat apakah teks JSON adalah backup Shisen dengan schema yang dikenal. */
    public static boolean isBackupJson(String json) {
        try {
            validateRoot(new JSONObject(json));
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static void validateRoot(JSONObject root) throws JSONException {
        if (root == null) throw new JSONException("Backup kosong");
        if (!APP_TAG.equals(root.optString("app"))) throw new JSONException("Bukan backup Shisen");
        int schema = root.optInt("schema", 0);
        if (schema <= 0 || schema > SCHEMA_VERSION) throw new JSONException("Versi backup tidak didukung");
    }

    /**
     * Pulihkan backup secara merge: baris dengan kunci yang sama ditimpa, baris lain
     * yang tidak ada di backup tetap dipertahankan. Prefs dikembalikan persis seperti backup.
     */
    public static RestoreResult restoreJson(Context context, String json) throws Exception {
        Context app = context.getApplicationContext() != null ? context.getApplicationContext() : context;
        JSONObject root = new JSONObject(json);
        validateRoot(root);

        RestoreResult result = new RestoreResult();
        SQLiteDatabase db = MenatapDatabase.getInstance(app).getWritableDatabase();
        JSONObject tables = root.optJSONObject("tables");

        db.beginTransaction();
        try {
            if (tables != null) {
                for (String table : TABLES) {
                    int count = restoreTable(db, table, tables.optJSONArray(table));
                    if ("bookmarks".equals(table)) result.bookmarks = count;
                    else if ("history".equals(table)) result.history = count;
                    else if ("watched_eps".equals(table)) result.watchedEps = count;
                    else if ("watch_progress".equals(table)) result.watchProgress = count;
                }
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }

        JSONObject prefs = root.optJSONObject("prefs");
        if (prefs != null) {
            for (String file : PREF_FILES) {
                JSONObject obj = prefs.optJSONObject(file);
                if (obj == null) continue;
                result.prefs += restorePrefs(app.getSharedPreferences(file, Context.MODE_PRIVATE), obj);
            }
        }
        return result;
    }

    private static JSONArray dumpTable(SQLiteDatabase db, String table) throws JSONException {
        JSONArray arr = new JSONArray();
        try (Cursor c = db.rawQuery("SELECT * FROM " + table, null)) {
            if (c == null) return arr;
            String[] cols = c.getColumnNames();
            while (c.moveToNext()) {
                JSONObject row = new JSONObject();
                for (int i = 0; i < cols.length; i++) {
                    switch (c.getType(i)) {
                        case Cursor.FIELD_TYPE_INTEGER:
                            row.put(cols[i], c.getLong(i));
                            break;
                        case Cursor.FIELD_TYPE_FLOAT:
                            row.put(cols[i], c.getDouble(i));
                            break;
                        case Cursor.FIELD_TYPE_NULL:
                            row.put(cols[i], JSONObject.NULL);
                            break;
                        default:
                            row.put(cols[i], c.getString(i));
                            break;
                    }
                }
                arr.put(row);
            }
        }
        return arr;
    }

    private static int restoreTable(SQLiteDatabase db, String table, JSONArray rows) throws JSONException {
        if (rows == null || rows.length() == 0) return 0;
        Set<String> cols = tableColumns(db, table);
        if (cols.isEmpty()) return 0;
        int count = 0;
        for (int i = 0; i < rows.length(); i++) {
            JSONObject row = rows.optJSONObject(i);
            if (row == null) continue;
            ContentValues cv = new ContentValues();
            Iterator<String> keys = row.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                if (!cols.contains(key)) continue;
                Object val = row.opt(key);
                if (val == null || val == JSONObject.NULL) {
                    cv.putNull(key);
                } else if (val instanceof Number) {
                    if (val instanceof Integer || val instanceof Long) {
                        cv.put(key, ((Number) val).longValue());
                    } else {
                        cv.put(key, ((Number) val).doubleValue());
                    }
                } else {
                    cv.put(key, String.valueOf(val));
                }
            }
            if (cv.size() == 0) continue;
            if (db.insertWithOnConflict(table, null, cv, SQLiteDatabase.CONFLICT_REPLACE) != -1) {
                count++;
            }
        }
        return count;
    }

    private static Set<String> tableColumns(SQLiteDatabase db, String table) {
        Set<String> cols = new HashSet<>();
        try (Cursor c = db.rawQuery("PRAGMA table_info(" + table + ")", null)) {
            if (c != null) {
                while (c.moveToNext()) cols.add(c.getString(1));
            }
        }
        return cols;
    }

    /** SharedPreferences -> JSON bertipe ({@code {"t":"b","v":true}}). */
    static JSONObject prefsToJson(Map<String, ?> all) throws JSONException {
        JSONObject out = new JSONObject();
        if (all == null) return out;
        for (Map.Entry<String, ?> e : all.entrySet()) {
            Object v = e.getValue();
            if (v == null) continue;
            JSONObject typed = new JSONObject();
            if (v instanceof Boolean) {
                typed.put("t", "b");
                typed.put("v", v);
            } else if (v instanceof Integer) {
                typed.put("t", "i");
                typed.put("v", v);
            } else if (v instanceof Long) {
                typed.put("t", "l");
                typed.put("v", v);
            } else if (v instanceof Float) {
                typed.put("t", "f");
                typed.put("v", ((Float) v).doubleValue());
            } else if (v instanceof String) {
                typed.put("t", "s");
                typed.put("v", v);
            } else if (v instanceof Set) {
                JSONArray arr = new JSONArray();
                for (Object item : (Set<?>) v) {
                    if (item != null) arr.put(String.valueOf(item));
                }
                typed.put("t", "ss");
                typed.put("v", arr);
            } else {
                typed.put("t", "s");
                typed.put("v", String.valueOf(v));
            }
            out.put(e.getKey(), typed);
        }
        return out;
    }

    /** JSON bertipe -> map nilai siap masuk SharedPreferences. */
    static Map<String, Object> prefsFromJson(JSONObject obj) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (obj == null) return out;
        Iterator<String> keys = obj.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            JSONObject typed = obj.optJSONObject(key);
            if (typed == null) continue;
            String type = typed.optString("t", "s");
            switch (type) {
                case "b":
                    out.put(key, typed.optBoolean("v", false));
                    break;
                case "i":
                    out.put(key, typed.optInt("v", 0));
                    break;
                case "l":
                    out.put(key, typed.optLong("v", 0L));
                    break;
                case "f":
                    out.put(key, (float) typed.optDouble("v", 0.0));
                    break;
                case "ss": {
                    JSONArray arr = typed.optJSONArray("v");
                    Set<String> set = new HashSet<>();
                    if (arr != null) {
                        for (int i = 0; i < arr.length(); i++) set.add(arr.optString(i));
                    }
                    out.put(key, set);
                    break;
                }
                default:
                    out.put(key, typed.optString("v", ""));
                    break;
            }
        }
        return out;
    }

    private static int restorePrefs(SharedPreferences sp, JSONObject obj) {
        Map<String, Object> values = prefsFromJson(obj);
        SharedPreferences.Editor ed = sp.edit();
        ed.clear();
        for (Map.Entry<String, Object> e : values.entrySet()) {
            Object v = e.getValue();
            if (v instanceof Boolean) ed.putBoolean(e.getKey(), (Boolean) v);
            else if (v instanceof Integer) ed.putInt(e.getKey(), (Integer) v);
            else if (v instanceof Long) ed.putLong(e.getKey(), (Long) v);
            else if (v instanceof Float) ed.putFloat(e.getKey(), (Float) v);
            else if (v instanceof Set) {
                Set<String> set = new HashSet<>();
                for (Object item : (Set<?>) v) set.add(String.valueOf(item));
                ed.putStringSet(e.getKey(), set);
            } else {
                ed.putString(e.getKey(), String.valueOf(v));
            }
        }
        // commit (bukan apply) supaya nilainya sudah tersimpan saat UI refresh
        ed.commit();
        return values.size();
    }

    private static String versionName(Context context) {
        try {
            return context.getPackageManager().getPackageInfo(context.getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            return "";
        }
    }

    /** Daftar tabel yang ikut dibackup (untuk test/diagnostik). */
    public static List<String> backedUpTables() {
        List<String> out = new ArrayList<>();
        for (String t : TABLES) out.add(t);
        return out;
    }
}
