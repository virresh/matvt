package io.github.virresh.matvt.engine.shizuku;

import android.content.Context;

import androidx.annotation.NonNull;

/**
 * Abstraction over the Shizuku privileged input backend so {@code ShizukuMouseEngine}
 * can be unit-tested cleanly on the JVM without a live Shizuku binder.
 */
public interface ShizukuInputClient {

    /**
     * Begins binding to Shizuku (and listens for Shizuku binder availability).
     */
    void bind(@NonNull Context context);

    /**
     * @return true if Shizuku is running, permission is granted, and the UserService is connected.
     */
    boolean isReady();

    /**
     * Dispatches a tap at {@code (x, y)} asynchronously.
     *
     * @return true if queued for dispatch via Shizuku, false if Shizuku is unavailable.
     */
    boolean tap(int x, int y);

    /**
     * Dispatches a swipe from {@code (x1, y1)} to {@code (x2, y2)} over {@code durationMs}.
     *
     * @return true if queued for dispatch via Shizuku, false if Shizuku is unavailable.
     */
    boolean swipe(int x1, int y1, int x2, int y2, long durationMs);

    /**
     * Unbinds the UserService and releases listeners and worker threads.
     */
    void unbind();
}
