package de.danoeh.antennapod.opinionated.feeds.xiaoyuzhou;

import de.danoeh.antennapod.net.common.AntennapodHttpClient;
import de.danoeh.antennapod.net.discovery.PodcastSearchResult;
import de.danoeh.antennapod.net.discovery.PodcastSearcher;
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.schedulers.Schedulers;
import okhttp3.Request;
import okhttp3.Response;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class XiaoyuzhouPodcastSearcher implements PodcastSearcher {
    private static final String ITUNES_API_URL = "https://itunes.apple.com/search?media=podcast&limit=20&term=%s";
    private static final Pattern PODCAST_URL_PATTERN = Pattern.compile(
            "https://www\\.xiaoyuzhoufm\\.com/podcast/([a-zA-Z0-9]+)", Pattern.CASE_INSENSITIVE);

    public XiaoyuzhouPodcastSearcher() {
    }

    @Override
    public Single<List<PodcastSearchResult>> search(String query) {
        return Single.fromCallable(() -> searchPodcasts(query))
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread());
    }

    private List<PodcastSearchResult> searchPodcasts(String query) throws IOException, JSONException {
        String encodedQuery;
        try {
            encodedQuery = URLEncoder.encode(query, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            encodedQuery = query;
        }
        JSONObject result = new JSONObject(execute(String.format(ITUNES_API_URL, encodedQuery)));
        JSONArray results = result.getJSONArray("results");
        List<PodcastSearchResult> podcasts = new ArrayList<>();
        for (int i = 0; i < results.length(); i++) {
            JSONObject podcastJson = results.getJSONObject(i);
            String feedUrl = podcastJson.optString("feedUrl", "");
            if (!feedUrl.startsWith("https://feed.xyzfm.space/")
                    && !feedUrl.startsWith("http://feed.xyzfm.space/")) {
                continue;
            }
            String applePageUrl = podcastJson.optString("collectionViewUrl", "");
            if (applePageUrl.isEmpty()) {
                continue;
            }
            String podcastId = getPodcastIdFromApplePage(execute(applePageUrl));
            if (podcastId == null) {
                continue;
            }
            podcasts.add(new PodcastSearchResult(
                    podcastJson.optString("collectionName", "Unknown"),
                    podcastJson.optString("artworkUrl600", podcastJson.optString("artworkUrl100", "")),
                    XiaoyuzhouFeedGenerator.getFeedUrl(podcastId),
                    podcastJson.optString("artistName", "Unknown")));
        }
        return podcasts;
    }

    private String getPodcastIdFromApplePage(String html) {
        Matcher matcher = PODCAST_URL_PATTERN.matcher(html);
        return matcher.find() ? matcher.group(1) : null;
    }

    private String execute(String url) throws IOException {
        Request request = new Request.Builder()
                .url(url)
                .addHeader("X-Internal-Fetch", "true")
                .build();
        try (Response response = AntennapodHttpClient.getHttpClient().newCall(request).execute()) {
            if (!response.isSuccessful() || response.body() == null) {
                throw new IOException("Could not load Xiaoyuzhou search data: " + response.code());
            }
            return response.body().string();
        }
    }

    @Override
    public Single<String> lookupUrl(String url) {
        return Single.fromCallable(() -> {
            String podcastId = XiaoyuzhouFeedGenerator.getPodcastIdFromPageUrl(url);
            if (podcastId != null) {
                return XiaoyuzhouFeedGenerator.getFeedUrl(podcastId);
            }
            String episodeId = XiaoyuzhouFeedGenerator.getEpisodeIdFromPageUrl(url);
            if (episodeId == null) {
                throw new IOException("Not a Xiaoyuzhou URL");
            }
            String html = execute(XiaoyuzhouFeedGenerator.getEpisodeUrl(episodeId));
            String episodePodcastId = XiaoyuzhouFeedGenerator.getPodcastIdFromEpisodePage(html);
            if (episodePodcastId.isEmpty()) {
                throw new IOException("Could not find podcast for Xiaoyuzhou episode");
            }
            return XiaoyuzhouFeedGenerator.getFeedUrl(episodePodcastId);
        });
    }

    @Override
    public boolean urlNeedsLookup(String url) {
        return !url.contains("/feed.xml")
                && (XiaoyuzhouFeedGenerator.getPodcastIdFromPageUrl(url) != null
                || XiaoyuzhouFeedGenerator.getEpisodeIdFromPageUrl(url) != null);
    }

    @Override
    public String getName() {
        return "Xiaoyuzhou";
    }
}
