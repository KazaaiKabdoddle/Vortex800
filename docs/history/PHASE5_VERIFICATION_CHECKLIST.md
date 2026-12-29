# Vortex800 Phase 5 — Verification Checklist

## Android Studio build

- [ ] Open the project and sync using the existing AGP 9.x / Gradle 9.5 configuration.
- [ ] Confirm `:app:assembleDebug` succeeds with the existing `compileSdk = 37` configuration.

## Portrait regression

- [ ] Confirm all seven default dashboard panels remain in their previous portrait positions and sizes.
- [ ] Drag and resize a panel in Portrait; verify only portrait geometry changes and its Landscape position remains intact.
- [ ] Confirm portrait scrolling, toolbar, bottom navigation, colors/themes, simulator, audio alerts, CSV recording/export, and DTC screens behave as before.
- [ ] Open a previously saved JSON profile created before Phase 5; verify absent nullable landscape fields load without a profile migration/error.

## Landscape layout and gestures

- [ ] Rotate to Landscape and confirm the RPM dial is on the left, with the other six default gauges arranged in three columns by two rows on the right.
- [ ] Check that no default gauge extends past the bottom or right edge on the device's safe canvas.
- [ ] Rotate a legacy profile with all landscape fields absent; confirm it receives a centered multi-column automatic layout.
- [ ] Enter Edit Mode and drag a widget; confirm its Landscape position updates without changing its portrait position.
- [ ] Resize a widget using the lower-right handle; confirm only Landscape width/height change.
- [ ] Toggle Snap-to-Grid and verify it still applies in Landscape.
- [ ] Open the panel gear editor in Landscape; confirm PID/style/color/threshold edits apply to the original widget.

## Insets and compact controls

- [ ] Check Landscape on a display with a camera cutout/notch; verify the canvas is horizontally centered inside the safe area.
- [ ] Confirm the compact toolbar is a single row and its existing controls remain reachable (horizontally scroll the row if needed).
- [ ] Confirm bottom navigation remains clickable and the smaller navigation height gives the gauge canvas more vertical room.
- [ ] Confirm the portrait toolbar and bottom navigation dimensions look unchanged.

## Unchanged vehicle behavior

- [ ] Confirm no differences to the exact `ATZ` → `ATE0` → `ATL0` → `ATSP2` handshake or the 50 ms serialized command cooldown.
- [ ] Confirm Mode 22 polling, active-PID selection, Simulator Mode values, voice alerts, and CSV logger behavior remain unchanged.
