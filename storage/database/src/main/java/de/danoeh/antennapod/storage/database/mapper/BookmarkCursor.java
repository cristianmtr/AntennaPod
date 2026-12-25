package de.danoeh.antennapod.storage.database.mapper;

import android.database.Cursor;
import android.database.CursorWrapper;
import androidx.annotation.NonNull;
import de.danoeh.antennapod.model.feed.Bookmark;
import de.danoeh.antennapod.storage.database.PodDBAdapter;

public class BookmarkCursor extends CursorWrapper {
    private final int indexId;
    private final int indexFeedItem;
    private final int indexFeedTitle;
    private final int indexEpisodeTitle;
    private final int indexPosition;
    private final int indexNote;
    private final int indexCreationDate;
    private final int indexClipStart;
    private final int indexClipEnd;
    private final int indexClipFile;
    private final int indexTranscript;
    private final int indexKarakeepId;
    private final int indexUid;

    public BookmarkCursor(Cursor cursor) {
        super(cursor);
        indexId = cursor.getColumnIndexOrThrow(PodDBAdapter.KEY_ID);
        indexFeedItem = cursor.getColumnIndexOrThrow(PodDBAdapter.KEY_FEEDITEM);
        indexFeedTitle = cursor.getColumnIndexOrThrow(PodDBAdapter.KEY_FEED_TITLE);
        indexEpisodeTitle = cursor.getColumnIndexOrThrow(PodDBAdapter.KEY_EPISODE_TITLE);
        indexPosition = cursor.getColumnIndexOrThrow(PodDBAdapter.KEY_POSITION);
        indexNote = cursor.getColumnIndexOrThrow(PodDBAdapter.KEY_NOTE);
        indexCreationDate = cursor.getColumnIndexOrThrow(PodDBAdapter.KEY_CREATION_DATE);
        indexClipStart = cursor.getColumnIndexOrThrow(PodDBAdapter.KEY_CLIP_START);
        indexClipEnd = cursor.getColumnIndexOrThrow(PodDBAdapter.KEY_CLIP_END);
        indexClipFile = cursor.getColumnIndexOrThrow(PodDBAdapter.KEY_CLIP_FILE);
        indexTranscript = cursor.getColumnIndexOrThrow(PodDBAdapter.KEY_TRANSCRIPT);
        indexKarakeepId = cursor.getColumnIndexOrThrow(PodDBAdapter.KEY_KARAKEEP_ID);
        indexUid = cursor.getColumnIndexOrThrow(PodDBAdapter.KEY_UID);
    }

    @NonNull
    public Bookmark getBookmark() {
        Bookmark bookmark = new Bookmark(
                getLong(indexId),
                getLong(indexFeedItem),
                getString(indexFeedTitle),
                getString(indexEpisodeTitle),
                getLong(indexPosition),
                getString(indexNote),
                getLong(indexCreationDate),
                getLong(indexClipStart),
                getLong(indexClipEnd),
                getString(indexClipFile),
                getString(indexTranscript),
                getString(indexKarakeepId));
        bookmark.setUid(getString(indexUid));
        return bookmark;
    }
}
