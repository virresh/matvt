package io.github.virresh.matvt.engine.impl;

import static io.github.virresh.matvt.engine.impl.EngineTestSupport.down;
import static io.github.virresh.matvt.engine.impl.EngineTestSupport.newCursorView;
import static io.github.virresh.matvt.engine.impl.EngineTestSupport.newOverlay;
import static io.github.virresh.matvt.engine.impl.EngineTestSupport.up;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.os.SystemClock;
import android.view.KeyEvent;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.robolectric.RobolectricTestRunner;

import io.github.virresh.matvt.engine.impl.BaseEngine.OperatingMode;
import io.github.virresh.matvt.helper.AppPreferences;

/**
 * The default engine, which drives the pointer through the accessibility gesture API.
 * The gestures themselves are the engine's whole output, so they are captured and inspected.
 */
@RunWith(RobolectricTestRunner.class)
public class GestureDispatchMouseEngineTest {

    private AppPreferences appPreferences;
    private AccessibilityService service;
    private GestureDispatchMouseEngine engine;

    @Before
    public void setUp() {
        appPreferences = new AppPreferences(EngineTestSupport.context());
        appPreferences.setHideToastsOptionEnabled(true);
        service = mock(AccessibilityService.class);
        engine = new GestureDispatchMouseEngine(
                service, newOverlay(), appPreferences, newCursorView(appPreferences));
        engine.init(service);
        engine.updateFromPreferences();
    }

    @Test
    public void scrollingDispatchesASwipeGesture() {
        engine.setOperatingMode(OperatingMode.SCROLL);

        engine.perform(down(KeyEvent.KEYCODE_DPAD_UP, now()));

        verify(service).dispatchGesture(any(GestureDescription.class), any(), isNull());
    }

    @Test
    public void aScrollSwipeIsASingleStroke() {
        engine.setOperatingMode(OperatingMode.SCROLL);

        engine.perform(down(KeyEvent.KEYCODE_DPAD_UP, now()));

        assertEquals(1, captureGesture().getStrokeCount());
    }

    @Test
    public void scrollSpeedSetsTheSwipeDuration() {
        appPreferences.setScrollSpeed(12);
        engine.updateFromPreferences();
        engine.setOperatingMode(OperatingMode.SCROLL);

        engine.perform(down(KeyEvent.KEYCODE_DPAD_UP, now()));

        // createSwipe uses scrollSpeed + 8 as the stroke duration.
        assertEquals(20, captureGesture().getStroke(0).getDuration());
    }

    @Test
    public void allFourScrollDirectionsDispatch() {
        engine.setOperatingMode(OperatingMode.SCROLL);

        engine.perform(down(KeyEvent.KEYCODE_DPAD_UP, now()));
        engine.perform(down(KeyEvent.KEYCODE_DPAD_DOWN, now()));
        engine.perform(down(KeyEvent.KEYCODE_DPAD_LEFT, now()));
        engine.perform(down(KeyEvent.KEYCODE_DPAD_RIGHT, now()));

        verify(service, org.mockito.Mockito.times(4))
                .dispatchGesture(any(GestureDescription.class), any(), isNull());
    }

    @Test
    public void colourKeysDispatchSwipesInMouseMode() {
        engine.setOperatingMode(OperatingMode.MOUSE);

        engine.perform(down(KeyEvent.KEYCODE_PROG_RED, now()));

        verify(service).dispatchGesture(any(GestureDescription.class), any(), isNull());
    }

    @Test
    public void confirmKeyDispatchesAClickGesture() {
        engine.setOperatingMode(OperatingMode.MOUSE);

        engine.perform(down(KeyEvent.KEYCODE_DPAD_CENTER, now()));
        engine.perform(up(KeyEvent.KEYCODE_DPAD_CENTER, now()));

        GestureDescription gesture = captureGesture();
        assertEquals(1, gesture.getStrokeCount());
        assertEquals("createClick uses a duration of 1 + 1", 2, gesture.getStroke(0).getDuration());
    }

    @Test
    public void nothingIsDispatchedInDpadMode() {
        engine.perform(down(KeyEvent.KEYCODE_DPAD_UP, now()));
        engine.perform(down(KeyEvent.KEYCODE_DPAD_CENTER, now()));
        engine.perform(up(KeyEvent.KEYCODE_DPAD_CENTER, now()));

        verify(service, never()).dispatchGesture(any(GestureDescription.class), any(), isNull());
    }

    @Test
    public void aCustomConfirmKeyDispatchesNoClick() {
        // Known gap, pinned deliberately: BaseEngine routes the configured confirm key here,
        // but this engine's click() still compares against KEYCODE_DPAD_CENTER, so a rebound
        // confirm key reaches click() and then falls through without dispatching anything.
        // The shell and hybrid engines tap unconditionally and are unaffected.
        appPreferences.setConfirmKeyValue(KeyEvent.KEYCODE_BUTTON_A);
        engine.updateFromPreferences();
        engine.setOperatingMode(OperatingMode.MOUSE);

        engine.perform(down(KeyEvent.KEYCODE_BUTTON_A, now()));
        engine.perform(up(KeyEvent.KEYCODE_BUTTON_A, now()));

        verify(service, never()).dispatchGesture(any(GestureDescription.class), any(), isNull());
    }

    @Test
    public void movementDoesNotDispatchGestures() {
        engine.setOperatingMode(OperatingMode.MOUSE);

        engine.perform(down(KeyEvent.KEYCODE_DPAD_RIGHT, now()));
        engine.perform(up(KeyEvent.KEYCODE_DPAD_RIGHT, now()));

        verify(service, never()).dispatchGesture(any(GestureDescription.class), any(), isNull());
    }

    @Test
    public void theEngineStillHandlesTheBossKey() {
        assertTrue("mode switching is shared behaviour and must survive in every engine",
                engine.perform(down(KeyEvent.KEYCODE_VOLUME_MUTE, now())));
    }

    private GestureDescription captureGesture() {
        ArgumentCaptor<GestureDescription> captor = ArgumentCaptor.forClass(GestureDescription.class);
        verify(service, atLeastOnce()).dispatchGesture(captor.capture(), any(), isNull());
        return captor.getValue();
    }

    private static long now() {
        return SystemClock.uptimeMillis();
    }
}
