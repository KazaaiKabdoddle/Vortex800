# Vortex800 — Header Insets and App Icon Refresh

## Summary

Updated the current `Vortex800-INSETS-CONTROLLER-SAFE-CALL-FIX` project to carry forward the intended GitHub icon refresh and address header clipping at the root of the Compose screen. The change preserves the existing OBD implementation and the RPM gauge offsets.

## Exact source changes

### `app/src/main/java/com/vortex800/dash/ui/Vortex800App.kt`

- **Line 33:** Added the `statusBarsPadding` import.
- **Lines 292–300:** Changed the root `Scaffold` modifier order so the themed background is drawn behind the system-bar area, then `statusBarsPadding()` is applied before `displayCutoutPadding()` and `fillMaxSize()`. This gives the whole header a single, root-level top inset in portrait and landscape.
- **Lines 304–308:** Removed the duplicate top inset from the landscape toolbar and increased its vertical content padding from `2.dp` to `8.dp`.
- **Lines 353–356:** Removed the redundant portrait-only top inset from the header `Column`. The portrait header row already keeps `8.dp` vertical padding at lines 357–359.
- The old profile-name/test placeholder under `VORTEX800` remains absent.

### `app/src/main/res/values/styles.xml`

- **Line 9:** Added `<item name="android:windowFullscreen">false</item>` explicitly, guarding against fullscreen mode collapsing the status-bar inset.
- The manifest was inspected and has no `windowFullscreen` or `fitsSystemWindows` override.

### Adaptive launcher icon resources

- **`app/src/main/res/drawable/ic_launcher_foreground.xml`:** Carried forward the refreshed tachometer/V8 foreground from `Vortex800-GITHUB-ICON-REFRESH.zip`, with the 108 × 108 viewport, non-zero stroke widths, teal and high-contrast redline accents, and foreground artwork inside the documented centered 66 dp safe zone.
- **`app/src/main/res/drawable/ic_launcher_background.xml`:** Replaced the previous background with a 108 × 108 VectorDrawable with a dark base and subtle bezel rings. It remains a vector resource with non-zero stroke widths, matching the requested launcher resource checks.
- `ic_launcher.xml`, `ic_launcher_round.xml`, and the manifest icon references still point to these drawables through the adaptive-icon resources.

## Files changed

Application/resources:

- `app/src/main/java/com/vortex800/dash/ui/Vortex800App.kt`
- `app/src/main/res/values/styles.xml`
- `app/src/main/res/drawable/ic_launcher_foreground.xml`
- `app/src/main/res/drawable/ic_launcher_background.xml`

Verification scripts:

- Updated `scripts/verify_phase6.py` to validate the new root inset strategy and refreshed icon palette.
- Added `scripts/verify_header_icon_fix.py` for specific inset, fullscreen, vector viewport, stroke-width, safe-zone, and adaptive-icon linkage checks.

`MainActivity.kt` was reviewed but not changed because it already calls `WindowCompat.enableEdgeToEdge(window)` in `onCreate()` (line 18). `AndroidManifest.xml` was reviewed but not changed because it has no conflicting fullscreen/fitsSystemWindows attribute. No OBD source files were modified.

## Protected behavior

No changes to the J1850 VPW handshake, Mode 22 PIDs, CSV logger, voice-alert logic, RPM gauge offsets (`-5.dp` title / `26.dp` readout), or portrait/landscape dashboard arrangement logic. The layout change is limited to applying the top system-bar inset at the root and providing at least 8 dp of header breathing room.

## Verification performed

- `scripts/verify_phase2.py`: **26/26 passed**
- `scripts/verify_phase3.py`: **40/40 passed**
- `scripts/verify_phase4.py`: **36/36 passed**
- `scripts/verify_phase6.py`: **39/39 passed**
- `scripts/verify_compile_fix.py`: **12/12 passed**
- `scripts/verify_header_icon_fix.py`: **27/27 passed**
- Parsed **7 resource XML files** plus `AndroidManifest.xml` successfully.
- ZIP archive integrity checked after packaging.

These are static/source/resource checks. A full Gradle build and live-device launcher/header test were not run in this environment because this project archive does not include `gradlew`/`gradlew.bat` and no system `gradle` executable is available. For a definitive launcher refresh test, build in Android Studio and fresh-install the APK; Android launchers may retain cached icons for an already-installed app.
