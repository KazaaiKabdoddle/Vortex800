# Vortex800 — Engine RPM Label Vertical Spacing Fix

## Change made

- Updated only `app/src/main/java/com/vortex800/dash/ui/GaugeComponents.kt` in the application source.
- Applied a `-5.dp` visual vertical offset to the analog gauge title only when its PID is `PidType.RPM`. The title moves slightly upward so **ENGINE RPM** clears the upper tachometer arc.
- All other analog gauge titles retain their existing position.
- No gauge dimensions, Canvas/arc drawing, ticks, needle, values, typography, colors, widget coordinates, other panels, OBD/VPW communications, Mode 22 logic, CSV logging, voice alerts, or orientation rules were changed.

## Validation performed

- Confirmed the Compose `offset` import is present.
- Confirmed the RPM-only `-5.dp` offset is on the analog gauge title modifier.
- Confirmed the gauge Canvas and needle drawing block are unchanged from the package baseline.
- Confirmed the source package still contains the previous Phase 6 and prior feature files.
- ZIP integrity checked after packaging.

## Verification limits

A full Android Gradle build and a visual check on the phone were not run here. Build and inspect the RPM label in Android Studio/device to confirm the final spacing at your display density.
