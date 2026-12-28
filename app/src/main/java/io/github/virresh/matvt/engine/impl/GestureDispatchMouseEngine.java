package io.github.virresh.matvt.engine.impl;

import androidx.annotation.NonNull;

import io.github.virresh.matvt.engine.EngineScheduler;
import io.github.virresh.matvt.engine.FeedbackNotifier;
import io.github.virresh.matvt.engine.GestureDispatcher;
import io.github.virresh.matvt.engine.ScreenPoint;
import io.github.virresh.matvt.helper.AppPreferences;
import io.github.virresh.matvt.view.MouseCursorView;
import io.github.virresh.matvt.view.OverlayView;

/**
 * Mouse emulation engine using Android's Accessibility {@code dispatchGesture} API.
 * Works on standard Android TV devices without requiring local ADB debugging.
 */
public class GestureDispatchMouseEngine extends BaseEngine {

    private final GestureDispatcher gestureDispatcher;

    public GestureDispatchMouseEngine(@NonNull AppPreferences appPreferences,
                                      @NonNull OverlayView overlayView,
                                      @NonNull MouseCursorView cursorView) {
        super(appPreferences, overlayView, cursorView);
        this.gestureDispatcher = new GestureDispatcher.AndroidGestureDispatcher();
    }

    GestureDispatchMouseEngine(@NonNull AppPreferences appPreferences,
                               @NonNull PointerControl pointerControl,
                               @NonNull EngineScheduler scheduler,
                               @NonNull FeedbackNotifier feedbackNotifier,
                               @NonNull GestureDispatcher gestureDispatcher) {
        super(appPreferences, pointerControl, scheduler, feedbackNotifier);
        this.gestureDispatcher = gestureDispatcher;
    }

    @Override
    protected void onClick(@NonNull ScreenPoint point, long pressDurationMs) {
        if (mService == null) {
            return;
        }
        gestureDispatcher.dispatchClick(mService, point, pressDurationMs, null);
    }

    @Override
    protected void onScroll(@NonNull ScreenPoint start, @NonNull ScreenPoint end, long durationMs) {
        if (mService == null) {
            return;
        }
        gestureDispatcher.dispatchSwipe(mService, start, end, durationMs, null);
    }
}