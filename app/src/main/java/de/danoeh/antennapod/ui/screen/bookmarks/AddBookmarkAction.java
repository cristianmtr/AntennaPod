package de.danoeh.antennapod.ui.screen.bookmarks;

import android.content.Context;
import android.util.Log;
import de.danoeh.antennapod.R;
import de.danoeh.antennapod.event.MessageEvent;
import de.danoeh.antennapod.model.feed.FeedMedia;
import de.danoeh.antennapod.playback.service.PlaybackController;
import de.danoeh.antennapod.storage.importexport.bookmarks.BookmarkCreator;
import de.danoeh.antennapod.ui.common.Converter;
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.schedulers.Schedulers;
import org.greenrobot.eventbus.EventBus;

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
        Single.fromCallable(() -> BookmarkCreator.create(context, media, position, note))
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(message -> EventBus.getDefault().post(new MessageEvent(message)),
                        error -> Log.e(TAG, Log.getStackTraceString(error)));
    }
}
