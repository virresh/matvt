package io.github.virresh.matvt.engine;

import androidx.annotation.NonNull;

import java.util.Comparator;
import java.util.PriorityQueue;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Deterministic virtual-clock {@link EngineScheduler} for unit tests.
 */
public class FakeEngineScheduler implements EngineScheduler {

    private static final class ScheduledTask {
        final long executeAtMs;
        final long sequence;
        final Runnable runnable;
        boolean cancelled = false;

        ScheduledTask(long executeAtMs, long sequence, Runnable runnable) {
            this.executeAtMs = executeAtMs;
            this.sequence = sequence;
            this.runnable = runnable;
        }
    }

    private long nowMs = 1_000L;
    private final AtomicLong sequenceGenerator = new AtomicLong(0);
    private final PriorityQueue<ScheduledTask> queue = new PriorityQueue<>(
            Comparator.<ScheduledTask>comparingLong(t -> t.executeAtMs)
                    .thenComparingLong(t -> t.sequence)
    );

    @Override
    public long nowMs() {
        return nowMs;
    }

    @NonNull
    @Override
    public Cancellable scheduleDelayed(@NonNull Runnable task, long delayMs) {
        ScheduledTask scheduled = new ScheduledTask(
                nowMs + Math.max(0L, delayMs),
                sequenceGenerator.incrementAndGet(),
                task
        );
        queue.add(scheduled);
        return () -> scheduled.cancelled = true;
    }

    @Override
    public void cancelAll() {
        for (ScheduledTask task : queue) {
            task.cancelled = true;
        }
        queue.clear();
    }

    /**
     * Advances virtual time by {@code deltaMs} and executes all tasks due up to the new time.
     */
    public void advanceBy(long deltaMs) {
        long targetTime = nowMs + Math.max(0L, deltaMs);
        while (!queue.isEmpty()) {
            ScheduledTask next = queue.peek();
            if (next.cancelled) {
                queue.poll();
                continue;
            }
            if (next.executeAtMs > targetTime) {
                break;
            }
            queue.poll();
            nowMs = next.executeAtMs;
            next.runnable.run();
        }
        nowMs = targetTime;
    }

    /**
     * Executes tasks scheduled for the current virtual timestamp (delay == 0).
     */
    public void runDueTasks() {
        advanceBy(0L);
    }

    public int pendingCount() {
        int count = 0;
        for (ScheduledTask task : queue) {
            if (!task.cancelled) {
                count++;
            }
        }
        return count;
    }
}
