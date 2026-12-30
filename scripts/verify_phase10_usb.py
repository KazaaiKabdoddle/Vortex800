#!/usr/bin/env python3
"""Static guardrail checks for Phase 10 USB OTG serial transport."""
from pathlib import Path
import tomllib
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
manager = (ROOT / "app/src/main/java/com/vortex800/dash/transport/ObdConnectionManager.kt").read_text()
repo = (ROOT / "app/src/main/java/com/vortex800/dash/repository/ObdRepository.kt").read_text()
ui = (ROOT / "app/src/main/java/com/vortex800/dash/ui/Vortex800App.kt").read_text()
manifest = (ROOT / "app/src/main/AndroidManifest.xml").read_text()
filter_xml = ROOT / "app/src/main/res/xml/device_filter.xml"
readme = (ROOT / "README.md").read_text()
checks = {
    "usb serial dependency version 3.8.0": 'usbSerial = "3.8.0"' in (ROOT / "gradle/libs.versions.toml").read_text() and "com.github.mik3y:usb-serial-for-android" in (ROOT / "gradle/libs.versions.toml").read_text(),
    "USB host feature is optional": 'android.hardware.usb.host" android:required="false"' in manifest,
    "USB device filter exists and is referenced": filter_xml.exists() and "@xml/device_filter" in manifest,
    "device filter covers FTDI CH340 CP210x PL2303": all(f'vendor-id="{vid}"' in filter_xml.read_text() for vid in ("1027", "6790", "4292", "1659")),
    "USB scan uses default serial prober": "UsbSerialProber.getDefaultProber().findAllDrivers(manager)" in manager,
    "USB runtime permission is requested with PendingIntent": "manager.requestPermission(device, permissionIntent)" in manager and "PendingIntent.getBroadcast" in manager,
    "Android 12+ USB permission PendingIntent is mutable": "PendingIntent.FLAG_MUTABLE" in manager,
    "serial port uses 8N1 and DTR RTS": "port.setParameters(baudRate, 8, UsbSerialPort.STOPBITS_1, UsbSerialPort.PARITY_NONE)" in manager and "port.setDTR(true)" in manager and "port.setRTS(true)" in manager,
    "serial InputStream uses port.read": "port.read(target, USB_READ_TIMEOUT_MS)" in manager,
    "serial OutputStream uses port.write": "port.write(bytes, USB_WRITE_TIMEOUT_MS)" in manager,
    "session closes serial port and USB connection": "runCatching { port.close() }" in manager and "runCatching { usbConnection.close() }" in manager,
    "USB transport enters shared repository connection pipeline": "is ConnectionTarget.UsbSerial -> connectionManager.connectUsb" in repo and "ObdDeviceConnection(tappedInput, tappedOutput, Dispatchers.IO)" in repo,
    "USB traffic is tagged [USB]": 'session.displayName.startsWith("USB Serial") -> "[USB]"' in repo,
    "Connection screen has USB card and refresh/connect buttons": all(t in ui for t in ("USB OTG SERIAL ADAPTER", "Refresh USB", "Connect USB")),
    "all four requested baud rates are selectable": all(str(rate) in ui for rate in (115200, 38400, 500000, 9600)),
    "USB scan displays VID PID and driver label": all(t in ui for t in ("device.vendorId", "device.productId", "device.driverType")),
    "README documents Phase 10 USB support": "Phase 10 — USB OTG Serial Adapter Transport" in readme,
    "four-step VPW handshake order remains exact": repo.index("ResetAdapterCommand()") < repo.index("SetEchoCommand(Switcher.OFF)") < repo.index("SetLineFeedCommand(Switcher.OFF)") < repo.index("SelectProtocolCommand(ObdProtocols.SAE_J1850_VPW)"),
    "50 ms serialized cooldown remains unchanged": "const val MIN_INTER_COMMAND_DELAY_MS = 50L" in repo,
    "Mode 22 physical header implementation remains present": 'executeRawAdapterCommandLocked("ATSH6C10F1")' in repo and 'executeRawAdapterCommandLocked("ATSH686AF1")' in repo,
    "Bluetooth and Wi-Fi transport cases remain": "is ConnectionTarget.BluetoothSpp -> connectionManager.openBluetooth" in repo and "is ConnectionTarget.WifiTcp -> connectionManager.openWifi" in repo,
}
ET.parse(ROOT / "app/src/main/AndroidManifest.xml")
ET.parse(filter_xml)
with (ROOT / "gradle/libs.versions.toml").open("rb") as f:
    tomllib.load(f)
for name, passed in checks.items():
    print(("PASS" if passed else "FAIL") + ": " + name)
print(f"\n{sum(checks.values())}/{len(checks)} Phase 10 static checks passed.")
raise SystemExit(0 if all(checks.values()) else 1)
