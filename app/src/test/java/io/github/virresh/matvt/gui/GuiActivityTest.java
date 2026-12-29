package io.github.virresh.matvt.gui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.content.Intent;
import android.os.CountDownTimer;
import android.view.KeyEvent;
import android.widget.SeekBar;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowCountDownTimer;

import io.github.virresh.matvt.helper.AppPreferences;
import io.github.virresh.matvt.helper.KeyDetection;

/**
 * The settings screen. Every control writes straight to {@link AppPreferences}, so the tests
 * drive the widgets and read the stored values back.
 */
@RunWith(RobolectricTestRunner.class)
public class GuiActivityTest {

    private AppPreferences appPreferences;
    private ActivityController<GuiActivity> controller;
    private GuiActivity activity;

    @Before
    public void setUp() {
        appPreferences = new AppPreferences(ApplicationProvider.getApplicationContext());
    }

    private void launch() {
        controller = Robolectric.buildActivity(GuiActivity.class).setup();
        activity = controller.get();
    }

    // ------------------------------------------------------------ saving the boss key

    @Test
    public void savingACustomBossKeyTurnsTheOverrideOn() {
        // The flag has to be derived from the value just typed. Deriving it from the stored
        // value instead left a fresh install (stored = mute) with the override off, so the
        // custom key was ignored by getEffectiveBossKeyValue.
        launch();

        activity.et_boss_override.setText(String.valueOf(KeyEvent.KEYCODE_PROG_RED));
        activity.bt_saveBossKeyValue.performClick();

        assertEquals(KeyEvent.KEYCODE_PROG_RED, appPreferences.getBossKeyValue());
        assertTrue(appPreferences.isOverriding());
        assertEquals(KeyEvent.KEYCODE_PROG_RED, appPreferences.getEffectiveBossKeyValue());
    }

    @Test
    public void savingTheMuteKeyTurnsTheOverrideBackOff() {
        appPreferences.setBossKeyValue(KeyEvent.KEYCODE_PROG_RED);
        appPreferences.setOverrideStatus(true);
        launch();

        activity.et_boss_override.setText(String.valueOf(KeyEvent.KEYCODE_VOLUME_MUTE));
        activity.bt_saveBossKeyValue.performClick();

        assertEquals(KeyEvent.KEYCODE_VOLUME_MUTE, appPreferences.getBossKeyValue());
        assertFalse("mute is the default, not an override", appPreferences.isOverriding());
    }

    @Test
    public void anEmptyBossKeyFieldFallsBackToMute() {
        launch();

        activity.et_boss_override.setText("");
        activity.bt_saveBossKeyValue.performClick();

        assertEquals(KeyEvent.KEYCODE_VOLUME_MUTE, appPreferences.getBossKeyValue());
        assertFalse(appPreferences.isOverriding());
    }

    @Test
    public void nonDigitsAreStrippedFromTheBossKeyField() {
        launch();

        activity.et_boss_override.setText("keycode 183");
        activity.bt_saveBossKeyValue.performClick();

        assertEquals(183, appPreferences.getBossKeyValue());
        assertTrue(appPreferences.isOverriding());
    }

    @Test
    public void aFieldWithNoDigitsAtAllFallsBackToMute() {
        launch();

        activity.et_boss_override.setText("no digits here");
        activity.bt_saveBossKeyValue.performClick();

        assertEquals(KeyEvent.KEYCODE_VOLUME_MUTE, appPreferences.getBossKeyValue());
    }

    @Test
    public void theBossKeyFieldIsPrefilledFromPreferences() {
        appPreferences.setBossKeyValue(KeyEvent.KEYCODE_PROG_BLUE);

        launch();

        assertEquals(String.valueOf(KeyEvent.KEYCODE_PROG_BLUE),
                activity.et_boss_override.getText().toString());
    }

    // --------------------------------------------------------- saving the confirm key

    @Test
    public void savingACustomConfirmKeyStoresIt() {
        launch();

        activity.et_confirm_override.setText(String.valueOf(KeyEvent.KEYCODE_BUTTON_A));
        activity.bt_saveConfirmKeyValue.performClick();

        assertEquals(KeyEvent.KEYCODE_BUTTON_A, appPreferences.getConfirmKeyValue());
    }

    @Test
    public void anEmptyConfirmKeyFieldFallsBackToDpadCentre() {
        appPreferences.setConfirmKeyValue(KeyEvent.KEYCODE_BUTTON_A);
        launch();

        activity.et_confirm_override.setText("");
        activity.bt_saveConfirmKeyValue.performClick();

        assertEquals(KeyEvent.KEYCODE_DPAD_CENTER, appPreferences.getConfirmKeyValue());
    }

    @Test
    public void theConfirmKeyFieldIsPrefilledFromPreferences() {
        appPreferences.setConfirmKeyValue(KeyEvent.KEYCODE_BUTTON_B);

        launch();

        assertEquals(String.valueOf(KeyEvent.KEYCODE_BUTTON_B),
                activity.et_confirm_override.getText().toString());
    }

    @Test
    public void theConfirmKeyDoesNotTouchTheBossKeyOverride() {
        launch();

        activity.et_confirm_override.setText(String.valueOf(KeyEvent.KEYCODE_BUTTON_A));
        activity.bt_saveConfirmKeyValue.performClick();

        assertFalse(appPreferences.isOverriding());
    }

    @Test
    public void savingReservedSelectOrDpadKeyAsBossKeyIsRejected() {
        appPreferences.setBossKeyValue(KeyEvent.KEYCODE_PROG_RED);
        appPreferences.setOverrideStatus(true);
        launch();

        int[] blocked = {
                KeyEvent.KEYCODE_DPAD_CENTER,
                KeyEvent.KEYCODE_ENTER,
                KeyEvent.KEYCODE_DPAD_UP,
                KeyEvent.KEYCODE_DPAD_DOWN,
                KeyEvent.KEYCODE_DPAD_LEFT,
                KeyEvent.KEYCODE_DPAD_RIGHT
        };
        for (int keyCode : blocked) {
            activity.et_boss_override.setText(String.valueOf(keyCode));
            activity.bt_saveBossKeyValue.performClick();

            assertEquals("reserved key " + keyCode + " must not overwrite stored boss key",
                    KeyEvent.KEYCODE_PROG_RED, appPreferences.getBossKeyValue());
            assertEquals(String.valueOf(KeyEvent.KEYCODE_PROG_RED),
                    activity.et_boss_override.getText().toString());
        }
    }

    @Test
    public void savingCurrentConfirmKeyAsBossKeyIsRejected() {
        appPreferences.setConfirmKeyValue(KeyEvent.KEYCODE_BUTTON_A);
        appPreferences.setBossKeyValue(KeyEvent.KEYCODE_PROG_RED);
        launch();

        activity.et_boss_override.setText(String.valueOf(KeyEvent.KEYCODE_BUTTON_A));
        activity.bt_saveBossKeyValue.performClick();

        assertEquals(KeyEvent.KEYCODE_PROG_RED, appPreferences.getBossKeyValue());
        assertEquals(String.valueOf(KeyEvent.KEYCODE_PROG_RED),
                activity.et_boss_override.getText().toString());
    }

    @Test
    public void savingDpadOrCurrentBossKeyAsConfirmKeyIsRejected() {
        appPreferences.setBossKeyValue(KeyEvent.KEYCODE_PROG_RED);
        appPreferences.setConfirmKeyValue(KeyEvent.KEYCODE_DPAD_CENTER);
        launch();

        activity.et_confirm_override.setText(String.valueOf(KeyEvent.KEYCODE_DPAD_LEFT));
        activity.bt_saveConfirmKeyValue.performClick();
        assertEquals(KeyEvent.KEYCODE_DPAD_CENTER, appPreferences.getConfirmKeyValue());
        assertEquals(String.valueOf(KeyEvent.KEYCODE_DPAD_CENTER),
                activity.et_confirm_override.getText().toString());

        activity.et_confirm_override.setText(String.valueOf(KeyEvent.KEYCODE_PROG_RED));
        activity.bt_saveConfirmKeyValue.performClick();
        assertEquals(KeyEvent.KEYCODE_DPAD_CENTER, appPreferences.getConfirmKeyValue());
        assertEquals(String.valueOf(KeyEvent.KEYCODE_DPAD_CENTER),
                activity.et_confirm_override.getText().toString());
    }

    @Test
    public void scanCodeBossKeyIsPrefilledSavedAndClearedWhenSwitchingToKeyCode() {
        appPreferences.setBossKeyScanCode(377);
        launch();

        assertEquals("SC:377", activity.et_boss_override.getText().toString());

        // Saving a lowercase sc: entry stores the new scanCode
        activity.et_boss_override.setText("sc:402");
        activity.bt_saveBossKeyValue.performClick();
        assertEquals(402, appPreferences.getBossKeyScanCode());
        assertTrue(appPreferences.hasBossKeyScanCode());
        assertEquals("SC:402", activity.et_boss_override.getText().toString());

        // Invalid SC:0 is rejected and restores SC:402
        activity.et_boss_override.setText("SC:0");
        activity.bt_saveBossKeyValue.performClick();
        assertEquals(402, appPreferences.getBossKeyScanCode());
        assertEquals("SC:402", activity.et_boss_override.getText().toString());

        // Switching back to a regular keyCode clears scanCode
        activity.et_boss_override.setText(String.valueOf(KeyEvent.KEYCODE_PROG_RED));
        activity.bt_saveBossKeyValue.performClick();
        assertEquals(KeyEvent.KEYCODE_PROG_RED, appPreferences.getBossKeyValue());
        assertEquals(AppPreferences.NO_SCAN_CODE, appPreferences.getBossKeyScanCode());
        assertFalse(appPreferences.hasBossKeyScanCode());
    }

    @Test
    public void legacyReservedStoredBossKeyIsRepairedAndPersistedOnLaunch() {
        appPreferences.setBossKeyValue(KeyEvent.KEYCODE_DPAD_CENTER);
        appPreferences.setOverrideStatus(true);

        launch();

        assertEquals(AppPreferences.DEFAULT_BOSS_KEY, appPreferences.getBossKeyValue());
        assertFalse(appPreferences.isOverriding());
        assertEquals(String.valueOf(AppPreferences.DEFAULT_BOSS_KEY),
                activity.et_boss_override.getText().toString());
        assertEquals(
                activity.getString(io.github.virresh.matvt.R.string.boss_key_reset_toast,
                        KeyEvent.KEYCODE_DPAD_CENTER),
                org.robolectric.shadows.ShadowToast.getTextOfLatestToast());
    }

    // -------------------------------------------------------------------- checkboxes

    @Test
    public void theBorderCheckboxStoresItsState() {
        launch();

        activity.cb_mouse_bordered.setChecked(true);
        assertTrue(appPreferences.getMouseBordered());

        activity.cb_mouse_bordered.setChecked(false);
        assertFalse(appPreferences.getMouseBordered());
    }

    @Test
    public void theHideToastsCheckboxStoresItsState() {
        launch();

        activity.cb_hide_toasts.setChecked(true);

        assertTrue(appPreferences.isHideToastOptionEnabled());
    }

    @Test
    public void theDisableBossKeyCheckboxStoresItsState() {
        launch();

        activity.cb_disable_bossKey.setChecked(true);

        assertTrue(appPreferences.isBossKeyDisabled());
    }

    @Test
    public void theBossKeyBehaviourCheckboxStoresItsState() {
        launch();

        activity.cb_behaviour_bossKey.setChecked(true);

        assertTrue(appPreferences.isBossKeySetToToggle());
    }

    @Test
    public void checkboxesAreRestoredFromPreferences() {
        appPreferences.setMouseBordered(true);
        appPreferences.setBossKeyDisabled(true);
        appPreferences.setBossKeyBehaviour(true);
        appPreferences.setHideToastsOptionEnabled(true);

        launch();

        assertTrue(activity.cb_mouse_bordered.isChecked());
        assertTrue(activity.cb_disable_bossKey.isChecked());
        assertTrue(activity.cb_behaviour_bossKey.isChecked());
        assertTrue(activity.cb_hide_toasts.isChecked());
    }

    // ---------------------------------------------------------------------- sliders

    @Test
    public void draggingTheScrollSpeedSliderStoresIt() {
        launch();

        dragSeekBar(activity.dsbar_scroll_speed, 15);

        assertEquals(15, appPreferences.getScrollSpeed());
    }

    @Test
    public void draggingTheMouseSizeSliderStoresIt() {
        launch();

        dragSeekBar(activity.dsbar_mouse_size, 3);

        assertEquals(3, appPreferences.getMouseSizePref());
    }

    @Test
    public void programmaticSliderChangesAreNotStored() {
        appPreferences.setScrollSpeed(7);
        launch();

        activity.dsbar_scroll_speed.setProgress(2);

        assertEquals("only user drags count, otherwise restoring the value would overwrite it",
                7, appPreferences.getScrollSpeed());
    }

    @Test
    public void slidersAreRestoredFromPreferences() {
        appPreferences.setScrollSpeed(9);
        appPreferences.setMouseSizePref(2);

        launch();

        assertEquals(9, activity.dsbar_scroll_speed.getProgress());
        assertEquals(2, activity.dsbar_mouse_size.getProgress());
    }

    @Test
    public void anOutOfRangeStoredValueIsClampedToTheSlider() {
        appPreferences.setScrollSpeed(500);

        launch();

        assertEquals(activity.dsbar_scroll_speed.getMax(),
                activity.dsbar_scroll_speed.getProgress());
    }

    // ---------------------------------------------------------------------- spinners

    @Test
    public void theEngineSpinnerHidesShizukuWhenNotInstalled() {
        launch();

        assertEquals(3, activity.sp_engine_type.getAdapter().getCount());
        for (int i = 0; i < activity.sp_engine_type.getAdapter().getCount(); i++) {
            io.github.virresh.matvt.engine.MouseEngineRegistry.EngineDescriptor desc =
                    (io.github.virresh.matvt.engine.MouseEngineRegistry.EngineDescriptor)
                            activity.sp_engine_type.getAdapter().getItem(i);
            assertFalse("Shizuku must not be shown when Shizuku is not installed",
                    io.github.virresh.matvt.engine.MouseEngineRegistry.ENGINE_SHIZUKU.equals(desc.getId()));
        }
    }

    @Test
    public void theEngineSpinnerIncludesShizukuWhenInstalled() {
        android.content.pm.PackageInfo shizukuPkg = new android.content.pm.PackageInfo();
        shizukuPkg.packageName = io.github.virresh.matvt.engine.shizuku.ShizukuUserServiceClient.SHIZUKU_MANAGER_PACKAGE;
        shadowOf(ApplicationProvider.getApplicationContext().getPackageManager()).installPackage(shizukuPkg);

        launch();

        assertEquals(4, activity.sp_engine_type.getAdapter().getCount());
        boolean foundShizuku = false;
        for (int i = 0; i < activity.sp_engine_type.getAdapter().getCount(); i++) {
            io.github.virresh.matvt.engine.MouseEngineRegistry.EngineDescriptor desc =
                    (io.github.virresh.matvt.engine.MouseEngineRegistry.EngineDescriptor)
                            activity.sp_engine_type.getAdapter().getItem(i);
            if (io.github.virresh.matvt.engine.MouseEngineRegistry.ENGINE_SHIZUKU.equals(desc.getId())) {
                foundShizuku = true;
            }
        }
        assertTrue("Shizuku must appear in dropdown when installed", foundShizuku);
    }

    @Test
    public void onOreoAndAboveOnlyRelevantPermissionRowsAreShownForGestureEngine() {
        appPreferences.setEngineType("gesture");
        launch();

        assertEquals(android.view.View.VISIBLE, activity.row_acc_status.getVisibility());
        assertEquals("TYPE_ACCESSIBILITY_OVERLAY needs no overlay permission row on API 26+",
                android.view.View.GONE, activity.row_overlay_status.getVisibility());
        assertEquals(android.view.View.GONE, activity.row_shizuku_status.getVisibility());
        assertEquals(android.view.View.GONE, activity.row_adb_status.getVisibility());
    }

    @Test
    @org.robolectric.annotation.Config(sdk = android.os.Build.VERSION_CODES.N_MR1)
    public void onPreOreoOverlayStatusRowIsShownForGestureEngine() {
        appPreferences.setEngineType("gesture");
        launch();

        assertEquals(android.view.View.VISIBLE, activity.row_acc_status.getVisibility());
        assertEquals(android.view.View.VISIBLE, activity.row_overlay_status.getVisibility());
        assertEquals(android.view.View.GONE, activity.row_shizuku_status.getVisibility());
        assertEquals(android.view.View.GONE, activity.row_adb_status.getVisibility());
    }

    @Test
    public void selectingAdbEngineShowsAdbHintAndHidesShizukuRow() {
        appPreferences.setEngineType("shell");
        launch();

        assertEquals(android.view.View.VISIBLE, activity.row_acc_status.getVisibility());
        assertEquals(android.view.View.VISIBLE, activity.row_adb_status.getVisibility());
        assertEquals(android.view.View.GONE, activity.row_shizuku_status.getVisibility());
    }

    @Test
    public void selectingShizukuEngineShowsShizukuStatusAndHidesAdbRow() {
        appPreferences.setEngineType("shizuku");
        launch();

        assertEquals(android.view.View.VISIBLE, activity.row_acc_status.getVisibility());
        assertEquals(android.view.View.VISIBLE, activity.row_shizuku_status.getVisibility());
        assertEquals(android.view.View.GONE, activity.row_adb_status.getVisibility());
    }

    @Test
    public void selectingAnEngineStoresIt() {
        launch();

        activity.sp_engine_type.setSelection(1);
        shadowOf(activity.sp_engine_type).performItemClick(1);

        assertEquals("shell", appPreferences.getEngineType());
    }

    @Test
    public void theEngineSpinnerIsRestoredFromPreferences() {
        appPreferences.setEngineType("hybrid");

        launch();

        io.github.virresh.matvt.engine.MouseEngineRegistry.EngineDescriptor selected =
                (io.github.virresh.matvt.engine.MouseEngineRegistry.EngineDescriptor)
                        activity.sp_engine_type.getSelectedItem();
        assertEquals("hybrid", selected.getId());
    }

    @Test
    public void theEngineSpinnerUsesWhiteTextMatchingTheDarkUi() {
        launch();
        int expectedWhite = androidx.core.content.ContextCompat.getColor(activity, io.github.virresh.matvt.R.color.white);

        android.widget.TextView itemView = (android.widget.TextView) activity.sp_engine_type.getAdapter()
                .getView(0, null, activity.sp_engine_type);
        android.widget.TextView dropdownView = (android.widget.TextView) activity.sp_engine_type.getAdapter()
                .getDropDownView(0, null, activity.sp_engine_type);

        assertEquals("closed spinner text must be white on the dark TV background",
                expectedWhite, itemView.getCurrentTextColor());
        assertEquals("dropdown popup text must be white on the dark TV background",
                expectedWhite, dropdownView.getCurrentTextColor());
    }

    @Test
    public void selectingAnIconStyleStoresWhicheverStyleIsSelected() {
        // The style list comes from a HashMap keySet, so positions are not stable across runs;
        // assert against the selection itself rather than a hard-coded index.
        launch();

        shadowOf(activity.sp_mouse_icon).performItemClick(2);

        assertEquals(activity.sp_mouse_icon.getSelectedItem(), appPreferences.getMouseIconPref());
    }

    @Test
    public void everyIconStyleCanBeSelectedAndStored() {
        launch();

        for (int position = 0; position < activity.sp_mouse_icon.getAdapter().getCount(); position++) {
            String style = (String) activity.sp_mouse_icon.getAdapter().getItem(position);
            activity.sp_mouse_icon.getOnItemSelectedListener()
                    .onItemSelected(activity.sp_mouse_icon, null, position, position);

            assertEquals(style, appPreferences.getMouseIconPref());
            assertTrue("every offered style must map to a drawable",
                    IconStyleSpinnerAdapter.textToResourceIdMap.containsKey(style));
        }
    }

    @Test
    public void theStoredIconDefaultMatchesAnOfferedStyle() {
        assertEquals("Default", appPreferences.getMouseIconPref());
        assertTrue(IconStyleSpinnerAdapter.textToResourceIdMap.containsKey(appPreferences.getMouseIconPref()));
    }

    @Test
    public void theIconSpinnerOffersEveryStyle() {
        launch();

        assertEquals(IconStyleSpinnerAdapter.getResourceList().size(),
                activity.sp_mouse_icon.getAdapter().getCount());
    }

    // ----------------------------------------------------------- the status poll timer

    @Test
    public void resumingStartsTheStatusPoll() {
        launch();

        assertTrue(shadowOfTimer(activity.repopulate).hasStarted());
    }

    @Test
    public void pausingStopsTheStatusPoll() {
        launch();

        controller.pause();

        assertFalse("a background activity must not keep polling",
                shadowOfTimer(activity.repopulate).hasStarted());
    }

    @Test
    public void resumingTwiceDoesNotLeaveTheOldTimerRunning() {
        launch();
        CountDownTimer first = activity.repopulate;

        controller.pause().resume();

        assertNotSame(first, activity.repopulate);
        assertFalse("the superseded timer must be cancelled", shadowOfTimer(first).hasStarted());
        assertTrue(shadowOfTimer(activity.repopulate).hasStarted());
    }

    // ------------------------------------------------------------------- key detection

    @Test
    public void theDetectButtonOpensTheKeyDetectionScreen() {
        launch();

        activity.callDetect(activity.gui_about);

        Intent started = shadowOf(activity).getNextStartedActivity();
        assertEquals(KeyDetection.class.getName(), started.getComponent().getClassName());
    }

    // ----------------------------------------------------------------------- helpers

    private static void dragSeekBar(SeekBar seekBar, int progress) {
        SeekBar.OnSeekBarChangeListener listener = shadowOf(seekBar).getOnSeekBarChangeListener();
        seekBar.setProgress(progress);
        listener.onProgressChanged(seekBar, progress, true);
    }

    private static ShadowCountDownTimer shadowOfTimer(CountDownTimer timer) {
        return Shadow.extract(timer);
    }
}
