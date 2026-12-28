package io.github.virresh.matvt.engine;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Abstraction for user-facing engine feedback (mode change alerts, error notices).
 * Keeps Android Toast calls decoupled from core engine logic for testability.
 */
public interface FeedbackNotifier {
    void notify(@Nullable Context context, @NonNull String message, boolean suppressToast);

    /**
     * Default notifier that shows a Toast on the main thread when enabled, cancelling any
     * prior in-flight toast so rapid mode switches stay responsive and avoid Android 12+
     * toast burst throttling.
     */
    class ToastFeedbackNotifier implements FeedbackNotifier {
        private static final String LOG_TAG = "MATVT_FEEDBACK";
        private final Handler mainHandler;
        private Toast activeToast;

        public ToastFeedbackNotifier() {
            this(new Handler(Looper.getMainLooper()));
        }

        public ToastFeedbackNotifier(@NonNull Handler mainHandler) {
            this.mainHandler = mainHandler;
        }

        @Override
        public void notify(@Nullable Context context, @NonNull String message, boolean suppressToast) {
            if (message.trim().isEmpty()) {
                return;
            }
            Log.i(LOG_TAG, message);
            if (context != null && !suppressToast) {
                Context appContext = context.getApplicationContext() != null
                        ? context.getApplicationContext()
                        : context;
                mainHandler.post(() -> {
                    if (activeToast != null) {
                        activeToast.cancel();
                    }
                    activeToast = Toast.makeText(appContext, message, Toast.LENGTH_SHORT);
                    activeToast.show();
                });
            }
        }
    }
}
