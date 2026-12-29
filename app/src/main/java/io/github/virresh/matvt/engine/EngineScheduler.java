package io.github.virresh.matvt.engine;

import androidx.annotation.NonNull;

/**
 * Scheduling and monotonic clock abstraction used by mouse engines for delayed tasks
 * (cursor movement ticks, auto-hide timeout, boss-key hold/coalescing, scroll cooldowns).
 * Allows deterministic virtual-clock testing on the JVM without Android Looper dependencies.
 */
public interface EngineScheduler {

    /**
     * Handle returned for a scheduled task that allows cancelling it before execution.
     */
    interface Cancellable {
        void cancel();
    }

    /**
     * Returns the current monotonic uptime in milliseconds (matching {@code SystemClock.uptimeMillis()}).
     */
    long nowMs();

    /**
     * Schedules {@code task} to run once after {@code delayMs} milliseconds.
     */
    @NonNull
    Cancellable scheduleDelayed(@NonNull Runnable task, long delayMs);

    /**
     * Cancels all pending tasks scheduled through this scheduler.
     */
    void cancelAll();
}
