package de.danoeh.antennapod.opinionated.autoplay;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;
import androidx.preference.PreferenceManager;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

public final class AutoPlayPreferences {
    public static final String PREF_AUTO_PLAY_ON_LAUNCH = "prefAutoPlayOnLaunch";
    public static final String PREF_AUTO_PLAY_VOLUME = "prefAutoPlayVolume";
    public static final String PREF_AUTO_PLAY_VOLUME_RULES = "prefAutoPlayVolumeRules";
    private static final String DEFAULT_VOLUME = "50";
    private static final String TAG = "OpinionatedAutoPlay";
    private static final int MINUTES_PER_DAY = 24 * 60;
    private static final int INVALID_TIME = -1;

    private AutoPlayPreferences() {
    }

    public static boolean isAutoPlayOnLaunch(Context context) {
        return getPreferences(context).getBoolean(PREF_AUTO_PLAY_ON_LAUNCH, false);
    }

    public static float getAutoPlayVolume(Context context) {
        return Integer.parseInt(getPreferences(context).getString(PREF_AUTO_PLAY_VOLUME, DEFAULT_VOLUME)) / 100f;
    }

    public static List<AutoPlayVolumeRule> getVolumeRules(Context context) {
        List<AutoPlayVolumeRule> rules = new ArrayList<>();
        String raw = getPreferences(context).getString(PREF_AUTO_PLAY_VOLUME_RULES, null);
        if (raw == null) {
            return rules;
        }
        try {
            JSONArray array = new JSONArray(raw);
            for (int index = 0; index < array.length(); index++) {
                JSONObject object = array.optJSONObject(index);
                if (object == null) {
                    continue;
                }
                int start = parseTimeMinutes(object.optString("start"), INVALID_TIME);
                int end = parseTimeMinutes(object.optString("end"), INVALID_TIME);
                int volume = object.optInt("volume", -2);
                if (start >= 0 && end >= 0 && isValidVolume(volume)) {
                    rules.add(new AutoPlayVolumeRule(start, end, volume));
                }
            }
        } catch (JSONException e) {
            Log.w(TAG, "Could not read auto-play volume rules", e);
        }
        return rules;
    }

    public static void saveVolumeRules(Context context, List<AutoPlayVolumeRule> rules) {
        JSONArray array = new JSONArray();
        for (AutoPlayVolumeRule rule : rules) {
            JSONObject object = new JSONObject();
            try {
                object.put("start", formatTimeMinutes(rule.getStartMinutes()));
                object.put("end", formatTimeMinutes(rule.getEndMinutes()));
                object.put("volume", rule.getVolumePercent());
                array.put(object);
            } catch (JSONException e) {
                Log.w(TAG, "Could not write auto-play volume rule", e);
            }
        }
        getPreferences(context).edit().putString(PREF_AUTO_PLAY_VOLUME_RULES, array.toString()).apply();
    }

    public static AutoPlayVolumeRule getMatchingVolumeRule(Context context, int minuteOfDay) {
        AutoPlayVolumeRule match = null;
        for (AutoPlayVolumeRule rule : getVolumeRules(context)) {
            if (rule.matches(minuteOfDay)) {
                match = rule;
            }
        }
        return match;
    }

    public static AutoPlayVolumeRule getMatchingVolumeRule(Context context) {
        Calendar now = Calendar.getInstance();
        int minuteOfDay = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);
        return getMatchingVolumeRule(context, minuteOfDay);
    }

    public static int parseTimeMinutes(String value, int fallbackMinutes) {
        if (value == null) {
            return fallbackMinutes;
        }
        String[] parts = value.split(":", -1);
        if (parts.length != 2) {
            return fallbackMinutes;
        }
        try {
            int hours = Integer.parseInt(parts[0]);
            int minutes = Integer.parseInt(parts[1]);
            if (hours < 0 || hours > 23 || minutes < 0 || minutes > 59) {
                return fallbackMinutes;
            }
            return hours * 60 + minutes;
        } catch (NumberFormatException e) {
            return fallbackMinutes;
        }
    }

    public static String formatTimeMinutes(int minutes) {
        int normalized = ((minutes % MINUTES_PER_DAY) + MINUTES_PER_DAY) % MINUTES_PER_DAY;
        return String.format(Locale.US, "%02d:%02d", normalized / 60, normalized % 60);
    }

    private static boolean isValidVolume(int volume) {
        return volume == AutoPlayVolumeRule.SUPPRESS || (volume >= 0 && volume <= 100);
    }

    private static SharedPreferences getPreferences(Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context);
    }
}
