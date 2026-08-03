package io.github.virresh.matvt.helper;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.view.KeyEvent;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

/**
 * Every stored setting, its default, and the round-trip through SharedPreferences.
 * The defaults matter beyond bookkeeping: they are what an upgrading user gets when a
 * preference has never been written, so a changed default silently changes behaviour on
 * existing installs.
 */
@RunWith(RobolectricTestRunner.class)
public class AppPreferencesTest {

    private AppPreferences appPreferences;

    @Before
    public void setUp() {
        Context context = ApplicationProvider.getApplicationContext();
        appPreferences = new AppPreferences(context);
    }

    // ---------------------------------------------------------------- defaults

    @Test
    public void defaultBossKeyIsVolumeMute() {
        assertEquals(KeyEvent.KEYCODE_VOLUME_MUTE, appPreferences.getBossKeyValue());
    }

    @Test
    public void defaultConfirmKeyIsDpadCenter() {
        assertEquals(KeyEvent.KEYCODE_DPAD_CENTER, appPreferences.getConfirmKeyValue());
    }

    @Test
    public void defaultEngineIsGesture() {
        assertEquals("gesture", appPreferences.getEngineType());
    }

    @Test
    public void defaultScrollSpeedIsFour() {
        assertEquals(4, appPreferences.getScrollSpeed());
    }

    @Test
    public void defaultMouseSizeIsOne() {
        assertEquals(1, appPreferences.getMouseSizePref());
    }

    @Test
    public void defaultMouseIconIsDefault() {
        assertEquals("default", appPreferences.getMouseIconPref());
    }

    @Test
    public void booleanPreferencesDefaultToFalse() {
        assertFalse("override off until a custom boss key is saved", appPreferences.isOverriding());
        assertFalse("boss key enabled by default", appPreferences.isBossKeyDisabled());
        assertFalse("long-press, not toggle, by default", appPreferences.isBossKeySetToToggle());
        assertFalse("unbordered pointer by default", appPreferences.getMouseBordered());
        assertFalse("toasts shown by default", appPreferences.isHideToastOptionEnabled());
    }

    // ------------------------------------------------------------- round trips

    @Test
    public void bossKeyValueRoundTrips() {
        appPreferences.setBossKeyValue(KeyEvent.KEYCODE_PROG_RED);
        assertEquals(KeyEvent.KEYCODE_PROG_RED, appPreferences.getBossKeyValue());
    }

    @Test
    public void confirmKeyValueRoundTrips() {
        appPreferences.setConfirmKeyValue(KeyEvent.KEYCODE_BUTTON_A);
        assertEquals(KeyEvent.KEYCODE_BUTTON_A, appPreferences.getConfirmKeyValue());
    }

    @Test
    public void engineTypeRoundTrips() {
        appPreferences.setEngineType("shell");
        assertEquals("shell", appPreferences.getEngineType());
        appPreferences.setEngineType("hybrid");
        assertEquals("hybrid", appPreferences.getEngineType());
    }

    @Test
    public void scrollSpeedRoundTrips() {
        appPreferences.setScrollSpeed(9);
        assertEquals(9, appPreferences.getScrollSpeed());
    }

    @Test
    public void mouseSizeRoundTrips() {
        appPreferences.setMouseSizePref(3);
        assertEquals(3, appPreferences.getMouseSizePref());
    }

    @Test
    public void mouseIconRoundTrips() {
        appPreferences.setMouseIconPref("Orb Dark");
        assertEquals("Orb Dark", appPreferences.getMouseIconPref());
    }

    @Test
    public void booleanPreferencesRoundTrip() {
        appPreferences.setOverrideStatus(true);
        appPreferences.setBossKeyDisabled(true);
        appPreferences.setBossKeyBehaviour(true);
        appPreferences.setMouseBordered(true);
        appPreferences.setHideToastsOptionEnabled(true);

        assertTrue(appPreferences.isOverriding());
        assertTrue(appPreferences.isBossKeyDisabled());
        assertTrue(appPreferences.isBossKeySetToToggle());
        assertTrue(appPreferences.getMouseBordered());
        assertTrue(appPreferences.isHideToastOptionEnabled());
    }

    @Test
    public void booleanPreferencesCanBeTurnedBackOff() {
        appPreferences.setBossKeyDisabled(true);
        appPreferences.setBossKeyDisabled(false);
        assertFalse(appPreferences.isBossKeyDisabled());
    }

    // ------------------------------------------------- effective boss key gate

    @Test
    public void effectiveBossKeyIgnoresStoredValueWhileNotOverriding() {
        appPreferences.setBossKeyValue(KeyEvent.KEYCODE_PROG_BLUE);
        appPreferences.setOverrideStatus(false);

        assertEquals(KeyEvent.KEYCODE_PROG_BLUE, appPreferences.getBossKeyValue());
        assertEquals("without the override flag the effective key falls back to mute",
                KeyEvent.KEYCODE_VOLUME_MUTE, appPreferences.getEffectiveBossKeyValue());
    }

    @Test
    public void effectiveBossKeyUsesStoredValueWhenOverriding() {
        appPreferences.setBossKeyValue(KeyEvent.KEYCODE_PROG_BLUE);
        appPreferences.setOverrideStatus(true);

        assertEquals(KeyEvent.KEYCODE_PROG_BLUE, appPreferences.getEffectiveBossKeyValue());
    }

    @Test
    public void separateInstancesShareTheSameStore() {
        appPreferences.setScrollSpeed(7);

        AppPreferences other = new AppPreferences(ApplicationProvider.getApplicationContext());
        assertEquals("engine and GUI must observe one another's writes",
                7, other.getScrollSpeed());
    }
}
