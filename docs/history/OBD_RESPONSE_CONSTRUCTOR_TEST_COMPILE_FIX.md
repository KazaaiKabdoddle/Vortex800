# Vortex800 — OBD Response Test Constructor Compile Fix

## Reported error

`Mode01PidDecoderTest.kt` failed `:app:compileDebugUnitTestKotlin` with `NAMED_PARAMETER_NOT_FOUND` because `ObdRawResponse` has no constructor parameter named `processedValue`.

## Root cause

The earlier test-only fix added `elapsedTime = 0L` but incorrectly left `processedValue = ...` in both test fixtures. `processedValue` is not an accepted constructor argument for the project's `ObdRawResponse` API. This was a test fixture mistake; it did not require production OBD changes.

## Change

Updated `app/src/test/java/com/vortex800/dash/Mode01PidDecoderTest.kt`:

- Both `ObdRawResponse` constructors now use only supported fields: `value` and `elapsedTime`.
- The ambiguous two-frame Mode 01 response test still expects `Mode01PidCommand.handler` to reject the response.
- The adapter-voltage test still expects a raw `NO DATA` response to be rejected instead of producing a voltage value.
- Test names and assertion messages were made specific to the behavior the fixture can actually prove. They no longer pretend a caller can inject a separate `processedValue` constructor argument.

No production source files, PID definitions, adapters, initialization sequence, polling cadence, UI, CSV schema, or signing configuration were changed for this compile fix.

## Verification

- Targeted static check: both constructor calls have `elapsedTime = 0L`; neither uses unsupported `processedValue` named arguments.
- Existing project static verification scripts: 315/315 checks passed (12 scripts).
- Full Gradle unit-test compilation/build: **Not tested here**. The supplied project does not include Gradle wrapper launch scripts/JAR and no system Gradle executable was available in this environment.
- Adapter, PCM, and real Silverado: **Not tested**.
