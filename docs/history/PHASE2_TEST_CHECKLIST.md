# Vortex800 Phase 2 — Manual Verification Checklist

## Source/package identity

- [ ] Gradle project name is `Vortex800`.
- [ ] Android namespace and application ID are `com.vortex800.dash`.
- [ ] Installed app/launcher label is `Vortex800`.
- [ ] No `com.trailcore.*` Kotlin package declarations remain.

## Simulator

- [ ] Launch the app without connecting an adapter.
- [ ] Tap **Start Simulator Mode**; default sensor rows begin fluctuating and each says `SIMULATED · desk test only`.
- [ ] Confirm RPM, speed, coolant, voltage, both banks of trims, MAF, and the remaining Phase 1 PIDs display values.
- [ ] Confirm DTC reads/clears are blocked in simulator mode.
- [ ] Tap **Stop Simulator** and confirm readings return to waiting state.

## Bluetooth SPP

- [ ] Pair the adapter in Android settings.
- [ ] Tap **Load paired Bluetooth adapters** and grant Android 12+ Nearby Devices / Connect and Scan permissions.
- [ ] Select the adapter and verify status progression: Connecting → Initializing VPW → Connected, or a readable Error.
- [ ] Verify the adapter receives `ATZ`, `ATE0`, `ATL0`, `ATSP2` semantics through the API's command objects, in the specified exact order. Confirm there is at least 50 ms after each completed command before the next begins.
- [ ] Check real PCM responses separately from `No data`; unsupported PIDs must never display synthetic numbers.

## Wi-Fi TCP

- [ ] Connect using `192.168.0.10` / `35000`, or enter your adapter's own address.
- [ ] Verify the same J1850 VPW handshake and serialized polling path.
- [ ] Disconnect the adapter or socket and check readable Error status and optional reconnect behavior.

## DTCs

- [ ] Read stored codes and record the result before considering a clear.
- [ ] Cancel the Mode 04 confirmation once to verify it sends nothing.
- [ ] Only on a real PCM, confirm the dialog and then re-read codes to see the actual PCM result.

## Validation note

The bundled verifier does source/static assertions only. Complete this device checklist after Gradle sync/build and on the actual adapter/bench PCM before treating the feature as hardware-verified.
