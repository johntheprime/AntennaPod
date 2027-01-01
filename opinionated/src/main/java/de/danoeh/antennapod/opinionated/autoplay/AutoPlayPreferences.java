package de.danoeh.antennapod.opinionated.autoplay;

import android.content.Context;
import android.content.SharedPreferences;
import androidx.preference.PreferenceManager;

public final class AutoPlayPreferences {
    public static final String PREF_AUTO_PLAY_ON_LAUNCH = "prefAutoPlayOnLaunch";
    public static final String PREF_AUTO_PLAY_VOLUME = "prefAutoPlayVolume";
    private static final String DEFAULT_VOLUME = "50";

    private AutoPlayPreferences() {
    }

    public static boolean isAutoPlayOnLaunch(Context context) {
        return getPreferences(context).getBoolean(PREF_AUTO_PLAY_ON_LAUNCH, false);
    }

    public static float getAutoPlayVolume(Context context) {
        return Integer.parseInt(getPreferences(context).getString(PREF_AUTO_PLAY_VOLUME, DEFAULT_VOLUME)) / 100f;
    }

    private static SharedPreferences getPreferences(Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context);
    }
}
