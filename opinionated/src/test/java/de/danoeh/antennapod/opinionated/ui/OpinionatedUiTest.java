package de.danoeh.antennapod.opinionated.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;
import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.PreferenceManager;
import androidx.preference.PreferenceScreen;
import androidx.preference.SwitchPreferenceCompat;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import de.danoeh.antennapod.opinionated.R;
import de.danoeh.antennapod.opinionated.autoplay.AutoPlayPreferences;
import de.danoeh.antennapod.opinionated.autoplay.AutoPlayVolumeRule;
import de.danoeh.antennapod.storage.preferences.UserPreferences;
import de.danoeh.antennapod.ui.appstartintent.OnlineFeedviewActivityStarter;
import de.danoeh.antennapod.ui.preferences.preference.MaterialListPreference;
import java.util.Arrays;
import java.util.List;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowActivity;
import org.robolectric.shadows.ShadowDialog;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
public class OpinionatedUiTest {

    public static class TestActivity extends AppCompatActivity {
        private int fragmentContainerId;

        @Override
        protected void onCreate(@Nullable Bundle savedInstanceState) {
            setTheme(de.danoeh.antennapod.ui.common.R.style.Theme_AntennaPod_Light);
            super.onCreate(savedInstanceState);
            FrameLayout fragmentContainer = new FrameLayout(this);
            fragmentContainerId = View.generateViewId();
            fragmentContainer.setId(fragmentContainerId);
            setContentView(fragmentContainer);
        }

        int getFragmentContainerId() {
            return fragmentContainerId;
        }
    }

    @Before
    public void setUp() {
        UserPreferences.init(RuntimeEnvironment.getApplication());
        PreferenceManager.getDefaultSharedPreferences(RuntimeEnvironment.getApplication())
                .edit().clear().commit();
    }

    @Test
    public void playbackPreferencesAddCategoryInExpectedPlace() {
        PlaybackTestFragment fragment = new PlaybackTestFragment();
        launch(fragment);

        PreferenceScreen screen = fragment.getPreferenceScreen();
        assertEquals(5, screen.getPreferenceCount());
        PreferenceCategory category = (PreferenceCategory) screen.getPreference(1);
        assertEquals(fragment.getString(R.string.opinionated_pref_app_start_category), category.getTitle());
        assertEquals(3, category.getPreferenceCount());

        SwitchPreferenceCompat autoPlay = (SwitchPreferenceCompat) category.getPreference(0);
        assertEquals(AutoPlayPreferences.PREF_AUTO_PLAY_ON_LAUNCH, autoPlay.getKey());
        assertEquals(fragment.getString(R.string.opinionated_pref_auto_play_on_launch_title), autoPlay.getTitle());
        assertEquals(fragment.getString(R.string.opinionated_pref_auto_play_on_launch_sum), autoPlay.getSummary());
        assertFalse(autoPlay.isChecked());

        MaterialListPreference volume = (MaterialListPreference) category.getPreference(1);
        assertEquals(AutoPlayPreferences.PREF_AUTO_PLAY_VOLUME, volume.getKey());
        assertEquals(AutoPlayPreferences.PREF_AUTO_PLAY_ON_LAUNCH, volume.getDependency());
        assertEquals("50", volume.getValue());
        assertEquals(Arrays.asList("25%", "50%", "75%", "100%"), Arrays.asList(volume.getEntries()));
        assertEquals(Arrays.asList("25", "50", "75", "100"), Arrays.asList(volume.getEntryValues()));
        assertEquals("Adjusts the volume for automatic playback: 50%", volume.getSummary().toString());

        Preference schedule = category.getPreference(2);
        assertEquals("prefAutoPlayVolumeSchedule", schedule.getKey());
        assertEquals(AutoPlayPreferences.PREF_AUTO_PLAY_ON_LAUNCH, schedule.getDependency());
        assertEquals(fragment.getString(R.string.opinionated_pref_auto_play_volume_schedule_title),
                schedule.getTitle());
        assertEquals(fragment.getString(R.string.opinionated_pref_auto_play_volume_schedule_none),
                schedule.getSummary());
    }

    @Test
    public void playbackPreferencesSummarizeVolumeRules() {
        AutoPlayPreferences.saveVolumeRules(RuntimeEnvironment.getApplication(), Arrays.asList(
                new AutoPlayVolumeRule(22 * 60, 7 * 60, AutoPlayVolumeRule.SUPPRESS),
                new AutoPlayVolumeRule(7 * 60, 22 * 60, 37)));
        PlaybackTestFragment fragment = new PlaybackTestFragment();
        launch(fragment);

        PreferenceCategory category = (PreferenceCategory) fragment.getPreferenceScreen().getPreference(1);
        Preference schedule = category.getPreference(2);
        assertEquals("22:00–07:00: Do not play\n07:00–22:00: 37%", schedule.getSummary().toString());
    }

    @Test
    public void aboutFragmentInsertsForkEntryAfterVersion() {
        OpinionatedAboutFragment fragment = new OpinionatedAboutFragment();
        launch(fragment);

        PreferenceScreen screen = fragment.getPreferenceScreen();
        int versionIndex = indexOfKey(screen, "about_version");
        int forkIndex = indexOfKey(screen, "about_opinionated");
        int whatsNewIndex = indexOfKey(screen, "about_opinionated_whats_new");
        int contributorsIndex = indexOfKey(screen, "about_contributors");
        assertTrue(versionIndex >= 0);
        assertEquals(versionIndex + 1, forkIndex);
        assertEquals(forkIndex + 1, whatsNewIndex);
        assertEquals(whatsNewIndex + 1, contributorsIndex);

        Preference forkPreference = screen.findPreference("about_opinionated");
        assertNotNull(forkPreference);
        assertEquals(fragment.getString(R.string.opinionated_about_title), forkPreference.getTitle());
        assertEquals(fragment.getString(R.string.opinionated_about_summary), forkPreference.getSummary());
        assertNotNull(forkPreference.getIcon());
        assertNotNull(forkPreference.getOnPreferenceClickListener());

        Preference whatsNewPreference = screen.findPreference("about_opinionated_whats_new");
        assertNotNull(whatsNewPreference);
        assertEquals(fragment.getString(R.string.opinionated_whats_new_pref_title),
                whatsNewPreference.getTitle());
        assertNotNull(whatsNewPreference.getIcon());
        assertNotNull(whatsNewPreference.getOnPreferenceClickListener());
        whatsNewPreference.getOnPreferenceClickListener().onPreferenceClick(whatsNewPreference);
        assertTrue(ShadowDialog.getLatestDialog().isShowing());
    }

    @Test
    public void whatsNewLoadsReleaseNotesAndParsesVersion() {
        Context context = RuntimeEnvironment.getApplication();
        assertEquals("1.0.7", WhatsNew.toSemver("1.0.7+upstream.3.13.0-beta4"));
        List<String> notes = WhatsNew.getReleaseNotes(context, "1.0.7");
        assertFalse(notes.isEmpty());
        assertTrue(notes.get(0).contains("What's new"));
        assertTrue(WhatsNew.getReleaseNotes(context, "9.9.9").isEmpty());
    }

    @Test
    public void mainPreferencesPointToFork() {
        MainPreferencesTestFragment fragment = new MainPreferencesTestFragment();
        TestActivity activity = launch(fragment);

        Preference forum = fragment.findPreference("prefViewForum");
        assertNotNull(forum);
        assertFalse(forum.isVisible());

        Preference documentation = fragment.findPreference("prefDocumentation");
        assertNotNull(documentation);
        documentation.getOnPreferenceClickListener().onPreferenceClick(documentation);
        ShadowActivity shadowActivity = Shadows.shadowOf(activity);
        Intent documentationIntent = shadowActivity.getNextStartedActivity();
        assertEquals(Intent.ACTION_VIEW, documentationIntent.getAction());
        assertEquals("https://github.com/johntheprime/AntennaPod#readme",
                documentationIntent.getDataString());

        Preference contribute = fragment.findPreference("prefContribute");
        assertNotNull(contribute);
        contribute.getOnPreferenceClickListener().onPreferenceClick(contribute);
        Intent contributeIntent = shadowActivity.getNextStartedActivity();
        assertEquals(Intent.ACTION_VIEW, contributeIntent.getAction());
        assertEquals("https://github.com/johntheprime/AntennaPod",
                contributeIntent.getDataString());
    }

    @Test
    public void bugReportFragmentUsesForkMessageAndGithubLink() {
        OpinionatedBugReportFragment fragment = new OpinionatedBugReportFragment();
        TestActivity activity = launch(fragment);

        View root = fragment.requireView();
        TextView message = root.findViewById(de.danoeh.antennapod.ui.preferences.R.id.userMessageLabel);
        assertEquals(fragment.getString(R.string.opinionated_report_bug_message), message.getText().toString());
        assertEquals(View.GONE,
                root.findViewById(de.danoeh.antennapod.ui.preferences.R.id.openForumButton).getVisibility());

        root.findViewById(de.danoeh.antennapod.ui.preferences.R.id.openGithubButton).performClick();
        Intent intent = Shadows.shadowOf(activity).getNextStartedActivity();
        assertEquals(Intent.ACTION_VIEW, intent.getAction());
        assertEquals("https://github.com/johntheprime/AntennaPod/issues", intent.getDataString());
    }

    @Test
    public void addFeedWebsiteActionInsertsButtonAndShowsDialog() {
        Fragment fragment = new Fragment();
        TestActivity activity = launch(fragment);
        LinearLayout parent = new LinearLayout(activity);
        View anchor = new TextView(activity);
        parent.addView(anchor);

        OpinionatedUi.addFeedActions(fragment, anchor);
        assertEquals(2, parent.getChildCount());
        View button = parent.getChildAt(0);
        assertEquals(anchor, parent.getChildAt(1));
        assertEquals(fragment.getString(R.string.opinionated_add_podcast_by_website_url),
                ((TextView) button).getText().toString());

        button.performClick();
        android.app.Dialog dialog = ShadowDialog.getLatestDialog();
        assertTrue(dialog.isShowing());
        TextInputEditText input = dialog.findViewById(de.danoeh.antennapod.ui.common.R.id.textInput);
        TextInputLayout inputLayout = dialog.findViewById(de.danoeh.antennapod.ui.common.R.id.textInputLayout);
        assertNotNull(input);
        assertNotNull(inputLayout);

        input.setText("not a url");
        dialog.findViewById(android.R.id.button1).performClick();
        assertNotNull(inputLayout.getError());
        assertNull(Shadows.shadowOf(activity).getNextStartedActivity());

        input.setText("https://example.com/podcast");
        assertTrue(inputLayout.getError() == null || inputLayout.getError().length() == 0);
        dialog.findViewById(android.R.id.button1).performClick();
        Intent intent = Shadows.shadowOf(activity).getNextStartedActivity();
        assertNotNull(intent);
        assertEquals(OnlineFeedviewActivityStarter.INTENT, intent.getAction());
        assertEquals("https://example.com/podcast",
                intent.getStringExtra(OnlineFeedviewActivityStarter.ARG_FEEDURL));
        assertTrue(intent.getBooleanExtra(OnlineFeedviewActivityStarter.ARG_WAS_MANUAL_URL, false));
        assertFalse(dialog.isShowing());
    }

    @Test
    public void addFeedWebsiteActionPrefillsHttpClipboardUrl() {
        Fragment fragment = new Fragment();
        TestActivity activity = launch(fragment);
        ClipboardManager clipboard = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
        clipboard.setPrimaryClip(ClipData.newPlainText("url", "  https://example.org/feed  "));
        LinearLayout parent = new LinearLayout(activity);
        View anchor = new TextView(activity);
        parent.addView(anchor);

        OpinionatedUi.addFeedActions(fragment, anchor);
        parent.getChildAt(0).performClick();

        android.app.Dialog dialog = ShadowDialog.getLatestDialog();
        TextInputEditText input = dialog.findViewById(de.danoeh.antennapod.ui.common.R.id.textInput);
        assertEquals("https://example.org/feed", input.getText().toString());
    }

    private static int indexOfKey(PreferenceScreen screen, String key) {
        for (int i = 0; i < screen.getPreferenceCount(); i++) {
            if (key.equals(screen.getPreference(i).getKey())) {
                return i;
            }
        }
        return -1;
    }

    private static <T extends Fragment> TestActivity launch(T fragment) {
        ActivityController<TestActivity> controller =
                Robolectric.buildActivity(TestActivity.class).setup();
        TestActivity activity = controller.get();
        activity.getSupportFragmentManager().beginTransaction()
                .replace(activity.getFragmentContainerId(), fragment)
                .commitNow();
        return activity;
    }

    public static class PlaybackTestFragment extends PreferenceFragmentCompat {
        @Override
        public void onCreatePreferences(@Nullable Bundle savedInstanceState, @Nullable String rootKey) {
            addPreferencesFromResource(de.danoeh.antennapod.ui.preferences.R.xml.preferences_playback);
            OpinionatedUi.addPlaybackPreferences(this);
        }
    }

    public static class MainPreferencesTestFragment extends PreferenceFragmentCompat {
        @Override
        public void onCreatePreferences(@Nullable Bundle savedInstanceState, @Nullable String rootKey) {
            addPreferencesFromResource(de.danoeh.antennapod.ui.preferences.R.xml.preferences);
            OpinionatedUi.configureMainPreferences(this);
        }
    }
}
