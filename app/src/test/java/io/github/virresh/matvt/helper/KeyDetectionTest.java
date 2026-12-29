package io.github.virresh.matvt.helper;

import static org.junit.Assert.assertEquals;
import static org.robolectric.Shadows.shadowOf;

import android.content.Context;
import android.content.Intent;
import android.os.Looper;
import android.view.KeyEvent;
import android.widget.TextView;

import androidx.localbroadcastmanager.content.LocalBroadcastManager;
import androidx.test.core.app.ApplicationProvider;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;

import io.github.virresh.matvt.R;

/**
 * The DETECT screen, which shows the code of whichever key the remote just sent. It learns
 * about keys from a local broadcast sent by the accessibility service, because an activity
 * cannot see keys the service consumes.
 */
@RunWith(RobolectricTestRunner.class)
public class KeyDetectionTest {

    private Context context;
    private ActivityController<KeyDetection> controller;
    private TextView pressedKey;

    @Before
    public void setUp() {
        context = ApplicationProvider.getApplicationContext();
        controller = Robolectric.buildActivity(KeyDetection.class).setup();
        pressedKey = controller.get().findViewById(R.id.pressed_key);
    }

    @After
    public void tearDown() {
        controller.pause().stop().destroy();
    }

    @Test
    public void theBroadcastContractIsNamespacedToTheApp() {
        assertEquals("io.github.virresh.matvt.ACTION_KEY_EVENT", KeyDetection.ACTION_KEY_EVENT);
        assertEquals("extra_key_event", KeyDetection.EXTRA_KEY_EVENT);
        assertEquals("extra_key_action", KeyDetection.EXTRA_KEY_ACTION);
    }

    @Test
    public void aKeyPressShowsItsKeyCode() {
        broadcast(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_PROG_RED);

        assertEquals(String.valueOf(KeyEvent.KEYCODE_PROG_RED), pressedKey.getText().toString());
    }

    @Test
    public void releasingTheKeyClearsTheDisplay() {
        broadcast(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_PROG_RED);

        broadcast(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_PROG_RED);

        assertEquals(" ", pressedKey.getText().toString());
    }

    @Test
    public void aSecondKeyReplacesTheFirst() {
        broadcast(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_PROG_RED);

        broadcast(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE);

        assertEquals(String.valueOf(KeyEvent.KEYCODE_VOLUME_MUTE), pressedKey.getText().toString());
    }

    @Test
    public void anUnusualKeyCodeIsStillReported() {
        // The whole point of the screen is to name keys the app has no constant for.
        broadcast(KeyEvent.ACTION_DOWN, 812);

        assertEquals("812", pressedKey.getText().toString());
    }

    @Test
    public void anEventWithNoActionIsIgnored() {
        broadcast(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_PROG_RED);
        String before = pressedKey.getText().toString();

        Intent intent = new Intent(KeyDetection.ACTION_KEY_EVENT);
        intent.putExtra(KeyDetection.EXTRA_KEY_EVENT,
                new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_PROG_BLUE));
        send(intent);

        assertEquals("without an action extra there is nothing to show",
                before, pressedKey.getText().toString());
    }

    @Test
    public void keysAreIgnoredOnceTheScreenIsPaused() {
        broadcast(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_PROG_RED);
        String before = pressedKey.getText().toString();

        controller.pause();
        broadcast(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_PROG_BLUE);

        assertEquals("the receiver must be unregistered while paused",
                before, pressedKey.getText().toString());
    }

    @Test
    public void keysAreTrackedAgainAfterResuming() {
        controller.pause().resume();

        broadcast(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_PROG_GREEN);

        assertEquals(String.valueOf(KeyEvent.KEYCODE_PROG_GREEN), pressedKey.getText().toString());
    }

    @Test
    public void holdingReservedSelectKeyShowsToastInsteadOfConfirmDialog() {
        KeyEvent longHoldCenter = new KeyEvent(1000L, 2500L, KeyEvent.ACTION_DOWN,
                KeyEvent.KEYCODE_DPAD_CENTER, 5);
        Intent intent = new Intent(KeyDetection.ACTION_KEY_EVENT);
        intent.putExtra(KeyDetection.EXTRA_KEY_EVENT, longHoldCenter);
        intent.putExtra(KeyDetection.EXTRA_KEY_ACTION, KeyEvent.ACTION_DOWN);
        send(intent);

        assertEquals("reserved key must not trigger boss-key confirmation dialog",
                null, org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog());
        assertEquals(
                context.getString(R.string.boss_key_reserved_toast, KeyEvent.KEYCODE_DPAD_CENTER),
                org.robolectric.shadows.ShadowToast.getTextOfLatestToast());
    }

    @Test
    public void unknownKeyCodeWithScanCodeDisplaysScanCodeAndConfirmsViaDialog() {
        KeyEvent shortPress = new KeyEvent(1000L, 1050L, KeyEvent.ACTION_DOWN,
                KeyEvent.KEYCODE_UNKNOWN, 0, 0, 0, 377);
        Intent pressIntent = new Intent(KeyDetection.ACTION_KEY_EVENT);
        pressIntent.putExtra(KeyDetection.EXTRA_KEY_EVENT, shortPress);
        pressIntent.putExtra(KeyDetection.EXTRA_KEY_ACTION, KeyEvent.ACTION_DOWN);
        send(pressIntent);

        assertEquals("SC:377", pressedKey.getText().toString());

        KeyEvent longHold = new KeyEvent(1000L, 2500L, KeyEvent.ACTION_DOWN,
                KeyEvent.KEYCODE_UNKNOWN, 5, 0, 0, 377);
        Intent holdIntent = new Intent(KeyDetection.ACTION_KEY_EVENT);
        holdIntent.putExtra(KeyDetection.EXTRA_KEY_EVENT, longHold);
        holdIntent.putExtra(KeyDetection.EXTRA_KEY_ACTION, KeyEvent.ACTION_DOWN);
        send(holdIntent);

        android.app.AlertDialog dialog = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
        org.junit.Assert.assertNotNull("scan-code boss key should open confirmation dialog", dialog);
        dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();

        AppPreferences prefs = new AppPreferences(context);
        assertEquals(KeyEvent.KEYCODE_UNKNOWN, prefs.getBossKeyValue());
        assertEquals(377, prefs.getBossKeyScanCode());
        org.junit.Assert.assertTrue(prefs.hasBossKeyScanCode());
    }

    @Test
    public void holdingUnknownKeyWithoutScanCodeShowsInvalidKeyToast() {
        KeyEvent longHoldUnknown = new KeyEvent(1000L, 2500L, KeyEvent.ACTION_DOWN,
                KeyEvent.KEYCODE_UNKNOWN, 5, 0, 0, 0);
        Intent intent = new Intent(KeyDetection.ACTION_KEY_EVENT);
        intent.putExtra(KeyDetection.EXTRA_KEY_EVENT, longHoldUnknown);
        intent.putExtra(KeyDetection.EXTRA_KEY_ACTION, KeyEvent.ACTION_DOWN);
        send(intent);

        assertEquals(null, org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog());
        assertEquals(
                context.getString(R.string.boss_key_invalid_toast),
                org.robolectric.shadows.ShadowToast.getTextOfLatestToast());
    }

    private void broadcast(int action, int keyCode) {
        Intent intent = new Intent(KeyDetection.ACTION_KEY_EVENT);
        intent.putExtra(KeyDetection.EXTRA_KEY_EVENT, new KeyEvent(action, keyCode));
        intent.putExtra(KeyDetection.EXTRA_KEY_ACTION, action);
        send(intent);
    }

    private void send(Intent intent) {
        LocalBroadcastManager.getInstance(context).sendBroadcast(intent);
        // Delivery is posted to the main looper, which is paused under Robolectric.
        shadowOf(Looper.getMainLooper()).idle();
    }
}
