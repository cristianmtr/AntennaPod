package de.danoeh.antennapod.ui.screen;

import de.danoeh.antennapod.model.feed.Feed;
import de.danoeh.antennapod.model.feed.FeedPreferences;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.assertEquals;

public class TagFilterTest {
    private Feed feed(long id, String... tags) {
        Feed feed = new Feed("http://example.com/" + id, null);
        feed.setId(id);
        FeedPreferences preferences = new FeedPreferences(id, FeedPreferences.AutoDownloadSetting.GLOBAL,
                FeedPreferences.AutoDeleteAction.GLOBAL, null, null, null, null);
        preferences.getTags().clear();
        preferences.getTags().addAll(Arrays.asList(tags));
        feed.setPreferences(preferences);
        return feed;
    }

    @Test
    public void testFeedsWithAnySelectedTag() {
        List<Feed> feeds = Arrays.asList(
                feed(1, FeedPreferences.TAG_ROOT, "News"),
                feed(2, FeedPreferences.TAG_ROOT, "Books", "History"),
                feed(3, FeedPreferences.TAG_ROOT),
                feed(4, "History"));

        Set<Long> ids = TagFilter.getFeedIdsWithAnyTag(feeds, new HashSet<>(Arrays.asList("News", "History")));

        assertEquals(new HashSet<>(Arrays.asList(1L, 2L, 4L)), ids);
        assertEquals(Collections.emptySet(),
                TagFilter.getFeedIdsWithAnyTag(feeds, Collections.singleton("Comedy")));
    }
}
