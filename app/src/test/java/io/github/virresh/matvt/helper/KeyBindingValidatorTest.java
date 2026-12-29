package io.github.virresh.matvt.helper;

import android.view.KeyEvent;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests for {@link KeyBindingValidator} protecting against soft-bricking boss/confirm key
 * assignments.
 */
public class KeyBindingValidatorTest {

    @Test
    public void dpadDirectionalKeysAreReservedForBothBossAndConfirm() {
        int[] directions = {
                KeyEvent.KEYCODE_DPAD_UP,
                KeyEvent.KEYCODE_DPAD_DOWN,
                KeyEvent.KEYCODE_DPAD_LEFT,
                KeyEvent.KEYCODE_DPAD_RIGHT
        };
        for (int keyCode : directions) {
            assertTrue(KeyBindingValidator.isNavigationKey(keyCode));
            assertFalse("D-pad key " + keyCode + " must not be allowed as boss key",
                    KeyBindingValidator.isAllowedBossKey(keyCode, AppPreferences.DEFAULT_CONFIRM_KEY));
            assertFalse("D-pad key " + keyCode + " must not be allowed as confirm key",
                    KeyBindingValidator.isAllowedConfirmKey(keyCode, AppPreferences.DEFAULT_BOSS_KEY));
        }
    }

    @Test
    public void selectKeysAreBlockedAsBossKeyButAllowedAsConfirmKey() {
        int[] selectKeys = {
                KeyEvent.KEYCODE_DPAD_CENTER,
                KeyEvent.KEYCODE_ENTER,
                KeyEvent.KEYCODE_NUMPAD_ENTER
        };
        for (int keyCode : selectKeys) {
            assertTrue(KeyBindingValidator.isSelectKey(keyCode));
            assertFalse("Select key " + keyCode + " must not be allowed as boss key",
                    KeyBindingValidator.isAllowedBossKey(keyCode, AppPreferences.DEFAULT_CONFIRM_KEY));
            assertTrue("Select key " + keyCode + " must still be allowed as confirm key",
                    KeyBindingValidator.isAllowedConfirmKey(keyCode, AppPreferences.DEFAULT_BOSS_KEY));
        }
    }

    @Test
    public void customConfirmKeyCannotBeBoundAsBossKeyAndViceVersa() {
        assertFalse(KeyBindingValidator.isAllowedBossKey(KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_A));
        assertTrue(KeyBindingValidator.isAllowedBossKey(KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER));

        assertFalse(KeyBindingValidator.isAllowedConfirmKey(KeyEvent.KEYCODE_PROG_RED, KeyEvent.KEYCODE_PROG_RED));
        assertTrue(KeyBindingValidator.isAllowedConfirmKey(KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_PROG_RED));
    }

    @Test
    public void unknownAndNegativeKeyCodesAreRejected() {
        assertFalse(KeyBindingValidator.isAllowedBossKey(KeyEvent.KEYCODE_UNKNOWN, AppPreferences.DEFAULT_CONFIRM_KEY));
        assertFalse(KeyBindingValidator.isAllowedBossKey(-1, AppPreferences.DEFAULT_CONFIRM_KEY));
        assertFalse(KeyBindingValidator.isAllowedConfirmKey(KeyEvent.KEYCODE_UNKNOWN, AppPreferences.DEFAULT_BOSS_KEY));
        assertFalse(KeyBindingValidator.isAllowedConfirmKey(-5, AppPreferences.DEFAULT_BOSS_KEY));
    }

    @Test
    public void standardAndVendorBossKeysAreAllowed() {
        assertTrue(KeyBindingValidator.isAllowedBossKey(KeyEvent.KEYCODE_VOLUME_MUTE, AppPreferences.DEFAULT_CONFIRM_KEY));
        assertTrue(KeyBindingValidator.isAllowedBossKey(KeyEvent.KEYCODE_MENU, AppPreferences.DEFAULT_CONFIRM_KEY));
        assertTrue(KeyBindingValidator.isAllowedBossKey(KeyEvent.KEYCODE_PROG_RED, AppPreferences.DEFAULT_CONFIRM_KEY));
        assertTrue(KeyBindingValidator.isAllowedBossKey(4062, AppPreferences.DEFAULT_CONFIRM_KEY));
    }

    @Test
    public void unknownKeyCodeIsAllowedOnlyWithPositiveScanCode() {
        assertTrue(KeyBindingValidator.isAllowedBossKeyScanCode(377));
        assertFalse(KeyBindingValidator.isAllowedBossKeyScanCode(0));
        assertFalse(KeyBindingValidator.isAllowedBossKeyScanCode(-1));

        assertTrue(KeyBindingValidator.isAllowedBossKey(
                KeyEvent.KEYCODE_UNKNOWN, 377, AppPreferences.DEFAULT_CONFIRM_KEY));
        assertFalse(KeyBindingValidator.isAllowedBossKey(
                KeyEvent.KEYCODE_UNKNOWN, 0, AppPreferences.DEFAULT_CONFIRM_KEY));
        // Even with a positive scanCode, a reserved keyCode like DPAD_CENTER stays blocked
        assertFalse(KeyBindingValidator.isAllowedBossKey(
                KeyEvent.KEYCODE_DPAD_CENTER, 353, AppPreferences.DEFAULT_CONFIRM_KEY));
    }
}
