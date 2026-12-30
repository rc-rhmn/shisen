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
        GtxTranslator.setCustomClientForTesting(new OkHttpClient());
    }

    @After
    public void tearDown() throws Exception {
        GtxTranslator.setCustomEndpointsForTesting(null);
        GtxTranslator.setCustomClientForTesting(null);
        server.shutdown();
    }

    @Test
    public void testPartialHtmlResponseRetriesMissingAndUntranslatedCues() throws Exception {
        // Pass 1 di ep0 mengembalikan >=50% cue valid (<p id="0"> & <p id="1">), melewatkan id=2 dan mengembalikan English di id=3
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setBody("[\"<p id=\\\"0\\\">Aku akan melindungimu.</p><p id=\\\"1\\\">Tetaplah di sini.</p><p id=\\\"3\\\">Where are you going now?</p>\"]"));
        // Retry sub-chunk di ep1 menerima indeks 0 & 1 (untuk cue asli 2 & 3) dan mengembalikan terjemahan Indonesia
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setBody("[\"<p id=\\\"0\\\">Jangan takut!</p><p id=\\\"1\\\">Mau pergi ke mana kamu sekarang?</p>\"]"));

        List<SubtitleCue> batch = Arrays.asList(
                new SubtitleCue(0, 2000, "I will protect you."),
                new SubtitleCue(2000, 3000, "Stay right here."),
                new SubtitleCue(3000, 5000, "Do not be afraid!"),
                new SubtitleCue(5000, 7000, "Where are you going now?")
        );

        OkHttpClient client = new OkHttpClient();
        Map<String, String> canon = new HashMap<>();
        List<String> out = GtxTranslator.translateBatch(client, batch, null, canon, "en");

        assertEquals(4, out.size());
        assertEquals("Aku akan melindungimu.", out.get(0));
        assertEquals("Tetaplah di sini.", out.get(1));
        assertEquals("Jangan takut!", out.get(2));
        assertEquals("Mau pergi ke mana kamu sekarang?", out.get(3));

        RecordedRequest r1 = server.takeRequest();
        assertTrue(r1.getPath().startsWith("/ep0"));
        RecordedRequest r2 = server.takeRequest();
        assertTrue(r2.getPath().startsWith("/ep1"));
    }

    @Test
    public void testPrepareCuesAndTlcRefinementPipeline() {
        List<SubtitleCue> raw = Arrays.asList(
                new SubtitleCue(0, 1000, "{\\an8}<b>WHAT ARE YOU DOING?!</b>"),
                new SubtitleCue(1000, 2000, "https://spam-sub.com"),
                new SubtitleCue(2000, 3000, "“Stay back , please !”")
        );
        List<SubtitleCue> prepared = SmartLexicon.prepareCuesForTranslation(raw);
        assertEquals(2, prepared.size());
        assertEquals("What are you doing?!", prepared.get(0).text);
        assertEquals("\"Stay back , please !\"", prepared.get(1).text);

        List<SubtitleCue> draft = Arrays.asList(
                new SubtitleCue(0, 1000, "apa yang sedang kamu lakukan?! __TERM_0__"),
                new SubtitleCue(2000, 3000, "tetap di belakang , tolong !")
        );
        List<Integer> retry = SmartLexicon.findTlcRetryIndices(prepared, draft);
        assertEquals(1, retry.size());
        assertEquals(Integer.valueOf(0), retry.get(0));

        List<SubtitleCue> refined = SmartLexicon.refineTranslationTlc(prepared, draft);
        assertEquals("Kau lagi ngapain?!", refined.get(0).text);
        assertEquals("Tetap di belakang, tolong!", refined.get(1).text);
    }

    @Test
    public void testTranslateAsyncRunsPreSanitizeTranslateAndTlcRetry() throws Exception {
        // Batch 1 (4 cue): 3 valid + 1 masih English di ep0
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setBody("[\"<p id=\\\"0\\\">Aku akan melindungimu !</p><p id=\\\"1\\\">Tetaplah di sini .</p><p id=\\\"2\\\">Jangan takut !</p><p id=\\\"3\\\">Where are you going now?</p>\"]"));
        // Sub-chunk retry di ep1 untuk cue 3
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setBody("[\"<p id=\\\"0\\\">Mau pergi ke mana kamu sekarang?</p>\"]"));

        List<SubtitleCue> input = Arrays.asList(
                new SubtitleCue(0, 1000, "{\\i1}I WILL PROTECT YOU!{\\i0}"),
                new SubtitleCue(1000, 2000, "Stay right here."),
                new SubtitleCue(2000, 3000, "Do not be afraid!"),
                new SubtitleCue(3000, 4000, "Where are you going now?")
        );

        final java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(1);
        final List<SubtitleCue>[] resultHolder = new List[1];
        final String[] errHolder = new String[1];

        GtxTranslator.translateAsync(null, "test_tlc_pipeline", input, null, "en", true, new GtxTranslator.TranslateCallback() {
            @Override public void onProgress(int progress, int total) {}
            @Override public void onSuccess(List<SubtitleCue> translatedCues) {
                resultHolder[0] = translatedCues;
                latch.countDown();
            }
            @Override public void onError(String error) {
                errHolder[0] = error;
                latch.countDown();
            }
        });

        assertTrue(latch.await(10, java.util.concurrent.TimeUnit.SECONDS));
        assertNull(errHolder[0]);
        assertNotNull(resultHolder[0]);
        assertEquals(4, resultHolder[0].size());
        assertEquals("Aku akan melindungimu!", resultHolder[0].get(0).text);
        assertEquals("Tetaplah di sini.", resultHolder[0].get(1).text);
        assertEquals("Jangan takut!", resultHolder[0].get(2).text);
        assertTrue(resultHolder[0].get(3).text.contains("Mau pergi"));
    }

    @Test
    public void testStage3TlcRetryHandlesUpToHalfCues() throws Exception {
        // 12 cue: 6 valid Indonesia + 6 masih English (50%, dulu ditolak oleh batas max(5, 12/4)=5)
        StringBuilder pass1 = new StringBuilder("[\"");
        for (int i = 0; i < 6; i++) {
            pass1.append("<p id=\\\"").append(i).append("\\\">Aku siap bertarung sekarang!</p>");
        }
        for (int i = 6; i < 12; i++) {
            pass1.append("<p id=\\\"").append(i).append("\\\">Where are you going right now?</p>");
        }
        pass1.append("\"]");
        server.enqueue(new MockResponse().setResponseCode(200).setBody(pass1.toString()));
        // Sub-chunk retry dalam translateBatch (6 cue = chunk 5 + chunk 1, masing-masing 2 endpoint)
        StringBuilder chunk5En = new StringBuilder("[\"");
        for (int i = 0; i < 5; i++) {
            chunk5En.append("<p id=\\\"").append(i).append("\\\">Where are you going right now?</p>");
        }
        chunk5En.append("\"]");
        String chunk1En = "[\"<p id=\\\"0\\\">Where are you going right now?</p>\"]";
        server.enqueue(new MockResponse().setResponseCode(200).setBody(chunk5En.toString()));
        server.enqueue(new MockResponse().setResponseCode(200).setBody(chunk5En.toString()));
        server.enqueue(new MockResponse().setResponseCode(200).setBody(chunk1En));
        server.enqueue(new MockResponse().setResponseCode(200).setBody(chunk1En));
        // Stage 3 TLC retry (6 cue <= max(5, 12/2), chunk 5 + chunk 1) mengembalikan terjemahan Indonesia
        StringBuilder chunk5Id = new StringBuilder("[\"");
        for (int i = 0; i < 5; i++) {
            chunk5Id.append("<p id=\\\"").append(i).append("\\\">Mau pergi ke mana kamu sekarang?</p>");
        }
        chunk5Id.append("\"]");
        String chunk1Id = "[\"<p id=\\\"0\\\">Mau pergi ke mana kamu sekarang?</p>\"]";
        server.enqueue(new MockResponse().setResponseCode(200).setBody(chunk5Id.toString()));
        server.enqueue(new MockResponse().setResponseCode(200).setBody(chunk1Id));

        List<SubtitleCue> input = new java.util.ArrayList<>();
        for (int i = 0; i < 6; i++) {
            input.add(new SubtitleCue(i * 1000L, (i + 1) * 1000L, "I am ready to fight now!"));
        }
        for (int i = 6; i < 12; i++) {
            input.add(new SubtitleCue(i * 1000L, (i + 1) * 1000L, "Where are you going right now?"));
        }

        final java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(1);
        final List<SubtitleCue>[] resultHolder = new List[1];
        final String[] errHolder = new String[1];

        GtxTranslator.translateAsync(null, "test_tlc_half_limit", input, null, "en", true, new GtxTranslator.TranslateCallback() {
            @Override public void onProgress(int progress, int total) {}
            @Override public void onSuccess(List<SubtitleCue> translatedCues) {
                resultHolder[0] = translatedCues;
                latch.countDown();
            }
            @Override public void onError(String error) {
                errHolder[0] = error;
                latch.countDown();
            }
        });

        assertTrue(latch.await(10, java.util.concurrent.TimeUnit.SECONDS));
        assertNull(errHolder[0]);
        assertNotNull(resultHolder[0]);
        assertEquals(12, resultHolder[0].size());
        assertTrue(resultHolder[0].get(11).text.contains("Mau pergi"));
    }
}
