package io.github.virresh.matvt.engine.impl;

import static io.github.virresh.matvt.engine.impl.EngineTestSupport.down;
import static io.github.virresh.matvt.engine.impl.EngineTestSupport.newCursorView;
import static io.github.virresh.matvt.engine.impl.EngineTestSupport.newOverlay;
import static io.github.virresh.matvt.engine.impl.EngineTestSupport.up;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.accessibilityservice.AccessibilityService;
import android.os.Looper;
import android.os.SystemClock;
import android.view.KeyEvent;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;

import java.time.Duration;

import io.github.virresh.matvt.engine.impl.BaseEngine.OperatingMode;
import io.github.virresh.matvt.helper.AppPreferences;
import io.github.virresh.matvt.services.MouseEventService;

/**
 * Boss key handling: the long-press path, the toggle path, and the device behaviour that
 * broke the original implementation.
 * <p>
 * Some remotes/devices do not report a held key as one press with repeats — they emit a
 * stream of discrete down/up pairs. The original code started an 800ms timer on the first
 * ACTION_DOWN and cancelled it on any ACTION_UP, so on those devices a hold could never
 * complete, and in toggle mode each re-report cycled the mode again. These tests pin both
 * the plain and the re-reported shapes of a hold.
 */
@RunWith(RobolectricTestRunner.class)
public class BossKeyTest {

    /** Matches BOSS_KEY_LONG_PRESS_MS in BaseEngine. */
    private static final long LONG_PRESS_MS = 800;
    /** Matches BOSS_KEY_REPEAT_GAP_MS in BaseEngine. */
    private static final long REPEAT_GAP_MS = 250;

    private static final int BOSS_KEY = KeyEvent.KEYCODE_VOLUME_MUTE;

    private AppPreferences appPreferences;
    private RecordingEngine engine;

    @Before
    public void setUp() {
        appPreferences = new AppPreferences(EngineTestSupport.context());
        // Keep the assertions about mode changes free of toast plumbing; the toast path has
        // its own coverage in BaseEngineToastTest.
        appPreferences.setHideToastsOptionEnabled(true);
        buildEngine();
    }

    private void buildEngine() {
        engine = new RecordingEngine(appPreferences, newOverlay(), newCursorView(appPreferences));
        AccessibilityService service = Robolectric.setupService(MouseEventService.class);
        engine.init(service);
        engine.updateFromPreferences();
    }

    // ------------------------------------------------------------ long-press path

    @Test
    public void bossKeyIsTheMuteKeyByDefault() {
        assertEquals(BOSS_KEY, engine.bossKey);
        assertFalse(engine.isBossKeySetToToggle);
        assertEquals(OperatingMode.DPAD, engine.operatingMode);
    }

    @Test
    public void holdingTheBossKeyEntersMouseMode() {
        long t0 = now();
        engine.perform(down(BOSS_KEY, t0));

        idleFor(LONG_PRESS_MS + 50);

        assertEquals(OperatingMode.MOUSE, engine.operatingMode);
    }

    @Test
    public void aShortPressDoesNotChangeMode() {
        long t0 = now();
        engine.perform(down(BOSS_KEY, t0));
        idleFor(200);
        engine.perform(up(BOSS_KEY, now()));

        idleFor(LONG_PRESS_MS * 2);

        assertEquals("released well before the threshold", OperatingMode.DPAD, engine.operatingMode);
    }

    @Test
    public void aPressReleasedJustBeforeTheThresholdDoesNotToggle() {
        long t0 = now();
        engine.perform(down(BOSS_KEY, t0));
        idleFor(LONG_PRESS_MS - 100);
        engine.perform(up(BOSS_KEY, now()));

        idleFor(LONG_PRESS_MS);

        assertEquals(OperatingMode.DPAD, engine.operatingMode);
    }

    @Test
    public void holdingTheBossKeyAgainReturnsToDpad() {
        holdBossKey(LONG_PRESS_MS + 50);
        assertEquals(OperatingMode.MOUSE, engine.operatingMode);

        holdBossKey(LONG_PRESS_MS + 50);

        assertEquals(OperatingMode.DPAD, engine.operatingMode);
    }

    @Test
    public void aHoldTogglesOnlyOnceNoMatterHowLongItIsHeld() {
        long t0 = now();
        engine.perform(down(BOSS_KEY, t0));

        // Held for several multiples of the threshold; the watcher keeps polling but must
        // not flip the mode back and forth.
        idleFor(LONG_PRESS_MS * 5);

        assertEquals(OperatingMode.MOUSE, engine.operatingMode);
    }

    @Test
    public void releasingAfterTheToggleDoesNotRevertIt() {
        long t0 = now();
        engine.perform(down(BOSS_KEY, t0));
        idleFor(LONG_PRESS_MS + 50);
        assertEquals(OperatingMode.MOUSE, engine.operatingMode);

        engine.perform(up(BOSS_KEY, now()));
        idleFor(REPEAT_GAP_MS * 4);

        assertEquals(OperatingMode.MOUSE, engine.operatingMode);
    }

    @Test
    public void aShortPressWhileInMouseModeSwitchesToScrollMode() {
        holdBossKey(LONG_PRESS_MS + 50);
        assertEquals(OperatingMode.MOUSE, engine.operatingMode);

        // A fresh short press, not a hold: the down handler cycles MOUSE -> SCROLL directly.
        tapBossKey();

        assertEquals(OperatingMode.SCROLL, engine.operatingMode);
    }

    @Test
    public void aShortPressWhileInScrollModeSwitchesBackToMouseMode() {
        holdBossKey(LONG_PRESS_MS + 50);
        tapBossKey();
        assertEquals(OperatingMode.SCROLL, engine.operatingMode);

        tapBossKey();

        assertEquals(OperatingMode.MOUSE, engine.operatingMode);
    }

    @Test
    public void holdingWhileInScrollModeReturnsToDpad() {
        holdBossKey(LONG_PRESS_MS + 50);
        tapBossKey();
        assertEquals(OperatingMode.SCROLL, engine.operatingMode);

        // The fresh down flips SCROLL -> MOUSE, then the hold completing flips MOUSE -> DPAD.
        holdBossKey(LONG_PRESS_MS + 50);

        assertEquals(OperatingMode.DPAD, engine.operatingMode);
    }

    // ------------------------------------------- re-reported hold (the regression)

    @Test
    public void aHoldReportedAsRepeatedDownUpPairsStillToggles() {
        // The interval and shape here are taken from a real capture (repro_after_fix.log):
        // a held key arrives as down/up pairs roughly 30ms apart, each pair a full
        // ACTION_DOWN + ACTION_UP with repeatCount 0. Under the original implementation the
        // first ACTION_UP cancelled the 800ms timer, so a hold could never complete.
        reReportedHold(30, 1500);

        assertEquals("re-reported repeats must not cancel the hold",
                OperatingMode.MOUSE, engine.operatingMode);
    }

    @Test
    public void aReReportedHoldTogglesOnlyOnceAcrossTheWholeHold() {
        reReportedHold(30, 3000);

        assertEquals("a single long hold is one toggle, however many repeats it produced",
                OperatingMode.MOUSE, engine.operatingMode);
    }

    @Test
    public void aReReportedHoldExactlyOutOfPhaseWithThePollDoesNotToggle() {
        // Documents a known limitation, not desired behaviour. The watcher polls every 100ms
        // and refuses to judge the hold whenever an ACTION_UP arrived within the last 250ms,
        // so whether a re-reported hold ever toggles depends on the poll landing during a
        // down phase. With a 50ms period and the up 25ms into each pair, every poll lands
        // just after an up and the hold is never judged.
        //
        // In the real capture the same effect delayed a toggle to 4.7s into the hold. The
        // deterministic fix is to judge a genuine release by (releasedAt - pressStartedAt)
        // once the coalescing gap has elapsed, instead of deferring on every poll; that
        // change is pending a decision on boss key timing, and this test should be inverted
        // when it lands.
        reReportedHold(50, 2000);

        assertEquals(OperatingMode.DPAD, engine.operatingMode);
    }

    @Test
    public void aReReportedHoldInToggleModeCyclesOnlyOnce() {
        appPreferences.setBossKeyBehaviour(true);
        engine.updateFromPreferences();

        reReportedHold(30, 1000);

        assertEquals("each re-report must not count as a new press",
                OperatingMode.MOUSE, engine.operatingMode);
    }

    @Test
    public void twoPressesSeparatedByMoreThanTheGapAreTwoPresses() {
        appPreferences.setBossKeyBehaviour(true);
        engine.updateFromPreferences();

        tapBossKey();
        assertEquals(OperatingMode.MOUSE, engine.operatingMode);

        idleFor(REPEAT_GAP_MS * 2);
        tapBossKey();

        assertEquals("a genuine second press still cycles", OperatingMode.SCROLL, engine.operatingMode);
    }

    @Test
    public void aReleaseFollowedByAPromptDownIsTreatedAsOneContinuingHold() {
        long t0 = now();
        engine.perform(down(BOSS_KEY, t0));
        idleFor(300);
        engine.perform(up(BOSS_KEY, now()));
        // Back down inside the gap: the watcher must not have concluded "released".
        idleFor(100);
        engine.perform(down(BOSS_KEY, now()));
        idleFor(600);

        assertEquals("the total hold exceeded the threshold without a real release",
                OperatingMode.MOUSE, engine.operatingMode);
    }

    // ----------------------------------------------------------------- toggle path

    @Test
    public void toggleModeCyclesDpadMouseScrollDpad() {
        appPreferences.setBossKeyBehaviour(true);
        engine.updateFromPreferences();

        tapBossKeyAfterGap();
        assertEquals(OperatingMode.MOUSE, engine.operatingMode);

        tapBossKeyAfterGap();
        assertEquals(OperatingMode.SCROLL, engine.operatingMode);

        tapBossKeyAfterGap();
        assertEquals(OperatingMode.DPAD, engine.operatingMode);

        tapBossKeyAfterGap();
        assertEquals("cycles round", OperatingMode.MOUSE, engine.operatingMode);
    }

    @Test
    public void toggleModeIgnoresHoldDuration() {
        appPreferences.setBossKeyBehaviour(true);
        engine.updateFromPreferences();

        long t0 = now();
        engine.perform(down(BOSS_KEY, t0));
        idleFor(LONG_PRESS_MS * 3);

        assertEquals("a long hold in toggle mode is still a single step",
                OperatingMode.MOUSE, engine.operatingMode);
    }

    @Test
    public void toggleModeConsumesTheDownButNotTheUp() {
        appPreferences.setBossKeyBehaviour(true);
        engine.updateFromPreferences();

        assertTrue("the down drove the mode change, so it must not also reach the system",
                engine.perform(down(BOSS_KEY, now())));
        idleFor(60);
        assertFalse("nothing is pending on the up in toggle mode",
                engine.perform(up(BOSS_KEY, now())));
    }

    // --------------------------------------------------------------- disabled path

    @Test
    public void disablingTheBossKeyLeavesTheModeAlone() {
        appPreferences.setBossKeyDisabled(true);
        engine.updateFromPreferences();

        assertFalse(engine.perform(down(BOSS_KEY, now())));
        idleFor(LONG_PRESS_MS * 2);

        assertEquals(OperatingMode.DPAD, engine.operatingMode);
    }

    @Test
    public void disablingTheBossKeyDoesNotConsumeTheKey() {
        appPreferences.setBossKeyDisabled(true);
        engine.updateFromPreferences();

        assertFalse("the volume mute key must keep muting", engine.perform(up(BOSS_KEY, now())));
    }

    // ------------------------------------------------------------ event consumption

    @Test
    public void longPressModeConsumesTheDownEvent() {
        assertTrue("the boss key must not reach the system while it may be a hold",
                engine.perform(down(BOSS_KEY, now())));
    }

    @Test
    public void longPressModeLetsTheUpEventThroughWhileInDpadMode() {
        long t0 = now();
        engine.perform(down(BOSS_KEY, t0));
        idleFor(100);

        assertFalse("a short tap in dpad mode should still mute the TV",
                engine.perform(up(BOSS_KEY, now())));
    }

    @Test
    public void longPressModeConsumesTheUpEventWhileInMouseMode() {
        holdBossKey(LONG_PRESS_MS + 50);

        long t0 = now();
        engine.perform(down(BOSS_KEY, t0));
        idleFor(100);

        assertTrue("in mouse mode the boss key belongs to the app",
                engine.perform(up(BOSS_KEY, now())));
    }

    // ------------------------------------------------------- custom boss key value

    @Test
    public void aCustomBossKeyIsHonoured() {
        appPreferences.setBossKeyValue(KeyEvent.KEYCODE_PROG_RED);
        engine.updateFromPreferences();

        holdBossKey(KeyEvent.KEYCODE_PROG_RED, LONG_PRESS_MS + 50);

        assertEquals(OperatingMode.MOUSE, engine.operatingMode);
    }

    @Test
    public void aCustomBossKeyIsHonouredWithoutTheOverrideFlag() {
        // Upgrading users can have a custom key stored with CB_OVERRIDE_STAT still false,
        // because the old save path compared the flag against the previous value. The engine
        // reads the raw value for exactly this reason.
        appPreferences.setBossKeyValue(KeyEvent.KEYCODE_PROG_BLUE);
        appPreferences.setOverrideStatus(false);
        engine.updateFromPreferences();

        assertEquals(KeyEvent.KEYCODE_PROG_BLUE, engine.bossKey);
        holdBossKey(KeyEvent.KEYCODE_PROG_BLUE, LONG_PRESS_MS + 50);
        assertEquals(OperatingMode.MOUSE, engine.operatingMode);
    }

    @Test
    public void theOldMuteKeyStopsTogglingOnceRebound() {
        appPreferences.setBossKeyValue(KeyEvent.KEYCODE_PROG_RED);
        engine.updateFromPreferences();

        holdBossKey(KeyEvent.KEYCODE_VOLUME_MUTE, LONG_PRESS_MS + 50);

        assertEquals(OperatingMode.DPAD, engine.operatingMode);
    }

    // ----------------------------------------------------------- teardown behaviour

    @Test
    public void destroyStopsAPendingHoldFromTogglingLater() {
        long t0 = now();
        engine.perform(down(BOSS_KEY, t0));
        idleFor(100);

        engine.destroy();
        idleFor(LONG_PRESS_MS * 2);

        assertEquals("a destroyed engine must not keep flipping modes",
                OperatingMode.DPAD, engine.operatingMode);
    }

    // ----------------------------------------------------------------------- helpers

    private static long now() {
        return SystemClock.uptimeMillis();
    }

    private static void idleFor(long millis) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(millis));
    }

    private static void advanceTo(long uptime) {
        long delta = uptime - now();
        if (delta > 0) {
            idleFor(delta);
        }
    }

    private void holdBossKey(long durationMs) {
        holdBossKey(BOSS_KEY, durationMs);
    }

    private void holdBossKey(int keyCode, long durationMs) {
        engine.perform(down(keyCode, now()));
        idleFor(durationMs);
        engine.perform(up(keyCode, now()));
        // Let the watcher observe the release and stand down.
        idleFor(REPEAT_GAP_MS * 2);
    }

    /**
     * Feeds a hold that the device re-reports as discrete down/up pairs, the way the emulator
     * and some remotes do. Each pair is one {@code periodMs} cycle with the release landing
     * mid-cycle, and the events keep coming for {@code totalMs}.
     */
    private void reReportedHold(long periodMs, long totalMs) {
        long start = now();
        for (long t = 0; t <= totalMs; t += periodMs) {
            advanceTo(start + t);
            engine.perform(down(BOSS_KEY, now()));
            advanceTo(start + t + periodMs / 2);
            engine.perform(up(BOSS_KEY, now()));
        }
    }

    private void tapBossKey() {
        engine.perform(down(BOSS_KEY, now()));
        idleFor(60);
        engine.perform(up(BOSS_KEY, now()));
        idleFor(REPEAT_GAP_MS * 2);
    }

    /** A tap far enough from the previous event that it cannot be coalesced into it. */
    private void tapBossKeyAfterGap() {
        idleFor(REPEAT_GAP_MS * 2);
        tapBossKey();
    }
}
