# Contributing to Vortex800

Thank you for your interest in contributing to **Vortex800**! Whether you are adding verified GM Mode 22 PIDs, building new gauge styles, or improving adapter compatibility across 1996–2007 SAE J1850 VPW vehicles, your contributions are welcome.

## Ground Rules & Architecture Standards

Because Vortex800 communicates with legacy **SAE J1850 VPW / GM Class 2 (10.4 kbps)** controllers (such as the GM P01 and P59 PCMs), all pull requests must respect these core invariants:

1. **Preserve the J1850 VPW Handshake & Bus Timing:**
   - Keep the explicit `ATZ` → `ATE0` → `ATL0` → `ATSP2` initialization sequence intact.
   - Maintain serialized command execution with the **50 ms inter-command cooldown** so slow 10.4 kbps VPW adapters do not overflow (`BUFFER FULL` or `BUS BUSY`).
   - Only poll PIDs that are actively displayed on the current Dashboard or selected on the Graphs tab.
2. **Physical Header Framing for GM Mode 22:**
   - Enhanced GM Mode 22 requests must switch to the physical PCM header (`ATSH 6C 10 F1`), validate the `6C F1 10` response prefix, and restore the functional header (`ATSH 68 6A F1`) afterward.
3. **Never Fabricate Sensor Readings:**
   - If a PCM calibration or adapter does not support a PID or returns `NO DATA` / negative response (`7F 22 ...`), expose it cleanly as **`No data`**—never substitute `0` or estimated values.
4. **Verify Scaling Formulas:**
   - Any new Mode 01 or GM Mode 22 PID must include unit tests in `app/src/test/java/com/vortex800/dash/` verifying exact hex-to-engineering-unit decoding and malformed-frame rejection.

## Local Development Setup

1. **Clone the repository:**
   ```bash
   git clone https://github.com
   cd Vortex800
   ```
2. **Open in Android Studio:**
   - Ensure **JDK 17** and **Android SDK Platform 37** are installed.
   - Sync Gradle (`Gradle 9.9.4` / `AGP 9.3.1`).
3. **Run Tests & Debug Build:**
   ```bash
   ./gradlew test assembleDebug
   ```
   *(On Windows PowerShell, use `.\gradlew.bat test assembleDebug`.)*

## How to Submit Changes

1. **Fork the repository** and create a focused branch from `main` (e.g., `feat/add-p59-trans-temp` or `fix/wifi-port-timeout`).
2. **Test your changes** using built-in **Simulator Mode** and, when modifying protocol or PID decoders, on a real **SAE J1850 VPW** vehicle or bench PCM.
3. **Run the unit test suite** (`./gradlew test`) and verify there are no new compiler warnings.
4. **Open a Pull Request** describing:
   - What changed and why.
   - Which vehicle year, engine, PCM (e.g., 2000 Silverado 5.3L LM7 / P01), and OBD-II adapter were used for verification.

## Reporting Issues & Sharing Verified PIDs

When opening a GitHub Issue for a vehicle quirk or new GM Mode 22 DID:
- Include your **vehicle year, model, engine, and PCM type** (e.g., 2000 Silverado 1500 · 5.3L LM7 · P01).
- Include your **OBD-II adapter model** and connection type (Bluetooth SPP or Wi-Fi TCP).
- Attach a **Vortex800 CSV trip log** or **DTC `.txt` diagnostic report** showing the raw hex adapter frames if available.
