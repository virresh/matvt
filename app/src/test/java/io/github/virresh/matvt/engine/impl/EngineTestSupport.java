package io.github.virresh.matvt.engine.impl;

import android.content.Context;
import android.view.KeyEvent;
import android.view.View;

import androidx.test.core.app.ApplicationProvider;

import io.github.virresh.matvt.helper.AppPreferences;
import io.github.virresh.matvt.view.MouseCursorView;
import io.github.virresh.matvt.view.OverlayView;

/**
 * Shared setup for the engine tests. The engines are built around two real views, so the
 * tests use real ones too: an {@link OverlayView} forced to a known size (nothing lays it
 * out in a unit test, and every pointer coordinate is derived from its width/height) and a
 * real {@link MouseCursorView}.
 */
final class EngineTestSupport {

    static final int SCREEN_WIDTH = 1920;
    static final int SCREEN_HEIGHT = 1080;

    private EngineTestSupport() {
    }

    static Context context() {
        return ApplicationProvider.getApplicationContext();
    }

    static OverlayView newOverlay() {
        return newOverlay(SCREEN_WIDTH, SCREEN_HEIGHT);
    }

    static OverlayView newOverlay(int width, int height) {
        OverlayView overlayView = new OverlayView(context());
        layOut(overlayView, width, height);
        return overlayView;
    }

    static MouseCursorView newCursorView(AppPreferences appPreferences) {
        MouseCursorView cursorView = new MouseCursorView(context(), appPreferences);
        layOut(cursorView, SCREEN_WIDTH, SCREEN_HEIGHT);
        return cursorView;
    }

    private static void layOut(View view, int width, int height) {
        view.measure(
                View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
        view.layout(0, 0, width, height);
    }

    /** A key event whose {@code eventTime} the caller controls, as the boss key logic reads it. */
    static KeyEvent keyEvent(int action, int keyCode, long eventTime) {
        return new KeyEvent(eventTime, eventTime, action, keyCode, 0);
    }

    static KeyEvent down(int keyCode, long eventTime) {
        return keyEvent(KeyEvent.ACTION_DOWN, keyCode, eventTime);
    }

    static KeyEvent up(int keyCode, long eventTime) {
        return keyEvent(KeyEvent.ACTION_UP, keyCode, eventTime);
    }
}
