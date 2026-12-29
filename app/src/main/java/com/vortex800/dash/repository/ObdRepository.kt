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
import com.github.eltonvs.obd.connection.ObdDeviceConnection
import com.vortex800.dash.model.DashboardWidget
import com.vortex800.dash.model.PidType
import com.vortex800.dash.model.ReadingSource
import com.vortex800.dash.model.SensorReading
import com.vortex800.dash.model.SensorStatus
import com.vortex800.dash.obd.ElmAdapterVoltageDecoder
import com.vortex800.dash.obd.GmMode22Dids
import com.vortex800.dash.obd.Mode01PidCommand
import com.vortex800.dash.obd.Mode22ValueDecoder
import com.vortex800.dash.obd.DtcCategory
import com.vortex800.dash.obd.DtcQueryResult
import com.vortex800.dash.obd.DtcQueryStatus
import com.vortex800.dash.obd.DtcResponseParser
import com.vortex800.dash.obd.EnhancedCounterReading
import com.vortex800.dash.obd.EnhancedDataStatus
import com.vortex800.dash.obd.GmMisfireReport
import com.vortex800.dash.transport.ConnectionState
import com.vortex800.dash.transport.ConnectionTarget
import com.vortex800.dash.transport.ObdConnectionManager
import com.vortex800.dash.transport.WifiGatewayInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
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
    /** Extra PIDs required by an active trip recording, independent of what is visible on the dashboard. */
    private val mutableAdditionalPollPids = MutableStateFlow<Set<PidType>>(emptySet())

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
    private var gmMode22TransportUnsupported = false
    private val unsupportedMode22Dids = mutableSetOf<Pair<PidType, Int>>()
    private var pollJob: Job? = null
    private var reconnectJob: Job? = null
    private var lastConnectionTarget: ConnectionTarget? = null
    private var lastCommandCompletedAtMs: Long = 0L

    fun sensorFlow(pidType: PidType): StateFlow<SensorReading> = sensorReadings.getValue(pidType)

    /** Set this to the widgets that are actually placed on the currently visible dashboard. */
    fun setActiveWidgets(widgets: List<DashboardWidget>) {
        val previousRequired = (mutableActiveWidgets.value.map { it.pidType } + mutableAdditionalPollPids.value).toSet()
        val updatedWidgets = widgets.toList()
        val nextRequired = (updatedWidgets.map { it.pidType } + mutableAdditionalPollPids.value).toSet()
        mutableActiveWidgets.value = updatedWidgets

        // A PID re-added after being absent must not momentarily display its last old value as live.
        (nextRequired - previousRequired).forEach { pid ->
            val state = mutableSensorReadings.getValue(pid)
            val previous = state.value
            if (previous.status == SensorStatus.VALID && previous.value != null) {
                state.value = previous.copy(
                    value = null,
                    timestampEpochMillis = System.currentTimeMillis(),
                    source = ReadingSource.NONE,
                    status = SensorStatus.WAITING,
                    errorMessage = "Waiting for a fresh PCM response; the previous reading is withheld.",
                )
            }
        }
    }

    /** Only trip recording uses this to collect essential diagnostics that are not visible as gauges. */
    fun setAdditionalPollPids(pids: Set<PidType>) {
        mutableAdditionalPollPids.value = pids.toSet()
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

    suspend fun detectActiveWifiGateway(): WifiGatewayInfo? = withContext(Dispatchers.IO) {
        connectionManager.detectActiveWifiGateway()
    }

    suspend fun detectOpenWifiPort(host: String): Int? = connectionManager.detectOpenWifiPort(host)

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

    /** Read stored, pending, and permanent DTCs as independent Mode 03 / 07 / 0A requests. */
    suspend fun readDtcResults(): List<DtcQueryResult> = withContext(Dispatchers.IO) {
        connectionMutex.withLock {
            requireRealConnectionForDtc()
            val results = mutableListOf<DtcQueryResult>()
            for (category in DtcCategory.values()) {
                if (activeConnection == null) {
                    results += DtcQueryResult(
                        category, DtcQueryStatus.ERROR,
                        error = "Query not run because the adapter connection is no longer available.",
                    )
                    continue
                }
                val result = try {
                    val raw = executeRawAtCommand(category.requestService)
                    DtcResponseParser.parse(category, raw)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    if (isTransportFailure(error)) onTransportFailure(error)
                    DtcQueryResult(
                        category = category,
                        status = DtcQueryStatus.ERROR,
                        rawResponse = null,
                        error = describeError(error),
                    )
                }
                results += result
            }
            results
        }
    }

    /** Backward-compatible stored-DTC string used by the explicit post-clear re-read flow. */
    suspend fun readTroubleCodes(): String = withContext(Dispatchers.IO) {
        connectionMutex.withLock {
            requireRealConnectionForDtc()
            try {
                DtcResponseParser.parse(DtcCategory.STORED, executeRawAtCommand(DtcCategory.STORED.requestService)).displayText()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (isTransportFailure(error)) onTransportFailure(error)
                "Stored DTC read failed: ${describeError(error)}"
            }
        }
    }

    /** Read GM P01 current-window total and per-cylinder counters only on explicit user request. */
    suspend fun readGmMisfireDiagnostics(): GmMisfireReport = withContext(Dispatchers.IO) {
        connectionMutex.withLock {
            requireRealConnectionForDtc()
            val total = readGmCounter("Current-window total", GmMode22Dids.TOTAL_MISFIRES)
            val cylinders = buildList {
                GmMode22Dids.currentMisfireCylinderDids.forEachIndexed { index, did ->
                    if (activeConnection == null) {
                        add(EnhancedCounterReading(
                            label = "Cylinder ${index + 1}",
                            did = did,
                            status = EnhancedDataStatus.NOT_QUERIED,
                            error = "Not queried because adapter/PCM communication was lost during this scan.",
                        ))
                    } else {
                        add(readGmCounter("Cylinder ${index + 1}", did))
                    }
                }
            }
            val readings = listOf(total) + cylinders
            val overall = when {
                readings.any { it.status == EnhancedDataStatus.ERROR } -> EnhancedDataStatus.ERROR
                readings.any { it.status == EnhancedDataStatus.VALID } -> EnhancedDataStatus.VALID
                readings.all { it.status == EnhancedDataStatus.UNSUPPORTED } -> EnhancedDataStatus.UNSUPPORTED
                else -> EnhancedDataStatus.NO_DATA
            }
            GmMisfireReport(overallStatus = overall, total = total, cylinders = cylinders)
        }
    }

    private suspend fun readGmCounter(label: String, did: Int): EnhancedCounterReading {
        val now = System.currentTimeMillis()
        if (gmMode22TransportUnsupported) {
            return EnhancedCounterReading(label, did, EnhancedDataStatus.UNSUPPORTED, error = "Adapter did not accept the GM P01 physical header format.", timestampEpochMillis = now)
        }
        return try {
            val raw = executeP01Mode22Request(did)
            val value = Mode22ValueDecoder.decode(PidType.TOTAL_MISFIRES, did, raw)
            if (value != null && value.isFinite() && value >= 0.0 && value <= Int.MAX_VALUE) {
                EnhancedCounterReading(label, did, EnhancedDataStatus.VALID, value.toInt(), raw, timestampEpochMillis = System.currentTimeMillis())
            } else {
                val explicitlyUnsupported = isExplicitlyUnsupportedMode22Response(raw)
                val noData = isNoDataMode22Response(raw)
                EnhancedCounterReading(
                    label, did,
                    when { explicitlyUnsupported -> EnhancedDataStatus.UNSUPPORTED; noData -> EnhancedDataStatus.NO_DATA; else -> EnhancedDataStatus.ERROR },
                    rawResponse = raw,
                    error = when {
                        explicitlyUnsupported -> "PCM rejected this service/DID as unsupported."
                        noData -> "No positive PCM data; DID support is unverified."
                        else -> "Malformed or mismatched Mode 22 response."
                    },
                    timestampEpochMillis = System.currentTimeMillis(),
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            if (isTransportFailure(error)) onTransportFailure(error)
            EnhancedCounterReading(
                label, did,
                if (error is UnsupportedOperationException) EnhancedDataStatus.UNSUPPORTED else EnhancedDataStatus.ERROR,
                rawResponse = null,
                error = describeError(error),
                timestampEpochMillis = System.currentTimeMillis(),
            )
        }
    }

    /** Clears codes only on a real adapter/PCM connection; callers should confirm with the user. */
    suspend fun clearTroubleCodes(): String = withContext(Dispatchers.IO) {
        connectionMutex.withLock {
            requireRealConnectionForDtc()
            try {
                val response = executeCommand { connection -> connection.run(ResetTroubleCodesCommand()) }
                response.value.ifBlank { "Clear request sent; re-read codes to confirm PCM status." }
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
                    val pidsThisCycle = (mutableActiveWidgets.value.map { it.pidType } + mutableAdditionalPollPids.value).distinct()
                    if (pidsThisCycle.isEmpty()) {
                        delay(IDLE_POLL_DELAY_MS)
                        continue
                    }

                    for (pid in pidsThisCycle) {
                        if (!isActive) break
                        // Re-check just before TX: removed/hidden panels must not leave a stale PID queued.
                        if (!isPidRequiredForPolling(pid)) continue
                        try {
                            pollPid(pid)
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (error: Exception) {
                            if (isTransportFailure(error)) {
                                onTransportFailure(error)
                                return@launch
                            }
                            // A negative response may explicitly prove an OBD PID is unsupported; a timeout or
                            // malformed reply remains No data/Error instead of being treated as unsupported.
                            val raw = rawResponseFromError(error)
                            if (pid.mode01Pid != null && isExplicitlyUnsupportedMode01Response(error)) {
                                publishUnsupported(
                                    pid,
                                    rawResponse = raw,
                                    reason = "PCM explicitly rejected Mode 01 PID 0x${pid.mode01Pid.toString(16).uppercase().padStart(2, '0')}: ${describeError(error)}",
                                )
                            } else if (isNoDataMode01Response(error)) {
                                publishNoData(pid, rawResponse = raw, reason = "No valid reply was received: ${describeError(error)}")
                            } else {
                                publishError(pid, rawResponse = raw, reason = "Invalid or unsuccessful response: ${describeError(error)}")
                            }
                        }
                    }
                    val activeNow = (mutableActiveWidgets.value.map { it.pidType } + mutableAdditionalPollPids.value).distinct()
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

    /** Reads one standard PID or one verified-format GM-enhanced DID; no per-cylinder fallback is polled. */
    private suspend fun pollPid(pid: PidType) {
        if (pid == PidType.VOLTAGE) {
            pollVoltageWithAdapterFallback()
            return
        }
        if (pid == PidType.TOTAL_MISFIRES) {
            pollMode22Candidates(pid)
            return
        }

        val candidateDids = GmMode22Dids.candidatesFor(pid)
        if (candidateDids.isEmpty() && pid.mode01Pid == null) {
            publishUnsupported(
                pid,
                rawResponse = null,
                reason = "No verified GM P01 DID/conversion is configured for this PID on the target OSID; no request was sent.",
            )
            return
        }
        if (candidateDids.isEmpty()) {
            val response: ObdResponse = executeCommand { connection ->
                connection.run(Mode01PidCommand(pid), maxRetries = PID_MAX_RETRIES)
            }
            val parsed = response.value.toDoubleOrNull()
            if (parsed == null) publishError(pid, response.rawResponse.value, "Invalid or incomplete Mode 01 PID 0x${pid.mode01Pid?.toString(16)?.uppercase()?.padStart(2, '0')} response.")
            else publishValue(pid, parsed, response.rawResponse.value)
            return
        }
        pollMode22Candidates(pid)
    }

    private suspend fun pollMode22Candidates(pid: PidType) {
        var lastRawResponse: String? = null
        var lastErrorReason: String? = null
        for (did in GmMode22Dids.candidatesFor(pid)) {
            if (!isPidRequiredForPolling(pid)) return
            if (gmMode22TransportUnsupported) {
                publishUnsupported(pid, rawResponse = null, reason = "Adapter did not accept the required GM P01 physical header transaction.")
                return
            }
            if ((pid to did) in unsupportedMode22Dids) continue
            try {
                val raw = executeP01Mode22Request(did)
                lastRawResponse = raw
                val parsed = Mode22ValueDecoder.decode(pid, did, raw)
                if (parsed != null && parsed.isFinite() && (pid != PidType.TOTAL_MISFIRES || parsed >= 0.0)) {
                    publishValue(pid, parsed, raw)
                    return
                }
                if (isExplicitlyUnsupportedMode22Response(raw)) unsupportedMode22Dids += pid to did
                else if (isNoDataMode22Response(raw)) lastErrorReason = "PCM returned NO DATA for DID 0x${did.toString(16).uppercase().padStart(4, '0')}"
                else lastErrorReason = "Invalid or mismatched response for DID 0x${did.toString(16).uppercase().padStart(4, '0')}"
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (error is UnsupportedOperationException) {
                    gmMode22TransportUnsupported = true
                    publishUnsupported(pid, rawResponse = rawResponseFromError(error), reason = error.message)
                    return
                }
                if (isTransportFailure(error)) throw error
                lastRawResponse = rawResponseFromError(error) ?: lastRawResponse
                lastErrorReason = describeError(error)
                if (isExplicitlyUnsupportedMode22Response(error)) unsupportedMode22Dids += pid to did
            }
        }
        if (!isPidRequiredForPolling(pid)) return
        val candidates = GmMode22Dids.candidatesFor(pid)
        if (candidates.isNotEmpty() && candidates.all { (pid to it) in unsupportedMode22Dids }) {
            publishUnsupported(pid, lastRawResponse, "PCM explicitly rejected the configured GM DID(s) with an unsupported service/DID negative response.")
        } else if (lastRawResponse != null && isNoDataMode22Response(lastRawResponse)) {
            publishNoData(pid, lastRawResponse, lastErrorReason ?: "PCM returned NO DATA; DID support remains unverified.")
        } else if (!lastRawResponse.isNullOrBlank() || lastErrorReason != null) {
            publishError(pid, lastRawResponse, "${lastErrorReason ?: "Invalid or mismatched Mode 22 response"}. DID support is unverified unless the PCM explicitly rejects it.")
        } else {
            publishNoData(pid, null, "No positive Mode 22 response was received. DID support is unverified.")
        }
    }

    /**
     * For voltage, try standard Mode 01 0142 once per session until it is known unsupported, then
     * try GM ignition-1 DID 221141, then the adapter's exact ASCII command ATRV. The raw adapter
     * path intentionally bypasses ObdCommand/ObdRawResponse hex normalization.
     */
    private suspend fun pollVoltageWithAdapterFallback() {
        val pid = PidType.VOLTAGE
        if (!isPidRequiredForPolling(pid)) return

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

        if (!isPidRequiredForPolling(pid)) return
        if (!mode22VoltageUnsupported) {
            try {
                val raw = executeP01Mode22Request(GmMode22Dids.IGNITION_1_VOLTAGE)
                lastRawResponse = raw
                val voltage = Mode22ValueDecoder.decode(pid, GmMode22Dids.IGNITION_1_VOLTAGE, raw)
                if (isUsableVoltage(voltage)) {
                    publishValue(pid, requireNotNull(voltage), lastRawResponse)
                    return
                }
                if (isNoDataMode22Response(raw) || isExplicitlyUnsupportedMode22Response(raw)) mode22VoltageUnsupported = true
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (isTransportFailure(error)) throw error
                if (error is UnsupportedOperationException) {
                    gmMode22TransportUnsupported = true
                    mode22VoltageUnsupported = true
                } else if (isNoDataMode22Response(error) || isExplicitlyUnsupportedMode22Response(error)) mode22VoltageUnsupported = true
            }
        }

        if (!isPidRequiredForPolling(pid)) return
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

        if (isPidRequiredForPolling(pid)) publishNoData(pid, lastRawResponse)
    }

    /** Literal adapter command path sharing the exact same mutex and completion-to-start cooldown. */
    private suspend fun executeRawAtCommand(command: String): String = commandMutex.withLock {
        executeRawAdapterCommandLocked(command)
    }

    /** Sends one GM P01 physical Mode 22 transaction and always restores the functional OBD header. */
    private suspend fun executeP01Mode22Request(dataIdentifier: Int): String {
        if (gmMode22TransportUnsupported) throw UnsupportedOperationException(
            "GM P01 Mode 22 is unsupported because adapter header selection was rejected earlier in this session.",
        )
        require(dataIdentifier in 0x0000..0xFFFF)
        val didHex = dataIdentifier.toString(16).uppercase().padStart(4, '0')
        return commandMutex.withLock {
            var physicalHeaderSelectionAttempted = false
            try {
                // Restore the standard functional header even if the adapter replies strangely to
                // ATSH; do not assume a malformed acknowledgement means the header was unchanged.
                physicalHeaderSelectionAttempted = true
                val headerResponse = executeRawAdapterCommandLocked("ATSH6C10F1")
                if (!Regex("(?:^|[\\r\\n])\\s*OK\\s*(?:$|[\\r\\n])", RegexOption.IGNORE_CASE).containsMatchIn(headerResponse)) {
                    gmMode22TransportUnsupported = true
                    throw UnsupportedOperationException(
                        "Adapter rejected ATSH6C10F1 required for GM P01 VPW Mode 22; raw response [$headerResponse]",
                    )
                }
                // GM service 22 requires the two-byte DID followed by the single-response data-rate byte 01.
                executeRawAdapterCommandLocked("22${didHex}01")
            } finally {
                if (physicalHeaderSelectionAttempted) {
                    try {
                        withContext(NonCancellable) {
                            val restore = executeRawAdapterCommandLocked("ATSH686AF1")
                            if (!Regex("(?:^|[\\r\\n])\\s*OK\\s*(?:$|[\\r\\n])", RegexOption.IGNORE_CASE).containsMatchIn(restore)) {
                                throw IOException("Failed to restore functional OBD header after GM Mode 22; response [$restore].")
                            }
                        }
                    } catch (restoreError: Exception) {
                        throw IOException("GM Mode 22 header restore failed; adapter must be reinitialized before further OBD polling.", restoreError)
                    }
                }
            }
        }
    }

    /** Caller must hold commandMutex; each command still respects the minimum inter-command delay. */
    private suspend fun executeRawAdapterCommandLocked(command: String): String {
        val last = lastCommandCompletedAtMs
        if (last > 0L) {
            val remaining = MIN_INTER_COMMAND_DELAY_MS - (SystemClock.elapsedRealtime() - last)
            if (remaining > 0L) delay(remaining)
        }
        val input = activeInputStream ?: throw IOException("OBD input stream is not connected.")
        val output = activeOutputStream ?: throw IOException("OBD output stream is not connected.")
        return try {
            withContext(Dispatchers.IO) {
                output.write((command + "\r").toByteArray(Charsets.US_ASCII))
                output.flush()
            }
            val response = readRawAdapterResponse(input)
            if (response.isBlank()) throw IOException("ELM adapter returned no response to $command (no prompt/bytes).")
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

    private fun isNoDataMode01Response(error: Throwable): Boolean {
        val text = throwableDiagnosticText(error)
        val compact = text.filter { it.isLetterOrDigit() }.uppercase()
        return compact.contains("NODATA") || generateSequence(error) { it.cause }.any { it.javaClass.simpleName == "NoDataException" }
    }

    private fun isExplicitlyUnsupportedMode01Response(error: Throwable): Boolean =
        isExplicitlyUnsupportedMode01Response(throwableDiagnosticText(error))

    private fun isExplicitlyUnsupportedMode01Response(rawResponse: String): Boolean {
        val compact = rawResponse.filter { it.isLetterOrDigit() }.uppercase()
        return Regex("7F01(?:11|12|31)").containsMatchIn(compact)
    }

    private fun isUnsupportedMode01VoltageResponse(error: Throwable): Boolean =
        isUnsupportedMode01VoltageResponse(throwableDiagnosticText(error))

    private fun isUnsupportedMode01VoltageResponse(rawResponse: String): Boolean {
        val compact = rawResponse.filter { it.isLetterOrDigit() }.uppercase()
        return compact.contains("NODATA") || compact.contains("7F0112")
    }

    private fun isNoDataMode22Response(rawResponse: String): Boolean {
        val compact = rawResponse.filter { it.isLetterOrDigit() }.uppercase()
        return compact.contains("NODATA") || compact.contains("UNABLETOCONNECT")
    }

    private fun isExplicitlyUnsupportedMode22Response(error: Throwable): Boolean =
        isExplicitlyUnsupportedMode22Response(throwableDiagnosticText(error))

    private fun isExplicitlyUnsupportedMode22Response(rawResponse: String): Boolean {
        val compact = rawResponse.filter { it.isLetterOrDigit() }.uppercase()
        // Only standard negative response NRCs for unsupported service/subfunction/DID qualify.
        return Regex("7F22(?:11|12|31)").containsMatchIn(compact)
    }

    private fun isNoDataMode22Response(error: Throwable): Boolean =
        isNoDataMode22Response(throwableDiagnosticText(error))

    private fun rawResponseFromError(error: Throwable): String? {
        val diagnostic = throwableDiagnosticText(error)
        return Regex("""raw response \[([^]]*)\]""", RegexOption.IGNORE_CASE)
            .find(diagnostic)?.groupValues?.getOrNull(1)
    }

    private fun throwableDiagnosticText(error: Throwable): String =
        generateSequence(error) { it.cause }.joinToString(" ") { "${it.javaClass.simpleName} ${it}" }

    private fun resetSessionCapabilities() {
        mode01VoltageUnsupported = false
        mode22VoltageUnsupported = false
        gmMode22TransportUnsupported = false
        unsupportedMode22Dids.clear()
    }

    private fun isUsableVoltage(value: Double?): Boolean =
        value != null && value.isFinite() && value in MIN_VALID_VOLTAGE..MAX_VALID_VOLTAGE

    private fun publishValue(pid: PidType, value: Double, rawResponse: String?) {
        val now = System.currentTimeMillis()
        mutableSensorReadings.getValue(pid).value = SensorReading(
            value = value,
            unit = pid.unit,
            timestampEpochMillis = now,
            source = ReadingSource.VEHICLE,
            status = SensorStatus.VALID,
            rawResponse = rawResponse,
            lastSuccessfulTimestampEpochMillis = now,
            errorMessage = null,
        )
    }

    private fun publishError(pid: PidType, rawResponse: String?, reason: String) {
        val previous = mutableSensorReadings.getValue(pid).value
        mutableSensorReadings.getValue(pid).value = SensorReading(
            value = null,
            unit = pid.unit,
            source = ReadingSource.VEHICLE,
            status = SensorStatus.ERROR,
            rawResponse = rawResponse,
            lastSuccessfulTimestampEpochMillis = previous.lastSuccessfulTimestampEpochMillis,
            errorMessage = reason,
        )
    }

    private fun publishUnsupported(pid: PidType, rawResponse: String?, reason: String? = null) {
        val previous = mutableSensorReadings.getValue(pid).value
        mutableSensorReadings.getValue(pid).value = SensorReading(
            value = null,
            unit = pid.unit,
            source = ReadingSource.VEHICLE,
            status = SensorStatus.UNSUPPORTED,
            rawResponse = rawResponse,
            lastSuccessfulTimestampEpochMillis = previous.lastSuccessfulTimestampEpochMillis,
            errorMessage = reason ?: "No verified request and conversion are configured for ${pid.displayName}.",
        )
    }

    private fun isPidRequiredForPolling(pid: PidType): Boolean =
        mutableActiveWidgets.value.any { it.pidType == pid } || pid in mutableAdditionalPollPids.value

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
                // Do not leave the last numeric measurement visible as if it were current after loss.
                mutableSensorReadings.forEach { (pid, state) ->
                    val previous = state.value
                    if (previous.source == ReadingSource.VEHICLE && previous.status == SensorStatus.VALID) {
                        state.value = SensorReading(
                            value = null,
                            unit = pid.unit,
                            source = ReadingSource.VEHICLE,
                            status = SensorStatus.ERROR,
                            rawResponse = previous.rawResponse,
                            lastSuccessfulTimestampEpochMillis = previous.lastSuccessfulTimestampEpochMillis,
                            errorMessage = "Connection lost: ${describeError(error)}",
                        )
                    }
                }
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

    private fun publishNoData(pid: PidType, rawResponse: String?, reason: String? = null) {
        val previous = mutableSensorReadings.getValue(pid).value
        mutableSensorReadings.getValue(pid).value = SensorReading(
            value = null,
            unit = pid.unit,
            source = ReadingSource.VEHICLE,
            status = SensorStatus.NO_DATA,
            rawResponse = rawResponse,
            lastSuccessfulTimestampEpochMillis = previous.lastSuccessfulTimestampEpochMillis,
            errorMessage = reason ?: "No valid response for ${pid.displayName} (Mode 01 PID ${pid.mode01Pid?.let { "0x" + it.toString(16).uppercase().padStart(2, '0') } ?: "GM-enhanced"}).",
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
            "adapter not responding", "no prompt from adapter", "returned no response", "header restore failed",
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
