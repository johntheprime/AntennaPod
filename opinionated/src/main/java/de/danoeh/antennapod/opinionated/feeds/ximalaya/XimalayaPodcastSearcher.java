package de.danoeh.antennapod.opinionated.feeds.ximalaya;

import de.danoeh.antennapod.net.discovery.PodcastSearchResult;
import de.danoeh.antennapod.net.discovery.PodcastSearcher;
import io.reactivex.rxjava3.core.Single;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public class XimalayaPodcastSearcher implements PodcastSearcher {
    public XimalayaPodcastSearcher() {
    }

    @Override
    public Single<List<PodcastSearchResult>> search(String query) {
        return Single.just(new ArrayList<>());
    }

    @Override
    public Single<String> lookupUrl(String url) {
        return Single.fromCallable(() -> {
            String albumId = XimalayaFeedGenerator.getAlbumIdFromPageUrl(url);
            if (albumId == null) {
                throw new IOException("Not a Ximalaya album URL");
            }
            return XimalayaFeedGenerator.getFeedUrl(albumId);
        });
    }

    @Override
    public boolean urlNeedsLookup(String url) {
        return !url.contains("/feed.xml")
                && XimalayaFeedGenerator.getAlbumIdFromPageUrl(url) != null;
    }

    @Override
    public String getName() {
        return "Ximalaya";
    }
}
