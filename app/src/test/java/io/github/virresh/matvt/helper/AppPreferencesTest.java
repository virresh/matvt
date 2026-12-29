package io.github.virresh.matvt.helper;

import android.content.SharedPreferences;
import android.view.KeyEvent;

import androidx.annotation.Nullable;

import org.junit.Before;
import org.junit.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import io.github.virresh.matvt.engine.MouseEngineRegistry;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests for {@link AppPreferences} defaults, override resolution, wearable behavior,
 * and preference persistence.
 */
public class AppPreferencesTest {

    private static class InMemorySharedPreferences implements SharedPreferences {
        private final Map<String, Object> store = new HashMap<>();

        @Override
        public Map<String, ?> getAll() {
            return new HashMap<>(store);
        }

        @Nullable
        @Override
        public String getString(String key, @Nullable String defValue) {
            return store.containsKey(key) ? (String) store.get(key) : defValue;
        }

        @Nullable
        @Override
        @SuppressWarnings("unchecked")
        public Set<String> getStringSet(String key, @Nullable Set<String> defValues) {
            return store.containsKey(key) ? new HashSet<>((Set<String>) store.get(key)) : defValues;
        }

        @Override
        public int getInt(String key, int defValue) {
            return store.containsKey(key) ? (Integer) store.get(key) : defValue;
        }

        @Override
        public long getLong(String key, long defValue) {
            return store.containsKey(key) ? (Long) store.get(key) : defValue;
        }

        @Override
        public float getFloat(String key, float defValue) {
            return store.containsKey(key) ? (Float) store.get(key) : defValue;
        }

        @Override
        public boolean getBoolean(String key, boolean defValue) {
            return store.containsKey(key) ? (Boolean) store.get(key) : defValue;
        }

        @Override
        public boolean contains(String key) {
            return store.containsKey(key);
        }

        @Override
        public Editor edit() {
            return new Editor() {
                private final Map<String, Object> pending = new HashMap<>();
                private final Set<String> removals = new HashSet<>();
                private boolean clearAll = false;

                @Override
                public Editor putString(String key, @Nullable String value) {
                    pending.put(key, value);
                    return this;
                }

                @Override
                public Editor putStringSet(String key, @Nullable Set<String> values) {
                    pending.put(key, values == null ? null : new HashSet<>(values));
                    return this;
                }

                @Override
                public Editor putInt(String key, int value) {
                    pending.put(key, value);
                    return this;
                }

                @Override
                public Editor putLong(String key, long value) {
                    pending.put(key, value);
                    return this;
                }

                @Override
                public Editor putFloat(String key, float value) {
                    pending.put(key, value);
                    return this;
                }

                @Override
                public Editor putBoolean(String key, boolean value) {
                    pending.put(key, value);
                    return this;
                }

                @Override
                public Editor remove(String key) {
                    removals.add(key);
                    return this;
                }

                @Override
                public Editor clear() {
                    clearAll = true;
                    return this;
                }

                @Override
                public boolean commit() {
                    apply();
                    return true;
                }

                @Override
                public void apply() {
                    if (clearAll) {
                        store.clear();
                    }
                    for (String key : removals) {
                        store.remove(key);
                    }
                    store.putAll(pending);
                }
            };
        }

        @Override
        public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener listener) {}

        @Override
        public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener listener) {}
    }

    private InMemorySharedPreferences sharedPreferences;
    private AppPreferences prefs;

    @Before
    public void setUp() {
        sharedPreferences = new InMemorySharedPreferences();
        prefs = new AppPreferences(sharedPreferences, false);
    }

    @Test
    public void defaultsMatchExpectedValues() {
        assertFalse(prefs.isOverriding());
        assertEquals(KeyEvent.KEYCODE_VOLUME_MUTE, prefs.getBossKeyValue());
        assertEquals(KeyEvent.KEYCODE_VOLUME_MUTE, prefs.getEffectiveBossKeyValue());
        assertEquals(KeyEvent.KEYCODE_DPAD_CENTER, prefs.getConfirmKeyValue());
        assertEquals("Default", prefs.getMouseIconPref());
        assertEquals(1, prefs.getMouseSizePref());
        assertEquals(4, prefs.getScrollSpeed());
        assertFalse(prefs.getMouseBordered());
        assertFalse(prefs.isBossKeyDisabled());
        assertFalse(prefs.isBossKeySetToToggle());
        assertFalse(prefs.isHideToastOptionEnabled());
        assertEquals(MouseEngineRegistry.DEFAULT_ENGINE_ID, prefs.getEngineType());
    }

    @Test
    public void wearableDeviceDefaultsToHidingToasts() {
        AppPreferences watchPrefs = new AppPreferences(sharedPreferences, true);
        assertTrue(watchPrefs.isHideToastOptionEnabled());

        watchPrefs.setHideToastsOptionEnabled(false);
        assertFalse(watchPrefs.isHideToastOptionEnabled());
    }

    @Test
    public void effectiveBossKeyRespectsOverrideFlag() {
        prefs.setBossKeyValue(KeyEvent.KEYCODE_MENU);
        // Not overriding yet => falls back to default mute key
        assertEquals(KeyEvent.KEYCODE_VOLUME_MUTE, prefs.getEffectiveBossKeyValue());

        prefs.setOverrideStatus(true);
        assertEquals(KeyEvent.KEYCODE_MENU, prefs.getEffectiveBossKeyValue());
    }

    @Test
    public void settersAndGettersRoundTripAllPreferences() {
        prefs.setConfirmKeyValue(KeyEvent.KEYCODE_ENTER);
        prefs.setEngineType(MouseEngineRegistry.ENGINE_HYBRID);
        prefs.setMouseIconPref("Orb Dark");
        prefs.setMouseSizePref(3);
        prefs.setScrollSpeed(10);
        prefs.setMouseBordered(true);
        prefs.setBossKeyDisabled(true);
        prefs.setBossKeyBehaviour(true);
        prefs.setHideToastsOptionEnabled(true);

        assertEquals(KeyEvent.KEYCODE_ENTER, prefs.getConfirmKeyValue());
        assertEquals(MouseEngineRegistry.ENGINE_HYBRID, prefs.getEngineType());
        assertEquals("Orb Dark", prefs.getMouseIconPref());
        assertEquals(3, prefs.getMouseSizePref());
        assertEquals(10, prefs.getScrollSpeed());
        assertTrue(prefs.getMouseBordered());
        assertTrue(prefs.isBossKeyDisabled());
        assertTrue(prefs.isBossKeySetToToggle());
        assertTrue(prefs.isHideToastOptionEnabled());
    }

    @Test
    public void scanCodeBossKeyRoundTripsAndClearsWhenKeyCodeIsSet() {
        assertEquals(AppPreferences.NO_SCAN_CODE, prefs.getBossKeyScanCode());
        assertFalse(prefs.hasBossKeyScanCode());
        assertEquals(String.valueOf(KeyEvent.KEYCODE_VOLUME_MUTE), prefs.formatBossKeyDisplay());

        prefs.setBossKeyScanCode(377);
        assertEquals(KeyEvent.KEYCODE_UNKNOWN, prefs.getBossKeyValue());
        assertEquals(377, prefs.getBossKeyScanCode());
        assertTrue(prefs.isOverriding());
        assertTrue(prefs.hasBossKeyScanCode());
        assertEquals("SC:377", prefs.formatBossKeyDisplay());

        // Switching back to a standard keycode clears the stored scanCode automatically
        prefs.setBossKeyValue(KeyEvent.KEYCODE_PROG_RED);
        assertEquals(KeyEvent.KEYCODE_PROG_RED, prefs.getBossKeyValue());
        assertEquals(AppPreferences.NO_SCAN_CODE, prefs.getBossKeyScanCode());
        assertFalse(prefs.hasBossKeyScanCode());
        assertEquals(String.valueOf(KeyEvent.KEYCODE_PROG_RED), prefs.formatBossKeyDisplay());
    }
}
