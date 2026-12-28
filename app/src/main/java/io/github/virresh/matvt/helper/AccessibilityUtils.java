package io.github.virresh.matvt.helper;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.Context;
import android.os.Build;
import android.provider.Settings;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityManager;

import java.util.List;

public class AccessibilityUtils {
    private static final String FIRE_TV_SETTINGS_SERVICE_ID = "com.wolf.firetvsettings/.main.services.HomeService";
    private static final String BUTTON_MAPPER_SERVICE_ID = "flar2.homebutton/.a.i";

    public static boolean isAccessibilityDisabled(Context ctx) {
        return !isAccServiceInstalled(ctx.getPackageName() + "/.services.MouseEventService", ctx);
    }

    public static boolean isAnotherServiceInstalled(Context ctx) {
        return isAccServiceInstalled(FIRE_TV_SETTINGS_SERVICE_ID, ctx) || isAccServiceInstalled(BUTTON_MAPPER_SERVICE_ID, ctx);
    }

    public static boolean isAccServiceInstalled(String serviceId, Context ctx) {
        AccessibilityManager am = (AccessibilityManager) ctx.getSystemService(Context.ACCESSIBILITY_SERVICE);
        List<AccessibilityServiceInfo> runningServices = null;
        if (am != null) {
            runningServices = am.getEnabledAccessibilityServiceList(AccessibilityEvent.TYPES_ALL_MASK);
        }
        if (runningServices != null) {
            for (AccessibilityServiceInfo service : runningServices) {
                if (serviceId.equals(service.getId())) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * On Android 8.0+ (API 26+), {@code OverlayView} uses {@code TYPE_ACCESSIBILITY_OVERLAY},
     * which belongs to the AccessibilityService window token and does not require the separate
     * {@code SYSTEM_ALERT_WINDOW} ("Display over other apps") permission. Only Android 7.x
     * (API 24-25, using {@code TYPE_PRIORITY_PHONE}) requires {@code SYSTEM_ALERT_WINDOW}.
     */
    public static boolean isOverlayPermissionRequired() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.O;
    }

    public static boolean isOverlayDisabled(Context ctx) {
        if (!isOverlayPermissionRequired()) {
            return false;
        }
        return !Settings.canDrawOverlays(ctx);
    }
}