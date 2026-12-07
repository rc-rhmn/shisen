package id.shisen.app.data.subtitle;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.*;

/**
 * Kalibrasi detektor: 26 track Indonesia asli (kepadatan penanda Melayu 0–0,7 per 1000 kata)
 * vs 17 track Melayu (33–70 per 1000 kata). Kalimat di bawah buatan sendiri, bukan salinan subtitle.
 */
public class SubtitleLanguageGuardTest {

    private static List<SubtitleCue> cues(String... lines) {
        List<SubtitleCue> out = new ArrayList<>();
        long t = 0;
        for (String line : lines) {
            out.add(new SubtitleCue(t, t + 1800, line));
            t += 2500;
        }
        return out;
    }

    private static final String[] MALAY = {
            "Awak nak pergi mana?",
            "Saya tak tahu kerana awak tak beritahu saya.",
            "Jom kita tengok wayang malam ini.",
            "Budak itu comel sahaja.",
            "Awak mahu makan apa?",
            "Apa khabar, awak?",
            "Kami nak balik sekarang.",
            "Kerana awak, semuanya selamat.",
            "Dia cakap sahaja, tak buat apa-apa.",
            "Tengok! Awak nampak pelik hari ini.",
            "Awak jangan risau, kami ada di sini.",
            "Saya mahu jumpa awak esok."
    };

    private static final String[] INDONESIAN = {
            "Kamu mau pergi ke mana?",
            "Aku tidak tahu karena kamu tidak memberitahuku.",
            "Ayo kita lihat film malam ini.",
            "Anak itu lucu banget.",
            "Kamu mau makan apa?",
            "Apa kabar?",
            "Kami mau pulang sekarang.",
            "Karena kamu, semuanya selamat.",
            "Dia cuma bicara, tidak melakukan apa-apa.",
            "Lihat! Kamu kelihatan aneh hari ini.",
            "Kamu jangan khawatir, kami ada di sini.",
            "Aku mau bertemu denganmu besok."
    };

    @Test
    public void looksMalay_detectsMalayTextLabelledAsIndonesian() {
        assertTrue(SubtitleLanguageGuard.looksMalay(cues(MALAY)));
    }

    @Test
    public void looksMalay_acceptsPlainIndonesian() {
        assertFalse(SubtitleLanguageGuard.looksMalay(cues(INDONESIAN)));
    }

    @Test
    public void looksMalay_ignoresAssTagsAndCase() {
        List<SubtitleCue> tagged = new ArrayList<>();
        for (SubtitleCue c : cues(MALAY)) {
            tagged.add(new SubtitleCue(c.startMs, c.endMs, "{\\an8}" + c.text.toUpperCase()));
        }
        assertTrue(SubtitleLanguageGuard.looksMalay(tagged));
    }

    @Test
    public void looksMalay_needsEnoughEvidence() {
        // Satu-dua kata nyasar (nama karakter, dialek) tidak boleh memvonis track Indonesia sebagai Melayu.
        List<SubtitleCue> mostlyIndonesian = new ArrayList<>(cues(INDONESIAN));
        mostlyIndonesian.add(new SubtitleCue(40000, 41800, "Awak? Nama panggilan dari Minang."));
        mostlyIndonesian.add(new SubtitleCue(42500, 44300, "Nak, kemarilah."));
        assertFalse(SubtitleLanguageGuard.looksMalay(mostlyIndonesian));

        // Terlalu sedikit baris untuk memutuskan.
        assertFalse(SubtitleLanguageGuard.looksMalay(cues("Awak awak awak awak awak")));
    }

    @Test
    public void looksMalay_ignoresLowDensityEvenWithManyHits() {
        // 400 baris Indonesia + 6 penanda Melayu = kepadatan ~2/1000 kata → tetap Indonesia.
        List<SubtitleCue> long400 = new ArrayList<>();
        long t = 0;
        for (int i = 0; i < 100; i++) {
            for (String line : INDONESIAN) {
                if (long400.size() >= 400) break;
                long400.add(new SubtitleCue(t, t + 1800, line));
                t += 2500;
            }
        }
        for (int i = 0; i < 6; i++) {
            long400.set(i * 50, new SubtitleCue(i * 50 * 2500L, i * 50 * 2500L + 1800, "Awak sudah makan?"));
        }
        assertFalse(SubtitleLanguageGuard.looksMalay(long400));
    }

    @Test
    public void looksMalay_handlesNullAndEmpty() {
        assertFalse(SubtitleLanguageGuard.looksMalay(null));
        assertFalse(SubtitleLanguageGuard.looksMalay(new ArrayList<>()));
        List<SubtitleCue> withNulls = new ArrayList<>();
        withNulls.add(null);
        withNulls.add(new SubtitleCue(0, 1000, ""));
        assertFalse(SubtitleLanguageGuard.looksMalay(withNulls));
    }
}
