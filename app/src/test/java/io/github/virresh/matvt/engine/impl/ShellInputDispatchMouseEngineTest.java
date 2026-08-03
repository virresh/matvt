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
import org.robolectric.annotation.Config;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import io.github.virresh.matvt.engine.impl.BaseEngine.OperatingMode;
import io.github.virresh.matvt.helper.AppPreferences;
import io.github.virresh.matvt.services.MouseEventService;
import io.github.virresh.matvt.view.MouseCursorView;
import io.github.virresh.matvt.view.OverlayView;

/**
 * The shell/adb engine, which sends taps and swipes over a local adb connection. The socket
 * itself is out of scope for a unit test — these tests pin what the engine asks adb to do.
 */
@RunWith(RobolectricTestRunner.class)
public class ShellInputDispatchMouseEngineTest {

    private static final int CENTRE_X = EngineTestSupport.SCREEN_WIDTH / 2;
    private static final int CENTRE_Y = EngineTestSupport.SCREEN_HEIGHT / 2;
    private static final long MOVE_TICK_MS = 30;

    /** Intercepts the two public entry points that would otherwise open an adb socket. */
    private static class CapturingShellEngine extends ShellInputDispatchMouseEngine {
        final List<String> taps = new ArrayList<>();
        final List<String> swipes = new ArrayList<>();

        CapturingShellEngine(AppPreferences p, OverlayView ov, MouseCursorView cv) {
            super(p, ov, cv);
        }

        @Override
        public void shellTap(Integer x, Integer y) {
            taps.add(x + "," + y);
        }

        @Override
        public void shellSwipe(Integer x1, Integer y1, Integer x2, Integer y2, Integer duration) {
            swipes.add(x1 + "," + y1 + "," + x2 + "," + y2 + "," + duration);
        }
    }

    private AppPreferences appPreferences;
    private CapturingShellEngine engine;

    @Before
    public void setUp() {
        appPreferences = new AppPreferences(EngineTestSupport.context());
        appPreferences.setHideToastsOptionEnabled(true);
        buildEngine();
    }

    private void buildEngine() {
        engine = new CapturingShellEngine(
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

        assertEquals(List.of(CENTRE_X + "," + CENTRE_Y), engine.taps);
    }

    @Test
    public void theTapFollowsThePointerAfterMoving() {
        engine.setOperatingMode(OperatingMode.MOUSE);
        engine.perform(down(KeyEvent.KEYCODE_DPAD_RIGHT, now()));
        idleFor(6 * MOVE_TICK_MS);
        engine.perform(up(KeyEvent.KEYCODE_DPAD_RIGHT, now()));
        int movedX = (int) engine.mPointerControl.getPointerLocation().x;

        engine.perform(down(KeyEvent.KEYCODE_DPAD_CENTER, now()));
        engine.perform(up(KeyEvent.KEYCODE_DPAD_CENTER, now()));

        assertTrue(movedX > CENTRE_X);
        assertEquals(List.of(movedX + "," + CENTRE_Y), engine.taps);
    }

    @Test
    public void aCustomConfirmKeyStillTaps() {
        appPreferences.setConfirmKeyValue(KeyEvent.KEYCODE_BUTTON_A);
        engine.updateFromPreferences();
        engine.setOperatingMode(OperatingMode.MOUSE);

        engine.perform(down(KeyEvent.KEYCODE_BUTTON_A, now()));
        engine.perform(up(KeyEvent.KEYCODE_BUTTON_A, now()));

        assertEquals(List.of(CENTRE_X + "," + CENTRE_Y), engine.taps);
    }

    // --------------------------------------------------------------------- swiping

    @Test
    public void scrollingSwipesFromThePointer() {
        appPreferences.setScrollSpeed(4);
        engine.updateFromPreferences();
        engine.setOperatingMode(OperatingMode.SCROLL);

        engine.perform(down(KeyEvent.KEYCODE_DPAD_UP, now()));

        // Reach is momentum + 75 with momentum starting at zero; duration is scrollSpeed + 20.
        assertEquals(List.of(CENTRE_X + "," + CENTRE_Y + "," + CENTRE_X + "," + (CENTRE_Y + 75) + ",24"),
                engine.swipes);
    }

    @Test
    public void scrollSpeedSetsTheRequestedDuration() {
        appPreferences.setScrollSpeed(30);
        engine.updateFromPreferences();
        engine.setOperatingMode(OperatingMode.SCROLL);

        engine.perform(down(KeyEvent.KEYCODE_DPAD_UP, now()));

        assertTrue("30 + 20 = 50", engine.swipes.get(0).endsWith(",50"));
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

        engine.perform(down(KeyEvent.KEYCODE_PROG_YELLOW, now()));

        assertEquals(1, engine.swipes.size());
    }

    @Test
    public void consecutiveScrollsAreAllSentWithoutACooldown() {
        // Unlike the hybrid engine, this one has no queue-blocking gate: every key press
        // becomes a swipe request.
        engine.setOperatingMode(OperatingMode.SCROLL);

        engine.perform(down(KeyEvent.KEYCODE_DPAD_UP, now()));
        engine.perform(down(KeyEvent.KEYCODE_DPAD_UP, now()));
        engine.perform(down(KeyEvent.KEYCODE_DPAD_UP, now()));

        assertEquals(3, engine.swipes.size());
    }

    // ------------------------------------------------------------------- quiet paths

    @Test
    public void nothingIsSentInDpadMode() {
        engine.perform(down(KeyEvent.KEYCODE_DPAD_UP, now()));
        engine.perform(down(KeyEvent.KEYCODE_DPAD_CENTER, now()));
        engine.perform(up(KeyEvent.KEYCODE_DPAD_CENTER, now()));

        assertTrue(engine.taps.isEmpty());
        assertTrue(engine.swipes.isEmpty());
    }

    @Test
    public void movementIsLocalAndSendsNothing() {
        engine.setOperatingMode(OperatingMode.MOUSE);

        engine.perform(down(KeyEvent.KEYCODE_DPAD_RIGHT, now()));
        idleFor(6 * MOVE_TICK_MS);
        engine.perform(up(KeyEvent.KEYCODE_DPAD_RIGHT, now()));

        assertTrue(engine.taps.isEmpty());
        assertTrue(engine.swipes.isEmpty());
    }

    @Test
    public void aDestroyedEngineSendsNothing() {
        engine.setOperatingMode(OperatingMode.MOUSE);
        engine.destroy();

        engine.perform(down(KeyEvent.KEYCODE_DPAD_CENTER, now()));
        engine.perform(up(KeyEvent.KEYCODE_DPAD_CENTER, now()));

        assertTrue(engine.taps.isEmpty());
    }

    @Test
    public void destroyIsSafeToCallTwice() {
        engine.destroy();
        engine.destroy();
    }

    @Test
    public void theEngineStillHandlesTheBossKey() {
        assertTrue(engine.perform(down(KeyEvent.KEYCODE_VOLUME_MUTE, now())));
    }

    // ------------------------------------------------------------------- the SDK gate

    @Test
    @Config(sdk = 24)
    public void belowAndroidOreoTheEngineStartsButSendsNothing() {
        // adb input needs API 26+, so init() skips building the adb thread entirely. The
        // guard in sendShellInput is what keeps a tap from dereferencing the null handler.
        ShellInputDispatchMouseEngine plainEngine = new ShellInputDispatchMouseEngine(
                appPreferences, newOverlay(), newCursorView(appPreferences));
        plainEngine.init(Robolectric.setupService(MouseEventService.class));
        plainEngine.updateFromPreferences();
        plainEngine.setOperatingMode(OperatingMode.MOUSE);

        plainEngine.perform(down(KeyEvent.KEYCODE_DPAD_CENTER, now()));
        plainEngine.perform(up(KeyEvent.KEYCODE_DPAD_CENTER, now()));

        plainEngine.destroy();
    }

    @Test
    @Config(sdk = 24)
    public void belowAndroidOreoModeSwitchingStillWorks() {
        ShellInputDispatchMouseEngine plainEngine = new ShellInputDispatchMouseEngine(
                appPreferences, newOverlay(), newCursorView(appPreferences));
        plainEngine.init(Robolectric.setupService(MouseEventService.class));
        plainEngine.updateFromPreferences();

        plainEngine.perform(down(KeyEvent.KEYCODE_INFO, now()));

        assertEquals("the pointer overlay is still usable, only adb output is unavailable",
                OperatingMode.MOUSE, plainEngine.operatingMode);
        plainEngine.destroy();
    }

    // ----------------------------------------------------------------------- helpers

    /** Uses a fresh engine each time so accumulated momentum cannot shift the endpoint. */
    private void assertSwipeEndpoint(int keyCode, int expectedX, int expectedY) {
        buildEngine();
        engine.setOperatingMode(OperatingMode.SCROLL);
        appPreferences.setScrollSpeed(4);
        engine.updateFromPreferences();

        engine.perform(down(keyCode, now()));

        assertEquals("swipe for keyCode " + keyCode,
                CENTRE_X + "," + CENTRE_Y + "," + expectedX + "," + expectedY + ",24",
                engine.swipes.get(0));
    }

    private static long now() {
        return SystemClock.uptimeMillis();
    }

    private static void idleFor(long millis) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(millis));
    }
}
