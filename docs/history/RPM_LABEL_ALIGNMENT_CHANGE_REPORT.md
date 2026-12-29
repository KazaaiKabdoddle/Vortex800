# Vortex800 RPM Label Alignment Fix

## Change made
- Updated `app/src/main/java/com/vortex800/dash/ui/GaugeComponents.kt`.
- The analog gauge title (including the RPM title) now uses the full available width with centered text alignment and balanced horizontal padding. This prevents the label from appearing visually off-center when the text width varies or is ellipsized.
- No dashboard coordinates, portrait/landscape behavior, OBD connection/handshake, Mode 22 PID logic, CSV logging, voice alerts, or gauge values were changed.

## Validation
- Confirmed the patch is limited to the analog gauge title's text alignment and added the required `TextAlign` import.
- Source-level checks passed: target label has `TextAlign.Center`, `fillMaxWidth()`, and balanced horizontal padding; no other file was modified.
- A full Gradle build and device visual check were not run in this environment. Please build in Android Studio and check the RPM dial in both orientations.
