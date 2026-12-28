package com.vortex800.dash.repository

import android.content.Context
import android.os.SystemClock
import com.github.eltonvs.obd.command.ObdResponse
import com.github.eltonvs.obd.command.ObdProtocols
import com.github.eltonvs.obd.command.Switcher
import com.github.eltonvs.obd.command.at.ResetAdapterCommand
import com.github.eltonvs.obd.command.at.SelectProtocolCommand
import com.github.eltonvs.obd.command.at.SetEchoCommand
import com.github.eltonvs.obd.command.at.SetLineFeedCommand
import com.github.eltonvs.obd.command.control.ResetTroubleCodesCommand
import com.github.eltonvs.obd.command.control.TroubleCodesCommand
import com.github.eltonvs.obd.connection.ObdDeviceConnection
import com.vortex800.dash.model.DashboardWidget
import com.vortex800.dash.model.PidType
import com.vortex800.dash.model.ReadingSource
import com.vortex800.dash.model.SensorReading
import com.vortex800.dash.model.SensorStatus
import com.vortex800.dash.obd.ElmAdapterVoltageDecoder
import com.vortex800.dash.obd.GmMisfireCountAggregator
import com.vortex800.dash.obd.GmMode22Dids
import com.vortex800.dash.obd.Mode01PidCommand
import com.vortex800.dash.obd.Mode22GmPidCommand
import com.vortex800.dash.transport.ConnectionState
import com.vortex800.dash.transport.ConnectionTarget
import com.vortex800.dash.transport.ObdConnectionManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/**
 * Single serialized command channel for a J1850 VPW PCM. Every actual command is run in order
 * with at least 50 ms between completed commands; dashboard polling only reads currently active PIDs.
 */
class ObdRepository(context: Context) : AutoCloseable {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val connectionManager = ObdConnectionManager(context.applicationContext)
    private val commandMutex = Mutex()
    private val connectionMutex = Mutex()

    private val mutableConnectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val connectionState: StateFlow<ConnectionState> = mutableConnectionState.asStateFlow()

    private val mutableAutoReconnect = MutableStateFlow(true)
    val autoReconnectEnabled: StateFlow<Boolean> = mutableAutoReconnect.asStateFlow()

    private val mutableActiveWidgets = MutableStateFlow<List<DashboardWidget>>(emptyList())
    val activeWidgets: StateFlow<List<DashboardWidget>> = mutableActiveWidgets.asStateFlow()

    private val mutableSensorReadings: Map<PidType, MutableStateFlow<SensorReading>> =
        PidType.values().associateWith { pid -> MutableStateFlow(waitingReading(pid)) }
    /** Each PID has a stable, independent StateFlow, so individual gauges can collect independently. */
    val sensorReadings: Map<PidType, StateFlow<SensorReading>> =
        mutableSensorReadings.mapValues { (_, state) -> state.asStateFlow() }

    /** Emits one coherent-enough snapshot at the end of each real polling cycle for trip logging. */
    private val mutableTelemetrySnapshots = MutableSharedFlow<Map<PidType, SensorReading>>(
        replay = 0,
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val telemetrySnapshots: SharedFlow<Map<PidType, SensorReading>> = mutableTelemetrySnapshots

    @Volatile private var activeConnection: ObdDeviceConnection? = null
    @Volatile private var activeInputStream: InputStream? = null
    @Volatile private var activeOutputStream: OutputStream? = null
    // Capability flags are scoped to one physical adapter/PCM session and reset on reconnect.
    private var mode01VoltageUnsupported = false
    private var mode22VoltageUnsupported = false
    private var totalMisfiresPrimaryUnsupported = false
    private val unsupportedMode22Dids = mutableSetOf<Pair<PidType, Int>>()
    private var pollJob: Job? = null
    private var reconnectJob: Job? = null
    private var lastConnectionTarget: ConnectionTarget? = null
    private var lastCommandCompletedAtMs: Long = 0L

    fun sensorFlow(pidType: PidType): StateFlow<SensorReading> = sensorReadings.getValue(pidType)

    /** Set this to the widgets that are actually placed on the currently visible dashboard. */
    fun setActiveWidgets(widgets: List<DashboardWidget>) {
        mutableActiveWidgets.value = widgets.toList()
    }

    fun setAutoReconnectEnabled(enabled: Boolean) {
        mutableAutoReconnect.value = enabled
        if (!enabled) reconnectJob?.cancel()
    }

    fun requiredBluetoothPermissions(): Array<String> = connectionManager.requiredBluetoothPermissions()

    fun hasBluetoothPermissions(): Boolean = connectionManager.hasBluetoothPermissions()

    suspend fun getPairedBluetoothDevices() = withContext(Dispatchers.IO) {
        connectionManager.getPairedBluetoothDevices()
    }

    suspend fun connectBluetooth(address: String): Boolean {
        reconnectJob?.cancel()
        val target = ConnectionTarget.BluetoothSpp(address)
        lastConnectionTarget = target
        return connectTarget(target)
    }

    suspend fun connectWifi(host: String, port: Int): Boolean {
        reconnectJob?.cancel()
        val target = ConnectionTarget.WifiTcp(host, port)
        lastConnectionTarget = target
        return connectTarget(target)
    }

    private suspend fun connectTarget(target: ConnectionTarget, fromAutoReconnect: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        connectionMutex.withLock {
            if (!fromAutoReconnect) reconnectJob?.cancel()
            pollJob?.cancelAndJoin()
            connectionManager.stopSimulator()
            connectionManager.closeActiveTransport()
            activeConnection = null
            activeInputStream = null
            activeOutputStream = null
            lastCommandCompletedAtMs = 0L
            resetSessionCapabilities()
            resetSensorReadings()
            mutableConnectionState.value = ConnectionState.Connecting

            try {
                val session = when (target) {
                    is ConnectionTarget.BluetoothSpp -> connectionManager.openBluetooth(target.address)
                    is ConnectionTarget.WifiTcp -> connectionManager.openWifi(target.host, target.port)
                }
                activeInputStream = session.inputStream
                activeOutputStream = session.outputStream
                activeConnection = ObdDeviceConnection(session.inputStream, session.outputStream, Dispatchers.IO)
                mutableConnectionState.value = ConnectionState.InitializingVPW
                initializeVpWInRequiredOrder()
                mutableConnectionState.value = ConnectionState.Connected(session.displayName)
                startPolling()
                true
            } catch (cancelled: CancellationException) {
                activeConnection = null
                activeInputStream = null
                activeOutputStream = null
                connectionManager.closeActiveTransport()
                mutableConnectionState.value = ConnectionState.Disconnected
                throw cancelled
            } catch (error: Exception) {
                activeConnection = null
                activeInputStream = null
                activeOutputStream = null
                connectionManager.closeActiveTransport()
                mutableConnectionState.value = ConnectionState.Error(describeError(error))
                false
            }
        }
    }

    /** Do not add commands here or reorder these four required VPW setup commands. */
    private suspend fun initializeVpWInRequiredOrder() {
        executeCommand { connection -> connection.run(ResetAdapterCommand()) }
        executeCommand { connection -> connection.run(SetEchoCommand(Switcher.OFF)) }
        executeCommand { connection -> connection.run(SetLineFeedCommand(Switcher.OFF)) }
        executeCommand { connection -> connection.run(SelectProtocolCommand(ObdProtocols.SAE_J1850_VPW)) }
    }

    /** Explicitly enable desk simulation. Simulated values are tagged and never reported as PCM data. */
    suspend fun startSimulator() = withContext(Dispatchers.IO) {
        reconnectJob?.cancel()
        connectionMutex.withLock {
            reconnectJob?.cancel()
            pollJob?.cancelAndJoin()
            connectionManager.closeActiveTransport()
            activeConnection = null
            activeInputStream = null
            activeOutputStream = null
            lastConnectionTarget = null
            lastCommandCompletedAtMs = 0L
            resetSessionCapabilities()
            resetSensorReadings()
            mutableConnectionState.value = ConnectionState.Connecting
            connectionManager.startSimulator(scope) { pid, reading ->
                mutableSensorReadings.getValue(pid).value = reading
            }
            mutableConnectionState.value = ConnectionState.Connected("Simulator Mode", protocolName = "Simulation only · no hardware bus")
        }
    }

    suspend fun disconnect() = withContext(Dispatchers.IO) {
        reconnectJob?.cancel()
        connectionMutex.withLock {
            reconnectJob?.cancel()
            pollJob?.cancelAndJoin()
            pollJob = null
            connectionManager.stopSimulator()
            connectionManager.closeActiveTransport()
            activeConnection = null
            activeInputStream = null
            activeOutputStream = null
            lastConnectionTarget = null
            lastCommandCompletedAtMs = 0L
            resetSessionCapabilities()
            resetSensorReadings()
            mutableConnectionState.value = ConnectionState.Disconnected
        }
    }

    /** Returns stored/current codes exactly as parsed by kotlin-obd-api; simulator mode is blocked. */
    suspend fun readTroubleCodes(): String = withContext(Dispatchers.IO) {
        connectionMutex.withLock {
            requireRealConnectionForDtc()
            try {
                val response = executeCommand { connection -> connection.run(TroubleCodesCommand()) }
                response.value.ifBlank { "No stored trouble codes reported by the PCM." }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (isTransportFailure(error)) onTransportFailure(error)
                throw error
            }
        }
    }

    /** Clears codes only on a real adapter/PCM connection; callers should confirm with the user. */
    suspend fun clearTroubleCodes(): String = withContext(Dispatchers.IO) {
        connectionMutex.withLock {
            requireRealConnectionForDtc()
            try {
                val response = executeCommand { connection -> connection.run(ResetTroubleCodesCommand()) }
                response.value.ifBlank { "Clear command completed; re-read codes to confirm PCM status." }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (isTransportFailure(error)) onTransportFailure(error)
                throw error
            }
        }
    }

    private fun requireRealConnectionForDtc() {
        val current = mutableConnectionState.value
        check(current is ConnectionState.Connected && current.transportName != "Simulator Mode" && activeConnection != null) {
            "Connect to a real adapter and PCM before requesting or clearing DTCs. Simulator data is not used for diagnostics."
        }
    }

    private fun startPolling() {
        pollJob?.cancel()
        pollJob = scope.launch(Dispatchers.IO) {
            try {
                while (isActive) {
                    if (mutableConnectionState.value !is ConnectionState.Connected) break
                    val pidsThisCycle = mutableActiveWidgets.value.map { it.pidType }.distinct()
                    if (pidsThisCycle.isEmpty()) {
                        delay(IDLE_POLL_DELAY_MS)
                        continue
                    }

                    for (pid in pidsThisCycle) {
                        if (!isActive) break
                        // Re-check just before TX: removed/hidden panels must not leave a stale PID queued.
                        if (mutableActiveWidgets.value.none { it.pidType == pid }) continue
                        try {
                            pollPid(pid)
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (error: Exception) {
                            if (isTransportFailure(error)) {
                                onTransportFailure(error)
                                return@launch
                            }
                            // NoDataException, unsupported PIDs and malformed data become No data, not crashes.
                            publishNoData(pid, rawResponse = null)
                        }
                    }
                    val activeNow = mutableActiveWidgets.value.map { it.pidType }.distinct()
                    if (activeNow.isNotEmpty()) {
                        mutableTelemetrySnapshots.tryEmit(activeNow.associateWith { mutableSensorReadings.getValue(it).value })
                    }
                    delay(POLL_CYCLE_DELAY_MS)
                }
            } catch (_: CancellationException) {
                // Normal when the visible widget list or connection changes.
            } catch (error: Exception) {
                onTransportFailure(error)
            }
        }
    }

    /** Reads one active standard or GM enhanced sensor; every request uses the same command queue. */
    private suspend fun pollPid(pid: PidType) {
        if (pid == PidType.VOLTAGE) {
            pollVoltageWithAdapterFallback()
            return
        }
        if (pid == PidType.TOTAL_MISFIRES) {
            pollTotalMisfires()
            return
        }

        val candidateDids = GmMode22Dids.candidatesFor(pid)
        if (candidateDids.isEmpty()) {
            val response: ObdResponse = executeCommand { connection ->
                connection.run(Mode01PidCommand(pid), maxRetries = PID_MAX_RETRIES)
            }
            val parsed = response.value.toDoubleOrNull()
            if (parsed == null) publishNoData(pid, response.rawResponse.value)
            else publishValue(pid, parsed, response.rawResponse.value)
            return
        }

        var lastRawResponse: String? = null
        for (did in candidateDids) {
            if (mutableActiveWidgets.value.none { it.pidType == pid }) return
            if ((pid to did) in unsupportedMode22Dids) continue
            try {
                val response: ObdResponse = executeCommand { connection ->
                    connection.run(Mode22GmPidCommand(pid, did), maxRetries = MODE22_MAX_RETRIES)
                }
                lastRawResponse = response.rawResponse.value
                val parsed = response.value.toDoubleOrNull()
                if (parsed != null && parsed.isFinite()) {
                    publishValue(pid, parsed, response.rawResponse.value)
                    return
                }
                if (isUnsupportedMode22Response(response.rawResponse.value)) {
                    unsupportedMode22Dids += pid to did
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (isTransportFailure(error)) throw error
                if (isUnsupportedMode22Response(error)) unsupportedMode22Dids += pid to did
            }
        }
        if (mutableActiveWidgets.value.any { it.pidType == pid }) publishNoData(pid, lastRawResponse)
    }

    /**
     * For voltage, try standard Mode 01 0142 once per session until it is known unsupported, then
     * try GM ignition-1 DID 221141, then the adapter's exact ASCII command ATRV. The raw adapter
     * path intentionally bypasses ObdCommand/ObdRawResponse hex normalization.
     */
    private suspend fun pollVoltageWithAdapterFallback() {
        val pid = PidType.VOLTAGE
        if (mutableActiveWidgets.value.none { it.pidType == pid }) return

        var lastRawResponse: String? = null
        if (!mode01VoltageUnsupported) {
            try {
                val response: ObdResponse = executeCommand { connection ->
                    connection.run(Mode01PidCommand(pid), maxRetries = PID_MAX_RETRIES)
                }
                lastRawResponse = response.rawResponse.value
                val voltage = response.value.toDoubleOrNull()
                if (isUsableVoltage(voltage)) {
                    publishValue(pid, requireNotNull(voltage), lastRawResponse)
                    return
                }
                if (isUnsupportedMode01VoltageResponse(response.rawResponse.value)) {
                    mode01VoltageUnsupported = true
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (isTransportFailure(error)) throw error
                if (isUnsupportedMode01VoltageResponse(error)) mode01VoltageUnsupported = true
            }
        }

        if (mutableActiveWidgets.value.none { it.pidType == pid }) return
        if (!mode22VoltageUnsupported) {
            try {
                val response: ObdResponse = executeCommand { connection ->
                    connection.run(
                        Mode22GmPidCommand(pid, GmMode22Dids.IGNITION_1_VOLTAGE),
                        maxRetries = MODE22_MAX_RETRIES,
                    )
                }
                lastRawResponse = response.rawResponse.value
                val voltage = response.value.toDoubleOrNull()
                if (isUsableVoltage(voltage)) {
                    publishValue(pid, requireNotNull(voltage), lastRawResponse)
                    return
                }
                if (isUnsupportedMode22Response(response.rawResponse.value)) mode22VoltageUnsupported = true
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (isTransportFailure(error)) throw error
                if (isUnsupportedMode22Response(error)) mode22VoltageUnsupported = true
            }
        }

        if (mutableActiveWidgets.value.none { it.pidType == pid }) return
        try {
            val rawResponse = executeRawAtCommand("ATRV")
            lastRawResponse = rawResponse
            val voltage = ElmAdapterVoltageDecoder.decode(rawResponse)
            if (isUsableVoltage(voltage)) {
                publishValue(pid, requireNotNull(voltage), rawResponse)
                return
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            if (isTransportFailure(error)) throw error
            // An adapter that returns no ATRV reading may remain NO DATA; no synthetic value is used.
        }

        if (mutableActiveWidgets.value.any { it.pidType == pid }) publishNoData(pid, lastRawResponse)
    }

    /** Query 221200 first, then sum all eight per-cylinder current counters if that DID is unsupported. */
    private suspend fun pollTotalMisfires() {
        val pid = PidType.TOTAL_MISFIRES
        if (mutableActiveWidgets.value.none { it.pidType == pid }) return
        var lastRawResponse: String? = null

        if (!totalMisfiresPrimaryUnsupported) {
            try {
                val response: ObdResponse = executeCommand { connection ->
                    connection.run(
                        Mode22GmPidCommand(pid, GmMode22Dids.TOTAL_MISFIRES),
                        maxRetries = MODE22_MAX_RETRIES,
                    )
                }
                lastRawResponse = response.rawResponse.value
                val count = response.value.toDoubleOrNull()
                if (count != null && count.isFinite() && count >= 0.0) {
                    publishValue(pid, count, lastRawResponse)
                    return
                }
                if (isUnsupportedMode22Response(response.rawResponse.value)) totalMisfiresPrimaryUnsupported = true
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (isTransportFailure(error)) throw error
                if (isUnsupportedMode22Response(error)) totalMisfiresPrimaryUnsupported = true
            }
        }

        if (mutableActiveWidgets.value.none { it.pidType == pid }) return
        val cylinderCounts = mutableListOf<Double?>()
        val cylinderRawResponses = mutableListOf<String>()
        for (did in GmMode22Dids.currentMisfireCylinderDids) {
            if (mutableActiveWidgets.value.none { it.pidType == pid }) return
            if ((pid to did) in unsupportedMode22Dids) {
                cylinderCounts += null
                continue
            }
            try {
                val response: ObdResponse = executeCommand { connection ->
                    connection.run(Mode22GmPidCommand(pid, did), maxRetries = MODE22_MAX_RETRIES)
                }
                cylinderRawResponses += response.rawResponse.value
                val count = response.value.toDoubleOrNull()
                cylinderCounts += count?.takeIf { it.isFinite() && it >= 0.0 }
                if (count == null || !count.isFinite() || count < 0.0) {
                    if (isUnsupportedMode22Response(response.rawResponse.value)) unsupportedMode22Dids += pid to did
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (isTransportFailure(error)) throw error
                if (isUnsupportedMode22Response(error)) unsupportedMode22Dids += pid to did
                cylinderCounts += null
            }
        }

        val total = GmMisfireCountAggregator.sumCylinderCounts(cylinderCounts)
        if (total != null) {
            publishValue(pid, total, cylinderRawResponses.joinToString("\n").ifBlank { lastRawResponse })
        } else if (mutableActiveWidgets.value.any { it.pidType == pid }) {
            publishNoData(pid, cylinderRawResponses.lastOrNull() ?: lastRawResponse)
        }
    }

    /**
     * Sends a literal AT command through the same serialized command mutex/cooldown as all OBD
     * commands. This is required for ATRV: kotlin-obd-api 1.4.1's ObdCommand.rawCommand inserts a
     * separator between mode and PID, while ELM adapter voltage is safest as the exact bytes ATRV\r.
     */
    private suspend fun executeRawAtCommand(command: String): String = commandMutex.withLock {
        val last = lastCommandCompletedAtMs
        if (last > 0L) {
            val remaining = MIN_INTER_COMMAND_DELAY_MS - (SystemClock.elapsedRealtime() - last)
            if (remaining > 0L) delay(remaining)
        }
        val input = activeInputStream ?: throw IllegalStateException("OBD input stream is not connected.")
        val output = activeOutputStream ?: throw IllegalStateException("OBD output stream is not connected.")
        try {
            withContext(Dispatchers.IO) {
                output.write((command + "\r").toByteArray(Charsets.US_ASCII))
                output.flush()
            }
            val response = readRawAdapterResponse(input)
            if (response.isBlank()) throw IllegalStateException("ELM adapter returned no response to $command.")
            response
        } finally {
            lastCommandCompletedAtMs = SystemClock.elapsedRealtime().coerceAtLeast(1L)
        }
    }

    /** Read a prompt-terminated ASCII ELM reply without passing it through the library's hex parser. */
    private suspend fun readRawAdapterResponse(input: InputStream): String = withContext(Dispatchers.IO) {
        val response = StringBuilder()
        val deadline = SystemClock.elapsedRealtime() + ADAPTER_AT_TIMEOUT_MS
        var lastByteAt = 0L
        while (SystemClock.elapsedRealtime() < deadline) {
            if (input.available() > 0) {
                val next = input.read()
                if (next < 0 || next == PROMPT_CHAR_CODE) break
                response.append(next.toChar())
                lastByteAt = SystemClock.elapsedRealtime()
            } else {
                val now = SystemClock.elapsedRealtime()
                if (response.isNotEmpty() && lastByteAt > 0L && now - lastByteAt >= ADAPTER_AT_QUIET_PERIOD_MS) break
                delay(ADAPTER_AT_READ_POLL_MS)
            }
        }
        response.toString()
    }

    private fun isUnsupportedMode01VoltageResponse(error: Throwable): Boolean =
        isUnsupportedMode01VoltageResponse(throwableDiagnosticText(error))

    private fun isUnsupportedMode01VoltageResponse(rawResponse: String): Boolean {
        val compact = rawResponse.filter { it.isLetterOrDigit() }.uppercase()
        return compact.contains("NODATA") || compact.contains("7F0112")
    }

    private fun isUnsupportedMode22Response(error: Throwable): Boolean =
        isUnsupportedMode22Response(throwableDiagnosticText(error))

    private fun isUnsupportedMode22Response(rawResponse: String): Boolean {
        val compact = rawResponse.filter { it.isLetterOrDigit() }.uppercase()
        return compact.contains("NODATA") || compact.contains("7F22")
    }

    private fun throwableDiagnosticText(error: Throwable): String =
        generateSequence(error) { it.cause }.joinToString(" ") { "${it.javaClass.simpleName} ${it}" }

    private fun resetSessionCapabilities() {
        mode01VoltageUnsupported = false
        mode22VoltageUnsupported = false
        totalMisfiresPrimaryUnsupported = false
        unsupportedMode22Dids.clear()
    }

    private fun isUsableVoltage(value: Double?): Boolean =
        value != null && value.isFinite() && value in MIN_VALID_VOLTAGE..MAX_VALID_VOLTAGE

    private fun publishValue(pid: PidType, value: Double, rawResponse: String?) {
        mutableSensorReadings.getValue(pid).value = SensorReading(
            value = value,
            unit = pid.unit,
            source = ReadingSource.VEHICLE,
            status = SensorStatus.VALID,
            rawResponse = rawResponse,
        )
    }

    /** Serializes polling and on-demand DTCs and enforces a cooldown between command completions. */
    private suspend fun <T> executeCommand(action: suspend (ObdDeviceConnection) -> T): T = commandMutex.withLock {
        val last = lastCommandCompletedAtMs
        if (last > 0L) {
            val remaining = MIN_INTER_COMMAND_DELAY_MS - (SystemClock.elapsedRealtime() - last)
            if (remaining > 0L) delay(remaining)
        }
        val connection = activeConnection ?: throw IOException("OBD transport is no longer connected.")
        try {
            action(connection)
        } finally {
            lastCommandCompletedAtMs = SystemClock.elapsedRealtime().coerceAtLeast(1L)
        }
    }

    private suspend fun onTransportFailure(error: Exception) {
        var target: ConnectionTarget? = null
        var handled = false
        // Do not close a transport underneath an in-flight DTC request; all commands share this mutex.
        commandMutex.withLock {
            if (activeConnection != null) {
                target = lastConnectionTarget
                activeConnection = null
                activeInputStream = null
                activeOutputStream = null
                connectionManager.closeActiveTransport()
                mutableConnectionState.value = ConnectionState.Error("Connection lost: ${describeError(error)}")
                handled = true
            }
        }
        val reconnectTarget = target
        if (!handled || !mutableAutoReconnect.value || reconnectTarget == null || reconnectJob?.isActive == true) return
        reconnectJob = scope.launch(Dispatchers.IO) {
            for (waitMs in RECONNECT_BACKOFF_MS) {
                if (!mutableAutoReconnect.value || !isActive) return@launch
                delay(waitMs)
                if (!mutableAutoReconnect.value || !isActive) return@launch
                if (connectTarget(reconnectTarget, fromAutoReconnect = true)) return@launch
            }
            mutableConnectionState.value = ConnectionState.Error(
                "Connection lost and automatic reconnect attempts were unsuccessful. Check adapter power, pairing, IP/port, and PCM power, then reconnect manually.",
            )
        }
    }

    private fun publishNoData(pid: PidType, rawResponse: String?) {
        mutableSensorReadings.getValue(pid).value = SensorReading(
            value = null,
            unit = pid.unit,
            source = ReadingSource.VEHICLE,
            status = SensorStatus.NO_DATA,
            rawResponse = rawResponse,
        )
    }

    private fun resetSensorReadings() {
        mutableSensorReadings.forEach { (pid, state) -> state.value = waitingReading(pid) }
    }

    private fun isTransportFailure(error: Throwable): Boolean {
        val chain = generateSequence(error) { it.cause }.toList()
        if (chain.any { it is IOException }) return true
        val names = chain.map { it.javaClass.simpleName }
        if (names.any { it in setOf("BusInitException", "UnableToConnectException") }) return true
        val text = chain.joinToString(" ") { it.message.orEmpty() }.lowercase()
        return listOf(
            "socket closed", "connection reset", "broken pipe", "transport endpoint",
            "software caused connection abort", "unable to connect", "connection lost",
            "adapter not responding", "no prompt from adapter",
        ).any(text::contains)
    }

    private fun describeError(error: Throwable): String {
        val chain = generateSequence(error) { it.cause }.toList()
        val allText = chain.joinToString(" ") { it.message.orEmpty() }
        return when {
            chain.any { it.javaClass.simpleName == "BusInitException" } ->
                "SAE J1850 VPW initialization failed. Verify adapter power, PCM bench power/grounds, Class 2 wiring, and try again. $allText".trim()
            chain.any { it.javaClass.simpleName == "NoDataException" } ->
                "The adapter/PCM did not return data. Check the connection and PCM power. $allText".trim()
            error is SecurityException -> error.message ?: "Bluetooth permission was not granted."
            else -> error.message?.takeIf(String::isNotBlank) ?: "${error.javaClass.simpleName}: OBD connection failed."
        }
    }

    override fun close() {
        pollJob?.cancel()
        reconnectJob?.cancel()
        connectionManager.close()
        activeConnection = null
        activeInputStream = null
        activeOutputStream = null
        resetSessionCapabilities()
        resetSensorReadings()
        mutableConnectionState.value = ConnectionState.Disconnected
        scope.cancel()
    }

    companion object {
        const val MIN_INTER_COMMAND_DELAY_MS = 50L
        private const val POLL_CYCLE_DELAY_MS = 100L
        private const val IDLE_POLL_DELAY_MS = 100L
        private const val PID_MAX_RETRIES = 3
        /** Optional Mode 22 DIDs get one bounded response attempt per candidate before falling back. */
        private const val MODE22_MAX_RETRIES = 1
        private const val ADAPTER_AT_TIMEOUT_MS = 2_000L
        private const val ADAPTER_AT_QUIET_PERIOD_MS = 200L
        private const val ADAPTER_AT_READ_POLL_MS = 20L
        private const val PROMPT_CHAR_CODE = 0x3E
        private const val MIN_VALID_VOLTAGE = 5.0
        private const val MAX_VALID_VOLTAGE = 20.0
        private val RECONNECT_BACKOFF_MS = listOf(1_000L, 2_000L, 5_000L)

        private fun waitingReading(pid: PidType) = SensorReading(unit = pid.unit)
    }
}
