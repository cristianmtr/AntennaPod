package de.danoeh.antennapod.storage.importexport.bookmarks;

import android.util.Log;
import androidx.annotation.Nullable;
import androidx.annotation.WorkerThread;
import de.danoeh.antennapod.model.feed.Bookmark;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.feed.FeedMedia;
import de.danoeh.antennapod.storage.database.DBReader;
import de.danoeh.antennapod.storage.database.DBWriter;
import de.danoeh.antennapod.storage.preferences.UserPreferences;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.ExecutionException;

public final class BookmarkClipCreator {
    private static final String TAG = "BookmarkClipCreator";
    public static final String CLIP_FOLDER = "bookmarks/";

    private BookmarkClipCreator() {
    }

    @WorkerThread
    public static boolean createClip(Bookmark bookmark, @Nullable FeedMedia media) {
        if (bookmark.hasClip()) {
            return true;
        }
        if (media == null || !media.isDownloaded() || media.getLocalFileUrl() == null
                || !new File(media.getLocalFileUrl()).exists()) {
            return false;
        }
        File clipFolder = UserPreferences.getDataFolder(CLIP_FOLDER);
        if (clipFolder == null) {
            Log.e(TAG, "No folder for bookmark clips");
            return false;
        }
        try {
            File clip = AudioClipExtractor.extract(media.getLocalFileUrl(), clipFolder,
                    "bookmark_" + bookmark.getId(), bookmark.getClipStart(), bookmark.getClipEnd());
            bookmark.setClipFile(clip.getAbsolutePath());
            DBWriter.setBookmark(bookmark).get();
            return true;
        } catch (IOException | ExecutionException | InterruptedException e) {
            Log.e(TAG, "Could not create clip of bookmark " + bookmark.getId(), e);
            return false;
        }
    }

    @WorkerThread
    public static void createMissingClips(long feedItemId) {
        List<Bookmark> bookmarks = DBReader.getBookmarksOfFeedItem(feedItemId);
        if (bookmarks.isEmpty()) {
            return;
        }
        FeedItem item = DBReader.getFeedItem(feedItemId);
        FeedMedia media = item != null ? item.getMedia() : null;
        for (Bookmark bookmark : bookmarks) {
            if (createClip(bookmark, media)) {
                BookmarkTranscriber.processQuietly(bookmark);
            }
        }
    }

    @WorkerThread
    public static void createAllMissingClips() {
        for (Bookmark bookmark : DBReader.getBookmarks()) {
            if (!bookmark.hasClip()) {
                FeedItem item = DBReader.getFeedItem(bookmark.getFeedItemId());
                createClip(bookmark, item != null ? item.getMedia() : null);
            }
        }
    }
}
