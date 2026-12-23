package de.danoeh.antennapod.net.discovery;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.fail;

@RunWith(RobolectricTestRunner.class)
public class ListenNotesSimilarPodcastsTest {
    private Request lastRequest;

    private OkHttpClient clientResponding(int code, String body) {
        return new OkHttpClient.Builder().addInterceptor(chain -> {
            lastRequest = chain.request();
            return new Response.Builder()
                    .request(lastRequest)
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message("test")
                    .body(ResponseBody.create(body, MediaType.parse("application/json")))
                    .build();
        }).build();
    }

    @Test
    public void testFindPodcastIdPrefersTitleAndPublisher() throws Exception {
        OkHttpClient client = clientResponding(200, "{\"results\":["
                + "{\"id\":\"other\",\"title_original\":\"The Daily Show\",\"publisher_original\":\"Comedy\"},"
                + "{\"id\":\"wrong\",\"title_original\":\"The Daily\",\"publisher_original\":\"Someone\"},"
                + "{\"id\":\"right\",\"title_original\":\"The Daily\",\"publisher_original\":\"The New York Times\"}"
                + "]}");

        String id = ListenNotesSimilarPodcasts.findPodcastId(client, "https://ln.test/api/v2", "key",
                "https://feeds.example.com/daily", "The Daily", "The New York Times");

        assertEquals("right", id);
        assertEquals("/api/v2/search", lastRequest.url().encodedPath());
        assertEquals("The Daily", lastRequest.url().queryParameter("q"));
        assertEquals("podcast", lastRequest.url().queryParameter("type"));
        assertEquals("key", lastRequest.header("X-ListenAPI-Key"));
    }

    @Test
    public void testPickPodcastIdFallbacks() throws Exception {
        JSONArray rssMatch = new JSONArray("[{\"id\":\"a\",\"title_original\":\"Other\"},"
                + "{\"id\":\"b\",\"title_original\":\"Else\",\"rss\":\"https://f.example/rss\"}]");
        assertEquals("b", ListenNotesSimilarPodcasts.pickPodcastId(rssMatch, "https://f.example/rss", "X", null));

        JSONArray partial = new JSONArray("[{\"id\":\"a\",\"title_original\":\"Unrelated\"},"
                + "{\"id\":\"b\",\"title_original\":\"Lore: Stories\"}]");
        assertEquals("b", ListenNotesSimilarPodcasts.pickPodcastId(partial, "u", "Lore", null));

        assertNull(ListenNotesSimilarPodcasts.pickPodcastId(new JSONArray("[{\"id\":\"a\",\"title_original\":"
                + "\"Unrelated\"}]"), "u", "Lore", null));
        assertNull(ListenNotesSimilarPodcasts.pickPodcastId(null, "u", "Lore", null));
    }

    @Test
    public void testFindPodcastIdNotFound() throws Exception {
        try {
            ListenNotesSimilarPodcasts.findPodcastId(clientResponding(200, "{\"results\":[]}"),
                    "https://ln.test/api/v2", "key", "u", "Lore", null);
            fail("Expected PodcastNotFoundException");
        } catch (ListenNotesSimilarPodcasts.PodcastNotFoundException expected) {
            assertEquals("Podcast not found on Listen Notes", expected.getMessage());
        }
    }

    @Test
    public void testLoadRecommendations() throws Exception {
        OkHttpClient client = clientResponding(200, "{\"recommendations\":["
                + "{\"title\":\"With rss\",\"publisher\":\"P1\",\"thumbnail\":\"https://img/1\","
                + "\"rss\":\"https://feed/1\",\"itunes_id\":11},"
                + "{\"title\":\"Free plan\",\"publisher\":\"P2\",\"image\":\"https://img/2\",\"itunes_id\":22,"
                + "\"rss\":\"Please upgrade to PRO to see this field.\"},"
                + "{\"title\":\"No feed\",\"publisher\":\"P3\"}"
                + "]}");

        List<PodcastSearchResult> results = ListenNotesSimilarPodcasts.loadRecommendations(client,
                "https://ln.test/api/v2", "key", "abc");

        assertEquals("/api/v2/podcasts/abc/recommendations", lastRequest.url().encodedPath());
        assertEquals(2, results.size());
        assertEquals("With rss", results.get(0).title);
        assertEquals("https://feed/1", results.get(0).feedUrl);
        assertEquals("https://img/1", results.get(0).imageUrl);
        assertEquals("P1", results.get(0).author);
        assertEquals("https://itunes.apple.com/lookup?id=22", results.get(1).feedUrl);
        assertEquals("https://img/2", results.get(1).imageUrl);
    }

    @Test
    public void testHttpErrorKeepsCode() throws Exception {
        try {
            ListenNotesSimilarPodcasts.loadRecommendations(clientResponding(429, "{}"),
                    "https://ln.test/api/v2", "key", "abc");
            fail("Expected ListenNotesException");
        } catch (ListenNotesSimilarPodcasts.ListenNotesException e) {
            assertEquals(429, e.httpCode);
        }
    }

    @Test
    public void testParseEmptyRecommendations() {
        assertEquals(0, ListenNotesSimilarPodcasts.parseRecommendations(new JSONObject()).size());
    }
}
