package de.danoeh.antennapod.opinionated.ui;

import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.SwitchPreferenceCompat;
import de.danoeh.antennapod.opinionated.R;
import de.danoeh.antennapod.opinionated.autoplay.AutoPlayPreferences;
import de.danoeh.antennapod.ui.preferences.preference.MaterialListPreference;

final class OpinionatedPlaybackPreferences {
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
    }
}
