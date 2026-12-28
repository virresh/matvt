package io.github.virresh.matvt.engine.impl;

import android.graphics.PointF;
import android.view.KeyEvent;
import android.view.View;

import org.junit.Before;
import org.junit.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import io.github.virresh.matvt.engine.ScreenPoint;
import io.github.virresh.matvt.view.MouseCursorView;
import io.github.virresh.matvt.view.OverlayView;

import static org.junit.Assert.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link PointerControl} covering centering, wrap-around, bordered clamping,
 * stuck-at-side detection, and visibility toggles.
 */
public class PointerControlTest {

    private static final int WIDTH = 1920;
    private static final int HEIGHT = 1080;

    @Mock private OverlayView mockOverlayView;
    @Mock private MouseCursorView mockCursorView;

    private PointerControl pointerControl;

    @Before
    public void setUp() {
        MockitoAnnotations.openMocks(this);
        when(mockOverlayView.getWidth()).thenReturn(WIDTH);
        when(mockOverlayView.getHeight()).thenReturn(HEIGHT);
        when(mockCursorView.getVisibility()).thenReturn(View.VISIBLE);
        pointerControl = new PointerControl(mockOverlayView, mockCursorView);
    }

    @Test
    public void resetCentersPointerOnNonSquareViewport() {
        assertEquals(new ScreenPoint(960f, 540f), pointerControl.getPointerScreenPoint());
        PointF center = pointerControl.getCenterPointOfView();
        assertEquals(960f, center.x, 0.01f);
        assertEquals(540f, center.y, 0.01f);
    }

    @Test
    public void freeModeWrapsAcrossAllFourScreenEdges() {
        pointerControl.setIsBordered(false);

        // Wrap right -> left
        pointerControl.move(PointerControl.RIGHT, 1000);
        assertEquals(40f, pointerControl.getPointerScreenPoint().x, 0.01f);

        // Wrap left -> right
        pointerControl.move(PointerControl.LEFT, 100);
        assertEquals(1860f, pointerControl.getPointerScreenPoint().x, 0.01f);

        // Wrap bottom -> top
        pointerControl.move(PointerControl.DOWN, 600);
        assertEquals(60f, pointerControl.getPointerScreenPoint().y, 0.01f);

        // Wrap top -> bottom
        pointerControl.move(PointerControl.UP, 100);
        assertEquals(1040f, pointerControl.getPointerScreenPoint().y, 0.01f);
    }

    @Test
    public void borderedModeClampsAndReportsStuckAtSideForAllEdges() {
        pointerControl.setIsBordered(true);

        pointerControl.move(PointerControl.LEFT, 1500);
        assertEquals(0f, pointerControl.getPointerScreenPoint().x, 0.01f);
        assertEquals(KeyEvent.KEYCODE_DPAD_LEFT, pointerControl.isStuckAtSide());

        pointerControl.move(PointerControl.RIGHT, 2500);
        assertEquals((float) WIDTH, pointerControl.getPointerScreenPoint().x, 0.01f);
        assertEquals(KeyEvent.KEYCODE_DPAD_RIGHT, pointerControl.isStuckAtSide());

        pointerControl.move(PointerControl.UP, 1000);
        assertEquals(0f, pointerControl.getPointerScreenPoint().y, 0.01f);
        assertEquals(KeyEvent.KEYCODE_DPAD_UP, pointerControl.isStuckAtSide());

        pointerControl.move(PointerControl.DOWN, 1500);
        assertEquals((float) HEIGHT, pointerControl.getPointerScreenPoint().y, 0.01f);
        assertEquals(KeyEvent.KEYCODE_DPAD_DOWN, pointerControl.isStuckAtSide());

        // Moving away clears stuckAtSide
        pointerControl.move(PointerControl.UP, 10);
        assertEquals(0, pointerControl.isStuckAtSide());
    }

    @Test
    public void disablingBorderedModeClearsStuckAtSide() {
        pointerControl.setIsBordered(true);
        pointerControl.move(PointerControl.LEFT, 1500);
        assertEquals(KeyEvent.KEYCODE_DPAD_LEFT, pointerControl.isStuckAtSide());

        pointerControl.setIsBordered(false);
        assertEquals(0, pointerControl.isStuckAtSide());
    }

    @Test
    public void disappearAndReappearUpdateCursorVisibility() {
        when(mockCursorView.getVisibility()).thenReturn(View.VISIBLE);
        pointerControl.disappear();
        verify(mockCursorView).setVisibility(View.INVISIBLE);

        when(mockCursorView.getVisibility()).thenReturn(View.INVISIBLE);
        pointerControl.reappear();
        verify(mockCursorView).setVisibility(View.VISIBLE);
    }

    @Test
    public void zeroSizeViewportDoesNotProduceNegativeCoordinates() {
        when(mockOverlayView.getWidth()).thenReturn(0);
        when(mockOverlayView.getHeight()).thenReturn(0);
        pointerControl.reset();

        pointerControl.move(PointerControl.LEFT, 10);
        pointerControl.move(PointerControl.UP, 10);

        assertEquals(0f, pointerControl.getPointerScreenPoint().x, 0.01f);
        assertEquals(0f, pointerControl.getPointerScreenPoint().y, 0.01f);
    }
}
