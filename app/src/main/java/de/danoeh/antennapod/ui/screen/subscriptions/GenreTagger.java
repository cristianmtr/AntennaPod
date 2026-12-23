package de.danoeh.antennapod.ui.screen.subscriptions;

import android.content.Context;
import android.util.Log;
import androidx.annotation.WorkerThread;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import de.danoeh.antennapod.R;
import de.danoeh.antennapod.event.MessageEvent;
import de.danoeh.antennapod.model.feed.Feed;
import de.danoeh.antennapod.model.feed.FeedPreferences;
import de.danoeh.antennapod.net.discovery.PodcastIndexCategoryLoader;
import de.danoeh.antennapod.storage.database.DBReader;
import de.danoeh.antennapod.storage.database.DBWriter;
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.schedulers.Schedulers;
import org.greenrobot.eventbus.EventBus;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.ExecutionException;

public final class GenreTagger {
    private static final String TAG = "GenreTagger";

    private GenreTagger() {
    }

    public static void confirmAndTagAll(Context context) {
        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.genre_tags_add_all_label)
                .setMessage(context.getString(R.string.genre_tags_add_all_message,
                        PodcastIndexCategoryLoader.TOP_CATEGORY_COUNT))
                .setPositiveButton(R.string.confirm_label, (dialog, which) -> tagAll(context))
                .setNegativeButton(R.string.cancel_label, null)
                .show();
    }

    private static void tagAll(Context context) {
        Context appContext = context.getApplicationContext();
        EventBus.getDefault().post(new MessageEvent(appContext.getString(R.string.genre_tags_running)));
        Single.fromCallable(() -> {
            int tagged = 0;
            int failed = 0;
            int total = 0;
            for (Feed feed : DBReader.getFeedList()) {
                if (feed.getState() != Feed.STATE_SUBSCRIBED || feed.isLocalFeed() || feed.getPreferences() == null) {
                    continue;
                }
                total++;
                try {
                    if (addTopCategories(feed)) {
                        tagged++;
                    }
                } catch (IOException e) {
                    Log.e(TAG, "Could not load categories of " + feed.getDownloadUrl(), e);
                    failed++;
                }
            }
            String message = appContext.getString(R.string.genre_tags_result, tagged, total);
            if (failed > 0) {
                message += " " + appContext.getString(R.string.genre_tags_failed, failed);
            }
            return message;
        })
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(message -> EventBus.getDefault().post(new MessageEvent(message)),
                        error -> Log.e(TAG, Log.getStackTraceString(error)));
    }

    @WorkerThread
    private static boolean addTopCategories(Feed feed) throws IOException {
        List<String> categories = PodcastIndexCategoryLoader.loadCategories(feed.getDownloadUrl());
        FeedPreferences preferences = feed.getPreferences();
        List<String> newTags = PodcastIndexCategoryLoader.pickNewTopCategories(categories,
                preferences.getTags(), PodcastIndexCategoryLoader.TOP_CATEGORY_COUNT);
        if (newTags.isEmpty()) {
            return false;
        }
        preferences.getTags().addAll(newTags);
        try {
            DBWriter.setFeedPreferences(preferences).get();
        } catch (ExecutionException | InterruptedException e) {
            throw new IOException(e);
        }
        return true;
    }
}
