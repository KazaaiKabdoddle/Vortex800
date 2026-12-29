# Vortex800 — Unnecessary Insets Controller Safe-Call Fix

## Issue
Android Studio reported two Kotlin warnings in `KeepScreenAwake()` in `Vortex800App.kt`:

- Unnecessary safe call on the `WindowInsetsControllerCompat` receiver when restoring `isAppearanceLightStatusBars`.
- Unnecessary safe call on the `WindowInsetsControllerCompat` receiver when restoring `isAppearanceLightNavigationBars`.

## Change
Removed the redundant `?.` from those two assignments inside `onDispose`.

The assignments remain guarded by checks that the corresponding saved Boolean values are non-null. Kotlin has already established that `insetsController` is non-null on those guarded paths, so direct property assignment is correct and removes the warnings.

## Scope
- Modified application source: `app/src/main/java/com/vortex800/dash/ui/Vortex800App.kt` only.
- No OBD transport, J1850 VPW handshake, Mode 22 PID, CSV logger, voice-alert, gauge, or dashboard-layout code was changed.
- No other application UI or OBD source files were modified.

## Verification
Static verification scripts are run against this project package. These are source/requirements checks and do not replace a full Android Gradle build or device test. Confirm the two warnings are gone by running `:app:compileDebugKotlin` in Android Studio.
