package de.danoeh.antennapod.opinionated.ui;

import android.view.View;
import androidx.fragment.app.Fragment;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;
import de.danoeh.antennapod.ui.common.IntentUtils;

public final class OpinionatedUi {
    private OpinionatedUi() {
    }

    public static Fragment createAboutFragment() {
        return new OpinionatedAboutFragment();
    }

    public static Fragment createBugReportFragment() {
        return new OpinionatedBugReportFragment();
    }

    public static void configureMainPreferences(PreferenceFragmentCompat fragment) {
        Preference documentation = fragment.findPreference("prefDocumentation");
        if (documentation != null) {
            documentation.setOnPreferenceClickListener(preference -> {
                IntentUtils.openInBrowser(fragment.requireContext(), "https://github.com/johntheprime/AntennaPod#readme");
                return true;
            });
        }
        Preference forum = fragment.findPreference("prefViewForum");
        if (forum != null) {
            forum.setVisible(false);
        }
        Preference contribute = fragment.findPreference("prefContribute");
        if (contribute != null) {
            contribute.setOnPreferenceClickListener(preference -> {
                IntentUtils.openInBrowser(fragment.requireContext(), "https://github.com/johntheprime/AntennaPod");
                return true;
            });
        }
    }

    public static void addFeedActions(Fragment fragment, View anchor) {
        AddFeedWebsiteAction.attach(fragment, anchor);
    }

    public static void addPlaybackPreferences(PreferenceFragmentCompat fragment) {
        OpinionatedPlaybackPreferences.addTo(fragment);
    }
}
