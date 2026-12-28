package io.github.virresh.matvt.engine.impl;

import android.accessibilityservice.AccessibilityService;
import android.view.KeyEvent;
import android.view.View;

import org.junit.Before;
import org.junit.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import io.github.virresh.matvt.engine.FakeEngineScheduler;
import io.github.virresh.matvt.engine.GestureDispatcher;
import io.github.virresh.matvt.engine.RecordingFeedbackNotifier;
import io.github.virresh.matvt.engine.ScreenPoint;
import io.github.virresh.matvt.engine.TestKeyEvents;
import io.github.virresh.matvt.helper.AppPreferences;
import io.github.virresh.matvt.view.MouseCursorView;
import io.github.virresh.matvt.view.OverlayView;

import static org.junit.Assert.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link GestureDispatchMouseEngine}.
 */
public class GestureDispatchMouseEngineTest {

    @Mock private AccessibilityService mockService;
    @Mock private OverlayView mockOverlayView;
    @Mock private MouseCursorView mockCursorView;
    @Mock private AppPreferences mockPreferences;
    @Mock private GestureDispatcher mockGestureDispatcher;

    private PointerControl pointerControl;
    private GestureDispatchMouseEngine engine;

    @Before
    public void setUp() {
        MockitoAnnotations.openMocks(this);
        when(mockOverlayView.getWidth()).thenReturn(1920);
        when(mockOverlayView.getHeight()).thenReturn(1080);
        when(mockCursorView.getVisibility()).thenReturn(View.INVISIBLE);

        when(mockPreferences.getScrollSpeed()).thenReturn(6);
        when(mockPreferences.isBossKeyDisabled()).thenReturn(false);
        when(mockPreferences.isBossKeySetToToggle()).thenReturn(true);
        when(mockPreferences.getEffectiveBossKeyValue()).thenReturn(KeyEvent.KEYCODE_VOLUME_MUTE);
        when(mockPreferences.getConfirmKeyValue()).thenReturn(KeyEvent.KEYCODE_ENTER);
        when(mockPreferences.getMouseBordered()).thenReturn(false);
        when(mockPreferences.isHideToastOptionEnabled()).thenReturn(false);

        pointerControl = new PointerControl(mockOverlayView, mockCursorView);
        engine = new GestureDispatchMouseEngine(
                mockPreferences,
                pointerControl,
                new FakeEngineScheduler(),
                new RecordingFeedbackNotifier(),
                mockGestureDispatcher
        );
        engine.init(mockService);
    }

    @Test
    public void clickDispatchesGestureWithCustomConfirmKeyAndDuration() {
        engine.setOperatingMode(BaseEngine.OperatingMode.MOUSE);

        engine.perform(TestKeyEvents.keyDown(KeyEvent.KEYCODE_ENTER));
        engine.perform(TestKeyEvents.keyUpWithDuration(KeyEvent.KEYCODE_ENTER, 120L));

        verify(mockGestureDispatcher).dispatchClick(
                eq(mockService),
                eq(new ScreenPoint(960f, 540f)),
                eq(120L),
                isNull()
        );
    }

    @Test
    public void scrollDispatchesSwipeWithScrollSpeedDuration() {
        engine.setOperatingMode(BaseEngine.OperatingMode.SCROLL);

        engine.perform(TestKeyEvents.keyDown(KeyEvent.KEYCODE_DPAD_DOWN));

        // DPAD_DOWN swipes UP (-y); duration = scrollSpeed (6) + 8 = 14ms
        verify(mockGestureDispatcher).dispatchSwipe(
                eq(mockService),
                eq(new ScreenPoint(960f, 540f)),
                eq(new ScreenPoint(960f, 390f)),
                eq(14L),
                isNull()
        );
    }

    @Test
    public void borderedEdgeScrollDispatchesSwipeIntoScreen() {
        when(mockPreferences.getMouseBordered()).thenReturn(true);
        engine.updateFromPreferences();
        engine.setOperatingMode(BaseEngine.OperatingMode.MOUSE);

        pointerControl.move(PointerControl.RIGHT, 2000);
        engine.perform(TestKeyEvents.keyDown(KeyEvent.KEYCODE_DPAD_RIGHT));

        verify(mockGestureDispatcher).dispatchSwipe(
                eq(mockService),
                eq(new ScreenPoint(1920f, 540f)),
                eq(new ScreenPoint(1820f, 540f)),
                eq(14L),
                isNull()
        );
    }

    @Test
    public void gestureDurationClampingGuardsBounds() {
        assertEquals(1L, GestureDispatcher.clampClickDuration(-50L));
        assertEquals(51L, GestureDispatcher.clampClickDuration(50L));
        assertEquals(GestureDispatcher.MAX_CLICK_DURATION_MS, GestureDispatcher.clampClickDuration(99_999L));

        assertEquals(1L, GestureDispatcher.clampSwipeDuration(0L));
        assertEquals(200L, GestureDispatcher.clampSwipeDuration(200L));
        assertEquals(GestureDispatcher.MAX_SWIPE_DURATION_MS, GestureDispatcher.clampSwipeDuration(99_999L));
    }
}
