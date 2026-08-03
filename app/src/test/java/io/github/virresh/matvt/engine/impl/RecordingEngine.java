package io.github.virresh.matvt.engine.impl;

import android.graphics.PointF;
import android.view.KeyEvent;

import java.util.ArrayList;
import java.util.List;

import io.github.virresh.matvt.helper.AppPreferences;
import io.github.virresh.matvt.view.MouseCursorView;
import io.github.virresh.matvt.view.OverlayView;

/**
 * A concrete {@link BaseEngine} that records the two operations subclasses are responsible
 * for, so the shared key-handling logic can be tested without any of the three real output
 * mechanisms (gestures, shell, adb).
 */
class RecordingEngine extends BaseEngine {

    final List<Integer> scrolledKeyCodes = new ArrayList<>();
    final List<Integer> clickedKeyCodes = new ArrayList<>();
    final List<PointF> clickPoints = new ArrayList<>();

    RecordingEngine(AppPreferences appPreferences, OverlayView ov, MouseCursorView mCursorView) {
        super(appPreferences, ov, mCursorView);
    }

    @Override
    protected int scroll(KeyEvent ke) {
        scrolledKeyCodes.add(ke.getKeyCode());
        return 1;
    }

    @Override
    protected int click(KeyEvent ke) {
        clickedKeyCodes.add(ke.getKeyCode());
        clickPoints.add(new PointF(pointer().x, pointer().y));
        return 1;
    }

    PointF pointer() {
        return mPointerControl.getPointerLocation();
    }

    PointerControl pointerControl() {
        return mPointerControl;
    }

    int momentum() {
        return momentumStack;
    }
}
