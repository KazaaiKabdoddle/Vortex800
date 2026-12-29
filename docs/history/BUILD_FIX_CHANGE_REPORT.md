# Vortex800 — compileSdk / Gauge Smart-Cast Build Fix

## Changes

1. Updated `app/build.gradle.kts` from `compileSdk = 36` to `compileSdk = 37` to satisfy the AAR metadata requirements from the selected Compose BOM (`2026.09.00`) and Lifecycle Compose (`2.11.0`). `targetSdk = 36`, the package/application ID, and release identity (`1.0.0`, version code `4`) are unchanged.
2. Updated `app/src/main/java/com/vortex800/dash/ui/GaugeComponents.kt` to snapshot the delegated `reading.value` StateFlow property into the immutable local `currentValue` before checking nullability and comparing it with the panel's warning threshold. This avoids Kotlin's prohibited smart cast on a delegated property while preserving the previous warning behavior.

## Regression checks

- `scripts/verify_compile_fix.py`: 12/12 checks passed.
- `scripts/verify_phase2.py`: 26/26 checks passed.
- `scripts/verify_phase3.py`: 40/40 checks passed.
- `scripts/verify_phase4.py`: 36/36 checks passed.
- Release identity, AGP 9 built-in Kotlin plugin configuration, Compose/Serialization plugins, Java 17 compile options, J1850 VPW handshake, and the 50 ms serialized command cooldown were preserved.

## Build validation boundary

A full `:app:assembleDebug` was not run in this packaging environment. It has no Gradle executable, no Gradle wrapper scripts/JAR in the supplied archive, and no configured Android SDK (`ANDROID_HOME` / `ANDROID_SDK_ROOT` are unset). The project must have Android SDK Platform 37 installed (or be allowed to download it) for the selected `compileSdk = 37` configuration. Static checks are not a substitute for Android Gradle compilation.
