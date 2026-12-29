# Contributing to MATVT

Thanks for helping improve MATVT! This guide covers the unified mouse engine architecture, how to add a new mouse backend, and how to run the test suite.

## Unified Mouse Engine Architecture

All mouse implementations share a single core state machine and plug into the app through a central registry:

- **`MouseEmulationEngine`** (`engine/impl/MouseEmulationEngine.java`): Contract invoked by `MouseEventService` (`init`, `updateFromPreferences`, `perform`, `destroy`).
- **`BaseEngine`** (`engine/impl/BaseEngine.java`): Template Method base class implementing all shared behavior:
  - Operating modes (`DPAD`, `MOUSE`, `SCROLL`)
  - Boss key handling (disabled, 3-way toggle, or 800ms long-press with 250ms repeat-stream coalescing for remotes that emit discrete DOWN/UP pairs)
  - `KEYCODE_INFO` shortcut and configurable confirm key
  - Smooth cursor movement with momentum acceleration, bordered vs. wrap-around movement, and 10s auto-hide
  - Bordered edge-scrolling, color-key scrolling, screen-bounds coordinate clamping, and optional scroll cooldown rate-limiting
  - Toast feedback respecting `hideToasts`
- **`MouseEngineRegistry`** (`engine/MouseEngineRegistry.java`): Central registry of all available engines. Both `GuiActivity` (Mouse Engine dropdown) and `MouseEventService` (instantiation and runtime hot-swapping) discover engines dynamically from this registry.

### Built-in Engines

| Engine ID | Class | Mechanism |
|---|---|---|
| `gesture` | `GestureDispatchMouseEngine` | Android Accessibility `dispatchGesture` API (default, no ADB/Shizuku needed) |
| `shell` | `ShellInputDispatchMouseEngine` | Local ADB `shell:input` via `LocalAdbCommandExecutor` with scroll cooldown |
| `hybrid` | `HybridMouseEngine` | Accessibility Gesture click with automatic ADB fallback on cancellation + rate-limited ADB scrolling |
| `shizuku` | `ShizukuMouseEngine` | Shizuku `UserService` privileged input for Android 11–16+ with automatic Gesture fallback |

## Adding a New Mouse Implementation

1. **Create a subclass of `BaseEngine`** in `io.github.virresh.matvt.engine.impl`:
   ```java
   public class MyCustomMouseEngine extends BaseEngine {
       public MyCustomMouseEngine(@NonNull AppPreferences appPreferences,
                                  @NonNull OverlayView overlayView,
                                  @NonNull MouseCursorView cursorView) {
           super(appPreferences, overlayView, cursorView);
       }

       @Override
       protected void onClick(@NonNull ScreenPoint point, long pressDurationMs) {
           // Dispatch click at (point.intX(), point.intY())
       }

       @Override
       protected void onScroll(@NonNull ScreenPoint start, @NonNull ScreenPoint end, long durationMs) {
           // Dispatch swipe from start to end over durationMs
       }
   }
   ```
   Optional hooks you can override on `BaseEngine`:
   - `onEdgeScroll(start, end, durationMs)` — defaults to `onScroll(...)`
   - `onDrag(start, end, pressDurationMs)` — invoked when the pointer moved while confirm key was held
   - `onEngineInit(service)` / `onEngineDestroy()` / `onPreferencesUpdated(prefs)` — lifecycle hooks
   - `getScrollDurationMs()` / `getScrollCooldownMs(swipeDurationMs)` — backend-specific timing and queue throttling

2. **Register it in `MouseEngineRegistry.createDefault()`**:
   ```java
   registry.register(new EngineDescriptor(
           "my_engine",
           "My Custom Engine",
           "Short description of this backend",
           MyCustomMouseEngine::new
   ));
   ```
   No changes to `GuiActivity`, `MouseEventService`, or XML arrays are required.

3. **Add unit tests** for your engine using `FakeEngineScheduler`, `TestKeyEvents`, and `RecordingFeedbackNotifier` (see `GestureDispatchMouseEngineTest` or `ShizukuMouseEngineTest` for examples).

## Building and Running Tests

```bash
# Run all JVM + Robolectric unit tests
./gradlew testDebugUnitTest

# Build debug APK (output: app/build/outputs/apk/debug/app-debug.apk)
./gradlew assembleDebug

# Build and install directly onto a running emulator / connected TV
./gradlew installDebug

# Full verification (matches CI)
./gradlew testDebugUnitTest assembleDebug assembleRelease
```
