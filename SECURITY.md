# Security Policy

## Supported Versions

Only the latest release of **Vortex800** receives security updates and bug fixes:

| Version | Supported |
|---|---|
| `1.0.x` | ✅ Yes |
| `< 1.0.0` | ❌ No |

## Reporting a Vulnerability

If you discover a security vulnerability in **Vortex800** (such as an issue with Bluetooth/Wi-Fi socket handling, file export permissions, or JSON profile parsing), please do **not** open a public GitHub Issue.

Instead, report it privately through **GitHub Security Advisories**:
1. Go to the **Security** tab of this repository.
2. Click **Advisories** → **Report a vulnerability**.
3. Include a clear description of the issue, steps to reproduce, and the affected version.

Reports will be reviewed as promptly as possible, and a fix will be released before any public disclosure.

## Vehicle, Adapter & Network Security Notes

* **Wi-Fi OBD-II Adapters:** Most Wi-Fi ELM327-compatible dongles create an unencrypted local access point (`192.168.0.10:35000`) without internet access. Disconnect your phone from the adapter's Wi-Fi network when finished diagnosing so your device does not remain connected to an open local network.
* **Diagnostic Write Commands (Mode 04 DTC Clear):** Clearing trouble codes (`Mode 04`) resets readiness monitors and freezes/clears stored fault data on the vehicle's PCM. Vortex800 requires explicit user confirmation before sending Mode 04 commands—never clear codes while driving.
* **Driver Safety:** Always perform adapter pairing, dashboard layout edits, CSV exports, and DTC scans while the vehicle is safely parked with the parking brake set.
* **Official APK Downloads:** Only install signed **Vortex800** APKs downloaded directly from this repository's official **Releases** page.
