package de.danoeh.antennapod.opinionated.ui;

import android.os.Bundle;
import androidx.preference.Preference;
import androidx.preference.PreferenceScreen;
import de.danoeh.antennapod.opinionated.R;
import de.danoeh.antennapod.ui.common.IntentUtils;
import de.danoeh.antennapod.ui.preferences.screen.about.AboutFragment;

public class OpinionatedAboutFragment extends AboutFragment {
    @Override
    public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
        super.onCreatePreferences(savedInstanceState, rootKey);
        Preference forkPreference = new Preference(requireContext());
        forkPreference.setKey("about_opinionated");
        forkPreference.setTitle(R.string.opinionated_about_title);
        forkPreference.setSummary(R.string.opinionated_about_summary);
        forkPreference.setIcon(R.drawable.ic_info);
        Preference versionPreference = findPreference("about_version");
        int forkOrder = 0;
        if (versionPreference != null) {
            forkOrder = versionPreference.getOrder() + 1;
            PreferenceScreen screen = getPreferenceScreen();
            for (int index = 0; index < screen.getPreferenceCount(); index++) {
                Preference preference = screen.getPreference(index);
                if (preference != versionPreference && preference.getOrder() >= forkOrder) {
                    preference.setOrder(preference.getOrder() + 2);
                }
            }
        }
        forkPreference.setOrder(forkOrder);
        forkPreference.setOnPreferenceClickListener(preference -> {
            IntentUtils.openInBrowser(requireContext(), "https://github.com/johntheprime/AntennaPod");
            return true;
        });
        getPreferenceScreen().addPreference(forkPreference);

        Preference whatsNewPreference = new Preference(requireContext());
        whatsNewPreference.setKey("about_opinionated_whats_new");
        whatsNewPreference.setTitle(R.string.opinionated_whats_new_pref_title);
        String currentVersion = WhatsNew.getCurrentVersion(requireContext());
        if (!currentVersion.isEmpty()) {
            whatsNewPreference.setSummary(
                    getString(R.string.opinionated_whats_new_pref_summary, currentVersion));
        }
        whatsNewPreference.setIcon(R.drawable.ic_info);
        whatsNewPreference.setOrder(forkOrder + 1);
        whatsNewPreference.setOnPreferenceClickListener(preference -> {
            WhatsNew.showCurrentReleaseNotes(requireContext());
            return true;
        });
        getPreferenceScreen().addPreference(whatsNewPreference);
    }
}
