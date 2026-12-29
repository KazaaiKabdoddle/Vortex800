# Vortex800 — System-Bar Deprecation Cleanup

## Summary

Modernized the Android system-bar handling that produced deprecation warnings in `Vortex800App.kt`. The fix removes direct use of deprecated `Window.statusBarColor`, `Window.navigationBarColor`, `View.systemUiVisibility`, and the legacy `SYSTEM_UI_FLAG_LIGHT_*` constants.

## Changes

### `app/src/main/java/com/vortex800/dash/MainActivity.kt`

- Added `WindowCompat.enableEdgeToEdge(window)` during activity creation.
- The app content now draws behind transparent system bars. Existing Compose safe-drawing insets continue to protect the dashboard, navigation bar, and landscape chrome from system UI overlap.

### `app/src/main/java/com/vortex800/dash/ui/Vortex800App.kt`

- Replaced legacy status/navigation icon flags with `WindowInsetsControllerCompat`.
- Preserved the Daylight High-Contrast theme's dark system-bar icons and light icons for the other themes.
- Restores the previous system-bar icon appearance when the composable effect is disposed.
- Preserved Drive Mode's `FLAG_KEEP_SCREEN_ON` behavior.

### Explicitly untouched

- OBD transport, Bluetooth/Wi-Fi adapter behavior, and the four-command SAE J1850 VPW initialization sequence.
- Mode 01 / Mode 22 PID handling and polling.
- CSV logging/export, threshold alerts, and voice alerts.
- Gauge drawing, needle animation, RPM label position, portrait/landscape dashboard coordinates, profiles, and DTC behavior.

## Verification performed

- `verify_system_bars.py`: **10/10 static checks passed**.
- Existing Phase 2: **26/26**.
- Existing Phase 3: **40/40**.
- Existing Phase 4: **36/36**.
- Existing Phase 6: **37/37**.
- Existing compile-fix checks: **12/12**.
- Manifest/resource and version-catalog parsing checks embedded in the existing verification scripts passed.
- Standalone Kotlin parser scan found no syntax/`expecting` diagnostics in the two edited Kotlin files. It was run without the Android/Compose dependency classpath and therefore is not a successful Kotlin type-check.
- ZIP archive integrity checked after packaging.

## Validation limits

A full Android Gradle build, APK installation, and visual device checks were not run in this environment: no Gradle executable or configured Android SDK is available. Validate on the phone after building in Android Studio, especially status/navigation bar icon contrast in the Daylight and dark themes and the portrait/landscape safe insets.
