package io.github.virresh.matvt.engine.impl;

import android.accessibilityservice.AccessibilityService;

import androidx.annotation.NonNull;

import io.github.virresh.matvt.engine.AdbCommandExecutor;
import io.github.virresh.matvt.engine.EngineScheduler;
import io.github.virresh.matvt.engine.FeedbackNotifier;
import io.github.virresh.matvt.engine.LocalAdbCommandExecutor;
import io.github.virresh.matvt.engine.ScreenPoint;
import io.github.virresh.matvt.helper.AppPreferences;
import io.github.virresh.matvt.view.MouseCursorView;
import io.github.virresh.matvt.view.OverlayView;

/**
 * Mouse emulation engine that dispatches {@code input tap} and {@code input swipe} commands
 * via the local ADB daemon ({@code localhost:5555}).
 *
 * <p>Includes scroll cooldown rate-limiting so rapid key repeats cannot flood the ADB queue
 * and cause endless scrolling.
 */
public class ShellInputDispatchMouseEngine extends BaseEngine {

    static final long SCROLL_COOLDOWN_BUFFER_MS = 200L;

    private final AdbCommandExecutor adbExecutor;

    public ShellInputDispatchMouseEngine(@NonNull AppPreferences appPreferences,
                                         @NonNull OverlayView overlayView,
                                         @NonNull MouseCursorView cursorView) {
        super(appPreferences, overlayView, cursorView);
        this.adbExecutor = new LocalAdbCommandExecutor();
    }

    ShellInputDispatchMouseEngine(@NonNull AppPreferences appPreferences,
                                  @NonNull PointerControl pointerControl,
                                  @NonNull EngineScheduler scheduler,
                                  @NonNull FeedbackNotifier feedbackNotifier,
                                  @NonNull AdbCommandExecutor adbExecutor) {
        super(appPreferences, pointerControl, scheduler, feedbackNotifier);
        this.adbExecutor = adbExecutor;
    }

    @Override
    protected void onEngineInit(@NonNull AccessibilityService service) {
        adbExecutor.init(service);
    }

    @Override
    protected void onEngineDestroy() {
        adbExecutor.destroy();
    }

    @Override
    protected long getScrollDurationMs() {
        // SeekBar is "Fast to Slow" (0..20): map to 50ms..250ms for reliable shell input swipes
        return Math.max(20L, scrollSpeed * 10L + 50L);
    }

    @Override
    protected long getScrollCooldownMs(long swipeDurationMs) {
        return swipeDurationMs + SCROLL_COOLDOWN_BUFFER_MS;
    }

    @Override
    protected void onClick(@NonNull ScreenPoint point, long pressDurationMs) {
        if (mService == null) {
            return;
        }
        String command = "tap " + point.intX() + " " + point.intY();
        adbExecutor.sendInputCommand(command, this::handleAdbOutput);
    }

    @Override
    protected void onScroll(@NonNull ScreenPoint start, @NonNull ScreenPoint end, long durationMs) {
        if (mService == null) {
            return;
        }
        String command = "swipe " + start.intX() + " " + start.intY()
                + " " + end.intX() + " " + end.intY()
                + " " + durationMs;
        adbExecutor.sendInputCommand(command, this::handleAdbOutput);
    }

    private void handleAdbOutput(@NonNull String output) {
        if (!output.trim().isEmpty()) {
            showFeedback(output);
        }
    }
}
