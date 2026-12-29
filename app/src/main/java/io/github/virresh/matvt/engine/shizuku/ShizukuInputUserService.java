package io.github.virresh.matvt.engine.shizuku;

import android.util.Log;

import androidx.annotation.Keep;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

/**
 * Privileged Shizuku {@code UserService} running in the Shizuku shell/root process.
 * Executes Android {@code input tap} and {@code input swipe} commands cleanly without
 * hidden API reflection or plaintext localhost TCP ADB sockets.
 */
@Keep
public class ShizukuInputUserService extends IShizukuInputService.Stub {

    private static final String LOG_TAG = "MATVT_SHIZUKU_SVC";
    private static final long COMMAND_TIMEOUT_MS = 2_000L;

    @Keep
    public ShizukuInputUserService() {
        // Required public no-arg constructor for Shizuku UserService instantiation
    }

    @Override
    public void destroy() {
        System.exit(0);
    }

    @Override
    public boolean tap(int x, int y) {
        return runInputCommand("input", "tap", String.valueOf(x), String.valueOf(y));
    }

    @Override
    public boolean swipe(int x1, int y1, int x2, int y2, long durationMs) {
        long safeDuration = Math.max(1L, durationMs);
        return runInputCommand(
                "input",
                "swipe",
                String.valueOf(x1),
                String.valueOf(y1),
                String.valueOf(x2),
                String.valueOf(y2),
                String.valueOf(safeDuration)
        );
    }

    private boolean runInputCommand(String... command) {
        Process process = null;
        try {
            process = new ProcessBuilder(command)
                    .redirectErrorStream(true)
                    .start();
            process.getOutputStream().close();
            process.getInputStream().close();
            boolean finished = process.waitFor(COMMAND_TIMEOUT_MS, TimeUnit.MILLISECONDS);
            if (!finished) {
                process.destroyForcibly();
                Log.w(LOG_TAG, "Shizuku input command timed out");
                return false;
            }
            return process.exitValue() == 0;
        } catch (IOException e) {
            Log.e(LOG_TAG, "Failed to run Shizuku input command", e);
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } finally {
            if (process != null) {
                process.destroy();
            }
        }
    }
}
