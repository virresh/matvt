package io.github.virresh.matvt.engine.impl;

import android.accessibilityservice.AccessibilityService;
import android.util.Log;

import androidx.annotation.NonNull;

import io.github.virresh.matvt.engine.AdbCommandExecutor;
import io.github.virresh.matvt.engine.EngineScheduler;
import io.github.virresh.matvt.engine.FeedbackNotifier;
import io.github.virresh.matvt.engine.GestureDispatcher;
import io.github.virresh.matvt.engine.LocalAdbCommandExecutor;
import io.github.virresh.matvt.engine.ScreenPoint;
import io.github.virresh.matvt.helper.AppPreferences;
import io.github.virresh.matvt.view.MouseCursorView;
import io.github.virresh.matvt.view.OverlayView;

/**
 * Hybrid mouse emulation engine combining Accessibility gestures and local ADB shell input:
 * <ul>
 *     <li>Clicks try the Accessibility Gesture API first for low latency, automatically falling
 *         back to local ADB {@code input tap} if the gesture is rejected or cancelled.</li>
 *     <li>Scrolls use rate-limited local ADB {@code input swipe} when available (with cooldown
 *         queue-blocking to prevent endless scrolling), falling back to Gesture API swipes if
 *         ADB is unavailable.</li>
 * </ul>
 */
public class HybridMouseEngine extends BaseEngine {

    private static final String LOG_TAG = "HYBRID_MOUSE_ENGINE";
    static final long SCROLL_COOLDOWN_BUFFER_MS = 200L;

    private final GestureDispatcher gestureDispatcher;
    private final AdbCommandExecutor adbExecutor;

    public HybridMouseEngine(@NonNull AppPreferences appPreferences,
                             @NonNull OverlayView overlayView,
                             @NonNull MouseCursorView cursorView) {
        super(appPreferences, overlayView, cursorView);
        this.gestureDispatcher = new GestureDispatcher.AndroidGestureDispatcher();
        this.adbExecutor = new LocalAdbCommandExecutor();
    }

    HybridMouseEngine(@NonNull AppPreferences appPreferences,
                      @NonNull PointerControl pointerControl,
                      @NonNull EngineScheduler scheduler,
                      @NonNull FeedbackNotifier feedbackNotifier,
                      @NonNull GestureDispatcher gestureDispatcher,
                      @NonNull AdbCommandExecutor adbExecutor) {
        super(appPreferences, pointerControl, scheduler, feedbackNotifier);
        this.gestureDispatcher = gestureDispatcher;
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
        if (adbExecutor.isAvailable()) {
            return Math.max(20L, scrollSpeed * 10L + 50L);
        }
        return super.getScrollDurationMs();
    }

    @Override
    protected long getScrollCooldownMs(long swipeDurationMs) {
        return adbExecutor.isAvailable() ? swipeDurationMs + SCROLL_COOLDOWN_BUFFER_MS : 0L;
    }

    @Override
    protected void onClick(@NonNull ScreenPoint point, long pressDurationMs) {
        if (mService == null) {
            return;
        }
        boolean dispatched = gestureDispatcher.dispatchClick(
                mService,
                point,
                pressDurationMs,
                new GestureDispatcher.Callback() {
                    @Override
                    public void onCompleted() {
                        // Gesture succeeded; no fallback needed.
                    }

                    @Override
                    public void onCancelled() {
                        Log.i(LOG_TAG, "Gesture click cancelled; falling back to ADB tap at " + point);
                        sendAdbTap(point);
                    }
                }
        );

        if (!dispatched) {
            Log.i(LOG_TAG, "Gesture click rejected immediately; falling back to ADB tap at " + point);
            sendAdbTap(point);
        }
    }

    @Override
    protected void onScroll(@NonNull ScreenPoint start, @NonNull ScreenPoint end, long durationMs) {
        if (mService == null) {
            return;
        }
        if (adbExecutor.isAvailable()) {
            String command = "swipe " + start.intX() + " " + start.intY()
                    + " " + end.intX() + " " + end.intY()
                    + " " + durationMs;
            adbExecutor.sendInputCommand(command, this::handleAdbOutput);
        } else {
            gestureDispatcher.dispatchSwipe(mService, start, end, durationMs, null);
        }
    }

    private void sendAdbTap(@NonNull ScreenPoint point) {
        if (!adbExecutor.isAvailable()) {
            Log.w(LOG_TAG, "ADB fallback unavailable for tap at " + point);
            return;
        }
        String command = "tap " + point.intX() + " " + point.intY();
        adbExecutor.sendInputCommand(command, this::handleAdbOutput);
    }

    private void handleAdbOutput(@NonNull String output) {
        if (!output.trim().isEmpty()) {
            showFeedback(output);
        }
    }
}
