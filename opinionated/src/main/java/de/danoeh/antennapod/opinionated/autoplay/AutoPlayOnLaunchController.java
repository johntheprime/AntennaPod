package de.danoeh.antennapod.opinionated.autoplay;

import android.app.Activity;
import android.app.Application;
import android.content.ComponentName;
import android.content.Context;
import android.media.AudioManager;
import android.os.Bundle;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.util.Consumer;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;
import androidx.lifecycle.ProcessLifecycleOwner;
import androidx.media3.session.MediaController;
import androidx.media3.session.SessionToken;
import com.google.common.util.concurrent.ListenableFuture;
import com.google.common.util.concurrent.MoreExecutors;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.playback.base.MediaItemAdapter;
import de.danoeh.antennapod.playback.service.Media3PlaybackService;
import de.danoeh.antennapod.storage.database.DBReader;
import de.danoeh.antennapod.storage.preferences.PlaybackPreferences;
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Maybe;
import io.reactivex.rxjava3.schedulers.Schedulers;
import java.util.List;
import java.util.concurrent.ExecutionException;

public final class AutoPlayOnLaunchController {
    private static final String TAG = "OpinionatedAutoPlay";
    private static boolean processStopped = true;
    private static boolean suppressForegroundAutoPlay = false;
    private static int startedActivities = 0;
    private static boolean initialized = false;

    private AutoPlayOnLaunchController() {
    }

    public static synchronized void initialize(Application application, Class<?> mainActivityClass,
                                               Class<?> splashActivityClass) {
        if (initialized) {
            return;
        }
        initialized = true;
        application.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override
            public void onActivityCreated(@NonNull Activity activity, @Nullable Bundle savedInstanceState) {
            }

            @Override
            public void onActivityStarted(@NonNull Activity activity) {
                if (startedActivities++ == 0
                        && !mainActivityClass.isInstance(activity) && !splashActivityClass.isInstance(activity)) {
                    processStopped = false;
                }
            }

            @Override
            public void onActivityResumed(@NonNull Activity activity) {
            }

            @Override
            public void onActivityPaused(@NonNull Activity activity) {
            }

            @Override
            public void onActivityStopped(@NonNull Activity activity) {
                if (--startedActivities <= 0) {
                    startedActivities = 0;
                    if (activity.isChangingConfigurations()) {
                        suppressForegroundAutoPlay = true;
                    }
                }
            }

            @Override
            public void onActivitySaveInstanceState(@NonNull Activity activity, @NonNull Bundle outState) {
            }

            @Override
            public void onActivityDestroyed(@NonNull Activity activity) {
            }
        });
        ProcessLifecycleOwner.get().getLifecycle().addObserver(new DefaultLifecycleObserver() {
            @Override
            public void onStop(@NonNull LifecycleOwner owner) {
                processStopped = true;
            }
        });
    }

    public static void onMainActivityStarted(Context context) {
        boolean shouldAutoPlay = AutoPlayPreferences.isAutoPlayOnLaunch(context)
                && processStopped && !suppressForegroundAutoPlay;
        processStopped = false;
        suppressForegroundAutoPlay = false;
        if (!shouldAutoPlay) {
            return;
        }
        AutoPlayVolumeRule rule = AutoPlayPreferences.getMatchingVolumeRule(context);
        if (rule != null && rule.isSuppressPlayback()) {
            return;
        }
        float autoPlayVolume = rule != null
                ? rule.getVolumePercent() / 100f
                : AutoPlayPreferences.getAutoPlayVolume(context);
        bindToPlaybackService(context, controller -> {
            if (controller.isPlaying()) {
                return;
            }
            AudioManager audioManager = context.getSystemService(AudioManager.class);
            if (!audioManager.isVolumeFixed()) {
                int maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
                int targetVolume = Math.round(maxVolume * autoPlayVolume);
                if (audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) != targetVolume) {
                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVolume, 0);
                }
            }
            if (controller.getCurrentMediaItem() != null) {
                controller.play();
                return;
            }
            long mediaId = PlaybackPreferences.getCurrentlyPlayingFeedMediaId();
            if (mediaId != PlaybackPreferences.NO_MEDIA_PLAYING) {
                controller.setMediaItem(MediaItemAdapter.fromMediaIdStub(mediaId));
                controller.prepare();
                controller.play();
                return;
            }
            Maybe.fromCallable(() -> {
                List<FeedItem> queue = DBReader.getQueue();
                if (queue.isEmpty() || queue.get(0).getMedia() == null) {
                    return PlaybackPreferences.NO_MEDIA_PLAYING;
                }
                return queue.get(0).getMedia().getId();
            })
                    .filter(id -> id != PlaybackPreferences.NO_MEDIA_PLAYING)
                    .subscribeOn(Schedulers.io())
                    .observeOn(AndroidSchedulers.mainThread())
                    .subscribe(id -> {
                        if (!controller.isPlaying()) {
                            controller.setMediaItem(MediaItemAdapter.fromMediaIdStub(id));
                            controller.prepare();
                            controller.play();
                        }
                    }, error -> Log.e(TAG, Log.getStackTraceString(error)));
        });
    }

    public static void suppressForegroundAutoPlay() {
        suppressForegroundAutoPlay = true;
    }

    private static void bindToPlaybackService(Context context, Consumer<MediaController> consumer) {
        SessionToken sessionToken = new SessionToken(context,
                new ComponentName(context, Media3PlaybackService.class));
        ListenableFuture<MediaController> controllerFuture =
                new MediaController.Builder(context, sessionToken).buildAsync();
        controllerFuture.addListener(() -> {
            MediaController controller = null;
            try {
                controller = controllerFuture.get();
                consumer.accept(controller);
            } catch (ExecutionException | InterruptedException e) {
                e.printStackTrace();
            } finally {
                if (controller != null) {
                    controller.release();
                }
            }
        }, MoreExecutors.directExecutor());
    }
}
