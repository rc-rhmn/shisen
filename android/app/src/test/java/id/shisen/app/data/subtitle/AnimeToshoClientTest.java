package id.shisen.app.data.subtitle;

import org.junit.Test;

import static org.junit.Assert.*;

public class AnimeToshoClientTest {

    @Test
    public void isMatchingTorrent_rejectsBakuganSequelsAndSelectsHnySeason1() {
        assertFalse(AnimeToshoClient.isMatchingTorrent(
                "Bakugan Battle Brawlers Mechtanium Surge 18 SUB - Feelings Out of Sync (854x480 THVL).mkv",
                "Bakugan Battle Brawlers", 1, 18, false, true));

        assertTrue(AnimeToshoClient.isMatchingTorrent(
                "[HnY] Bakugan Battle Brawlers 18 SUB - Flash! (854x480 RAW DVD-Rip).mkv",
                "Bakugan Battle Brawlers", 1, 18, false, true));
    }

    // Label di bawah disalin dari halaman lampiran AnimeTosho (Erai-raws CR, ToonsHub CR/iQ), Des 2026.
    @Test
    public void isIndonesianLabel_acceptsRealAnimeToshoIndonesianLabels() {
        assertTrue(AnimeToshoClient.isIndonesianLabel("CR_Indonesian [ind, ASS]"));
        assertTrue(AnimeToshoClient.isIndonesianLabel("Indonesian [ind, ASS]"));
        // ToonsHub hanya menulis kode bahasa: dulu TIDAK dikenali sehingga subtitle Indonesia asli terlewat.
        assertTrue(AnimeToshoClient.isIndonesianLabel("ind [SRT]"));
        assertTrue(AnimeToshoClient.isIndonesianLabel("ind [ASS]"));
        assertTrue(AnimeToshoClient.isIndonesianLabel("Bahasa Indonesia [ind, ASS]"));
    }

    @Test
    public void isIndonesianLabel_rejectsMalayLabels() {
        // "MTL [may, SRT]" (terjemahan mesin Melayu) dulu lolos sebagai "Indonesia" lewat "[may,".
        assertFalse(AnimeToshoClient.isIndonesianLabel("MTL [may, SRT]"));
        assertFalse(AnimeToshoClient.isIndonesianLabel("CR_Malay [may, ASS]"));
        assertFalse(AnimeToshoClient.isIndonesianLabel("may [SRT]"));
        assertFalse(AnimeToshoClient.isIndonesianLabel("Bahasa Melayu [may, ASS]"));
        assertFalse(AnimeToshoClient.isIndonesianLabel("Malaysian [zsm, ASS]"));
    }

    @Test
    public void isIndonesianLabel_ignoresOtherLanguages() {
        assertFalse(AnimeToshoClient.isIndonesianLabel("eng [ASS]"));
        assertFalse(AnimeToshoClient.isIndonesianLabel("CR_English [eng, ASS]"));
        assertFalse(AnimeToshoClient.isIndonesianLabel("Traditional [chi, ASS]"));
        assertFalse(AnimeToshoClient.isIndonesianLabel("CR_Vietnamese [vie, ASS]"));
        // "ind" di tengah kata lain (Hindi, Indian) bukan Indonesia.
        assertFalse(AnimeToshoClient.isIndonesianLabel("Hindi [hin, ASS]"));
        assertFalse(AnimeToshoClient.isIndonesianLabel("Indian [hin, SRT]"));
        assertFalse(AnimeToshoClient.isIndonesianLabel(null));
    }

    @Test
    public void isFallbackEnglishOrUndLabel_acceptsEnglishFansubGroupsAndRejectsRaws() {
        assertTrue(AnimeToshoClient.isFallbackEnglishOrUndLabel(
                "und [ASS]", "[Flame Kaiser Subs] [Leski Subs] Idaten Jump - Episode 01"));
        assertFalse(AnimeToshoClient.isFallbackEnglishOrUndLabel(
                "und [ASS]", "[Raws-Group] Some Anime - 01"));
    }

    @Test
    public void isAttachmentMatchingEpisode_rejectsWrongBatchEpisodeAndAllowsTrackLabels() {
        assertTrue(AnimeToshoClient.isAttachmentMatchingEpisode("Track 3 (eng, ass)", 14, false));
        assertTrue(AnimeToshoClient.isAttachmentMatchingEpisode("[SubGroup] Frieren - 14 [1080p].ass", 14, false));
        assertFalse(AnimeToshoClient.isAttachmentMatchingEpisode("[SubGroup] Frieren - 01 [1080p].ass", 14, false));
        assertTrue(AnimeToshoClient.isAttachmentMatchingEpisode("Signs & Songs [ID]", 14, false));
        assertTrue(AnimeToshoClient.isSignsOnlyLabel("Signs & Songs [ID]"));
    }

    @Test(expected = java.io.IOException.class)
    public void readBounded_throwsWhenPayloadExceedsLimit() throws Exception {
        byte[] oversized = new byte[1024];
        AnimeToshoClient.readBounded(new java.io.ByteArrayInputStream(oversized), 512, "Test");
    }

    @Test
    public void decodeSubtitlePayload_decodesValidXzStream() throws Exception {
        java.io.ByteArrayOutputStream compressed = new java.io.ByteArrayOutputStream();
        try (org.tukaani.xz.XZOutputStream xzOut = new org.tukaani.xz.XZOutputStream(
                compressed, new org.tukaani.xz.LZMA2Options(1))) {
            xzOut.write("1\n00:00:01,000 --> 00:00:02,000\nHalo\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        String decoded = AnimeToshoClient.decodeSubtitlePayload(compressed.toByteArray());
        assertTrue(decoded.contains("Halo"));
    }
}
