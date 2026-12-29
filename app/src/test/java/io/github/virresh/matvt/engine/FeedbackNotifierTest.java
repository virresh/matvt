package io.github.virresh.matvt.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.robolectric.Shadows.shadowOf;

import android.content.Context;
import android.os.Looper;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.shadows.ShadowToast;

@RunWith(RobolectricTestRunner.class)
public class FeedbackNotifierTest {

    private Context context;
    private FeedbackNotifier.ToastFeedbackNotifier notifier;

    @Before
    public void setUp() {
        ShadowToast.reset();
        context = ApplicationProvider.getApplicationContext();
        notifier = new FeedbackNotifier.ToastFeedbackNotifier();
    }

    @Test
    public void showsToastWhenEnabledAndCancelsPreviousOnRapidUpdates() {
        notifier.notify(context, "Mouse Mode", false);
        notifier.notify(context, "Scroll Mode", false);
        shadowOf(Looper.getMainLooper()).idle();

        assertEquals("Scroll Mode", ShadowToast.getTextOfLatestToast());
        assertEquals(2, ShadowToast.shownToastCount());
    }

    @Test
    public void suppressesToastWhenHideToastsIsEnabled() {
        notifier.notify(context, "Mouse Mode", true);
        shadowOf(Looper.getMainLooper()).idle();

        assertNull(ShadowToast.getLatestToast());
    }

    @Test
    public void ignoresBlankMessages() {
        notifier.notify(context, "   ", false);
        shadowOf(Looper.getMainLooper()).idle();

        assertNull(ShadowToast.getLatestToast());
    }
}
