package de.danoeh.antennapod.storage.importexport.bookmarks;

import android.content.Context;
import android.util.Log;
import androidx.annotation.Nullable;
import androidx.annotation.WorkerThread;
import de.danoeh.antennapod.model.feed.Bookmark;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.feed.FeedMedia;
import de.danoeh.antennapod.storage.database.DBReader;
import de.danoeh.antennapod.storage.database.DBWriter;
import de.danoeh.antennapod.storage.importexport.R;
import de.danoeh.antennapod.storage.preferences.UserPreferences;

import java.io.IOException;
import java.util.concurrent.ExecutionException;

public final class BookmarkCreator {
    private static final String TAG = "BookmarkCreator";

    private BookmarkCreator() {
    }

    @WorkerThread
    public static String create(Context context, FeedMedia media, long position, @Nullable String note)
            throws ExecutionException, InterruptedException {
        Bookmark bookmark = Bookmark.atPosition(media.getItemId(), media.getFeedTitle(), media.getEpisodeTitle(),
                position, media.getDuration(), UserPreferences.getBookmarkClipBeforeSecs(),
                UserPreferences.getBookmarkClipAfterSecs(), note == null ? "" : note, System.currentTimeMillis());
        DBWriter.setBookmark(bookmark).get();
        if (!BookmarkClipCreator.createClip(bookmark, media)) {
            return context.getString(media.isDownloaded()
                    ? R.string.bookmark_saved_clip_failed : R.string.bookmark_saved_clip_later);
        }
        try {
            BookmarkTranscriber.process(bookmark);
        } catch (IOException e) {
            Log.e(TAG, Log.getStackTraceString(e));
            return context.getString(R.string.bookmark_transcription_failed, e.getMessage());
        }
        if (bookmark.getKarakeepId() != null) {
            return context.getString(R.string.bookmark_saved_to_karakeep);
        } else if (bookmark.getTranscript() != null) {
            return context.getString(R.string.bookmark_saved_with_transcript);
        }
        return context.getString(R.string.bookmark_saved);
    }

    @WorkerThread
    public static boolean retry(Bookmark bookmark) throws IOException {
        if (!bookmark.hasClip()) {
            FeedItem item = DBReader.getFeedItem(bookmark.getFeedItemId());
            if (!BookmarkClipCreator.createClip(bookmark, item != null ? item.getMedia() : null)) {
                return false;
            }
        }
        BookmarkTranscriber.process(bookmark);
        return true;
    }
}
