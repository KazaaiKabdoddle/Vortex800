package com.vortex800.dash.transport

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.pm.PackageManager
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbManager
import androidx.core.content.ContextCompat
import com.hoho.android.usbserial.driver.UsbSerialPort
import com.hoho.android.usbserial.driver.UsbSerialProber
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import com.vortex800.dash.model.PidType
import com.vortex800.dash.model.ReadingSource
import com.vortex800.dash.model.SensorReading
import com.vortex800.dash.model.SensorStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.InputStream
import java.io.OutputStream
import java.io.IOException
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.Socket
import java.util.UUID
import kotlin.math.sin
import kotlin.math.roundToInt
import kotlin.random.Random

/** Bluetooth metadata safe to present in a Compose device picker. */
data class BluetoothDeviceInfo(val name: String, val address: String)

/** USB serial metadata safe to present in the Connection screen. */
data class UsbSerialDeviceInfo(
    val deviceId: Int,
    val deviceName: String,
    val vendorId: Int,
    val productId: Int,
    val driverType: String,
)

/** Current IPv4 Wi-Fi route information. The gateway is a host candidate, not proof of an OBD adapter. */
data class WifiGatewayInfo(
    val gatewayIp: String?,
    val subnetCidr: String?,
    val interfaceName: String?,
)

sealed interface ConnectionTarget {
    data class BluetoothSpp(val address: String) : ConnectionTarget
    data class WifiTcp(val host: String, val port: Int) : ConnectionTarget
    data class UsbSerial(val deviceId: Int, val baudRate: Int) : ConnectionTarget
}

/** An open stream pair accepted by kotlin-obd-api's ObdDeviceConnection. */
class ObdTransportSession(
    val inputStream: InputStream,
    val outputStream: OutputStream,
    val displayName: String,
    private val closeAction: () -> Unit,
) : Closeable {
    @Volatile private var closed = false

    override fun close() {
        if (closed) return
        closed = true
        runCatching(closeAction)
    }
}

/** Owns the platform transports and starts/stops the explicitly-labelled simulator source. */
class ObdConnectionManager(context: Context) {
    private val appContext = context.applicationContext
    private val bluetoothManager = appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val usbManager = appContext.getSystemService(Context.USB_SERVICE) as? UsbManager
    private val bluetoothAdapter: BluetoothAdapter?
        get() = bluetoothManager?.adapter
    private var activeSession: ObdTransportSession? = null
    private val simulator = SimulatorEngine()

    fun requiredBluetoothPermissions(): Array<String> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN)
    } else {
        emptyArray()
    }

    fun hasBluetoothPermissions(): Boolean = requiredBluetoothPermissions().all { permission ->
        appContext.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
    }

    /** Lists already-paired devices only; no adapter discovery scan is launched. */
    @SuppressLint("MissingPermission")
    fun getPairedBluetoothDevices(): List<BluetoothDeviceInfo> {
        requireBluetoothPermissions()
        val adapter = bluetoothAdapter ?: throw IllegalStateException("This device has no Bluetooth adapter.")
        if (!adapter.isEnabled) throw IllegalStateException("Bluetooth is turned off. Enable it in Android settings.")
        return adapter.bondedDevices
            .map { device -> BluetoothDeviceInfo(device.name?.takeIf(String::isNotBlank) ?: "Unnamed adapter", device.address) }
            .sortedBy { it.name.lowercase() }
    }

    @SuppressLint("MissingPermission")
    suspend fun openBluetooth(address: String): ObdTransportSession = withContext(Dispatchers.IO) {
        requireBluetoothPermissions()
        val adapter = bluetoothAdapter ?: throw IllegalStateException("This device has no Bluetooth adapter.")
        if (!adapter.isEnabled) throw IllegalStateException("Bluetooth is turned off. Enable it in Android settings.")
        val device: BluetoothDevice = adapter.getRemoteDevice(address)
        runCatching { adapter.cancelDiscovery() }
        val socket = device.createRfcommSocketToServiceRecord(SPP_UUID)
        try {
            socket.connect()
            val session = ObdTransportSession(
                inputStream = socket.inputStream,
                outputStream = socket.outputStream,
                displayName = "Bluetooth SPP · ${device.name?.takeIf(String::isNotBlank) ?: address}",
                closeAction = { runCatching { socket.close() } },
            )
            replaceActiveSession(session)
            session
        } catch (error: Exception) {
            runCatching { socket.close() }
            throw error
        }
    }

    /** Lists attached USB devices supported by usb-serial-for-android; no permission is needed to enumerate. */
    fun getUsbSerialDevices(): List<UsbSerialDeviceInfo> {
        val manager = usbManager ?: throw IllegalStateException("Android USB host service is unavailable.")
        return UsbSerialProber.getDefaultProber().findAllDrivers(manager)
            .map { driver ->
                val device = driver.device
                UsbSerialDeviceInfo(
                    deviceId = device.deviceId,
                    deviceName = device.productName?.takeIf(String::isNotBlank)
                        ?: device.deviceName.substringAfterLast('/').ifBlank { "USB serial adapter" },
                    vendorId = device.vendorId,
                    productId = device.productId,
                    driverType = usbDriverLabel(device),
                )
            }
            .sortedBy { it.deviceName.lowercase() }
    }

    /**
     * Opens one USB serial port and exposes it as ordinary blocking streams so the existing
     * ObdDeviceConnection and its unchanged VPW initialization sequence are reused verbatim.
     */
    suspend fun connectUsb(deviceId: Int, baudRate: Int): ObdTransportSession = withContext(Dispatchers.IO) {
        require(baudRate in setOf(9_600, 38_400, 115_200, 500_000)) { "Unsupported USB serial baud rate." }
        val manager = usbManager ?: throw IllegalStateException("Android USB host service is unavailable.")
        val driver = UsbSerialProber.getDefaultProber().findAllDrivers(manager)
            .firstOrNull { it.device.deviceId == deviceId }
            ?: throw IllegalStateException("The selected USB serial adapter is no longer attached. Tap Refresh USB.")
        val device = driver.device
        if (!manager.hasPermission(device) && !requestUsbPermission(device)) {
            throw SecurityException("USB permission was not granted for ${device.productName ?: device.deviceName}.")
        }
        val usbConnection: UsbDeviceConnection = manager.openDevice(device)
            ?: throw IOException("Android could not open the USB device. Unplug/reconnect the OTG adapter and retry.")
        val port = driver.ports.firstOrNull()
        if (port == null) {
            usbConnection.close()
            throw IOException("The USB serial driver reported no serial ports.")
        }
        try {
            port.open(usbConnection)
            port.setParameters(baudRate, 8, UsbSerialPort.STOPBITS_1, UsbSerialPort.PARITY_NONE)
            port.setDTR(true)
            port.setRTS(true)
            val session = ObdTransportSession(
                inputStream = UsbPortInputStream(port),
                outputStream = UsbPortOutputStream(port),
                displayName = "USB Serial · ${device.productName?.takeIf(String::isNotBlank) ?: device.deviceName} · ${baudRate} baud",
                closeAction = {
                    runCatching { port.close() }
                    runCatching { usbConnection.close() }
                },
            )
            replaceActiveSession(session)
            session
        } catch (error: Exception) {
            runCatching { port.close() }
            runCatching { usbConnection.close() }
            throw error
        }
    }

    private suspend fun requestUsbPermission(device: UsbDevice): Boolean = suspendCancellableCoroutine { continuation ->
        val manager = usbManager
        if (manager == null) {
            continuation.resume(false)
            return@suspendCancellableCoroutine
        }
        if (manager.hasPermission(device)) {
            continuation.resume(true)
            return@suspendCancellableCoroutine
        }
        val action = "${appContext.packageName}.ACTION_USB_PERMISSION"
        val permissionIntent = PendingIntent.getBroadcast(
            appContext,
            device.deviceId,
            Intent(action).setPackage(appContext.packageName).putExtra(UsbManager.EXTRA_DEVICE, device),
            PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0),
        )
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action != action) return
                val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                runCatching { appContext.unregisterReceiver(this) }
                if (continuation.isActive) continuation.resume(granted)
            }
        }
        ContextCompat.registerReceiver(appContext, receiver, IntentFilter(action), ContextCompat.RECEIVER_NOT_EXPORTED)
        continuation.invokeOnCancellation { runCatching { appContext.unregisterReceiver(receiver) } }
        try {
            manager.requestPermission(device, permissionIntent)
        } catch (error: Exception) {
            runCatching { appContext.unregisterReceiver(receiver) }
            if (continuation.isActive) continuation.resume(false)
        }
    }

    private fun usbDriverLabel(device: UsbDevice): String = when (device.vendorId) {
        0x0403 -> "FTDI / vLinker USB"
        0x1A86 -> "CH340 / WCH USB"
        0x10C4 -> "CP210x / Silicon Labs USB"
        0x067B -> "PL2303 / Prolific USB"
        else -> "USB serial · VID ${device.vendorId.toString(16).uppercase().padStart(4, '0')}"
    }

    private class UsbPortInputStream(private val port: UsbSerialPort) : InputStream() {
        private val oneByte = ByteArray(1)
        override fun read(): Int {
            val count = read(oneByte, 0, 1)
            return if (count < 0) -1 else oneByte[0].toInt() and 0xFF
        }
        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (length == 0) return 0
            val target = if (offset == 0 && length == buffer.size) buffer else ByteArray(length)
            while (true) {
                val count = port.read(target, USB_READ_TIMEOUT_MS)
                if (count > 0) {
                    if (target !== buffer) System.arraycopy(target, 0, buffer, offset, count)
                    return count
                }
                if (Thread.currentThread().isInterrupted) throw IOException("USB serial read interrupted.")
            }
        }
        override fun close() { /* Session owns and closes the port/USB connection together. */ }
    }

    private class UsbPortOutputStream(private val port: UsbSerialPort) : OutputStream() {
        override fun write(value: Int) { port.write(byteArrayOf(value.toByte()), USB_WRITE_TIMEOUT_MS) }
        override fun write(buffer: ByteArray, offset: Int, length: Int) {
            if (length == 0) return
            val bytes = if (offset == 0 && length == buffer.size) buffer else buffer.copyOfRange(offset, offset + length)
            port.write(bytes, USB_WRITE_TIMEOUT_MS)
        }
        override fun flush() = Unit
        override fun close() { /* Session owns and closes the port/USB connection together. */ }
    }

    /**
     * Reads the gateway and local subnet from Android's Wi-Fi LinkProperties.
     * The active Wi-Fi default network is preferred; other connected Wi-Fi networks are checked
     * as a fallback so a no-internet OBD hotspot can still be discovered.
     */
    @Suppress("DEPRECATION") // allNetworks is a one-shot fallback for connected Wi-Fi hotspots without default internet routing.
    fun detectActiveWifiGateway(): WifiGatewayInfo? {
        val connectivityManager = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return null

        val networks = mutableListOf<Network>()
        connectivityManager.activeNetwork?.let(networks::add)
        connectivityManager.allNetworks.forEach { network ->
            if (network !in networks) networks += network
        }

        for (network in networks) {
            val capabilities = connectivityManager.getNetworkCapabilities(network) ?: continue
            if (!capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) continue
            // Do not mistake a VPN's virtual route for the phone's underlying Wi-Fi gateway.
            if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue

            val linkProperties = connectivityManager.getLinkProperties(network) ?: continue
            val gatewayCandidate = linkProperties.routes
                .firstOrNull { it.isDefaultRoute && it.gateway is Inet4Address }
                ?.gateway as? Inet4Address
            val gateway = gatewayCandidate?.takeIf {
                !it.isAnyLocalAddress && !it.isLoopbackAddress && !it.isMulticastAddress
            }
            val localAddress = linkProperties.linkAddresses
                .firstOrNull { it.address is Inet4Address }
            val subnet = localAddress?.let { address ->
                ipv4SubnetCidr(address.address as Inet4Address, address.prefixLength)
            }

            if (gateway != null || localAddress != null) {
                return WifiGatewayInfo(
                    gatewayIp = gateway?.hostAddress,
                    subnetCidr = subnet,
                    interfaceName = linkProperties.interfaceName,
                )
            }
        }
        return null
    }

    /**
     * Performs short TCP connect probes only. It does not send OBD commands and does not replace
     * openWifi(): the selected port is handed to the existing Socket-based connection pipeline.
     */
    suspend fun detectOpenWifiPort(host: String): Int? = withContext(Dispatchers.IO) {
        val normalizedHost = host.trim()
        require(normalizedHost.isNotEmpty()) { "Enter a Wi-Fi adapter IP address or hostname." }

        for (port in WIFI_TCP_PORT_CANDIDATES) {
            val isReachable = try {
                Socket().use { probeSocket ->
                    probeSocket.connect(InetSocketAddress(normalizedHost, port), WIFI_TCP_PORT_PROBE_TIMEOUT_MS)
                }
                true
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                false
            }
            if (isReachable) return@withContext port
        }
        null
    }

    private fun ipv4SubnetCidr(address: Inet4Address, prefixLength: Int): String? {
        if (prefixLength !in 0..32) return null
        val octets = address.hostAddress?.split('.')?.mapNotNull { it.toIntOrNull() } ?: return null
        if (octets.size != 4) return null
        val ip = (octets[0] shl 24) or (octets[1] shl 16) or (octets[2] shl 8) or octets[3]
        val mask = if (prefixLength == 0) 0 else (-1 shl (32 - prefixLength))
        val network = ip and mask
        val networkText = listOf(
            (network ushr 24) and 0xFF,
            (network ushr 16) and 0xFF,
            (network ushr 8) and 0xFF,
            network and 0xFF,
        ).joinToString(".")
        return "$networkText/$prefixLength"
    }

    suspend fun openWifi(host: String, port: Int): ObdTransportSession = withContext(Dispatchers.IO) {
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
    }

    @Synchronized
    private fun replaceActiveSession(session: ObdTransportSession) {
        activeSession?.close()
        activeSession = session
    }

    @Synchronized
    fun closeActiveTransport() {
        val old = activeSession
        activeSession = null
        old?.close()
    }

    fun startSimulator(
        scope: CoroutineScope,
        publishReading: (PidType, SensorReading) -> Unit,
    ) {
        closeActiveTransport()
        simulator.start(scope, publishReading)
    }

    fun stopSimulator() = simulator.stop()

    fun close() {
        simulator.stop()
        closeActiveTransport()
    }

    private fun requireBluetoothPermissions() {
        if (!hasBluetoothPermissions()) {
            throw SecurityException("Bluetooth permission required. Allow Nearby devices (Bluetooth Connect and Scan) and try again.")
        }
    }

    companion object {
        const val DEFAULT_WIFI_HOST = "192.168.0.10"
        const val DEFAULT_WIFI_PORT = 35000
        val WIFI_TCP_PORT_CANDIDATES: List<Int> = listOf(35000, 23, 2000, 8080)
        const val WIFI_TCP_PORT_PROBE_TIMEOUT_MS = 600
        const val BLUETOOTH_SPP_UUID = "00001101-0000-1000-8000-00805F9B34FB"
        private val SPP_UUID: UUID = UUID.fromString(BLUETOOTH_SPP_UUID)
        private const val CONNECT_TIMEOUT_MS = 8_000
        private const val USB_READ_TIMEOUT_MS = 1_000
        private const val USB_WRITE_TIMEOUT_MS = 1_000
    }
}

/** Generates synthetic data only after the user explicitly switches on Simulator Mode. */
private class SimulatorEngine {
    private var job: Job? = null

    @Synchronized
    fun start(scope: CoroutineScope, publishReading: (PidType, SensorReading) -> Unit) {
        job?.cancel()
        job = scope.launch(Dispatchers.Default) {
            val random = Random(System.nanoTime())
            val phases = PidType.values().associateWith { random.nextDouble(0.0, 6.28318) }
            val startedAt = System.nanoTime()
            while (isActive) {
                val seconds = (System.nanoTime() - startedAt) / 1_000_000_000.0
                PidType.values().forEach { pid ->
                    val phase = phases.getValue(pid)
                    val value = simulatedValue(pid, seconds, phase, random)
                    publishReading(
                        pid,
                        SensorReading(
                            value = value,
                            unit = pid.unit,
                            source = ReadingSource.SIMULATOR,
                            status = SensorStatus.VALID,
                            rawResponse = null,
                        ),
                    )
                }
                delay(SIMULATOR_TICK_MS)
            }
        }
    }

    @Synchronized
    fun stop() {
        job?.cancel()
        job = null
    }

    private fun simulatedValue(pid: PidType, t: Double, phase: Double, random: Random): Double {
        fun wave(base: Double, amplitude: Double, period: Double, noise: Double = amplitude * 0.12): Double =
            base + amplitude * sin((t / period) + phase) + random.nextDouble(-noise, noise)

        return when (pid) {
            PidType.ENGINE_LOAD -> wave(19.0, 4.0, 2.8).coerceIn(8.0, 34.0)
            PidType.COOLANT_TEMP -> wave(90.5, 1.2, 36.0).coerceIn(86.0, 96.0)
            PidType.SHORT_TERM_FUEL_TRIM -> wave(0.0, 3.2, 2.0).coerceIn(-8.0, 8.0)
            PidType.SHORT_TERM_FUEL_TRIM_BANK_2 -> wave(-0.6, 3.0, 2.3).coerceIn(-8.0, 8.0)
            PidType.LONG_TERM_FUEL_TRIM -> wave(2.0, 1.8, 28.0).coerceIn(-5.0, 8.0)
            PidType.LONG_TERM_FUEL_TRIM_BANK_2 -> wave(1.3, 1.8, 31.0).coerceIn(-5.0, 8.0)
            PidType.FUEL_PRESSURE -> wave(390.0, 8.0, 5.5).coerceIn(360.0, 420.0)
            PidType.MAP -> wave(37.0, 3.5, 2.6).coerceIn(25.0, 55.0)
            // RPM and speed share one smooth drive cycle instead of independent flat sine waves.
            // At the existing 100 ms simulator tick these curves update continuously at 10 Hz.
            PidType.RPM -> simulatedRpm(t, phase)
            PidType.SPEED -> simulatedSpeedKmh(t)
            PidType.TIMING_ADVANCE -> wave(19.0, 2.0, 3.1).coerceIn(12.0, 28.0)
            PidType.INTAKE_AIR_TEMP -> wave(31.0, 1.8, 42.0).coerceIn(24.0, 38.0)
            PidType.MAF -> wave(5.3, 0.55, 2.4).coerceIn(3.8, 7.5)
            PidType.THROTTLE_POSITION -> simulatedThrottlePosition(t, phase)
            // EGR is closed at idle and commanded during simulated cruise.
            PidType.COMMANDED_EGR -> if (simulatedSpeedKmh(t) < 10.0) {
                0.0
            } else {
                wave(30.0, 12.0, 8.0, 2.0).coerceIn(15.0, 45.0)
            }
            PidType.EGR_ERROR -> wave(0.0, 1.6, 2.8, 0.7).coerceIn(-2.5, 2.5)
            // Simulator-only illustration: a cold open-loop bias first, then closed-loop rich/lean switching.
            PidType.O2_VOLTAGE_B1S1 -> simulatedO2Voltage(t, phase, 0.0)
            PidType.O2_VOLTAGE_B2S1 -> simulatedO2Voltage(t, phase, 1.1)
            PidType.FUEL_LEVEL -> wave(56.0, 0.08, 90.0).coerceIn(0.0, 100.0)
            PidType.BAROMETRIC_PRESSURE -> wave(100.0, 0.8, 70.0).coerceIn(96.0, 104.0)
            PidType.VOLTAGE -> wave(14.05, 0.13, 5.0).coerceIn(13.6, 14.5)
            PidType.AMBIENT_AIR_TEMP -> wave(22.0, 0.4, 90.0).coerceIn(18.0, 26.0)
            PidType.ENGINE_OIL_TEMP -> wave(94.0, 1.2, 55.0).coerceIn(88.0, 101.0)
            PidType.FUEL_CONSUMPTION_RATE -> wave(1.05, 0.12, 3.0).coerceIn(0.65, 1.5)
            PidType.TRANS_FLUID_TEMP -> wave(195.0, 5.5, 46.0).coerceIn(180.0, 218.0)
            PidType.ENGINE_OIL_PRESSURE -> wave(42.0, 6.5, 9.0).coerceIn(25.0, 60.0)
            PidType.KNOCK_RETARD -> wave(0.45, 0.35, 5.0, 0.10).coerceIn(0.0, 2.0)
            PidType.TOTAL_MISFIRES -> wave(0.0, 0.8, 18.0, 0.5).roundToInt().coerceAtLeast(0).toDouble()
        }
    }

    private fun simulatedO2Voltage(t: Double, phase: Double, bankPhase: Double): Double {
        if (t < SIMULATED_O2_OPEN_LOOP_SECONDS) return 0.450
        val closedLoopSeconds = t - SIMULATED_O2_OPEN_LOOP_SECONDS
        return (0.490 + 0.370 * sin(2.0 * Math.PI * closedLoopSeconds / SIMULATED_O2_SWITCH_PERIOD_SECONDS + phase + bankPhase))
            .coerceIn(0.120, 0.860)
    }

    /** A 30-second repeatable drive cycle with C1-continuous acceleration and deceleration ramps. */
    private fun simulatedSpeedKmh(t: Double): Double {
        val cycle = t % DRIVE_CYCLE_SECONDS
        return when {
            cycle < ACCEL_START_SECONDS -> 0.0
            cycle < ACCEL_END_SECONDS -> {
                val progress = (cycle - ACCEL_START_SECONDS) / (ACCEL_END_SECONDS - ACCEL_START_SECONDS)
                MAX_SIMULATED_SPEED_KMH * smoothStep(progress)
            }
            cycle < DECEL_START_SECONDS -> MAX_SIMULATED_SPEED_KMH
            cycle < DECEL_END_SECONDS -> {
                val progress = (cycle - DECEL_START_SECONDS) / (DECEL_END_SECONDS - DECEL_START_SECONDS)
                MAX_SIMULATED_SPEED_KMH * (1.0 - smoothStep(progress))
            }
            else -> 0.0
        }
    }

    /** Smooth 0..1 throttle envelope used by RPM and the synthetic throttle-position PID. */
    private fun simulatedThrottleEnvelope(t: Double): Double {
        val cycle = t % DRIVE_CYCLE_SECONDS
        return when {
            cycle in ACCEL_START_SECONDS..ACCEL_END_SECONDS -> {
                val progress = ((cycle - ACCEL_START_SECONDS) / (ACCEL_END_SECONDS - ACCEL_START_SECONDS)).coerceIn(0.0, 1.0)
                sin(Math.PI * progress)
            }
            cycle in DECEL_START_SECONDS..DECEL_END_SECONDS -> {
                val progress = ((cycle - DECEL_START_SECONDS) / (DECEL_END_SECONDS - DECEL_START_SECONDS)).coerceIn(0.0, 1.0)
                0.18 * sin(Math.PI * progress)
            }
            else -> 0.0
        }
    }

    private fun simulatedRpm(t: Double, phase: Double): Double {
        val speed = simulatedSpeedKmh(t)
        val throttle = simulatedThrottleEnvelope(t)
        // Low-amplitude, continuous idle ripple remains visible when speed is zero.
        val idleRipple = 17.0 * sin(2.0 * Math.PI * 0.62 * t + phase) +
            7.0 * sin(2.0 * Math.PI * 1.07 * t + phase * 0.37)
        // Fade the road-load ripple in/out with speed so it cannot jump at a branch boundary.
        val movingLoadRipple = 34.0 * smoothStep(speed / 8.0) * sin(2.0 * Math.PI * t / 6.8 + phase)
        return (650.0 + speed * 17.5 + throttle * 720.0 + idleRipple + movingLoadRipple)
            .coerceIn(560.0, 2_800.0)
    }

    private fun simulatedThrottlePosition(t: Double, phase: Double): Double {
        val cycle = t % DRIVE_CYCLE_SECONDS
        val cruiseProgress = ((cycle - ACCEL_END_SECONDS) / (DECEL_START_SECONDS - ACCEL_END_SECONDS)).coerceIn(0.0, 1.0)
        val cruiseWindow = if (cycle >= ACCEL_END_SECONDS && cycle < DECEL_START_SECONDS) {
            sin(Math.PI * cruiseProgress)
        } else {
            0.0
        }
        val cruiseLoad = cruiseWindow * (3.0 + 1.5 * sin(2.0 * Math.PI * t / 7.0 + phase))
        val idleRipple = 1.2 * sin(2.0 * Math.PI * 0.43 * t + phase)
        return (11.5 + simulatedThrottleEnvelope(t) * 52.0 + cruiseLoad + idleRipple).coerceIn(5.0, 78.0)
    }

    private fun smoothStep(progress: Double): Double {
        val x = progress.coerceIn(0.0, 1.0)
        return x * x * (3.0 - 2.0 * x)
    }

    companion object {
        private const val SIMULATOR_TICK_MS = 100L
        private const val DRIVE_CYCLE_SECONDS = 30.0
        private const val ACCEL_START_SECONDS = 3.0
        private const val ACCEL_END_SECONDS = 10.0
        private const val DECEL_START_SECONDS = 14.0
        private const val DECEL_END_SECONDS = 22.0
        private const val MAX_SIMULATED_SPEED_KMH = 68.0
        private const val SIMULATED_O2_OPEN_LOOP_SECONDS = 10.0
        private const val SIMULATED_O2_SWITCH_PERIOD_SECONDS = 2.0
    }
}
