package io.github.virresh.matvt.engine;

import android.content.Context;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.tananaev.adblib.AdbConnection;
import com.tananaev.adblib.AdbCrypto;
import com.tananaev.adblib.AdbStream;

import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.Socket;
import java.security.NoSuchAlgorithmException;
import java.util.stream.Collectors;

import io.github.virresh.matvt.helper.AdbKeyManager;
import io.github.virresh.matvt.helper.AdbPortResolver;

/**
 * {@link AdbCommandExecutor} that dispatches {@code shell:input ...} commands to the local
 * ADB daemon using {@code adblib}.
 *
 * <p>On Android 11+, "Wireless debugging" binds {@code adbd} to a dynamic port advertised via
 * mDNS/NSD. {@link AdbPortResolver} discovers that port automatically while falling back to
 * {@link AdbPortResolver#DEFAULT_PORT} (5555) on older devices.
 */
public class LocalAdbCommandExecutor implements AdbCommandExecutor {
    private static final String LOG_TAG = "MATVT_ADB_EXECUTOR";
    private static final String DEFAULT_HOST = "localhost";

    private final String host;
    private final boolean enablePortDiscovery;
    private volatile int port;

    private HandlerThread adbThread;
    private Handler adbHandler;
    private AdbCrypto adbCrypto;
    private AdbPortResolver adbPortResolver;
    private volatile boolean initialized = false;

    public LocalAdbCommandExecutor() {
        this(DEFAULT_HOST, AdbPortResolver.DEFAULT_PORT, true);
    }

    public LocalAdbCommandExecutor(@NonNull String host, int port) {
        this(host, port, false);
    }

    private LocalAdbCommandExecutor(@NonNull String host, int port, boolean enablePortDiscovery) {
        this.host = host;
        this.port = port;
        this.enablePortDiscovery = enablePortDiscovery;
    }

    public int getPort() {
        return port;
    }

    @Override
    public boolean init(@NonNull Context context) {
        if (initialized) {
            return true;
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            Log.e(LOG_TAG, "Android O (API 26) or higher is required for local ADB input");
            return false;
        }
        try {
            Context appContext = context.getApplicationContext() != null
                    ? context.getApplicationContext()
                    : context;
            adbCrypto = AdbKeyManager.getAdbCryptoKey(appContext);
            if (adbCrypto == null) {
                Log.e(LOG_TAG, "Failed to initialize ADB crypto key pair");
                return false;
            }
            adbThread = new HandlerThread("LocalAdbThread");
            adbThread.start();
            adbHandler = new Handler(adbThread.getLooper());
            if (enablePortDiscovery) {
                adbPortResolver = new AdbPortResolver(appContext);
                adbPortResolver.startDiscovery(resolvedPort -> this.port = resolvedPort);
            }
            initialized = true;
            return true;
        } catch (NoSuchAlgorithmException e) {
            Log.e(LOG_TAG, "ADB algorithm not available. Regenerate ADB keys.", e);
            return false;
        }
    }

    @Override
    public boolean isAvailable() {
        return initialized && adbHandler != null && adbCrypto != null;
    }

    @Override
    public boolean sendInputCommand(@NonNull String inputSubCommand, @Nullable OutputCallback outputCallback) {
        if (!isAvailable()) {
            Log.w(LOG_TAG, "ADB executor not initialized; dropping command: " + inputSubCommand);
            return false;
        }
        final AdbCrypto crypto = this.adbCrypto;
        adbHandler.post(() -> executeCommand(inputSubCommand, crypto, outputCallback));
        return true;
    }

    private void executeCommand(@NonNull String inputSubCommand,
                                @NonNull AdbCrypto crypto,
                                @Nullable OutputCallback outputCallback) {
        Socket socket = null;
        AdbConnection adbConnection = null;
        AdbStream stream = null;
        try {
            socket = new Socket(host, port);
            adbConnection = AdbConnection.create(socket, crypto);
            adbConnection.connect();
            stream = adbConnection.open("shell:input " + inputSubCommand);

            byte[] responseBytes = stream.read();
            if (responseBytes != null && responseBytes.length > 0) {
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(new BufferedInputStream(new ByteArrayInputStream(responseBytes))))) {
                    String output = reader.lines().collect(Collectors.joining("\n")).trim();
                    if (!output.isEmpty()) {
                        Log.i(LOG_TAG, "ADB Output --> " + output);
                        if (outputCallback != null) {
                            outputCallback.onOutput(output);
                        }
                    }
                }
            }
            Log.i(LOG_TAG, "Sent ADB command successfully: " + inputSubCommand);
        } catch (IOException e) {
            Log.e(LOG_TAG, "Could not communicate over ADB socket (port " + port + "): " + inputSubCommand, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            Log.e(LOG_TAG, "ADB connection interrupted: " + inputSubCommand, e);
        } catch (Exception e) {
            Log.e(LOG_TAG, "Unexpected ADB error for command: " + inputSubCommand, e);
        } finally {
            closeQuietly(stream);
            closeQuietly(adbConnection);
            closeQuietly(socket);
        }
    }

    private void closeQuietly(@Nullable AdbStream stream) {
        if (stream != null) {
            try {
                stream.close();
            } catch (IOException e) {
                Log.w(LOG_TAG, "Failed to close ADB stream", e);
            }
        }
    }

    private void closeQuietly(@Nullable AdbConnection connection) {
        if (connection != null) {
            try {
                connection.close();
            } catch (IOException e) {
                Log.w(LOG_TAG, "Failed to close ADB connection", e);
            }
        }
    }

    private void closeQuietly(@Nullable Socket socket) {
        if (socket != null && !socket.isClosed()) {
            try {
                socket.close();
            } catch (IOException e) {
                Log.w(LOG_TAG, "Failed to close ADB socket", e);
            }
        }
    }

    @Override
    public void destroy() {
        initialized = false;
        if (adbPortResolver != null) {
            adbPortResolver.stopDiscovery();
            adbPortResolver = null;
        }
        if (adbHandler != null) {
            adbHandler.removeCallbacksAndMessages(null);
            adbHandler = null;
        }
        if (adbThread != null) {
            adbThread.quitSafely();
            adbThread = null;
        }
        adbCrypto = null;
    }
}
