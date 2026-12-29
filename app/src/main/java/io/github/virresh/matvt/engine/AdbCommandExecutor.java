package io.github.virresh.matvt.engine;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Abstraction for executing Android {@code input} shell commands (for example via local ADB).
 * Shared by ADB-backed engines and mockable in unit tests without opening real sockets.
 */
public interface AdbCommandExecutor {

    interface OutputCallback {
        void onOutput(@NonNull String output);
    }

    /**
     * Initializes any background threads and key material needed to send commands.
     *
     * @return true if the executor is ready to dispatch commands on this device.
     */
    boolean init(@NonNull Context context);

    /**
     * @return true if this executor has been initialized and is ready to dispatch commands.
     */
    boolean isAvailable();

    /**
     * Sends a shell {@code input} subcommand asynchronously (e.g. {@code "tap 100 200"}).
     *
     * @param inputSubCommand arguments passed after {@code shell:input }.
     * @param outputCallback  optional callback invoked if the command produces non-empty output.
     * @return true if the command was queued for execution, false if executor is unavailable.
     */
    boolean sendInputCommand(@NonNull String inputSubCommand, @Nullable OutputCallback outputCallback);

    /**
     * Releases any background threads or resources held by this executor.
     */
    void destroy();
}
