package io.github.virresh.matvt.view;

import android.content.Context;
import android.graphics.PixelFormat;
import android.os.Build;
import android.util.Log;
import android.view.View;
import android.view.WindowManager;
import android.widget.RelativeLayout;

public class OverlayView extends RelativeLayout {
    private static String LOG_TAG = "MATVT Overlay";

    private final WindowManager wm;

    public OverlayView(Context context) {
        super(context);
        wm = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
        WindowManager.LayoutParams overlayParams = new WindowManager.LayoutParams();
        overlayParams.width = WindowManager.LayoutParams.MATCH_PARENT;
        overlayParams.height = WindowManager.LayoutParams.MATCH_PARENT;
        overlayParams.format = PixelFormat.TRANSPARENT;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            overlayParams.type = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY;
            overlayParams.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE |
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN |
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
            overlayParams.alpha = (float) 0.8;
        } else {
            overlayParams.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE |
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
            overlayParams.type = WindowManager.LayoutParams.TYPE_PRIORITY_PHONE;
        }

        wm.addView(this, overlayParams);
    }

    public void addFullScreenLayer (View v) {
        RelativeLayout.LayoutParams lp= new RelativeLayout.LayoutParams(this.getWidth(), this.getHeight());
        lp.width= RelativeLayout.LayoutParams.MATCH_PARENT;
        lp.height= RelativeLayout.LayoutParams.MATCH_PARENT;

        v.setLayoutParams(lp);
        v.setVisibility(INVISIBLE);
        this.addView(v);
        Log.i("Overlay View", "W - H : " + this.getWidth() + " " + this.getHeight());
    }

    /**
     * Detach this overlay from the WindowManager. Must be called when the owning
     * engine/service is torn down, otherwise the window leaks on service restart.
     */
    public void removeFromWindow() {
        try {
            wm.removeView(this);
        } catch (IllegalArgumentException alreadyGone) {
            // An accessibility overlay belongs to the service token, so the system takes it
            // down by itself when accessibility is switched off. Teardown then races that and
            // finds nothing to remove. Throwing here would kill the service and make Android
            // disable it, which is exactly what teardown is supposed to prevent.
            Log.i(LOG_TAG, "Overlay was already detached: " + alreadyGone.getMessage());
        }
    }
}