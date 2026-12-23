package de.danoeh.antennapod.storage.importexport.bookmarks;

import android.util.Log;
import androidx.annotation.Nullable;
import androidx.annotation.WorkerThread;
import de.danoeh.antennapod.model.feed.Bookmark;
import de.danoeh.antennapod.net.common.AntennapodHttpClient;
import de.danoeh.antennapod.storage.database.DBReader;
import de.danoeh.antennapod.storage.database.DBWriter;
import de.danoeh.antennapod.storage.preferences.UserPreferences;
import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

public final class BookmarkTranscriber {
    private static final String TAG = "BookmarkTranscriber";
    static final String OPENAI_TRANSCRIPTION_URL = "https://api.openai.com/v1/audio/transcriptions";
    static final String OPENAI_MODEL = "gpt-transcribe";
    private static final int MAX_ERROR_LENGTH = 200;

    private BookmarkTranscriber() {
    }

    public static boolean isTranscriptionEnabled() {
        return !UserPreferences.getOpenAiApiKey().isEmpty();
    }

    public static boolean isKarakeepEnabled() {
        return !UserPreferences.getKarakeepUrl().isEmpty() && !UserPreferences.getKarakeepApiKey().isEmpty();
    }

    public static boolean isPending(Bookmark bookmark) {
        if (bookmark.getTranscript() == null) {
            return isTranscriptionEnabled();
        }
        return bookmark.getKarakeepId() == null && isKarakeepEnabled();
    }

    @Nullable
    public static String getKarakeepWebUrl(Bookmark bookmark) {
        if (bookmark.getKarakeepId() == null || UserPreferences.getKarakeepUrl().isEmpty()) {
            return null;
        }
        return getKarakeepWebUrl(UserPreferences.getKarakeepUrl(), bookmark.getKarakeepId());
    }

    static String getKarakeepWebUrl(String baseUrl, String karakeepId) {
        return getKarakeepBaseUrl(baseUrl) + "/dashboard/preview/" + karakeepId;
    }

    @WorkerThread
    public static void process(Bookmark bookmark) throws IOException {
        OkHttpClient client = getClient();
        if (bookmark.getTranscript() == null) {
            if (!isTranscriptionEnabled() || !bookmark.hasClip() || !new File(bookmark.getClipFile()).exists()) {
                return;
            }
            bookmark.setTranscript(transcribe(client, OPENAI_TRANSCRIPTION_URL,
                    UserPreferences.getOpenAiApiKey(), new File(bookmark.getClipFile())));
            saveBookmark(bookmark);
        }
        if (bookmark.getKarakeepId() == null && isKarakeepEnabled()) {
            bookmark.setKarakeepId(saveToKarakeep(client, UserPreferences.getKarakeepUrl(),
                    UserPreferences.getKarakeepApiKey(), getKarakeepTitle(bookmark), getKarakeepText(bookmark)));
            saveBookmark(bookmark);
        }
    }

    @WorkerThread
    public static void processQuietly(Bookmark bookmark) {
        try {
            process(bookmark);
        } catch (IOException e) {
            Log.e(TAG, "Could not transcribe bookmark " + bookmark.getId(), e);
        }
    }

    @WorkerThread
    public static void processAllQuietly() {
        if (!isTranscriptionEnabled() && !isKarakeepEnabled()) {
            return;
        }
        for (Bookmark bookmark : DBReader.getBookmarks()) {
            if (bookmark.getTranscript() == null || bookmark.getKarakeepId() == null) {
                processQuietly(bookmark);
            }
        }
    }

    static String transcribe(OkHttpClient client, String url, String apiKey, File clip) throws IOException {
        RequestBody body = new MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("model", OPENAI_MODEL)
                .addFormDataPart("file", clip.getName(),
                        RequestBody.create(clip, MediaType.parse(getMimeType(clip.getName()))))
                .build();
        Request request = new Request.Builder()
                .url(url)
                .header("Authorization", "Bearer " + apiKey)
                .post(body)
                .build();
        String text = readJson(client, request, "OpenAI").optString("text", "").trim();
        if (text.isEmpty()) {
            throw new IOException("OpenAI returned no text");
        }
        return text;
    }

    static String saveToKarakeep(OkHttpClient client, String baseUrl, String apiKey,
                                 String title, String text) throws IOException {
        JSONObject json = new JSONObject();
        try {
            json.put("type", "text");
            json.put("title", title);
            json.put("text", text);
        } catch (JSONException e) {
            throw new IOException(e);
        }
        Request request = new Request.Builder()
                .url(getKarakeepBookmarksUrl(baseUrl))
                .header("Authorization", "Bearer " + apiKey)
                .post(RequestBody.create(json.toString(), MediaType.parse("application/json")))
                .build();
        String id = readJson(client, request, "Karakeep").optString("id", "");
        if (id.isEmpty()) {
            throw new IOException("Karakeep returned no bookmark id");
        }
        return id;
    }

    static String getKarakeepBookmarksUrl(String baseUrl) {
        return getKarakeepBaseUrl(baseUrl) + "/api/v1/bookmarks";
    }

    private static String getKarakeepBaseUrl(String baseUrl) {
        String url = baseUrl.trim();
        while (url.endsWith("/")) {
            url = url.substring(0, url.length() - 1);
        }
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            url = "https://" + url;
        }
        return url;
    }

    static String getKarakeepTitle(Bookmark bookmark) {
        return bookmark.getFeedTitle() + " – " + bookmark.getEpisodeTitle()
                + " @ " + BookmarksExporter.formatPosition(bookmark.getPosition());
    }

    static String getKarakeepText(Bookmark bookmark) {
        if (bookmark.getNote() == null || bookmark.getNote().isEmpty()) {
            return bookmark.getTranscript();
        }
        return bookmark.getNote() + "\n\n---\n\n" + bookmark.getTranscript();
    }

    static String getMimeType(String fileName) {
        if (fileName.endsWith(".mp3")) {
            return "audio/mpeg";
        } else if (fileName.endsWith(".m4a")) {
            return "audio/mp4";
        }
        return "audio/webm";
    }

    private static JSONObject readJson(OkHttpClient client, Request request, String service) throws IOException {
        try (Response response = client.newCall(request).execute()) {
            String body = response.body().string();
            if (!response.isSuccessful()) {
                String detail = body.length() > MAX_ERROR_LENGTH ? body.substring(0, MAX_ERROR_LENGTH) : body;
                throw new IOException(service + " returned HTTP " + response.code() + ": " + detail);
            }
            return new JSONObject(body);
        } catch (JSONException e) {
            throw new IOException(service + " returned invalid JSON", e);
        }
    }

    private static OkHttpClient getClient() {
        return AntennapodHttpClient.getHttpClient().newBuilder()
                .readTimeout(2, TimeUnit.MINUTES)
                .writeTimeout(2, TimeUnit.MINUTES)
                .build();
    }

    private static void saveBookmark(Bookmark bookmark) throws IOException {
        try {
            DBWriter.setBookmark(bookmark).get();
        } catch (ExecutionException | InterruptedException e) {
            throw new IOException(e);
        }
    }
}
