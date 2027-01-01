package de.danoeh.antennapod.opinionated.ui;

import android.content.Context;
import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.SwitchPreferenceCompat;
import de.danoeh.antennapod.opinionated.R;
import de.danoeh.antennapod.opinionated.autoplay.AutoPlayPreferences;
import de.danoeh.antennapod.opinionated.autoplay.AutoPlayVolumeRule;
import de.danoeh.antennapod.ui.preferences.preference.MaterialListPreference;
import java.util.List;

final class OpinionatedPlaybackPreferences {
    private static final String PREF_AUTO_PLAY_VOLUME_SCHEDULE = "prefAutoPlayVolumeSchedule";
    private static final String[] VOLUME_VALUES = {"25", "50", "75", "100"};

    private OpinionatedPlaybackPreferences() {
    }

    static void addTo(PreferenceFragmentCompat fragment) {
        PreferenceCategory category = new PreferenceCategory(fragment.requireContext());
        category.setTitle(R.string.opinionated_pref_app_start_category);
        Preference interruptionPreference = fragment.findPreference("prefPauseOnHeadsetDisconnect");
        if (interruptionPreference != null && interruptionPreference.getParent() != null) {
            category.setOrder(interruptionPreference.getParent().getOrder() + 1);
        }
        fragment.getPreferenceScreen().addPreference(category);

        SwitchPreferenceCompat autoPlay = new SwitchPreferenceCompat(fragment.requireContext());
        autoPlay.setKey(AutoPlayPreferences.PREF_AUTO_PLAY_ON_LAUNCH);
        autoPlay.setDefaultValue(false);
        autoPlay.setTitle(R.string.opinionated_pref_auto_play_on_launch_title);
        autoPlay.setSummary(R.string.opinionated_pref_auto_play_on_launch_sum);
        category.addPreference(autoPlay);

        MaterialListPreference volume = new MaterialListPreference(fragment.requireContext());
        volume.setKey(AutoPlayPreferences.PREF_AUTO_PLAY_VOLUME);
        volume.setDefaultValue("50");
        volume.setTitle(R.string.opinionated_pref_auto_play_volume_title);
        volume.setSummary(R.string.opinionated_pref_auto_play_volume_sum);
        String[] entries = new String[VOLUME_VALUES.length];
        for (int index = 0; index < VOLUME_VALUES.length; index++) {
            entries[index] = fragment.getString(R.string.opinionated_pref_auto_play_volume_percent,
                    Integer.parseInt(VOLUME_VALUES[index]));
        }
        volume.setEntries(entries);
        volume.setEntryValues(VOLUME_VALUES);
        category.addPreference(volume);
        volume.setDependency(AutoPlayPreferences.PREF_AUTO_PLAY_ON_LAUNCH);

        Preference schedule = new Preference(fragment.requireContext());
        schedule.setKey(PREF_AUTO_PLAY_VOLUME_SCHEDULE);
        schedule.setTitle(R.string.opinionated_pref_auto_play_volume_schedule_title);
        category.addPreference(schedule);
        schedule.setDependency(AutoPlayPreferences.PREF_AUTO_PLAY_ON_LAUNCH);
        updateScheduleSummary(schedule);
        schedule.setOnPreferenceClickListener(preference -> {
            AutoPlayVolumeScheduleDialogFragment.show(fragment.getParentFragmentManager());
            return true;
        });
        fragment.getParentFragmentManager().setFragmentResultListener(
                AutoPlayVolumeScheduleDialogFragment.RESULT_KEY, fragment,
                (requestKey, result) -> updateScheduleSummary(schedule));
    }

    static void updateScheduleSummary(Preference preference) {
        Context context = preference.getContext();
        List<AutoPlayVolumeRule> rules = AutoPlayPreferences.getVolumeRules(context);
        if (rules.isEmpty()) {
            preference.setSummary(R.string.opinionated_pref_auto_play_volume_schedule_none);
            return;
        }
        StringBuilder summary = new StringBuilder();
        for (AutoPlayVolumeRule rule : rules) {
            if (summary.length() > 0) {
                summary.append('\n');
            }
            summary.append(describeRule(context, rule));
        }
        preference.setSummary(summary.toString());
    }

    static String describeRule(Context context, AutoPlayVolumeRule rule) {
        String volume = rule.isSuppressPlayback()
                ? context.getString(R.string.opinionated_pref_auto_play_volume_suppress)
                : context.getString(R.string.opinionated_pref_auto_play_volume_percent, rule.getVolumePercent());
        return context.getString(R.string.opinionated_pref_auto_play_volume_schedule_rule,
                AutoPlayPreferences.formatTimeMinutes(rule.getStartMinutes()),
                AutoPlayPreferences.formatTimeMinutes(rule.getEndMinutes()),
                volume);
    }
}
