package de.danoeh.antennapod.storage.importexport.bookmarks;

import de.danoeh.antennapod.model.feed.Bookmark;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;
import org.json.JSONObject;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

@RunWith(RobolectricTestRunner.class)
public class BookmarkTranscriberTest {
    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    private Request lastRequest;
    private String lastBody;

    private OkHttpClient clientResponding(int code, String body) {
        return new OkHttpClient.Builder().addInterceptor(chain -> {
            lastRequest = chain.request();
            Buffer buffer = new Buffer();
            lastRequest.body().writeTo(buffer);
            lastBody = buffer.readUtf8();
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
    public void testTranscribe() throws Exception {
        File clip = folder.newFile("bookmark_1.mp3");
        try (FileOutputStream out = new FileOutputStream(clip)) {
            out.write(new byte[] {1, 2, 3});
        }
        OkHttpClient client = clientResponding(200, "{\"text\": \" Hello from the clip. \"}");

        String text = BookmarkTranscriber.transcribe(client, BookmarkTranscriber.OPENAI_TRANSCRIPTION_URL,
                "sk-test", clip);

        assertEquals("Hello from the clip.", text);
        assertEquals(BookmarkTranscriber.OPENAI_TRANSCRIPTION_URL, lastRequest.url().toString());
        assertEquals("Bearer sk-test", lastRequest.header("Authorization"));
        assertTrue(lastBody.contains("name=\"model\""));
        assertTrue(lastBody.contains(BookmarkTranscriber.OPENAI_MODEL));
        assertTrue(lastBody.contains("filename=\"bookmark_1.mp3\""));
        assertTrue(lastBody.contains("Content-Type: audio/mpeg"));
    }

    @Test
    public void testTranscribeErrorHasStatusAndMessage() throws Exception {
        File clip = folder.newFile("bookmark_1.m4a");
        OkHttpClient client = clientResponding(401, "{\"error\": {\"message\": \"Incorrect API key\"}}");
        try {
            BookmarkTranscriber.transcribe(client, BookmarkTranscriber.OPENAI_TRANSCRIPTION_URL, "wrong", clip);
            fail("Expected IOException");
        } catch (IOException e) {
            assertTrue(e.getMessage().startsWith("OpenAI returned HTTP 401"));
            assertTrue(e.getMessage().contains("Incorrect API key"));
        }
    }

    @Test(expected = IOException.class)
    public void testTranscribeWithoutText() throws Exception {
        File clip = folder.newFile("bookmark_1.webm");
        BookmarkTranscriber.transcribe(clientResponding(200, "{\"text\": \"\"}"),
                BookmarkTranscriber.OPENAI_TRANSCRIPTION_URL, "sk-test", clip);
    }

    @Test
    public void testSaveToKarakeep() throws Exception {
        OkHttpClient client = clientResponding(201, "{\"id\": \"bm_42\", \"type\": \"text\"}");

        String id = BookmarkTranscriber.saveToKarakeep(client, "https://kk.example.com/", "kk-test",
                "Podcast – Episode @ 0:12:34", "note\n\n---\n\ntranscript");

        assertEquals("bm_42", id);
        assertEquals("https://kk.example.com/api/v1/bookmarks", lastRequest.url().toString());
        assertEquals("Bearer kk-test", lastRequest.header("Authorization"));
        JSONObject json = new JSONObject(lastBody);
        assertEquals("text", json.getString("type"));
        assertEquals("Podcast – Episode @ 0:12:34", json.getString("title"));
        assertEquals("note\n\n---\n\ntranscript", json.getString("text"));
    }

    @Test(expected = IOException.class)
    public void testSaveToKarakeepWithoutId() throws Exception {
        BookmarkTranscriber.saveToKarakeep(clientResponding(200, "{}"), "https://kk.example.com",
                "kk-test", "title", "text");
    }

    @Test
    public void testKarakeepBookmarksUrl() {
        assertEquals("https://kk.example.com/api/v1/bookmarks",
                BookmarkTranscriber.getKarakeepBookmarksUrl("https://kk.example.com/"));
        assertEquals("https://kk.example.com/api/v1/bookmarks",
                BookmarkTranscriber.getKarakeepBookmarksUrl(" kk.example.com "));
        assertEquals("http://10.0.0.2:3000/api/v1/bookmarks",
                BookmarkTranscriber.getKarakeepBookmarksUrl("http://10.0.0.2:3000"));
    }

    @Test
    public void testKarakeepWebUrl() {
        assertEquals("https://kk.example.com/dashboard/preview/abc123",
                BookmarkTranscriber.getKarakeepWebUrl("kk.example.com/", "abc123"));
        assertEquals("http://10.0.0.2:3000/dashboard/preview/abc123",
                BookmarkTranscriber.getKarakeepWebUrl("http://10.0.0.2:3000", "abc123"));
    }

    @Test
    public void testKarakeepTitleAndText() {
        Bookmark bookmark = Bookmark.atPosition(1, "Podcast", "Episode", 754_000, 0, 30, 30, "my note", 1);
        bookmark.setTranscript("the words");
        assertEquals("Podcast – Episode @ 0:12:34", BookmarkTranscriber.getKarakeepTitle(bookmark));
        assertEquals("my note\n\n---\n\nthe words", BookmarkTranscriber.getKarakeepText(bookmark));
        bookmark.setNote("");
        assertEquals("the words", BookmarkTranscriber.getKarakeepText(bookmark));
    }
}
