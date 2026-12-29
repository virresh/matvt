package io.github.virresh.matvt.engine;

import android.view.KeyEvent;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Factory for mocked Android {@link KeyEvent} instances in JVM unit tests.
 */
public final class TestKeyEvents {
    private TestKeyEvents() {}

    public static KeyEvent keyDown(int keyCode) {
        return create(KeyEvent.ACTION_DOWN, keyCode, 0, 0L, 0L);
    }

    public static KeyEvent keyDownAt(int keyCode, long eventTimeMs) {
        return create(KeyEvent.ACTION_DOWN, keyCode, 0, eventTimeMs, eventTimeMs);
    }

    public static KeyEvent keyDownRepeat(int keyCode, int repeatCount) {
        return create(KeyEvent.ACTION_DOWN, keyCode, repeatCount, 0L, 0L);
    }

    public static KeyEvent keyUp(int keyCode) {
        return create(KeyEvent.ACTION_UP, keyCode, 0, 0L, 0L);
    }

    public static KeyEvent keyUpAt(int keyCode, long eventTimeMs) {
        return create(KeyEvent.ACTION_UP, keyCode, 0, eventTimeMs, eventTimeMs);
    }

    public static KeyEvent keyUpWithDuration(int keyCode, long durationMs) {
        return create(KeyEvent.ACTION_UP, keyCode, 0, 1000L, 1000L + durationMs);
    }

    public static KeyEvent create(int action, int keyCode, int repeatCount, long downTime, long eventTime) {
        return createWithScanCode(action, keyCode, 0, repeatCount, downTime, eventTime);
    }

    public static KeyEvent createWithScanCode(int action, int keyCode, int scanCode,
                                              int repeatCount, long downTime, long eventTime) {
        KeyEvent event = mock(KeyEvent.class);
        when(event.getAction()).thenReturn(action);
        when(event.getKeyCode()).thenReturn(keyCode);
        when(event.getScanCode()).thenReturn(scanCode);
        when(event.getRepeatCount()).thenReturn(repeatCount);
        when(event.getDownTime()).thenReturn(downTime);
        when(event.getEventTime()).thenReturn(eventTime);
        return event;
    }

    public static KeyEvent keyDownScanCode(int scanCode) {
        return createWithScanCode(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_UNKNOWN, scanCode, 0, 0L, 0L);
    }

    public static KeyEvent keyUpScanCode(int scanCode) {
        return createWithScanCode(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_UNKNOWN, scanCode, 0, 0L, 0L);
    }
}
