# Vortex800 Phase 8 — GraphsScreen Kotlin Compile Fix

## Summary

Fixed the four Kotlin compiler errors reported in `GraphsScreen.kt`. This is a narrowly scoped compile correction to the Phase 8 Graphs tab.

## Root causes and corrections

1. **Display-unit preference lookup passed the wrong type.**
   - `DisplayUnitPreferenceStore.speedUnit(widgetId: String)` and `temperatureUnit(widgetId: String)` both require a widget ID string.
   - The previous code used `speedWidget?.let(unitStore::speedUnit)` and `coolantWidget?.let(unitStore::temperatureUnit)`, which passed a `DashboardWidget` object.
   - Changed both calls to use the nullable widget ID: `speedWidget?.id?.let(unitStore::speedUnit)` and `coolantWidget?.id?.let(unitStore::temperatureUnit)`. Existing per-widget preferences and the MPH / °F fallback defaults are preserved.

2. **The graph-card composables referenced `paused` outside its scope.**
   - `paused` is collected inside `GraphsScreen`; `StackedSensorGraphCard` and `OverlaySensorGraphCard` are separate composables and cannot capture that local variable.
   - Added an explicit `paused: Boolean` parameter to both cards and passed the existing state into both call sites. Their `END` / `NOW` labels now compile while retaining the same pause display behavior.

## Files changed

- `app/src/main/java/com/vortex800/dash/ui/GraphsScreen.kt` — compile fix only.
- `scripts/verify_graphs_compile_fix.py` — six focused static regression checks for the two widget-ID lookups, both pause-state parameters/call sites, and both `END` / `NOW` markers.
- `docs/PHASE8_GRAPHS_COMPILE_FIX_REPORT.md` — this change record.

No other application source file was changed.

## Protected functionality

The Phase 8 baseline files were compared against the corrected package. The following remain unchanged: OBD polling and repository StateFlows, VPW initialization (`ATZ` → `ATE0` → `ATL0` → `ATSP2`), the 50 ms serialized command cooldown, Wi-Fi/Bluetooth transports, Mode 01/22 decoders, voltage thresholds, DTC exporter, and trip CSV logger. The Graphs tab still consumes the existing repository sensor flows and ViewModel history only.

## Verification

- Focused GraphsScreen compile-fix checks: **6/6 passed**.
- All project static verification scripts: **421/421 passed across 17 scripts**.
- Full Gradle/Kotlin Android build: **Not run here**. The supplied source snapshot has `gradle-wrapper.properties` but no `gradlew`, `gradlew.bat`, or `gradle-wrapper.jar`, and no standalone Gradle executable is available in this environment.
- Android Studio build on the user's machine: **Required**.
- Phone UI, live adapter, and Silverado testing: **Not performed as part of this compile-only correction**.

## Recovery

The original Phase 8 source archive is preserved separately as `Vortex800-BEFORE-GRAPHS-COMPILE-FIX.zip`. The corrected source is packaged as `Vortex800-PHASE8-GRAPHS-COMPILE-FIX.zip`.
