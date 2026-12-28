package io.github.virresh.matvt.engine;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import androidx.annotation.NonNull;

/**
 * Default {@link EngineScheduler} backed by the Android main-thread {@link Handler}
 * and {@link SystemClock#uptimeMillis()}.
 */
public class AndroidEngineScheduler implements EngineScheduler {
    private final Handler handler;

    public AndroidEngineScheduler() {
        this(new Handler(Looper.getMainLooper()));
    }

    public AndroidEngineScheduler(@NonNull Handler handler) {
        this.handler = handler;
    }

    @Override
    public long nowMs() {
        return SystemClock.uptimeMillis();
    }

    @NonNull
    @Override
    public Cancellable scheduleDelayed(@NonNull Runnable task, long delayMs) {
        long safeDelay = Math.max(0L, delayMs);
        handler.postDelayed(task, safeDelay);
        return () -> handler.removeCallbacks(task);
    }

    @Override
    public void cancelAll() {
        handler.removeCallbacksAndMessages(null);
    }
}
