package io.github.virresh.matvt.gui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.util.List;

import io.github.virresh.matvt.R;

/**
 * The cursor style dropdown. Its three static maps are the single source of truth for which
 * styles exist, so they have to stay in step with one another.
 */
@RunWith(RobolectricTestRunner.class)
public class IconStyleSpinnerAdapterTest {

    private Context context;
    private List<String> styles;
    private IconStyleSpinnerAdapter adapter;

    @Before
    public void setUp() {
        context = ApplicationProvider.getApplicationContext();
        styles = IconStyleSpinnerAdapter.getResourceList();
        adapter = new IconStyleSpinnerAdapter(
                context, R.layout.spinner_icon_text_gui, R.id.textView, styles);
    }

    @Test
    public void theExpectedStylesAreOffered() {
        assertTrue(styles.containsAll(
                List.of("Default", "Light", "Dark", "Orb", "Orb Dark", "Hand")));
        assertEquals(6, styles.size());
    }

    @Test
    public void everyStyleHasADrawable() {
        for (String style : styles) {
            assertNotNull("no drawable for " + style,
                    IconStyleSpinnerAdapter.textToResourceIdMap.get(style));
        }
    }

    @Test
    public void everyStyleHasBothOffsets() {
        for (String style : styles) {
            assertNotNull("no x offset for " + style,
                    IconStyleSpinnerAdapter.textToOffsetX.get(style));
            assertNotNull("no y offset for " + style,
                    IconStyleSpinnerAdapter.textToOffsetY.get(style));
        }
    }

    @Test
    public void theThreeMapsDescribeTheSameStyles() {
        assertEquals(IconStyleSpinnerAdapter.textToResourceIdMap.keySet(),
                IconStyleSpinnerAdapter.textToOffsetX.keySet());
        assertEquals(IconStyleSpinnerAdapter.textToResourceIdMap.keySet(),
                IconStyleSpinnerAdapter.textToOffsetY.keySet());
    }

    @Test
    public void styleDrawablesAreDistinct() {
        assertEquals("two styles pointing at one drawable is a copy/paste slip",
                styles.size(),
                new java.util.HashSet<>(IconStyleSpinnerAdapter.textToResourceIdMap.values()).size());
    }

    @Test
    public void getResourceListIsACopyAndCannotCorruptTheMaps() {
        IconStyleSpinnerAdapter.getResourceList().clear();

        assertEquals(6, IconStyleSpinnerAdapter.getResourceList().size());
    }

    @Test
    public void itemsAndPositionsRoundTrip() {
        for (int i = 0; i < styles.size(); i++) {
            assertEquals(styles.get(i), adapter.getItem(i));
            assertEquals(i, adapter.getPosition(styles.get(i)));
        }
    }

    @Test
    public void anUnknownStyleHasNoPosition() {
        assertEquals(-1, adapter.getPosition("Sparkles"));
    }

    @Test
    public void theRowShowsTheStyleNameAndItsIcon() {
        FrameLayout parent = new FrameLayout(context);

        android.view.View row = adapter.getView(0, null, parent);

        assertEquals(styles.get(0), ((TextView) row.findViewById(R.id.textView)).getText().toString());
        assertNotNull(((ImageView) row.findViewById(R.id.imageView)).getDrawable());
    }

    @Test
    public void theDropDownRowLooksTheSameAsTheClosedRow() {
        FrameLayout parent = new FrameLayout(context);

        android.view.View row = adapter.getDropDownView(1, null, parent);

        assertEquals(styles.get(1), ((TextView) row.findViewById(R.id.textView)).getText().toString());
    }

    @Test
    public void everyStyleRendersARow() {
        FrameLayout parent = new FrameLayout(context);

        for (int i = 0; i < styles.size(); i++) {
            android.view.View row = adapter.getView(i, null, parent);

            assertNotNull("no icon rendered for " + styles.get(i),
                    ((ImageView) row.findViewById(R.id.imageView)).getDrawable());
        }
    }
}
