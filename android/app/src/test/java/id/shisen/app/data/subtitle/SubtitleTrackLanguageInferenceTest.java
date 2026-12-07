package id.shisen.app.data.subtitle;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import id.shisen.app.data.model.SubtitleTrack;

import static org.junit.Assert.*;

public class SubtitleTrackLanguageInferenceTest {

    @Test
    public void testLanguageInferenceFromVariousLabels() {
        assertEquals("ar", SubtitleTrack.inferLanguage("Arabic", ""));
        assertEquals("ar", SubtitleTrack.inferLanguage("ara", ""));
        assertEquals("en", SubtitleTrack.inferLanguage("English", ""));
        assertEquals("en", SubtitleTrack.inferLanguage("English [Signs & Songs]", ""));
        assertEquals("en", SubtitleTrack.inferLanguage("eng", ""));
        assertEquals("id", SubtitleTrack.inferLanguage("Indonesian", ""));
        assertEquals("id", SubtitleTrack.inferLanguage("Bahasa Indonesia", ""));
        assertEquals("id", SubtitleTrack.inferLanguage("ind", ""));
        assertEquals("ja", SubtitleTrack.inferLanguage("Japanese", ""));
        assertEquals("es", SubtitleTrack.inferLanguage("Spanish (Latin)", ""));
        assertEquals("fr", SubtitleTrack.inferLanguage("French", ""));
        assertEquals("de", SubtitleTrack.inferLanguage("German", ""));
        assertEquals("pt", SubtitleTrack.inferLanguage("Portuguese (Brazil)", ""));
        assertEquals("ru", SubtitleTrack.inferLanguage("Russian", ""));
        assertEquals("ko", SubtitleTrack.inferLanguage("Korean", ""));
        assertEquals("zh", SubtitleTrack.inferLanguage("Chinese", ""));

        // Dummy "lang: en" dari CDN upstream tidak boleh membajak bahasa non-Inggris
        assertEquals("ar", SubtitleTrack.inferLanguage("Arabic", "en"));
        assertEquals("es", SubtitleTrack.inferLanguage("Spanish", "en"));
        assertEquals("fr", SubtitleTrack.inferLanguage("French", "en"));
    }

    @Test
    public void testEnglishTrackSelectionIgnoresArabicFirst() {
        List<SubtitleTrack> tracks = new ArrayList<>();
        // Skenario Megacloud/Megaplay: Arabic di indeks 0 karena abjad
        tracks.add(new SubtitleTrack("https://cdn.example.com/ara.vtt", "ar", "Arabic", false));
        tracks.add(new SubtitleTrack("https://cdn.example.com/eng.vtt", "en", "English", true));
        tracks.add(new SubtitleTrack("https://cdn.example.com/spa.vtt", "es", "Spanish", false));
        tracks.add(new SubtitleTrack("https://cdn.example.com/fre.vtt", "fr", "French", false));

        SubtitleTrack selected = SubtitleTrack.findEnglishTrack(tracks);
        assertNotNull(selected);
        assertEquals("English", selected.label);
        assertEquals("en", selected.lang);
        assertEquals("https://cdn.example.com/eng.vtt", selected.url);
        assertFalse("English selection must NEVER be Arabic", SubtitleTrack.isArabic(selected));
    }

    @Test
    public void testEnglishTrackSelectionWithSignsAndFullTracks() {
        List<SubtitleTrack> tracks = new ArrayList<>();
        tracks.add(new SubtitleTrack("https://cdn.example.com/ara.vtt", "ar", "Arabic", false));
        tracks.add(new SubtitleTrack("https://cdn.example.com/eng-signs.vtt", "en", "English - Signs", false));
        tracks.add(new SubtitleTrack("https://cdn.example.com/eng-full.vtt", "en", "English", true));

        SubtitleTrack selected = SubtitleTrack.findEnglishTrack(tracks);
        assertNotNull(selected);
        // Prioritas 1 adalah exact "English" label
        assertEquals("English", selected.label);
        assertEquals("https://cdn.example.com/eng-full.vtt", selected.url);
    }

    @Test
    public void testFallbackWhenNoEnglishExists() {
        List<SubtitleTrack> tracks = new ArrayList<>();
        tracks.add(new SubtitleTrack("https://cdn.example.com/ara.vtt", "ar", "Arabic", false));
        tracks.add(new SubtitleTrack("https://cdn.example.com/jpn.vtt", "ja", "Japanese", false));

        SubtitleTrack selected = SubtitleTrack.findEnglishTrack(tracks);
        assertNotNull(selected);
        // Memilih track non-Arabic pertama jika tidak ada track English
        assertEquals("Japanese", selected.label);
    }

    @Test
    public void testContainsDominantArabicScriptDetector() {
        List<SubtitleCue> normalIndo = new ArrayList<>();
        normalIndo.add(new SubtitleCue(1000, 2000, "Halo teman-teman! Apa kabar?"));
        normalIndo.add(new SubtitleCue(2500, 4000, "Ayo berangkat sekarang juga!"));
        assertFalse(AiSubtitleService.containsDominantArabicScript(normalIndo));

        List<SubtitleCue> arabicScriptCues = new ArrayList<>();
        arabicScriptCues.add(new SubtitleCue(1000, 2000, "مرحبا كيف حالك اليوم؟"));
        arabicScriptCues.add(new SubtitleCue(2500, 4000, "أنا ذاهب إلى المدرسة الآن"));
        assertTrue(AiSubtitleService.containsDominantArabicScript(arabicScriptCues));

        // Mixed teks dengan sedikit aksara asing tidak boleh salah positif
        List<SubtitleCue> mixed = new ArrayList<>();
        mixed.add(new SubtitleCue(1000, 2000, "Karakter itu bernama Al-Quds (القدس) dalam sejarah"));
        assertFalse(AiSubtitleService.containsDominantArabicScript(mixed));
    }

    @Test
    public void testInferLanguageRejectsChineseBig5AndKoreanHangul() {
        assertEquals("zh", SubtitleTrack.inferLanguage("01. Ghost Stories [dual-audio][kuchikirukia].BIG5.ass", ""));
        assertEquals("zh", SubtitleTrack.inferLanguage("Episode 01 [CHS].ass", ""));
        assertEquals("ko", SubtitleTrack.inferLanguage("[Kamihikouki-Rip] 학교괴담 (Gakkou Kaidan).zip", ""));
    }

    @Test
    public void testMalayLabelsAreNeverInferredAsIndonesian() {
        // Label asli Megaplay/HiAnime + varian "Bahasa ..." yang dipakai provider lain.
        assertEquals("ms", SubtitleTrack.inferLanguage("Malay", ""));
        assertEquals("ms", SubtitleTrack.inferLanguage("Malay (CR Malay)", ""));
        assertEquals("ms", SubtitleTrack.inferLanguage("Bahasa Melayu", ""));
        assertEquals("ms", SubtitleTrack.inferLanguage("Bahasa Malaysia", ""));
        assertEquals("ms", SubtitleTrack.inferLanguage("Melayu", ""));
        assertEquals("ms", SubtitleTrack.inferLanguage("Malaysian", ""));
        assertEquals("ms", SubtitleTrack.inferLanguage("may", ""));
        assertEquals("ms", SubtitleTrack.inferLanguage("msa", ""));
        // Tanpa label yang jelas, kode bahasa mentah dari provider dipakai apa adanya.
        assertEquals("ms", SubtitleTrack.inferLanguage("", "ms"));
    }

    @Test
    public void testIndonesianLabelsStillInferredAsIndonesian() {
        assertEquals("id", SubtitleTrack.inferLanguage("Indonesian", ""));
        assertEquals("id", SubtitleTrack.inferLanguage("Indonesian (CR Indonesian)", ""));
        assertEquals("id", SubtitleTrack.inferLanguage("Indonesian (Forced)", ""));
        assertEquals("id", SubtitleTrack.inferLanguage("Bahasa Indonesia", ""));
        assertEquals("id", SubtitleTrack.inferLanguage("ind", ""));
        assertEquals("id", SubtitleTrack.inferLanguage("id", ""));
        // Label manusiawi lebih dipercaya daripada kode mentah provider.
        assertEquals("id", SubtitleTrack.inferLanguage("Indonesian", "ms"));
    }

    @Test
    public void testIsIndonesianRejectsMalayTracks() {
        assertFalse(SubtitleTrack.isIndonesian(new SubtitleTrack("u", "ms", "Malay", false)));
        assertFalse(SubtitleTrack.isIndonesian(new SubtitleTrack("u", "ms", "Bahasa Melayu", false)));
        assertFalse(SubtitleTrack.isIndonesian(new SubtitleTrack("u", "ms", "Bahasa Malaysia", false)));
        // Provider salah mengisi lang=id tapi labelnya jelas Melayu → label yang dipercaya.
        assertFalse(SubtitleTrack.isIndonesian(new SubtitleTrack("u", "id", "Malay (CR Malay)", false)));

        assertTrue(SubtitleTrack.isIndonesian(new SubtitleTrack("u", "id", "Indonesian", false)));
        assertTrue(SubtitleTrack.isIndonesian(new SubtitleTrack("u", "id", "Bahasa Indonesia", false)));
        assertTrue(SubtitleTrack.isIndonesian(new SubtitleTrack("u", "ind", "ind", false)));
    }

    @Test
    public void testFindFullIndonesianTrackSkipsMalayAndForced() {
        List<SubtitleTrack> tracks = new ArrayList<>();
        tracks.add(new SubtitleTrack("https://cdn.example.com/eng.vtt", "en", "English", true));
        tracks.add(new SubtitleTrack("https://cdn.example.com/ind-forced.vtt", "id", "Indonesian (Forced)", false));
        tracks.add(new SubtitleTrack("https://cdn.example.com/may.vtt", "ms", "Bahasa Melayu", false));
        assertNull("Track Melayu/forced tidak boleh jadi subtitle Indonesia penuh",
                SubtitleTrack.findFullIndonesianTrack(tracks));

        tracks.add(new SubtitleTrack("https://cdn.example.com/ind.vtt", "id", "Indonesian", false));
        SubtitleTrack picked = SubtitleTrack.findFullIndonesianTrack(tracks);
        assertNotNull(picked);
        assertEquals("https://cdn.example.com/ind.vtt", picked.url);
    }

    @Test
    public void testMalayTrackMayServeAsTranslationSourceWhenNoEnglish() {
        List<SubtitleTrack> tracks = new ArrayList<>();
        tracks.add(new SubtitleTrack("https://cdn.example.com/ara.vtt", "ar", "Arabic", false));
        tracks.add(new SubtitleTrack("https://cdn.example.com/may.vtt", "ms", "Malay", false));
        SubtitleTrack src = SubtitleTrack.findFallbackSourceTrack(tracks);
        assertNotNull(src);
        assertEquals("ms", src.lang);
    }
}
