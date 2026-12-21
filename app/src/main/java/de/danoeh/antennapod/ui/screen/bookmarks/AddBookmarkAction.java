package de.danoeh.antennapod.ui.screen.bookmarks;

import android.content.Context;
import android.util.Log;
import de.danoeh.antennapod.R;
import de.danoeh.antennapod.event.MessageEvent;
import de.danoeh.antennapod.model.feed.Bookmark;
import de.danoeh.antennapod.model.feed.FeedMedia;
import de.danoeh.antennapod.playback.service.PlaybackController;
import de.danoeh.antennapod.storage.database.DBWriter;
import de.danoeh.antennapod.storage.importexport.bookmarks.BookmarkClipCreator;
import de.danoeh.antennapod.storage.importexport.bookmarks.BookmarkTranscriber;
import de.danoeh.antennapod.storage.preferences.UserPreferences;
import de.danoeh.antennapod.ui.common.Converter;
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.schedulers.Schedulers;
import org.greenrobot.eventbus.EventBus;

import java.io.IOException;

public final class AddBookmarkAction {
    private static final String TAG = "AddBookmarkAction";

    private AddBookmarkAction() {
    }

    public static void start(Context context, FeedMedia media) {
        PlaybackController.bindToMedia3Service(context, controller -> {
            long position = media.getPosition();
            if (controller.getCurrentMediaItem() != null
                    && ("" + media.getId()).equals(controller.getCurrentMediaItem().mediaId)) {
                position = controller.getCurrentPosition();
            }
            final long bookmarkPosition = position;
            String title = context.getString(R.string.add_bookmark_title,
                    Converter.getDurationStringLong((int) bookmarkPosition));
            BookmarkNoteDialog.show(context, title, "", note -> save(context, media, bookmarkPosition, note));
        });
    }

    private static void save(Context context, FeedMedia media, long position, String note) {
        Bookmark bookmark = Bookmark.atPosition(media.getItemId(), media.getFeedTitle(), media.getEpisodeTitle(),
                position, media.getDuration(), UserPreferences.getBookmarkClipBeforeSecs(),
                UserPreferences.getBookmarkClipAfterSecs(), note, System.currentTimeMillis());
        Single.fromCallable(() -> {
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
        })
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(message -> EventBus.getDefault().post(new MessageEvent(message)),
                        error -> Log.e(TAG, Log.getStackTraceString(error)));
    }
}
