package de.danoeh.antennapod.net.discovery;

import androidx.annotation.WorkerThread;
import de.danoeh.antennapod.net.common.AntennapodHttpClient;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

public final class PodcastIndexCategoryLoader {
    static final String BY_FEED_URL = "https://api.podcastindex.org/api/1.0/podcasts/byfeedurl?url=";
    public static final int TOP_CATEGORY_COUNT = 3;

    private PodcastIndexCategoryLoader() {
    }

    @WorkerThread
    public static List<String> loadCategories(String feedUrl) throws IOException {
        return loadCategories(AntennapodHttpClient.getHttpClient(), feedUrl);
    }

    static List<String> loadCategories(OkHttpClient client, String feedUrl) throws IOException {
        Request request = PodcastIndexPodcastSearcher.buildAuthenticatedRequest(
                BY_FEED_URL + URLEncoder.encode(feedUrl, "UTF-8"));
        try (Response response = client.newCall(request).execute()) {
            if (response.code() == 400 || response.code() == 404) {
                return new ArrayList<>();
            }
            if (!response.isSuccessful()) {
                throw new IOException("Podcast Index returned HTTP " + response.code());
            }
            return parseCategories(response.body().string());
        }
    }

    static List<String> parseCategories(String json) throws IOException {
        List<String> categories = new ArrayList<>();
        try {
            JSONObject feed = new JSONObject(json).optJSONObject("feed");
            JSONObject categoryMap = feed != null ? feed.optJSONObject("categories") : null;
            if (categoryMap == null) {
                return categories;
            }
            Iterator<String> keys = categoryMap.keys();
            while (keys.hasNext()) {
                String name = categoryMap.optString(keys.next(), "").trim();
                if (!name.isEmpty() && !containsIgnoreCase(categories, name)) {
                    categories.add(name);
                }
            }
        } catch (JSONException e) {
            throw new IOException("Podcast Index returned invalid JSON", e);
        }
        return categories;
    }

    public static List<String> pickNewTopCategories(List<String> categories, Collection<String> existingTags,
                                                    int max) {
        List<String> result = new ArrayList<>();
        for (String category : categories.subList(0, Math.min(max, categories.size()))) {
            if (!containsIgnoreCase(existingTags, category)) {
                result.add(category);
            }
        }
        return result;
    }

    private static boolean containsIgnoreCase(Collection<String> values, String value) {
        String lower = value.toLowerCase(Locale.ROOT);
        for (String other : values) {
            if (other.toLowerCase(Locale.ROOT).equals(lower)) {
                return true;
            }
        }
        return false;
    }
}
