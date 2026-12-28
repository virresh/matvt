package io.github.virresh.matvt.helper;

import android.view.KeyEvent;

import org.junit.Before;
import org.junit.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import io.github.virresh.matvt.engine.TestKeyEvents;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * Unit tests for {@link KeyEventHandler} protecting boss-key long-press detection
 * and duplicate-dialog prevention.
 */
public class KeyEventHandlerTest {

    @Mock private AppPreferences mockPreferences;
    @Mock private KeyEventHandler.BossKeyCandidateListener mockListener;

    private KeyEventHandler handler;

    @Before
    public void setUp() {
        MockitoAnnotations.openMocks(this);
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
        handler.confirmBossKey(KeyEvent.KEYCODE_MENU);

        verify(mockPreferences).setBossKeyDisabled(false);
        verify(mockPreferences).setOverrideStatus(true);
        verify(mockPreferences).setBossKeyValue(KeyEvent.KEYCODE_MENU);
        assertFalse(handler.isAwaitingConfirmation());
    }

    @Test
    public void confirmDefaultMuteKeyClearsOverrideFlag() {
        handler.confirmBossKey(AppPreferences.DEFAULT_BOSS_KEY);

        verify(mockPreferences).setBossKeyDisabled(false);
        verify(mockPreferences).setOverrideStatus(false);
        verify(mockPreferences).setBossKeyValue(AppPreferences.DEFAULT_BOSS_KEY);
    }
}
