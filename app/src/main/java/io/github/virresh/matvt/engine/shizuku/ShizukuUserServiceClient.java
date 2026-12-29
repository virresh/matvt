package io.github.virresh.matvt.engine.shizuku;

import android.content.ComponentName;
import android.content.Context;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.RemoteException;
import android.util.Log;

import androidx.annotation.NonNull;

import io.github.virresh.matvt.BuildConfig;
import rikka.shizuku.Shizuku;

/**
 * Default {@link ShizukuInputClient} backed by Shizuku's {@code UserService} API.
 * Handles missing Shizuku installations, late binder startup, permission checks, and
 * background IPC dispatch safely without ever crashing the AccessibilityService.
 */
public class ShizukuUserServiceClient implements ShizukuInputClient {

    private static final String LOG_TAG = "MATVT_SHIZUKU_CLIENT";
    public static final int SHIZUKU_PERMISSION_REQUEST_CODE = 703;

    private volatile IShizukuInputService remoteService;
    private volatile boolean bound = false;
    private volatile boolean binding = false;

    private Context appContext;
    private HandlerThread workerThread;
    private Handler workerHandler;
    private Shizuku.UserServiceArgs userServiceArgs;

    private final Shizuku.OnBinderReceivedListener binderReceivedListener = () -> {
        Log.i(LOG_TAG, "Shizuku binder received; attempting to bind input UserService");
        tryBindUserService();
    };

    private final Shizuku.OnBinderDeadListener binderDeadListener = () -> {
        Log.w(LOG_TAG, "Shizuku binder died; clearing remote input service");
        remoteService = null;
        binding = false;
    };

    private final Shizuku.OnRequestPermissionResultListener permissionResultListener =
            (requestCode, grantResult) -> {
                if (grantResult == PackageManager.PERMISSION_GRANTED) {
                    tryBindUserService();
                }
            };

    private final ServiceConnection serviceConnection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder binder) {
            binding = false;
            if (binder != null && binder.pingBinder()) {
                remoteService = IShizukuInputService.Stub.asInterface(binder);
                Log.i(LOG_TAG, "Connected to ShizukuInputUserService");
            }
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            binding = false;
            remoteService = null;
            Log.i(LOG_TAG, "Disconnected from ShizukuInputUserService");
        }
    };

    @Override
    public void bind(@NonNull Context context) {
        if (bound) {
            return;
        }
        appContext = context.getApplicationContext() != null
                ? context.getApplicationContext()
                : context;

        workerThread = new HandlerThread("ShizukuInputThread");
        workerThread.start();
        workerHandler = new Handler(workerThread.getLooper());

        userServiceArgs = new Shizuku.UserServiceArgs(
                new ComponentName(appContext.getPackageName(), ShizukuInputUserService.class.getName()))
                .daemon(false)
                .processNameSuffix("shizuku_input")
                .debuggable(BuildConfig.DEBUG)
                .version(BuildConfig.VERSION_CODE);

        bound = true;
        try {
            Shizuku.addBinderReceivedListenerSticky(binderReceivedListener);
            Shizuku.addBinderDeadListener(binderDeadListener);
            Shizuku.addRequestPermissionResultListener(permissionResultListener);
            tryBindUserService();
        } catch (Throwable t) {
            Log.w(LOG_TAG, "Shizuku unavailable during bind: " + t.getMessage());
        }
    }

    private void tryBindUserService() {
        if (!bound || binding || remoteService != null || userServiceArgs == null) {
            return;
        }
        try {
            if (!Shizuku.pingBinder()) {
                return;
            }
            if (Shizuku.isPreV11()) {
                Log.w(LOG_TAG, "Shizuku pre-v11 is not supported");
                return;
            }
            if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                Log.i(LOG_TAG, "Shizuku permission not yet granted");
                return;
            }
            binding = true;
            Shizuku.bindUserService(userServiceArgs, serviceConnection);
        } catch (Throwable t) {
            binding = false;
            Log.w(LOG_TAG, "Could not bind Shizuku UserService: " + t.getMessage());
        }
    }

    @Override
    public boolean isReady() {
        IShizukuInputService svc = remoteService;
        return bound && svc != null && workerHandler != null && svc.asBinder().pingBinder();
    }

    @Override
    public boolean tap(int x, int y) {
        if (!isReady()) {
            tryBindUserService();
            return false;
        }
        workerHandler.post(() -> {
            IShizukuInputService svc = remoteService;
            if (svc == null) {
                return;
            }
            try {
                svc.tap(x, y);
            } catch (RemoteException e) {
                Log.e(LOG_TAG, "Shizuku tap IPC failed", e);
                remoteService = null;
            }
        });
        return true;
    }

    @Override
    public boolean swipe(int x1, int y1, int x2, int y2, long durationMs) {
        if (!isReady()) {
            tryBindUserService();
            return false;
        }
        workerHandler.post(() -> {
            IShizukuInputService svc = remoteService;
            if (svc == null) {
                return;
            }
            try {
                svc.swipe(x1, y1, x2, y2, durationMs);
            } catch (RemoteException e) {
                Log.e(LOG_TAG, "Shizuku swipe IPC failed", e);
                remoteService = null;
            }
        });
        return true;
    }

    @Override
    public void unbind() {
        bound = false;
        binding = false;
        remoteService = null;
        try {
            Shizuku.removeBinderReceivedListener(binderReceivedListener);
            Shizuku.removeBinderDeadListener(binderDeadListener);
            Shizuku.removeRequestPermissionResultListener(permissionResultListener);
            if (userServiceArgs != null && Shizuku.pingBinder()) {
                Shizuku.unbindUserService(userServiceArgs, serviceConnection, true);
            }
        } catch (Throwable t) {
            Log.w(LOG_TAG, "Ignoring Shizuku unbind cleanup error: " + t.getMessage());
        }
        userServiceArgs = null;
        if (workerHandler != null) {
            workerHandler.removeCallbacksAndMessages(null);
            workerHandler = null;
        }
        if (workerThread != null) {
            workerThread.quitSafely();
            workerThread = null;
        }
    }

    public static final String SHIZUKU_MANAGER_PACKAGE = "moe.shizuku.privileged.api";

    /**
     * Returns true if Shizuku (or a compatible Sui provider) is available on this device.
     */
    public static boolean isShizukuInstalled(@NonNull Context context) {
        if (isShizukuRunning()) {
            return true;
        }
        try {
            PackageManager pm = context.getPackageManager();
            if (pm == null) {
                return false;
            }
            pm.getPackageInfo(SHIZUKU_MANAGER_PACKAGE, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean isShizukuRunning() {
        try {
            return Shizuku.pingBinder() && !Shizuku.isPreV11();
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean hasShizukuPermission() {
        try {
            return isShizukuRunning()
                    && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * Checks if Shizuku is running and prompts for permission if not yet granted.
     * Safe to call from {@code GuiActivity} when the user selects the Shizuku engine.
     *
     * @return true if Shizuku is already running and permitted, false otherwise.
     */
    public static boolean ensurePermissionIfAvailable() {
        try {
            if (!isShizukuRunning()) {
                return false;
            }
            if (hasShizukuPermission()) {
                return true;
            }
            Shizuku.requestPermission(SHIZUKU_PERMISSION_REQUEST_CODE);
            return false;
        } catch (Throwable t) {
            Log.i(LOG_TAG, "Shizuku not available on this device: " + t.getMessage());
            return false;
        }
    }
}
