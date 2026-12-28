package io.github.virresh.matvt.engine.impl;

import android.accessibilityservice.AccessibilityService;
import android.view.KeyEvent;
import android.view.View;

import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import io.github.virresh.matvt.engine.AdbCommandExecutor;
import io.github.virresh.matvt.engine.FakeEngineScheduler;
import io.github.virresh.matvt.engine.GestureDispatcher;
import io.github.virresh.matvt.engine.RecordingFeedbackNotifier;
import io.github.virresh.matvt.engine.ScreenPoint;
import io.github.virresh.matvt.engine.TestKeyEvents;
import io.github.virresh.matvt.helper.AppPreferences;
import io.github.virresh.matvt.view.MouseCursorView;
import io.github.virresh.matvt.view.OverlayView;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link HybridMouseEngine} verifying Gesture-primary click with ADB fallback
 * and rate-limited ADB scroll with Gesture fallback.
 */
public class HybridMouseEngineTest {

    @Mock private AccessibilityService mockService;
    @Mock private OverlayView mockOverlayView;
    @Mock private MouseCursorView mockCursorView;
    @Mock private AppPreferences mockPreferences;
    @Mock private GestureDispatcher mockGestureDispatcher;
    @Mock private AdbCommandExecutor mockAdbExecutor;

    private FakeEngineScheduler scheduler;
    private HybridMouseEngine engine;

    @Before
    public void setUp() {
        MockitoAnnotations.openMocks(this);
        when(mockOverlayView.getWidth()).thenReturn(1920);
        when(mockOverlayView.getHeight()).thenReturn(1080);
        when(mockCursorView.getVisibility()).thenReturn(View.INVISIBLE);

        when(mockPreferences.getScrollSpeed()).thenReturn(4);
        when(mockPreferences.isBossKeyDisabled()).thenReturn(false);
        when(mockPreferences.isBossKeySetToToggle()).thenReturn(true);
        when(mockPreferences.getEffectiveBossKeyValue()).thenReturn(KeyEvent.KEYCODE_VOLUME_MUTE);
        when(mockPreferences.getConfirmKeyValue()).thenReturn(KeyEvent.KEYCODE_DPAD_CENTER);
        when(mockPreferences.getMouseBordered()).thenReturn(false);
        when(mockPreferences.isHideToastOptionEnabled()).thenReturn(false);

        when(mockAdbExecutor.init(mockService)).thenReturn(true);
        when(mockAdbExecutor.isAvailable()).thenReturn(true);
        when(mockAdbExecutor.sendInputCommand(any(), any())).thenReturn(true);

        scheduler = new FakeEngineScheduler();
        PointerControl pointerControl = new PointerControl(mockOverlayView, mockCursorView);
        engine = new HybridMouseEngine(
                mockPreferences,
                pointerControl,
                scheduler,
                new RecordingFeedbackNotifier(),
                mockGestureDispatcher,
                mockAdbExecutor
        );
        engine.init(mockService);
    }

    @Test
    public void clickUsesGesturePrimaryAndDoesNotFallbackWhenCompleted() {
        when(mockGestureDispatcher.dispatchClick(eq(mockService), any(), anyLong(), any())).thenReturn(true);
        engine.setOperatingMode(BaseEngine.OperatingMode.MOUSE);

        engine.perform(TestKeyEvents.keyDown(KeyEvent.KEYCODE_DPAD_CENTER));
        engine.perform(TestKeyEvents.keyUp(KeyEvent.KEYCODE_DPAD_CENTER));

        ArgumentCaptor<GestureDispatcher.Callback> callbackCaptor =
                ArgumentCaptor.forClass(GestureDispatcher.Callback.class);
        verify(mockGestureDispatcher).dispatchClick(eq(mockService), eq(new ScreenPoint(960f, 540f)), anyLong(), callbackCaptor.capture());

        callbackCaptor.getValue().onCompleted();
        verify(mockAdbExecutor, never()).sendInputCommand(any(), any());
    }

    @Test
    public void clickFallsBackToAdbWhenGestureIsCancelled() {
        when(mockGestureDispatcher.dispatchClick(eq(mockService), any(), anyLong(), any())).thenReturn(true);
        engine.setOperatingMode(BaseEngine.OperatingMode.MOUSE);

        engine.perform(TestKeyEvents.keyDown(KeyEvent.KEYCODE_DPAD_CENTER));
        engine.perform(TestKeyEvents.keyUp(KeyEvent.KEYCODE_DPAD_CENTER));

        ArgumentCaptor<GestureDispatcher.Callback> callbackCaptor =
                ArgumentCaptor.forClass(GestureDispatcher.Callback.class);
        verify(mockGestureDispatcher).dispatchClick(eq(mockService), eq(new ScreenPoint(960f, 540f)), anyLong(), callbackCaptor.capture());

        callbackCaptor.getValue().onCancelled();
        verify(mockAdbExecutor).sendInputCommand(eq("tap 960 540"), any());
    }

    @Test
    public void clickFallsBackToAdbWhenGestureIsRejectedImmediately() {
        when(mockGestureDispatcher.dispatchClick(eq(mockService), any(), anyLong(), any())).thenReturn(false);
        engine.setOperatingMode(BaseEngine.OperatingMode.MOUSE);

        engine.perform(TestKeyEvents.keyDown(KeyEvent.KEYCODE_DPAD_CENTER));
        engine.perform(TestKeyEvents.keyUp(KeyEvent.KEYCODE_DPAD_CENTER));

        verify(mockAdbExecutor).sendInputCommand(eq("tap 960 540"), any());
    }

    @Test
    public void scrollUsesRateLimitedAdbWhenAvailable() {
        engine.setOperatingMode(BaseEngine.OperatingMode.SCROLL);

        engine.perform(TestKeyEvents.keyDown(KeyEvent.KEYCODE_DPAD_UP));
        engine.perform(TestKeyEvents.keyDownRepeat(KeyEvent.KEYCODE_DPAD_UP, 1));
        verify(mockAdbExecutor, times(1)).sendInputCommand(eq("swipe 960 540 960 690 90"), any());
        verify(mockGestureDispatcher, never()).dispatchSwipe(any(), any(), any(), anyLong(), any());

        scheduler.advanceBy(290L);
        engine.perform(TestKeyEvents.keyDownRepeat(KeyEvent.KEYCODE_DPAD_UP, 2));
        verify(mockAdbExecutor, times(2)).sendInputCommand(eq("swipe 960 540 960 690 90"), any());
    }

    @Test
    public void scrollFallsBackToGestureWhenAdbUnavailable() {
        when(mockAdbExecutor.isAvailable()).thenReturn(false);
        engine.setOperatingMode(BaseEngine.OperatingMode.SCROLL);

        engine.perform(TestKeyEvents.keyDown(KeyEvent.KEYCODE_DPAD_UP));

        verify(mockAdbExecutor, never()).sendInputCommand(any(), any());
        verify(mockGestureDispatcher).dispatchSwipe(
                eq(mockService),
                eq(new ScreenPoint(960f, 540f)),
                eq(new ScreenPoint(960f, 690f)),
                eq(12L),
                any()
        );
    }
}
