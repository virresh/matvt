package io.github.virresh.matvt.view;

import android.content.Context;
import android.graphics.PixelFormat;
import android.os.Build;
import android.util.Log;
import android.view.View;
import android.view.WindowManager;
import android.widget.RelativeLayout;

public class OverlayView extends RelativeLayout {
    private static final String LOG_TAG = "MATVT Overlay";

    private final WindowManager windowManager;
    private boolean attachedToWindowManager = false;

    public OverlayView(Context context) {
        super(context);
        windowManager = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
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

        if (windowManager != null) {
            windowManager.addView(this, overlayParams);
            attachedToWindowManager = true;
        }
    }

    public void addFullScreenLayer(View v) {
        RelativeLayout.LayoutParams lp = new RelativeLayout.LayoutParams(
                RelativeLayout.LayoutParams.MATCH_PARENT,
                RelativeLayout.LayoutParams.MATCH_PARENT
        );

        v.setLayoutParams(lp);
        v.setVisibility(INVISIBLE);
        if (v.getParent() == this) {
            return;
        }
        this.addView(v);
        Log.i(LOG_TAG, "W - H : " + this.getWidth() + " " + this.getHeight());
    }

    public void removeLayer(View v) {
        if (v != null && v.getParent() == this) {
            this.removeView(v);
        }
    }

    public void detach() {
        removeAllViews();
        if (attachedToWindowManager && windowManager != null) {
            try {
                windowManager.removeView(this);
            } catch (IllegalArgumentException e) {
                Log.w(LOG_TAG, "OverlayView was already removed from WindowManager", e);
            }
            attachedToWindowManager = false;
        }
    }
}