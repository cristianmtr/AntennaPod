package de.danoeh.antennapod.ui.screen;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;
import android.util.Log;
import androidx.annotation.Nullable;
import androidx.annotation.WorkerThread;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import de.danoeh.antennapod.R;
import de.danoeh.antennapod.model.feed.Feed;
import de.danoeh.antennapod.model.feed.FeedItemFilter;
import de.danoeh.antennapod.model.feed.FeedPreferences;
import de.danoeh.antennapod.storage.database.DBReader;
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.schedulers.Schedulers;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

public final class TagFilter {
    private static final String TAG = "TagFilter";
    private static final String PREF_NAME = "PrefTagFilter";
    public static final String SCREEN_QUEUE = "queue";
    public static final String SCREEN_INBOX = "inbox";

    private TagFilter() {
    }

    public static Set<String> getSelectedTags(Context context, String screen) {
        return new TreeSet<>(getPrefs(context).getStringSet(screen, Collections.emptySet()));
    }

    public static boolean isActive(Context context, String screen) {
        return !getSelectedTags(context, screen).isEmpty();
    }

    @Nullable
    public static String getSubtitle(Context context, String screen) {
        Set<String> tags = getSelectedTags(context, screen);
        return tags.isEmpty() ? null : context.getString(R.string.tag_filter_subtitle, TextUtils.join(", ", tags));
    }

    @WorkerThread
    public static FeedItemFilter apply(Context context, String screen, FeedItemFilter filter) {
        Set<String> tags = getSelectedTags(context, screen);
        if (tags.isEmpty()) {
            return filter;
        }
        return filter.withFeedIds(getFeedIdsWithAnyTag(DBReader.getFeedList(), tags));
    }

    static Set<Long> getFeedIdsWithAnyTag(List<Feed> feeds, Set<String> tags) {
        Set<Long> feedIds = new HashSet<>();
        for (Feed feed : feeds) {
            if (feed.getPreferences() != null && !Collections.disjoint(feed.getPreferences().getTags(), tags)) {
                feedIds.add(feed.getId());
            }
        }
        return feedIds;
    }

    public static void showDialog(Context context, String screen, Runnable onChanged) {
        Single.fromCallable(() -> {
            Set<String> allTags = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
            for (Feed feed : DBReader.getFeedList()) {
                if (feed.getState() == Feed.STATE_SUBSCRIBED && feed.getPreferences() != null) {
                    allTags.addAll(feed.getPreferences().getTags());
                }
            }
            allTags.remove(FeedPreferences.TAG_ROOT);
            allTags.remove(FeedPreferences.TAG_UNTAGGED);
            return new ArrayList<>(allTags);
        })
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(allTags -> showDialog(context, screen, allTags, onChanged),
                        error -> Log.e(TAG, Log.getStackTraceString(error)));
    }

    private static void showDialog(Context context, String screen, List<String> allTags, Runnable onChanged) {
        if (allTags.isEmpty()) {
            new MaterialAlertDialogBuilder(context)
                    .setTitle(R.string.tag_filter_label)
                    .setMessage(R.string.tag_filter_no_tags)
                    .setPositiveButton(android.R.string.ok, null)
                    .show();
            return;
        }
        Set<String> selected = getSelectedTags(context, screen);
        boolean[] checked = new boolean[allTags.size()];
        for (int i = 0; i < allTags.size(); i++) {
            checked[i] = selected.contains(allTags.get(i));
        }
        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.tag_filter_label)
                .setMultiChoiceItems(allTags.toArray(new String[0]), checked,
                        (dialog, which, isChecked) -> checked[which] = isChecked)
                .setPositiveButton(R.string.confirm_label, (dialog, which) -> {
                    Set<String> newSelection = new HashSet<>();
                    for (int i = 0; i < allTags.size(); i++) {
                        if (checked[i]) {
                            newSelection.add(allTags.get(i));
                        }
                    }
                    save(context, screen, newSelection);
                    onChanged.run();
                })
                .setNeutralButton(R.string.tag_filter_show_all, (dialog, which) -> {
                    save(context, screen, Collections.emptySet());
                    onChanged.run();
                })
                .setNegativeButton(R.string.cancel_label, null)
                .show();
    }

    private static void save(Context context, String screen, Set<String> tags) {
        getPrefs(context).edit().putStringSet(screen, new HashSet<>(tags)).apply();
    }

    private static SharedPreferences getPrefs(Context context) {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }
}
