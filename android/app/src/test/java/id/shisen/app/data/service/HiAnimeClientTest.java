package id.shisen.app.data.service;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;

import static org.junit.Assert.*;

public class HiAnimeClientTest {

    @Test
    public void extractEmbedCandidates_isolatesSubAndDubAndPrioritizesMegaplay() {
        String subZoko = Base64.getEncoder().encodeToString("https://zokoanime.video/embed-2/e-100".getBytes(StandardCharsets.UTF_8));
        String subMega = Base64.getEncoder().encodeToString("https://megaplay.buzz/stream/s-2/100/sub".getBytes(StandardCharsets.UTF_8));
        String dubMega = Base64.getEncoder().encodeToString("https://megaplay.buzz/stream/s-2/100/dub".getBytes(StandardCharsets.UTF_8));

        String html = "<div class=\"server-item\" data-type=\"dub\" data-server-name=\"HD-1\" data-hash=\"" + dubMega + "\">HD-1 Dub</div>"
                + "<div class=\"server-item\" data-type=\"sub\" data-server-name=\"Vidstreaming\" data-hash=\"" + subZoko + "\">Vidstreaming</div>"
                + "<div class=\"server-item\" data-type=\"sub\" data-server-name=\"Megaplay\" data-hash=\"" + subMega + "\">Megaplay</div>";

        List<String> subs = HiAnimeClient.extractEmbedCandidates(html, "sub");
        assertEquals(2, subs.size());
        assertEquals("https://megaplay.buzz/stream/s-2/100/sub", subs.get(0));
        assertEquals("https://zokoanime.video/embed-2/e-100", subs.get(1));

        List<String> dubs = HiAnimeClient.extractEmbedCandidates(html, "dub");
        assertEquals(1, dubs.size());
        assertEquals("https://megaplay.buzz/stream/s-2/100/dub", dubs.get(0));
    }
}
