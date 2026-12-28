package io.github.virresh.matvt.engine.shizuku;

/**
 * AIDL contract for the privileged Shizuku UserService that dispatches touch/swipe input
 * as the ADB shell (or root) UID on Android 11-16+ without requiring plaintext TCP ADB.
 */
interface IShizukuInputService {
    // Official Shizuku UserService destroy transaction code
    void destroy() = 16777114;

    boolean tap(int x, int y) = 1;

    boolean swipe(int x1, int y1, int x2, int y2, long durationMs) = 2;
}
