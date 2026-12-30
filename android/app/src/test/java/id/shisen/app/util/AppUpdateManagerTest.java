package id.shisen.app.util;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import static org.junit.Assert.*;

public class AppUpdateManagerTest {

    @Test
    public void testStableReleaseIsNewerThanBetaOfSameVersion() {
        // 0.1.0 (stabil) harus dianggap lebih baru dari 0.1.0-beta.5
        assertTrue(AppUpdateManager.isNewerVersion("0.1.0", "0.1.0-beta.5"));
        assertTrue(AppUpdateManager.isNewerVersion("v0.1.0", "v0.1.0-beta.16"));

        // Sebaliknya, 0.1.0-beta.5 TIDAK lebih baru dari 0.1.0 stabil
        assertFalse(AppUpdateManager.isNewerVersion("0.1.0-beta.5", "0.1.0"));
        assertFalse(AppUpdateManager.isNewerVersion("v0.1.0-beta.16", "v0.1.0"));
    }

    @Test
    public void testHigherBetaIsNewerThanLowerBeta() {
        assertTrue(AppUpdateManager.isNewerVersion("0.1.0-beta.6", "0.1.0-beta.5"));
        assertTrue(AppUpdateManager.isNewerVersion("0.1.0-beta.16", "0.1.0-beta.9"));
        assertFalse(AppUpdateManager.isNewerVersion("0.1.0-beta.5", "0.1.0-beta.6"));
    }

    @Test
    public void testHigherMajorMinorPatchIsNewerRegardlessOfBeta() {
        // Minor/patch naik lebih tinggi
        assertTrue(AppUpdateManager.isNewerVersion("0.1.1-beta.1", "0.1.0"));
        assertTrue(AppUpdateManager.isNewerVersion("0.2.0-beta.1", "0.1.9"));
        assertTrue(AppUpdateManager.isNewerVersion("1.0.0", "0.9.9"));
        assertFalse(AppUpdateManager.isNewerVersion("0.1.0", "0.1.1"));
    }

    @Test
    public void testIdenticalVersionsReturnFalse() {
        assertFalse(AppUpdateManager.isNewerVersion("0.1.0", "0.1.0"));
        assertFalse(AppUpdateManager.isNewerVersion("v0.1.0-beta.5", "0.1.0-beta.5"));
    }

    @Test
    public void testSingleRepoOwnerAndConsistentConstants() {
        assertEquals("rc-rhmn", AppUpdateManager.GITHUB_OWNER);
        assertEquals("shisen", AppUpdateManager.GITHUB_REPO);
        assertTrue(AppUpdateManager.GITHUB_RELEASES_URL.contains("rc-rhmn/shisen"));
        assertTrue(AppUpdateManager.GITHUB_API_LATEST_RELEASE.contains("rc-rhmn/shisen"));
        assertTrue(AppUpdateManager.GITHUB_API_RELEASES.contains("rc-rhmn/shisen"));
        assertFalse(AppUpdateManager.GITHUB_RELEASES_URL.contains("asfara/shisen"));
    }

    @Test
    public void testFindNewerReleaseFromReleasesArrayIgnoresBetaAndPrerelease() {
        String json = "[\n" +
                "  {\n" +
                "    \"tag_name\": \"v2.0.0-beta.3\",\n" +
                "    \"prerelease\": true,\n" +
                "    \"body\": \"Beta prerelease\"\n" +
                "  },\n" +
                "  {\n" +
                "    \"tag_name\": \"v1.2.0-beta.1\",\n" +
                "    \"prerelease\": false,\n" +
                "    \"body\": \"Beta tag without prerelease flag\"\n" +
                "  },\n" +
                "  {\n" +
                "    \"tag_name\": \"v1.1.0\",\n" +
                "    \"prerelease\": false,\n" +
                "    \"body\": \"Perbaikan TV Coocaa SSL\",\n" +
                "    \"assets\": [\n" +
                "      {\n" +
                "        \"name\": \"shisen-release-v1.1.0.apk\",\n" +
                "        \"browser_download_url\": \"https://github.com/asfaraguest/shisen/releases/download/v1.1.0/shisen-release-v1.1.0.apk\"\n" +
                "      },\n" +
                "      {\n" +
                "        \"name\": \"shisen-tv-release-v1.1.0.apk\",\n" +
                "        \"browser_download_url\": \"https://github.com/asfaraguest/shisen/releases/download/v1.1.0/shisen-tv-release-v1.1.0.apk\"\n" +
                "      }\n" +
                "    ]\n" +
                "  }\n" +
                "]";

        AppUpdateManager.UpdateCandidate candidateTv = AppUpdateManager.findNewerRelease(json, "1.0.9", true);
        assertNotNull(candidateTv);
        assertEquals("1.1.0", candidateTv.version);
        assertTrue(candidateTv.downloadUrl.contains("shisen-tv-release-v1.1.0.apk"));

        // Mobile flavor
        AppUpdateManager.UpdateCandidate candidateMobile = AppUpdateManager.findNewerRelease(json, "1.0.9", false);
        assertNotNull(candidateMobile);
        assertEquals("1.1.0", candidateMobile.version);
        assertTrue(candidateMobile.downloadUrl.contains("shisen-release-v1.1.0.apk"));

        // Same version -> null
        assertNull(AppUpdateManager.findNewerRelease(json, "1.1.0", true));
    }

    @Test
    public void testFindNewerReleaseFallbackDeterministicUrl() {
        String jsonWithoutAssets = "[\n" +
                "  {\n" +
                "    \"tag_name\": \"v1.1.0\",\n" +
                "    \"assets\": []\n" +
                "  }\n" +
                "]";

        AppUpdateManager.UpdateCandidate candidate = AppUpdateManager.findNewerRelease(jsonWithoutAssets, "1.0.9", true);
        assertNotNull(candidate);
        assertEquals("https://github.com/rc-rhmn/shisen/releases/download/v1.1.0/shisen-tv-release-v1.1.0.apk", candidate.downloadUrl);
    }

    @Test
    public void testManifestDeclaresRequestInstallPackages() throws Exception {
        File dir = new File(System.getProperty("user.dir")).getAbsoluteFile();
        File manifest = new File(dir, "src/main/AndroidManifest.xml");
        while (!manifest.exists() && dir.getParentFile() != null) {
            dir = dir.getParentFile();
            manifest = new File(dir, "android/app/src/main/AndroidManifest.xml");
        }
        assertTrue("AndroidManifest.xml harus ditemukan", manifest.exists());
        String xml = new String(Files.readAllBytes(manifest.toPath()), StandardCharsets.UTF_8);
        assertTrue("REQUEST_INSTALL_PACKAGES wajib dideklarasikan untuk in-app update", xml.contains("REQUEST_INSTALL_PACKAGES"));
    }
}
