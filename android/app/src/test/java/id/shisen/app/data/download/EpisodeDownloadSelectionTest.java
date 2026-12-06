package id.shisen.app.data.download;

import org.junit.Test;

import id.shisen.app.data.model.StreamSource;
import id.shisen.app.util.AppSettings;

import static org.junit.Assert.*;

public class EpisodeDownloadSelectionTest {

    @Test
    public void parseResolutionHeight_handlesStandardAndInvalidValues() {
        assertEquals(0, EpisodeDownloadManager.parseResolutionHeight(null));
        assertEquals(0, EpisodeDownloadManager.parseResolutionHeight("auto"));
        assertEquals(1080, EpisodeDownloadManager.parseResolutionHeight("1080p"));
        assertEquals(720, EpisodeDownloadManager.parseResolutionHeight("720"));
        assertEquals(480, EpisodeDownloadManager.parseResolutionHeight("480p"));
        assertEquals(360, EpisodeDownloadManager.parseResolutionHeight("360p"));
    }

    @Test
    public void pickUrlForTargetQuality_selectsExactAndFallbackResolutions() {
        StreamSource src = new StreamSource("https://cdn.example.com/default.mp4", "720p", "Mirror", false);
        src.qualityUrls.put("1080p", "https://cdn.example.com/1080.mp4");
        src.qualityUrls.put("720p", "https://cdn.example.com/720.mp4");
        src.qualityUrls.put("360p", "https://cdn.example.com/360.mp4");

        // Pilih persis 720p & 360p
        assertEquals("https://cdn.example.com/720.mp4",
                EpisodeDownloadManager.pickUrlForTargetQuality(src, "720"));
        assertEquals("https://cdn.example.com/360.mp4",
                EpisodeDownloadManager.pickUrlForTargetQuality(src, "360"));

        // Target 480 tidak tersedia -> pilih terbesar di bawahnya (360p)
        assertEquals("https://cdn.example.com/360.mp4",
                EpisodeDownloadManager.pickUrlForTargetQuality(src, "480"));

        // Auto / Tertinggi -> pilih tertinggi (1080p)
        assertEquals("https://cdn.example.com/1080.mp4",
                EpisodeDownloadManager.pickUrlForTargetQuality(src, "auto"));

        // Jika sumber hanya punya resolusi di atas target -> fallback terdekat di atasnya
        StreamSource hdOnly = new StreamSource("https://cdn.example.com/720.mp4", "720p", "Mirror", false);
        hdOnly.qualityUrls.put("1080p", "https://cdn.example.com/1080.mp4");
        hdOnly.qualityUrls.put("720p", "https://cdn.example.com/720.mp4");
        assertEquals("https://cdn.example.com/720.mp4",
                EpisodeDownloadManager.pickUrlForTargetQuality(hdOnly, "480"));

        // Normalisasi nilai preferensi AppSettings
        assertEquals("auto", AppSettings.normalizeDownloadQuality(null));
        assertEquals("720", AppSettings.normalizeDownloadQuality("720p"));
        assertEquals("480", AppSettings.normalizeDownloadQuality("480"));
        assertEquals("auto", AppSettings.normalizeDownloadQuality("invalid"));
    }
}
