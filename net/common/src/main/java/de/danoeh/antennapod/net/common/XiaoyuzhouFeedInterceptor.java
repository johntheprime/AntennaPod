package de.danoeh.antennapod.net.common;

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
        String podcastId = XiaoyuzhouFeedGenerator.getPodcastIdFromFeedUrl(request.url().toString());
        if (podcastId == null) {
            return chain.proceed(request);
        }

        Request pageRequest = new Request.Builder().url(XiaoyuzhouFeedGenerator.getPodcastUrl(podcastId)).build();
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
