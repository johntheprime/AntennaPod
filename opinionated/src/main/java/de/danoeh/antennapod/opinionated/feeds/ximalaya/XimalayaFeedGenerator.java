package de.danoeh.antennapod.opinionated.feeds.ximalaya;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class XimalayaFeedGenerator {
    private static final String ALBUM_URL = "https://www.ximalaya.com/album/%s";
    private static final Pattern ALBUM_ID_PATTERN = Pattern.compile(
            "^https?://(?:www\\.|m\\.)?ximalaya\\.com/album/(\\d+)(?:/|\\?|#|$)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern FEED_ID_PATTERN = Pattern.compile(
            "^https://www\\.ximalaya\\.com/album/(\\d+)/feed\\.xml$",
            Pattern.CASE_INSENSITIVE);
    private static final ThreadLocal<SimpleDateFormat> DATE_FORMAT = new ThreadLocal<SimpleDateFormat>() {
        @Override
        protected SimpleDateFormat initialValue() {
            SimpleDateFormat format = new SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss Z", Locale.US);
            format.setTimeZone(TimeZone.getTimeZone("GMT"));
            return format;
        }
    };

    public interface TrackJsonProvider {
        String getTrackJson(String trackId) throws IOException;
    }

    private XimalayaFeedGenerator() {
    }

    public static String getAlbumUrl(String albumId) {
        return String.format(ALBUM_URL, albumId);
    }

    public static String getFeedUrl(String albumId) {
        return getAlbumUrl(albumId) + "/feed.xml";
    }

    public static String getAlbumIdFromPageUrl(String url) {
        Matcher matcher = ALBUM_ID_PATTERN.matcher(url);
        return matcher.find() ? matcher.group(1) : null;
    }

    public static String getAlbumIdFromFeedUrl(String url) {
        Matcher matcher = FEED_ID_PATTERN.matcher(url);
        return matcher.matches() ? matcher.group(1) : null;
    }

    public static String generateFeed(String albumId, String albumJson, TrackJsonProvider trackJsonProvider)
            throws IOException, JSONException {
        JSONObject response = new JSONObject(albumJson);
        if (response.optInt("ret", -1) != 0) {
            throw new IOException("Could not load Ximalaya album: " + response.optString("msg", ""));
        }
        JSONObject data = response.getJSONObject("data");
        JSONObject album = data.getJSONObject("album");
        final String coverUrl = normalizeUrl(album.optString("coverOrigin", album.optString("coverLarge", "")));

        StringBuilder xml = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        xml.append("<rss version=\"2.0\" xmlns:itunes=\"http://www.itunes.com/dtds/podcast-1.0.dtd\">\n");
        xml.append("<channel>\n");
        appendText(xml, "title", album.optString("title", albumId));
        appendText(xml, "link", getAlbumUrl(album.optString("albumId", albumId)));
        appendText(xml, "description", album.optString("intro", album.optString("shortIntro", "")));
        appendText(xml, "itunes:author", album.optString("nickname", getNickname(data)));
        appendImage(xml, coverUrl);

        JSONObject tracks = data.optJSONObject("tracks");
        JSONArray trackList = tracks == null ? null : tracks.optJSONArray("list");
        if (trackList != null) {
            for (int i = 0; i < trackList.length(); i++) {
                JSONObject track = trackList.optJSONObject(i);
                if (track != null) {
                    appendTrack(xml, track, trackJsonProvider, coverUrl);
                }
            }
        }
        xml.append("</channel>\n</rss>");
        return xml.toString();
    }

    private static void appendTrack(StringBuilder xml, JSONObject track, TrackJsonProvider provider, String coverUrl)
            throws IOException, JSONException {
        String trackId = track.optString("trackId", track.optString("id", ""));
        if (trackId.isEmpty()) {
            return;
        }
        JSONObject trackInfo = new JSONObject(provider.getTrackJson(trackId));
        String audioUrl = firstNonEmpty(trackInfo.optString("play_path_64", ""),
                trackInfo.optString("play_path_32", ""), trackInfo.optString("play_path", ""));
        if (audioUrl.isEmpty()) {
            return;
        }
        xml.append("<item>\n");
        appendText(xml, "title", track.optString("title", trackInfo.optString("title", trackId)));
        appendText(xml, "link", getAlbumUrl(track.optString("albumId", trackInfo.optString("album_id", "")))
                + "?trackId=" + trackId);
        appendText(xml, "guid", trackId);
        appendText(xml, "pubDate", formatPubDate(track.optLong("createdAt", 0)));
        appendText(xml, "description", firstNonEmpty(track.optString("intro", ""),
                trackInfo.optString("intro", "")));
        String trackCover = normalizeUrl(track.optString("coverLarge", ""));
        appendImage(xml, trackCover.isEmpty() ? coverUrl : trackCover);
        long duration = track.optLong("duration", trackInfo.optLong("duration", 0));
        if (duration > 0) {
            appendText(xml, "itunes:duration", Long.toString(duration));
        }
        xml.append("<enclosure url=\"");
        appendEscaped(xml, audioUrl, true);
        xml.append("\" length=\"0\" type=\"audio/mpeg\"/>\n");
        xml.append("</item>\n");
    }

    private static String getNickname(JSONObject data) {
        JSONObject user = data.optJSONObject("user");
        return user == null ? "" : user.optString("nickname", "");
    }

    private static String formatPubDate(long timestamp) {
        if (timestamp <= 0) {
            return "";
        }
        return DATE_FORMAT.get().format(new Date(timestamp));
    }

    private static String normalizeUrl(String url) {
        if (url.startsWith("//")) {
            return "https:" + url;
        }
        if (url.startsWith("http://")) {
            return "https://" + url.substring("http://".length());
        }
        return url;
    }

    private static String firstNonEmpty(String... values) {
        for (String value : values) {
            if (value != null && !value.isEmpty()) {
                return value;
            }
        }
        return "";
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
