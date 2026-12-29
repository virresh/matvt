package io.github.virresh.matvt.engine.impl;

import android.accessibilityservice.AccessibilityService;
import android.view.KeyEvent;
import android.view.View;

import androidx.annotation.NonNull;

import org.junit.Before;
import org.junit.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import java.util.ArrayList;
import java.util.List;

import io.github.virresh.matvt.engine.EngineScheduler;
import io.github.virresh.matvt.engine.FakeEngineScheduler;
import io.github.virresh.matvt.engine.FeedbackNotifier;
import io.github.virresh.matvt.engine.RecordingFeedbackNotifier;
import io.github.virresh.matvt.engine.ScreenPoint;
import io.github.virresh.matvt.engine.TestKeyEvents;
import io.github.virresh.matvt.helper.AppPreferences;
import io.github.virresh.matvt.view.MouseCursorView;
import io.github.virresh.matvt.view.OverlayView;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Core contract tests for {@link BaseEngine} protecting operating modes, boss/confirm keys,
 * pointer movement, bordered edge scrolling, screen clamping, cooldowns, and teardown.
 */
public class BaseEngineTest {

    private static final int SCREEN_WIDTH = 1920;
    private static final int SCREEN_HEIGHT = 1080;

    private static class RecordedClick {
        final ScreenPoint point;
        final long durationMs;

        RecordedClick(ScreenPoint point, long durationMs) {
            this.point = point;
            this.durationMs = durationMs;
        }
    }

    private static class RecordedScroll {
        final ScreenPoint start;
        final ScreenPoint end;
        final long durationMs;
        final boolean edgeScroll;

        RecordedScroll(ScreenPoint start, ScreenPoint end, long durationMs, boolean edgeScroll) {
            this.start = start;
            this.end = end;
            this.durationMs = durationMs;
            this.edgeScroll = edgeScroll;
        }
    }

    private static class TestEngine extends BaseEngine {
        final List<RecordedClick> clicks = new ArrayList<>();
        final List<RecordedScroll> scrolls = new ArrayList<>();
        final List<ScreenPoint[]> drags = new ArrayList<>();
        boolean initHookCalled = false;
        boolean destroyHookCalled = false;
        long configuredCooldownMs = 0L;

        TestEngine(AppPreferences prefs,
                   PointerControl pointerControl,
                   EngineScheduler scheduler,
                   FeedbackNotifier notifier) {
            super(prefs, pointerControl, scheduler, notifier);
        }

        @Override
        protected void onEngineInit(@NonNull AccessibilityService service) {
            initHookCalled = true;
        }

        @Override
        protected void onEngineDestroy() {
            destroyHookCalled = true;
        }

        @Override
        protected long getScrollCooldownMs(long swipeDurationMs) {
            return configuredCooldownMs;
        }

        @Override
        protected void onClick(@NonNull ScreenPoint point, long pressDurationMs) {
            clicks.add(new RecordedClick(point, pressDurationMs));
        }

        @Override
        protected void onScroll(@NonNull ScreenPoint start, @NonNull ScreenPoint end, long durationMs) {
            scrolls.add(new RecordedScroll(start, end, durationMs, false));
        }

        @Override
        protected void onEdgeScroll(@NonNull ScreenPoint start, @NonNull ScreenPoint end, long durationMs) {
            scrolls.add(new RecordedScroll(start, end, durationMs, true));
        }

        @Override
        protected void onDrag(@NonNull ScreenPoint start, @NonNull ScreenPoint end, long pressDurationMs) {
            drags.add(new ScreenPoint[]{start, end});
        }
    }

    @Mock private AccessibilityService mockService;
    @Mock private OverlayView mockOverlayView;
    @Mock private MouseCursorView mockCursorView;
    @Mock private AppPreferences mockPreferences;

    private PointerControl pointerControl;
    private FakeEngineScheduler scheduler;
    private RecordingFeedbackNotifier notifier;
    private TestEngine engine;

    @Before
    public void setUp() {
        MockitoAnnotations.openMocks(this);

        when(mockOverlayView.getWidth()).thenReturn(SCREEN_WIDTH);
        when(mockOverlayView.getHeight()).thenReturn(SCREEN_HEIGHT);
        when(mockCursorView.getVisibility()).thenReturn(View.INVISIBLE);

        when(mockPreferences.getScrollSpeed()).thenReturn(4);
        when(mockPreferences.isBossKeyDisabled()).thenReturn(false);
        when(mockPreferences.isBossKeySetToToggle()).thenReturn(true);
        when(mockPreferences.getBossKeyValue()).thenReturn(KeyEvent.KEYCODE_VOLUME_MUTE);
        when(mockPreferences.getConfirmKeyValue()).thenReturn(KeyEvent.KEYCODE_DPAD_CENTER);
        when(mockPreferences.getMouseBordered()).thenReturn(false);
        when(mockPreferences.isHideToastOptionEnabled()).thenReturn(false);

        pointerControl = new PointerControl(mockOverlayView, mockCursorView);
        scheduler = new FakeEngineScheduler();
        notifier = new RecordingFeedbackNotifier();
        engine = new TestEngine(mockPreferences, pointerControl, scheduler, notifier);
        engine.init(mockService);
    }

    @Test
    public void initLoadsPreferencesAndStartsInDpadMode() {
        assertEquals(BaseEngine.OperatingMode.DPAD, engine.getOperatingMode());
        assertTrue(engine.initHookCalled);
        assertEquals(KeyEvent.KEYCODE_VOLUME_MUTE, engine.bossKey);
        assertEquals(KeyEvent.KEYCODE_DPAD_CENTER, engine.confirmKey);
        assertEquals(new ScreenPoint(960f, 540f), pointerControl.getPointerScreenPoint());
    }

    @Test
    public void dpadModeDoesNotConsumeNavigationOrConfirmKeys() {
        assertFalse(engine.perform(TestKeyEvents.keyDown(KeyEvent.KEYCODE_DPAD_RIGHT)));
        assertFalse(engine.perform(TestKeyEvents.keyDown(KeyEvent.KEYCODE_DPAD_CENTER)));
        assertTrue(engine.clicks.isEmpty());
    }

    @Test
    public void bossKeyThreeWayToggleCyclesModesAndConsumesBothDownAndUp() {
        assertTrue(engine.perform(TestKeyEvents.keyDown(KeyEvent.KEYCODE_VOLUME_MUTE)));
        assertEquals(BaseEngine.OperatingMode.MOUSE, engine.getOperatingMode());
        // Key repeats while holding must not cycle further
        scheduler.advanceBy(50L);
        assertTrue(engine.perform(TestKeyEvents.keyDownRepeat(KeyEvent.KEYCODE_VOLUME_MUTE, 1)));
        assertEquals(BaseEngine.OperatingMode.MOUSE, engine.getOperatingMode());
        assertTrue(engine.perform(TestKeyEvents.keyUp(KeyEvent.KEYCODE_VOLUME_MUTE)));
        assertEquals(BaseEngine.OperatingMode.MOUSE, engine.getOperatingMode());

        // Wait past repeat-coalescing gap before next distinct press
        scheduler.advanceBy(BaseEngine.BOSS_KEY_REPEAT_GAP_MS * 2);
        assertTrue(engine.perform(TestKeyEvents.keyDown(KeyEvent.KEYCODE_VOLUME_MUTE)));
        assertEquals(BaseEngine.OperatingMode.SCROLL, engine.getOperatingMode());
        assertTrue(engine.perform(TestKeyEvents.keyUp(KeyEvent.KEYCODE_VOLUME_MUTE)));

        scheduler.advanceBy(BaseEngine.BOSS_KEY_REPEAT_GAP_MS * 2);
        assertTrue(engine.perform(TestKeyEvents.keyDown(KeyEvent.KEYCODE_VOLUME_MUTE)));
        assertEquals(BaseEngine.OperatingMode.DPAD, engine.getOperatingMode());
        assertTrue(engine.perform(TestKeyEvents.keyUp(KeyEvent.KEYCODE_VOLUME_MUTE)));
    }

    @Test
    public void bossKeyDisabledPassesEventThrough() {
        when(mockPreferences.isBossKeyDisabled()).thenReturn(true);
        engine.updateFromPreferences();

        assertFalse(engine.perform(TestKeyEvents.keyDown(KeyEvent.KEYCODE_VOLUME_MUTE)));
        assertFalse(engine.perform(TestKeyEvents.keyUp(KeyEvent.KEYCODE_VOLUME_MUTE)));
        assertEquals(BaseEngine.OperatingMode.DPAD, engine.getOperatingMode());
    }

    @Test
    public void bossKeyLongPressModeDistinguishesShortTapFrom800msHold() {
        when(mockPreferences.isBossKeySetToToggle()).thenReturn(false);
        engine.updateFromPreferences();

        // Short press in DPAD mode: UP passes through, does not toggle mode
        assertTrue(engine.perform(TestKeyEvents.keyDown(KeyEvent.KEYCODE_VOLUME_MUTE)));
        scheduler.advanceBy(300L);
        assertFalse(engine.perform(TestKeyEvents.keyUp(KeyEvent.KEYCODE_VOLUME_MUTE)));
        scheduler.advanceBy(1000L);
        assertEquals(BaseEngine.OperatingMode.DPAD, engine.getOperatingMode());

        // Long press for 800ms with repeat events activates MOUSE mode
        assertTrue(engine.perform(TestKeyEvents.keyDown(KeyEvent.KEYCODE_VOLUME_MUTE)));
        scheduler.advanceBy(400L);
        engine.perform(TestKeyEvents.keyDownRepeat(KeyEvent.KEYCODE_VOLUME_MUTE, 1));
        scheduler.advanceBy(399L);
        assertEquals(BaseEngine.OperatingMode.DPAD, engine.getOperatingMode());

        scheduler.advanceBy(1L);
        assertEquals(BaseEngine.OperatingMode.MOUSE, engine.getOperatingMode());
        // Release after entering MOUSE mode is consumed
        assertTrue(engine.perform(TestKeyEvents.keyUp(KeyEvent.KEYCODE_VOLUME_MUTE)));
        scheduler.advanceBy(BaseEngine.BOSS_KEY_REPEAT_GAP_MS * 2);

        // Short press while in MOUSE toggles to SCROLL
        assertTrue(engine.perform(TestKeyEvents.keyDown(KeyEvent.KEYCODE_VOLUME_MUTE)));
        assertEquals(BaseEngine.OperatingMode.SCROLL, engine.getOperatingMode());
        scheduler.advanceBy(100L);
        assertTrue(engine.perform(TestKeyEvents.keyUp(KeyEvent.KEYCODE_VOLUME_MUTE)));
        scheduler.advanceBy(BaseEngine.BOSS_KEY_REPEAT_GAP_MS * 2);
        assertEquals(BaseEngine.OperatingMode.SCROLL, engine.getOperatingMode());

        // Long press while in SCROLL returns to DPAD and consumes trailing ACTION_UP
        assertTrue(engine.perform(TestKeyEvents.keyDown(KeyEvent.KEYCODE_VOLUME_MUTE)));
        scheduler.advanceBy(BaseEngine.BOSS_KEY_LONG_PRESS_MS);
        assertEquals(BaseEngine.OperatingMode.DPAD, engine.getOperatingMode());
        assertTrue(engine.perform(TestKeyEvents.keyUp(KeyEvent.KEYCODE_VOLUME_MUTE)));
    }

    @Test
    public void bossKeyReReportedDiscreteDownUpHoldTogglesDeterministicallyAtAnyCadence() {
        when(mockPreferences.isBossKeySetToToggle()).thenReturn(false);
        engine.updateFromPreferences();

        // 30ms period (real emulator capture shape)
        simulateReReportedHold(30L, 1200L);
        assertEquals(BaseEngine.OperatingMode.MOUSE, engine.getOperatingMode());
        scheduler.advanceBy(BaseEngine.BOSS_KEY_REPEAT_GAP_MS * 2);

        // 50ms period (previously failed under 100ms polling due to phase alignment)
        simulateReReportedHold(50L, 1200L);
        assertEquals(BaseEngine.OperatingMode.DPAD, engine.getOperatingMode());
    }

    @Test
    public void bossKeyReReportedHoldInToggleModeCyclesOnlyOnce() {
        when(mockPreferences.isBossKeySetToToggle()).thenReturn(true);
        engine.updateFromPreferences();

        simulateReReportedHold(30L, 1000L);
        assertEquals(BaseEngine.OperatingMode.MOUSE, engine.getOperatingMode());
    }

    @Test
    public void bossKeyCustomValueIsHonouredWithoutOverrideFlag() {
        when(mockPreferences.getBossKeyValue()).thenReturn(KeyEvent.KEYCODE_PROG_BLUE);
        when(mockPreferences.isOverriding()).thenReturn(false);
        engine.updateFromPreferences();

        assertEquals(KeyEvent.KEYCODE_PROG_BLUE, engine.bossKey);
        assertTrue(engine.perform(TestKeyEvents.keyDown(KeyEvent.KEYCODE_PROG_BLUE)));
        assertEquals(BaseEngine.OperatingMode.MOUSE, engine.getOperatingMode());
    }

    private void simulateReReportedHold(long periodMs, long totalDurationMs) {
        long elapsed = 0L;
        while (elapsed <= totalDurationMs) {
            engine.perform(TestKeyEvents.keyDownAt(KeyEvent.KEYCODE_VOLUME_MUTE, scheduler.nowMs()));
            long half = periodMs / 2L;
            scheduler.advanceBy(half);
            engine.perform(TestKeyEvents.keyUpAt(KeyEvent.KEYCODE_VOLUME_MUTE, scheduler.nowMs()));
            scheduler.advanceBy(periodMs - half);
            elapsed += periodMs;
        }
    }

    @Test
    public void infoKeyTogglesMouseModeEvenWhenBossKeyDisabled() {
        when(mockPreferences.isBossKeyDisabled()).thenReturn(true);
        engine.updateFromPreferences();

        assertTrue(engine.perform(TestKeyEvents.keyDown(KeyEvent.KEYCODE_INFO)));
        assertEquals(BaseEngine.OperatingMode.MOUSE, engine.getOperatingMode());
        assertTrue(engine.perform(TestKeyEvents.keyUp(KeyEvent.KEYCODE_INFO)));

        assertTrue(engine.perform(TestKeyEvents.keyDown(KeyEvent.KEYCODE_INFO)));
        assertEquals(BaseEngine.OperatingMode.DPAD, engine.getOperatingMode());
    }

    @Test
    public void switchingBetweenMouseAndScrollPreservesCursorPosition() {
        engine.setOperatingMode(BaseEngine.OperatingMode.MOUSE);
        pointerControl.move(PointerControl.RIGHT, 120);
        ScreenPoint movedPosition = pointerControl.getPointerScreenPoint();

        engine.setOperatingMode(BaseEngine.OperatingMode.SCROLL);
        engine.setOperatingMode(BaseEngine.OperatingMode.MOUSE);

        assertEquals(movedPosition, pointerControl.getPointerScreenPoint());
    }

    @Test
    public void pointerMovementAcceleratesAcrossTicksWithoutResetOnKeyRepeatAndAutoHides() {
        engine.setOperatingMode(BaseEngine.OperatingMode.MOUSE);
        when(mockCursorView.getVisibility()).thenReturn(View.VISIBLE);

        assertTrue(engine.perform(TestKeyEvents.keyDown(KeyEvent.KEYCODE_DPAD_RIGHT)));
        scheduler.runDueTasks(); // tick 1: momentum 1 -> 961
        assertEquals(961f, pointerControl.getPointerScreenPoint().x, 0.01f);

        scheduler.advanceBy(BaseEngine.MOVE_TICK_INTERVAL_MS); // tick 2: momentum 2 -> 963
        assertEquals(963f, pointerControl.getPointerScreenPoint().x, 0.01f);

        // Key repeat for same direction must NOT reset momentum
        engine.perform(TestKeyEvents.keyDownRepeat(KeyEvent.KEYCODE_DPAD_RIGHT, 1));
        scheduler.advanceBy(BaseEngine.MOVE_TICK_INTERVAL_MS); // tick 3: momentum 3 -> 966
        assertEquals(966f, pointerControl.getPointerScreenPoint().x, 0.01f);

        assertTrue(engine.perform(TestKeyEvents.keyUp(KeyEvent.KEYCODE_DPAD_RIGHT)));
        scheduler.advanceBy(BaseEngine.CURSOR_DISAPPEAR_DELAY_MS);
        verify(mockCursorView, atLeastOnce()).setVisibility(View.INVISIBLE);
    }

    @Test
    public void confirmKeySupportsCustomKeyCodeAndConsumesBothDownAndUp() {
        when(mockPreferences.getConfirmKeyValue()).thenReturn(KeyEvent.KEYCODE_ENTER);
        engine.updateFromPreferences();
        engine.setOperatingMode(BaseEngine.OperatingMode.MOUSE);

        // Default DPAD_CENTER is no longer confirm key
        assertFalse(engine.perform(TestKeyEvents.keyDown(KeyEvent.KEYCODE_DPAD_CENTER)));

        // Custom ENTER key triggers click and consumes both down and up (no ghost clicks)
        assertTrue(engine.perform(TestKeyEvents.keyDown(KeyEvent.KEYCODE_ENTER)));
        assertTrue(engine.perform(TestKeyEvents.keyUpWithDuration(KeyEvent.KEYCODE_ENTER, 75L)));

        assertEquals(1, engine.clicks.size());
        assertEquals(new ScreenPoint(960f, 540f), engine.clicks.get(0).point);
        assertEquals(75L, engine.clicks.get(0).durationMs);
    }

    @Test
    public void movingCursorWhileConfirmHeldTriggersDragInsteadOfClick() {
        engine.setOperatingMode(BaseEngine.OperatingMode.MOUSE);

        assertTrue(engine.perform(TestKeyEvents.keyDown(KeyEvent.KEYCODE_DPAD_CENTER)));
        pointerControl.move(PointerControl.RIGHT, 50);
        assertTrue(engine.perform(TestKeyEvents.keyUpWithDuration(KeyEvent.KEYCODE_DPAD_CENTER, 200L)));

        assertTrue(engine.clicks.isEmpty());
        assertEquals(1, engine.drags.size());
        assertEquals(new ScreenPoint(960f, 540f), engine.drags.get(0)[0]);
        assertEquals(new ScreenPoint(1010f, 540f), engine.drags.get(0)[1]);
    }

    @Test
    public void scrollModeAndColorKeysDispatchInvertedSwipeDirections() {
        engine.setOperatingMode(BaseEngine.OperatingMode.SCROLL);

        // DPAD_UP scrolls content up by swiping DOWN (+y)
        assertTrue(engine.perform(TestKeyEvents.keyDown(KeyEvent.KEYCODE_DPAD_UP)));
        assertEquals(1, engine.scrolls.size());
        RecordedScroll s = engine.scrolls.get(0);
        assertFalse(s.edgeScroll);
        assertEquals(new ScreenPoint(960f, 540f), s.start);
        assertEquals(new ScreenPoint(960f, 540f + BaseEngine.DEFAULT_SCROLL_DISTANCE_PX), s.end);

        // Color keys scroll even in MOUSE mode
        engine.setOperatingMode(BaseEngine.OperatingMode.MOUSE);
        assertTrue(engine.perform(TestKeyEvents.keyDown(KeyEvent.KEYCODE_PROG_RED)));
        assertEquals(2, engine.scrolls.size());
        assertEquals(new ScreenPoint(960f, 540f - BaseEngine.DEFAULT_SCROLL_DISTANCE_PX), engine.scrolls.get(1).end);
    }

    @Test
    public void borderedEdgeScrollDispatchesEdgeScrollNotClick() {
        when(mockPreferences.getMouseBordered()).thenReturn(true);
        engine.updateFromPreferences();
        engine.setOperatingMode(BaseEngine.OperatingMode.MOUSE);

        // Move to left border so pointer is stuck at DPAD_LEFT
        pointerControl.move(PointerControl.LEFT, 2000);
        assertEquals(KeyEvent.KEYCODE_DPAD_LEFT, pointerControl.isStuckAtSide());
        assertEquals(0f, pointerControl.getPointerScreenPoint().x, 0.01f);

        // Pressing LEFT again triggers edge scroll (swiping RIGHT into screen), NOT click
        assertTrue(engine.perform(TestKeyEvents.keyDown(KeyEvent.KEYCODE_DPAD_LEFT)));
        assertTrue(engine.clicks.isEmpty());
        assertEquals(1, engine.scrolls.size());
        assertTrue(engine.scrolls.get(0).edgeScroll);
        assertEquals(new ScreenPoint(0f, 540f), engine.scrolls.get(0).start);
        assertEquals(new ScreenPoint(BaseEngine.DEFAULT_EDGE_SCROLL_DISTANCE_PX, 540f), engine.scrolls.get(0).end);
    }

    @Test
    public void scrollEndpointsAreClampedWithinScreenBounds() {
        when(mockPreferences.getMouseBordered()).thenReturn(true);
        engine.updateFromPreferences();
        engine.setOperatingMode(BaseEngine.OperatingMode.MOUSE);

        // Move pointer to top-left (10, 10)
        pointerControl.move(PointerControl.LEFT, 950);
        pointerControl.move(PointerControl.UP, 530);
        assertEquals(new ScreenPoint(10f, 10f), pointerControl.getPointerScreenPoint());

        engine.setOperatingMode(BaseEngine.OperatingMode.SCROLL);
        // DPAD_RIGHT swipes LEFT (-x), which without clamping would be 10 - 150 = -140
        assertTrue(engine.perform(TestKeyEvents.keyDown(KeyEvent.KEYCODE_DPAD_RIGHT)));
        assertEquals(1, engine.scrolls.size());
        assertEquals(new ScreenPoint(0f, 10f), engine.scrolls.get(0).end);
    }

    @Test
    public void scrollCooldownRateLimitsRapidRepeats() {
        engine.configuredCooldownMs = 300L;
        engine.setOperatingMode(BaseEngine.OperatingMode.SCROLL);

        engine.perform(TestKeyEvents.keyDown(KeyEvent.KEYCODE_DPAD_DOWN));
        engine.perform(TestKeyEvents.keyDownRepeat(KeyEvent.KEYCODE_DPAD_DOWN, 1));
        scheduler.advanceBy(299L);
        engine.perform(TestKeyEvents.keyDownRepeat(KeyEvent.KEYCODE_DPAD_DOWN, 2));
        assertEquals(1, engine.scrolls.size());

        scheduler.advanceBy(1L);
        engine.perform(TestKeyEvents.keyDownRepeat(KeyEvent.KEYCODE_DPAD_DOWN, 3));
        assertEquals(2, engine.scrolls.size());
    }

    @Test
    public void hideToastPreferenceSuppressesToastNotifications() {
        when(mockPreferences.isHideToastOptionEnabled()).thenReturn(true);
        engine.updateFromPreferences();

        notifier.clear();
        engine.setOperatingMode(BaseEngine.OperatingMode.MOUSE);

        assertEquals(1, notifier.notifications.size());
        assertEquals("Mouse Mode", notifier.notifications.get(0).message);
        assertTrue(notifier.notifications.get(0).suppressToast);
    }

    @Test
    public void destroyCancelsPendingTimersAndInvokesDestroyHook() {
        engine.setOperatingMode(BaseEngine.OperatingMode.MOUSE);
        engine.perform(TestKeyEvents.keyDown(KeyEvent.KEYCODE_DPAD_RIGHT));
        assertTrue(scheduler.pendingCount() > 0);

        engine.destroy();

        assertTrue(engine.destroyHookCalled);
        assertEquals(BaseEngine.OperatingMode.DPAD, engine.getOperatingMode());
        assertEquals(0, scheduler.pendingCount());
    }

    @Test
    public void reservedStoredBossKeyFallsBackToDefaultSoNavigationNeverBricks() {
        notifier.clear();
        when(mockPreferences.getBossKeyValue()).thenReturn(KeyEvent.KEYCODE_DPAD_CENTER);
        engine.updateFromPreferences();

        assertEquals(AppPreferences.DEFAULT_BOSS_KEY, engine.bossKey);
        verify(mockPreferences).setOverrideStatus(false);
        verify(mockPreferences).setBossKeyValue(AppPreferences.DEFAULT_BOSS_KEY);
        assertEquals(1, notifier.notifications.size());
        assertFalse(notifier.notifications.get(0).suppressToast);
        assertTrue(notifier.notifications.get(0).message.contains("reset to default"));
        assertFalse("DPAD_CENTER must pass through in DPAD mode",
                engine.perform(TestKeyEvents.keyDown(KeyEvent.KEYCODE_DPAD_CENTER)));
        assertEquals(BaseEngine.OperatingMode.DPAD, engine.getOperatingMode());

        // Custom confirm key collision also falls back and persists safely
        notifier.clear();
        when(mockPreferences.getConfirmKeyValue()).thenReturn(KeyEvent.KEYCODE_BUTTON_A);
        when(mockPreferences.getBossKeyValue()).thenReturn(KeyEvent.KEYCODE_BUTTON_A);
        engine.updateFromPreferences();

        assertEquals(AppPreferences.DEFAULT_BOSS_KEY, engine.bossKey);
        assertEquals(1, notifier.notifications.size());
        assertFalse(engine.perform(TestKeyEvents.keyDown(KeyEvent.KEYCODE_BUTTON_A)));
    }

    @Test
    public void scanCodeBossKeyMatchesUnknownKeyEventsByScanCodeOnly() {
        when(mockPreferences.getBossKeyValue()).thenReturn(KeyEvent.KEYCODE_UNKNOWN);
        when(mockPreferences.getBossKeyScanCode()).thenReturn(377);
        when(mockPreferences.isBossKeySetToToggle()).thenReturn(true);
        engine.updateFromPreferences();

        assertEquals(KeyEvent.KEYCODE_UNKNOWN, engine.bossKey);
        assertEquals(377, engine.bossKeyScanCode);

        // Different scanCode with KEYCODE_UNKNOWN must not trigger
        assertFalse(engine.perform(TestKeyEvents.keyDownScanCode(402)));
        assertEquals(BaseEngine.OperatingMode.DPAD, engine.getOperatingMode());

        // Normal keyCode with the same scanCode must not trigger
        assertFalse(engine.perform(TestKeyEvents.createWithScanCode(
                KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MENU, 377, 0, 0L, 0L)));
        assertEquals(BaseEngine.OperatingMode.DPAD, engine.getOperatingMode());

        // Matching KEYCODE_UNKNOWN + scanCode 377 cycles modes
        assertTrue(engine.perform(TestKeyEvents.keyDownScanCode(377)));
        assertEquals(BaseEngine.OperatingMode.MOUSE, engine.getOperatingMode());
        assertTrue(engine.perform(TestKeyEvents.keyUpScanCode(377)));

        scheduler.advanceBy(BaseEngine.BOSS_KEY_REPEAT_GAP_MS * 2);
        assertTrue(engine.perform(TestKeyEvents.keyDownScanCode(377)));
        assertEquals(BaseEngine.OperatingMode.SCROLL, engine.getOperatingMode());
        assertTrue(engine.perform(TestKeyEvents.keyUpScanCode(377)));
    }

    @Test
    public void scanCodeBossKeySupportsLongPressMode() {
        when(mockPreferences.getBossKeyValue()).thenReturn(KeyEvent.KEYCODE_UNKNOWN);
        when(mockPreferences.getBossKeyScanCode()).thenReturn(705);
        when(mockPreferences.isBossKeySetToToggle()).thenReturn(false);
        engine.updateFromPreferences();

        scheduler.advanceBy(1000L);
        long t0 = scheduler.nowMs();
        assertTrue(engine.perform(TestKeyEvents.createWithScanCode(
                KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_UNKNOWN, 705, 0, t0, t0)));
        scheduler.advanceBy(BaseEngine.BOSS_KEY_LONG_PRESS_MS);
        assertEquals(BaseEngine.OperatingMode.MOUSE, engine.getOperatingMode());
        assertTrue(engine.perform(TestKeyEvents.createWithScanCode(
                KeyEvent.ACTION_UP, KeyEvent.KEYCODE_UNKNOWN, 705, 0, t0, t0 + BaseEngine.BOSS_KEY_LONG_PRESS_MS)));
    }
}
