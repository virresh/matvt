package io.github.virresh.matvt.engine.impl;

import android.accessibilityservice.AccessibilityService;
import android.util.Log;
import android.view.KeyEvent;

import androidx.annotation.NonNull;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import io.github.virresh.matvt.engine.AndroidEngineScheduler;
import io.github.virresh.matvt.engine.EngineScheduler;
import io.github.virresh.matvt.engine.FeedbackNotifier;
import io.github.virresh.matvt.engine.ScreenPoint;
import io.github.virresh.matvt.helper.AppPreferences;
import io.github.virresh.matvt.helper.KeyBindingValidator;
import io.github.virresh.matvt.view.MouseCursorView;
import io.github.virresh.matvt.view.OverlayView;

/**
 * Unified Template Method base class for all MATVT mouse emulation engines.
 *
 * <p>Handles all shared core behaviors:
 * <ul>
 *     <li>Operating mode state machine ({@link OperatingMode#DPAD}, {@link OperatingMode#MOUSE}, {@link OperatingMode#SCROLL})</li>
 *     <li>Boss key handling (disabled, 3-way toggle, or long-press mode with repeat-stream coalescing
 *         for remotes/emulators that emit discrete DOWN/UP pairs while held)</li>
 *     <li>{@code KEYCODE_INFO} shortcut for full-size remotes</li>
 *     <li>Smooth cursor movement with momentum acceleration and auto-disappear timeout</li>
 *     <li>Configurable confirm key click / drag detection</li>
 *     <li>Bordered edge-scrolling and color-key quick scrolling</li>
 *     <li>Screen-bounds coordinate clamping and optional scroll cooldown rate-limiting</li>
 * </ul>
 *
 * <p>To add a new mouse backend, extend this class and implement {@link #onClick(ScreenPoint, long)}
 * and {@link #onScroll(ScreenPoint, ScreenPoint, long)}. Optionally override {@link #onDrag},
 * {@link #onEdgeScroll}, {@link #getScrollDurationMs()}, {@link #getScrollCooldownMs(long)},
 * {@link #onEngineInit(AccessibilityService)}, or {@link #onEngineDestroy()}.
 */
public abstract class BaseEngine implements MouseEmulationEngine {

    public enum OperatingMode {
        DPAD,
        MOUSE,
        SCROLL
    }

    public static final long MOVE_TICK_INTERVAL_MS = 30L;
    public static final long CURSOR_DISAPPEAR_DELAY_MS = 10_000L;
    public static final long BOSS_KEY_LONG_PRESS_MS = 800L;
    public static final long BOSS_KEY_REPEAT_GAP_MS = 250L;
    public static final int DEFAULT_SCROLL_DISTANCE_PX = 150;
    public static final int DEFAULT_EDGE_SCROLL_DISTANCE_PX = 100;

    private static final String LOG_TAG = "MOUSE_EMULATION";

    protected final AppPreferences appPreferences;
    protected final PointerControl mPointerControl;
    protected final EngineScheduler scheduler;
    protected final FeedbackNotifier feedbackNotifier;

    // Service which started this engine
    protected AccessibilityService mService;

    public OperatingMode operatingMode = OperatingMode.DPAD;

    protected int momentumStack = 0;
    public int bossKey = KeyEvent.KEYCODE_VOLUME_MUTE;
    public int bossKeyScanCode = AppPreferences.NO_SCAN_CODE;
    public int confirmKey = KeyEvent.KEYCODE_DPAD_CENTER;
    protected int scrollSpeed = 4;
    public boolean isBossKeyDisabled = false;
    public boolean isBossKeySetToToggle = false;

    private int activeMoveDirection = -1;
    private EngineScheduler.Cancellable moveTimerHandle;
    private EngineScheduler.Cancellable disappearTimerHandle;
    private EngineScheduler.Cancellable bossKeyHoldTimerHandle;
    private EngineScheduler.Cancellable bossKeyReleaseTimerHandle;
    private EngineScheduler.Cancellable scrollCooldownHandle;

    // Boss key press stream tracking. Some devices/emulators report a held key as a rapid stream
    // of discrete ACTION_DOWN / ACTION_UP pairs instead of one press with repeatCount > 0.
    // We coalesce gaps <= BOSS_KEY_REPEAT_GAP_MS into a single continuous press and use a
    // deterministic hold timer + release-coalesce timer (zero polling, zero phase sensitivity).
    private boolean bossKeyPressActive = false;
    private long bossKeyPressStartedAt = 0L;
    private long bossKeyReleasedAt = 0L;
    private long bossKeyLastEventAt = 0L;
    private boolean bossKeyToggled = false;

    private boolean isScrollCoolingDown = false;
    private boolean confirmPressed = false;
    private ScreenPoint confirmInitPoint;

    // Maps keycodes to swipe directions in scroll mode.
    // Scroll directions are inverted relative to D-pad arrows because swiping down scrolls content up.
    protected static final Map<Integer, Integer> scrollCodeMap;
    static {
        Map<Integer, Integer> integerMap = new HashMap<>();
        integerMap.put(KeyEvent.KEYCODE_DPAD_UP, PointerControl.DOWN);
        integerMap.put(KeyEvent.KEYCODE_DPAD_DOWN, PointerControl.UP);
        integerMap.put(KeyEvent.KEYCODE_DPAD_LEFT, PointerControl.RIGHT);
        integerMap.put(KeyEvent.KEYCODE_DPAD_RIGHT, PointerControl.LEFT);
        integerMap.put(KeyEvent.KEYCODE_PROG_GREEN, PointerControl.DOWN);
        integerMap.put(KeyEvent.KEYCODE_PROG_RED, PointerControl.UP);
        integerMap.put(KeyEvent.KEYCODE_PROG_BLUE, PointerControl.RIGHT);
        integerMap.put(KeyEvent.KEYCODE_PROG_YELLOW, PointerControl.LEFT);
        scrollCodeMap = Collections.unmodifiableMap(integerMap);
    }

    protected static final Map<Integer, Integer> movementCodeMap;
    static {
        Map<Integer, Integer> integerMap = new HashMap<>();
        integerMap.put(KeyEvent.KEYCODE_DPAD_UP, PointerControl.UP);
        integerMap.put(KeyEvent.KEYCODE_DPAD_DOWN, PointerControl.DOWN);
        integerMap.put(KeyEvent.KEYCODE_DPAD_LEFT, PointerControl.LEFT);
        integerMap.put(KeyEvent.KEYCODE_DPAD_RIGHT, PointerControl.RIGHT);
        movementCodeMap = Collections.unmodifiableMap(integerMap);
    }

    protected static final Set<Integer> actionableKeyMap;
    static {
        Set<Integer> integerSet = new HashSet<>();
        integerSet.add(KeyEvent.KEYCODE_DPAD_UP);
        integerSet.add(KeyEvent.KEYCODE_DPAD_DOWN);
        integerSet.add(KeyEvent.KEYCODE_DPAD_LEFT);
        integerSet.add(KeyEvent.KEYCODE_DPAD_RIGHT);
        integerSet.add(KeyEvent.KEYCODE_PROG_GREEN);
        integerSet.add(KeyEvent.KEYCODE_PROG_YELLOW);
        integerSet.add(KeyEvent.KEYCODE_PROG_BLUE);
        integerSet.add(KeyEvent.KEYCODE_PROG_RED);
        actionableKeyMap = Collections.unmodifiableSet(integerSet);
    }

    protected static final Set<Integer> colorSet;
    static {
        Set<Integer> integerSet = new HashSet<>();
        integerSet.add(KeyEvent.KEYCODE_PROG_GREEN);
        integerSet.add(KeyEvent.KEYCODE_PROG_YELLOW);
        integerSet.add(KeyEvent.KEYCODE_PROG_BLUE);
        integerSet.add(KeyEvent.KEYCODE_PROG_RED);
        colorSet = Collections.unmodifiableSet(integerSet);
    }

    public BaseEngine(@NonNull AppPreferences appPreferences,
                      @NonNull OverlayView overlayView,
                      @NonNull MouseCursorView cursorView) {
        this(appPreferences,
                createPointerControl(overlayView, cursorView),
                new AndroidEngineScheduler(),
                new FeedbackNotifier.ToastFeedbackNotifier());
    }

    /**
     * Constructor allowing dependency injection for unit testing.
     */
    protected BaseEngine(@NonNull AppPreferences appPreferences,
                         @NonNull PointerControl pointerControl,
                         @NonNull EngineScheduler scheduler,
                         @NonNull FeedbackNotifier feedbackNotifier) {
        this.appPreferences = appPreferences;
        this.mPointerControl = pointerControl;
        this.scheduler = scheduler;
        this.feedbackNotifier = feedbackNotifier;
        this.mPointerControl.disappear();
        ScreenPoint initial = mPointerControl.getPointerScreenPoint();
        Log.i(LOG_TAG, "X, Y: " + initial.x + ", " + initial.y);
    }

    private static PointerControl createPointerControl(@NonNull OverlayView overlayView,
                                                       @NonNull MouseCursorView cursorView) {
        overlayView.addFullScreenLayer(cursorView);
        return new PointerControl(overlayView, cursorView);
    }

    /**
     * Dispatches a click at {@code point}.
     *
     * @param point           screen-clamped click coordinates.
     * @param pressDurationMs duration in milliseconds the confirm key was held.
     */
    protected abstract void onClick(@NonNull ScreenPoint point, long pressDurationMs);

    /**
     * Dispatches a scroll swipe from {@code start} to {@code end}.
     *
     * @param start      screen-clamped swipe origin.
     * @param end        screen-clamped swipe destination.
     * @param durationMs swipe duration in milliseconds.
     */
    protected abstract void onScroll(@NonNull ScreenPoint start, @NonNull ScreenPoint end, long durationMs);

    /**
     * Dispatches a scroll triggered when pushing against a screen edge in bordered mode.
     * Defaults to delegating to {@link #onScroll(ScreenPoint, ScreenPoint, long)}.
     */
    protected void onEdgeScroll(@NonNull ScreenPoint start, @NonNull ScreenPoint end, long durationMs) {
        onScroll(start, end, durationMs);
    }

    /**
     * Hook invoked when the confirm key was pressed at {@code start} and released at a different
     * {@code end} position. Subclasses may override to implement drag gestures.
     */
    protected void onDrag(@NonNull ScreenPoint start, @NonNull ScreenPoint end, long pressDurationMs) {
        Log.i(LOG_TAG, "Drag gesture requested from " + start + " to " + end + " (not implemented by engine)");
    }

    /**
     * Lifecycle hook called at the end of {@link #init(AccessibilityService)}.
     */
    protected void onEngineInit(@NonNull AccessibilityService service) {
        // Optional override for subclasses
    }

    /**
     * Lifecycle hook called during {@link #destroy()} before clearing {@code mService}.
     */
    protected void onEngineDestroy() {
        // Optional override for subclasses
    }

    /**
     * Hook called at the end of {@link #updateFromPreferences()}.
     */
    protected void onPreferencesUpdated(@NonNull AppPreferences preferences) {
        // Optional override for subclasses
    }

    /**
     * Computes swipe duration in milliseconds based on current {@link #scrollSpeed}.
     * Subclasses may override when their backend needs different timing curves.
     */
    protected long getScrollDurationMs() {
        return Math.max(1L, scrollSpeed + 8L);
    }

    /**
     * Computes swipe distance in pixels.
     */
    protected int getScrollDistancePx(boolean isEdgeScroll) {
        return isEdgeScroll ? DEFAULT_EDGE_SCROLL_DISTANCE_PX : DEFAULT_SCROLL_DISTANCE_PX;
    }

    /**
     * Optional cooldown duration in milliseconds after each scroll before accepting the next scroll.
     * Returning {@code <= 0} disables cooldown. Override to prevent input queue flooding on slow
     * backends (such as ADB shell input).
     */
    protected long getScrollCooldownMs(long swipeDurationMs) {
        return 0L;
    }

    @Override
    public void init(@NonNull AccessibilityService service) {
        this.mService = service;
        mPointerControl.reset();
        mPointerControl.disappear();
        operatingMode = OperatingMode.DPAD;
        updateFromPreferences();
        onEngineInit(service);
    }

    @Override
    public void updateFromPreferences() {
        scrollSpeed = appPreferences.getScrollSpeed();
        isBossKeyDisabled = appPreferences.isBossKeyDisabled();
        isBossKeySetToToggle = appPreferences.isBossKeySetToToggle();
        int loadedConfirmKey = appPreferences.getConfirmKeyValue();
        if (loadedConfirmKey <= KeyEvent.KEYCODE_UNKNOWN || KeyBindingValidator.isNavigationKey(loadedConfirmKey)) {
            Log.w(LOG_TAG, "Stored confirm key " + loadedConfirmKey
                    + " is invalid or reserved; resetting to default confirm key "
                    + AppPreferences.DEFAULT_CONFIRM_KEY);
            confirmKey = AppPreferences.DEFAULT_CONFIRM_KEY;
            appPreferences.setConfirmKeyValue(AppPreferences.DEFAULT_CONFIRM_KEY);
            feedbackNotifier.notify(mService,
                    "Confirm key " + loadedConfirmKey + " is reserved and was reset to default (OK)",
                    false);
        } else {
            confirmKey = loadedConfirmKey;
        }

        // Deliberately read the raw stored value, not getEffectiveBossKeyValue(). Existing users
        // can hold a custom boss key with CB_OVERRIDE_STAT still false because the old GuiActivity
        // save path evaluated the flag against the previous value; gating on isOverriding() would
        // silently reset their boss key to mute on upgrade.
        int loadedBossKey = appPreferences.getBossKeyValue();
        int loadedBossScanCode = appPreferences.getBossKeyScanCode();
        if (loadedBossKey == KeyEvent.KEYCODE_UNKNOWN
                && KeyBindingValidator.isAllowedBossKeyScanCode(loadedBossScanCode)) {
            bossKey = KeyEvent.KEYCODE_UNKNOWN;
            bossKeyScanCode = loadedBossScanCode;
        } else if (KeyBindingValidator.isAllowedBossKey(loadedBossKey, confirmKey)) {
            bossKey = loadedBossKey;
            bossKeyScanCode = AppPreferences.NO_SCAN_CODE;
        } else {
            Log.w(LOG_TAG, "Stored boss key " + loadedBossKey
                    + " is reserved or conflicts with confirm key " + confirmKey
                    + "; resetting to default boss key " + AppPreferences.DEFAULT_BOSS_KEY);
            bossKey = AppPreferences.DEFAULT_BOSS_KEY;
            bossKeyScanCode = AppPreferences.NO_SCAN_CODE;
            appPreferences.setOverrideStatus(false);
            appPreferences.setBossKeyValue(AppPreferences.DEFAULT_BOSS_KEY);
            feedbackNotifier.notify(mService,
                    "Boss key " + loadedBossKey + " is reserved and was reset to default (Mute)",
                    false);
        }
        boolean isBordered = appPreferences.getMouseBordered();

        mPointerControl.setIsBordered(isBordered);
        mPointerControl.updateCursorViewPreferences();

        Log.i(LOG_TAG, "Configuration -- Scroll Speed " + scrollSpeed);
        Log.i(LOG_TAG, "Configuration -- Boss Key Disabled " + isBossKeyDisabled);
        Log.i(LOG_TAG, "Configuration -- Boss Key Toggleable " + isBossKeySetToToggle);
        Log.i(LOG_TAG, "Configuration -- Is Bordered " + isBordered);
        Log.i(LOG_TAG, "Configuration -- Boss Key value " + bossKey);
        Log.i(LOG_TAG, "Configuration -- Boss Key scanCode " + bossKeyScanCode);
        Log.i(LOG_TAG, "Configuration -- Confirm Key value " + confirmKey);

        onPreferencesUpdated(appPreferences);
    }

    @Override
    public void destroy() {
        cancelAllTimers();
        confirmPressed = false;
        confirmInitPoint = null;
        resetBossKeyPressState();
        isScrollCoolingDown = false;
        operatingMode = OperatingMode.DPAD;
        mPointerControl.disappear();
        onEngineDestroy();
        this.mService = null;
    }

    public OperatingMode getOperatingMode() {
        return operatingMode;
    }

    protected boolean handleBossKey(@NonNull KeyEvent keyEvent) {
        if (isBossKeyDisabled) {
            return false;
        }

        long eventAt = keyEvent.getEventTime() > 0L ? keyEvent.getEventTime() : scheduler.nowMs();
        // Still the same press if no UP has been seen yet (standard Android key-repeat timeout is
        // 400-500ms > BOSS_KEY_REPEAT_GAP_MS), if the event explicitly reports repeatCount > 0,
        // or if a discrete DOWN/UP re-report arrived within the coalescing gap.
        boolean samePress = bossKeyPressActive && (
                bossKeyReleasedAt == 0L
                        || keyEvent.getRepeatCount() > 0
                        || (eventAt - bossKeyLastEventAt) <= BOSS_KEY_REPEAT_GAP_MS
        );
        bossKeyLastEventAt = eventAt;

        int action = keyEvent.getAction();
        if (action == KeyEvent.ACTION_DOWN) {
            if (samePress) {
                // Continuation of the same hold (either repeatCount > 0 or a re-reported DOWN
                // arriving within BOSS_KEY_REPEAT_GAP_MS of a transient UP).
                bossKeyReleasedAt = 0L;
                cancelBossKeyReleaseTimer();
                if (!bossKeyToggled && !isBossKeySetToToggle
                        && (eventAt - bossKeyPressStartedAt) >= BOSS_KEY_LONG_PRESS_MS) {
                    triggerBossKeyLongPressToggle();
                }
                return true;
            }

            // Fresh press
            cancelBossKeyTimers();
            bossKeyPressActive = true;
            bossKeyPressStartedAt = eventAt;
            bossKeyReleasedAt = 0L;
            bossKeyToggled = false;

            if (isBossKeySetToToggle) {
                // 3-way toggle: DPAD -> MOUSE -> SCROLL -> DPAD
                switch (operatingMode) {
                    case DPAD:
                        setOperatingMode(OperatingMode.MOUSE);
                        break;
                    case MOUSE:
                        setOperatingMode(OperatingMode.SCROLL);
                        break;
                    case SCROLL:
                        setOperatingMode(OperatingMode.DPAD);
                        break;
                }
            } else {
                // Long-press mode: hold 800ms to toggle DPAD <-> MOUSE;
                // short press while active toggles MOUSE <-> SCROLL.
                scheduleBossKeyHoldTimer();
                if (operatingMode != OperatingMode.DPAD) {
                    setOperatingMode(operatingMode == OperatingMode.MOUSE
                            ? OperatingMode.SCROLL
                            : OperatingMode.MOUSE);
                }
            }
            return true;
        } else if (action == KeyEvent.ACTION_UP) {
            if (bossKeyPressActive) {
                bossKeyReleasedAt = eventAt;
                scheduleBossKeyReleaseCoalesceTimer();
            }
            if (isBossKeySetToToggle) {
                return true;
            }
            return operatingMode != OperatingMode.DPAD || bossKeyToggled;
        }

        return false;
    }

    private void triggerBossKeyLongPressToggle() {
        bossKeyToggled = true;
        cancelBossKeyHoldTimer();
        setOperatingMode(operatingMode == OperatingMode.DPAD
                ? OperatingMode.MOUSE
                : OperatingMode.DPAD);
    }

    private void scheduleBossKeyHoldTimer() {
        cancelBossKeyHoldTimer();
        bossKeyHoldTimerHandle = scheduler.scheduleDelayed(() -> {
            bossKeyHoldTimerHandle = null;
            if (!bossKeyPressActive || bossKeyToggled || isBossKeySetToToggle) {
                return;
            }
            if (bossKeyReleasedAt == 0L) {
                // Still held continuously when threshold elapsed.
                triggerBossKeyLongPressToggle();
            }
            // If bossKeyReleasedAt != 0, the key may be in a transient re-report gap:
            // either a follow-up DOWN arrives within BOSS_KEY_REPEAT_GAP_MS (triggering
            // immediately) or bossKeyReleaseTimerHandle settles it once the gap elapses.
        }, BOSS_KEY_LONG_PRESS_MS);
    }

    private void scheduleBossKeyReleaseCoalesceTimer() {
        cancelBossKeyReleaseTimer();
        bossKeyReleaseTimerHandle = scheduler.scheduleDelayed(() -> {
            bossKeyReleaseTimerHandle = null;
            if (!bossKeyPressActive || bossKeyReleasedAt == 0L) {
                return;
            }
            // Genuine release (no follow-up DOWN arrived within BOSS_KEY_REPEAT_GAP_MS).
            cancelBossKeyHoldTimer();
            if (!bossKeyToggled && !isBossKeySetToToggle
                    && (bossKeyReleasedAt - bossKeyPressStartedAt) >= BOSS_KEY_LONG_PRESS_MS) {
                triggerBossKeyLongPressToggle();
            }
            bossKeyPressActive = false;
            bossKeyReleasedAt = 0L;
        }, BOSS_KEY_REPEAT_GAP_MS);
    }

    private void cancelBossKeyHoldTimer() {
        if (bossKeyHoldTimerHandle != null) {
            bossKeyHoldTimerHandle.cancel();
            bossKeyHoldTimerHandle = null;
        }
    }

    private void cancelBossKeyReleaseTimer() {
        if (bossKeyReleaseTimerHandle != null) {
            bossKeyReleaseTimerHandle.cancel();
            bossKeyReleaseTimerHandle = null;
        }
    }

    private void cancelBossKeyTimers() {
        cancelBossKeyHoldTimer();
        cancelBossKeyReleaseTimer();
    }

    private void resetBossKeyPressState() {
        cancelBossKeyTimers();
        bossKeyPressActive = false;
        bossKeyPressStartedAt = 0L;
        bossKeyReleasedAt = 0L;
        bossKeyLastEventAt = 0L;
        bossKeyToggled = false;
    }

    /**
     * Returns true if {@code keyEvent} matches the configured boss key (either by standard
     * {@code keyCode}, or by {@code scanCode} when bound to a {@link KeyEvent#KEYCODE_UNKNOWN}
     * vendor shortcut button).
     */
    protected boolean isBossKeyEvent(@NonNull KeyEvent keyEvent) {
        int keyCode = keyEvent.getKeyCode();
        if (bossKey == KeyEvent.KEYCODE_UNKNOWN && bossKeyScanCode > AppPreferences.NO_SCAN_CODE) {
            return keyCode == KeyEvent.KEYCODE_UNKNOWN
                    && keyEvent.getScanCode() == bossKeyScanCode;
        }
        return keyCode != KeyEvent.KEYCODE_UNKNOWN && keyCode == bossKey;
    }

    @Override
    public boolean perform(@NonNull KeyEvent keyEvent) {
        int keyCode = keyEvent.getKeyCode();
        int action = keyEvent.getAction();

        // Boss key handling
        if (isBossKeyEvent(keyEvent)) {
            return handleBossKey(keyEvent);
        }

        // Full-size remote shortcut via INFO key
        if (keyCode == KeyEvent.KEYCODE_INFO) {
            if (action == KeyEvent.ACTION_DOWN && keyEvent.getRepeatCount() == 0) {
                setOperatingMode(operatingMode == OperatingMode.DPAD
                        ? OperatingMode.MOUSE
                        : OperatingMode.DPAD);
            }
            return true;
        }

        if (operatingMode == OperatingMode.DPAD) {
            return false;
        }

        boolean consumed = false;
        if (action == KeyEvent.ACTION_DOWN) {
            if (scrollCodeMap.containsKey(keyCode)) {
                if (operatingMode == OperatingMode.SCROLL || colorSet.contains(keyCode)) {
                    dispatchScroll(keyCode, false);
                } else if (operatingMode == OperatingMode.MOUSE
                        && mPointerControl.isStuckAtSide() != 0
                        && keyCode == mPointerControl.isStuckAtSide()) {
                    dispatchScroll(keyCode, true);
                } else if (movementCodeMap.containsKey(keyCode)) {
                    Integer direction = movementCodeMap.get(keyCode);
                    if (direction != null) {
                        attachMovementTimer(direction);
                    }
                }
                consumed = true;
            } else if (keyCode == confirmKey) {
                if (keyEvent.getRepeatCount() == 0) {
                    confirmInitPoint = mPointerControl.getPointerScreenPoint();
                    confirmPressed = true;
                }
                consumed = true;
            }
        } else if (action == KeyEvent.ACTION_UP) {
            if (actionableKeyMap.contains(keyCode)) {
                detachMovementTimer(true);
                consumed = true;
            } else if (keyCode == confirmKey) {
                boolean wasPressed = confirmPressed;
                ScreenPoint startPoint = confirmInitPoint;
                confirmPressed = false;
                confirmInitPoint = null;
                detachMovementTimer(true);

                if (wasPressed && startPoint != null) {
                    ScreenPoint currentPoint = clampToScreen(mPointerControl.getPointerScreenPoint());
                    long pressDurationMs = Math.max(0L, keyEvent.getEventTime() - keyEvent.getDownTime());
                    if (startPoint.samePixelAs(currentPoint)) {
                        mPointerControl.reappear();
                        onClick(currentPoint, pressDurationMs);
                    } else {
                        onDrag(clampToScreen(startPoint), currentPoint, pressDurationMs);
                    }
                }
                consumed = true;
            }
        }
        return consumed;
    }

    private void dispatchScroll(int keyCode, boolean isEdgeScroll) {
        if (isScrollCoolingDown) {
            return;
        }
        Integer direction = scrollCodeMap.get(keyCode);
        if (direction == null) {
            return;
        }

        mPointerControl.reappear();
        ScreenPoint start = clampToScreen(mPointerControl.getPointerScreenPoint());
        int distance = getScrollDistancePx(isEdgeScroll);
        ScreenPoint rawEnd = new ScreenPoint(
                start.x + distance * PointerControl.dirX[direction],
                start.y + distance * PointerControl.dirY[direction]
        );
        ScreenPoint end = clampToScreen(rawEnd);
        long durationMs = getScrollDurationMs();

        long cooldownMs = getScrollCooldownMs(durationMs);
        if (cooldownMs > 0L) {
            isScrollCoolingDown = true;
            cancelScrollCooldownTimer();
            scrollCooldownHandle = scheduler.scheduleDelayed(() -> {
                isScrollCoolingDown = false;
                scrollCooldownHandle = null;
            }, cooldownMs);
        }

        if (isEdgeScroll) {
            onEdgeScroll(start, end, durationMs);
        } else {
            onScroll(start, end, durationMs);
        }
    }

    @NonNull
    protected ScreenPoint clampToScreen(@NonNull ScreenPoint point) {
        return point.clamp(mPointerControl.getScreenWidth(), mPointerControl.getScreenHeight());
    }

    public void setOperatingMode(@NonNull OperatingMode newMode) {
        Log.i(LOG_TAG, "setOperatingMode " + operatingMode + " -> " + newMode);
        if (operatingMode == newMode) {
            return;
        }

        OperatingMode previousMode = operatingMode;
        operatingMode = newMode;
        detachMovementTimer(false);

        switch (newMode) {
            case DPAD:
                cancelDisappearTimer();
                cancelScrollCooldownTimer();
                isScrollCoolingDown = false;
                confirmPressed = false;
                confirmInitPoint = null;
                mPointerControl.disappear();
                showFeedback("D-Pad Mode");
                break;
            case MOUSE:
                if (previousMode == OperatingMode.DPAD) {
                    mPointerControl.reset();
                }
                mPointerControl.reappear();
                showFeedback("Mouse Mode");
                break;
            case SCROLL:
                mPointerControl.reappear();
                showFeedback("Scroll Mode");
                break;
        }
    }

    protected void showFeedback(@NonNull String message) {
        feedbackNotifier.notify(mService, message, appPreferences.isHideToastOptionEnabled());
    }

    private void attachMovementTimer(final int direction) {
        // Ignore repeated ACTION_DOWN events for the same direction so momentum stays smooth
        if (moveTimerHandle != null && activeMoveDirection == direction) {
            return;
        }
        detachMovementTimer(false);
        cancelDisappearTimer();
        activeMoveDirection = direction;
        momentumStack = 1;

        final Runnable tick = new Runnable() {
            @Override
            public void run() {
                if (activeMoveDirection != direction || operatingMode == OperatingMode.DPAD) {
                    return;
                }
                mPointerControl.reappear();
                mPointerControl.move(direction, momentumStack);
                momentumStack += 1;
                moveTimerHandle = scheduler.scheduleDelayed(this, MOVE_TICK_INTERVAL_MS);
            }
        };
        moveTimerHandle = scheduler.scheduleDelayed(tick, 0L);
    }

    /**
     * Stops active cursor movement, resets momentum, and optionally starts the auto-hide countdown.
     */
    protected void detachMovementTimer(boolean scheduleAutoHide) {
        cancelDisappearTimer();
        if (moveTimerHandle != null) {
            moveTimerHandle.cancel();
            moveTimerHandle = null;
        }
        activeMoveDirection = -1;
        momentumStack = 0;

        if (scheduleAutoHide && operatingMode != OperatingMode.DPAD) {
            disappearTimerHandle = scheduler.scheduleDelayed(() -> {
                mPointerControl.disappear();
                disappearTimerHandle = null;
            }, CURSOR_DISAPPEAR_DELAY_MS);
        }
    }

    private void cancelDisappearTimer() {
        if (disappearTimerHandle != null) {
            disappearTimerHandle.cancel();
            disappearTimerHandle = null;
        }
    }

    private void cancelScrollCooldownTimer() {
        if (scrollCooldownHandle != null) {
            scrollCooldownHandle.cancel();
            scrollCooldownHandle = null;
        }
    }

    private void cancelAllTimers() {
        detachMovementTimer(false);
        cancelBossKeyTimers();
        cancelScrollCooldownTimer();
        scheduler.cancelAll();
    }
}