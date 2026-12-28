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
        return create(KeyEvent.ACTION_DOWN, keyCode, 0, 1000L, 1000L);
    }

    public static KeyEvent keyDownRepeat(int keyCode, int repeatCount) {
        return create(KeyEvent.ACTION_DOWN, keyCode, repeatCount, 1000L, 1000L + repeatCount * 50L);
    }

    public static KeyEvent keyUp(int keyCode) {
        return create(KeyEvent.ACTION_UP, keyCode, 0, 1000L, 1050L);
    }

    public static KeyEvent keyUpWithDuration(int keyCode, long durationMs) {
        return create(KeyEvent.ACTION_UP, keyCode, 0, 1000L, 1000L + durationMs);
    }

    public static KeyEvent create(int action, int keyCode, int repeatCount, long downTime, long eventTime) {
        KeyEvent event = mock(KeyEvent.class);
        when(event.getAction()).thenReturn(action);
        when(event.getKeyCode()).thenReturn(keyCode);
        when(event.getRepeatCount()).thenReturn(repeatCount);
        when(event.getDownTime()).thenReturn(downTime);
        when(event.getEventTime()).thenReturn(eventTime);
        return event;
    }
}
