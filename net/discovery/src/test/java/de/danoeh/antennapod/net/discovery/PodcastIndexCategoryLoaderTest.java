package de.danoeh.antennapod.net.discovery;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
public class PodcastIndexCategoryLoaderTest {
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
    public void testLoadCategoriesKeepsFeedOrder() throws Exception {
        OkHttpClient client = clientResponding(200, "{\"status\":\"true\",\"feed\":{\"id\":1,"
                + "\"categories\":{\"77\":\"Society\",\"9\":\"Business\",\"55\":\"News\",\"10\":\"Careers\"}}}");

        List<String> categories = PodcastIndexCategoryLoader.loadCategories(client, "https://example.com/feed.xml");

        assertEquals(Arrays.asList("Society", "Business", "News", "Careers"), categories);
        assertEquals("https://example.com/feed.xml", lastRequest.url().queryParameter("url"));
        assertTrue(lastRequest.header("Authorization") != null);
        assertTrue(lastRequest.header("X-Auth-Key") != null);
        assertTrue(lastRequest.header("X-Auth-Date") != null);
    }

    @Test
    public void testFeedNotInIndex() throws Exception {
        assertTrue(PodcastIndexCategoryLoader.parseCategories("{\"status\":\"true\",\"feed\":[]}").isEmpty());
        assertTrue(PodcastIndexCategoryLoader.parseCategories(
                "{\"status\":\"true\",\"feed\":{\"categories\":null}}").isEmpty());
        assertTrue(PodcastIndexCategoryLoader.loadCategories(clientResponding(400, "{}"), "x").isEmpty());
    }

    @Test
    public void testPickNewTopCategories() {
        List<String> categories = Arrays.asList("Society", "Business", "News", "Careers");
        assertEquals(Arrays.asList("Society", "Business", "News"),
                PodcastIndexCategoryLoader.pickNewTopCategories(categories, Collections.emptySet(), 3));
        assertEquals(Arrays.asList("Society", "News"),
                PodcastIndexCategoryLoader.pickNewTopCategories(categories, Arrays.asList("business", "#root"), 3));
        assertTrue(PodcastIndexCategoryLoader.pickNewTopCategories(
                Collections.emptyList(), Collections.emptySet(), 3).isEmpty());
    }
}
