package de.danoeh.antennapod.opinionated.feeds.xiaoyuzhou;

import de.danoeh.antennapod.net.common.AntennapodHttpClient;
import okhttp3.Interceptor;
import okhttp3.MediaType;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.json.JSONException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

public class XiaoyuzhouFeedInterceptor implements Interceptor {
    @Override
    public Response intercept(Chain chain) throws IOException {
        Request request = chain.request();
        if (request.header("X-Internal-Fetch") != null) {
            return chain.proceed(request);
        }
        String podcastId = XiaoyuzhouFeedGenerator.getPodcastIdFromFeedUrl(request.url().toString());
        if (podcastId != null) {
            return handlePodcastFeed(chain, request, podcastId);
        }

        String episodeId = XiaoyuzhouFeedGenerator.getEpisodeIdFromPageUrl(request.url().toString());
        if (episodeId != null) {
            return handleEpisodeFeed(request, episodeId);
        }

        return chain.proceed(request);
    }

    private Response handlePodcastFeed(Chain chain, Request request, String podcastId) throws IOException {
        Request pageRequest = new Request.Builder()
                .url(XiaoyuzhouFeedGenerator.getPodcastUrl(podcastId))
                .addHeader("X-Internal-Fetch", "true")
                .build();
        String html;
        try (Response pageResponse = AntennapodHttpClient.getHttpClient().newCall(pageRequest).execute()) {
            if (!pageResponse.isSuccessful() || pageResponse.body() == null) {
                throw new IOException("Could not load Xiaoyuzhou podcast page: " + pageResponse.code());
            }
            html = pageResponse.body().string();
        }

        String feed;
        try {
            feed = XiaoyuzhouFeedGenerator.generateFeed(podcastId, html);
        } catch (JSONException e) {
            throw new IOException("Could not parse Xiaoyuzhou podcast page", e);
        }
        return buildFeedResponse(request, feed);
    }

    private Response handleEpisodeFeed(Request request, String episodeId) throws IOException {
        Request pageRequest = new Request.Builder()
                .url(XiaoyuzhouFeedGenerator.getEpisodeUrl(episodeId))
                .addHeader("X-Internal-Fetch", "true")
                .build();
        String html;
        try (Response pageResponse = AntennapodHttpClient.getHttpClient().newCall(pageRequest).execute()) {
            if (!pageResponse.isSuccessful() || pageResponse.body() == null) {
                throw new IOException("Could not load Xiaoyuzhou episode page: " + pageResponse.code());
            }
            html = pageResponse.body().string();
        }

        String feed;
        try {
            feed = XiaoyuzhouFeedGenerator.generateEpisodeFeed(episodeId, html);
        } catch (JSONException e) {
            throw new IOException("Could not parse Xiaoyuzhou episode page", e);
        }
        return buildFeedResponse(request, feed);
    }

    private Response buildFeedResponse(Request request, String feed) {
        return new Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body(ResponseBody.create(feed.getBytes(StandardCharsets.UTF_8),
                        MediaType.parse("application/rss+xml; charset=utf-8")))
                .build();
    }
}
