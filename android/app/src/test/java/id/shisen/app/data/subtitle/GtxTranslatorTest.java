package id.shisen.app.data.subtitle;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import okhttp3.OkHttpClient;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;

import static org.junit.Assert.*;

public class GtxTranslatorTest {

    private MockWebServer server;

    @Before
    public void setUp() throws Exception {
        server = new MockWebServer();
        server.start();
        String ep0 = server.url("/ep0?sl=en&tl=id").toString();
        String ep1 = server.url("/ep1?sl=en&tl=id").toString();
        GtxTranslator.setCustomEndpointsForTesting(new String[]{ep0, ep1});
    }

    @After
    public void tearDown() throws Exception {
        GtxTranslator.setCustomEndpointsForTesting(null);
        server.shutdown();
    }

    @Test
    public void testPartialHtmlResponseRetriesMissingAndUntranslatedCues() throws Exception {
        // Pass 1 di ep0 hanya mengembalikan <p id="0">, melewatkan id=1 dan mengembalikan English di id=2
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setBody("[\"<p id=\\\"0\\\">Aku akan melindungimu.</p><p id=\\\"2\\\">Where are you going now?</p>\"]"));
        // Retry sub-chunk di ep1 menerima indeks 0 & 1 (untuk cue asli 1 & 2) dan mengembalikan terjemahan Indonesia
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setBody("[\"<p id=\\\"0\\\">Jangan takut!</p><p id=\\\"1\\\">Mau pergi ke mana kamu sekarang?</p>\"]"));

        List<SubtitleCue> batch = Arrays.asList(
                new SubtitleCue(0, 2000, "I will protect you."),
                new SubtitleCue(2000, 4000, "Do not be afraid!"),
                new SubtitleCue(4000, 6000, "Where are you going now?")
        );

        OkHttpClient client = new OkHttpClient();
        Map<String, String> canon = new HashMap<>();
        List<String> out = GtxTranslator.translateBatch(client, batch, null, canon, "en");

        assertEquals(3, out.size());
        assertEquals("Aku akan melindungimu.", out.get(0));
        assertEquals("Jangan takut!", out.get(1));
        assertEquals("Mau pergi ke mana kamu sekarang?", out.get(2));

        RecordedRequest r1 = server.takeRequest();
        assertTrue(r1.getPath().startsWith("/ep0"));
        RecordedRequest r2 = server.takeRequest();
        assertTrue(r2.getPath().startsWith("/ep1"));
    }
}
