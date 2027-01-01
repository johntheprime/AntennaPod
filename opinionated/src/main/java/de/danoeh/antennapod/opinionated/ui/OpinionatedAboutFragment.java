package de.danoeh.antennapod.opinionated.ui;

import android.os.Bundle;
import androidx.preference.Preference;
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
        if (versionPreference != null) {
            forkPreference.setOrder(versionPreference.getOrder() + 1);
        }
        forkPreference.setOnPreferenceClickListener(preference -> {
            IntentUtils.openInBrowser(requireContext(), "https://github.com/johntheprime/AntennaPod");
            return true;
        });
        getPreferenceScreen().addPreference(forkPreference);
    }
}
