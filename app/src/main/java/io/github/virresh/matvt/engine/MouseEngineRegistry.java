package io.github.virresh.matvt.engine;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.virresh.matvt.engine.impl.GestureDispatchMouseEngine;
import io.github.virresh.matvt.engine.impl.HybridMouseEngine;
import io.github.virresh.matvt.engine.impl.MouseEmulationEngine;
import io.github.virresh.matvt.engine.impl.ShellInputDispatchMouseEngine;
import io.github.virresh.matvt.engine.impl.ShizukuMouseEngine;
import io.github.virresh.matvt.engine.shizuku.ShizukuUserServiceClient;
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
 *         factory lambda, declared {@link EngineRequirement}s, and optional
 *         {@link AvailabilityCheck}.</li>
 * </ol>
 * Both {@code GuiActivity} and {@code MouseEventService} discover engines, filter unavailable
 * backends, and show only required permission setup dynamically from this registry.
 */
public class MouseEngineRegistry {

    public static final String ENGINE_GESTURE = "gesture";
    public static final String ENGINE_SHELL = "shell";
    public static final String ENGINE_HYBRID = "hybrid";
    public static final String ENGINE_SHIZUKU = "shizuku";
    public static final String DEFAULT_ENGINE_ID = ENGINE_GESTURE;

    /**
     * Permissions and system capabilities an engine relies on, used by {@code GuiActivity}
     * to display only the setup controls relevant to the selected engine.
     */
    public enum EngineRequirement {
        ACCESSIBILITY_SERVICE,
        OVERLAY_PERMISSION,
        SHIZUKU_PERMISSION,
        ADB_DEBUGGING
    }

    @FunctionalInterface
    public interface EngineFactory {
        @NonNull
        MouseEmulationEngine create(@NonNull AppPreferences preferences,
                                    @NonNull OverlayView overlayView,
                                    @NonNull MouseCursorView cursorView);
    }

    @FunctionalInterface
    public interface AvailabilityCheck {
        boolean isAvailable(@NonNull Context context);
    }

    public static final class EngineDescriptor {
        private final String id;
        private final String displayName;
        private final String description;
        private final EngineFactory factory;
        private final Set<EngineRequirement> requirements;
        private final AvailabilityCheck availabilityCheck;

        public EngineDescriptor(@NonNull String id,
                                @NonNull String displayName,
                                @NonNull String description,
                                @NonNull EngineFactory factory) {
            this(id, displayName, description, factory,
                    EnumSet.of(EngineRequirement.ACCESSIBILITY_SERVICE, EngineRequirement.OVERLAY_PERMISSION),
                    context -> true);
        }

        public EngineDescriptor(@NonNull String id,
                                @NonNull String displayName,
                                @NonNull String description,
                                @NonNull EngineFactory factory,
                                @NonNull Set<EngineRequirement> requirements,
                                @NonNull AvailabilityCheck availabilityCheck) {
            this.id = id;
            this.displayName = displayName;
            this.description = description;
            this.factory = factory;
            this.requirements = requirements.isEmpty()
                    ? Collections.emptySet()
                    : Collections.unmodifiableSet(EnumSet.copyOf(requirements));
            this.availabilityCheck = availabilityCheck;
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
        public Set<EngineRequirement> getRequirements() {
            return requirements;
        }

        public boolean requires(@NonNull EngineRequirement requirement) {
            return requirements.contains(requirement);
        }

        public boolean isAvailable(@NonNull Context context) {
            return availabilityCheck.isAvailable(context);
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
                GestureDispatchMouseEngine::new,
                EnumSet.of(EngineRequirement.ACCESSIBILITY_SERVICE, EngineRequirement.OVERLAY_PERMISSION),
                context -> true
        ));
        registry.register(new EngineDescriptor(
                ENGINE_SHELL,
                "ADB Shell",
                "Dispatches input tap/swipe commands via local ADB (localhost:5555)",
                ShellInputDispatchMouseEngine::new,
                EnumSet.of(EngineRequirement.ACCESSIBILITY_SERVICE,
                        EngineRequirement.OVERLAY_PERMISSION,
                        EngineRequirement.ADB_DEBUGGING),
                context -> true
        ));
        registry.register(new EngineDescriptor(
                ENGINE_HYBRID,
                "Hybrid (Gesture + ADB)",
                "Uses Gesture API clicks with ADB fallback and rate-limited ADB scrolling",
                HybridMouseEngine::new,
                EnumSet.of(EngineRequirement.ACCESSIBILITY_SERVICE,
                        EngineRequirement.OVERLAY_PERMISSION,
                        EngineRequirement.ADB_DEBUGGING),
                context -> true
        ));
        registry.register(new EngineDescriptor(
                ENGINE_SHIZUKU,
                "Shizuku (Android 11+)",
                "Uses Shizuku UserService for privileged input with automatic Gesture fallback",
                ShizukuMouseEngine::new,
                EnumSet.of(EngineRequirement.ACCESSIBILITY_SERVICE,
                        EngineRequirement.OVERLAY_PERMISSION,
                        EngineRequirement.SHIZUKU_PERMISSION),
                ShizukuUserServiceClient::isShizukuInstalled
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

    /**
     * Returns engines available on the current device. If {@code currentlySelectedId} matches
     * a registered engine, it is kept visible even if temporarily unavailable so the UI reflects
     * the saved preference cleanly.
     */
    @NonNull
    public synchronized List<EngineDescriptor> getAvailableDescriptors(@NonNull Context context,
                                                                       @Nullable String currentlySelectedId) {
        List<EngineDescriptor> available = new ArrayList<>();
        for (EngineDescriptor descriptor : descriptors.values()) {
            if (descriptor.isAvailable(context) || descriptor.getId().equals(currentlySelectedId)) {
                available.add(descriptor);
            }
        }
        return Collections.unmodifiableList(available);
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
        return indexOf(new ArrayList<>(descriptors.values()), engineId);
    }

    public int indexOf(@NonNull List<EngineDescriptor> list, @Nullable String engineId) {
        EngineDescriptor resolved = resolve(engineId);
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).getId().equals(resolved.getId())) {
                return i;
            }
        }
        return 0;
    }
}
