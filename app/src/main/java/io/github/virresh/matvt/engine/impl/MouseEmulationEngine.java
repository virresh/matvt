package io.github.virresh.matvt.engine.impl;

import android.accessibilityservice.AccessibilityService;
import android.view.KeyEvent;

import androidx.annotation.NonNull;

/**
 * Contract for a pluggable mouse emulation engine driven by {@code MouseEventService}.
 *
 * <p>Most implementations should extend {@link BaseEngine} instead of implementing this
 * interface directly, inheriting cursor control, mode management, boss/confirm key handling,
 * bordered edge-scrolling, and scroll cooldown protection.
 */
public interface MouseEmulationEngine {
    void init(@NonNull AccessibilityService service);

    void updateFromPreferences();

    boolean perform(@NonNull KeyEvent keyEvent);

    void destroy();
}