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
import io.github.virresh.matvt.engine.RecordingFeedbackNotifier;
import io.github.virresh.matvt.engine.TestKeyEvents;
import io.github.virresh.matvt.helper.AppPreferences;
import io.github.virresh.matvt.view.MouseCursorView;
import io.github.virresh.matvt.view.OverlayView;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link ShellInputDispatchMouseEngine}.
 */
public class ShellInputDispatchMouseEngineTest {

    @Mock private AccessibilityService mockService;
    @Mock private OverlayView mockOverlayView;
    @Mock private MouseCursorView mockCursorView;
    @Mock private AppPreferences mockPreferences;
    @Mock private AdbCommandExecutor mockAdbExecutor;

    private FakeEngineScheduler scheduler;
    private RecordingFeedbackNotifier notifier;
    private ShellInputDispatchMouseEngine engine;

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
        notifier = new RecordingFeedbackNotifier();
        PointerControl pointerControl = new PointerControl(mockOverlayView, mockCursorView);
        engine = new ShellInputDispatchMouseEngine(
                mockPreferences,
                pointerControl,
                scheduler,
                notifier,
                mockAdbExecutor
        );
        engine.init(mockService);
    }

    @Test
    public void initAndDestroyManageAdbExecutorLifecycle() {
        verify(mockAdbExecutor).init(mockService);
        engine.destroy();
        verify(mockAdbExecutor).destroy();
    }

    @Test
    public void clickSendsFormattedAdbTapCommand() {
        engine.setOperatingMode(BaseEngine.OperatingMode.MOUSE);

        engine.perform(TestKeyEvents.keyDown(KeyEvent.KEYCODE_DPAD_CENTER));
        engine.perform(TestKeyEvents.keyUp(KeyEvent.KEYCODE_DPAD_CENTER));

        verify(mockAdbExecutor).sendInputCommand(eq("tap 960 540"), any());
    }

    @Test
    public void scrollSendsSwipeCommandIncludingDurationAndRespectsCooldown() {
        engine.setOperatingMode(BaseEngine.OperatingMode.SCROLL);

        // scrollSpeed = 4 => duration = 4 * 10 + 50 = 90ms; cooldown = 90 + 200 = 290ms
        engine.perform(TestKeyEvents.keyDown(KeyEvent.KEYCODE_DPAD_UP));
        verify(mockAdbExecutor, times(1)).sendInputCommand(eq("swipe 960 540 960 690 90"), any());

        // Rapid repeats during cooldown are dropped to prevent endless scroll queue buildup
        scheduler.advanceBy(100L);
        engine.perform(TestKeyEvents.keyDownRepeat(KeyEvent.KEYCODE_DPAD_UP, 1));
        scheduler.advanceBy(189L);
        engine.perform(TestKeyEvents.keyDownRepeat(KeyEvent.KEYCODE_DPAD_UP, 2));
        verify(mockAdbExecutor, times(1)).sendInputCommand(any(), any());

        // Once cooldown elapses, the next swipe is dispatched
        scheduler.advanceBy(1L);
        engine.perform(TestKeyEvents.keyDownRepeat(KeyEvent.KEYCODE_DPAD_UP, 3));
        verify(mockAdbExecutor, times(2)).sendInputCommand(eq("swipe 960 540 960 690 90"), any());
    }

    @Test
    public void nonEmptyAdbOutputNotifiesUserAndBlankOutputIsSuppressed() {
        engine.setOperatingMode(BaseEngine.OperatingMode.MOUSE);
        notifier.clear();

        engine.perform(TestKeyEvents.keyDown(KeyEvent.KEYCODE_DPAD_CENTER));
        engine.perform(TestKeyEvents.keyUp(KeyEvent.KEYCODE_DPAD_CENTER));

        ArgumentCaptor<AdbCommandExecutor.OutputCallback> callbackCaptor =
                ArgumentCaptor.forClass(AdbCommandExecutor.OutputCallback.class);
        verify(mockAdbExecutor).sendInputCommand(eq("tap 960 540"), callbackCaptor.capture());

        callbackCaptor.getValue().onOutput("   ");
        assertTrue(notifier.notifications.isEmpty());

        callbackCaptor.getValue().onOutput("Error: permission denied");
        assertEquals(1, notifier.notifications.size());
        assertEquals("Error: permission denied", notifier.notifications.get(0).message);
    }
}
