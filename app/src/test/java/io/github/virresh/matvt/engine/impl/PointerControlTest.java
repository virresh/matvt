package io.github.virresh.matvt.engine.impl;

import static io.github.virresh.matvt.engine.impl.EngineTestSupport.SCREEN_HEIGHT;
import static io.github.virresh.matvt.engine.impl.EngineTestSupport.SCREEN_WIDTH;
import static io.github.virresh.matvt.engine.impl.EngineTestSupport.newCursorView;
import static io.github.virresh.matvt.engine.impl.EngineTestSupport.newOverlay;
import static org.junit.Assert.assertEquals;

import android.view.KeyEvent;
import android.view.View;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import io.github.virresh.matvt.helper.AppPreferences;
import io.github.virresh.matvt.view.MouseCursorView;
import io.github.virresh.matvt.view.OverlayView;

/**
 * Pointer movement maths, in both free (wrapping) and bordered (clamping) modes.
 */
@RunWith(RobolectricTestRunner.class)
public class PointerControlTest {

    private static final float DELTA = 0.001f;

    private MouseCursorView cursorView;
    private PointerControl pointerControl;

    @Before
    public void setUp() {
        AppPreferences appPreferences = new AppPreferences(EngineTestSupport.context());
        OverlayView overlayView = newOverlay();
        cursorView = newCursorView(appPreferences);
        overlayView.addFullScreenLayer(cursorView);
        pointerControl = new PointerControl(overlayView, cursorView);
    }

    // -------------------------------------------------------------- direction table

    @Test
    public void directionVectorsAreUnitStepsOnOneAxis() {
        assertEquals(-1, PointerControl.dirX[PointerControl.LEFT]);
        assertEquals(0, PointerControl.dirY[PointerControl.LEFT]);

        assertEquals(1, PointerControl.dirX[PointerControl.RIGHT]);
        assertEquals(0, PointerControl.dirY[PointerControl.RIGHT]);

        assertEquals(0, PointerControl.dirX[PointerControl.UP]);
        assertEquals("screen y grows downwards, so UP is negative",
                -1, PointerControl.dirY[PointerControl.UP]);

        assertEquals(0, PointerControl.dirX[PointerControl.DOWN]);
        assertEquals(1, PointerControl.dirY[PointerControl.DOWN]);
    }

    // ---------------------------------------------------------------------- reset

    @Test
    public void resetCentersThePointer() {
        pointerControl.move(PointerControl.RIGHT, 300);
        pointerControl.reset();

        assertEquals(SCREEN_WIDTH / 2f, pointerControl.getPointerLocation().x, DELTA);
        assertEquals(SCREEN_HEIGHT / 2f, pointerControl.getPointerLocation().y, DELTA);
    }

    @Test
    public void constructionCentersThePointer() {
        assertEquals(SCREEN_WIDTH / 2f, pointerControl.getPointerLocation().x, DELTA);
        assertEquals(SCREEN_HEIGHT / 2f, pointerControl.getPointerLocation().y, DELTA);
    }

    @Test
    public void centerPointOfViewUsesWidthForBothAxes() {
        // Documents existing behaviour: the y component is derived from the width, not the
        // height, so this is not the geometric centre on a non-square screen.
        assertEquals(SCREEN_WIDTH / 2f, pointerControl.getCenterPointOfView().x, DELTA);
        assertEquals(SCREEN_WIDTH / 2f, pointerControl.getCenterPointOfView().y, DELTA);
    }

    // ------------------------------------------------------------------ free mode

    @Test
    public void freeModeMovesByMomentumNotFixedSteps() {
        pointerControl.setIsBordered(false);

        pointerControl.move(PointerControl.RIGHT, 10);
        assertEquals(SCREEN_WIDTH / 2f + 10, pointerControl.getPointerLocation().x, DELTA);

        pointerControl.move(PointerControl.RIGHT, 25);
        assertEquals(SCREEN_WIDTH / 2f + 35, pointerControl.getPointerLocation().x, DELTA);
    }

    @Test
    public void freeModeMovesOnBothAxesIndependently() {
        pointerControl.setIsBordered(false);

        pointerControl.move(PointerControl.UP, 40);
        assertEquals(SCREEN_WIDTH / 2f, pointerControl.getPointerLocation().x, DELTA);
        assertEquals(SCREEN_HEIGHT / 2f - 40, pointerControl.getPointerLocation().y, DELTA);

        pointerControl.move(PointerControl.DOWN, 15);
        assertEquals(SCREEN_HEIGHT / 2f - 25, pointerControl.getPointerLocation().y, DELTA);
    }

    @Test
    public void freeModeWrapsAroundTheRightEdge() {
        pointerControl.setIsBordered(false);

        // 960 + 1000 = 1960, past the 1920 edge, so it wraps to 40.
        pointerControl.move(PointerControl.RIGHT, 1000);
        assertEquals(40f, pointerControl.getPointerLocation().x, DELTA);
    }

    @Test
    public void freeModeWrapsAroundTheLeftEdge() {
        pointerControl.setIsBordered(false);

        pointerControl.move(PointerControl.LEFT, 1000);
        assertEquals(SCREEN_WIDTH - 40f, pointerControl.getPointerLocation().x, DELTA);
    }

    @Test
    public void freeModeWrapsAroundTopAndBottom() {
        pointerControl.setIsBordered(false);

        pointerControl.move(PointerControl.UP, 600);
        assertEquals(SCREEN_HEIGHT - 60f, pointerControl.getPointerLocation().y, DELTA);

        pointerControl.reset();
        pointerControl.move(PointerControl.DOWN, 600);
        assertEquals(60f, pointerControl.getPointerLocation().y, DELTA);
    }

    @Test
    public void freeModeNeverReportsBeingStuck() {
        pointerControl.setIsBordered(false);

        for (int i = 0; i < 50; i++) {
            pointerControl.move(PointerControl.LEFT, 40);
        }
        assertEquals(0, pointerControl.isStuckAtSide());
    }

    // -------------------------------------------------------------- bordered mode

    @Test
    public void borderedModeClampsAtLeftEdgeAndReportsStuck() {
        pointerControl.setIsBordered(true);

        walk(PointerControl.LEFT, 40, 40);

        assertEquals(0f, pointerControl.getPointerLocation().x, DELTA);
        assertEquals(KeyEvent.KEYCODE_DPAD_LEFT, pointerControl.isStuckAtSide());
    }

    @Test
    public void borderedModeClampsAtRightEdgeAndReportsStuck() {
        pointerControl.setIsBordered(true);

        walk(PointerControl.RIGHT, 40, 40);

        assertEquals(SCREEN_WIDTH, pointerControl.getPointerLocation().x, DELTA);
        assertEquals(KeyEvent.KEYCODE_DPAD_RIGHT, pointerControl.isStuckAtSide());
    }

    @Test
    public void borderedModeClampsAtTopEdgeAndReportsStuck() {
        pointerControl.setIsBordered(true);

        walk(PointerControl.UP, 40, 30);

        assertEquals(0f, pointerControl.getPointerLocation().y, DELTA);
        assertEquals(KeyEvent.KEYCODE_DPAD_UP, pointerControl.isStuckAtSide());
    }

    @Test
    public void borderedModeClampsAtBottomEdgeAndReportsStuck() {
        pointerControl.setIsBordered(true);

        walk(PointerControl.DOWN, 40, 30);

        assertEquals(SCREEN_HEIGHT, pointerControl.getPointerLocation().y, DELTA);
        assertEquals(KeyEvent.KEYCODE_DPAD_DOWN, pointerControl.isStuckAtSide());
    }

    @Test
    public void borderedModeClearsStuckStateOnceMovingAgain() {
        pointerControl.setIsBordered(true);
        walk(PointerControl.LEFT, 40, 40);
        assertEquals(KeyEvent.KEYCODE_DPAD_LEFT, pointerControl.isStuckAtSide());

        pointerControl.move(PointerControl.RIGHT, 40);

        assertEquals(0, pointerControl.isStuckAtSide());
        assertEquals(40f, pointerControl.getPointerLocation().x, DELTA);
    }

    @Test
    public void borderedModeDoesNotWrap() {
        pointerControl.setIsBordered(true);

        walk(PointerControl.RIGHT, 100, 30);

        assertEquals("clamped, not wrapped round to the left",
                SCREEN_WIDTH, pointerControl.getPointerLocation().x, DELTA);
    }

    @Test
    public void borderedModeSingleOversizedJumpFromDeadCentreClampsToTheFarSide() {
        // Documents a quirk rather than endorsing it: the clamp picks the side by comparing
        // the *current* x against width/2 with a strict <, and at dead centre that is false,
        // so one huge leftwards jump lands on the right edge. Real movement ramps up from a
        // momentum of 0, so the pointer is never at dead centre when it reaches an edge.
        pointerControl.setIsBordered(true);

        pointerControl.move(PointerControl.LEFT, 5000);

        assertEquals(SCREEN_WIDTH, pointerControl.getPointerLocation().x, DELTA);
        assertEquals(KeyEvent.KEYCODE_DPAD_RIGHT, pointerControl.isStuckAtSide());
    }

    // ------------------------------------------------------------------ visibility

    @Test
    public void disappearHidesAVisibleCursor() {
        cursorView.setVisibility(View.VISIBLE);

        pointerControl.disappear();

        assertEquals(View.INVISIBLE, cursorView.getVisibility());
    }

    @Test
    public void reappearShowsAnInvisibleCursor() {
        cursorView.setVisibility(View.INVISIBLE);

        pointerControl.reappear();

        assertEquals(View.VISIBLE, cursorView.getVisibility());
    }

    @Test
    public void visibilityCallsAreIdempotent() {
        cursorView.setVisibility(View.VISIBLE);
        pointerControl.reappear();
        assertEquals(View.VISIBLE, cursorView.getVisibility());

        pointerControl.disappear();
        pointerControl.disappear();
        assertEquals(View.INVISIBLE, cursorView.getVisibility());
    }

    @Test
    public void goneCursorIsLeftAloneByBothCalls() {
        // Both helpers only act on an exact VISIBLE/INVISIBLE match, so GONE is untouched.
        cursorView.setVisibility(View.GONE);

        pointerControl.reappear();
        pointerControl.disappear();

        assertEquals(View.GONE, cursorView.getVisibility());
    }

    /** Moves in {@code steps} increments of {@code momentum}, as the repeat timer would. */
    private void walk(int direction, int momentum, int steps) {
        for (int i = 0; i < steps; i++) {
            pointerControl.move(direction, momentum);
        }
    }
}
