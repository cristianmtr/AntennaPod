package de.danoeh.antennapod.net.discovery;

import androidx.annotation.Nullable;
import de.danoeh.antennapod.net.common.AntennapodHttpClient;
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.schedulers.Schedulers;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class ListenNotesSimilarPodcasts {
    public static final String PROVIDER_NAME = "Listen Notes";
    static final String BASE_URL = "https://listen-api.listennotes.com/api/v2";
    private static final Map<String, String> PODCAST_ID_CACHE = new ConcurrentHashMap<>();

    private ListenNotesSimilarPodcasts() {
    }

    public static class ListenNotesException extends IOException {
        public final int httpCode;

        public ListenNotesException(int httpCode) {
            super("Listen Notes returned HTTP " + httpCode);
            this.httpCode = httpCode;
        }
    }

    public static class PodcastNotFoundException extends IOException {
        public PodcastNotFoundException() {
            super("Podcast not found on Listen Notes");
        }
    }

    public static Single<List<PodcastSearchResult>> load(String apiKey, String feedUrl,
                                                         String title, @Nullable String author) {
        return Single.fromCallable(() -> {
            OkHttpClient client = AntennapodHttpClient.getHttpClient();
            String podcastId = PODCAST_ID_CACHE.get(feedUrl);
            if (podcastId == null) {
                podcastId = findPodcastId(client, BASE_URL, apiKey, feedUrl, title, author);
                PODCAST_ID_CACHE.put(feedUrl, podcastId);
            }
            return loadRecommendations(client, BASE_URL, apiKey, podcastId);
        })
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread());
    }

    static String findPodcastId(OkHttpClient client, String baseUrl, String apiKey, String feedUrl,
                                String title, @Nullable String author) throws IOException {
        HttpUrl url = HttpUrl.get(baseUrl + "/search").newBuilder()
                .addQueryParameter("q", title)
                .addQueryParameter("type", "podcast")
                .addQueryParameter("only_in", "title")
                .addQueryParameter("safe_mode", "0")
                .build();
        JSONObject response = readJson(client, url, apiKey);
        String id = pickPodcastId(response.optJSONArray("results"), feedUrl, title, author);
        if (id == null) {
            throw new PodcastNotFoundException();
        }
        return id;
    }

    @Nullable
    static String pickPodcastId(@Nullable JSONArray results, String feedUrl, String title, @Nullable String author) {
        if (results == null || results.length() == 0) {
            return null;
        }
        String titleMatch = null;
        String partialMatch = null;
        String wantedTitle = title.trim().toLowerCase(Locale.ROOT);
        for (int i = 0; i < results.length(); i++) {
            JSONObject result = results.optJSONObject(i);
            if (result == null) {
                continue;
            }
            String id = result.optString("id", "");
            if (id.isEmpty()) {
                continue;
            }
            if (feedUrl.equals(getFeedUrl(result))) {
                return id;
            }
            String resultTitle = result.optString("title_original", "").trim().toLowerCase(Locale.ROOT);
            boolean sameTitle = wantedTitle.equals(resultTitle);
            boolean sameAuthor = author != null
                    && author.trim().equalsIgnoreCase(result.optString("publisher_original", "").trim());
            if (sameTitle && sameAuthor) {
                return id;
            } else if (sameTitle && titleMatch == null) {
                titleMatch = id;
            } else if (partialMatch == null && !resultTitle.isEmpty()
                    && (resultTitle.contains(wantedTitle) || wantedTitle.contains(resultTitle))) {
                partialMatch = id;
            }
        }
        return titleMatch != null ? titleMatch : partialMatch;
    }

    static List<PodcastSearchResult> loadRecommendations(OkHttpClient client, String baseUrl, String apiKey,
                                                         String podcastId) throws IOException {
        HttpUrl url = HttpUrl.get(baseUrl + "/podcasts/" + podcastId + "/recommendations").newBuilder()
                .addQueryParameter("safe_mode", "0")
                .build();
        return parseRecommendations(readJson(client, url, apiKey));
    }

    static List<PodcastSearchResult> parseRecommendations(JSONObject response) {
        List<PodcastSearchResult> podcasts = new ArrayList<>();
        JSONArray recommendations = response.optJSONArray("recommendations");
        if (recommendations == null) {
            return podcasts;
        }
        for (int i = 0; i < recommendations.length(); i++) {
            JSONObject podcast = recommendations.optJSONObject(i);
            if (podcast == null) {
                continue;
            }
            String feedUrl = getFeedUrl(podcast);
            long itunesId = podcast.optLong("itunes_id", 0);
            if (feedUrl.isEmpty() && itunesId > 0) {
                feedUrl = "https://itunes.apple.com/lookup?id=" + itunesId;
            }
            if (feedUrl.isEmpty()) {
                continue;
            }
            String image = podcast.optString("thumbnail", podcast.optString("image", ""));
            podcasts.add(new PodcastSearchResult(podcast.optString("title", ""), image, feedUrl,
                    podcast.optString("publisher", "")));
        }
        return podcasts;
    }

    static String getFeedUrl(JSONObject podcast) {
        String rss = podcast.optString("rss", "").trim();
        return rss.startsWith("http://") || rss.startsWith("https://") ? rss : "";
    }

    private static JSONObject readJson(OkHttpClient client, HttpUrl url, String apiKey) throws IOException {
        Request request = new Request.Builder()
                .url(url)
                .header("X-ListenAPI-Key", apiKey)
                .build();
        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                throw new ListenNotesException(response.code());
            }
            return new JSONObject(response.body().string());
        } catch (JSONException e) {
            throw new IOException("Listen Notes returned invalid JSON", e);
        }
    }
}
