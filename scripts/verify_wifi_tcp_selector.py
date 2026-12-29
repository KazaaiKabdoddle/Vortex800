#!/usr/bin/env python3
"""Static regression guards for the Wi-Fi TCP selector change."""
from pathlib import Path
import re

ROOT = Path(__file__).resolve().parents[1]
UI = (ROOT / "app/src/main/java/com/vortex800/dash/ui/Vortex800App.kt").read_text()
MANAGER = (ROOT / "app/src/main/java/com/vortex800/dash/transport/ObdConnectionManager.kt").read_text()
REPO = (ROOT / "app/src/main/java/com/vortex800/dash/repository/ObdRepository.kt").read_text()

checks = []
def check(name, condition):
    checks.append((name, bool(condition)))

# Selector choices and visibility.
for label in (
    "ELM327 / vLinker Wi-Fi (192.168.0.10)",
    "OBDLink MX Wi-Fi (192.168.0.10)",
    "Vgate iCar Wi-Fi (192.168.0.10)",
    "Alt OBD Wi-Fi Subnet (192.168.1.10)",
    "Custom IP / Hostname (Manual Entry)",
):
    check(f"selector contains {label}", label in UI)
check("detected gateway option appears before saved presets", UI.index("Detected Wi-Fi gateway · $detectedGatewayIp") < UI.index("WIFI_ADAPTER_PRESETS.forEach"))
check("manual host and port fields are shown only for custom mode", UI.index("if (isManualWifi) {") < UI.index('label = { Text("IP address / hostname") }') < UI.index("} else {", UI.index("if (isManualWifi) {")))
check("Refresh Wi-Fi calls gateway refresh", 'Text(if (isWifiRefreshing) "Refreshing…" else "↻ Refresh Wi-Fi")' in UI and "refreshWifiGateway(showMessage = true)" in UI)
check("gateway data is retrieved from repository on screen entry", "LaunchedEffect(repository) { refreshWifiGateway(showMessage = false) }" in UI)

# Android network inspection uses Wi-Fi transport and LinkProperties routes.
check("network manager checks Wi-Fi network capabilities", "NetworkCapabilities.TRANSPORT_WIFI" in MANAGER)
check("network manager extracts the IPv4 default route gateway", "it.isDefaultRoute && it.gateway is Inet4Address" in MANAGER)
check("network manager reports an active IPv4 subnet", "ipv4SubnetCidr" in MANAGER and "subnetCidr = subnet" in MANAGER)
check("one-shot Wi-Fi network state permission already exists", 'android.permission.ACCESS_NETWORK_STATE' in (ROOT / "app/src/main/AndroidManifest.xml").read_text())

# Port probe is separate from the established Socket adapter connection.
check("probe ports are in required order", "listOf(35000, 23, 2000, 8080)" in MANAGER)
check("each probe uses the 600 ms timeout", "WIFI_TCP_PORT_PROBE_TIMEOUT_MS = 600" in MANAGER and "WIFI_TCP_PORT_PROBE_TIMEOUT_MS)" in MANAGER)
check("probe closes its temporary socket", "Socket().use { probeSocket ->" in MANAGER)
check("auto port is displayed in status", '"$host · $portLabel: $port · TCP reachable"' in UI and '"Auto-Port"' in UI)
check("detected port goes to existing repository connectWifi", "repository.connectWifi(host, port)" in UI)

# Protected code paths remain untouched in this focused change.
old_open_wifi = '''    suspend fun openWifi(host: String, port: Int): ObdTransportSession = withContext(Dispatchers.IO) {
        val normalizedHost = host.trim()
        require(normalizedHost.isNotEmpty()) { "Enter a Wi-Fi adapter IP address or hostname." }
        require(port in 1..65535) { "TCP port must be between 1 and 65535." }
        val socket = Socket()
        try {
            socket.tcpNoDelay = true
            socket.keepAlive = true
            socket.connect(InetSocketAddress(normalizedHost, port), CONNECT_TIMEOUT_MS)
            val session = ObdTransportSession(
                inputStream = socket.getInputStream(),
                outputStream = socket.getOutputStream(),
                displayName = "Wi-Fi TCP · $normalizedHost:$port",
                closeAction = { runCatching { socket.close() } },
            )
            replaceActiveSession(session)
            session
        } catch (error: Exception) {
            runCatching { socket.close() }
            throw error
        }
    }'''
check("existing openWifi Socket pipeline is byte-for-byte preserved", old_open_wifi in MANAGER)
old_handshake = '''    private suspend fun initializeVpWInRequiredOrder() {
        executeCommand { connection -> connection.run(ResetAdapterCommand()) }
        executeCommand { connection -> connection.run(SetEchoCommand(Switcher.OFF)) }
        executeCommand { connection -> connection.run(SetLineFeedCommand(Switcher.OFF)) }
        executeCommand { connection -> connection.run(SelectProtocolCommand(ObdProtocols.SAE_J1850_VPW)) }
    }'''
check("four-step J1850 VPW handshake order is unchanged", old_handshake in REPO)
check("50 ms command cooldown remains unchanged", "MIN_INTER_COMMAND_DELAY_MS = 50L" in REPO)
check("Classic Bluetooth SPP socket path remains present", "createRfcommSocketToServiceRecord(SPP_UUID)" in MANAGER and "socket.connect()" in MANAGER)
check("Mode 01/22 decoder files are not in this change script scope", all((ROOT / f"app/src/main/java/com/vortex800/dash/obd/{name}").exists() for name in ("Mode01PidCommand.kt", "Mode22GmPidCommand.kt")))

failures = [name for name, passed in checks if not passed]
for name, passed in checks:
    print(f"{'PASS' if passed else 'FAIL'}: {name}")
print(f"\n{len(checks) - len(failures)}/{len(checks)} checks passed")
if failures:
    raise SystemExit(1)
