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
import io.github.virresh.matvt.engine.impl.GestureDispatchMouseEngine;
import io.github.virresh.matvt.engine.impl.HybridMouseEngine;
import io.github.virresh.matvt.engine.impl.MouseEmulationEngine;
import io.github.virresh.matvt.engine.impl.ShellInputDispatchMouseEngine;
import io.github.virresh.matvt.helper.AccessibilityUtils;
import io.github.virresh.matvt.helper.AppPreferences;
import io.github.virresh.matvt.helper.KeyDetection;
import io.github.virresh.matvt.view.MouseCursorView;
import io.github.virresh.matvt.view.OverlayView;

public class MouseEventService extends AccessibilityService {

    private MouseEmulationEngine mEngine;
    private OverlayView mOverlayView;
    private static final String TAG_NAME = "MATVT_SERVICE";

    private static MouseEventService selfReference;
    private AppPreferences appPreferences;
    private LocalBroadcastManager broadcastManager;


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

        Log.i(TAG_NAME, "MATVT Received Key => " + event.getKeyCode() + ", Action => " + event.getAction() + ", Repetition value => " + event.getRepeatCount() + ", Scan code => " + event.getScanCode());
        if (AccessibilityUtils.isAnotherServiceInstalled(this) &&
                event.getKeyCode() == KeyEvent.KEYCODE_HOME) return true;
        if (AccessibilityUtils.isOverlayDisabled(this)) return false;
        if (mEngine == null) {
            // The overlay permission is granted now but was not when the service connected, so
            // init() never ran and there is nothing to hand this event to. Build the engine
            // here instead of staying dead until accessibility is switched off and on again.
            safeInit();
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
        appPreferences = new AppPreferences(this); // Initialize AppPreferences here
        broadcastManager = LocalBroadcastManager.getInstance(this);

        if (mEngine != null) {
            mEngine.updateFromPreferences();
        }
        if (Settings.canDrawOverlays(this)) safeInit();
    }

    /**
     * Build the engine without letting a failure take the service down with it. An exception
     * escaping onServiceConnected (a refused overlay window, say) gets the whole accessibility
     * service disabled by the system, which the user sees as the toggle switching itself back
     * off. Better to stay connected with no mouse: key detection and the GUI still work.
     */
    private void safeInit() {
        if (appPreferences == null) {
            // Not connected yet, so there is nothing to read the engine choice from.
            return;
        }
        try {
            init();
        } catch (Exception failedToStart) {
            Log.e(TAG_NAME, "Engine initialization failed, continuing without a mouse", failedToStart);
            teardownEngine();
        }
    }

    private void init() {
        teardownEngine();
        mOverlayView = new OverlayView(this);
        MouseCursorView mMouseCursorView = new MouseCursorView(this, appPreferences);
        AccessibilityServiceInfo asi = this.getServiceInfo();
        if (asi != null) {
            asi.flags |= AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;
            this.setServiceInfo(asi);
        }

        String engineType = appPreferences.getEngineType();
        Log.i(TAG_NAME, "Selected engine type: " + engineType);

        switch (engineType) {
            case "shell":
                mEngine = new ShellInputDispatchMouseEngine(appPreferences, mOverlayView, mMouseCursorView);
                break;
            case "hybrid":
                mEngine = new HybridMouseEngine(appPreferences, mOverlayView, mMouseCursorView);
                break;
            case "gesture":
            default:
                mEngine = new GestureDispatchMouseEngine(this, mOverlayView, appPreferences, mMouseCursorView);
                break;
        }
        mEngine.init(this);
    }

    public void updatePreferences() {
        if(mEngine != null) {
            mEngine.updateFromPreferences();
        }
    }

    private void teardownEngine() {
        if (mEngine != null) {
            mEngine.destroy();
            mEngine = null;
        }
        if (mOverlayView != null) {
            mOverlayView.removeFromWindow();
            mOverlayView = null;
        }
    }

    @Override
    public boolean onUnbind(Intent intent) {
        Log.i(TAG_NAME, "Service unbound. Tearing down engine and overlay.");
        teardownEngine();
        selfReference = null;
        return super.onUnbind(intent);
    }
}