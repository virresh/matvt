package io.github.virresh.matvt.helper;

import android.view.KeyEvent;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * Validates boss-key and confirm-key bindings so users cannot soft-brick Android TV navigation
 * by binding D-pad directional keys, OK/Select keys, or conflicting keys.
 */
public final class KeyBindingValidator {

    private static final Set<Integer> RESERVED_NAVIGATION_KEYS;
    private static final Set<Integer> RESERVED_SELECT_KEYS;

    static {
        Set<Integer> navKeys = new HashSet<>();
        navKeys.add(KeyEvent.KEYCODE_DPAD_UP);
        navKeys.add(KeyEvent.KEYCODE_DPAD_DOWN);
        navKeys.add(KeyEvent.KEYCODE_DPAD_LEFT);
        navKeys.add(KeyEvent.KEYCODE_DPAD_RIGHT);
        RESERVED_NAVIGATION_KEYS = Collections.unmodifiableSet(navKeys);

        Set<Integer> selectKeys = new HashSet<>();
        selectKeys.add(KeyEvent.KEYCODE_DPAD_CENTER);
        selectKeys.add(KeyEvent.KEYCODE_ENTER);
        selectKeys.add(KeyEvent.KEYCODE_NUMPAD_ENTER);
        RESERVED_SELECT_KEYS = Collections.unmodifiableSet(selectKeys);
    }

    private KeyBindingValidator() {}

    /**
     * Returns true if {@code keyCode} is a D-pad directional key required for navigation and
     * cursor movement.
     */
    public static boolean isNavigationKey(int keyCode) {
        return RESERVED_NAVIGATION_KEYS.contains(keyCode);
    }

    /**
     * Returns true if {@code keyCode} is a standard OK/Select key whose interception as a boss
     * key would prevent selecting UI items on Android TV.
     */
    public static boolean isSelectKey(int keyCode) {
        return RESERVED_SELECT_KEYS.contains(keyCode);
    }

    /**
     * Returns true if {@code keyCode} is safe to use as a boss key given the current confirm key.
     */
    public static boolean isAllowedBossKey(int keyCode, int currentConfirmKey) {
        if (keyCode <= KeyEvent.KEYCODE_UNKNOWN) {
            return false;
        }
        if (isNavigationKey(keyCode) || isSelectKey(keyCode)) {
            return false;
        }
        return currentConfirmKey <= KeyEvent.KEYCODE_UNKNOWN || keyCode != currentConfirmKey;
    }

    /**
     * Returns true if a {@link KeyEvent#KEYCODE_UNKNOWN} button can be bound via its hardware
     * {@code scanCode}.
     */
    public static boolean isAllowedBossKeyScanCode(int scanCode) {
        return scanCode > AppPreferences.NO_SCAN_CODE;
    }

    /**
     * Returns true if the ({@code keyCode}, {@code scanCode}) pair is safe to bind as a boss key.
     * Supports {@link KeyEvent#KEYCODE_UNKNOWN} vendor shortcut buttons when they report a valid
     * positive {@code scanCode}.
     */
    public static boolean isAllowedBossKey(int keyCode, int scanCode, int currentConfirmKey) {
        if (keyCode == KeyEvent.KEYCODE_UNKNOWN) {
            return isAllowedBossKeyScanCode(scanCode);
        }
        return isAllowedBossKey(keyCode, currentConfirmKey);
    }

    /**
     * Returns true if {@code keyCode} is safe to use as a confirm key given the current boss key.
     */
    public static boolean isAllowedConfirmKey(int keyCode, int currentBossKey) {
        if (keyCode <= KeyEvent.KEYCODE_UNKNOWN) {
            return false;
        }
        if (isNavigationKey(keyCode)) {
            return false;
        }
        return currentBossKey <= KeyEvent.KEYCODE_UNKNOWN || keyCode != currentBossKey;
    }
}
