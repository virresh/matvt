package io.github.virresh.matvt.services;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.Intent;
import android.provider.Settings;
import android.util.Log;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;

import androidx.localbroadcastmanager.content.LocalBroadcastManager;

import io.github.virresh.matvt.BuildConfig;
import io.github.virresh.matvt.engine.MouseEngineRegistry;
import io.github.virresh.matvt.engine.impl.MouseEmulationEngine;
import io.github.virresh.matvt.helper.AccessibilityUtils;
import io.github.virresh.matvt.helper.AppPreferences;
import io.github.virresh.matvt.helper.KeyDetection;
import io.github.virresh.matvt.view.MouseCursorView;
import io.github.virresh.matvt.view.OverlayView;

public class MouseEventService extends AccessibilityService {

    private static final String TAG_NAME = "MATVT_SERVICE";

    private static MouseEventService selfReference;

    private MouseEmulationEngine mEngine;
    private OverlayView mOverlayView;
    private MouseCursorView mMouseCursorView;
    private String currentEngineId;
    private AppPreferences appPreferences;
    private LocalBroadcastManager broadcastManager;
    private boolean serviceConnected = false;

    public static MouseEventService getInstance() {
        // This is heavily tied to IBinder lifecycle, but cleanup and management is manual because
        // of this being an accessibility service.
        // Remember to update the reference when service is unbound.
        if (selfReference == null) {
            Log.i(TAG_NAME, "Mouse service is not connected. Please check anything interfering with background accessibility services.");
        }
        return selfReference;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent accessibilityEvent) {}

    @Override
    protected boolean onKeyEvent(KeyEvent event) {
        super.onKeyEvent(event);

        if (broadcastManager != null) {
            Intent intent = new Intent(KeyDetection.ACTION_KEY_EVENT);
            intent.putExtra(KeyDetection.EXTRA_KEY_EVENT, event);
            intent.putExtra(KeyDetection.EXTRA_KEY_ACTION, event.getAction());
            broadcastManager.sendBroadcast(intent);
        }

        if (KeyDetection.isActive()) {
            return false;
        }

        Log.i(TAG_NAME, "MATVT Received Key => " + event.getKeyCode()
                + ", Action => " + event.getAction()
                + ", Repetition value => " + event.getRepeatCount()
                + ", Scan code => " + event.getScanCode());

        if (AccessibilityUtils.isAnotherServiceInstalled(this)
                && event.getKeyCode() == KeyEvent.KEYCODE_HOME) {
            return true;
        }
        if (AccessibilityUtils.isOverlayDisabled(this)) {
            return false;
        }
        if (mEngine == null) {
            // The overlay permission is granted now but was not when the service connected, so
            // init never ran. Build the engine lazily instead of staying dead until accessibility
            // is toggled off and back on.
            safeInitEngine();
        }
        if (mEngine == null) {
            // Engine was torn down (or could not be built). Pass the event through rather than
            // crashing, so the remote keeps working.
            return false;
        }
        return mEngine.perform(event);
    }

    @Override
    public void onInterrupt() {}

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        Log.i(TAG_NAME, "Starting service initialization sequence. App version " + BuildConfig.VERSION_NAME);
        selfReference = this;
        serviceConnected = true;
        appPreferences = new AppPreferences(this);
        broadcastManager = LocalBroadcastManager.getInstance(this);

        if (Settings.canDrawOverlays(this)) {
            safeInitEngine();
        }
    }

    /**
     * Builds the engine without letting a failure take the service down with it. An exception
     * escaping {@link #onServiceConnected()} (such as a refused overlay window) causes Android
     * to disable the entire accessibility service. Better to stay connected without a mouse so
     * key detection and the GUI keep working.
     */
    private void safeInitEngine() {
        if (!serviceConnected || appPreferences == null) {
            // Service is not connected (either pre-connect or already unbound).
            return;
        }
        try {
            initEngine();
        } catch (Exception failedToStart) {
            Log.e(TAG_NAME, "Engine initialization failed, continuing without a mouse", failedToStart);
            teardownAll();
        }
    }

    private void initEngine() {
        teardownEngineOnly();
        if (mOverlayView == null) {
            mOverlayView = new OverlayView(this);
        }
        mMouseCursorView = new MouseCursorView(this, appPreferences);

        AccessibilityServiceInfo asi = this.getServiceInfo();
        if (asi != null) {
            asi.flags |= AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;
            this.setServiceInfo(asi);
        }

        MouseEngineRegistry registry = MouseEngineRegistry.getDefault();
        MouseEngineRegistry.EngineDescriptor descriptor = registry.resolve(appPreferences.getEngineType());
        currentEngineId = descriptor.getId();
        Log.i(TAG_NAME, "Initializing mouse engine: " + currentEngineId + " (" + descriptor.getDisplayName() + ")");

        mEngine = descriptor.create(appPreferences, mOverlayView, mMouseCursorView);
        mEngine.init(this);
    }

    public void updatePreferences() {
        if (appPreferences == null) {
            return;
        }
        if (AccessibilityUtils.isOverlayDisabled(this)) {
            return;
        }
        if (mEngine == null) {
            safeInitEngine();
            return;
        }

        String requestedEngineId = MouseEngineRegistry.getDefault()
                .resolve(appPreferences.getEngineType())
                .getId();

        if (!requestedEngineId.equals(currentEngineId)) {
            Log.i(TAG_NAME, "Switching mouse engine from " + currentEngineId + " to " + requestedEngineId);
            safeInitEngine();
        } else {
            mEngine.updateFromPreferences();
        }
    }

    private void teardownEngineOnly() {
        if (mEngine != null) {
            mEngine.destroy();
            mEngine = null;
        }
        if (mOverlayView != null && mMouseCursorView != null) {
            mOverlayView.removeLayer(mMouseCursorView);
        }
        mMouseCursorView = null;
        currentEngineId = null;
    }

    private void teardownAll() {
        teardownEngineOnly();
        if (mOverlayView != null) {
            mOverlayView.detach();
            mOverlayView = null;
        }
    }

    @Override
    public boolean onUnbind(Intent intent) {
        Log.i(TAG_NAME, "Service unbound. Tearing down engine and overlay.");
        serviceConnected = false;
        teardownAll();
        selfReference = null;
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        serviceConnected = false;
        teardownAll();
        selfReference = null;
        super.onDestroy();
    }
}