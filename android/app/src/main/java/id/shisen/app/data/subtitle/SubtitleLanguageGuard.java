package id.shisen.app.data.subtitle;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Penjaga bahasa subtitle. Label track dari provider tidak bisa dipercaya penuh: ada rilis yang menaruh
 * teks Melayu di track berlabel "Indonesian" (kasus nyata Crunchyroll: lampiran CR_Indonesian [ind] isinya
 * hampir sama persis dengan CR_Malay [may], lalu ikut tersebar ke Megaplay/HiAnime dan AnimeTosho).
 *
 * Deteksi memakai kata yang nyaris tidak pernah muncul di subtitle Indonesia baku. Kalibrasi (Des 2026):
 * 26 track Indonesia (Megaplay, AnimeTosho, OpenSubtitles) = 0–0,7 penanda per 1000 kata;
 * 17 track Melayu = 33–70 per 1000 kata. Ambang 6,0 + minimal 6 kata memberi jarak aman di kedua sisi.
 */
public final class SubtitleLanguageGuard {

    private SubtitleLanguageGuard() {}

    /**
     * Kata khas Melayu (bukan kata yang juga lazim di Indonesia seperti "tiada", "sebab", "walaupun",
     * "nampaknya"). "nak" hanya cocok sebagai kata utuh, jadi "anak" aman.
     */
    private static final Set<String> MALAY_MARKERS = new HashSet<>(Arrays.asList(
            "awak", "kerana", "sahaja", "tengok", "comel", "jom", "khabar", "kanak", "pejabat",
            "mahu", "mahukan", "nak"));

    static final int MIN_MARKER_HITS = 6;
    static final double MIN_MARKERS_PER_1000_WORDS = 6.0;

    /** True bila isi cue lebih mirip Bahasa Melayu daripada Bahasa Indonesia. Aman untuk null/kosong. */
    public static boolean looksMalay(List<SubtitleCue> cues) {
        if (cues == null || cues.isEmpty()) return false;

        int words = 0;
        int hits = 0;
        StringBuilder token = new StringBuilder();
        for (SubtitleCue cue : cues) {
            if (cue == null || cue.text == null || cue.text.isEmpty()) continue;
            String text = cue.text;
            boolean inAssTag = false;
            boolean inHtmlTag = false;
            token.setLength(0);
            for (int i = 0; i <= text.length(); i++) {
                char ch = i < text.length() ? text.charAt(i) : ' ';
                if (inAssTag) { if (ch == '}') inAssTag = false; continue; }
                if (inHtmlTag) { if (ch == '>') inHtmlTag = false; continue; }

                boolean wordChar = Character.isLetter(ch) || ch == '\'';
                if (wordChar) {
                    token.append(Character.toLowerCase(ch));
                    continue;
                }
                // akhir kata (spasi, tanda baca, awal tag): hitung lalu kosongkan
                if (token.length() > 0) {
                    words++;
                    if (MALAY_MARKERS.contains(token.toString())) hits++;
                    token.setLength(0);
                }
                if (ch == '{') inAssTag = true;
                else if (ch == '<') inHtmlTag = true;
            }
        }

        if (hits < MIN_MARKER_HITS || words == 0) return false;
        return (1000.0 * hits / words) >= MIN_MARKERS_PER_1000_WORDS;
    }
}
