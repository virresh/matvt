package io.github.virresh.matvt.view;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.PointF;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.util.ReflectionHelpers;

import io.github.virresh.matvt.R;
import io.github.virresh.matvt.gui.IconStyleSpinnerAdapter;
import io.github.virresh.matvt.helper.AppPreferences;

/**
 * The cursor bitmap: which drawable is used, how big it is, and where it is drawn. All three
 * come from preferences, so a mis-wired preference silently gives the wrong pointer.
 */
@RunWith(RobolectricTestRunner.class)
public class MouseCursorViewTest {

    private Context context;
    private AppPreferences appPreferences;

    @Before
    public void setUp() {
        context = ApplicationProvider.getApplicationContext();
        appPreferences = new AppPreferences(context);
    }

    @Test
    public void aFreshCursorHasABitmapToDraw() {
        MouseCursorView cursor = new MouseCursorView(context, appPreferences);

        assertNotNull(bitmap(cursor));
    }

    @Test
    public void theDefaultStyleUsesThePlainPointer() {
        MouseCursorView cursor = new MouseCursorView(context, appPreferences);

        assertEquals(R.drawable.pointer, (int) ReflectionHelpers.getField(cursor, "pointerDrawableReference"));
        assertEquals(0, (int) ReflectionHelpers.getField(cursor, "pointerOffsetX"));
        assertEquals(0, (int) ReflectionHelpers.getField(cursor, "pointerOffsetY"));
    }

    @Test
    public void theChosenStyleSelectsItsDrawable() {
        appPreferences.setMouseIconPref("Hand");

        MouseCursorView cursor = new MouseCursorView(context, appPreferences);

        assertEquals((int) IconStyleSpinnerAdapter.textToResourceIdMap.get("Hand"),
                (int) ReflectionHelpers.getField(cursor, "pointerDrawableReference"));
    }

    @Test
    public void theChosenStyleBringsItsDrawingOffsets() {
        appPreferences.setMouseIconPref("Orb");

        MouseCursorView cursor = new MouseCursorView(context, appPreferences);

        assertEquals((int) IconStyleSpinnerAdapter.textToOffsetX.get("Orb"),
                (int) ReflectionHelpers.getField(cursor, "pointerOffsetX"));
        assertEquals((int) IconStyleSpinnerAdapter.textToOffsetY.get("Orb"),
                (int) ReflectionHelpers.getField(cursor, "pointerOffsetY"));
    }

    @Test
    public void anUnknownStyleFallsBackToThePlainPointer() {
        appPreferences.setMouseIconPref("Sparkles");

        MouseCursorView cursor = new MouseCursorView(context, appPreferences);

        assertEquals(R.drawable.pointer, (int) ReflectionHelpers.getField(cursor, "pointerDrawableReference"));
        assertEquals(0, (int) ReflectionHelpers.getField(cursor, "pointerOffsetX"));
    }

    @Test
    public void theSizePreferenceIsOneBiggerThanItsIndex() {
        appPreferences.setMouseSizePref(0);
        assertEquals(1, (int) ReflectionHelpers.getField(
                new MouseCursorView(context, appPreferences), "pointerSizeReference"));

        appPreferences.setMouseSizePref(3);
        assertEquals(4, (int) ReflectionHelpers.getField(
                new MouseCursorView(context, appPreferences), "pointerSizeReference"));
    }

    @Test
    public void theBitmapScalesWithTheSizePreference() {
        appPreferences.setMouseSizePref(0);
        Bitmap small = bitmap(new MouseCursorView(context, appPreferences));

        appPreferences.setMouseSizePref(3);
        Bitmap large = bitmap(new MouseCursorView(context, appPreferences));

        assertEquals("each step is another 50px", 50, small.getWidth());
        assertEquals(200, large.getWidth());
        assertTrue(large.getHeight() > small.getHeight());
    }

    @Test
    public void updatingFromPreferencesPicksUpANewStyle() {
        MouseCursorView cursor = new MouseCursorView(context, appPreferences);
        appPreferences.setMouseIconPref("Dark");
        appPreferences.setMouseSizePref(2);

        cursor.updateFromPreferences();

        assertEquals((int) IconStyleSpinnerAdapter.textToResourceIdMap.get("Dark"),
                (int) ReflectionHelpers.getField(cursor, "pointerDrawableReference"));
        assertEquals(3, (int) ReflectionHelpers.getField(cursor, "pointerSizeReference"));
        assertEquals(150, bitmap(cursor).getWidth());
    }

    @Test
    public void updatePositionMovesTheDrawnPoint() {
        MouseCursorView cursor = new MouseCursorView(context, appPreferences);

        cursor.updatePosition(new PointF(640f, 360f));

        PointF stored = ReflectionHelpers.getField(cursor, "mPointerLocation");
        assertEquals(640f, stored.x, 0.001f);
        assertEquals(360f, stored.y, 0.001f);
    }

    @Test
    public void updatePositionCopiesRatherThanAliasing() {
        MouseCursorView cursor = new MouseCursorView(context, appPreferences);
        PointF source = new PointF(100f, 200f);
        cursor.updatePosition(source);

        source.set(999f, 999f);

        PointF stored = ReflectionHelpers.getField(cursor, "mPointerLocation");
        assertEquals("the engine reuses one PointF, so the view must copy it",
                100f, stored.x, 0.001f);
    }

    @Test
    public void everyOfferedStyleProducesABitmap() {
        for (String style : IconStyleSpinnerAdapter.getResourceList()) {
            appPreferences.setMouseIconPref(style);

            MouseCursorView cursor = new MouseCursorView(context, appPreferences);

            assertNotNull("no bitmap for style " + style, bitmap(cursor));
        }
    }

    private static Bitmap bitmap(MouseCursorView cursor) {
        return ReflectionHelpers.getField(cursor, "mPointerBitmap");
    }
}
