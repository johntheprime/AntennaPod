package de.danoeh.antennapod.net.discovery;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class XiaoyuzhouPodcastSearcherTest {
    private final XiaoyuzhouPodcastSearcher searcher = new XiaoyuzhouPodcastSearcher();

    @Test
    public void testUrlNeedsLookup() {
        assertTrue(searcher.urlNeedsLookup("https://www.xiaoyuzhoufm.com/podcast/626b46ea9cbbf0451cf5a962"));
        assertTrue(searcher.urlNeedsLookup("https://xiaoyuzhoufm.com/podcast/626b46ea9cbbf0451cf5a962"));
        assertTrue(searcher.urlNeedsLookup("https://www.xiaoyuzhoufm.com/podcast/626b46ea9cbbf0451cf5a962/"));
        assertTrue(searcher.urlNeedsLookup(
                "https://m.xiaoyuzhoufm.com/podcast/626b46ea9cbbf0451cf5a962/?from=share"));
        assertFalse(searcher.urlNeedsLookup("https://www.xiaoyuzhoufm.com/podcast/626b46ea9cbbf0451cf5a962/feed.xml"));
        assertFalse(searcher.urlNeedsLookup("https://www.xiaoyuzhoufm.com/"));
        assertTrue(searcher.urlNeedsLookup("https://www.xiaoyuzhoufm.com/episode/64d21694e490c5dee5e2546d"));
        assertTrue(searcher.urlNeedsLookup("https://www.xiaoyuzhoufm.com/episode/64d21694e490c5dee5e2546d?from=share"));
    }

    @Test
    public void testLookupUrl() {
        assertEquals("https://www.xiaoyuzhoufm.com/podcast/626b46ea9cbbf0451cf5a962/feed.xml",
                searcher.lookupUrl("https://www.xiaoyuzhoufm.com/podcast/626b46ea9cbbf0451cf5a962").blockingGet());
        assertEquals("https://www.xiaoyuzhoufm.com/episode/64d21694e490c5dee5e2546d",
                searcher.lookupUrl("https://www.xiaoyuzhoufm.com/episode/64d21694e490c5dee5e2546d").blockingGet());
    }
}
