package de.danoeh.antennapod.net.sync.service;

import android.content.Context;
import android.content.SharedPreferences;

import de.danoeh.antennapod.net.sync.serviceinterface.EpisodeAction;
import androidx.annotation.Nullable;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

import de.danoeh.antennapod.storage.preferences.SynchronizationSettings;

public class SynchronizationQueueStorage {

    private static final String NAME = "synchronization";
    private static final String QUEUED_EPISODE_ACTIONS = "sync_queued_episode_actions";
    private static final String QUEUED_FEEDS_REMOVED = "sync_removed";
    private static final String QUEUED_FEEDS_ADDED = "sync_added";
    private static final String LOCAL_QUEUE_CHANGED_AT = "sync_local_queue_changed_at";
    private static final String QUEUE_SNAPSHOT = "sync_queue_snapshot";
    private static final String QUEUE_SNAPSHOT_TIMESTAMP = "sync_queue_snapshot_timestamp";
    private static final String TAG_SNAPSHOT = "sync_tag_snapshot";
    private static final String WEB_HISTORY_SINCE = "sync_web_history_since";
    private static final String BOOKMARKS_SINCE = "sync_bookmarks_since";
    private static final String DELETED_BOOKMARKS = "sync_deleted_bookmarks";
    private final SharedPreferences sharedPreferences;

    public SynchronizationQueueStorage(Context context) {
        this.sharedPreferences = context.getSharedPreferences(NAME, Context.MODE_PRIVATE);
    }

    public ArrayList<EpisodeAction> getQueuedEpisodeActions() {
        ArrayList<EpisodeAction> actions = new ArrayList<>();
        try {
            String json = getSharedPreferences()
                    .getString(QUEUED_EPISODE_ACTIONS, "[]");
            JSONArray queue = new JSONArray(json);
            for (int i = 0; i < queue.length(); i++) {
                actions.add(EpisodeAction.readFromJsonObject(queue.getJSONObject(i)));
            }
        } catch (JSONException e) {
            e.printStackTrace();
        }
        return actions;
    }

    public ArrayList<String> getQueuedRemovedFeeds() {
        ArrayList<String> removedFeedUrls = new ArrayList<>();
        try {
            String json = getSharedPreferences()
                    .getString(QUEUED_FEEDS_REMOVED, "[]");
            JSONArray queue = new JSONArray(json);
            for (int i = 0; i < queue.length(); i++) {
                removedFeedUrls.add(queue.getString(i));
            }
        } catch (JSONException e) {
            e.printStackTrace();
        }
        return removedFeedUrls;

    }

    public ArrayList<String> getQueuedAddedFeeds() {
        ArrayList<String> addedFeedUrls = new ArrayList<>();
        try {
            String json = getSharedPreferences()
                    .getString(QUEUED_FEEDS_ADDED, "[]");
            JSONArray queue = new JSONArray(json);
            for (int i = 0; i < queue.length(); i++) {
                addedFeedUrls.add(queue.getString(i));
            }
        } catch (JSONException e) {
            e.printStackTrace();
        }
        return addedFeedUrls;
    }

    public void clearEpisodeActionQueue() {
        getSharedPreferences().edit()
                .putString(QUEUED_EPISODE_ACTIONS, "[]").apply();

    }

    public void clearFeedQueues() {
        getSharedPreferences().edit()
                .putString(QUEUED_FEEDS_ADDED, "[]")
                .putString(QUEUED_FEEDS_REMOVED, "[]")
                .apply();
    }

    protected void clearQueue() {
        SynchronizationSettings.resetTimestamps();
        getSharedPreferences().edit()
                .putString(QUEUED_EPISODE_ACTIONS, "[]")
                .putString(QUEUED_FEEDS_ADDED, "[]")
                .putString(QUEUED_FEEDS_REMOVED, "[]")
                .remove(QUEUE_SNAPSHOT)
                .remove(QUEUE_SNAPSHOT_TIMESTAMP)
                .remove(TAG_SNAPSHOT)
                .remove(WEB_HISTORY_SINCE)
                .remove(BOOKMARKS_SINCE)
                .remove(DELETED_BOOKMARKS)
                .apply();

    }

    public long getWebHistorySince() {
        return sharedPreferences.getLong(WEB_HISTORY_SINCE, 0);
    }

    public void setWebHistorySince(long timestamp) {
        sharedPreferences.edit().putLong(WEB_HISTORY_SINCE, timestamp).apply();
    }

    public long getBookmarksSince() {
        return sharedPreferences.getLong(BOOKMARKS_SINCE, 0);
    }

    public void setBookmarksSince(long timestamp) {
        sharedPreferences.edit().putLong(BOOKMARKS_SINCE, timestamp).apply();
    }

    public List<String> getDeletedBookmarks() {
        List<String> uids = new ArrayList<>();
        try {
            JSONArray array = new JSONArray(sharedPreferences.getString(DELETED_BOOKMARKS, "[]"));
            for (int i = 0; i < array.length(); i++) {
                uids.add(array.getString(i));
            }
        } catch (JSONException e) {
            return new ArrayList<>();
        }
        return uids;
    }

    public void enqueueBookmarkDeleted(String uid) {
        List<String> uids = getDeletedBookmarks();
        if (!uids.contains(uid)) {
            uids.add(uid);
        }
        sharedPreferences.edit().putString(DELETED_BOOKMARKS, new JSONArray(uids).toString()).apply();
    }

    public void removeDeletedBookmarks(List<String> sent) {
        List<String> uids = getDeletedBookmarks();
        uids.removeAll(sent);
        sharedPreferences.edit().putString(DELETED_BOOKMARKS, new JSONArray(uids).toString()).apply();
    }

    public long getLocalQueueChangedAt() {
        return sharedPreferences.getLong(LOCAL_QUEUE_CHANGED_AT, 0);
    }

    public void setLocalQueueChangedAt(long timestamp) {
        sharedPreferences.edit().putLong(LOCAL_QUEUE_CHANGED_AT, timestamp).apply();
    }

    @Nullable
    public List<String> getQueueSnapshot() {
        String json = sharedPreferences.getString(QUEUE_SNAPSHOT, null);
        if (json == null) {
            return null;
        }
        List<String> episodes = new ArrayList<>();
        try {
            JSONArray array = new JSONArray(json);
            for (int i = 0; i < array.length(); i++) {
                episodes.add(array.getString(i));
            }
        } catch (JSONException e) {
            return null;
        }
        return episodes;
    }

    public long getQueueSnapshotTimestamp() {
        return sharedPreferences.getLong(QUEUE_SNAPSHOT_TIMESTAMP, 0);
    }

    public void setQueueSnapshot(List<String> episodes, long remoteTimestamp) {
        sharedPreferences.edit()
                .putString(QUEUE_SNAPSHOT, new JSONArray(episodes).toString())
                .putLong(QUEUE_SNAPSHOT_TIMESTAMP, remoteTimestamp)
                .apply();
    }

    @Nullable
    public Map<String, Set<String>> getTagSnapshot() {
        String json = sharedPreferences.getString(TAG_SNAPSHOT, null);
        if (json == null) {
            return null;
        }
        try {
            return AntennaPodderSync.readTagMap(new JSONObject(json));
        } catch (JSONException e) {
            return null;
        }
    }

    public void setTagSnapshot(Map<String, Set<String>> tags) {
        sharedPreferences.edit()
                .putString(TAG_SNAPSHOT, AntennaPodderSync.writeTagMap(tags).toString())
                .apply();
    }

    protected void enqueueFeedAdded(String downloadUrl) {
        SharedPreferences sharedPreferences = getSharedPreferences();
        try {
            JSONArray addedQueue = new JSONArray(sharedPreferences.getString(QUEUED_FEEDS_ADDED, "[]"));
            addedQueue.put(downloadUrl);
            JSONArray removedQueue = new JSONArray(sharedPreferences.getString(QUEUED_FEEDS_REMOVED, "[]"));
            removedQueue.remove(indexOf(downloadUrl, removedQueue));
            sharedPreferences.edit()
                    .putString(QUEUED_FEEDS_ADDED, addedQueue.toString())
                    .putString(QUEUED_FEEDS_REMOVED, removedQueue.toString())
                    .apply();

        } catch (JSONException jsonException) {
            jsonException.printStackTrace();
        }
    }

    /** Remove feed entries that conflict with the given list of current local subscriptions.
     * <>
     * This is only relevant for old clients that have legacy data. In newer versions, `enqueueFeedAdded`
     * and `enqueueFeedAdded` already take care of removing conflicting entries.
     * */
    protected void removeLegacyConflictingFeedEntries(Collection<String> currentLocalSubscriptions) {
        List<String> removedQueue = this.getQueuedRemovedFeeds();
        List<String> addedQueue = this.getQueuedAddedFeeds();
        removedQueue.removeAll(currentLocalSubscriptions);
        addedQueue.removeAll(removedQueue);
        sharedPreferences.edit()
                .putString(QUEUED_FEEDS_ADDED, addedQueue.toString())
                .putString(QUEUED_FEEDS_REMOVED, removedQueue.toString())
                .apply();
    }

    protected void enqueueFeedRemoved(String downloadUrl) {
        SharedPreferences sharedPreferences = getSharedPreferences();
        try {
            JSONArray removedQueue = new JSONArray(sharedPreferences.getString(QUEUED_FEEDS_REMOVED, "[]"));
            removedQueue.put(downloadUrl);
            JSONArray addedQueue = new JSONArray(sharedPreferences.getString(QUEUED_FEEDS_ADDED, "[]"));
            addedQueue.remove(indexOf(downloadUrl, addedQueue));
            sharedPreferences.edit()
                    .putString(QUEUED_FEEDS_ADDED, addedQueue.toString())
                    .putString(QUEUED_FEEDS_REMOVED, removedQueue.toString())
                    .apply();
        } catch (JSONException jsonException) {
            jsonException.printStackTrace();
        }
    }

    private int indexOf(String string, JSONArray array) {
        try {
            for (int i = 0; i < array.length(); i++) {
                if (array.getString(i).equals(string)) {
                    return i;
                }
            }
        } catch (JSONException jsonException) {
            jsonException.printStackTrace();
        }
        return -1;
    }

    protected void enqueueEpisodeAction(EpisodeAction action) {
        SharedPreferences sharedPreferences = getSharedPreferences();
        String json = sharedPreferences.getString(QUEUED_EPISODE_ACTIONS, "[]");
        try {
            JSONArray queue = new JSONArray(json);
            queue.put(action.writeToJsonObject());
            sharedPreferences.edit().putString(
                    QUEUED_EPISODE_ACTIONS, queue.toString()
            ).apply();
        } catch (JSONException jsonException) {
            jsonException.printStackTrace();
        }
    }

    private SharedPreferences getSharedPreferences() {
        return sharedPreferences;
    }
}
