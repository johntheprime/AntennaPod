package de.danoeh.antennapod.net.common;

import org.json.JSONException;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.io.IOException;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
public class XiaoyuzhouFeedGeneratorTest {
    @Test
    public void testUrlHelpers() {
        assertEquals("https://www.xiaoyuzhoufm.com/podcast/abc/feed.xml",
                XiaoyuzhouFeedGenerator.getFeedUrl("abc"));
        assertEquals("abc", XiaoyuzhouFeedGenerator.getPodcastIdFromPageUrl(
                "https://xiaoyuzhoufm.com/podcast/abc?from=share"));
        assertEquals("abc", XiaoyuzhouFeedGenerator.getPodcastIdFromPageUrl(
                "https://m.xiaoyuzhoufm.com/podcast/abc/?from=share"));
        assertEquals("abc", XiaoyuzhouFeedGenerator.getPodcastIdFromFeedUrl(
                "https://www.xiaoyuzhoufm.com/podcast/abc/feed.xml"));
        assertNull(XiaoyuzhouFeedGenerator.getPodcastIdFromFeedUrl(
                "https://www.xiaoyuzhoufm.com/podcast/abc"));
    }

    @Test
    public void testGenerateFeed() throws IOException, JSONException {
        String html = """
                <html><script id="__NEXT_DATA__" type="application/json">
                {
                  "props": {
                    "pageProps": {
                      "podcast": {
                        "pid": "podcast-id",
                        "title": "测试 & 播客",
                        "author": "主播",
                        "description": "节目描述",
                        "image": {"smallPicUrl": "https://image.example.com/cover.png"},
                        "episodes": [
                          {
                            "eid": "episode-id",
                            "title": "第一集 <测试>",
                            "pubDate": "2026-11-24T23:30:00.000Z",
                            "duration": 3661,
                            "description": "简介 & 链接",
                            "image": {"smallPicUrl": "https://image.example.com/episode.png"},
                            "enclosure": {"url": "https://media.example.com/audio.m4a"},
                            "media": {"size": 12345678, "mimeType": "audio/mp4"}
                          }
                        ]
                      }
                    }
                  }
                }
                </script></html>
                """;

        String feed = XiaoyuzhouFeedGenerator.generateFeed("podcast-id", html);

        assertTrue(feed.contains("<title>测试 &amp; 播客</title>"));
        assertTrue(feed.contains("<itunes:author>主播</itunes:author>"));
        assertTrue(feed.contains("<itunes:image href=\"https://image.example.com/cover.png\"/>"));
        assertTrue(feed.contains("<title>第一集 &lt;测试&gt;</title>"));
        assertTrue(feed.contains("<guid>episode-id</guid>"));
        assertTrue(feed.contains("24 Nov 2026 23:30:00 +0000"));
        assertTrue(feed.contains("<itunes:duration>3661</itunes:duration>"));
        assertTrue(feed.contains("<enclosure url=\"https://media.example.com/audio.m4a\" "
                + "length=\"12345678\" type=\"audio/mp4\"/>"));
    }
}
