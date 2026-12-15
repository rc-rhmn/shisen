package id.shisen.app.data.backup;

import org.json.JSONObject;
import org.junit.Test;

import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class BackupManagerTest {

    @Test
    public void prefsRoundTripKeepsTypes() throws Exception {
        Map<String, Object> src = new LinkedHashMap<>();
        src.put("flag", true);
        src.put("count", 7);
        src.put("big", 1763000000000L);
        src.put("ratio", 1.5f);
        src.put("theme", "tensura");
        src.put("langs", new HashSet<>(Arrays.asList("id", "en")));

        JSONObject json = BackupManager.prefsToJson(src);
        Map<String, Object> back = BackupManager.prefsFromJson(new JSONObject(json.toString()));

        assertEquals(true, back.get("flag"));
        assertEquals(7, back.get("count"));
        assertEquals(1763000000000L, back.get("big"));
        assertEquals(1.5f, (Float) back.get("ratio"), 0.0001f);
        assertEquals("tensura", back.get("theme"));
        assertEquals(new HashSet<>(Arrays.asList("id", "en")), back.get("langs"));
    }

    @Test
    public void prefsFromJsonSkipsMalformedEntries() throws Exception {
        JSONObject json = new JSONObject();
        json.put("ok", new JSONObject().put("t", "s").put("v", "value"));
        json.put("broken", "not-an-object");
        Map<String, Object> back = BackupManager.prefsFromJson(json);
        assertEquals(1, back.size());
        assertEquals("value", back.get("ok"));
    }

    @Test
    public void defaultFileNameUsesTimestamp() {
        long fixed = 1797234600000L;
        String name = BackupManager.defaultFileName(fixed);
        assertTrue(name.matches("shisen-backup-\\d{8}-\\d{4}\\.json"));
    }

    @Test
    public void isBackupJsonValidatesAppAndSchema() throws Exception {
        JSONObject valid = new JSONObject();
        valid.put("app", "shisen");
        valid.put("schema", 1);
        assertTrue(BackupManager.isBackupJson(valid.toString()));

        JSONObject wrongApp = new JSONObject(valid.toString());
        wrongApp.put("app", "other");
        assertFalse(BackupManager.isBackupJson(wrongApp.toString()));

        JSONObject futureSchema = new JSONObject(valid.toString());
        futureSchema.put("schema", BackupManager.SCHEMA_VERSION + 1);
        assertFalse(BackupManager.isBackupJson(futureSchema.toString()));

        assertFalse(BackupManager.isBackupJson("not json"));
        assertFalse(BackupManager.isBackupJson("{}"));
    }

    @Test
    public void backedUpTablesCoverUserDataWithoutDownloads() {
        java.util.List<String> tables = BackupManager.backedUpTables();
        assertTrue(tables.contains("bookmarks"));
        assertTrue(tables.contains("history"));
        assertTrue(tables.contains("watched_eps"));
        assertTrue(tables.contains("watch_progress"));
        assertFalse(tables.contains("downloads"));
    }
}
