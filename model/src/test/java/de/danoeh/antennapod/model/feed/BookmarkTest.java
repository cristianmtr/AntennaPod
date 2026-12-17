package de.danoeh.antennapod.model.feed;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;

public class BookmarkTest {
    @Test
    public void testClipAroundPosition() {
        Bookmark bookmark = Bookmark.atPosition(1, "Podcast", "Episode", 120_000, 600_000, 30, 30, "note", 5);
        assertEquals(90_000, bookmark.getClipStart());
        assertEquals(150_000, bookmark.getClipEnd());
        assertEquals(0, bookmark.getId());
        assertNull(bookmark.getClipFile());
        assertFalse(bookmark.hasClip());
    }

    @Test
    public void testClipStartsAtZero() {
        Bookmark bookmark = Bookmark.atPosition(1, "Podcast", "Episode", 10_000, 600_000, 30, 30, "", 5);
        assertEquals(0, bookmark.getClipStart());
        assertEquals(40_000, bookmark.getClipEnd());
    }

    @Test
    public void testClipEndsAtDuration() {
        Bookmark bookmark = Bookmark.atPosition(1, "Podcast", "Episode", 590_000, 600_000, 15, 30, "", 5);
        assertEquals(575_000, bookmark.getClipStart());
        assertEquals(600_000, bookmark.getClipEnd());
    }

    @Test
    public void testUnknownDurationKeepsClipEnd() {
        Bookmark bookmark = Bookmark.atPosition(1, "Podcast", "Episode", 590_000, 0, 0, 60, "", 5);
        assertEquals(590_000, bookmark.getClipStart());
        assertEquals(650_000, bookmark.getClipEnd());
    }
}
