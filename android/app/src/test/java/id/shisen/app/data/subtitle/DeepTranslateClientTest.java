package id.shisen.app.data.subtitle;

import org.junit.Test;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class DeepTranslateClientTest {

    @Test
    public void testBuildSrtString() {
        List<SubtitleCue> cues = new ArrayList<>();
        cues.add(new SubtitleCue(1000, 3000, "Hello, world!"));
        cues.add(new SubtitleCue(3500, 6000, "How are you?"));

        String srt = DeepTranslateClient.buildSrtString(cues, 1);
        assertTrue(srt.contains("1\n00:00:01,000 --> 00:00:03,000\nHello, world!"));
        assertTrue(srt.contains("2\n00:00:03,500 --> 00:00:06,000\nHow are you?"));
    }

    @Test
    public void testParseSrtTranslation() {
        List<SubtitleCue> orig = new ArrayList<>();
        orig.add(new SubtitleCue(1000, 3000, "What are you doing here?"));
        orig.add(new SubtitleCue(3500, 6000, "I am just chilling."));

        String responseWithHeader =
                "[Petunjuk: Terjemahkan dialog English anime berikut...]\n\n" +
                "1\n00:00:01,000 --> 00:00:03,000\nKamu lagi ngapain di sini?\n\n" +
                "2\n00:00:03,500 --> 00:00:06,000\nAku cuma lagi santai aja.\n";

        List<SubtitleCue> parsed = DeepTranslateClient.parseSrtTranslation(orig, responseWithHeader);
        assertNotNull(parsed);
        assertEquals(2, parsed.size());
        assertEquals("Kamu lagi ngapain di sini?", parsed.get(0).text);
        assertEquals(1000, parsed.get(0).startMs);
        assertEquals(3000, parsed.get(0).endMs);
        assertEquals("Aku cuma lagi santai aja.", parsed.get(1).text);
        assertEquals(3500, parsed.get(1).startMs);
        assertEquals(6000, parsed.get(1).endMs);
    }

    @Test
    public void testParseSrtTranslationPreservesMultilineCues() {
        List<SubtitleCue> orig = new ArrayList<>();
        orig.add(new SubtitleCue(1000, 3000, "Line one\nLine two"));
        orig.add(new SubtitleCue(3500, 6000, "Second cue\nSecond line"));

        String multiLineResp =
                "1\n00:00:01,000 --> 00:00:03,000\nBaris satu\nBaris dua\n\n" +
                "2\n00:00:03,500 --> 00:00:06,000\nCue kedua\nBaris kedua";

        List<SubtitleCue> parsed = DeepTranslateClient.parseSrtTranslation(orig, multiLineResp);
        assertNotNull(parsed);
        assertEquals(2, parsed.size());
        assertEquals("Baris satu\nBaris dua", parsed.get(0).text);
        assertEquals("Cue kedua\nBaris kedua", parsed.get(1).text);
    }

    @Test
    public void testBuildSrtStringUsesAsciiDigitsInArabicLocale() {
        Locale prev = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("ar-EG"));
            List<SubtitleCue> cues = new ArrayList<>();
            cues.add(new SubtitleCue(1234, 5678, "Halo"));
            String srt = DeepTranslateClient.buildSrtString(cues, 1);
            assertTrue(srt.contains("00:00:01,234 --> 00:00:05,678"));
        } finally {
            Locale.setDefault(prev);
        }
    }

    @Test
    public void testAtomicDiskCacheAndRatioValidation() throws Exception {
        File tmpDir = File.createTempFile("dt_cache_", "_dir");
        tmpDir.delete();
        tmpDir.mkdirs();
        File cacheFile = new File(tmpDir, "ep1.cache");
        try {
            List<SubtitleCue> src = new ArrayList<>();
            for (int i = 0; i < 10; i++) {
                src.add(new SubtitleCue(i * 1000L, i * 1000L + 500L, "Src " + i));
            }
            List<SubtitleCue> partial = src.subList(0, 5);
            DeepTranslateClient.saveToDiskCache(cacheFile, partial);
            assertFalse(new File(tmpDir, "ep1.cache.tmp").exists());
            List<SubtitleCue> loaded = DeepTranslateClient.loadFromDiskCache(cacheFile);
            assertEquals(5, loaded.size());
            assertFalse(DeepTranslateClient.isValidCacheCueRatio(src, loaded));
            assertTrue(DeepTranslateClient.isValidCacheCueRatio(src, src.subList(0, 8)));
        } finally {
            cacheFile.delete();
            tmpDir.delete();
        }
    }
}
