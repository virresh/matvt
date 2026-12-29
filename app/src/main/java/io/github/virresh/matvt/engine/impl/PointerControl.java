package io.github.virresh.matvt.engine.impl;

import android.graphics.PointF;
import android.util.Log;
import android.view.KeyEvent;
import android.view.View;

import androidx.annotation.NonNull;

import io.github.virresh.matvt.engine.ScreenPoint;
import io.github.virresh.matvt.view.MouseCursorView;
import io.github.virresh.matvt.view.OverlayView;

public class PointerControl {
    private static final String LOG_TAG = "POINTER_CONTROL";

    // Direction constants
    public static final int LEFT = 0;
    public static final int UP = 1;
    public static final int RIGHT = 2;
    public static final int DOWN = 3;

    // Unit direction vectors for Left, Up, Right, Down
    public static final int[] dirX = {-1, 0, 1, 0};
    public static final int[] dirY = {0, -1, 0, 1};

    // Indicates if we're running in bordered mode
    private boolean isBordered = false;

    // Indicates if the pointer is currently stuck at a screen edge (DPAD keycode, or 0 if not stuck)
    private int stuckAtSide = 0;

    // Pointer location in screen coordinates (stored as primitives for JVM testability)
    private float pointerX = 0f;
    private float pointerY = 0f;

    // View to display the pointer
    private final OverlayView mPointerLayerView;

    // Cursor view
    private final MouseCursorView mCursorView;

    public PointerControl(@NonNull OverlayView pv, @NonNull MouseCursorView mv) {
        mPointerLayerView = pv;
        mCursorView = mv;
        reset();
    }

    /**
     * Reset pointer location by centering it and clearing any edge-stuck state.
     */
    public void reset() {
        stuckAtSide = 0;
        mCursorView.updateFromPreferences();
        pointerX = mPointerLayerView.getWidth() / 2f;
        pointerY = mPointerLayerView.getHeight() / 2f;
        Log.i(LOG_TAG, "View W, H: " + mPointerLayerView.getWidth() + " " + mPointerLayerView.getHeight());
        Log.i(LOG_TAG, "Location X, Y: " + pointerX + " " + pointerY);
        mCursorView.updatePosition(getPointerLocation());
    }

    public void disappear() {
        if (mCursorView.getVisibility() == View.VISIBLE) {
            mCursorView.setVisibility(View.INVISIBLE);
        }
    }

    public void reappear() {
        if (mCursorView.getVisibility() != View.VISIBLE) {
            mCursorView.setVisibility(View.VISIBLE);
        }
    }

    public int isStuckAtSide() {
        return stuckAtSide;
    }

    public boolean isBordered() {
        return isBordered;
    }

    public int getScreenWidth() {
        return mPointerLayerView.getWidth();
    }

    public int getScreenHeight() {
        return mPointerLayerView.getHeight();
    }

    public void move(int direction, int momentum) {
        if (direction < 0 || direction >= dirX.length) {
            return;
        }
        int step = Math.max(1, momentum);
        int movementX = dirX[direction] * step;
        int movementY = dirY[direction] * step;
        int width = mPointerLayerView.getWidth();
        int height = mPointerLayerView.getHeight();

        if (!isBordered) {
            stuckAtSide = 0;
            pointerX += movementX;
            if (width > 0) {
                if (pointerX > width) {
                    pointerX = pointerX % width;
                } else if (pointerX < 0) {
                    pointerX = ((pointerX % width) + width) % width;
                }
            } else {
                pointerX = Math.max(0f, pointerX);
            }

            pointerY += movementY;
            if (height > 0) {
                if (pointerY > height) {
                    pointerY = pointerY % height;
                } else if (pointerY < 0) {
                    pointerY = ((pointerY % height) + height) % height;
                }
            } else {
                pointerY = Math.max(0f, pointerY);
            }
        } else {
            stuckAtSide = 0;

            if (movementX != 0) {
                float nextX = pointerX + movementX;
                if (nextX < 0) {
                    pointerX = 0;
                    stuckAtSide = KeyEvent.KEYCODE_DPAD_LEFT;
                } else if (width > 0 && nextX > width) {
                    pointerX = width;
                    stuckAtSide = KeyEvent.KEYCODE_DPAD_RIGHT;
                } else {
                    pointerX = Math.max(0f, nextX);
                }
            }

            if (movementY != 0) {
                float nextY = pointerY + movementY;
                if (nextY < 0) {
                    pointerY = 0;
                    stuckAtSide = KeyEvent.KEYCODE_DPAD_UP;
                } else if (height > 0 && nextY > height) {
                    pointerY = height;
                    stuckAtSide = KeyEvent.KEYCODE_DPAD_DOWN;
                } else {
                    pointerY = Math.max(0f, nextY);
                }
            }
        }

        mCursorView.updatePosition(getPointerLocation());
    }

    @NonNull
    public PointF getPointerLocation() {
        PointF point = new PointF();
        point.x = pointerX;
        point.y = pointerY;
        return point;
    }

    @NonNull
    public ScreenPoint getPointerScreenPoint() {
        return new ScreenPoint(pointerX, pointerY);
    }

    @NonNull
    public PointF getCenterPointOfView() {
        PointF center = new PointF();
        center.x = mPointerLayerView.getWidth() / 2f;
        center.y = mPointerLayerView.getHeight() / 2f;
        return center;
    }

    public void setIsBordered(boolean isBordered) {
        this.isBordered = isBordered;
        if (!isBordered) {
            stuckAtSide = 0;
        }
    }

    public void updateCursorViewPreferences() {
        mCursorView.updateFromPreferences();
    }
}