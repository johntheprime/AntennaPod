package de.danoeh.antennapod.opinionated.feeds.ximalaya;

import org.json.JSONException;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
public class XimalayaFeedGeneratorTest {
    @Test
    public void testUrlHelpers() {
        assertEquals("https://www.ximalaya.com/album/42/feed.xml",
                XimalayaFeedGenerator.getFeedUrl("42"));
        assertEquals("42", XimalayaFeedGenerator.getAlbumIdFromPageUrl(
                "https://m.ximalaya.com/album/42?from=share"));
        assertEquals("42", XimalayaFeedGenerator.getAlbumIdFromPageUrl(
                "https://m.ximalaya.com/album/42/?from=share"));
        assertEquals("42", XimalayaFeedGenerator.getAlbumIdFromFeedUrl(
                "https://www.ximalaya.com/album/42/feed.xml"));
        assertNull(XimalayaFeedGenerator.getAlbumIdFromFeedUrl(
                "https://www.ximalaya.com/album/42"));
    }

    @Test
    public void testGenerateFeed() throws IOException, JSONException {
        String albumJson = """
                {
                  "ret": 0,
                  "data": {
                    "album": {
                      "albumId": "42",
                      "title": "测试 & 专辑",
                      "intro": "专辑简介",
                      "nickname": "主播",
                      "coverOrigin": "//image.example.com/cover.jpg"
                    },
                    "user": {"nickname": "用户主播"},
                    "tracks": {
                      "list": [
                        {
                          "trackId": "99",
                          "albumId": "42",
                          "title": "第一集 <测试>",
                          "createdAt": 1763610000000,
                          "duration": 181,
                          "intro": "简介 & 链接",
                          "coverLarge": "http://image.example.com/episode.jpg"
                        }
                      ]
                    }
                  }
                }
                """;
        Map<String, String> trackJson = new HashMap<>();
        trackJson.put("99", """
                {
                  "title": "第一集",
                  "duration": 181,
                  "intro": "曲目简介",
                  "play_path_64": "https://media.example.com/audio.mp3"
                }
                """);

        String feed = XimalayaFeedGenerator.generateFeed("42", albumJson, trackId ->
                trackJson.getOrDefault(trackId, ""));

        assertTrue(feed.contains("<title>测试 &amp; 专辑</title>"));
        assertTrue(feed.contains("<itunes:author>主播</itunes:author>"));
        assertTrue(feed.contains("<itunes:image href=\"https://image.example.com/cover.jpg\"/>"));
        assertTrue(feed.contains("<title>第一集 &lt;测试&gt;</title>"));
        assertTrue(feed.contains("<guid>99</guid>"));
        assertTrue(feed.contains("Thu, 20 Nov 2025 03:40:00 +0000"));
        assertTrue(feed.contains("<description>简介 &amp; 链接</description>"));
        assertTrue(feed.contains("<itunes:duration>181</itunes:duration>"));
        assertTrue(feed.contains("<enclosure url=\"https://media.example.com/audio.mp3\" "
                + "length=\"0\" type=\"audio/mpeg\"/>"));
    }

    @Test(expected = IOException.class)
    public void testGenerateFeedWithErrorResponse() throws IOException, JSONException {
        XimalayaFeedGenerator.generateFeed("42", "{\"ret\":924,\"msg\":\"内容已下架\"}",
                trackId -> "");
    }
}
