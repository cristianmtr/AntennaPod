package de.danoeh.antennapod.net.sync.service;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static de.danoeh.antennapod.net.sync.service.CompanionSyncLogic.QueueAction.APPLY_REMOTE;
import static de.danoeh.antennapod.net.sync.service.CompanionSyncLogic.QueueAction.NONE;
import static de.danoeh.antennapod.net.sync.service.CompanionSyncLogic.QueueAction.UPLOAD;
import static org.junit.Assert.assertEquals;

public class CompanionSyncLogicTest {
    private static final List<String> AB = Arrays.asList("a", "b");
    private static final List<String> BA = Arrays.asList("b", "a");

    @Test
    public void firstSyncUploadsLocalQueueToEmptyServer() {
        assertEquals(UPLOAD, CompanionSyncLogic.decideQueueAction(AB, null, 0, 0, 0));
    }

    @Test
    public void firstSyncWithEmptyLocalQueueAppliesServerQueue() {
        assertEquals(APPLY_REMOTE, CompanionSyncLogic.decideQueueAction(
                Collections.emptyList(), null, 0, 500, 0));
    }

    @Test
    public void nothingChanged() {
        assertEquals(NONE, CompanionSyncLogic.decideQueueAction(AB, AB, 500, 500, 100));
    }

    @Test
    public void onlyLocalChanged() {
        assertEquals(UPLOAD, CompanionSyncLogic.decideQueueAction(BA, AB, 500, 500, 100));
    }

    @Test
    public void onlyRemoteChanged() {
        assertEquals(APPLY_REMOTE, CompanionSyncLogic.decideQueueAction(AB, AB, 500, 900, 100));
    }

    @Test
    public void bothChangedLastEditWins() {
        assertEquals(UPLOAD, CompanionSyncLogic.decideQueueAction(BA, AB, 500, 900, 1000));
        assertEquals(APPLY_REMOTE, CompanionSyncLogic.decideQueueAction(BA, AB, 500, 900, 800));
    }

    @Test
    public void firstTagSyncMergesBothSides() {
        Map<String, Set<String>> local = map("feed1", "News");
        Map<String, Set<String>> remote = map("feed1", "Tech");
        remote.putAll(map("other", "Music"));
        Map<String, Set<String>> merged = CompanionSyncLogic.mergeTags(local, null, remote,
                Collections.singleton("feed1"));
        assertEquals(set("News", "Tech"), merged.get("feed1"));
        assertEquals(set("Music"), merged.get("other"));
    }

    @Test
    public void localTagEditWinsOverUnchangedRemote() {
        Map<String, Set<String>> merged = CompanionSyncLogic.mergeTags(map("feed1", "Science"),
                map("feed1", "News"), map("feed1", "News"), Collections.singleton("feed1"));
        assertEquals(set("Science"), merged.get("feed1"));
    }

    @Test
    public void remoteTagEditIsAppliedWhenLocalIsUnchanged() {
        Map<String, Set<String>> merged = CompanionSyncLogic.mergeTags(map("feed1", "News"),
                map("feed1", "News"), map("feed1", "History"), Collections.singleton("feed1"));
        assertEquals(set("History"), merged.get("feed1"));
    }

    @Test
    public void removingAllTagsLocallyRemovesTheEntry() {
        Map<String, Set<String>> merged = CompanionSyncLogic.mergeTags(new HashMap<>(),
                map("feed1", "News"), map("feed1", "News"), Collections.singleton("feed1"));
        assertEquals(false, merged.containsKey("feed1"));
    }

    private static Map<String, Set<String>> map(String feed, String... tags) {
        Map<String, Set<String>> map = new HashMap<>();
        map.put(feed, set(tags));
        return map;
    }

    private static Set<String> set(String... tags) {
        return new HashSet<>(Arrays.asList(tags));
    }
}
