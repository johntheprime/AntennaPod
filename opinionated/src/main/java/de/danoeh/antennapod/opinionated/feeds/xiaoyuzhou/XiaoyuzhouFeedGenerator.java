package de.danoeh.antennapod.opinionated.feeds.xiaoyuzhou;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class XiaoyuzhouFeedGenerator {
    private static final String PODCAST_URL = "https://www.xiaoyuzhoufm.com/podcast/%s";
    private static final String EPISODE_URL = "https://www.xiaoyuzhoufm.com/episode/%s";
    private static final Pattern PODCAST_ID_PATTERN = Pattern.compile(
            "^https?://(?:www\\.|m\\.)?xiaoyuzhoufm\\.com/podcast/([a-zA-Z0-9]+)(?:/|\\?|#|$)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern EPISODE_ID_PATTERN = Pattern.compile(
            "^https?://(?:www\\.|m\\.)?xiaoyuzhoufm\\.com/episode/([a-zA-Z0-9]+)(?:/|\\?|#|$)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern FEED_ID_PATTERN = Pattern.compile(
            "^https://(?:www\\.)?xiaoyuzhoufm\\.com/podcast/([a-zA-Z0-9]+)/feed\\.xml$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern NEXT_DATA_PATTERN = Pattern.compile(
            "<script id=\"__NEXT_DATA__\"[^>]*>(.*?)</script>", Pattern.DOTALL);
    private static final ThreadLocal<SimpleDateFormat> OUTPUT_DATE_FORMAT = new ThreadLocal<SimpleDateFormat>() {
        @Override
        protected SimpleDateFormat initialValue() {
            SimpleDateFormat format = new SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss Z", Locale.US);
            format.setTimeZone(TimeZone.getTimeZone("GMT"));
            return format;
        }
    };

    private XiaoyuzhouFeedGenerator() {
    }

    public static String getPodcastUrl(String podcastId) {
        return String.format(PODCAST_URL, podcastId);
    }

    public static String getEpisodeUrl(String episodeId) {
        return String.format(EPISODE_URL, episodeId);
    }

    public static String getFeedUrl(String podcastId) {
        return getPodcastUrl(podcastId) + "/feed.xml";
    }

    public static String getPodcastIdFromPageUrl(String url) {
        Matcher matcher = PODCAST_ID_PATTERN.matcher(url);
        return matcher.find() ? matcher.group(1) : null;
    }

    public static String getEpisodeIdFromPageUrl(String url) {
        Matcher matcher = EPISODE_ID_PATTERN.matcher(url);
        return matcher.find() ? matcher.group(1) : null;
    }

    public static String getPodcastIdFromFeedUrl(String url) {
        Matcher matcher = FEED_ID_PATTERN.matcher(url);
        return matcher.matches() ? matcher.group(1) : null;
    }

    public static String generateFeed(String podcastId, String html) throws IOException, JSONException {
        Matcher nextData = NEXT_DATA_PATTERN.matcher(html);
        if (!nextData.find()) {
            throw new IOException("Could not find Xiaoyuzhou podcast data");
        }
        JSONObject pageData = new JSONObject(nextData.group(1));
        JSONObject podcast = pageData.getJSONObject("props")
                .getJSONObject("pageProps")
                .getJSONObject("podcast");

        StringBuilder xml = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        xml.append("<rss version=\"2.0\" xmlns:itunes=\"http://www.itunes.com/dtds/podcast-1.0.dtd\">\n");
        xml.append("<channel>\n");
        appendText(xml, "title", podcast.optString("title", podcastId));
        appendText(xml, "link", getPodcastUrl(podcast.optString("pid", podcastId)));
        appendText(xml, "description", podcast.optString("description", podcast.optString("brief", "")));
        appendText(xml, "itunes:author", podcast.optString("author", ""));
        String podcastImage = getImageUrl(podcast.optJSONObject("image"));
        if (!podcastImage.isEmpty()) {
            appendImage(xml, podcastImage);
        }

        JSONArray episodes = podcast.optJSONArray("episodes");
        if (episodes != null) {
            for (int i = 0; i < episodes.length(); i++) {
                JSONObject episode = episodes.optJSONObject(i);
                if (episode != null) {
                    appendEpisode(xml, episode, podcastImage);
                }
            }
        }
        xml.append("</channel>\n</rss>");
        return xml.toString();
    }

    public static String getPodcastIdFromEpisodePage(String html) throws IOException, JSONException {
        return getEpisodeFromPage(html).optString("pid", "");
    }

    private static JSONObject getEpisodeFromPage(String html) throws IOException, JSONException {
        Matcher nextData = NEXT_DATA_PATTERN.matcher(html);
        if (!nextData.find()) {
            throw new IOException("Could not find Xiaoyuzhou podcast data");
        }
        JSONObject pageData = new JSONObject(nextData.group(1));
        return pageData.getJSONObject("props")
                .getJSONObject("pageProps")
                .getJSONObject("episode");
    }

    public static String generateEpisodeFeed(String episodeId, String html) throws IOException, JSONException {
        JSONObject episode = getEpisodeFromPage(html);

        final String podcastId = episode.optString("pid", "");
        JSONObject podcast = episode.optJSONObject("podcast");
        final String podcastTitle = podcast != null ? podcast.optString("title", "") : "";
        final String podcastAuthor = podcast != null ? podcast.optString("author", "") : "";
        String podcastImage = "";
        if (podcast != null) {
            podcastImage = getImageUrl(podcast.optJSONObject("image"));
        }

        StringBuilder xml = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        xml.append("<rss version=\"2.0\" xmlns:itunes=\"http://www.itunes.com/dtds/podcast-1.0.dtd\">\n");
        xml.append("<channel>\n");
        appendText(xml, "title", podcastTitle.isEmpty() ? episodeId : podcastTitle);
        appendText(xml, "link", getPodcastUrl(podcastId.isEmpty() ? episodeId : podcastId));
        appendText(xml, "description", podcast != null
                ? podcast.optString("description", podcast.optString("brief", "")) : "");
        appendText(xml, "itunes:author", podcastAuthor);
        if (!podcastImage.isEmpty()) {
            appendImage(xml, podcastImage);
        }

        appendEpisode(xml, episode, podcastImage);
        xml.append("</channel>\n</rss>");
        return xml.toString();
    }

    private static void appendEpisode(StringBuilder xml, JSONObject episode, String podcastImage) {
        JSONObject enclosure = episode.optJSONObject("enclosure");
        String enclosureUrl = enclosure == null ? "" : enclosure.optString("url", "");
        if (enclosureUrl.isEmpty()) {
            return;
        }
        String episodeId = episode.optString("eid", enclosureUrl);
        xml.append("<item>\n");
        appendText(xml, "title", episode.optString("title", episodeId));
        appendText(xml, "link", "https://www.xiaoyuzhoufm.com/episode/" + episodeId);
        appendText(xml, "guid", episodeId);
        appendText(xml, "pubDate", formatPubDate(episode.optString("pubDate", "")));
        appendText(xml, "description", episode.optString("description", episode.optString("shownotes", "")));
        String episodeImage = getImageUrl(episode.optJSONObject("image"));
        appendImage(xml, episodeImage.isEmpty() ? podcastImage : episodeImage);
        long duration = episode.optLong("duration", 0);
        if (duration > 0) {
            appendText(xml, "itunes:duration", Long.toString(duration));
        }
        JSONObject media = episode.optJSONObject("media");
        long size = media == null ? 0 : media.optLong("size", 0);
        xml.append("<enclosure url=\"");
        appendEscaped(xml, enclosureUrl, true);
        xml.append("\" length=\"").append(size).append("\" type=\"");
        String mimeType = media == null ? "audio/mpeg" : media.optString("mimeType", "audio/mpeg");
        appendEscaped(xml, mimeType, true);
        xml.append("\"/>\n");
        xml.append("</item>\n");
    }

    private static String getImageUrl(JSONObject image) {
        if (image == null) {
            return "";
        }
        return image.optString("smallPicUrl", image.optString("picUrl", ""));
    }

    private static String formatPubDate(String input) {
        if (input.isEmpty()) {
            return "";
        }
        String pattern = input.contains(".") ? "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'" : "yyyy-MM-dd'T'HH:mm:ss'Z'";
        SimpleDateFormat inputFormat = new SimpleDateFormat(pattern, Locale.US);
        inputFormat.setTimeZone(TimeZone.getTimeZone("GMT"));
        try {
            Date date = inputFormat.parse(input);
            if (date != null) {
                return OUTPUT_DATE_FORMAT.get().format(date);
            }
        } catch (ParseException ignored) {
            return input;
        }
        return input;
    }

    private static void appendImage(StringBuilder xml, String imageUrl) {
        if (imageUrl.isEmpty()) {
            return;
        }
        xml.append("<itunes:image href=\"");
        appendEscaped(xml, imageUrl, true);
        xml.append("\"/>\n");
    }

    private static void appendText(StringBuilder xml, String tag, String value) {
        xml.append('<').append(tag).append('>');
        appendEscaped(xml, value, false);
        xml.append("</").append(tag).append(">\n");
    }

    private static void appendEscaped(StringBuilder xml, String value, boolean attribute) {
        for (int i = 0; i < value.length(); i++) {
            char character = value.charAt(i);
            switch (character) {
                case '&':
                    xml.append("&amp;");
                    break;
                case '<':
                    xml.append("&lt;");
                    break;
                case '>':
                    xml.append("&gt;");
                    break;
                case '"':
                    xml.append(attribute ? "&quot;" : "\"");
                    break;
                case '\'':
                    xml.append(attribute ? "&apos;" : "'");
                    break;
                default:
                    if (Character.isHighSurrogate(character) && i + 1 < value.length()
                            && Character.isLowSurrogate(value.charAt(i + 1))) {
                        xml.append(character).append(value.charAt(++i));
                    } else if (isValidXmlCharacter(character)) {
                        xml.append(character);
                    }
                    break;
            }
        }
    }

    private static boolean isValidXmlCharacter(char character) {
        return character == '\t' || character == '\n' || character == '\r'
                || (character >= 0x20 && character <= 0xD7FF)
                || (character >= 0xE000 && character <= 0xFFFD);
    }
}
