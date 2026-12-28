package io.github.virresh.matvt.engine;

import androidx.annotation.NonNull;

/**
 * Scheduling abstraction used by mouse engines for delayed and repeating tasks
 * (cursor movement ticks, auto-hide timeout, long-press detection, scroll cooldowns).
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
     * Schedules {@code task} to run once after {@code delayMs} milliseconds.
     */
    @NonNull
    Cancellable scheduleDelayed(@NonNull Runnable task, long delayMs);

    /**
     * Cancels all pending tasks scheduled through this scheduler.
     */
    void cancelAll();
}
