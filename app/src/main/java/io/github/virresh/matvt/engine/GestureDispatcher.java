package io.github.virresh.matvt.engine;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Abstraction for dispatching touch clicks and swipes via Android's
 * {@link AccessibilityService#dispatchGesture} API.
 * Shared by gesture-capable engines and mockable in JVM unit tests.
 */
public interface GestureDispatcher {

    long MIN_GESTURE_DURATION_MS = 1L;
    long MAX_CLICK_DURATION_MS = 2_000L;
    long MAX_SWIPE_DURATION_MS = 5_000L;

    interface Callback {
        void onCompleted();

        void onCancelled();
    }

    boolean dispatchClick(@NonNull AccessibilityService service,
                          @NonNull ScreenPoint point,
                          long durationMs,
                          @Nullable Callback callback);

    boolean dispatchSwipe(@NonNull AccessibilityService service,
                          @NonNull ScreenPoint start,
                          @NonNull ScreenPoint end,
                          long durationMs,
                          @Nullable Callback callback);

    static long clampClickDuration(long pressDurationMs) {
        long duration = Math.max(MIN_GESTURE_DURATION_MS, pressDurationMs + 1L);
        return Math.min(duration, MAX_CLICK_DURATION_MS);
    }

    static long clampSwipeDuration(long durationMs) {
        return Math.max(MIN_GESTURE_DURATION_MS, Math.min(durationMs, MAX_SWIPE_DURATION_MS));
    }

    /**
     * Default implementation backed by {@link AccessibilityService#dispatchGesture}.
     */
    class AndroidGestureDispatcher implements GestureDispatcher {
        private static final String LOG_TAG = "GESTURE_DISPATCHER";

        @Override
        public boolean dispatchClick(@NonNull AccessibilityService service,
                                     @NonNull ScreenPoint point,
                                     long durationMs,
                                     @Nullable Callback callback) {
            long safeDuration = clampClickDuration(durationMs);
            Path path = new Path();
            path.moveTo(Math.max(0f, point.x), Math.max(0f, point.y));

            GestureDescription.StrokeDescription stroke =
                    new GestureDescription.StrokeDescription(path, 0L, safeDuration);
            GestureDescription description = new GestureDescription.Builder()
                    .addStroke(stroke)
                    .build();

            return service.dispatchGesture(description, wrapCallback(callback), null);
        }

        @Override
        public boolean dispatchSwipe(@NonNull AccessibilityService service,
                                     @NonNull ScreenPoint start,
                                     @NonNull ScreenPoint end,
                                     long durationMs,
                                     @Nullable Callback callback) {
            long safeDuration = clampSwipeDuration(durationMs);
            Path path = new Path();
            path.moveTo(Math.max(0f, start.x), Math.max(0f, start.y));
            path.lineTo(Math.max(0f, end.x), Math.max(0f, end.y));

            GestureDescription.StrokeDescription stroke =
                    new GestureDescription.StrokeDescription(path, 0L, safeDuration);
            GestureDescription description = new GestureDescription.Builder()
                    .addStroke(stroke)
                    .build();

            return service.dispatchGesture(description, wrapCallback(callback), null);
        }

        private AccessibilityService.GestureResultCallback wrapCallback(@Nullable Callback callback) {
            return new AccessibilityService.GestureResultCallback() {
                @Override
                public void onCompleted(GestureDescription gestureDescription) {
                    super.onCompleted(gestureDescription);
                    Log.i(LOG_TAG, "Dispatch Gesture completed -- strokes: " + gestureDescription.getStrokeCount());
                    if (callback != null) {
                        callback.onCompleted();
                    }
                }

                @Override
                public void onCancelled(GestureDescription gestureDescription) {
                    super.onCancelled(gestureDescription);
                    Log.i(LOG_TAG, "Dispatch Gesture cancelled -- strokes: " + gestureDescription.getStrokeCount());
                    if (callback != null) {
                        callback.onCancelled();
                    }
                }
            };
        }
    }
}
