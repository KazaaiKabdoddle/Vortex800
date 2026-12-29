# Vortex800 Phase 5 — Landscape-Only Dashboard Layout Fix

## Scope

This is a surgical landscape layout patch based on the Phase 4 AGP 9 compile-fix source tree. Only four application source files changed:

- `app/src/main/java/com/vortex800/dash/model/DashboardWidget.kt`
- `app/src/main/java/com/vortex800/dash/model/DashboardProfile.kt`
- `app/src/main/java/com/vortex800/dash/ui/DashboardScreen.kt`
- `app/src/main/java/com/vortex800/dash/ui/Vortex800App.kt`

No OBD transport/repository/polling code, Mode 22 commands, gauge rendering component logic, theme/color implementation, threshold-alert manager, CSV logger, manifest, or Gradle configuration was modified.

## Changes

### Independent layout coordinates

- Added nullable, default-null landscape fields to the serializable `DashboardWidget`: `landscapeXOffsetDp`, `landscapeYOffsetDp`, `landscapeWidthDp`, and `landscapeHeightDp`.
- Legacy JSON profiles remain decodable because every new serialized field has a constructor default of `null`.
- Populated independent landscape coordinates for the seven built-in Silverado panels. The RPM dial sits at the left; six smaller panels use an evenly spaced three-column/two-row arrangement on the right.
- `DashboardScreen` detects `Configuration.ORIENTATION_LANDSCAPE` using `LocalConfiguration.current`.
- Portrait continues to use the original `xOffsetDp`, `yOffsetDp`, `widthDp`, and `heightDp` values and the existing vertical scrolling/canvas path.
- Landscape renders and edits only the landscape coordinates. Drag/resize updates copy the source widget and set only `landscape*` fields, preserving portrait geometry byte-for-byte at the field level.
- Profiles without landscape geometry receive an in-bounds, centered multi-column auto-layout; automatic positions are not written into the profile just by rendering.

### Landscape window insets and compact chrome

- The root `Scaffold` remains full-size and applies `displayCutoutPadding()` only in landscape.
- Landscape uses explicit top and bottom `WindowInsets.safeDrawing` padding. The canvas fills the remaining visible area and uses the safe width provided by the root cutout inset.
- Landscape top chrome is condensed to one horizontally scrollable row containing the existing vehicle/profile status, Simulator switch, Drive/Edit switch, Snap toggle, REC/STOP, CSV export, voice mute, and Profiles controls.
- Landscape bottom navigation is reduced to a 64 dp content height while retaining the navigation items and their actions. Required bottom safe-drawing inset remains applied.
- Portrait keeps the prior top bar, navigation sizing, and Scaffold content-inset behavior.

## Regression verification performed

- Phase 2 static checks: **26/26 passed**.
- Phase 3 static checks: **40/40 passed**.
- Phase 4 static checks: **36/36 passed**.
- Prior AGP/compile fix checks: **12/12 passed**.
- Targeted Phase 5 static requirements, model/default layout checks, orientation/inset checks, and source-scope diff checks passed.
- Kotlin compiler parser scan reported no syntax/`expecting` diagnostics for the four edited Kotlin files. This scan lacked Android/Compose/dependency classpaths and is not a full Kotlin type-check.
- ZIP archive integrity passed.

## Verification limits

A full Android Gradle build, device installation, physical landscape/cutout testing, and direct gesture testing were not run in this environment because a configured Android SDK and usable Gradle executable are unavailable here. Validate both orientations on the device after syncing/building in Android Studio. The patch does not claim device-level verification.
