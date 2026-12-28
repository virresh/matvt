package io.github.virresh.matvt.engine;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Test spy implementation of {@link FeedbackNotifier}.
 */
public class RecordingFeedbackNotifier implements FeedbackNotifier {

    public static final class Notification {
        public final String message;
        public final boolean suppressToast;

        Notification(String message, boolean suppressToast) {
            this.message = message;
            this.suppressToast = suppressToast;
        }
    }

    public final List<Notification> notifications = new ArrayList<>();

    @Override
    public void notify(@Nullable Context context, @NonNull String message, boolean suppressToast) {
        notifications.add(new Notification(message, suppressToast));
    }

    public void clear() {
        notifications.clear();
    }
}
