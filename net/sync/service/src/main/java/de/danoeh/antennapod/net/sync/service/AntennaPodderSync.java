package de.danoeh.antennapod.net.sync.service;

import android.content.Context;
import android.util.Base64;
import android.util.Log;
import androidx.annotation.Nullable;
import de.danoeh.antennapod.model.feed.Bookmark;
import de.danoeh.antennapod.model.feed.Feed;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.feed.FeedItemFilter;
import de.danoeh.antennapod.model.feed.FeedMedia;
import de.danoeh.antennapod.model.feed.FeedPreferences;
import de.danoeh.antennapod.net.sync.HostnameParser;
import de.danoeh.antennapod.storage.database.DBReader;
import de.danoeh.antennapod.storage.database.DBWriter;
import de.danoeh.antennapod.storage.preferences.UserPreferences;
import okhttp3.Credentials;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import org.apache.commons.io.FileUtils;
import org.apache.commons.io.FilenameUtils;
import org.apache.commons.lang3.StringUtils;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ExecutionException;

public class AntennaPodderSync {
    private static final String TAG = "AntennaPodderSync";
    private static final String QUEUE_PATH = "/api/antennapodder/queue.json";
    private static final String TAGS_PATH = "/api/antennapodder/tags.json";
    private static final String INBOX_PATH = "/api/antennapodder/inbox.json";
    private static final String HISTORY_PATH = "/api/antennapodder/history.json";
    private static final String BOOKMARKS_PATH = "/api/antennapodder/bookmarks.json";
    private static final String BOOKMARK_CLIP_PATH = "/api/antennapodder/bookmark-clip";
    private static final String CLIP_FOLDER = "bookmarks/";

    private final Context context;
    private final OkHttpClient httpClient;
    private final HostnameParser hostname;
    private final String username;
    private final String password;
    private final SynchronizationQueueStorage storage;

    public AntennaPodderSync(Context context, OkHttpClient httpClient, String hostUrl,
                             String username, String password, SynchronizationQueueStorage storage) {
        this.context = context;
        this.httpClient = httpClient;
        this.hostname = new HostnameParser(hostUrl);
        this.username = username;
        this.password = password;
        this.storage = storage;
    }

    public void sync() throws IOException, JSONException, InterruptedException, ExecutionException {
        JSONObject remoteQueue = request("GET", QUEUE_PATH, null);
        if (remoteQueue == null) {
            Log.d(TAG, "Server has no queue sync, skipping queue and tags");
            return;
        }
        syncQueue(remoteQueue);
        syncWebHistory();
        JSONObject remoteInbox = request("GET", INBOX_PATH, null);
        if (remoteInbox != null) {
            syncInbox(remoteInbox);
        }
        JSONObject remoteTags = request("GET", TAGS_PATH, null);
        if (remoteTags != null) {
            syncTags(remoteTags);
        }
        syncBookmarks();
    }

    private void syncBookmarks() throws IOException, JSONException, InterruptedException, ExecutionException {
        long since = storage.getBookmarksSince();
        JSONObject remote = request("GET", BOOKMARKS_PATH + "?since=" + since, null);
        if (remote == null) {
            return;
        }
        Map<String, Bookmark> localByUid = new HashMap<>();
        for (Bookmark bookmark : DBReader.getBookmarks()) {
            localByUid.put(bookmark.getUid(), bookmark);
        }
        JSONArray remoteBookmarks = remote.optJSONArray("bookmarks");
        if (remoteBookmarks != null) {
            for (int i = 0; i < remoteBookmarks.length(); i++) {
                JSONObject entry = remoteBookmarks.getJSONObject(i);
                String uid = entry.optString("uid", "");
                Bookmark local = localByUid.get(uid);
                if (uid.isEmpty()) {
                    continue;
                } else if (entry.optBoolean("deleted", false)) {
                    if (local != null) {
                        DBWriter.deleteBookmark(local).get();
                        localByUid.remove(uid);
                    }
                } else if (local != null) {
                    updateBookmarkFromRemote(local, entry);
                }
            }
        }

        JSONArray items = new JSONArray();
        for (Bookmark bookmark : localByUid.values()) {
            items.put(bookmarkToJson(bookmark));
        }
        List<String> deleted = storage.getDeletedBookmarks();
        JSONObject body = new JSONObject();
        body.put("bookmarks", items);
        body.put("deleted", new JSONArray(deleted));
        JSONObject result = request("PUT", BOOKMARKS_PATH, body);
        storage.removeDeletedBookmarks(deleted);
        if (result != null) {
            JSONArray deletedOnServer = result.optJSONArray("deleted_on_server");
            if (deletedOnServer != null) {
                for (int i = 0; i < deletedOnServer.length(); i++) {
                    Bookmark bookmark = localByUid.remove(deletedOnServer.getString(i));
                    if (bookmark != null) {
                        DBWriter.deleteBookmark(bookmark).get();
                    }
                }
            }
            JSONArray missingOnPhone = result.optJSONArray("missing_on_phone");
            if (missingOnPhone != null) {
                for (int i = 0; i < missingOnPhone.length(); i++) {
                    JSONObject entry = missingOnPhone.getJSONObject(i);
                    if (entry.optBoolean("ready", true) && !localByUid.containsKey(entry.optString("uid", ""))) {
                        addBookmarkFromRemote(entry, localByUid);
                    }
                }
            }
            JSONArray missingClips = result.optJSONArray("missing_clips");
            if (missingClips != null) {
                for (int i = 0; i < missingClips.length(); i++) {
                    Bookmark bookmark = localByUid.get(missingClips.getString(i));
                    if (bookmark != null && bookmark.hasClip() && new File(bookmark.getClipFile()).exists()) {
                        uploadClip(bookmark);
                    }
                }
            }
        }
        storage.setBookmarksSince(remote.optLong("timestamp", since));
    }

    private void updateBookmarkFromRemote(Bookmark local, JSONObject entry)
            throws ExecutionException, InterruptedException {
        String note = entry.isNull("note") ? "" : entry.optString("note", "");
        String transcript = entry.isNull("transcript") ? local.getTranscript() : entry.optString("transcript");
        String karakeepId = entry.isNull("karakeep_id") ? local.getKarakeepId() : entry.optString("karakeep_id");
        if (note.equals(local.getNote()) && Objects.equals(transcript, local.getTranscript())
                && Objects.equals(karakeepId, local.getKarakeepId())) {
            return;
        }
        local.setNote(note);
        local.setTranscript(transcript);
        local.setKarakeepId(karakeepId);
        DBWriter.setBookmark(local).get();
    }

    private void addBookmarkFromRemote(JSONObject entry, Map<String, Bookmark> localByUid)
            throws ExecutionException, InterruptedException {
        String guid = entry.isNull("guid") ? null : entry.optString("guid", null);
        FeedItem item = findItem(entry.optString("episode", ""), guid, null);
        if (item == null) {
            Log.d(TAG, "Skipping bookmark of unknown episode: " + entry.optString("episode", ""));
            return;
        }
        Bookmark bookmark = new Bookmark(0, item.getId(), entry.optString("podcast_title", ""),
                entry.optString("episode_title", ""), entry.optLong("position", 0),
                entry.isNull("note") ? "" : entry.optString("note", ""), entry.optLong("created_at", 0),
                entry.optLong("clip_start", 0), entry.optLong("clip_end", 0), null,
                entry.isNull("transcript") ? null : entry.optString("transcript"),
                entry.isNull("karakeep_id") ? null : entry.optString("karakeep_id"));
        bookmark.setUid(entry.optString("uid"));
        DBWriter.setBookmark(bookmark).get();
        if (entry.optBoolean("has_clip", false)) {
            try {
                File clip = downloadClip(bookmark, entry.optString("clip_ext", "mp3"));
                if (clip != null) {
                    bookmark.setClipFile(clip.getAbsolutePath());
                    DBWriter.setBookmark(bookmark).get();
                }
            } catch (IOException e) {
                Log.e(TAG, "Could not download bookmark clip: " + Log.getStackTraceString(e));
            }
        }
        localByUid.put(bookmark.getUid(), bookmark);
    }

    private JSONObject bookmarkToJson(Bookmark bookmark) throws JSONException {
        JSONObject json = new JSONObject();
        json.put("uid", bookmark.getUid());
        FeedItem item = DBReader.getFeedItem(bookmark.getFeedItemId());
        if (item != null && item.getMedia() != null) {
            json.put("episode", item.getMedia().getDownloadUrl());
            json.put("guid", item.getItemIdentifier());
            if (item.getFeed() != null) {
                json.put("podcast", item.getFeed().getDownloadUrl());
            }
        }
        json.put("podcast_title", bookmark.getFeedTitle());
        json.put("episode_title", bookmark.getEpisodeTitle());
        json.put("position", bookmark.getPosition());
        json.put("note", bookmark.getNote());
        json.put("created_at", bookmark.getCreationDate());
        json.put("clip_start", bookmark.getClipStart());
        json.put("clip_end", bookmark.getClipEnd());
        json.put("has_clip", bookmark.hasClip() && new File(bookmark.getClipFile()).exists());
        json.put("transcript", bookmark.getTranscript() == null ? JSONObject.NULL : bookmark.getTranscript());
        json.put("karakeep_id", bookmark.getKarakeepId() == null ? JSONObject.NULL : bookmark.getKarakeepId());
        return json;
    }

    private void uploadClip(Bookmark bookmark) throws IOException, JSONException {
        File clip = new File(bookmark.getClipFile());
        JSONObject body = new JSONObject();
        body.put("ext", FilenameUtils.getExtension(clip.getName()));
        body.put("data", Base64.encodeToString(FileUtils.readFileToByteArray(clip), Base64.NO_WRAP));
        request("PUT", BOOKMARK_CLIP_PATH + "?uid=" + bookmark.getUid(), body);
    }

    @Nullable
    private File downloadClip(Bookmark bookmark, String extension) throws IOException {
        File folder = UserPreferences.getDataFolder(CLIP_FOLDER);
        if (folder == null) {
            return null;
        }
        Request request = new Request.Builder()
                .url(buildUrl(BOOKMARK_CLIP_PATH + "?uid=" + bookmark.getUid()))
                .header("Authorization", Credentials.basic(username, password))
                .build();
        try (Response response = httpClient.newCall(request).execute()) {
            if (!response.isSuccessful() || response.body() == null) {
                return null;
            }
            File clip = new File(folder, "bookmark_" + bookmark.getId() + "." + extension.replaceAll("[^a-z0-9]", ""));
            FileUtils.copyInputStreamToFile(response.body().byteStream(), clip);
            return clip;
        }
    }

    private void syncQueue(JSONObject remote) throws IOException, JSONException,
            InterruptedException, ExecutionException {
        List<FeedItem> queue = DBReader.getQueue();
        List<FeedItem> syncedItems = new ArrayList<>();
        List<String> localEpisodes = new ArrayList<>();
        for (FeedItem item : queue) {
            if (isSyncable(item)) {
                syncedItems.add(item);
                localEpisodes.add(item.getMedia().getDownloadUrl());
            }
        }
        long remoteTimestamp = remote.optLong("timestamp", 0);
        CompanionSyncLogic.QueueAction action = CompanionSyncLogic.decideQueueAction(localEpisodes,
                storage.getQueueSnapshot(), storage.getQueueSnapshotTimestamp(), remoteTimestamp,
                storage.getLocalQueueChangedAt());
        Log.d(TAG, "Queue sync: " + action + ", " + localEpisodes.size() + " local items");

        if (action == CompanionSyncLogic.QueueAction.UPLOAD) {
            JSONObject body = new JSONObject();
            body.put("base_timestamp", storage.getQueueSnapshotTimestamp());
            body.put("changed_at", storage.getLocalQueueChangedAt());
            JSONArray items = new JSONArray();
            for (FeedItem item : syncedItems) {
                JSONObject entry = new JSONObject();
                entry.put("podcast", item.getFeed().getDownloadUrl());
                entry.put("episode", item.getMedia().getDownloadUrl());
                entry.put("guid", item.getItemIdentifier());
                items.put(entry);
            }
            body.put("items", items);
            JSONObject response = request("PUT", QUEUE_PATH, body);
            if (response == null) {
                return;
            }
            if (response.optBoolean("applied", false)) {
                storage.setQueueSnapshot(localEpisodes, response.optLong("timestamp", 0));
            } else {
                applyRemoteQueue(response, queue);
            }
        } else if (action == CompanionSyncLogic.QueueAction.APPLY_REMOTE) {
            applyRemoteQueue(remote, queue);
        }
    }

    private void applyRemoteQueue(JSONObject remote, List<FeedItem> currentQueue) throws JSONException,
            InterruptedException, ExecutionException {
        JSONArray items = remote.optJSONArray("items");
        Map<String, FeedItem> queueByUrl = new HashMap<>();
        for (FeedItem item : currentQueue) {
            if (isSyncable(item)) {
                queueByUrl.put(item.getMedia().getDownloadUrl(), item);
            }
        }
        List<FeedItem> newQueue = new ArrayList<>();
        List<String> newEpisodes = new ArrayList<>();
        Set<Long> addedIds = new HashSet<>();
        if (items != null) {
            for (int i = 0; i < items.length(); i++) {
                JSONObject entry = items.getJSONObject(i);
                String episode = entry.optString("episode", "");
                String guid = entry.isNull("guid") ? null : entry.optString("guid", null);
                if (episode.isEmpty()) {
                    continue;
                }
                FeedItem item = findItem(episode, guid, queueByUrl);
                if (item == null || !item.hasMedia() || addedIds.contains(item.getId())) {
                    Log.d(TAG, "Skipping unknown queue item: " + episode);
                    continue;
                }
                addedIds.add(item.getId());
                newQueue.add(item);
                newEpisodes.add(item.getMedia().getDownloadUrl());
            }
        }
        for (FeedItem item : currentQueue) {
            if (!isSyncable(item) && !addedIds.contains(item.getId())) {
                newQueue.add(item);
            }
        }
        DBReader.loadFeedDataOfFeedItemList(newQueue);
        DBWriter.setQueueFromSync(context, newQueue).get();
        storage.setQueueSnapshot(newEpisodes, remote.optLong("timestamp", 0));
    }

    private void syncWebHistory() throws IOException, JSONException, InterruptedException, ExecutionException {
        JSONObject remote = request("GET", HISTORY_PATH + "?since=" + storage.getWebHistorySince(), null);
        if (remote == null) {
            return;
        }
        JSONArray items = remote.optJSONArray("items");
        List<FeedItem> updated = new ArrayList<>();
        if (items != null) {
            for (int i = 0; i < items.length(); i++) {
                JSONObject entry = items.getJSONObject(i);
                String guid = entry.isNull("guid") ? null : entry.optString("guid", null);
                FeedItem item = findItem(entry.optString("episode", ""), guid, null);
                long playedAt = entry.optLong("played_at", 0);
                if (item == null || item.getMedia() == null || playedAt <= 0) {
                    continue;
                }
                FeedMedia media = item.getMedia();
                Date lastPlayed = media.getLastPlayedTimeHistory();
                if (lastPlayed != null && lastPlayed.getTime() >= playedAt) {
                    continue;
                }
                media.setLastPlayedTimeHistory(new Date(playedAt));
                media.setLastPlayedTimeStatistics(Math.max(media.getLastPlayedTimeStatistics(), playedAt));
                updated.add(item);
            }
        }
        if (!updated.isEmpty()) {
            Log.d(TAG, "Adding " + updated.size() + " web plays to the playback history");
            DBReader.loadFeedDataOfFeedItemList(updated);
            DBWriter.setLastPlayedTimesFromSync(updated).get();
        }
        storage.setWebHistorySince(remote.optLong("timestamp", storage.getWebHistorySince()));
    }

    private void syncInbox(JSONObject remote) throws IOException, JSONException,
            InterruptedException, ExecutionException {
        JSONArray dismissed = remote.optJSONArray("dismissed");
        List<FeedItem> toRemove = new ArrayList<>();
        if (dismissed != null) {
            for (int i = 0; i < dismissed.length(); i++) {
                JSONObject entry = dismissed.getJSONObject(i);
                String guid = entry.isNull("guid") ? null : entry.optString("guid", null);
                FeedItem item = findItem(entry.optString("episode", ""), guid, null);
                if (item != null && item.isNew()) {
                    toRemove.add(item);
                }
            }
        }
        if (!toRemove.isEmpty()) {
            Log.d(TAG, "Removing " + toRemove.size() + " episodes from the inbox");
            DBReader.loadFeedDataOfFeedItemList(toRemove);
            DBWriter.markItemsPlayed(FeedItem.UNPLAYED, false, toRemove).get();
        }

        List<FeedItem> inbox = DBReader.getEpisodes(0, Integer.MAX_VALUE,
                new FeedItemFilter(FeedItemFilter.NEW), UserPreferences.getInboxSortedOrder());
        JSONArray items = new JSONArray();
        for (FeedItem item : inbox) {
            if (!isSyncable(item)) {
                continue;
            }
            JSONObject entry = new JSONObject();
            entry.put("podcast", item.getFeed().getDownloadUrl());
            entry.put("episode", item.getMedia().getDownloadUrl());
            entry.put("guid", item.getItemIdentifier());
            items.put(entry);
        }
        JSONObject body = new JSONObject();
        body.put("items", items);
        request("PUT", INBOX_PATH, body);
        Log.d(TAG, "Uploaded inbox with " + items.length() + " episodes");
    }

    @Nullable
    private static FeedItem findItem(String episodeUrl, @Nullable String guid,
                                     @Nullable Map<String, FeedItem> known) {
        if (known != null && known.containsKey(episodeUrl)) {
            return known.get(episodeUrl);
        }
        if (!episodeUrl.isEmpty()) {
            FeedItem byUrl = DBReader.getFeedItemByGuidOrEpisodeUrl(null, episodeUrl);
            if (byUrl != null) {
                return byUrl;
            }
        }
        if (GuidValidator.isValidGuid(guid)) {
            return DBReader.getFeedItemByGuidOrEpisodeUrl(guid, episodeUrl);
        }
        return null;
    }

    private static boolean isSyncable(FeedItem item) {
        return item.getMedia() != null && item.getFeed() != null && !item.getFeed().isLocalFeed()
                && item.getMedia().getDownloadUrl() != null;
    }

    private void syncTags(JSONObject remote) throws IOException, JSONException,
            InterruptedException, ExecutionException {
        Map<String, Set<String>> remoteTags = readTagMap(remote.optJSONObject("tags"));
        Map<String, Set<String>> localTags = new HashMap<>();
        Map<String, Feed> feedsByUrl = new HashMap<>();
        for (Feed feed : DBReader.getFeedList()) {
            if (feed.getState() != Feed.STATE_SUBSCRIBED || feed.isLocalFeed() || feed.getPreferences() == null) {
                continue;
            }
            feedsByUrl.put(feed.getDownloadUrl(), feed);
            localTags.put(feed.getDownloadUrl(), userTags(feed.getPreferences().getTags()));
        }
        Map<String, Set<String>> snapshot = storage.getTagSnapshot();
        Map<String, Set<String>> merged = CompanionSyncLogic.mergeTags(localTags, snapshot, remoteTags,
                feedsByUrl.keySet());

        for (Map.Entry<String, Feed> entry : feedsByUrl.entrySet()) {
            Set<String> wanted = merged.containsKey(entry.getKey())
                    ? merged.get(entry.getKey()) : new TreeSet<>();
            if (!wanted.equals(localTags.get(entry.getKey()))) {
                FeedPreferences preferences = entry.getValue().getPreferences();
                boolean inRoot = preferences.getTags().contains(FeedPreferences.TAG_ROOT);
                preferences.getTags().clear();
                if (inRoot) {
                    preferences.getTags().add(FeedPreferences.TAG_ROOT);
                }
                preferences.getTags().addAll(wanted);
                DBWriter.setFeedPreferences(preferences).get();
            }
        }

        if (merged.equals(remoteTags)) {
            storage.setTagSnapshot(merged);
            return;
        }
        JSONObject body = new JSONObject();
        body.put("base_timestamp", remote.optLong("timestamp", 0));
        body.put("tags", writeTagMap(merged));
        JSONObject response = request("PUT", TAGS_PATH, body);
        if (response != null && response.optBoolean("applied", false)) {
            storage.setTagSnapshot(merged);
        }
    }

    private static Set<String> userTags(Set<String> tags) {
        Set<String> result = new TreeSet<>(tags);
        result.remove(FeedPreferences.TAG_ROOT);
        result.remove(FeedPreferences.TAG_UNTAGGED);
        return result;
    }

    static Map<String, Set<String>> readTagMap(@Nullable JSONObject json) throws JSONException {
        Map<String, Set<String>> map = new HashMap<>();
        if (json == null) {
            return map;
        }
        Iterator<String> keys = json.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            JSONArray array = json.optJSONArray(key);
            Set<String> tags = new TreeSet<>();
            if (array != null) {
                for (int i = 0; i < array.length(); i++) {
                    tags.add(array.getString(i));
                }
            }
            if (!tags.isEmpty()) {
                map.put(key, tags);
            }
        }
        return map;
    }

    static JSONObject writeTagMap(Map<String, Set<String>> map) {
        JSONObject json = new JSONObject();
        try {
            for (Map.Entry<String, Set<String>> entry : map.entrySet()) {
                json.put(entry.getKey(), new JSONArray(new ArrayList<>(entry.getValue())));
            }
        } catch (JSONException e) {
            Log.e(TAG, Log.getStackTraceString(e));
        }
        return json;
    }

    private HttpUrl buildUrl(String path) {
        String[] pathAndQuery = path.split("\\?", 2);
        HttpUrl.Builder urlBuilder = new HttpUrl.Builder()
                .scheme(hostname.scheme)
                .host(hostname.host)
                .port(hostname.port)
                .addPathSegments(StringUtils.stripStart(hostname.subfolder + pathAndQuery[0], "/"));
        if (pathAndQuery.length > 1) {
            urlBuilder.query(pathAndQuery[1]);
        }
        return urlBuilder.build();
    }

    @Nullable
    private JSONObject request(String method, String path, @Nullable JSONObject body)
            throws IOException, JSONException {
        HttpUrl url = buildUrl(path);
        RequestBody requestBody = body == null ? null
                : RequestBody.create(body.toString(), MediaType.get("application/json"));
        Request request = new Request.Builder()
                .url(url)
                .header("Authorization", Credentials.basic(username, password))
                .header("Accept", "application/json")
                .method(method, requestBody)
                .build();
        try (Response response = httpClient.newCall(request).execute()) {
            if (response.code() == 404) {
                return null;
            }
            if (!response.isSuccessful()) {
                throw new IOException("Queue and tag sync failed: HTTP " + response.code());
            }
            String content = response.body() == null ? "" : response.body().string();
            if (!content.trim().startsWith("{")) {
                return null;
            }
            return new JSONObject(content);
        }
    }
}
