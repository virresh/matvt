package io.github.virresh.matvt.helper;

import android.view.KeyEvent;

import org.junit.Before;
import org.junit.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import io.github.virresh.matvt.engine.TestKeyEvents;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link KeyEventHandler} protecting boss-key long-press detection,
 * soft-brick reserved-key rejection, and duplicate-dialog prevention.
 */
public class KeyEventHandlerTest {

    @Mock private AppPreferences mockPreferences;
    @Mock private KeyEventHandler.BossKeyCandidateListener mockListener;

    private KeyEventHandler handler;

    @Before
    public void setUp() {
        MockitoAnnotations.openMocks(this);
        when(mockPreferences.getConfirmKeyValue()).thenReturn(AppPreferences.DEFAULT_CONFIRM_KEY);
        handler = new KeyEventHandler(mockPreferences, mockListener);
    }

    @Test
    public void shortKeyPressDoesNotTriggerDetection() {
        KeyEvent shortHold = TestKeyEvents.create(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MENU, 0, 1000L, 1999L);
        assertFalse(handler.handleKeyEvent(shortHold));
        assertFalse(handler.isAwaitingConfirmation());
        verify(mockListener, never()).onBossKeyDetected(KeyEvent.KEYCODE_MENU);
    }

    @Test
    public void longPressTriggersOnceUntilConfirmationCleared() {
        KeyEvent longHold1 = TestKeyEvents.create(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MENU, 5, 1000L, 2100L);
        KeyEvent longHold2 = TestKeyEvents.create(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MENU, 6, 1000L, 2200L);

        assertTrue(handler.handleKeyEvent(longHold1));
        assertTrue(handler.isAwaitingConfirmation());
        // Repeated events while dialog is showing must not spawn duplicate dialogs
        assertFalse(handler.handleKeyEvent(longHold2));
        verify(mockListener, times(1)).onBossKeyDetected(KeyEvent.KEYCODE_MENU);

        // Cancelling allows a subsequent detection
        handler.cancelPendingConfirmation();
        assertFalse(handler.isAwaitingConfirmation());
        assertTrue(handler.handleKeyEvent(longHold2));
        verify(mockListener, times(2)).onBossKeyDetected(KeyEvent.KEYCODE_MENU);
    }

    @Test
    public void confirmBossKeyUpdatesPreferencesCorrectly() {
        assertTrue(handler.confirmBossKey(KeyEvent.KEYCODE_MENU));

        verify(mockPreferences).setBossKeyDisabled(false);
        verify(mockPreferences).setOverrideStatus(true);
        verify(mockPreferences).setBossKeyValue(KeyEvent.KEYCODE_MENU);
        assertFalse(handler.isAwaitingConfirmation());
    }

    @Test
    public void confirmDefaultMuteKeyClearsOverrideFlag() {
        assertTrue(handler.confirmBossKey(AppPreferences.DEFAULT_BOSS_KEY));

        verify(mockPreferences).setBossKeyDisabled(false);
        verify(mockPreferences).setOverrideStatus(false);
        verify(mockPreferences).setBossKeyValue(AppPreferences.DEFAULT_BOSS_KEY);
    }

    @Test
    public void longPressingReservedKeysIsRejectedOncePerHold() {
        int[] reservedKeys = {
                KeyEvent.KEYCODE_DPAD_CENTER,
                KeyEvent.KEYCODE_ENTER,
                KeyEvent.KEYCODE_NUMPAD_ENTER,
                KeyEvent.KEYCODE_DPAD_UP,
                KeyEvent.KEYCODE_DPAD_DOWN,
                KeyEvent.KEYCODE_DPAD_LEFT,
                KeyEvent.KEYCODE_DPAD_RIGHT
        };

        long downTime = 1000L;
        for (int keyCode : reservedKeys) {
            KeyEvent hold1 = TestKeyEvents.create(KeyEvent.ACTION_DOWN, keyCode, 5, downTime, downTime + 1100L);
            KeyEvent hold2 = TestKeyEvents.create(KeyEvent.ACTION_DOWN, keyCode, 6, downTime, downTime + 1200L);
            assertFalse(handler.handleKeyEvent(hold1));
            assertFalse(handler.handleKeyEvent(hold2));
            assertFalse(handler.isAwaitingConfirmation());
            verify(mockListener, times(1)).onBossKeyRejected(keyCode);
            handler.handleKeyEvent(TestKeyEvents.create(KeyEvent.ACTION_UP, keyCode, 0, downTime, downTime + 1300L));
            downTime += 2000L;
        }
        verify(mockListener, never()).onBossKeyDetected(anyInt());
    }

    @Test
    public void longPressingCurrentCustomConfirmKeyIsRejected() {
        when(mockPreferences.getConfirmKeyValue()).thenReturn(KeyEvent.KEYCODE_BUTTON_A);
        KeyEvent hold = TestKeyEvents.create(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BUTTON_A, 5, 1000L, 2100L);

        assertFalse(handler.handleKeyEvent(hold));
        assertFalse(handler.isAwaitingConfirmation());
        verify(mockListener, never()).onBossKeyDetected(anyInt());
        verify(mockListener, times(1)).onBossKeyRejected(KeyEvent.KEYCODE_BUTTON_A);
    }

    @Test
    public void confirmBossKeyRefusesToPersistReservedKey() {
        assertFalse(handler.confirmBossKey(KeyEvent.KEYCODE_DPAD_CENTER));
        assertFalse(handler.confirmBossKey(KeyEvent.KEYCODE_DPAD_UP));
        verify(mockPreferences, never()).setBossKeyValue(anyInt());
    }

    @Test
    public void longPressingUnknownKeyWithScanCodeTriggersScanCodeCandidate() {
        KeyEvent hold1 = TestKeyEvents.createWithScanCode(
                KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_UNKNOWN, 377, 5, 1000L, 2100L);
        KeyEvent hold2 = TestKeyEvents.createWithScanCode(
                KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_UNKNOWN, 377, 6, 1000L, 2200L);

        assertTrue(handler.handleKeyEvent(hold1));
        assertTrue(handler.isAwaitingConfirmation());
        assertFalse(handler.handleKeyEvent(hold2));
        verify(mockListener, times(1)).onBossKeyScanCodeDetected(377);
        verify(mockListener, never()).onBossKeyDetected(anyInt());
    }

    @Test
    public void longPressingUnknownKeyWithoutScanCodeIsRejected() {
        KeyEvent hold = TestKeyEvents.createWithScanCode(
                KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_UNKNOWN, 0, 5, 1000L, 2100L);

        assertFalse(handler.handleKeyEvent(hold));
        assertFalse(handler.isAwaitingConfirmation());
        verify(mockListener, never()).onBossKeyScanCodeDetected(anyInt());
        verify(mockListener, times(1)).onBossKeyRejected(KeyEvent.KEYCODE_UNKNOWN);
    }

    @Test
    public void confirmBossKeyScanCodeUpdatesPreferencesAndRejectsZero() {
        assertTrue(handler.confirmBossKeyScanCode(377));
        verify(mockPreferences).setBossKeyDisabled(false);
        verify(mockPreferences).setBossKeyScanCode(377);
        assertFalse(handler.isAwaitingConfirmation());

        assertFalse(handler.confirmBossKeyScanCode(0));
        verify(mockPreferences, never()).setBossKeyScanCode(0);
    }
}
