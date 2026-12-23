package de.danoeh.antennapod.net.sync.service;

import androidx.annotation.Nullable;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

public final class CompanionSyncLogic {
    public enum QueueAction { NONE, UPLOAD, APPLY_REMOTE }

    private CompanionSyncLogic() {
    }

    public static QueueAction decideQueueAction(List<String> local, @Nullable List<String> snapshot,
                                                long snapshotRemoteTimestamp, long remoteTimestamp,
                                                long localChangedAt) {
        boolean localChanged = snapshot == null ? !local.isEmpty() : !local.equals(snapshot);
        boolean remoteChanged = remoteTimestamp != snapshotRemoteTimestamp;
        if (localChanged && remoteChanged) {
            return localChangedAt > remoteTimestamp ? QueueAction.UPLOAD : QueueAction.APPLY_REMOTE;
        } else if (localChanged) {
            return QueueAction.UPLOAD;
        } else if (remoteChanged) {
            return QueueAction.APPLY_REMOTE;
        }
        return QueueAction.NONE;
    }

    public static Map<String, Set<String>> mergeTags(Map<String, Set<String>> local,
                                                     @Nullable Map<String, Set<String>> snapshot,
                                                     Map<String, Set<String>> remote,
                                                     Collection<String> localFeeds) {
        Map<String, Set<String>> result = new HashMap<>();
        for (Map.Entry<String, Set<String>> entry : remote.entrySet()) {
            if (!entry.getValue().isEmpty()) {
                result.put(entry.getKey(), new TreeSet<>(entry.getValue()));
            }
        }
        for (String feed : localFeeds) {
            Set<String> localTags = getOrEmpty(local, feed);
            Set<String> remoteTags = getOrEmpty(remote, feed);
            Set<String> chosen;
            if (snapshot == null) {
                chosen = new TreeSet<>(localTags);
                chosen.addAll(remoteTags);
            } else if (!localTags.equals(getOrEmpty(snapshot, feed))) {
                chosen = new TreeSet<>(localTags);
            } else {
                chosen = new TreeSet<>(remoteTags);
            }
            if (chosen.isEmpty()) {
                result.remove(feed);
            } else {
                result.put(feed, chosen);
            }
        }
        return result;
    }

    private static Set<String> getOrEmpty(Map<String, Set<String>> map, String key) {
        Set<String> value = map.get(key);
        return value == null ? Collections.emptySet() : value;
    }
}
