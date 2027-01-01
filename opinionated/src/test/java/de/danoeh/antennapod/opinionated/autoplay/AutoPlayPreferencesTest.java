package de.danoeh.antennapod.opinionated.autoplay;

import android.content.Context;
import android.content.SharedPreferences;
import androidx.preference.PreferenceManager;
import java.util.Arrays;
import java.util.List;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
public class AutoPlayPreferencesTest {
    private Context context;

    @Before
    public void setUp() {
        context = RuntimeEnvironment.getApplication();
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear().commit();
    }

    @Test
    public void defaultsMatchExistingBehavior() {
        assertFalse(AutoPlayPreferences.isAutoPlayOnLaunch(context));
        assertEquals(0.5f, AutoPlayPreferences.getAutoPlayVolume(context), 0.0001f);
        assertTrue(AutoPlayPreferences.getVolumeRules(context).isEmpty());
        assertNull(AutoPlayPreferences.getMatchingVolumeRule(context, 8 * 60));
    }

    @Test
    public void readsExistingPreferenceKeysAndValues() {
        SharedPreferences preferences = PreferenceManager.getDefaultSharedPreferences(context);
        preferences.edit()
                .putBoolean("prefAutoPlayOnLaunch", true)
                .putString("prefAutoPlayVolume", "75")
                .commit();

        assertTrue(AutoPlayPreferences.isAutoPlayOnLaunch(context));
        assertEquals(0.75f, AutoPlayPreferences.getAutoPlayVolume(context), 0.0001f);
        assertEquals("prefAutoPlayOnLaunch", AutoPlayPreferences.PREF_AUTO_PLAY_ON_LAUNCH);
        assertEquals("prefAutoPlayVolume", AutoPlayPreferences.PREF_AUTO_PLAY_VOLUME);
    }

    @Test
    public void supportsFullVolume() {
        PreferenceManager.getDefaultSharedPreferences(context).edit()
                .putString("prefAutoPlayVolume", "100")
                .commit();
        assertEquals(1.0f, AutoPlayPreferences.getAutoPlayVolume(context), 0.0001f);
    }

    @Test
    public void savesAndLoadsVolumeRules() {
        List<AutoPlayVolumeRule> rules = Arrays.asList(
                new AutoPlayVolumeRule(22 * 60, 7 * 60, 25),
                new AutoPlayVolumeRule(7 * 60, 22 * 60, 37),
                new AutoPlayVolumeRule(12 * 60, 13 * 60, AutoPlayVolumeRule.SUPPRESS));
        AutoPlayPreferences.saveVolumeRules(context, rules);

        List<AutoPlayVolumeRule> loaded = AutoPlayPreferences.getVolumeRules(context);
        assertEquals(3, loaded.size());
        assertEquals(22 * 60, loaded.get(0).getStartMinutes());
        assertEquals(7 * 60, loaded.get(0).getEndMinutes());
        assertEquals(25, loaded.get(0).getVolumePercent());
        assertEquals(37, loaded.get(1).getVolumePercent());
        assertTrue(loaded.get(2).isSuppressPlayback());
    }

    @Test
    public void resolvesMatchingRulesIncludingOvernightRanges() {
        AutoPlayPreferences.saveVolumeRules(context, Arrays.asList(
                new AutoPlayVolumeRule(22 * 60, 7 * 60, 25),
                new AutoPlayVolumeRule(7 * 60, 22 * 60, 75)));

        assertEquals(25, AutoPlayPreferences.getMatchingVolumeRule(context, 22 * 60).getVolumePercent());
        assertEquals(25, AutoPlayPreferences.getMatchingVolumeRule(context, 23 * 60).getVolumePercent());
        assertEquals(25, AutoPlayPreferences.getMatchingVolumeRule(context, 6 * 60 + 59).getVolumePercent());
        assertEquals(75, AutoPlayPreferences.getMatchingVolumeRule(context, 7 * 60).getVolumePercent());
        assertEquals(75, AutoPlayPreferences.getMatchingVolumeRule(context, 21 * 60 + 59).getVolumePercent());
    }

    @Test
    public void supportsSuppressedAndArbitraryVolumeRules() {
        AutoPlayPreferences.saveVolumeRules(context, Arrays.asList(
                new AutoPlayVolumeRule(22 * 60, 7 * 60, AutoPlayVolumeRule.SUPPRESS),
                new AutoPlayVolumeRule(9 * 60, 17 * 60, 37)));

        AutoPlayVolumeRule night = AutoPlayPreferences.getMatchingVolumeRule(context, 23 * 60);
        assertNotNull(night);
        assertTrue(night.isSuppressPlayback());
        assertEquals(37, AutoPlayPreferences.getMatchingVolumeRule(context, 12 * 60).getVolumePercent());
        assertNull(AutoPlayPreferences.getMatchingVolumeRule(context, 20 * 60));
    }

    @Test
    public void lastMatchingRuleWinsAndEqualTimesCoverAllDay() {
        AutoPlayPreferences.saveVolumeRules(context, Arrays.asList(
                new AutoPlayVolumeRule(0, 0, 50),
                new AutoPlayVolumeRule(22 * 60, 7 * 60, AutoPlayVolumeRule.SUPPRESS)));

        assertTrue(AutoPlayPreferences.getMatchingVolumeRule(context, 23 * 60).isSuppressPlayback());
        assertEquals(50, AutoPlayPreferences.getMatchingVolumeRule(context, 12 * 60).getVolumePercent());
        assertTrue(new AutoPlayVolumeRule(9 * 60, 9 * 60, 50).matches(3 * 60));
    }

    @Test
    public void ignoresMalformedStoredRules() {
        PreferenceManager.getDefaultSharedPreferences(context).edit()
                .putString(AutoPlayPreferences.PREF_AUTO_PLAY_VOLUME_RULES,
                        "[{\"start\":\"bad\",\"end\":\"07:00\",\"volume\":50},"
                                + "{\"start\":\"07:00\",\"end\":\"08:00\",\"volume\":150},"
                                + "{\"start\":\"08:00\",\"end\":\"09:00\",\"volume\":42}]")
                .commit();

        List<AutoPlayVolumeRule> loaded = AutoPlayPreferences.getVolumeRules(context);
        assertEquals(1, loaded.size());
        assertEquals(8 * 60, loaded.get(0).getStartMinutes());
        assertEquals(42, loaded.get(0).getVolumePercent());

        PreferenceManager.getDefaultSharedPreferences(context).edit()
                .putString(AutoPlayPreferences.PREF_AUTO_PLAY_VOLUME_RULES, "{not json")
                .commit();
        assertTrue(AutoPlayPreferences.getVolumeRules(context).isEmpty());
    }

    @Test
    public void parsesAndFormatsTimes() {
        assertEquals(22 * 60 + 30, AutoPlayPreferences.parseTimeMinutes("22:30", -1));
        assertEquals(-1, AutoPlayPreferences.parseTimeMinutes("24:00", -1));
        assertEquals(-1, AutoPlayPreferences.parseTimeMinutes("12:60", -1));
        assertEquals(-1, AutoPlayPreferences.parseTimeMinutes("bad", -1));
        assertEquals("07:05", AutoPlayPreferences.formatTimeMinutes(7 * 60 + 5));
    }
}
