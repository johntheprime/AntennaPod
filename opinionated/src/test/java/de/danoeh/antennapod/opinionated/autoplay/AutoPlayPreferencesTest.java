package de.danoeh.antennapod.opinionated.autoplay;

import android.content.Context;
import android.content.SharedPreferences;
import androidx.preference.PreferenceManager;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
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
}
