package de.danoeh.antennapod.storage.database;

import android.content.Context;
import androidx.test.platform.app.InstrumentationRegistry;
import de.danoeh.antennapod.model.feed.Feed;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.feed.FeedItemFilter;
import de.danoeh.antennapod.model.feed.FeedMedia;
import de.danoeh.antennapod.model.feed.SortOrder;
import de.danoeh.antennapod.storage.preferences.UserPreferences;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
public class FeedIdFilterTest {
    private Feed news;
    private Feed books;

    @Before
    public void setUp() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        UserPreferences.init(context);
        PodDBAdapter.init(context);
        PodDBAdapter.deleteDatabase();
        PodDBAdapter adapter = PodDBAdapter.getInstance();
        adapter.open();
        adapter.close();

        news = createFeed("http://example.com/news", 2);
        books = createFeed("http://example.com/books", 3);
        DBWriter.setCompleteFeed(news, books).get();
    }

    @After
    public void tearDown() {
        PodDBAdapter.tearDownTests();
        DBWriter.tearDownTests();
    }

    @Test
    public void testEpisodesOfSelectedFeedsOnly() {
        FeedItemFilter filter = new FeedItemFilter(FeedItemFilter.NEW)
                .withFeedIds(Collections.singletonList(news.getId()));

        List<FeedItem> items = DBReader.getEpisodes(0, 100, filter, SortOrder.DATE_NEW_OLD);

        assertEquals(2, items.size());
        for (FeedItem item : items) {
            assertEquals(news.getId(), item.getFeedId());
        }
        assertEquals(2, DBReader.getTotalEpisodeCount(filter));
        assertEquals(5, DBReader.getTotalEpisodeCount(new FeedItemFilter(FeedItemFilter.NEW)));
    }

    @Test
    public void testEmptyFeedSelectionMatchesNothing() {
        FeedItemFilter filter = new FeedItemFilter(FeedItemFilter.NEW).withFeedIds(new ArrayList<>());

        assertEquals(0, DBReader.getTotalEpisodeCount(filter));
        assertTrue(DBReader.getEpisodes(0, 100, filter, SortOrder.DATE_NEW_OLD).isEmpty());
    }

    @Test
    public void testMatchesInMemory() {
        FeedItemFilter filter = FeedItemFilter.unfiltered().withFeedIds(Collections.singletonList(books.getId()));
        FeedItem bookItem = DBReader.getFeedItem(books.getItems().get(0).getId());
        FeedItem newsItem = DBReader.getFeedItem(news.getItems().get(0).getId());

        assertTrue(filter.matches(bookItem));
        assertFalse(filter.matches(newsItem));
        assertNull(FeedItemFilter.unfiltered().getFeedIds());
    }

    private Feed createFeed(String url, int itemCount) {
        Feed feed = new Feed(0, null, "title", "http://example.com", "description", null, "author", "en", null,
                url, null, null, url, System.currentTimeMillis());
        feed.setItems(new ArrayList<>());
        for (int i = 0; i < itemCount; i++) {
            FeedItem item = new FeedItem(0, "Item " + i, url + "#" + i, "link", new Date(i * 1000L),
                    FeedItem.NEW, feed);
            item.setMedia(new FeedMedia(item, url + "/" + i + ".mp3", 1234, "audio/mpeg"));
            feed.getItems().add(item);
        }
        return feed;
    }
}
