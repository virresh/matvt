package io.github.virresh.matvt.helper;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.Context;
import android.view.accessibility.AccessibilityManager;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.shadows.ShadowSettings;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * The two permission-ish checks the service makes on every key event, plus the detection of
 * other accessibility services that fight over the HOME key.
 */
@RunWith(RobolectricTestRunner.class)
public class AccessibilityUtilsTest {

    private static final String OWN_SERVICE_ID =
            "io.github.virresh.matvt/.services.MouseEventService";
    private static final String FIRE_TV_SETTINGS_ID =
            "com.wolf.firetvsettings/.main.services.HomeService";
    private static final String BUTTON_MAPPER_ID = "flar2.homebutton/.a.i";

    private Context context;

    @Before
    public void setUp() {
        context = ApplicationProvider.getApplicationContext();
        setEnabledServices();
    }

    // ------------------------------------------------------- our own service running

    @Test
    public void accessibilityIsDisabledWhenNoServiceIsEnabled() {
        assertTrue(AccessibilityUtils.isAccessibilityDisabled(context));
    }

    @Test
    public void accessibilityIsEnabledWhenOurServiceIsRunning() {
        setEnabledServices(OWN_SERVICE_ID);

        assertFalse(AccessibilityUtils.isAccessibilityDisabled(context));
    }

    @Test
    public void anotherAppsServiceDoesNotCountAsOurs() {
        setEnabledServices(FIRE_TV_SETTINGS_ID, BUTTON_MAPPER_ID);

        assertTrue(AccessibilityUtils.isAccessibilityDisabled(context));
    }

    @Test
    public void ourServiceIsFoundAmongstOthers() {
        setEnabledServices(BUTTON_MAPPER_ID, OWN_SERVICE_ID, FIRE_TV_SETTINGS_ID);

        assertFalse(AccessibilityUtils.isAccessibilityDisabled(context));
    }

    // ------------------------------------------------------------- competing services

    @Test
    public void noCompetingServiceByDefault() {
        assertFalse(AccessibilityUtils.isAnotherServiceInstalled(context));
    }

    @Test
    public void fireTvSettingsIsRecognisedAsCompeting() {
        setEnabledServices(FIRE_TV_SETTINGS_ID);

        assertTrue(AccessibilityUtils.isAnotherServiceInstalled(context));
    }

    @Test
    public void buttonMapperIsRecognisedAsCompeting() {
        setEnabledServices(BUTTON_MAPPER_ID);

        assertTrue(AccessibilityUtils.isAnotherServiceInstalled(context));
    }

    @Test
    public void ourOwnServiceIsNotCompeting() {
        setEnabledServices(OWN_SERVICE_ID);

        assertFalse(AccessibilityUtils.isAnotherServiceInstalled(context));
    }

    @Test
    public void anUnrelatedServiceIsNotCompeting() {
        setEnabledServices("com.example.reader/.SpeechService");

        assertFalse(AccessibilityUtils.isAnotherServiceInstalled(context));
    }

    // -------------------------------------------------------------- exact id matching

    @Test
    public void serviceIdsMatchExactlyAndNotByPrefix() {
        setEnabledServices(OWN_SERVICE_ID + "2");

        assertTrue("a near-miss id must not be taken for ours",
                AccessibilityUtils.isAccessibilityDisabled(context));
    }

    @Test
    public void aServiceWithNoIdIsSkipped() {
        AccessibilityServiceInfo nameless = mock(AccessibilityServiceInfo.class);
        when(nameless.getId()).thenReturn(null);
        Shadows.shadowOf((AccessibilityManager) context.getSystemService(Context.ACCESSIBILITY_SERVICE))
                .setEnabledAccessibilityServiceList(Collections.singletonList(nameless));

        assertTrue(AccessibilityUtils.isAccessibilityDisabled(context));
        assertFalse(AccessibilityUtils.isAnotherServiceInstalled(context));
    }

    // -------------------------------------------------------------- overlay permission

    @Test
    @org.robolectric.annotation.Config(sdk = android.os.Build.VERSION_CODES.N_MR1)
    public void onPreOreoOverlayIsReportedDisabledWhenThePermissionIsMissing() {
        assertTrue(AccessibilityUtils.isOverlayPermissionRequired());
        ShadowSettings.setCanDrawOverlays(false);

        assertTrue(AccessibilityUtils.isOverlayDisabled(context));
    }

    @Test
    @org.robolectric.annotation.Config(sdk = android.os.Build.VERSION_CODES.N_MR1)
    public void onPreOreoOverlayIsReportedEnabledWhenThePermissionIsGranted() {
        ShadowSettings.setCanDrawOverlays(true);

        assertFalse(AccessibilityUtils.isOverlayDisabled(context));
    }

    @Test
    public void onOreoAndAboveAccessibilityOverlayDoesNotRequireSystemAlertWindow() {
        assertFalse(AccessibilityUtils.isOverlayPermissionRequired());
        ShadowSettings.setCanDrawOverlays(false);

        assertFalse("TYPE_ACCESSIBILITY_OVERLAY works without SYSTEM_ALERT_WINDOW on API 26+",
                AccessibilityUtils.isOverlayDisabled(context));
    }

    // ------------------------------------------------------------------------ helpers

    private void setEnabledServices(String... serviceIds) {
        List<AccessibilityServiceInfo> infos = Arrays.stream(serviceIds)
                .map(id -> {
                    AccessibilityServiceInfo info = mock(AccessibilityServiceInfo.class);
                    when(info.getId()).thenReturn(id);
                    return info;
                })
                .collect(java.util.stream.Collectors.toList());
        Shadows.shadowOf((AccessibilityManager) context.getSystemService(Context.ACCESSIBILITY_SERVICE))
                .setEnabledAccessibilityServiceList(infos);
    }
}
