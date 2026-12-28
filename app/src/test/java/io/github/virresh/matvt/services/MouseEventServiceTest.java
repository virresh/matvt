package io.github.virresh.matvt.services;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityManager;

import androidx.localbroadcastmanager.content.LocalBroadcastManager;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ServiceController;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowSettings;
import org.robolectric.shadows.ShadowWindowManagerImpl;
import org.robolectric.util.ReflectionHelpers;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import io.github.virresh.matvt.engine.impl.GestureDispatchMouseEngine;
import io.github.virresh.matvt.engine.impl.HybridMouseEngine;
import io.github.virresh.matvt.engine.impl.MouseEmulationEngine;
import io.github.virresh.matvt.engine.impl.ShellInputDispatchMouseEngine;
import io.github.virresh.matvt.helper.AppPreferences;
import io.github.virresh.matvt.helper.KeyDetection;
import io.github.virresh.matvt.view.OverlayView;

/**
 * The accessibility service: which engine it builds, what it does with key events before the
 * engine sees them, and that connecting and unbinding do not leak the overlay window.
 */
@RunWith(RobolectricTestRunner.class)
public class MouseEventServiceTest {

    private ServiceController<MouseEventService> controller;
    private MouseEventService service;
    private AppPreferences appPreferences;

    @Before
    public void setUp() {
        ShadowSettings.setCanDrawOverlays(true);
        setEnabledServices();
        appPreferences = new AppPreferences(
                androidx.test.core.app.ApplicationProvider.getApplicationContext());
        appPreferences.setHideToastsOptionEnabled(true);
        appPreferences.setEngineType("gesture");
        controller = Robolectric.buildService(MouseEventService.class).create();
        service = controller.get();
    }

    // ------------------------------------------------------------- engine selection

    @Test
    public void theGestureEngineIsTheDefault() {
        service.onServiceConnected();

        assertTrue(engine() instanceof GestureDispatchMouseEngine);
    }

    @Test
    public void theShellEngineIsBuiltWhenSelected() {
        appPreferences.setEngineType("shell");

        service.onServiceConnected();

        assertTrue(engine() instanceof ShellInputDispatchMouseEngine);
    }

    @Test
    public void theHybridEngineIsBuiltWhenSelected() {
        appPreferences.setEngineType("hybrid");

        service.onServiceConnected();

        assertTrue(engine() instanceof HybridMouseEngine);
    }

    @Test
    public void theShizukuEngineIsBuiltWhenSelected() {
        appPreferences.setEngineType("shizuku");

        service.onServiceConnected();

        assertTrue(engine() instanceof io.github.virresh.matvt.engine.impl.ShizukuMouseEngine);
    }

    @Test
    public void anUnknownEngineTypeFallsBackToGestures() {
        appPreferences.setEngineType("something-from-the-future");

        service.onServiceConnected();

        assertTrue(engine() instanceof GestureDispatchMouseEngine);
    }

    @Test
    @org.robolectric.annotation.Config(sdk = android.os.Build.VERSION_CODES.N_MR1)
    public void noEngineIsBuiltWithoutTheOverlayPermission() {
        ShadowSettings.setCanDrawOverlays(false);

        service.onServiceConnected();

        assertNull("on Android 7.x nothing can be drawn without SYSTEM_ALERT_WINDOW", engine());
    }

    @Test
    public void onOreoAndAboveEngineStartsWithoutSystemAlertWindowPermission() {
        ShadowSettings.setCanDrawOverlays(false);

        service.onServiceConnected();

        assertNotNull("TYPE_ACCESSIBILITY_OVERLAY does not require SYSTEM_ALERT_WINDOW on API 26+", engine());
        assertEquals(1, attachedOverlays().size());
    }

    @Test
    public void theServiceExposesItselfOnceConnected() {
        service.onServiceConnected();

        assertSame(service, MouseEventService.getInstance());
    }

    // ------------------------------------------------------------ overlay lifecycle

    @Test
    public void connectingAttachesExactlyOneOverlay() {
        service.onServiceConnected();

        assertEquals(1, attachedOverlays().size());
    }

    @Test
    public void reconnectingDoesNotStackOverlays() {
        service.onServiceConnected();
        service.onServiceConnected();
        service.onServiceConnected();

        assertEquals("each init must tear the previous overlay down first",
                1, attachedOverlays().size());
    }

    @Test
    public void unbindingRemovesTheOverlay() {
        service.onServiceConnected();

        service.onUnbind(new Intent());

        assertTrue(attachedOverlays().isEmpty());
    }

    @Test
    public void unbindingDestroysTheEngine() {
        service.onServiceConnected();
        assertNotNull(engine());

        service.onUnbind(new Intent());

        assertNull(engine());
    }

    @Test
    public void unbindingClearsTheStaticInstance() {
        service.onServiceConnected();

        service.onUnbind(new Intent());

        assertNull(MouseEventService.getInstance());
    }

    @Test
    public void unbindingWithoutConnectingIsSafe() {
        service.onUnbind(new Intent());

        assertNull(engine());
    }

    @Test
    public void reconnectingAfterUnbindingWorks() {
        service.onServiceConnected();
        service.onUnbind(new Intent());

        service.onServiceConnected();

        assertNotNull(engine());
        assertEquals(1, attachedOverlays().size());
    }

    // ------------------------------------------------------------- key event routing

    @Test
    public void keyEventsAreHandedToTheEngine() {
        service.onServiceConnected();

        assertTrue("the engine consumes the mode switch",
                service.onKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_INFO)));
    }

    @Test
    @org.robolectric.annotation.Config(sdk = android.os.Build.VERSION_CODES.N_MR1)
    public void keyEventsPassThroughWhenNoEngineExists() {
        // The engine can be absent because the overlay permission is missing on Android 7.x or
        // because the service was torn down; either way the remote must keep working.
        ShadowSettings.setCanDrawOverlays(false);
        service.onServiceConnected();

        assertFalse(service.onKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_UP)));
    }

    @Test
    @org.robolectric.annotation.Config(sdk = android.os.Build.VERSION_CODES.N_MR1)
    public void theEngineIsBuiltWhenTheOverlayPermissionArrivesLate() {
        // On Android 7.x, enabling accessibility before granting "draw over other apps" skips
        // init(); the mouse must come up once the permission arrives.
        ShadowSettings.setCanDrawOverlays(false);
        service.onServiceConnected();
        assertNull(engine());

        ShadowSettings.setCanDrawOverlays(true);
        service.onKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_UP));

        assertNotNull("the mouse must not stay dead until accessibility is toggled", engine());
        assertEquals(1, attachedOverlays().size());
    }

    @Test
    @org.robolectric.annotation.Config(sdk = android.os.Build.VERSION_CODES.N_MR1)
    public void theKeyThatBuiltTheEngineIsHandledByIt() {
        ShadowSettings.setCanDrawOverlays(false);
        service.onServiceConnected();
        ShadowSettings.setCanDrawOverlays(true);

        assertTrue("the event that triggered the build is still worth handling",
                service.onKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_INFO)));
    }

    @Test
    @org.robolectric.annotation.Config(sdk = android.os.Build.VERSION_CODES.N_MR1)
    public void lateInitialisationHappensOnceNotOnEveryKey() {
        ShadowSettings.setCanDrawOverlays(false);
        service.onServiceConnected();
        ShadowSettings.setCanDrawOverlays(true);

        service.onKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_UP));
        service.onKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_DOWN));
        service.onKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_LEFT));

        assertEquals("an engine already built must not be rebuilt per keypress",
                1, attachedOverlays().size());
    }

    @Test
    public void keyEventsBeforeTheServiceConnectsDoNotBuildAnEngine() {
        // onKeyEvent cannot really arrive first, but init() reads preferences that only exist
        // after onServiceConnected, so the late-init path has to check before it runs.
        assertFalse(service.onKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_UP)));
        assertNull(engine());
    }

    @Test
    public void keyEventsPassThroughAfterUnbinding() {
        service.onServiceConnected();
        service.onUnbind(new Intent());

        assertFalse(service.onKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_UP)));
    }

    @Test
    public void everyKeyEventIsBroadcastForTheDetectScreen() {
        service.onServiceConnected();
        AtomicReference<Intent> received = new AtomicReference<>();
        LocalBroadcastManager.getInstance(service).registerReceiver(new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                received.set(intent);
            }
        }, new IntentFilter(KeyDetection.ACTION_KEY_EVENT));

        service.onKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_PROG_RED));
        deliverBroadcasts();

        assertNotNull("the DETECT button relies on this broadcast", received.get());
        assertEquals(KeyEvent.ACTION_DOWN,
                received.get().getIntExtra(KeyDetection.EXTRA_KEY_ACTION, -1));
    }

    @Test
    public void theBroadcastCarriesTheKeyEventItself() {
        service.onServiceConnected();
        AtomicReference<KeyEvent> received = new AtomicReference<>();
        LocalBroadcastManager.getInstance(service).registerReceiver(new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                received.set(intent.getParcelableExtra(KeyDetection.EXTRA_KEY_EVENT));
            }
        }, new IntentFilter(KeyDetection.ACTION_KEY_EVENT));

        service.onKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_PROG_BLUE));
        deliverBroadcasts();

        assertNotNull(received.get());
        assertEquals(KeyEvent.KEYCODE_PROG_BLUE, received.get().getKeyCode());
    }

    @Test
    @org.robolectric.annotation.Config(sdk = android.os.Build.VERSION_CODES.N_MR1)
    public void keysAreStillBroadcastWithoutAnEngine() {
        ShadowSettings.setCanDrawOverlays(false);
        service.onServiceConnected();
        AtomicReference<Intent> received = new AtomicReference<>();
        LocalBroadcastManager.getInstance(service).registerReceiver(new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                received.set(intent);
            }
        }, new IntentFilter(KeyDetection.ACTION_KEY_EVENT));

        service.onKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_PROG_RED));
        deliverBroadcasts();

        assertNotNull("key detection must work before the overlay is granted", received.get());
    }

    // ------------------------------------------------------- the competing HOME hack

    @Test
    public void theHomeKeyIsSwallowedWhenAnotherServiceIsInstalled() {
        setEnabledServices("com.wolf.firetvsettings/.main.services.HomeService");
        service.onServiceConnected();

        assertTrue("the other service handles HOME; ours must not let it through twice",
                service.onKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_HOME)));
    }

    @Test
    public void theHomeKeyPassesThroughNormally() {
        service.onServiceConnected();

        assertFalse(service.onKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_HOME)));
    }

    @Test
    @org.robolectric.annotation.Config(sdk = android.os.Build.VERSION_CODES.N_MR1)
    public void keyEventsPassThroughWhenTheOverlayPermissionIsRevoked() {
        service.onServiceConnected();
        assertNotNull(engine());

        // On Android 7.x the user can revoke "draw over other apps" while the service is running.
        ShadowSettings.setCanDrawOverlays(false);

        assertFalse(service.onKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_UP)));
    }

    // ----------------------------------------------------------------- preferences

    @Test
    public void updatingPreferencesWithoutAnEngineIsSafe() {
        service.updatePreferences();
    }

    @Test
    public void updatingPreferencesReachesTheEngine() {
        service.onServiceConnected();
        appPreferences.setScrollSpeed(11);

        service.updatePreferences();

        int scrollSpeed = ReflectionHelpers.getField(engine(), "scrollSpeed");
        assertEquals(11, scrollSpeed);
    }

    @Test
    public void updatingEnginePreferenceHotSwapsEngineWithoutStackingOverlays() {
        service.onServiceConnected();
        assertTrue(engine() instanceof GestureDispatchMouseEngine);

        appPreferences.setEngineType("hybrid");
        service.updatePreferences();

        assertTrue(engine() instanceof HybridMouseEngine);
        assertEquals(1, attachedOverlays().size());
    }

    @Test
    public void theServiceInfoGainsInteractiveWindowRetrieval() {
        service.onServiceConnected();

        AccessibilityServiceInfo info = service.getServiceInfo();
        if (info != null) {
            assertTrue((info.flags & AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS) != 0);
        }
    }

    // ---------------------------------------------------------------------- helpers

    private MouseEmulationEngine engine() {
        return ReflectionHelpers.getField(service, "mEngine");
    }

    /** LocalBroadcastManager hands delivery to the main looper, which is paused in tests. */
    private static void deliverBroadcasts() {
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
    }

    private List<View> attachedOverlays() {
        WindowManager wm = (WindowManager) service.getSystemService(Context.WINDOW_SERVICE);
        ShadowWindowManagerImpl shadowWm = Shadow.extract(wm);
        List<View> views = new ArrayList<>(shadowWm.getViews());
        views.removeIf(view -> !(view instanceof OverlayView));
        return views;
    }

    private void setEnabledServices(String... serviceIds) {
        AccessibilityManager am = (AccessibilityManager) androidx.test.core.app.ApplicationProvider
                .getApplicationContext().getSystemService(Context.ACCESSIBILITY_SERVICE);
        if (serviceIds.length == 0) {
            Shadows.shadowOf(am).setEnabledAccessibilityServiceList(Collections.emptyList());
            return;
        }
        AccessibilityServiceInfo info = mock(AccessibilityServiceInfo.class);
        when(info.getId()).thenReturn(serviceIds[0]);
        Shadows.shadowOf(am).setEnabledAccessibilityServiceList(Collections.singletonList(info));
    }
}
