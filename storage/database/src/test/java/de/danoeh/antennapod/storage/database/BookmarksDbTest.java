package de.danoeh.antennapod.storage.database;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import androidx.test.platform.app.InstrumentationRegistry;
import de.danoeh.antennapod.model.feed.Bookmark;
import de.danoeh.antennapod.storage.preferences.UserPreferences;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.io.File;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
public class BookmarksDbTest {
    private Context context;

    @Before
    public void setUp() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        UserPreferences.init(context);
        PodDBAdapter.init(context);
        PodDBAdapter.deleteDatabase();
        PodDBAdapter adapter = PodDBAdapter.getInstance();
        adapter.open();
        adapter.close();
    }

    @After
    public void tearDown() {
        PodDBAdapter.tearDownTests();
        DBWriter.tearDownTests();
    }

    @Test
    public void testUidIsKept() throws Exception {
        Bookmark created = Bookmark.atPosition(7, "Podcast", "Episode A", 60_000, 0, 30, 30, "", 1000);
        Bookmark synced = new Bookmark(0, 7, "Podcast", "Episode B", 1000, "", 2000, 0, 31_000, null, null, null);
        synced.setUid("web-uid");
        Bookmark withoutUid = new Bookmark(0, 7, "Podcast", "Episode C", 1000, "", 3000, 0, 31_000, null, null, null);
        DBWriter.setBookmark(created).get();
        DBWriter.setBookmark(synced).get();
        DBWriter.setBookmark(withoutUid).get();

        List<Bookmark> bookmarks = DBReader.getBookmarks();
        assertEquals(withoutUid.getUid(), bookmarks.get(0).getUid());
        assertNotEquals(null, bookmarks.get(0).getUid());
        assertEquals("web-uid", bookmarks.get(1).getUid());
        assertEquals(created.getUid(), bookmarks.get(2).getUid());
        assertNotEquals(created.getUid(), withoutUid.getUid());
    }

    @Test
    public void testSaveAndLoadNewestFirst() throws Exception {
        Bookmark older = Bookmark.atPosition(7, "Podcast", "Episode A", 60_000, 0, 30, 30, "first", 1000);
        Bookmark newer = Bookmark.atPosition(8, "Podcast", "Episode B", 5_000, 0, 30, 30, "second", 2000);
        DBWriter.setBookmark(older).get();
        DBWriter.setBookmark(newer).get();
        assertNotEquals(0, older.getId());

        List<Bookmark> bookmarks = DBReader.getBookmarks();
        assertEquals(2, bookmarks.size());
        assertEquals("second", bookmarks.get(0).getNote());
        Bookmark loaded = bookmarks.get(1);
        assertEquals(older.getId(), loaded.getId());
        assertEquals(7, loaded.getFeedItemId());
        assertEquals("Podcast", loaded.getFeedTitle());
        assertEquals("Episode A", loaded.getEpisodeTitle());
        assertEquals(60_000, loaded.getPosition());
        assertEquals(30_000, loaded.getClipStart());
        assertEquals(90_000, loaded.getClipEnd());
        assertFalse(loaded.hasClip());
    }

    @Test
    public void testBookmarksOfFeedItemSortedByPosition() throws Exception {
        DBWriter.setBookmark(Bookmark.atPosition(7, "P", "E", 50_000, 0, 30, 30, "later", 1)).get();
        DBWriter.setBookmark(Bookmark.atPosition(7, "P", "E", 10_000, 0, 30, 30, "earlier", 2)).get();
        DBWriter.setBookmark(Bookmark.atPosition(9, "P", "Other", 1_000, 0, 30, 30, "other", 3)).get();

        List<Bookmark> bookmarks = DBReader.getBookmarksOfFeedItem(7);
        assertEquals(2, bookmarks.size());
        assertEquals("earlier", bookmarks.get(0).getNote());
        assertEquals("later", bookmarks.get(1).getNote());
    }

    @Test
    public void testUpdate() throws Exception {
        Bookmark bookmark = Bookmark.atPosition(7, "P", "E", 10_000, 0, 30, 30, "old", 1);
        DBWriter.setBookmark(bookmark).get();
        bookmark.setNote("new");
        bookmark.setClipFile("/clips/bookmark_1.mp3");
        DBWriter.setBookmark(bookmark).get();

        List<Bookmark> bookmarks = DBReader.getBookmarks();
        assertEquals(1, bookmarks.size());
        assertEquals("new", bookmarks.get(0).getNote());
        assertEquals("/clips/bookmark_1.mp3", bookmarks.get(0).getClipFile());
    }

    @Test
    public void testTranscriptAndKarakeepId() throws Exception {
        Bookmark bookmark = Bookmark.atPosition(7, "P", "E", 10_000, 0, 30, 30, "note", 1);
        DBWriter.setBookmark(bookmark).get();
        assertNull(DBReader.getBookmarks().get(0).getTranscript());
        bookmark.setTranscript("Hello world");
        bookmark.setKarakeepId("abc123");
        DBWriter.setBookmark(bookmark).get();

        Bookmark loaded = DBReader.getBookmarks().get(0);
        assertEquals("Hello world", loaded.getTranscript());
        assertEquals("abc123", loaded.getKarakeepId());
    }

    @Test
    public void testUpgradeAddsTranscriptColumns() {
        SQLiteDatabase db = SQLiteDatabase.create(null);
        db.execSQL("CREATE TABLE Bookmarks (id INTEGER PRIMARY KEY AUTOINCREMENT, feeditem INTEGER,"
                + " feed_title TEXT, episode_title TEXT, position INTEGER, note TEXT, creation_date INTEGER,"
                + " clip_start INTEGER, clip_end INTEGER, clip_file TEXT)");
        db.execSQL("INSERT INTO Bookmarks (feeditem, note) VALUES (7, 'kept')");
        DBUpgrader.upgrade(db, 3110001, PodDBAdapter.VERSION);
        try (Cursor cursor = db.rawQuery("SELECT note, transcript, karakeep_id FROM Bookmarks", null)) {
            assertTrue(cursor.moveToNext());
            assertEquals("kept", cursor.getString(0));
            assertTrue(cursor.isNull(1));
            assertTrue(cursor.isNull(2));
        }
        db.close();
    }

    @Test
    public void testUpgradeCreatesBookmarksTable() {
        SQLiteDatabase db = SQLiteDatabase.create(null);
        DBUpgrader.upgrade(db, 3110000, PodDBAdapter.VERSION);
        try (Cursor cursor = db.rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name=?",
                new String[] {PodDBAdapter.TABLE_NAME_BOOKMARKS})) {
            assertEquals(1, cursor.getCount());
        }
        db.close();
    }

    @Test
    public void testDeleteRemovesClipFile() throws Exception {
        File clip = File.createTempFile("bookmark", ".mp3");
        Bookmark bookmark = Bookmark.atPosition(7, "P", "E", 10_000, 0, 30, 30, "note", 1);
        bookmark.setClipFile(clip.getAbsolutePath());
        DBWriter.setBookmark(bookmark).get();

        DBWriter.deleteBookmark(bookmark).get();
        assertTrue(DBReader.getBookmarks().isEmpty());
        assertFalse(clip.exists());
    }
}
