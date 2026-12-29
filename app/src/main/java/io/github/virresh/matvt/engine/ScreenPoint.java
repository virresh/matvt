package io.github.virresh.matvt.engine;

import android.graphics.PointF;

import androidx.annotation.NonNull;

/**
 * Immutable 2D screen coordinate used across mouse engine implementations.
 * Pure Java value type so engine math and dispatch logic are decoupled from Android framework stubs.
 */
public final class ScreenPoint {
    public final float x;
    public final float y;

    public ScreenPoint(float x, float y) {
        this.x = x;
        this.y = y;
    }

    public int intX() {
        return (int) x;
    }

    public int intY() {
        return (int) y;
    }

    /**
     * Returns a copy clamped to [0, maxX] x [0, maxY].
     * Dimensions <= 0 are left unclamped on that axis (only clamped to >= 0).
     */
    @NonNull
    public ScreenPoint clamp(float maxX, float maxY) {
        float clampedX = Math.max(0f, x);
        float clampedY = Math.max(0f, y);
        if (maxX > 0f) {
            clampedX = Math.min(clampedX, maxX);
        }
        if (maxY > 0f) {
            clampedY = Math.min(clampedY, maxY);
        }
        return new ScreenPoint(clampedX, clampedY);
    }

    public boolean samePixelAs(ScreenPoint other) {
        if (other == null) {
            return false;
        }
        return this.intX() == other.intX() && this.intY() == other.intY();
    }

    @NonNull
    public PointF toPointF() {
        PointF point = new PointF();
        point.x = x;
        point.y = y;
        return point;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof ScreenPoint)) return false;
        ScreenPoint that = (ScreenPoint) o;
        return Float.compare(that.x, x) == 0 && Float.compare(that.y, y) == 0;
    }

    @Override
    public int hashCode() {
        int result = (x != +0.0f ? Float.floatToIntBits(x) : 0);
        result = 31 * result + (y != +0.0f ? Float.floatToIntBits(y) : 0);
        return result;
    }

    @NonNull
    @Override
    public String toString() {
        return "ScreenPoint(" + x + ", " + y + ")";
    }
}
