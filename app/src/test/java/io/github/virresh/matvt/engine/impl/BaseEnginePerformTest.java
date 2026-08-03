package io.github.virresh.matvt.engine.impl;

import static io.github.virresh.matvt.engine.impl.EngineTestSupport.SCREEN_HEIGHT;
import static io.github.virresh.matvt.engine.impl.EngineTestSupport.SCREEN_WIDTH;
import static io.github.virresh.matvt.engine.impl.EngineTestSupport.down;
import static io.github.virresh.matvt.engine.impl.EngineTestSupport.newCursorView;
import static io.github.virresh.matvt.engine.impl.EngineTestSupport.newOverlay;
import static io.github.virresh.matvt.engine.impl.EngineTestSupport.up;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.accessibilityservice.AccessibilityService;
import android.os.CountDownTimer;
import android.os.Looper;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowCountDownTimer;

import java.time.Duration;
import java.util.Collections;

import io.github.virresh.matvt.engine.impl.BaseEngine.OperatingMode;
import io.github.virresh.matvt.helper.AppPreferences;
import io.github.virresh.matvt.services.MouseEventService;
import io.github.virresh.matvt.view.MouseCursorView;

/**
 * How {@link BaseEngine#perform} routes keys in each operating mode: what moves the pointer,
 * what scrolls, what clicks, and what is handed back to the system.
 */
@RunWith(RobolectricTestRunner.class)
public class BaseEnginePerformTest {

    /** The repeat interval of the movement timer in BaseEngine.attachTimer. */
    private static final long MOVE_TICK_MS = 30;

    private AppPreferences appPreferences;
    private MouseCursorView cursorView;
    private RecordingEngine engine;

    @Before
    public void setUp() {
        appPreferences = new AppPreferences(EngineTestSupport.context());
        appPreferences.setHideToastsOptionEnabled(true);
        cursorView = newCursorView(appPreferences);
        engine = new RecordingEngine(appPreferences, newOverlay(), cursorView);
        AccessibilityService service = Robolectric.setupService(MouseEventService.class);
        engine.init(service);
        engine.updateFromPreferences();
    }

    @Test
    public void theFixtureScreenSizeIsWhatTheTestsAssume() {
        // Attaching to the WindowManager makes Robolectric lay the overlay out to the display
        // size from robolectric.properties, overriding the fixture's own measure/layout. If
        // that display ever changes, fail here rather than in a dozen coordinate assertions.
        assertEquals(SCREEN_WIDTH / 2f, engine.pointer().x, 0.001f);
        assertEquals(SCREEN_HEIGHT / 2f, engine.pointer().y, 0.001f);
    }

    // ------------------------------------------------------------------- dpad mode

    @Test
    public void dpadModeIsTheStartingMode() {
        assertEquals(OperatingMode.DPAD, engine.operatingMode);
    }

    @Test
    public void dpadModePassesDirectionKeysStraightThrough() {
        for (int keyCode : new int[]{KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT}) {
            assertFalse("keyCode " + keyCode + " must reach the system in dpad mode",
                    engine.perform(down(keyCode, now())));
            assertFalse(engine.perform(up(keyCode, now())));
        }
    }

    @Test
    public void dpadModePassesTheConfirmKeyThrough() {
        assertFalse(engine.perform(down(KeyEvent.KEYCODE_DPAD_CENTER, now())));
        assertFalse(engine.perform(up(KeyEvent.KEYCODE_DPAD_CENTER, now())));
        assertTrue("no click should be synthesised in dpad mode", engine.clickedKeyCodes.isEmpty());
    }

    @Test
    public void dpadModeDoesNotScroll() {
        engine.perform(down(KeyEvent.KEYCODE_DPAD_UP, now()));
        idle();

        assertTrue(engine.scrolledKeyCodes.isEmpty());
    }

    // -------------------------------------------------------------- the info key

    @Test
    public void theInfoKeyTogglesStraightIntoMouseMode() {
        assertTrue(engine.perform(down(KeyEvent.KEYCODE_INFO, now())));

        assertEquals(OperatingMode.MOUSE, engine.operatingMode);
    }

    @Test
    public void theInfoKeyTogglesBackToDpadFromMouseMode() {
        engine.perform(down(KeyEvent.KEYCODE_INFO, now()));
        assertTrue(engine.perform(down(KeyEvent.KEYCODE_INFO, now())));

        assertEquals(OperatingMode.DPAD, engine.operatingMode);
    }

    @Test
    public void theInfoKeyTogglesBackToDpadFromScrollMode() {
        engine.setOperatingMode(OperatingMode.SCROLL);

        engine.perform(down(KeyEvent.KEYCODE_INFO, now()));

        assertEquals("anything that is not dpad goes back to dpad",
                OperatingMode.DPAD, engine.operatingMode);
    }

    @Test
    public void theInfoKeyUpEventIsNotSpecial() {
        engine.setOperatingMode(OperatingMode.MOUSE);

        assertFalse(engine.perform(up(KeyEvent.KEYCODE_INFO, now())));
        assertEquals(OperatingMode.MOUSE, engine.operatingMode);
    }

    // ------------------------------------------------------------------ mouse mode

    @Test
    public void mouseModeConsumesDirectionKeys() {
        engine.setOperatingMode(OperatingMode.MOUSE);

        assertTrue(engine.perform(down(KeyEvent.KEYCODE_DPAD_RIGHT, now())));
        assertTrue(engine.perform(up(KeyEvent.KEYCODE_DPAD_RIGHT, now())));
    }

    @Test
    public void mouseModeMovesThePointerWhileADirectionKeyIsHeld() {
        engine.setOperatingMode(OperatingMode.MOUSE);
        float startX = engine.pointer().x;

        engine.perform(down(KeyEvent.KEYCODE_DPAD_RIGHT, now()));
        // Ticks land at +0, +30, +60 and +90ms. Each moves by the momentum accumulated so
        // far, which starts at zero, so the total displacement is 0 + 1 + 2 + 3.
        idleFor(3 * MOVE_TICK_MS);

        assertEquals(startX + 6, engine.pointer().x, 0.001f);
        assertEquals("horizontal movement must not drift vertically",
                SCREEN_HEIGHT / 2f, engine.pointer().y, 0.001f);
    }

    @Test
    public void momentumAcceleratesTheLongerAKeyIsHeld() {
        engine.setOperatingMode(OperatingMode.MOUSE);

        engine.perform(down(KeyEvent.KEYCODE_DPAD_RIGHT, now()));
        idleFor(3 * MOVE_TICK_MS);
        float afterFourTicks = engine.pointer().x - SCREEN_WIDTH / 2f;
        idleFor(3 * MOVE_TICK_MS);
        float afterEightTicks = engine.pointer().x - SCREEN_WIDTH / 2f;

        assertTrue("later ticks must cover more ground than earlier ones",
                afterEightTicks - afterFourTicks > afterFourTicks);
    }

    @Test
    public void eachDirectionMovesTheRightWay() {
        engine.setOperatingMode(OperatingMode.MOUSE);

        assertMovement(KeyEvent.KEYCODE_DPAD_LEFT, -1, 0);
        assertMovement(KeyEvent.KEYCODE_DPAD_RIGHT, 1, 0);
        assertMovement(KeyEvent.KEYCODE_DPAD_UP, 0, -1);
        assertMovement(KeyEvent.KEYCODE_DPAD_DOWN, 0, 1);
    }

    @Test
    public void releasingTheKeyStopsThePointer() {
        engine.setOperatingMode(OperatingMode.MOUSE);
        engine.perform(down(KeyEvent.KEYCODE_DPAD_RIGHT, now()));
        idleFor(3 * MOVE_TICK_MS);

        engine.perform(up(KeyEvent.KEYCODE_DPAD_RIGHT, now()));
        float restingX = engine.pointer().x;
        idleFor(10 * MOVE_TICK_MS);

        assertEquals("the movement timer must be detached on release",
                restingX, engine.pointer().x, 0.001f);
    }

    @Test
    public void releasingTheKeyResetsMomentum() {
        engine.setOperatingMode(OperatingMode.MOUSE);
        engine.perform(down(KeyEvent.KEYCODE_DPAD_RIGHT, now()));
        idleFor(6 * MOVE_TICK_MS);
        assertTrue(engine.momentum() > 1);

        engine.perform(up(KeyEvent.KEYCODE_DPAD_RIGHT, now()));

        assertEquals("the next press starts slow again", 0, engine.momentum());
    }

    @Test
    public void movingMakesTheCursorVisible() {
        engine.setOperatingMode(OperatingMode.MOUSE);
        cursorView.setVisibility(View.INVISIBLE);

        engine.perform(down(KeyEvent.KEYCODE_DPAD_RIGHT, now()));
        idle();

        assertEquals(View.VISIBLE, cursorView.getVisibility());
    }

    @Test
    public void releasingTheKeyArmsTheTenSecondDisappearTimer() {
        engine.setOperatingMode(OperatingMode.MOUSE);
        engine.perform(down(KeyEvent.KEYCODE_DPAD_RIGHT, now()));
        idle();
        engine.perform(up(KeyEvent.KEYCODE_DPAD_RIGHT, now()));

        ShadowCountDownTimer timer = shadowOfTimer();
        assertTrue(timer.hasStarted());
        assertEquals(10_000, timer.getMillisInFuture());
    }

    @Test
    public void theCursorDisappearsWhenTheIdleTimerFinishes() {
        // Robolectric stubs CountDownTimer's scheduling, so the timeout is driven by hand
        // rather than by advancing the looper.
        engine.setOperatingMode(OperatingMode.MOUSE);
        engine.perform(down(KeyEvent.KEYCODE_DPAD_RIGHT, now()));
        idle();
        engine.perform(up(KeyEvent.KEYCODE_DPAD_RIGHT, now()));
        assertEquals(View.VISIBLE, cursorView.getVisibility());

        shadowOfTimer().invokeFinish();

        assertEquals(View.INVISIBLE, cursorView.getVisibility());
    }

    @Test
    public void movingAgainRearmsTheDisappearTimer() {
        engine.setOperatingMode(OperatingMode.MOUSE);
        engine.perform(down(KeyEvent.KEYCODE_DPAD_RIGHT, now()));
        idle();
        engine.perform(up(KeyEvent.KEYCODE_DPAD_RIGHT, now()));
        CountDownTimer first = engine.disappearTimer;

        engine.perform(down(KeyEvent.KEYCODE_DPAD_LEFT, now()));
        idle();
        engine.perform(up(KeyEvent.KEYCODE_DPAD_LEFT, now()));

        assertNotSame("a fresh timeout must start from the last movement",
                first, engine.disappearTimer);
        assertTrue(shadowOfTimer().hasStarted());
    }

    @Test
    public void switchingBackToDpadHidesTheCursor() {
        engine.setOperatingMode(OperatingMode.MOUSE);
        assertEquals(View.VISIBLE, cursorView.getVisibility());

        engine.setOperatingMode(OperatingMode.DPAD);

        assertEquals(View.INVISIBLE, cursorView.getVisibility());
    }

    @Test
    public void mouseModeDoesNotScrollWithDirectionKeys() {
        engine.setOperatingMode(OperatingMode.MOUSE);

        engine.perform(down(KeyEvent.KEYCODE_DPAD_UP, now()));
        idleFor(3 * MOVE_TICK_MS);

        assertTrue("direction keys move the pointer in mouse mode, they do not scroll",
                engine.scrolledKeyCodes.isEmpty());
    }

    // ----------------------------------------------------------------- scroll mode

    @Test
    public void scrollModeScrollsInsteadOfMoving() {
        engine.setOperatingMode(OperatingMode.SCROLL);
        float startX = engine.pointer().x;

        assertTrue(engine.perform(down(KeyEvent.KEYCODE_DPAD_UP, now())));

        assertEquals(Collections.singletonList(KeyEvent.KEYCODE_DPAD_UP), engine.scrolledKeyCodes);
        assertEquals("the pointer stays put while scrolling", startX, engine.pointer().x, 0.001f);
    }

    @Test
    public void scrollModeHandlesAllFourDirections() {
        engine.setOperatingMode(OperatingMode.SCROLL);

        engine.perform(down(KeyEvent.KEYCODE_DPAD_UP, now()));
        engine.perform(down(KeyEvent.KEYCODE_DPAD_DOWN, now()));
        engine.perform(down(KeyEvent.KEYCODE_DPAD_LEFT, now()));
        engine.perform(down(KeyEvent.KEYCODE_DPAD_RIGHT, now()));

        assertEquals(4, engine.scrolledKeyCodes.size());
    }

    @Test
    public void scrollDirectionsAreInvertedRelativeToMovement() {
        // Scrolling up means swiping the content down, so the maps deliberately disagree.
        assertEquals(PointerControl.DOWN,
                (int) BaseEngine.scrollCodeMap.get(KeyEvent.KEYCODE_DPAD_UP));
        assertEquals(PointerControl.UP,
                (int) BaseEngine.movementCodeMap.get(KeyEvent.KEYCODE_DPAD_UP));
    }

    // ------------------------------------------------------------------ colour keys

    @Test
    public void colourKeysScrollEvenInMouseMode() {
        engine.setOperatingMode(OperatingMode.MOUSE);

        assertTrue(engine.perform(down(KeyEvent.KEYCODE_PROG_RED, now())));

        assertEquals(Collections.singletonList(KeyEvent.KEYCODE_PROG_RED), engine.scrolledKeyCodes);
    }

    @Test
    public void allFourColourKeysScroll() {
        engine.setOperatingMode(OperatingMode.MOUSE);

        engine.perform(down(KeyEvent.KEYCODE_PROG_RED, now()));
        engine.perform(down(KeyEvent.KEYCODE_PROG_GREEN, now()));
        engine.perform(down(KeyEvent.KEYCODE_PROG_BLUE, now()));
        engine.perform(down(KeyEvent.KEYCODE_PROG_YELLOW, now()));

        assertEquals(4, engine.scrolledKeyCodes.size());
    }

    @Test
    public void colourKeysDoNotMoveThePointer() {
        engine.setOperatingMode(OperatingMode.MOUSE);
        float startX = engine.pointer().x;

        engine.perform(down(KeyEvent.KEYCODE_PROG_BLUE, now()));
        idleFor(3 * MOVE_TICK_MS);

        assertEquals(startX, engine.pointer().x, 0.001f);
    }

    @Test
    public void colourKeysAreIgnoredInDpadMode() {
        assertFalse(engine.perform(down(KeyEvent.KEYCODE_PROG_RED, now())));
        assertTrue(engine.scrolledKeyCodes.isEmpty());
    }

    // ----------------------------------------------------------------- confirm key

    @Test
    public void confirmKeyClicksWhenThePointerHasNotMoved() {
        engine.setOperatingMode(OperatingMode.MOUSE);

        assertTrue("the down must be swallowed so the system does not also act on it",
                engine.perform(down(KeyEvent.KEYCODE_DPAD_CENTER, now())));
        engine.perform(up(KeyEvent.KEYCODE_DPAD_CENTER, now()));

        assertEquals(Collections.singletonList(KeyEvent.KEYCODE_DPAD_CENTER), engine.clickedKeyCodes);
    }

    @Test
    public void confirmKeyClicksAtThePointerLocation() {
        engine.setOperatingMode(OperatingMode.MOUSE);
        engine.perform(down(KeyEvent.KEYCODE_DPAD_RIGHT, now()));
        idleFor(6 * MOVE_TICK_MS);
        engine.perform(up(KeyEvent.KEYCODE_DPAD_RIGHT, now()));
        float movedX = engine.pointer().x;
        assertNotEquals(SCREEN_WIDTH / 2f, movedX, 0.001f);

        engine.perform(down(KeyEvent.KEYCODE_DPAD_CENTER, now()));
        engine.perform(up(KeyEvent.KEYCODE_DPAD_CENTER, now()));

        assertEquals(1, engine.clickPoints.size());
        assertEquals(movedX, engine.clickPoints.get(0).x, 0.001f);
    }

    @Test
    public void confirmKeyDoesNotClickIfThePointerMovedWhileHeld() {
        engine.setOperatingMode(OperatingMode.MOUSE);
        engine.perform(down(KeyEvent.KEYCODE_DPAD_CENTER, now()));

        // A drag: the pointer moves between the press and the release.
        engine.perform(down(KeyEvent.KEYCODE_DPAD_RIGHT, now()));
        idleFor(6 * MOVE_TICK_MS);
        engine.perform(up(KeyEvent.KEYCODE_DPAD_RIGHT, now()));

        engine.perform(up(KeyEvent.KEYCODE_DPAD_CENTER, now()));

        assertTrue("dragging is not implemented, so nothing should be clicked",
                engine.clickedKeyCodes.isEmpty());
    }

    @Test
    public void confirmKeyUpIsNotConsumed() {
        // Documents existing behaviour: the click is dispatched but the release is still
        // handed back to the system. Harmless in practice because the matching down was
        // consumed, so the system never saw a press to complete.
        engine.setOperatingMode(OperatingMode.MOUSE);
        engine.perform(down(KeyEvent.KEYCODE_DPAD_CENTER, now()));

        assertFalse(engine.perform(up(KeyEvent.KEYCODE_DPAD_CENTER, now())));
        assertEquals(1, engine.clickedKeyCodes.size());
    }

    @Test
    public void aCustomConfirmKeyClicks() {
        appPreferences.setConfirmKeyValue(KeyEvent.KEYCODE_BUTTON_A);
        engine.updateFromPreferences();
        engine.setOperatingMode(OperatingMode.MOUSE);

        assertTrue(engine.perform(down(KeyEvent.KEYCODE_BUTTON_A, now())));
        engine.perform(up(KeyEvent.KEYCODE_BUTTON_A, now()));

        assertEquals(Collections.singletonList(KeyEvent.KEYCODE_BUTTON_A), engine.clickedKeyCodes);
    }

    @Test
    public void theDefaultConfirmKeyStopsClickingOnceRebound() {
        appPreferences.setConfirmKeyValue(KeyEvent.KEYCODE_BUTTON_A);
        engine.updateFromPreferences();
        engine.setOperatingMode(OperatingMode.MOUSE);

        assertFalse(engine.perform(down(KeyEvent.KEYCODE_DPAD_CENTER, now())));
        engine.perform(up(KeyEvent.KEYCODE_DPAD_CENTER, now()));

        assertTrue(engine.clickedKeyCodes.isEmpty());
    }

    @Test
    public void confirmKeyClicksInScrollModeToo() {
        engine.setOperatingMode(OperatingMode.SCROLL);

        engine.perform(down(KeyEvent.KEYCODE_DPAD_CENTER, now()));
        engine.perform(up(KeyEvent.KEYCODE_DPAD_CENTER, now()));

        assertEquals(1, engine.clickedKeyCodes.size());
    }

    // ------------------------------------------------------- clicking at the border

    @Test
    public void pushingIntoTheBorderClicksInsteadOfMoving() {
        appPreferences.setMouseBordered(true);
        engine.updateFromPreferences();
        engine.setOperatingMode(OperatingMode.MOUSE);

        // Drive the pointer into the left edge and keep pushing.
        engine.perform(down(KeyEvent.KEYCODE_DPAD_LEFT, now()));
        idleFor(200 * MOVE_TICK_MS);
        engine.perform(up(KeyEvent.KEYCODE_DPAD_LEFT, now()));
        assertEquals(KeyEvent.KEYCODE_DPAD_LEFT, engine.pointerControl().isStuckAtSide());

        engine.perform(down(KeyEvent.KEYCODE_DPAD_LEFT, now()));

        assertEquals("a further push at the edge is a click",
                Collections.singletonList(KeyEvent.KEYCODE_DPAD_LEFT), engine.clickedKeyCodes);
    }

    @Test
    public void pushingAwayFromTheBorderMovesAgain() {
        appPreferences.setMouseBordered(true);
        engine.updateFromPreferences();
        engine.setOperatingMode(OperatingMode.MOUSE);
        engine.perform(down(KeyEvent.KEYCODE_DPAD_LEFT, now()));
        idleFor(200 * MOVE_TICK_MS);
        engine.perform(up(KeyEvent.KEYCODE_DPAD_LEFT, now()));

        engine.perform(down(KeyEvent.KEYCODE_DPAD_RIGHT, now()));
        idleFor(3 * MOVE_TICK_MS);

        assertTrue(engine.clickedKeyCodes.isEmpty());
        assertTrue("moved back off the edge", engine.pointer().x > 0);
    }

    // ---------------------------------------------------------------------- helpers

    private void assertMovement(int keyCode, int expectedXSign, int expectedYSign) {
        engine.pointerControl().reset();
        float startX = engine.pointer().x;
        float startY = engine.pointer().y;

        engine.perform(down(keyCode, now()));
        idleFor(3 * MOVE_TICK_MS);
        engine.perform(up(keyCode, now()));

        assertEquals("x direction for keyCode " + keyCode,
                expectedXSign, (int) Math.signum(engine.pointer().x - startX));
        assertEquals("y direction for keyCode " + keyCode,
                expectedYSign, (int) Math.signum(engine.pointer().y - startY));
    }

    private ShadowCountDownTimer shadowOfTimer() {
        return Shadow.extract(engine.disappearTimer);
    }

    private static long now() {
        return SystemClock.uptimeMillis();
    }

    private static void idle() {
        shadowOf(Looper.getMainLooper()).idle();
    }

    private static void idleFor(long millis) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(millis));
    }
}
