package io.github.virresh.matvt.engine;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.github.virresh.matvt.engine.impl.GestureDispatchMouseEngine;
import io.github.virresh.matvt.engine.impl.HybridMouseEngine;
import io.github.virresh.matvt.engine.impl.MouseEmulationEngine;
import io.github.virresh.matvt.engine.impl.ShellInputDispatchMouseEngine;
import io.github.virresh.matvt.engine.impl.ShizukuMouseEngine;
import io.github.virresh.matvt.helper.AppPreferences;
import io.github.virresh.matvt.view.MouseCursorView;
import io.github.virresh.matvt.view.OverlayView;

/**
 * Central registry for all {@link MouseEmulationEngine} implementations.
 *
 * <p>To add a new mouse implementation:
 * <ol>
 *     <li>Create a subclass of {@link io.github.virresh.matvt.engine.impl.BaseEngine}
 *         implementing {@code onClick} and {@code onScroll}.</li>
 *     <li>Register it in {@link #createDefault()} with a unique {@code id}, display label,
 *         and factory lambda.</li>
 * </ol>
 * Both {@code GuiActivity} and {@code MouseEventService} discover engines dynamically
 * from this registry.
 */
public class MouseEngineRegistry {

    public static final String ENGINE_GESTURE = "gesture";
    public static final String ENGINE_SHELL = "shell";
    public static final String ENGINE_HYBRID = "hybrid";
    public static final String ENGINE_SHIZUKU = "shizuku";
    public static final String DEFAULT_ENGINE_ID = ENGINE_GESTURE;

    @FunctionalInterface
    public interface EngineFactory {
        @NonNull
        MouseEmulationEngine create(@NonNull AppPreferences preferences,
                                    @NonNull OverlayView overlayView,
                                    @NonNull MouseCursorView cursorView);
    }

    public static final class EngineDescriptor {
        private final String id;
        private final String displayName;
        private final String description;
        private final EngineFactory factory;

        public EngineDescriptor(@NonNull String id,
                                @NonNull String displayName,
                                @NonNull String description,
                                @NonNull EngineFactory factory) {
            this.id = id;
            this.displayName = displayName;
            this.description = description;
            this.factory = factory;
        }

        @NonNull
        public String getId() {
            return id;
        }

        @NonNull
        public String getDisplayName() {
            return displayName;
        }

        @NonNull
        public String getDescription() {
            return description;
        }

        @NonNull
        public MouseEmulationEngine create(@NonNull AppPreferences preferences,
                                           @NonNull OverlayView overlayView,
                                           @NonNull MouseCursorView cursorView) {
            return factory.create(preferences, overlayView, cursorView);
        }

        @NonNull
        @Override
        public String toString() {
            return displayName;
        }
    }

    private static final MouseEngineRegistry DEFAULT_INSTANCE = createDefault();

    private final Map<String, EngineDescriptor> descriptors = new LinkedHashMap<>();
    private final String defaultEngineId;

    public MouseEngineRegistry(@NonNull String defaultEngineId) {
        this.defaultEngineId = defaultEngineId;
    }

    @NonNull
    public static MouseEngineRegistry getDefault() {
        return DEFAULT_INSTANCE;
    }

    @NonNull
    public static MouseEngineRegistry createDefault() {
        MouseEngineRegistry registry = new MouseEngineRegistry(DEFAULT_ENGINE_ID);
        registry.register(new EngineDescriptor(
                ENGINE_GESTURE,
                "Gesture (Default)",
                "Uses Android Accessibility Gesture API for taps and swipes",
                GestureDispatchMouseEngine::new
        ));
        registry.register(new EngineDescriptor(
                ENGINE_SHELL,
                "ADB Shell",
                "Dispatches input tap/swipe commands via local ADB (localhost:5555)",
                ShellInputDispatchMouseEngine::new
        ));
        registry.register(new EngineDescriptor(
                ENGINE_HYBRID,
                "Hybrid (Gesture + ADB)",
                "Uses Gesture API clicks with ADB fallback and rate-limited ADB scrolling",
                HybridMouseEngine::new
        ));
        registry.register(new EngineDescriptor(
                ENGINE_SHIZUKU,
                "Shizuku (Android 11+)",
                "Uses Shizuku UserService for privileged input with automatic Gesture fallback",
                ShizukuMouseEngine::new
        ));
        return registry;
    }

    public synchronized void register(@NonNull EngineDescriptor descriptor) {
        descriptors.put(descriptor.getId(), descriptor);
    }

    public synchronized boolean isRegistered(@Nullable String engineId) {
        return engineId != null && descriptors.containsKey(engineId);
    }

    @NonNull
    public synchronized List<EngineDescriptor> getDescriptors() {
        return Collections.unmodifiableList(new ArrayList<>(descriptors.values()));
    }

    @NonNull
    public synchronized EngineDescriptor resolve(@Nullable String engineId) {
        if (engineId != null) {
            EngineDescriptor exact = descriptors.get(engineId);
            if (exact != null) {
                return exact;
            }
        }
        EngineDescriptor fallback = descriptors.get(defaultEngineId);
        if (fallback != null) {
            return fallback;
        }
        if (!descriptors.isEmpty()) {
            return descriptors.values().iterator().next();
        }
        throw new IllegalStateException("No mouse engines registered in MouseEngineRegistry");
    }

    @NonNull
    public MouseEmulationEngine createEngine(@Nullable String engineId,
                                             @NonNull AppPreferences preferences,
                                             @NonNull OverlayView overlayView,
                                             @NonNull MouseCursorView cursorView) {
        return resolve(engineId).create(preferences, overlayView, cursorView);
    }

    public synchronized int indexOf(@Nullable String engineId) {
        EngineDescriptor resolved = resolve(engineId);
        int index = 0;
        for (EngineDescriptor descriptor : descriptors.values()) {
            if (descriptor.getId().equals(resolved.getId())) {
                return index;
            }
            index++;
        }
        return 0;
    }
}
