package io.github.virresh.matvt.engine.impl;

import android.accessibilityservice.AccessibilityService;
import android.util.Log;

import androidx.annotation.NonNull;

import io.github.virresh.matvt.engine.EngineScheduler;
import io.github.virresh.matvt.engine.FeedbackNotifier;
import io.github.virresh.matvt.engine.GestureDispatcher;
import io.github.virresh.matvt.engine.ScreenPoint;
import io.github.virresh.matvt.engine.shizuku.ShizukuInputClient;
import io.github.virresh.matvt.engine.shizuku.ShizukuUserServiceClient;
import io.github.virresh.matvt.helper.AppPreferences;
import io.github.virresh.matvt.view.MouseCursorView;
import io.github.virresh.matvt.view.OverlayView;

/**
 * Mouse emulation engine backed by Shizuku's privileged {@code UserService} API.
 *
 * <p>Solves Android 11-16+ Wireless Debugging (which requires TLS 1.3 + SPAKE2 pairing and
 * random ports) by delegating pairing/session management to Shizuku, while executing taps
 * and swipes with shell/root UID privileges. Automatically falls back to Android's
 * Accessibility Gesture API whenever Shizuku is not running or not yet permitted.
 */
public class ShizukuMouseEngine extends BaseEngine {

    private static final String LOG_TAG = "SHIZUKU_MOUSE_ENGINE";
    static final long SCROLL_COOLDOWN_BUFFER_MS = 150L;

    private final ShizukuInputClient shizukuClient;
    private final GestureDispatcher gestureDispatcher;

    public ShizukuMouseEngine(@NonNull AppPreferences appPreferences,
                              @NonNull OverlayView overlayView,
                              @NonNull MouseCursorView cursorView) {
        super(appPreferences, overlayView, cursorView);
        this.shizukuClient = new ShizukuUserServiceClient();
        this.gestureDispatcher = new GestureDispatcher.AndroidGestureDispatcher();
    }

    ShizukuMouseEngine(@NonNull AppPreferences appPreferences,
                       @NonNull PointerControl pointerControl,
                       @NonNull EngineScheduler scheduler,
                       @NonNull FeedbackNotifier feedbackNotifier,
                       @NonNull ShizukuInputClient shizukuClient,
                       @NonNull GestureDispatcher gestureDispatcher) {
        super(appPreferences, pointerControl, scheduler, feedbackNotifier);
        this.shizukuClient = shizukuClient;
        this.gestureDispatcher = gestureDispatcher;
    }

    @Override
    protected void onEngineInit(@NonNull AccessibilityService service) {
        shizukuClient.bind(service);
    }

    @Override
    protected void onEngineDestroy() {
        shizukuClient.unbind();
    }

    @Override
    protected long getScrollDurationMs() {
        if (shizukuClient.isReady()) {
            return Math.max(20L, scrollSpeed * 10L + 50L);
        }
        return super.getScrollDurationMs();
    }

    @Override
    protected long getScrollCooldownMs(long swipeDurationMs) {
        return shizukuClient.isReady() ? swipeDurationMs + SCROLL_COOLDOWN_BUFFER_MS : 0L;
    }

    @Override
    protected void onClick(@NonNull ScreenPoint point, long pressDurationMs) {
        if (mService == null) {
            return;
        }
        if (shizukuClient.isReady() && shizukuClient.tap(point.intX(), point.intY())) {
            return;
        }
        Log.i(LOG_TAG, "Shizuku not ready; falling back to Accessibility gesture click at " + point);
        gestureDispatcher.dispatchClick(mService, point, pressDurationMs, null);
    }

    @Override
    protected void onScroll(@NonNull ScreenPoint start, @NonNull ScreenPoint end, long durationMs) {
        if (mService == null) {
            return;
        }
        if (shizukuClient.isReady()
                && shizukuClient.swipe(start.intX(), start.intY(), end.intX(), end.intY(), durationMs)) {
            return;
        }
        Log.i(LOG_TAG, "Shizuku not ready; falling back to Accessibility gesture swipe");
        gestureDispatcher.dispatchSwipe(mService, start, end, durationMs, null);
    }
}
