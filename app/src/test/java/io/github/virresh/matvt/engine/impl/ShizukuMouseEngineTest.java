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
import io.github.virresh.matvt.engine.shizuku.ShizukuInputClient;
import io.github.virresh.matvt.helper.AppPreferences;
import io.github.virresh.matvt.view.MouseCursorView;
import io.github.virresh.matvt.view.OverlayView;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link ShizukuMouseEngine} covering Shizuku dispatch, scroll cooldown,
 * lifecycle bind/unbind, and automatic Accessibility Gesture fallback when Shizuku is unavailable.
 */
public class ShizukuMouseEngineTest {

    @Mock private AccessibilityService mockService;
    @Mock private OverlayView mockOverlayView;
    @Mock private MouseCursorView mockCursorView;
    @Mock private AppPreferences mockPreferences;
    @Mock private ShizukuInputClient mockShizukuClient;
    @Mock private GestureDispatcher mockGestureDispatcher;

    private FakeEngineScheduler scheduler;
    private ShizukuMouseEngine engine;

    @Before
    public void setUp() {
        MockitoAnnotations.openMocks(this);
        when(mockOverlayView.getWidth()).thenReturn(1920);
        when(mockOverlayView.getHeight()).thenReturn(1080);
        when(mockCursorView.getVisibility()).thenReturn(View.INVISIBLE);

        when(mockPreferences.getScrollSpeed()).thenReturn(4);
        when(mockPreferences.isBossKeyDisabled()).thenReturn(false);
        when(mockPreferences.isBossKeySetToToggle()).thenReturn(true);
        when(mockPreferences.getBossKeyValue()).thenReturn(KeyEvent.KEYCODE_VOLUME_MUTE);
        when(mockPreferences.getConfirmKeyValue()).thenReturn(KeyEvent.KEYCODE_DPAD_CENTER);
        when(mockPreferences.getMouseBordered()).thenReturn(false);
        when(mockPreferences.isHideToastOptionEnabled()).thenReturn(false);

        when(mockShizukuClient.isReady()).thenReturn(true);
        when(mockShizukuClient.tap(anyInt(), anyInt())).thenReturn(true);
        when(mockShizukuClient.swipe(anyInt(), anyInt(), anyInt(), anyInt(), anyLong())).thenReturn(true);

        scheduler = new FakeEngineScheduler();
        PointerControl pointerControl = new PointerControl(mockOverlayView, mockCursorView);
        engine = new ShizukuMouseEngine(
                mockPreferences,
                pointerControl,
                scheduler,
                new RecordingFeedbackNotifier(),
                mockShizukuClient,
                mockGestureDispatcher
        );
        engine.init(mockService);
    }

    @Test
    public void initAndDestroyManageShizukuClientLifecycle() {
        verify(mockShizukuClient).bind(mockService);
        engine.destroy();
        verify(mockShizukuClient).unbind();
    }

    @Test
    public void clickDispatchesViaShizukuWhenReadyWithoutGestureFallback() {
        engine.setOperatingMode(BaseEngine.OperatingMode.MOUSE);

        engine.perform(TestKeyEvents.keyDown(KeyEvent.KEYCODE_DPAD_CENTER));
        engine.perform(TestKeyEvents.keyUp(KeyEvent.KEYCODE_DPAD_CENTER));

        verify(mockShizukuClient).tap(960, 540);
        verify(mockGestureDispatcher, never()).dispatchClick(any(), any(), anyLong(), any());
    }

    @Test
    public void clickFallsBackToGestureWhenShizukuUnavailable() {
        when(mockShizukuClient.isReady()).thenReturn(false);
        engine.setOperatingMode(BaseEngine.OperatingMode.MOUSE);

        engine.perform(TestKeyEvents.keyDown(KeyEvent.KEYCODE_DPAD_CENTER));
        engine.perform(TestKeyEvents.keyUpWithDuration(KeyEvent.KEYCODE_DPAD_CENTER, 40L));

        verify(mockShizukuClient, never()).tap(anyInt(), anyInt());
        verify(mockGestureDispatcher).dispatchClick(
                eq(mockService),
                eq(new ScreenPoint(960f, 540f)),
                eq(40L),
                any()
        );
    }

    @Test
    public void scrollUsesShizukuWithCooldownWhenReady() {
        engine.setOperatingMode(BaseEngine.OperatingMode.SCROLL);

        // scrollSpeed = 4 => duration = 90ms; cooldown = 90 + 150 = 240ms
        engine.perform(TestKeyEvents.keyDown(KeyEvent.KEYCODE_DPAD_UP));
        engine.perform(TestKeyEvents.keyDownRepeat(KeyEvent.KEYCODE_DPAD_UP, 1));
        verify(mockShizukuClient, times(1)).swipe(960, 540, 960, 690, 90L);
        verify(mockGestureDispatcher, never()).dispatchSwipe(any(), any(), any(), anyLong(), any());

        scheduler.advanceBy(240L);
        engine.perform(TestKeyEvents.keyDownRepeat(KeyEvent.KEYCODE_DPAD_UP, 2));
        verify(mockShizukuClient, times(2)).swipe(960, 540, 960, 690, 90L);
    }

    @Test
    public void scrollFallsBackToGestureWhenShizukuUnavailable() {
        when(mockShizukuClient.isReady()).thenReturn(false);
        engine.setOperatingMode(BaseEngine.OperatingMode.SCROLL);

        engine.perform(TestKeyEvents.keyDown(KeyEvent.KEYCODE_DPAD_UP));

        verify(mockShizukuClient, never()).swipe(anyInt(), anyInt(), anyInt(), anyInt(), anyLong());
        verify(mockGestureDispatcher).dispatchSwipe(
                eq(mockService),
                eq(new ScreenPoint(960f, 540f)),
                eq(new ScreenPoint(960f, 690f)),
                eq(12L),
                any()
        );
    }
}
