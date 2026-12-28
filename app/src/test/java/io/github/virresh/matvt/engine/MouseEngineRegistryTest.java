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
}
