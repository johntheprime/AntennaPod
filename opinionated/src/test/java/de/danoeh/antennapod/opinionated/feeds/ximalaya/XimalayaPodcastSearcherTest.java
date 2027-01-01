package de.danoeh.antennapod.opinionated.feeds.ximalaya;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class XimalayaPodcastSearcherTest {
    private final XimalayaPodcastSearcher searcher = new XimalayaPodcastSearcher();

    @Test
    public void testUrlNeedsLookup() {
        assertTrue(searcher.urlNeedsLookup("https://www.ximalaya.com/album/109742612"));
        assertTrue(searcher.urlNeedsLookup("https://m.ximalaya.com/album/109742612"));
        assertTrue(searcher.urlNeedsLookup("https://www.ximalaya.com/album/109742612/"));
        assertTrue(searcher.urlNeedsLookup("https://m.ximalaya.com/album/109742612/?from=share"));
        assertFalse(searcher.urlNeedsLookup("https://www.ximalaya.com/album/109742612/feed.xml"));
        assertFalse(searcher.urlNeedsLookup("https://www.ximalaya.com/"));
    }

    @Test
    public void testLookupUrl() {
        assertEquals("https://www.ximalaya.com/album/109742612/feed.xml",
                searcher.lookupUrl("https://www.ximalaya.com/album/109742612").blockingGet());
    }
}
