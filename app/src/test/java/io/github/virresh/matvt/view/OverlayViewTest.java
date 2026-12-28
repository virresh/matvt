package io.github.virresh.matvt.view;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;

import android.content.Context;
import android.content.ContextWrapper;
import android.view.View;
import android.view.WindowManager;
import android.widget.RelativeLayout;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowWindowManagerImpl;

import java.util.List;

/**
 * The full-screen overlay the cursor is drawn into. It attaches itself to the WindowManager on
 * construction, so detaching is the caller's responsibility and the thing worth testing: an
 * overlay left attached is a leaked window that survives the service it belonged to.
 */
@RunWith(RobolectricTestRunner.class)
public class OverlayViewTest {

    private Context context;

    @Before
    public void setUp() {
        context = ApplicationProvider.getApplicationContext();
    }

    @Test
    public void constructionAttachesTheOverlayToTheWindowManager() {
        OverlayView overlay = new OverlayView(context);

        assertTrue(attachedViews().contains(overlay));
    }

    @Test
    public void removeFromWindowDetachesTheOverlay() {
        OverlayView overlay = new OverlayView(context);

        overlay.removeFromWindow();

        assertFalse("a stale overlay outlives its service and leaks the window",
                attachedViews().contains(overlay));
    }

    @Test
    public void removeFromWindowSurvivesAnOverlayTheSystemAlreadyTookDown() {
        // Accessibility overlays belong to the service token, so the system removes them when
        // accessibility is switched off. Teardown afterwards must not throw: an exception here
        // kills the service and Android disables it, which is the bug teardown exists to avoid.
        WindowManager throwingWm = mock(WindowManager.class);
        doThrow(new IllegalArgumentException("View not attached to window manager"))
                .when(throwingWm).removeView(any(View.class));
        OverlayView overlay = new OverlayView(contextWithWindowManager(throwingWm));

        overlay.removeFromWindow();
    }

    @Test
    public void removeFromWindowTwiceIsSafe() {
        OverlayView overlay = new OverlayView(context);

        overlay.removeFromWindow();
        overlay.removeFromWindow();

        assertFalse(attachedViews().contains(overlay));
    }

    @Test
    public void twoOverlaysBothAttachUntilRemoved() {
        // Nothing stops a second overlay being created, which is exactly why the service has
        // to tear the old one down before building a new engine.
        OverlayView first = new OverlayView(context);
        OverlayView second = new OverlayView(context);

        assertTrue(attachedViews().containsAll(List.of(first, second)));

        first.removeFromWindow();

        assertFalse(attachedViews().contains(first));
        assertTrue(attachedViews().contains(second));
    }

    @Test
    public void theOverlayFillsTheScreen() {
        OverlayView overlay = new OverlayView(context);

        WindowManager.LayoutParams params = capturedParams(overlay);
        assertEquals(WindowManager.LayoutParams.MATCH_PARENT, params.width);
        assertEquals(WindowManager.LayoutParams.MATCH_PARENT, params.height);
    }

    @Test
    public void theOverlayIsAnAccessibilityOverlayThatCannotBeTouched() {
        OverlayView overlay = new OverlayView(context);

        WindowManager.LayoutParams params = capturedParams(overlay);
        assertEquals(WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, params.type);
        assertTrue("the overlay must never steal touches",
                (params.flags & WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE) != 0);
        assertTrue("nor focus",
                (params.flags & WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) != 0);
    }

    @Test
    public void addFullScreenLayerAddsTheChildInvisible() {
        OverlayView overlay = new OverlayView(context);
        View child = new View(context);

        overlay.addFullScreenLayer(child);

        assertEquals(1, overlay.getChildCount());
        assertSame(child, overlay.getChildAt(0));
        assertEquals("the cursor starts hidden until the mouse is switched on",
                View.INVISIBLE, child.getVisibility());
    }

    @Test
    public void addFullScreenLayerStretchesTheChild() {
        OverlayView overlay = new OverlayView(context);
        View child = new View(context);

        overlay.addFullScreenLayer(child);

        RelativeLayout.LayoutParams params = (RelativeLayout.LayoutParams) child.getLayoutParams();
        assertEquals(RelativeLayout.LayoutParams.MATCH_PARENT, params.width);
        assertEquals(RelativeLayout.LayoutParams.MATCH_PARENT, params.height);
    }

    private Context contextWithWindowManager(WindowManager wm) {
        return new ContextWrapper(context) {
            @Override
            public Object getSystemService(String name) {
                if (Context.WINDOW_SERVICE.equals(name)) return wm;
                return super.getSystemService(name);
            }
        };
    }

    private List<View> attachedViews() {
        WindowManager wm = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
        ShadowWindowManagerImpl shadowWm = Shadow.extract(wm);
        return shadowWm.getViews();
    }

    private WindowManager.LayoutParams capturedParams(OverlayView overlay) {
        return (WindowManager.LayoutParams) overlay.getLayoutParams();
    }
}
