package io.github.virresh.matvt.helper;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.view.KeyEvent;

import androidx.annotation.NonNull;

import io.github.virresh.matvt.engine.MouseEngineRegistry;

public class AppPreferences {
    public static final String PREFS_ID = "MATVT";
    public static final String PREF_ALERTS_HIDE_TOASTS = "HIDE_ALERTS";
    public static final String PREF_KEY_CB_OVERRIDE_STAT = "CB_OVERRIDE_STAT";
    public static final String PREF_KEY_CB_OVERRIDE_VAL = "CB_OVERRIDE_VAL";
    public static final String PREF_KEY_MOUSE_ICON = "MOUSE_ICON";
    public static final String PREF_KEY_MOUSE_SIZE = "MOUSE_SIZE";
    public static final String PREF_KEY_SCROLL_SPEED = "SCROLL_SPEED";
    public static final String PREF_KEY_MOUSE_BORDERED = "MOUSE_BORDERED";
    public static final String PREF_KEY_CB_DISABLE_BOSSKEY = "DISABLE_BOSSKEY";
    public static final String PREF_KEY_CB_BEHAVIOUR_BOSSKEY = "CB_BEHAVIOUR_BOSSKEY";
    public static final String PREF_KEY_ENGINE_TYPE = "ENGINE_TYPE";
    public static final String PREF_KEY_CONFIRM_KEY = "CONFIRM_KEY";
    public static final String PREF_KEY_BOSS_KEY_SCAN_CODE = "BOSS_KEY_SCAN_CODE";

    public static final String DEFAULT_MOUSE_ICON = "Default";
    public static final int DEFAULT_MOUSE_SIZE = 1;
    public static final int DEFAULT_SCROLL_SPEED = 4;
    public static final int DEFAULT_BOSS_KEY = KeyEvent.KEYCODE_VOLUME_MUTE;
    public static final int DEFAULT_CONFIRM_KEY = KeyEvent.KEYCODE_DPAD_CENTER;
    public static final int NO_SCAN_CODE = 0;
    public static final String SCAN_CODE_PREFIX = "SC:";

    private final SharedPreferences sharedPreferences;
    private final boolean defaultHideToasts;

    public AppPreferences(@NonNull Context context) {
        this(context.getSharedPreferences(PREFS_ID, Context.MODE_PRIVATE), isWearableDevice(context));
    }

    AppPreferences(@NonNull SharedPreferences sharedPreferences, boolean defaultHideToasts) {
        this.sharedPreferences = sharedPreferences;
        this.defaultHideToasts = defaultHideToasts;
    }

    private static boolean isWearableDevice(@NonNull Context context) {
        PackageManager pm = context.getPackageManager();
        return pm != null && pm.hasSystemFeature(PackageManager.FEATURE_WATCH);
    }

    public boolean isOverriding() {
        return sharedPreferences.getBoolean(PREF_KEY_CB_OVERRIDE_STAT, false);
    }

    public void setOverrideStatus(boolean val) {
        sharedPreferences.edit().putBoolean(PREF_KEY_CB_OVERRIDE_STAT, val).apply();
    }

    public int getBossKeyValue() {
        return sharedPreferences.getInt(PREF_KEY_CB_OVERRIDE_VAL, DEFAULT_BOSS_KEY);
    }

    public int getEffectiveBossKeyValue() {
        if (isOverriding()) {
            return getBossKeyValue();
        }
        return DEFAULT_BOSS_KEY;
    }

    public void setBossKeyValue(int val) {
        sharedPreferences.edit()
                .putInt(PREF_KEY_CB_OVERRIDE_VAL, val)
                .putInt(PREF_KEY_BOSS_KEY_SCAN_CODE, NO_SCAN_CODE)
                .apply();
    }

    public int getBossKeyScanCode() {
        return sharedPreferences.getInt(PREF_KEY_BOSS_KEY_SCAN_CODE, NO_SCAN_CODE);
    }

    public void setBossKeyScanCode(int scanCode) {
        if (scanCode > NO_SCAN_CODE) {
            sharedPreferences.edit()
                    .putInt(PREF_KEY_CB_OVERRIDE_VAL, KeyEvent.KEYCODE_UNKNOWN)
                    .putInt(PREF_KEY_BOSS_KEY_SCAN_CODE, scanCode)
                    .putBoolean(PREF_KEY_CB_OVERRIDE_STAT, true)
                    .apply();
        } else {
            sharedPreferences.edit()
                    .putInt(PREF_KEY_BOSS_KEY_SCAN_CODE, NO_SCAN_CODE)
                    .apply();
        }
    }

    public boolean hasBossKeyScanCode() {
        return getBossKeyValue() == KeyEvent.KEYCODE_UNKNOWN && getBossKeyScanCode() > NO_SCAN_CODE;
    }

    @NonNull
    public String formatBossKeyDisplay() {
        if (hasBossKeyScanCode()) {
            return SCAN_CODE_PREFIX + getBossKeyScanCode();
        }
        return String.valueOf(getBossKeyValue());
    }

    public String getMouseIconPref() {
        return sharedPreferences.getString(PREF_KEY_MOUSE_ICON, DEFAULT_MOUSE_ICON);
    }

    public void setMouseIconPref(String val) {
        sharedPreferences.edit().putString(PREF_KEY_MOUSE_ICON, val).apply();
    }

    public int getMouseSizePref() {
        return sharedPreferences.getInt(PREF_KEY_MOUSE_SIZE, DEFAULT_MOUSE_SIZE);
    }

    public void setMouseSizePref(int val) {
        sharedPreferences.edit().putInt(PREF_KEY_MOUSE_SIZE, val).apply();
    }

    public int getScrollSpeed() {
        return sharedPreferences.getInt(PREF_KEY_SCROLL_SPEED, DEFAULT_SCROLL_SPEED);
    }

    public void setScrollSpeed(int val) {
        sharedPreferences.edit().putInt(PREF_KEY_SCROLL_SPEED, val).apply();
    }

    public void setMouseBordered(boolean val) {
        sharedPreferences.edit().putBoolean(PREF_KEY_MOUSE_BORDERED, val).apply();
    }

    public boolean getMouseBordered() {
        return sharedPreferences.getBoolean(PREF_KEY_MOUSE_BORDERED, false);
    }

    public void setBossKeyDisabled(boolean val) {
        sharedPreferences.edit().putBoolean(PREF_KEY_CB_DISABLE_BOSSKEY, val).apply();
    }

    public boolean isBossKeyDisabled() {
        return sharedPreferences.getBoolean(PREF_KEY_CB_DISABLE_BOSSKEY, false);
    }

    public void setBossKeyBehaviour(boolean val) {
        sharedPreferences.edit().putBoolean(PREF_KEY_CB_BEHAVIOUR_BOSSKEY, val).apply();
    }

    public boolean isBossKeySetToToggle() {
        return sharedPreferences.getBoolean(PREF_KEY_CB_BEHAVIOUR_BOSSKEY, false);
    }

    public void setHideToastsOptionEnabled(boolean val) {
        sharedPreferences.edit().putBoolean(PREF_ALERTS_HIDE_TOASTS, val).apply();
    }

    public boolean isHideToastOptionEnabled() {
        return sharedPreferences.getBoolean(PREF_ALERTS_HIDE_TOASTS, defaultHideToasts);
    }

    public String getEngineType() {
        return sharedPreferences.getString(PREF_KEY_ENGINE_TYPE, MouseEngineRegistry.DEFAULT_ENGINE_ID);
    }

    public void setEngineType(String val) {
        sharedPreferences.edit().putString(PREF_KEY_ENGINE_TYPE, val).apply();
    }

    public int getConfirmKeyValue() {
        return sharedPreferences.getInt(PREF_KEY_CONFIRM_KEY, DEFAULT_CONFIRM_KEY);
    }

    public void setConfirmKeyValue(int val) {
        sharedPreferences.edit().putInt(PREF_KEY_CONFIRM_KEY, val).apply();
    }
}
