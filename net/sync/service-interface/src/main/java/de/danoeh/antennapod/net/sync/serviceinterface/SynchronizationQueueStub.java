package de.danoeh.antennapod.net.sync.serviceinterface;

import androidx.work.OneTimeWorkRequest;

import de.danoeh.antennapod.model.feed.FeedMedia;

public class SynchronizationQueueStub extends SynchronizationQueue {
    @Override
    public void sync() {
    }

    @Override
    public void syncImmediately() {
    }

    @Override
    public void fullSync() {
    }

    @Override
    public void syncIfNotSyncedRecently() {
    }

    @Override
    public OneTimeWorkRequest.Builder getSyncBeforeFeedRefreshRequest() {
        return null;
    }

    @Override
    public void clear() {
    }

    @Override
    public void enqueueFeedAdded(String downloadUrl) {
    }

    @Override
    public void enqueueFeedRemoved(String downloadUrl) {
    }

    @Override
    public void enqueueEpisodeAction(EpisodeAction action) {
    }

    @Override
    public void enqueueEpisodePlayed(FeedMedia media, int startPosition, boolean completed) {
    }

    @Override
    public void enqueueQueueChanged() {
    }

    @Override
    public void enqueueTagsChanged() {
    }

    @Override
    public void enqueueBookmarkDeleted(String uid) {
    }
}
