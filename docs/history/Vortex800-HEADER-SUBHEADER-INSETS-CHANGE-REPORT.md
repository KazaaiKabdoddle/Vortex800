# Vortex800 — Header Placeholder and Status-Bar Insets Fix

## Requested changes

1. Removed the placeholder `test` text label from the `Vortex800App.kt` dashboard header. The vehicle description remains directly beneath the `VORTEX800` title.
2. Applied `WindowInsets.safeDrawing.only(WindowInsetsSides.Top)` padding to the top-header container in both portrait and landscape layouts so the title and top-right controls clear the Android status bar.

## Scope

- Application source change is limited to `app/src/main/java/com/vortex800/dash/ui/Vortex800App.kt` relative to the preceding System Bar Deprecation Fix package.
- No other application UI source files were changed.
- No OBD, transport, repository, Mode 22, CSV logger, voice-alert, gauge, or orientation-specific layout logic was changed.
- Existing RPM gauge offsets remain untouched.

## Verification performed

- Targeted header placeholder/inset checks: **4/4 passed**.
- System-bar checks: **10/10 passed**.
- Phase 2 checks: **26/26 passed**.
- Phase 3 checks: **40/40 passed**.
- Phase 4 checks: **36/36 passed**.
- Phase 6 checks: **37/37 passed**.
- Compile-fix static checks: **12/12 passed**.
- ZIP archive integrity: passed.

These are static source/resource checks. A full Android Gradle build and on-device visual check are not claimed.
