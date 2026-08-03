package io.github.virresh.matvt.engine.impl;

import static io.github.virresh.matvt.engine.impl.EngineTestSupport.down;
import static io.github.virresh.matvt.engine.impl.EngineTestSupport.newCursorView;
import static io.github.virresh.matvt.engine.impl.EngineTestSupport.newOverlay;
import static io.github.virresh.matvt.engine.impl.EngineTestSupport.up;
import static org.junit.Assert.assertEquals;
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
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowCountDownTimer;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import io.github.virresh.matvt.engine.impl.BaseEngine.OperatingMode;
import io.github.virresh.matvt.helper.AppPreferences;
import io.github.virresh.matvt.services.MouseEventService;
import io.github.virresh.matvt.view.MouseCursorView;
import io.github.virresh.matvt.view.OverlayView;

/**
 * The hybrid engine: pointer movement is drawn locally, but taps and swipes are handed to the
 * platform {@code input} binary. The emitted command lines are the contract under test.
 */
@RunWith(RobolectricTestRunner.class)
public class HybridMouseEngineTest {

    private static final int CENTRE_X = EngineTestSupport.SCREEN_WIDTH / 2;
    private static final int CENTRE_Y = EngineTestSupport.SCREEN_HEIGHT / 2;
    private static final long MOVE_TICK_MS = 30;

    /** Records the shell commands rather than spawning {@code input}. */
    private static class CapturingHybridEngine extends HybridMouseEngine {
        final List<String> commands = new ArrayList<>();

        CapturingHybridEngine(AppPreferences p, OverlayView ov, MouseCursorView cv) {
            super(p, ov, cv);
        }

        @Override
        protected void executeShellCommand(String command) {
            commands.add(command);
        }
    }

    private AppPreferences appPreferences;
    private CapturingHybridEngine engine;

    @Before
    public void setUp() {
        appPreferences = new AppPreferences(EngineTestSupport.context());
        appPreferences.setHideToastsOptionEnabled(true);
        buildEngine();
    }

    private void buildEngine() {
        engine = new CapturingHybridEngine(
                appPreferences, newOverlay(), newCursorView(appPreferences));
        AccessibilityService service = Robolectric.setupService(MouseEventService.class);
        engine.init(service);
        engine.updateFromPreferences();
    }

    // ---------------------------------------------------------------------- tapping

    @Test
    public void confirmKeyTapsAtThePointer() {
        engine.setOperatingMode(OperatingMode.MOUSE);

        engine.perform(down(KeyEvent.KEYCODE_DPAD_CENTER, now()));
        engine.perform(up(KeyEvent.KEYCODE_DPAD_CENTER, now()));

        assertEquals(List.of("input tap " + CENTRE_X + " " + CENTRE_Y), engine.commands);
    }

    @Test
    public void theTapFollowsThePointerAfterMoving() {
        engine.setOperatingMode(OperatingMode.MOUSE);
        engine.perform(down(KeyEvent.KEYCODE_DPAD_RIGHT, now()));
        idleFor(6 * MOVE_TICK_MS);
        engine.perform(up(KeyEvent.KEYCODE_DPAD_RIGHT, now()));
        int movedX = (int) engine.mPointerControl.getPointerLocation().x;
        assertTrue("the pointer should have travelled", movedX > CENTRE_X);

        engine.perform(down(KeyEvent.KEYCODE_DPAD_CENTER, now()));
        engine.perform(up(KeyEvent.KEYCODE_DPAD_CENTER, now()));

        assertEquals(List.of("input tap " + movedX + " " + CENTRE_Y), engine.commands);
    }

    @Test
    public void aCustomConfirmKeyStillTaps() {
        appPreferences.setConfirmKeyValue(KeyEvent.KEYCODE_BUTTON_A);
        engine.updateFromPreferences();
        engine.setOperatingMode(OperatingMode.MOUSE);

        engine.perform(down(KeyEvent.KEYCODE_BUTTON_A, now()));
        engine.perform(up(KeyEvent.KEYCODE_BUTTON_A, now()));

        assertEquals(List.of("input tap " + CENTRE_X + " " + CENTRE_Y), engine.commands);
    }

    // --------------------------------------------------------------------- swiping

    @Test
    public void scrollingSwipesFromThePointer() {
        appPreferences.setScrollSpeed(4);
        engine.updateFromPreferences();
        engine.setOperatingMode(OperatingMode.SCROLL);

        engine.perform(down(KeyEvent.KEYCODE_DPAD_UP, now()));

        // DPAD_UP scrolls the content down, momentum starts at 0 so the reach is 0 + 75,
        // and the duration is 300 - scrollSpeed * 10.
        assertEquals(List.of("input swipe " + CENTRE_X + " " + CENTRE_Y
                        + " " + CENTRE_X + " " + (CENTRE_Y + 75) + " 260"),
                engine.commands);
    }

    @Test
    public void scrollSpeedShortensTheSwipe() {
        appPreferences.setScrollSpeed(20);
        engine.updateFromPreferences();
        engine.setOperatingMode(OperatingMode.SCROLL);

        engine.perform(down(KeyEvent.KEYCODE_DPAD_UP, now()));

        assertTrue("300 - 20 * 10 = 100", engine.commands.get(0).endsWith(" 100"));
    }

    @Test
    public void eachScrollDirectionSwipesTheOppositeWay() {
        assertSwipeEndpoint(KeyEvent.KEYCODE_DPAD_UP, CENTRE_X, CENTRE_Y + 75);
        assertSwipeEndpoint(KeyEvent.KEYCODE_DPAD_DOWN, CENTRE_X, CENTRE_Y - 75);
        assertSwipeEndpoint(KeyEvent.KEYCODE_DPAD_LEFT, CENTRE_X + 75, CENTRE_Y);
        assertSwipeEndpoint(KeyEvent.KEYCODE_DPAD_RIGHT, CENTRE_X - 75, CENTRE_Y);
    }

    @Test
    public void colourKeysSwipeInMouseMode() {
        engine.setOperatingMode(OperatingMode.MOUSE);

        engine.perform(down(KeyEvent.KEYCODE_PROG_RED, now()));

        assertEquals(1, engine.commands.size());
        assertTrue(engine.commands.get(0).startsWith("input swipe"));
    }

    // ------------------------------------------------------- the queue-blocking gate

    @Test
    public void aSecondScrollIsDroppedWhileTheFirstIsStillRunning() {
        engine.setOperatingMode(OperatingMode.SCROLL);

        engine.perform(down(KeyEvent.KEYCODE_DPAD_UP, now()));
        engine.perform(down(KeyEvent.KEYCODE_DPAD_UP, now()));
        engine.perform(down(KeyEvent.KEYCODE_DPAD_UP, now()));

        assertEquals("swipes must not pile up on top of each other", 1, engine.commands.size());
    }

    @Test
    public void theQueueReopensOnceTheCooldownFinishes() {
        engine.setOperatingMode(OperatingMode.SCROLL);
        engine.perform(down(KeyEvent.KEYCODE_DPAD_UP, now()));
        assertEquals(1, engine.commands.size());

        // Robolectric stubs CountDownTimer scheduling, so finish the cooldown by hand.
        finishCooldown();
        engine.perform(down(KeyEvent.KEYCODE_DPAD_UP, now()));

        assertEquals(2, engine.commands.size());
    }

    @Test
    public void theCooldownOutlastsTheSwipeItself() {
        appPreferences.setScrollSpeed(4);
        engine.updateFromPreferences();
        engine.setOperatingMode(OperatingMode.SCROLL);

        engine.perform(down(KeyEvent.KEYCODE_DPAD_UP, now()));

        // Swipe duration 260, cooldown 260 + 200, so the next swipe cannot start early.
        assertEquals(460, cooldownTimer().getMillisInFuture());
    }

    @Test
    public void momentumBuildsAcrossAcceptedSwipes() {
        engine.setOperatingMode(OperatingMode.SCROLL);

        engine.perform(down(KeyEvent.KEYCODE_DPAD_UP, now()));
        finishCooldown();
        engine.perform(down(KeyEvent.KEYCODE_DPAD_UP, now()));

        // The second swipe reaches one pixel further: momentum went from 0 to 1.
        assertEquals("input swipe " + CENTRE_X + " " + CENTRE_Y
                        + " " + CENTRE_X + " " + (CENTRE_Y + 76) + " 260",
                engine.commands.get(1));
    }

    @Test
    public void droppedSwipesDoNotBuildMomentum() {
        engine.setOperatingMode(OperatingMode.SCROLL);

        engine.perform(down(KeyEvent.KEYCODE_DPAD_UP, now()));
        engine.perform(down(KeyEvent.KEYCODE_DPAD_UP, now()));
        engine.perform(down(KeyEvent.KEYCODE_DPAD_UP, now()));
        finishCooldown();
        engine.perform(down(KeyEvent.KEYCODE_DPAD_UP, now()));

        assertEquals("only the two swipes that actually ran count",
                "input swipe " + CENTRE_X + " " + CENTRE_Y
                        + " " + CENTRE_X + " " + (CENTRE_Y + 76) + " 260",
                engine.commands.get(1));
    }

    // ------------------------------------------------------------------- quiet paths

    @Test
    public void nothingIsEmittedInDpadMode() {
        engine.perform(down(KeyEvent.KEYCODE_DPAD_UP, now()));
        engine.perform(down(KeyEvent.KEYCODE_DPAD_CENTER, now()));
        engine.perform(up(KeyEvent.KEYCODE_DPAD_CENTER, now()));

        assertTrue(engine.commands.isEmpty());
    }

    @Test
    public void movementIsLocalAndEmitsNoCommands() {
        engine.setOperatingMode(OperatingMode.MOUSE);

        engine.perform(down(KeyEvent.KEYCODE_DPAD_RIGHT, now()));
        idleFor(6 * MOVE_TICK_MS);
        engine.perform(up(KeyEvent.KEYCODE_DPAD_RIGHT, now()));

        assertTrue("the pointer is drawn, not shelled out", engine.commands.isEmpty());
        assertTrue(engine.mPointerControl.getPointerLocation().x > CENTRE_X);
    }

    @Test
    public void aDestroyedEngineEmitsNothing() {
        engine.setOperatingMode(OperatingMode.MOUSE);
        engine.destroy();

        engine.perform(down(KeyEvent.KEYCODE_DPAD_CENTER, now()));
        engine.perform(up(KeyEvent.KEYCODE_DPAD_CENTER, now()));

        assertTrue("without a service there is nothing to tap into", engine.commands.isEmpty());
    }

    // ----------------------------------------------------------------------- helpers

    /** Uses a fresh engine each time so accumulated momentum cannot shift the endpoint. */
    private void assertSwipeEndpoint(int keyCode, int expectedX, int expectedY) {
        buildEngine();
        engine.setOperatingMode(OperatingMode.SCROLL);

        engine.perform(down(keyCode, now()));

        assertEquals("swipe for keyCode " + keyCode,
                "input swipe " + CENTRE_X + " " + CENTRE_Y + " " + expectedX + " " + expectedY
                        + " 260",
                engine.commands.get(0));
    }

    private ShadowCountDownTimer cooldownTimer() {
        return Shadow.extract(engine.swipeGestureCoolDown);
    }

    private void finishCooldown() {
        cooldownTimer().invokeFinish();
    }

    private static long now() {
        return SystemClock.uptimeMillis();
    }

    private static void idleFor(long millis) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(millis));
    }
}
