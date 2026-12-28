package io.github.virresh.matvt.helper;

import android.view.KeyEvent;

import androidx.annotation.NonNull;

/**
 * Stateful detector for boss-key long-press assignment inside {@link KeyDetection}.
 *
 * <p>Pure logic helper (no Android Window/Dialog side effects) so it can be unit-tested
 * independently and reused safely from Activity contexts only.
 */
public class KeyEventHandler {

    public static final long LONG_PRESS_THRESHOLD_MS = 1000L;

    public interface BossKeyCandidateListener {
        void onBossKeyDetected(int keyCode);
    }

    private final AppPreferences appPreferences;
    private final BossKeyCandidateListener listener;
    private boolean awaitingConfirmation = false;

    public KeyEventHandler(@NonNull AppPreferences appPreferences,
                           @NonNull BossKeyCandidateListener listener) {
        this.appPreferences = appPreferences;
        this.listener = listener;
    }

    /**
     * Evaluates a key event received while the KeyDetection screen is active.
     * Fires {@link BossKeyCandidateListener#onBossKeyDetected(int)} at most once per hold
     * when held longer than {@link #LONG_PRESS_THRESHOLD_MS}.
     *
     * @return true if a new boss key candidate was triggered by this event.
     */
    public boolean handleKeyEvent(@NonNull KeyEvent event) {
        if (awaitingConfirmation) {
            return false;
        }
        long holdDurationMs = event.getEventTime() - event.getDownTime();
        if (holdDurationMs > LONG_PRESS_THRESHOLD_MS) {
            awaitingConfirmation = true;
            listener.onBossKeyDetected(event.getKeyCode());
            return true;
        }
        return false;
    }

    /**
     * Persists the confirmed boss key in preferences and resets confirmation state.
     */
    public void confirmBossKey(int keyCode) {
        appPreferences.setBossKeyDisabled(false);
        appPreferences.setOverrideStatus(keyCode != AppPreferences.DEFAULT_BOSS_KEY);
        appPreferences.setBossKeyValue(keyCode);
        awaitingConfirmation = false;
    }

    /**
     * Resets confirmation state when the user dismisses or cancels the dialog.
     */
    public void cancelPendingConfirmation() {
        awaitingConfirmation = false;
    }

    public boolean isAwaitingConfirmation() {
        return awaitingConfirmation;
    }
}
