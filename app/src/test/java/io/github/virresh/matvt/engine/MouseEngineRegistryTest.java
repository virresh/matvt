package io.github.virresh.matvt.engine;

import org.junit.Before;
import org.junit.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import io.github.virresh.matvt.engine.impl.GestureDispatchMouseEngine;
import io.github.virresh.matvt.engine.impl.HybridMouseEngine;
import io.github.virresh.matvt.engine.impl.MouseEmulationEngine;
import io.github.virresh.matvt.engine.impl.ShellInputDispatchMouseEngine;
import io.github.virresh.matvt.engine.impl.ShizukuMouseEngine;
import io.github.virresh.matvt.helper.AppPreferences;
import io.github.virresh.matvt.view.MouseCursorView;
import io.github.virresh.matvt.view.OverlayView;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;

/**
 * Unit tests for {@link MouseEngineRegistry} verifying built-in engine resolution,
 * safe fallback behavior, and pluggable registration of custom engines.
 */
public class MouseEngineRegistryTest {

    @Mock private AppPreferences mockPreferences;
    @Mock private OverlayView mockOverlayView;
    @Mock private MouseCursorView mockCursorView;

    @Before
    public void setUp() {
        MockitoAnnotations.openMocks(this);
    }

    @Test
    public void defaultRegistryContainsAllBuiltInEngines() {
        MouseEngineRegistry registry = MouseEngineRegistry.createDefault();

        assertEquals(4, registry.getDescriptors().size());
        assertTrue(registry.isRegistered(MouseEngineRegistry.ENGINE_GESTURE));
        assertTrue(registry.isRegistered(MouseEngineRegistry.ENGINE_SHELL));
        assertTrue(registry.isRegistered(MouseEngineRegistry.ENGINE_HYBRID));
        assertTrue(registry.isRegistered(MouseEngineRegistry.ENGINE_SHIZUKU));
        assertFalse(registry.isRegistered("unknown_engine"));
    }

    @Test
    public void createEngineInstantiatesMatchingImplementation() {
        MouseEngineRegistry registry = MouseEngineRegistry.createDefault();

        assertTrue(registry.createEngine(MouseEngineRegistry.ENGINE_GESTURE, mockPreferences, mockOverlayView, mockCursorView)
                instanceof GestureDispatchMouseEngine);
        assertTrue(registry.createEngine(MouseEngineRegistry.ENGINE_SHELL, mockPreferences, mockOverlayView, mockCursorView)
                instanceof ShellInputDispatchMouseEngine);
        assertTrue(registry.createEngine(MouseEngineRegistry.ENGINE_HYBRID, mockPreferences, mockOverlayView, mockCursorView)
                instanceof HybridMouseEngine);
        assertTrue(registry.createEngine(MouseEngineRegistry.ENGINE_SHIZUKU, mockPreferences, mockOverlayView, mockCursorView)
                instanceof ShizukuMouseEngine);
    }

    @Test
    public void unknownOrNullEngineIdFallsBackToDefaultEngine() {
        MouseEngineRegistry registry = MouseEngineRegistry.createDefault();

        assertEquals(MouseEngineRegistry.DEFAULT_ENGINE_ID, registry.resolve(null).getId());
        assertEquals(MouseEngineRegistry.DEFAULT_ENGINE_ID, registry.resolve("nonexistent").getId());
        assertEquals(0, registry.indexOf("nonexistent"));
    }

    @Test
    public void customEngineCanBeRegisteredAndResolved() {
        MouseEngineRegistry registry = MouseEngineRegistry.createDefault();
        MouseEmulationEngine customEngine = mock(MouseEmulationEngine.class);

        registry.register(new MouseEngineRegistry.EngineDescriptor(
                "uinput",
                "Virtual uinput",
                "Custom Linux uinput engine",
                (prefs, ov, cv) -> customEngine
        ));

        assertTrue(registry.isRegistered("uinput"));
        assertEquals(4, registry.indexOf("uinput"));
        assertSame(customEngine, registry.createEngine("uinput", mockPreferences, mockOverlayView, mockCursorView));
    }

    @Test
    public void getAvailableDescriptorsFiltersUnavailableEnginesUnlessCurrentlySelected() {
        android.content.Context mockContext = mock(android.content.Context.class);
        MouseEngineRegistry registry = new MouseEngineRegistry("always");
        MouseEmulationEngine dummy = mock(MouseEmulationEngine.class);

        registry.register(new MouseEngineRegistry.EngineDescriptor(
                "always", "Always", "Always available",
                (p, ov, cv) -> dummy,
                java.util.EnumSet.of(MouseEngineRegistry.EngineRequirement.ACCESSIBILITY_SERVICE),
                ctx -> true
        ));
        registry.register(new MouseEngineRegistry.EngineDescriptor(
                "optional", "Optional", "Only when companion app installed",
                (p, ov, cv) -> dummy,
                java.util.EnumSet.of(MouseEngineRegistry.EngineRequirement.SHIZUKU_PERMISSION),
                ctx -> false
        ));

        java.util.List<MouseEngineRegistry.EngineDescriptor> defaultAvailable =
                registry.getAvailableDescriptors(mockContext, "always");
        assertEquals(1, defaultAvailable.size());
        assertEquals("always", defaultAvailable.get(0).getId());

        // Kept visible if already stored as the selected engine
        java.util.List<MouseEngineRegistry.EngineDescriptor> preservedSelection =
                registry.getAvailableDescriptors(mockContext, "optional");
        assertEquals(2, preservedSelection.size());
        assertEquals(1, registry.indexOf(preservedSelection, "optional"));
    }

    @Test
    public void builtInEnginesDeclareExpectedRequirements() {
        MouseEngineRegistry registry = MouseEngineRegistry.createDefault();

        MouseEngineRegistry.EngineDescriptor gesture = registry.resolve(MouseEngineRegistry.ENGINE_GESTURE);
        assertTrue(gesture.requires(MouseEngineRegistry.EngineRequirement.ACCESSIBILITY_SERVICE));
        assertTrue(gesture.requires(MouseEngineRegistry.EngineRequirement.OVERLAY_PERMISSION));
        assertFalse(gesture.requires(MouseEngineRegistry.EngineRequirement.ADB_DEBUGGING));
        assertFalse(gesture.requires(MouseEngineRegistry.EngineRequirement.SHIZUKU_PERMISSION));

        MouseEngineRegistry.EngineDescriptor shell = registry.resolve(MouseEngineRegistry.ENGINE_SHELL);
        assertTrue(shell.requires(MouseEngineRegistry.EngineRequirement.ACCESSIBILITY_SERVICE));
        assertTrue(shell.requires(MouseEngineRegistry.EngineRequirement.ADB_DEBUGGING));
        assertFalse(shell.requires(MouseEngineRegistry.EngineRequirement.SHIZUKU_PERMISSION));

        MouseEngineRegistry.EngineDescriptor shizuku = registry.resolve(MouseEngineRegistry.ENGINE_SHIZUKU);
        assertTrue(shizuku.requires(MouseEngineRegistry.EngineRequirement.ACCESSIBILITY_SERVICE));
        assertTrue(shizuku.requires(MouseEngineRegistry.EngineRequirement.SHIZUKU_PERMISSION));
        assertFalse(shizuku.requires(MouseEngineRegistry.EngineRequirement.ADB_DEBUGGING));
    }
}
