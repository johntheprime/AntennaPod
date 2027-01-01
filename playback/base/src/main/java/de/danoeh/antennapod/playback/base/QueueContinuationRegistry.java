package de.danoeh.antennapod.playback.base;

import de.danoeh.antennapod.model.feed.FeedItem;

public final class QueueContinuationRegistry {
    public interface Provider {
        FeedItem getNextItem(FeedItem currentItem);
    }

    private static volatile Provider provider;

    private QueueContinuationRegistry() {
    }

    public static void setProvider(Provider newProvider) {
        provider = newProvider;
    }

    public static FeedItem getNextItem(FeedItem currentItem) {
        Provider currentProvider = provider;
        return currentProvider == null ? null : currentProvider.getNextItem(currentItem);
    }
}
