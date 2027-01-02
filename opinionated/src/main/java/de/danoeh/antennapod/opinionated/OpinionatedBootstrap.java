package de.danoeh.antennapod.opinionated;

import android.app.Application;
import android.content.Context;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.net.common.AntennapodHttpClient;
import de.danoeh.antennapod.net.discovery.PodcastSearcherRegistry;
import de.danoeh.antennapod.opinionated.autoplay.AutoPlayOnLaunchController;
import de.danoeh.antennapod.opinionated.feeds.xiaoyuzhou.XiaoyuzhouFeedInterceptor;
import de.danoeh.antennapod.opinionated.feeds.xiaoyuzhou.XiaoyuzhouPodcastSearcher;
import de.danoeh.antennapod.opinionated.feeds.ximalaya.XimalayaFeedInterceptor;
import de.danoeh.antennapod.opinionated.feeds.ximalaya.XimalayaPodcastSearcher;
import de.danoeh.antennapod.opinionated.ui.WhatsNew;
import de.danoeh.antennapod.playback.base.QueueContinuationRegistry;
import de.danoeh.antennapod.storage.database.DBReader;
import de.danoeh.antennapod.storage.preferences.UserPreferences;
import java.util.List;

public final class OpinionatedBootstrap {
    private static boolean initialized = false;

    private OpinionatedBootstrap() {
    }

    public static synchronized void initialize(Application application, Class<?> mainActivityClass,
                                               Class<?> splashActivityClass) {
        if (initialized) {
            return;
        }
        initialized = true;
        AntennapodHttpClient.addInterceptor(new XiaoyuzhouFeedInterceptor());
        AntennapodHttpClient.addInterceptor(new XimalayaFeedInterceptor());
        PodcastSearcherRegistry.addSearchProvider(new XiaoyuzhouPodcastSearcher(), 0.0f);
        PodcastSearcherRegistry.addSearchProvider(new XimalayaPodcastSearcher(), 0.0f);
        QueueContinuationRegistry.setProvider(currentItem -> {
            if (!UserPreferences.isFollowQueue()) {
                return null;
            }
            List<FeedItem> queue = DBReader.getQueue();
            if (!queue.isEmpty() && queue.get(0).getMedia() != null) {
                return queue.get(0);
            }
            return null;
        });
        AutoPlayOnLaunchController.initialize(application, mainActivityClass, splashActivityClass);
    }

    public static void onMainActivityStarted(Context context) {
        WhatsNew.showIfNeeded(context);
        AutoPlayOnLaunchController.onMainActivityStarted(context);
    }

    public static void onMainActivityRestarting() {
        AutoPlayOnLaunchController.suppressForegroundAutoPlay();
    }
}
