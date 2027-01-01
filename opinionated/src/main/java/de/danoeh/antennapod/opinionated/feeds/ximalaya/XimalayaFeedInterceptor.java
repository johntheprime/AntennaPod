package de.danoeh.antennapod.opinionated.feeds.ximalaya;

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

public class XimalayaFeedInterceptor implements Interceptor {
    @Override
    public Response intercept(Chain chain) throws IOException {
        Request request = chain.request();
        String albumId = XimalayaFeedGenerator.getAlbumIdFromFeedUrl(request.url().toString());
        if (albumId == null) {
            return chain.proceed(request);
        }

        String albumJson = execute("https://mobile.ximalaya.com/mobile/v1/album?albumId=" + albumId);
        String feed;
        try {
            feed = XimalayaFeedGenerator.generateFeed(albumId, albumJson, this::executeTrackRequest);
        } catch (JSONException e) {
            throw new IOException("Could not parse Ximalaya album data", e);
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

    private String executeTrackRequest(String trackId) throws IOException {
        return execute("https://m.ximalaya.com/tracks/" + trackId + ".json");
    }

    private String execute(String url) throws IOException {
        Request request = new Request.Builder().url(url).build();
        try (Response response = AntennapodHttpClient.getHttpClient().newCall(request).execute()) {
            if (!response.isSuccessful() || response.body() == null) {
                throw new IOException("Could not load Ximalaya data: " + response.code());
            }
            return response.body().string();
        }
    }
}
