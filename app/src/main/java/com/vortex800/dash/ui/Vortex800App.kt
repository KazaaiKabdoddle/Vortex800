package com.vortex800.dash.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowInsetsCompat
import com.vortex800.dash.model.SensorReading
import androidx.core.content.FileProvider
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.Warning
import com.vortex800.dash.alerts.ThresholdAlertManager
import com.vortex800.dash.data.DashboardProfileStore
import com.vortex800.dash.model.DashboardProfile
import com.vortex800.dash.model.DashboardProfileCollection
import com.vortex800.dash.model.DashboardProfileJson
import com.vortex800.dash.model.DashboardThemePreset
import com.vortex800.dash.model.DashboardWidget
import com.vortex800.dash.model.GaugeStyle
import com.vortex800.dash.model.PidType
import com.vortex800.dash.logging.TripCsvDocument
import com.vortex800.dash.logging.TripCsvLogger
import com.vortex800.dash.repository.ObdRepository
import com.vortex800.dash.repository.PcmInfoSnapshot
import com.vortex800.dash.obd.FreezeFrameValue
import com.vortex800.dash.obd.DtcCategory
import com.vortex800.dash.obd.DtcQueryResult
import com.vortex800.dash.obd.DtcQueryStatus
import com.vortex800.dash.obd.DtcDiagnosticReportExporter
import com.vortex800.dash.obd.GmMisfireReport
import com.vortex800.dash.transport.BluetoothDeviceInfo
import com.vortex800.dash.transport.ConnectionState
import com.vortex800.dash.transport.WifiGatewayInfo
import com.vortex800.dash.transport.UsbSerialDeviceInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.UUID

private enum class MainDestination(val label: String, val compact: String, val navLabel: String) {
    DASHBOARD("Dashboard", "DASH", "Dash"),
    CONNECTION("Connection", "LINK", "Link"),
    DIAGNOSTICS("DTC Diagnostics", "DTC", "DTCs"),
    GRAPHS("Graphs", "GRAPHS", "Graphs"),
    TERMINAL("Terminal", "TERM", "Term"),
}

private data class WifiAdapterPreset(val id: String, val label: String, val host: String)

private const val WIFI_PROFILE_DETECTED_GATEWAY = "detected-gateway"
private const val WIFI_PROFILE_CUSTOM = "custom-manual"

private data class TripSummary(
    val durationSeconds: Long, val peakRpm: Double?, val peakCoolant: Double?,
    val minVoltage: Double?, val maxVoltage: Double?, val maxFuelTrimAbs: Double?,
)
private val WIFI_ADAPTER_PRESETS = listOf(
    WifiAdapterPreset("elm-vlinker", "ELM327 / vLinker Wi-Fi (192.168.0.10)", "192.168.0.10"),
    WifiAdapterPreset("obdlink-mx", "OBDLink MX Wi-Fi (192.168.0.10)", "192.168.0.10"),
    WifiAdapterPreset("vgate-icar", "Vgate iCar Wi-Fi (192.168.0.10)", "192.168.0.10"),
    WifiAdapterPreset("alt-subnet", "Alt OBD Wi-Fi Subnet (192.168.1.10)", "192.168.1.10"),
)

@Composable
fun Vortex800App(repository: ObdRepository, thresholdAlertManager: ThresholdAlertManager) {
    val context = LocalContext.current
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val profileStore = remember { DashboardProfileStore(context.applicationContext) }
    val scope = rememberCoroutineScope()
    var profileCollection by remember { mutableStateOf(DashboardProfileCollection.defaults()) }
    var profilesLoaded by remember { mutableStateOf(false) }
    var destination by rememberSaveable { mutableStateOf(MainDestination.DASHBOARD) }
    var editMode by remember { mutableStateOf(false) }
    var fullScreenHud by rememberSaveable { mutableStateOf(false) }
    var showProfiles by remember { mutableStateOf(false) }
    var showWidgetEditor by remember { mutableStateOf(false) }
    var widgetBeingEdited by remember { mutableStateOf<DashboardWidget?>(null) }
    var showAddPanelDialog by remember { mutableStateOf(false) }
    var addPanelPid by remember { mutableStateOf(PidType.RPM) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    val tripCsvLogger = remember { TripCsvLogger() }
    var isRecording by remember { mutableStateOf(false) }
    var showTripLogDialog by remember { mutableStateOf(false) }
    var pendingTripDocument by remember { mutableStateOf<TripCsvDocument?>(null) }
    var tripStartedElapsedMs by remember { mutableStateOf(0L) }
    var tripPeakRpm by remember { mutableStateOf<Double?>(null) }
    var tripPeakCoolant by remember { mutableStateOf<Double?>(null) }
    var tripMinVoltage by remember { mutableStateOf<Double?>(null) }
    var tripMaxVoltage by remember { mutableStateOf<Double?>(null) }
    var tripMaxFuelTrimAbs by remember { mutableStateOf<Double?>(null) }
    var tripSummary by remember { mutableStateOf<TripSummary?>(null) }
    var voiceAlertsMuted by remember { mutableStateOf(false) }
    var graphSelectedPids by remember { mutableStateOf(TelemetryGraphViewModel.DEFAULT_GRAPH_PIDS) }

    LaunchedEffect(profileStore) {
        profileCollection = runCatching { profileStore.load() }.getOrElse { DashboardProfileCollection.defaults() }
        profilesLoaded = true
    }
    LaunchedEffect(profileCollection, profilesLoaded) {
        if (profilesLoaded) {
            delay(350)
            runCatching { profileStore.save(profileCollection) }
                .onFailure { statusMessage = "Could not save dashboard preferences: ${it.message ?: it.javaClass.simpleName}" }
        }
    }

    val activeProfile = profileCollection.activeProfile()
    val connectionState by repository.connectionState.collectAsStateWithLifecycle()
    val autoReconnectEnabled by repository.autoReconnectEnabled.collectAsStateWithLifecycle()
    val isSimulator = (connectionState as? ConnectionState.Connected)?.transportName == "Simulator Mode"

    val activePidSignature = activeProfile.widgets.map { it.id to it.pidType }
    LaunchedEffect(destination, activePidSignature, graphSelectedPids) {
        // Graphs reuses the repository's existing active-PID scheduler and StateFlows. No new
        // transport or polling path is introduced; only the visible chart channels are activated.
        val visiblePids = when (destination) {
            MainDestination.DASHBOARD -> activeProfile.widgets
            MainDestination.GRAPHS -> graphSelectedPids.map { pid -> DashboardWidget(pidType = pid) }
            else -> emptyList()
        }
        repository.setActiveWidgets(visiblePids)
    }

    KeepScreenAwake(enabled = destination == MainDestination.DASHBOARD && !editMode, profile = activeProfile)
    ImmersiveHud(enabled = fullScreenHud && destination == MainDestination.DASHBOARD)

    LaunchedEffect(voiceAlertsMuted, thresholdAlertManager) {
        thresholdAlertManager.setMuted(voiceAlertsMuted)
    }

    // This effect collects the active sensors only for threshold evaluation; each gauge itself
    // continues collecting only its own StateFlow and does not depend on a canvas-wide state.
    LaunchedEffect(activeProfile.widgets, destination, editMode, repository, thresholdAlertManager) {
        val pids = activeProfile.widgets.map { it.pidType }.distinct()
        if (pids.isEmpty()) {
            thresholdAlertManager.evaluate(activeProfile.widgets, emptyMap(), driveMode = false)
        } else {
            combine(pids.map { repository.sensorFlow(it) }) { values ->
                pids.mapIndexed { index, pid -> pid to values[index] }.toMap()
            }.collect { readings ->
                thresholdAlertManager.evaluate(
                    widgets = activeProfile.widgets,
                    readings = readings,
                    driveMode = destination == MainDestination.DASHBOARD && !editMode,
                )
            }
        }
    }

    fun recordTripSnapshot(readings: Map<PidType, SensorReading>) {
        tripCsvLogger.record(readings)
        fun valid(pid: PidType): Double? = readings[pid]?.takeIf { it.status.name == "VALID" }?.value?.takeIf { it.isFinite() }
        valid(PidType.RPM)?.let { tripPeakRpm = maxOf(tripPeakRpm ?: it, it) }
        valid(PidType.COOLANT_TEMP)?.let { tripPeakCoolant = maxOf(tripPeakCoolant ?: it, it) }
        valid(PidType.VOLTAGE)?.let { value -> tripMinVoltage = minOf(tripMinVoltage ?: value, value); tripMaxVoltage = maxOf(tripMaxVoltage ?: value, value) }
        listOf(PidType.SHORT_TERM_FUEL_TRIM, PidType.LONG_TERM_FUEL_TRIM, PidType.SHORT_TERM_FUEL_TRIM_BANK_2, PidType.LONG_TERM_FUEL_TRIM_BANK_2)
            .mapNotNull(::valid).maxOfOrNull { kotlin.math.abs(it) }?.let { tripMaxFuelTrimAbs = maxOf(tripMaxFuelTrimAbs ?: it, it) }
    }

    LaunchedEffect(isRecording, isSimulator, repository) {
        if (!isRecording) return@LaunchedEffect
        if (isSimulator) {
            // Simulator data is explicitly labelled by its ReadingSource and sampled at 2 Hz.
            while (true) {
                delay(500L)
                val pids = tripCsvLogger.activeColumns
                recordTripSnapshot(pids.associateWith { repository.sensorFlow(it).value })
            }
        } else {
            // Keep collecting when the user opens Diagnostics/Connection; logging is not a page effect.
            repository.telemetrySnapshots.collect { snapshot ->
                val pids = tripCsvLogger.activeColumns
                recordTripSnapshot(pids.associateWith { pid -> snapshot[pid] ?: repository.sensorFlow(pid).value })
            }
        }
    }

    fun startTripRecording() {
        if (pendingTripDocument != null) {
            showTripLogDialog = true
            statusMessage = "Export or discard the previous trip log before starting another recording."
            return
        }
        val activePids = (activeProfile.widgets.map { it.pidType } + TripCsvLogger.REQUIRED_TELEMETRY_PIDS).distinct()
        repository.setAdditionalPollPids(TripCsvLogger.REQUIRED_TELEMETRY_PIDS.toSet())
        tripCsvLogger.start(activePids)
        tripStartedElapsedMs = System.nanoTime() / 1_000_000L
        tripPeakRpm = null; tripPeakCoolant = null; tripMinVoltage = null; tripMaxVoltage = null; tripMaxFuelTrimAbs = null
        tripSummary = null
        isRecording = true
        statusMessage = "Trip recording started · ${activePids.size} PID columns, including RPM/TPS, both banks' trims, MAF, voltage, and the current-window misfire PID."
    }

    fun stopTripRecording() {
        isRecording = false
        repository.setAdditionalPollPids(emptySet())
        val document = tripCsvLogger.stop()
        if (document == null) {
            statusMessage = "Recording stopped; no telemetry rows were captured."
            return
        }
        pendingTripDocument = document
        tripSummary = TripSummary(
            durationSeconds = (((System.nanoTime() / 1_000_000L) - tripStartedElapsedMs).coerceAtLeast(0L) / 1000L),
            peakRpm = tripPeakRpm, peakCoolant = tripPeakCoolant, minVoltage = tripMinVoltage,
            maxVoltage = tripMaxVoltage, maxFuelTrimAbs = tripMaxFuelTrimAbs,
        )
        showTripLogDialog = true
        statusMessage = "Recording stopped · ${document.rowCount} row(s) ready to export."
    }

    fun updateActiveProfile(transform: (DashboardProfile) -> DashboardProfile) {
        val old = profileCollection.activeProfile()
        val updated = transform(old).copy(updatedAtEpochMillis = System.currentTimeMillis())
        profileCollection = profileCollection.copy(
            activeProfileId = updated.id,
            profiles = profileCollection.profiles.map { if (it.id == old.id) updated else it },
        )
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val result = runCatching {
                    context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use {
                        it.write(DashboardProfileJson.encode(profileCollection.activeProfile()))
                    } ?: error("Android could not open the selected export destination.")
                }
                statusMessage = result.fold({ "Exported ${profileCollection.activeProfile().name} as JSON." }, { "Export failed: ${it.message ?: it.javaClass.simpleName}" })
            }
        }
    }
    val tripCsvSaveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri: Uri? ->
        val document = pendingTripDocument
        if (uri != null && document != null) {
            scope.launch {
                val result = runCatching {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { output ->
                            output.write(document.csv.toByteArray(Charsets.UTF_8))
                        } ?: error("Android could not open the selected CSV destination.")
                    }
                }
                statusMessage = result.fold(
                    { "Saved ${document.fileName} · ${document.rowCount} row(s)." },
                    { "CSV save failed: ${it.message ?: it.javaClass.simpleName}. The log remains available for retry." },
                )
                if (result.isSuccess) {
                    pendingTripDocument = null
                    showTripLogDialog = false
                } else {
                    showTripLogDialog = true
                }
            }
        } else if (document != null) {
            statusMessage = "CSV save cancelled. The recorded log is still available to save or share."
            showTripLogDialog = true
        }
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val result = runCatching {
                    val json = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                        ?: error("Could not read the selected JSON file.")
                    val decoded = DashboardProfileJson.decode(json)
                    require(decoded.name.isNotBlank()) { "The profile name is blank." }
                    require(decoded.widgets.size <= DashboardProfileStore.MAX_WIDGETS_PER_PROFILE) { "The profile has too many panels." }
                    require(decoded.widgets.map { it.id }.toSet().size == decoded.widgets.size && decoded.widgets.none { it.id.isBlank() }) { "The profile contains duplicate or blank widget IDs." }
                    require(decoded.widgets.all { widget ->
                        widget.xOffsetDp.isFinite() && widget.yOffsetDp.isFinite() && widget.xOffsetDp in 0f..10000f && widget.yOffsetDp in 0f..10000f &&
                            widget.widthDp.isFinite() && widget.heightDp.isFinite() && widget.widthDp in 112f..1000f && widget.heightDp in 72f..1000f &&
                            (widget.warningThreshold == null || widget.warningThreshold.isFinite()) &&
                            (widget.lowWarningThreshold == null || widget.lowWarningThreshold.isFinite())
                    }) { "The profile contains invalid panel positions, dimensions or thresholds." }
                    val uniqueName = if (profileCollection.profiles.any { it.name.equals(decoded.name, ignoreCase = true) }) "${decoded.name} (Import)" else decoded.name
                    val imported = decoded.copy(id = UUID.randomUUID().toString(), name = uniqueName, updatedAtEpochMillis = System.currentTimeMillis())
                    profileCollection = profileCollection.copy(activeProfileId = imported.id, profiles = profileCollection.profiles + imported)
                }
                statusMessage = result.fold({ "Imported JSON profile and made it active." }, { "Import failed: ${it.message ?: it.javaClass.simpleName}" })
            }
        }
    }

    val csvReplayLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val result = runCatching {
                    val csv = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                            ?: error("Could not read the selected CSV file.")
                    }
                    val fileName = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                        if (cursor.moveToFirst()) cursor.getString(cursor.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME)) else null
                    } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Vortex800_trip.csv"
                    if (isRecording) {
                        tripCsvLogger.cancel()
                        isRecording = false
                    }
                    repository.loadCsvReplay(csv, fileName)
                }
                statusMessage = result.fold(
                    { "Loaded saved trip for replay." },
                    { "CSV replay load failed: ${it.message ?: it.javaClass.simpleName}" },
                )
            }
        }
    }
    val replayState by repository.replayState.collectAsStateWithLifecycle()
    fun launchCsvReplayPicker() = csvReplayLauncher.launch(arrayOf("text/*", "text/csv", "text/comma-separated-values"))

    VortexTheme(activeProfile) {
        Scaffold(
            modifier = Modifier
                .background(MaterialTheme.colorScheme.background)
                .then(if (fullScreenHud) Modifier else Modifier.statusBarsPadding())
                .then(if (isLandscape) Modifier.displayCutoutPadding() else Modifier)
                .fillMaxSize(),
            // Apply the status-bar inset before measuring the Scaffold/header in either orientation.
            // Portrait keeps Scaffold's existing content insets; landscape retains its cutout handling.
            contentWindowInsets = if (fullScreenHud || isLandscape) WindowInsets(0, 0, 0, 0) else ScaffoldDefaults.contentWindowInsets,
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                if (!fullScreenHud) {
                if (isLandscape) {
                    Row(
                        Modifier.fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                            .height(44.dp)
                            .background(MaterialTheme.colorScheme.background)
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text("VORTEX800", modifier = Modifier.widthIn(min = 88.dp, max = 100.dp), color = MaterialTheme.colorScheme.primary, fontSize = 16.sp, fontWeight = FontWeight.Black, maxLines = 1)
                        Text("SIM", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1)
                        Switch(
                            checked = isSimulator,
                            enabled = !replayState.isReplayActive,
                            onCheckedChange = { enabled -> scope.launch { if (enabled) repository.startSimulator() else if (isSimulator) repository.disconnect() } },
                        )
                        if (destination == MainDestination.DASHBOARD) {
                            Text(if (editMode) "EDIT" else "DRIVE", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                            Switch(checked = editMode, onCheckedChange = { editMode = it })
                            TextButton(enabled = !replayState.isReplayActive, onClick = { if (isRecording) stopTripRecording() else startTripRecording() }, contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)) {
                                Text(if (replayState.isReplayActive) "REPLAY" else "● REC", color = if (isRecording) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Black, maxLines = 1, fontSize = 11.sp)
                            }
                            IconButton(onClick = { voiceAlertsMuted = !voiceAlertsMuted; thresholdAlertManager.setMuted(voiceAlertsMuted) }, modifier = Modifier.size(32.dp)) {
                                Text(if (voiceAlertsMuted) "🔇" else "🔊", fontSize = 16.sp, maxLines = 1)
                            }
                            OutlinedButton(onClick = ::launchCsvReplayPicker, modifier = Modifier.weight(1f).height(28.dp).defaultMinSize(minWidth = 1.dp, minHeight = 28.dp), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) { Text("Load CSV", fontSize = 11.sp, maxLines = 1) }
                            OutlinedButton(onClick = { showProfiles = true }, modifier = Modifier.weight(1f).height(28.dp).defaultMinSize(minWidth = 1.dp, minHeight = 28.dp), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) { Text("Profiles", fontSize = 11.sp, maxLines = 1) }
                        } else {
                            Text(destination.label.uppercase(Locale.US), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1)
                            Spacer(Modifier.weight(1f))
                            Text(connectionLabel(connectionState), color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                } else {
                    Column(
                        Modifier.fillMaxWidth()
                            .then(if (isLandscape) Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)) else Modifier)
                            .background(MaterialTheme.colorScheme.background),
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("VORTEX800", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black)
                                Text("OBD-II Diagnostic Power at Your Fingertips", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("SIMULATOR", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelSmall)
                                Switch(
                                    checked = isSimulator,
                                    enabled = !replayState.isReplayActive,
                                    onCheckedChange = { enabled ->
                                        scope.launch {
                                            if (enabled) repository.startSimulator() else if (isSimulator) repository.disconnect()
                                        }
                                    },
                                )
                            }
                        }
                        if (destination == MainDestination.DASHBOARD) {
                            Column(
                                Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(if (editMode) "EDIT" else "DRIVE", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                                    Switch(checked = editMode, onCheckedChange = { editMode = it })
                                    if (editMode) {
                                        TextButton(onClick = { updateActiveProfile { it.copy(snapToGrid = !it.snapToGrid) } }) {
                                            Text(if (activeProfile.snapToGrid) "Snap ON" else "Snap OFF", maxLines = 1)
                                        }
                                    }
                                    TextButton(enabled = !replayState.isReplayActive, onClick = { if (isRecording) stopTripRecording() else startTripRecording() }) {
                                        Text(if (replayState.isReplayActive) "REPLAY" else if (isRecording) "● REC" else "● REC", color = if (isRecording) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Black, maxLines = 1)
                                    }
                                    if (pendingTripDocument != null) {
                                        TextButton(onClick = { showTripLogDialog = true }, contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)) { Text("EXPORT", maxLines = 1) }
                                    }
                                    IconButton(onClick = {
                                        voiceAlertsMuted = !voiceAlertsMuted
                                        thresholdAlertManager.setMuted(voiceAlertsMuted)
                                    }) {
                                        Text(if (voiceAlertsMuted) "🔇" else "🔊")
                                    }
                                }
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    OutlinedButton(
                                        onClick = ::launchCsvReplayPicker,
                                        modifier = Modifier.weight(1f).height(32.dp).defaultMinSize(minWidth = 1.dp, minHeight = 32.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                    ) {
                                        Text("Load CSV", fontSize = 12.sp, maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = { showProfiles = true },
                                        modifier = Modifier.weight(1f).height(32.dp).defaultMinSize(minWidth = 1.dp, minHeight = 32.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                    ) {
                                        Text("Profiles", fontSize = 12.sp, maxLines = 1)
                                    }
                                }
                            }
                        } else {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(destination.label.uppercase(Locale.US), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.weight(1f))
                                Text(connectionLabel(connectionState), color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        if (isSimulator) {
                            Text(
                                "SIMULATOR ACTIVE · SYNTHETIC VALUES — NOT PCM DATA",
                                color = Color(0xFFFFB300),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Black,
                                modifier = Modifier.padding(start = 16.dp, end = 12.dp, bottom = 6.dp),
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
                }
            },
            bottomBar = {
                if (!fullScreenHud) {
                    if (isLandscape) {
                        Row(
                            Modifier.fillMaxWidth()
                                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                                .height(44.dp)
                                .background(MaterialTheme.colorScheme.surface)
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            MainDestination.values().forEach { page ->
                                val selected = destination == page
                                Row(
                                    modifier = Modifier.weight(1f).fillMaxSize()
                                        .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent, shape = MaterialTheme.shapes.large)
                                        .clickable { if (destination != page && isRecording) stopTripRecording(); destination = page }
                                        .padding(horizontal = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                ) {
                                    val iconTint = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                    when (page) {
                                        MainDestination.DASHBOARD -> Icon(Icons.Rounded.Speed, contentDescription = "Dashboard", modifier = Modifier.size(18.dp), tint = iconTint)
                                        MainDestination.CONNECTION -> Icon(Icons.Rounded.BluetoothConnected, contentDescription = "Connection", modifier = Modifier.size(18.dp), tint = iconTint)
                                        MainDestination.DIAGNOSTICS -> Icon(Icons.Rounded.Warning, contentDescription = "DTCs", modifier = Modifier.size(18.dp), tint = iconTint)
                                        MainDestination.GRAPHS -> Icon(Icons.AutoMirrored.Rounded.ShowChart, contentDescription = "Graphs", modifier = Modifier.size(18.dp), tint = iconTint)
                                        MainDestination.TERMINAL -> Icon(Icons.Rounded.Code, contentDescription = "Terminal", modifier = Modifier.size(18.dp), tint = iconTint)
                                    }
                                    Text(page.navLabel, modifier = Modifier.padding(start = 3.dp), color = iconTint, fontSize = 11.sp, maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    } else {
                        NavigationBar(
                            modifier = Modifier.fillMaxWidth(),
                            windowInsets = NavigationBarDefaults.windowInsets,
                            containerColor = MaterialTheme.colorScheme.surface,
                        ) {
                            MainDestination.values().forEach { page ->
                                NavigationBarItem(
                                    modifier = Modifier.weight(1f), selected = destination == page,
                                    onClick = { if (destination != page && isRecording) stopTripRecording(); destination = page },
                                    icon = {
                                        when (page) {
                                            MainDestination.DASHBOARD -> Icon(Icons.Rounded.Speed, contentDescription = "Dashboard")
                                            MainDestination.CONNECTION -> Icon(Icons.Rounded.BluetoothConnected, contentDescription = "Connection")
                                            MainDestination.DIAGNOSTICS -> Icon(Icons.Rounded.Warning, contentDescription = "DTCs")
                                            MainDestination.GRAPHS -> Icon(Icons.AutoMirrored.Rounded.ShowChart, contentDescription = "Graphs")
                                            MainDestination.TERMINAL -> Icon(Icons.Rounded.Code, contentDescription = "Terminal")
                                        }
                                    },
                                    label = { Text(page.navLabel, maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelSmall) },
                                )
                            }
                        }
                    }
                }
            },
            floatingActionButton = {
                if (destination == MainDestination.DASHBOARD && fullScreenHud) {
                    FloatingActionButton(onClick = { fullScreenHud = false }, containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary) { Text("✕ Exit HUD", fontWeight = FontWeight.Black, modifier = Modifier.padding(horizontal = 8.dp)) }
                } else if (destination == MainDestination.DASHBOARD && editMode) {
                    FloatingActionButton(onClick = { showAddPanelDialog = true }, containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary) {
                        Text("+ Add Panel", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Black, modifier = Modifier.padding(horizontal = 10.dp))
                    }
                }
            },
        ) { contentPadding ->
            Column(
                Modifier.fillMaxSize()
                    .then(if (isLandscape) Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)) else Modifier)
                    .padding(contentPadding)
            ) {
                val currentConnectionState = connectionState
                if (currentConnectionState is ConnectionState.Error && currentConnectionState.message.contains("reconnect", ignoreCase = true)) {
                    Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
                        Text(currentConnectionState.message, Modifier.padding(10.dp), style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (statusMessage != null && destination != MainDestination.CONNECTION) {
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    ) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(statusMessage.orEmpty(), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                            TextButton(onClick = { statusMessage = null }) { Text("Dismiss") }
                        }
                    }
                }
                if (replayState.isReplayActive && destination in setOf(MainDestination.DASHBOARD, MainDestination.GRAPHS)) {
                    CsvReplayBar(
                        state = replayState,
                        onPlayPause = repository::setReplayPlaying,
                        onStep = repository::stepReplay,
                        onSpeed = repository::setReplaySpeed,
                        onSeek = repository::seekReplayFrame,
                        onExit = { scope.launch { repository.unloadCsvReplay(); statusMessage = "CSV replay unloaded." } },
                    )
                }
                when (destination) {
                    MainDestination.DASHBOARD -> DashboardScreen(
                        profile = activeProfile,
                        repository = repository,
                        editMode = editMode,
                        fullScreenHud = fullScreenHud,
                        onToggleFullScreenHud = { fullScreenHud = !fullScreenHud },
                        onWidgetUpdated = { updated ->
                            updateActiveProfile { profile -> profile.copy(widgets = profile.widgets.map { if (it.id == updated.id) updated else it }) }
                        },
                        onEditWidget = { widget -> widgetBeingEdited = widget; showWidgetEditor = true },
                    )
                    MainDestination.CONNECTION -> ConnectionScreen(
                        repository = repository,
                        connectionState = connectionState,
                        currentMessage = statusMessage,
                        reconnect = autoReconnectEnabled,
                        onReconnectChange = repository::setAutoReconnectEnabled,
                        onMessage = { statusMessage = it },
                    )
                    MainDestination.DIAGNOSTICS -> DiagnosticsScreen(
                        isLandscape = isLandscape,
                        repository = repository,
                        connectionState = connectionState,
                        isSimulator = isSimulator,
                        onDtcFields = tripCsvLogger::updateDiagnosticFields,
                        onMisfireFields = tripCsvLogger::updateDiagnosticFields,
                    )
                    MainDestination.GRAPHS -> GraphsScreen(
                        profile = activeProfile,
                        repository = repository,
                        selectedPids = graphSelectedPids,
                        onSelectedPidsChange = { graphSelectedPids = it },
                        onLoadCsv = ::launchCsvReplayPicker,
                    )
                    MainDestination.TERMINAL -> TerminalScreen(repository = repository)
                }
            }
        }

    if (showWidgetEditor && widgetBeingEdited != null) {
        WidgetEditorSheet(
            widget = activeProfile.widgets.firstOrNull { it.id == widgetBeingEdited?.id } ?: widgetBeingEdited!!,
            onDismiss = { showWidgetEditor = false; widgetBeingEdited = null },
            onSave = { edited ->
                updateActiveProfile { profile -> profile.copy(widgets = profile.widgets.map { if (it.id == edited.id) edited else it }) }
                showWidgetEditor = false; widgetBeingEdited = null
            },
            onDelete = { deleted ->
                updateActiveProfile { profile -> profile.copy(widgets = profile.widgets.filterNot { it.id == deleted.id }) }
                showWidgetEditor = false; widgetBeingEdited = null
            },
        )
    }

    if (showProfiles) {
        ProfilesSheet(
            collection = profileCollection,
            activeProfile = activeProfile,
            onDismiss = { showProfiles = false },
            onSelectProfile = { selected -> profileCollection = profileCollection.copy(activeProfileId = selected.id); editMode = false },
            onCreateProfile = { name ->
                val copy = activeProfile.copy(id = UUID.randomUUID().toString(), name = name, updatedAtEpochMillis = System.currentTimeMillis())
                profileCollection = profileCollection.copy(activeProfileId = copy.id, profiles = profileCollection.profiles + copy)
            },
            onSelectTheme = { preset ->
                updateActiveProfile { profile ->
                    profile.copy(
                        themePreset = preset,
                        globalAccentColorHex = if (preset == DashboardThemePreset.CUSTOM) profile.globalAccentColorHex else preset.defaultAccentColorHex,
                        globalBackgroundColorHex = if (preset == DashboardThemePreset.CUSTOM) profile.globalBackgroundColorHex else preset.defaultBackgroundColorHex,
                        globalTextColorHex = if (preset == DashboardThemePreset.CUSTOM) profile.globalTextColorHex else preset.defaultTextColorHex,
                    )
                }
            },
            onGlobalColorChange = { accent, background, text ->
                updateActiveProfile { profile ->
                    profile.copy(
                        globalAccentColorHex = accent ?: profile.globalAccentColorHex,
                        globalBackgroundColorHex = background ?: profile.globalBackgroundColorHex,
                        globalTextColorHex = text ?: profile.globalTextColorHex,
                        themePreset = DashboardThemePreset.CUSTOM,
                    )
                }
            },
            onExport = { exportLauncher.launch("${activeProfile.name.replace(Regex("[^A-Za-z0-9._-]"), "_")}.json") },
            onImport = { importLauncher.launch(arrayOf("application/json", "text/*", "application/octet-stream")) },
        )
    }

    if (showTripLogDialog && pendingTripDocument != null) {
        val document = pendingTripDocument!!
        AlertDialog(
            onDismissRequest = { showTripLogDialog = false },
            title = { Text("Trip CSV ready") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(document.fileName, fontWeight = FontWeight.Bold)
                    Text("${document.rowCount} timestamped row(s) · ${document.pids.size} PID column(s).")
                    tripSummary?.let { summary ->
                        val duration = "%02d:%02d:%02d".format(summary.durationSeconds / 3600, (summary.durationSeconds % 3600) / 60, summary.durationSeconds % 60)
                        Text("Trip duration: $duration")
                        Text("Peak RPM: ${summary.peakRpm?.let { "%.0f rpm".format(it) } ?: "No data"}")
                        Text("Peak coolant: ${summary.peakCoolant?.let { "%.1f °C".format(it) } ?: "No data"}")
                        Text("Voltage min/max: ${summary.minVoltage?.let { "%.2f V".format(it) } ?: "No data"} / ${summary.maxVoltage?.let { "%.2f V".format(it) } ?: "No data"}")
                        Text("Max absolute fuel trim: ${summary.maxFuelTrimAbs?.let { "%.1f%%".format(it) } ?: "No data"}")
                    }
                    Text("The log is held in memory until you save or share it. Raw CSV is not written to Preferences DataStore.", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showTripLogDialog = false
                    tripCsvSaveLauncher.launch(document.fileName)
                }) { Text("Save CSV…") }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = {
                        scope.launch {
                            val result = runCatching {
                                val shareUri = withContext(Dispatchers.IO) {
                                    val directory = File(context.cacheDir, "vortex800-logs")
                                    check(directory.exists() || directory.mkdirs()) { "Could not create the temporary log share folder." }
                                    val file = File(directory, document.fileName)
                                    file.writeText(document.csv, Charsets.UTF_8)
                                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                                }
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/csv"
                                    putExtra(Intent.EXTRA_SUBJECT, "Vortex800 trip log")
                                    putExtra(Intent.EXTRA_TEXT, "Vortex800 telemetry log · ${document.rowCount} rows")
                                    putExtra(Intent.EXTRA_STREAM, shareUri)
                                    clipData = ClipData.newUri(context.contentResolver, document.fileName, shareUri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Share Vortex800 CSV log"))
                            }
                            if (result.isSuccess) {
                                showTripLogDialog = false
                                pendingTripDocument = null
                            } else {
                                statusMessage = "Could not share CSV: ${result.exceptionOrNull()?.message ?: "unknown error"}. The log remains available."
                            }
                        }
                    }) { Text("Share…") }
                    TextButton(onClick = {
                        tripCsvLogger.cancel()
                        repository.setAdditionalPollPids(emptySet())
                        showTripLogDialog = false
                        pendingTripDocument = null
                        statusMessage = "Trip log discarded."
                    }) { Text("Discard") }
                }
            },
        )
    }

    if (showAddPanelDialog) {
        AddPanelDialog(
            selectedPid = addPanelPid,
            onSelectedPid = { addPanelPid = it },
            onDismiss = { showAddPanelDialog = false },
            onAdd = {
                if (activeProfile.widgets.size >= DashboardProfileStore.MAX_WIDGETS_PER_PROFILE) {
                    statusMessage = "This layout already has ${DashboardProfileStore.MAX_WIDGETS_PER_PROFILE} panels, the current safety limit. Remove one before adding another."
                } else {
                    val count = activeProfile.widgets.size
                    val row = count / 2
                    val column = count % 2
                    val x = if (column == 0) 12f else 188f
                    val y = 12f + row * 104f
                    val newWidget = DashboardWidget(
                        pidType = addPanelPid,
                        gaugeStyle = when (addPanelPid) {
                            PidType.RPM, PidType.SPEED -> GaugeStyle.ANALOG_DIAL
                            PidType.SHORT_TERM_FUEL_TRIM, PidType.LONG_TERM_FUEL_TRIM -> GaugeStyle.SPARKLINE_GRAPH
                            else -> GaugeStyle.DIGITAL_NUMBER
                        },
                        xOffsetDp = x,
                        yOffsetDp = y,
                        widthDp = if (column == 0) 168f else 164f,
                        heightDp = if (addPanelPid == PidType.RPM || addPanelPid == PidType.SPEED) 160f else 96f,
                        accentColorHex = activeProfile.globalAccentColorHex,
                        backgroundColorHex = activeProfile.globalBackgroundColorHex,
                        textColorHex = activeProfile.globalTextColorHex,
                    )
                    updateActiveProfile { it.copy(widgets = it.widgets + newWidget) }
                }
                showAddPanelDialog = false
            },
        )
    }
    }
}

@Composable
private fun AddPanelDialog(
    selectedPid: PidType,
    onSelectedPid: (PidType) -> Unit,
    onDismiss: () -> Unit,
    onAdd: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add dashboard panel") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("PID definitions are request candidates, not proof of PCM support. Unsupported or invalid replies must remain No data.", style = MaterialTheme.typography.bodySmall)
                Box {
                    OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("${selectedPid.displayName} (${selectedPid.unit})")
                    }
                    androidx.compose.material3.DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        PidType.values().forEach { pid ->
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text("${pid.displayName} · ${pid.unit}") },
                                onClick = { onSelectedPid(pid); expanded = false },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onAdd) { Text("Add panel") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun ConnectionScreen(
    repository: ObdRepository,
    connectionState: ConnectionState,
    currentMessage: String?,
    reconnect: Boolean,
    onReconnectChange: (Boolean) -> Unit,
    onMessage: (String?) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var pairedDevices by remember { mutableStateOf<List<BluetoothDeviceInfo>>(emptyList()) }
    var wifiHost by remember { mutableStateOf("192.168.0.10") }
    var wifiPort by remember { mutableStateOf("35000") }
    var wifiProfileId by remember { mutableStateOf(WIFI_ADAPTER_PRESETS.first().id) }
    var wifiMenuExpanded by remember { mutableStateOf(false) }
    var wifiGatewayInfo by remember { mutableStateOf<WifiGatewayInfo?>(null) }
    var isWifiRefreshing by remember { mutableStateOf(false) }
    var isWifiConnecting by remember { mutableStateOf(false) }
    var wifiPortStatus by remember { mutableStateOf<String?>(null) }
    var usbDevices by remember { mutableStateOf<List<UsbSerialDeviceInfo>>(emptyList()) }
    var selectedUsbDeviceId by remember { mutableStateOf<Int?>(null) }
    var usbDeviceMenuExpanded by remember { mutableStateOf(false) }
    var usbBaudRate by remember { mutableStateOf(115200) }
    var usbBaudMenuExpanded by remember { mutableStateOf(false) }
    var isUsbRefreshing by remember { mutableStateOf(false) }
    var isUsbConnecting by remember { mutableStateOf(false) }
    var usbStatus by remember { mutableStateOf<String?>(null) }

    suspend fun refreshUsbDevices(showMessage: Boolean) {
        isUsbRefreshing = true
        try {
            usbDevices = repository.getUsbSerialDevices()
            if (selectedUsbDeviceId == null || usbDevices.none { it.deviceId == selectedUsbDeviceId }) selectedUsbDeviceId = usbDevices.firstOrNull()?.deviceId
            usbStatus = if (usbDevices.isEmpty()) "No supported USB serial adapter detected. Connect the phone using a USB-C OTG cable, then refresh." else "Found ${usbDevices.size} supported USB serial adapter(s)."
            if (showMessage) onMessage(usbStatus)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            usbStatus = "USB scan failed: ${error.message ?: error.javaClass.simpleName}"
            if (showMessage) onMessage(usbStatus)
        } finally {
            isUsbRefreshing = false
        }
    }

    suspend fun refreshWifiGateway(showMessage: Boolean) {
        isWifiRefreshing = true
        wifiGatewayInfo = null
        wifiPortStatus = null
        try {
            wifiGatewayInfo = repository.detectActiveWifiGateway()
            if (showMessage) {
                val gateway = wifiGatewayInfo?.gatewayIp
                onMessage(
                    when {
                        wifiGatewayInfo == null -> "No active Wi-Fi network with an IPv4 address was detected. Join the OBD adapter's Wi-Fi hotspot and refresh."
                        gateway.isNullOrBlank() -> "Wi-Fi is active, but Android did not report an IPv4 default gateway. Choose a preset or enter a custom host."
                        else -> "Detected Wi-Fi gateway candidate $gateway. This is a host candidate, not confirmation that the OBD adapter is at that address."
                    },
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            if (showMessage) onMessage("Wi-Fi detection failed: ${error.message ?: error.javaClass.simpleName}")
        } finally {
            isWifiRefreshing = false
        }
    }

    LaunchedEffect(repository) { refreshWifiGateway(showMessage = false) }

    val detectedGatewayIp = wifiGatewayInfo?.gatewayIp
    val hasDetectedGateway = !detectedGatewayIp.isNullOrBlank()
    val isManualWifi = wifiProfileId == WIFI_PROFILE_CUSTOM
    val selectedPreset = WIFI_ADAPTER_PRESETS.firstOrNull { it.id == wifiProfileId }
    val selectedWifiHost = when (wifiProfileId) {
        WIFI_PROFILE_DETECTED_GATEWAY -> detectedGatewayIp.orEmpty()
        WIFI_PROFILE_CUSTOM -> wifiHost.trim()
        else -> selectedPreset?.host.orEmpty()
    }
    val selectedWifiLabel = when (wifiProfileId) {
        WIFI_PROFILE_DETECTED_GATEWAY -> "Detected Wi-Fi gateway · ${detectedGatewayIp.orEmpty()}"
        WIFI_PROFILE_CUSTOM -> "Custom IP / Hostname (Manual Entry)"
        else -> selectedPreset?.label ?: WIFI_ADAPTER_PRESETS.first().label
    }
    val gatewaySummary = when {
        wifiGatewayInfo == null -> "No active Wi-Fi network detected. Connect to the adapter hotspot, then tap Refresh Wi-Fi."
        hasDetectedGateway -> buildString {
            append("Active Wi-Fi gateway candidate: $detectedGatewayIp")
            wifiGatewayInfo?.subnetCidr?.let { append(" · Subnet: $it") }
            wifiGatewayInfo?.interfaceName?.let { append(" · $it") }
        }
        else -> buildString {
            append("Wi-Fi network detected, but no IPv4 default gateway was exposed")
            wifiGatewayInfo?.subnetCidr?.let { append(" · Subnet: $it") }
        }
    }

    fun loadPairedDevices() {
        scope.launch {
            runCatching { repository.getPairedBluetoothDevices() }
                .onSuccess {
                    pairedDevices = it
                    onMessage(if (it.isEmpty()) "No paired Bluetooth devices found. Pair the adapter in Android settings first." else null)
                }
                .onFailure { onMessage(it.message ?: "Could not list paired Bluetooth adapters.") }
        }
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        if (results.values.all { it }) loadPairedDevices()
        else onMessage("Nearby Devices permissions are required to list paired Classic Bluetooth SPP adapters.")
    }
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("CONNECTION STATUS", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    Text(connectionLabel(connectionState), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    if (connectionState is ConnectionState.Error) Text(connectionState.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(
                        onClick = { scope.launch { repository.disconnect(); onMessage("Disconnected.") } },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Disconnect") }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            "Auto-Reconnect on Drop",
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2,
                        )
                        Switch(checked = reconnect, onCheckedChange = onReconnectChange)
                    }
                    Text("Target protocol is fixed to SAE J1850 VPW (GM Class 2). Vortex800 will not fall back to CAN.", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("CLASSIC BLUETOOTH SPP", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    Text("UUID 00001101-0000-1000-8000-00805F9B34FB", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                    OutlinedButton(
                        onClick = {
                            val required = repository.requiredBluetoothPermissions()
                            if (required.isEmpty() || repository.hasBluetoothPermissions()) loadPairedDevices()
                            else permissionLauncher.launch(required)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Load paired adapters") }
                    pairedDevices.forEach { device ->
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val connected = repository.connectBluetooth(device.address)
                                    onMessage(if (connected) "Bluetooth linked; J1850 VPW handshake completed." else "Bluetooth/VPW initialization failed. Check status and adapter/PCM power.")
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.fillMaxWidth()) {
                                Text(device.name, fontWeight = FontWeight.SemiBold)
                                Text(device.address, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("USB OTG SERIAL ADAPTER", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    Text("Direct USB-C OTG serial · FTDI / CH340 / CP210x / PL2303 · 8-N-1 · DTR/RTS enabled", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                    OutlinedButton(
                        onClick = { scope.launch { refreshUsbDevices(showMessage = true) } },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !isUsbRefreshing && !isUsbConnecting,
                    ) { Text(if (isUsbRefreshing) "Scanning USB…" else "↻ Refresh USB") }
                    Box(Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { usbDeviceMenuExpanded = true },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = usbDevices.isNotEmpty() && !isUsbConnecting,
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                val selectedUsb = usbDevices.firstOrNull { it.deviceId == selectedUsbDeviceId }
                                Text(selectedUsb?.deviceName ?: "No USB serial device selected", style = MaterialTheme.typography.bodyMedium)
                                Text(selectedUsb?.let { "VID ${it.vendorId.toString(16).uppercase().padStart(4, '0')} · PID ${it.productId.toString(16).uppercase().padStart(4, '0')} · ${it.driverType}" } ?: "Tap Refresh USB after attaching the adapter", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                            }
                            Text("▾")
                        }
                        androidx.compose.material3.DropdownMenu(
                            expanded = usbDeviceMenuExpanded,
                            onDismissRequest = { usbDeviceMenuExpanded = false },
                        ) {
                            usbDevices.forEach { device ->
                                androidx.compose.material3.DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(device.deviceName)
                                            Text("VID ${device.vendorId.toString(16).uppercase().padStart(4, '0')} · PID ${device.productId.toString(16).uppercase().padStart(4, '0')} · ${device.driverType}", style = MaterialTheme.typography.bodySmall)
                                        }
                                    },
                                    onClick = { selectedUsbDeviceId = device.deviceId; usbDeviceMenuExpanded = false }
                                )
                            }
                        }
                    }
                    Box(Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = { usbBaudMenuExpanded = true }, modifier = Modifier.fillMaxWidth(), enabled = !isUsbConnecting) {
                            Text("Baud rate: $usbBaudRate${if (usbBaudRate == 115200) " · Default" else ""}")
                            Spacer(Modifier.weight(1f))
                            Text("▾")
                        }
                        androidx.compose.material3.DropdownMenu(expanded = usbBaudMenuExpanded, onDismissRequest = { usbBaudMenuExpanded = false }) {
                            listOf(115200, 38400, 500000, 9600).forEach { baud ->
                                androidx.compose.material3.DropdownMenuItem(
                                    text = { Text(if (baud == 115200) "115200 · Default — vLinker / Genuine ELM327" else baud.toString()) },
                                    onClick = { usbBaudRate = baud; usbBaudMenuExpanded = false },
                                )
                            }
                        }
                    }
                    Button(
                        onClick = {
                            val deviceId = selectedUsbDeviceId
                            if (deviceId == null) {
                                onMessage("No USB serial adapter selected. Tap Refresh USB first.")
                            } else {
                                scope.launch {
                                    isUsbConnecting = true
                                    usbStatus = "Requesting USB permission and opening serial port…"
                                    try {
                                        val connected = repository.connectUsb(deviceId, usbBaudRate)
                                        usbStatus = if (connected) "USB serial connected · $usbBaudRate baud · VPW handshake completed." else "USB opened, but SAE J1850 VPW initialization failed."
                                        onMessage(usbStatus)
                                    } catch (cancelled: CancellationException) {
                                        throw cancelled
                                    } catch (error: Exception) {
                                        usbStatus = "USB connection failed: ${error.message ?: error.javaClass.simpleName}"
                                        onMessage(usbStatus)
                                    } finally {
                                        isUsbConnecting = false
                                    }
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = selectedUsbDeviceId != null && !isUsbConnecting && !isUsbRefreshing,
                    ) { Text(if (isUsbConnecting) "Connecting USB…" else "Connect USB") }
                    usbStatus?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = if (it.contains("failed", true) || it.contains("No supported", true)) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary) }
                }
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("WI-FI TCP ADAPTER", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    Text(gatewaySummary, color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.bodySmall)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(
                            onClick = { scope.launch { refreshWifiGateway(showMessage = true) } },
                            enabled = !isWifiRefreshing && !isWifiConnecting,
                        ) { Text(if (isWifiRefreshing) "Refreshing…" else "↻ Refresh Wi-Fi") }
                    }
                    Box(Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { wifiMenuExpanded = true },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !isWifiConnecting,
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(selectedWifiLabel, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    if (isManualWifi) "Manual TCP port · automatic probing disabled" else "Automatic TCP port detection",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary,
                                )
                            }
                            Text("▾")
                        }
                        androidx.compose.material3.DropdownMenu(
                            expanded = wifiMenuExpanded,
                            onDismissRequest = { wifiMenuExpanded = false },
                        ) {
                            if (hasDetectedGateway) {
                                androidx.compose.material3.DropdownMenuItem(
                                    text = { Text("Detected Wi-Fi gateway · $detectedGatewayIp") },
                                    onClick = {
                                        wifiProfileId = WIFI_PROFILE_DETECTED_GATEWAY
                                        wifiPortStatus = null
                                        wifiMenuExpanded = false
                                    },
                                )
                                HorizontalDivider()
                            }
                            WIFI_ADAPTER_PRESETS.forEach { preset ->
                                androidx.compose.material3.DropdownMenuItem(
                                    text = { Text(preset.label) },
                                    onClick = {
                                        wifiProfileId = preset.id
                                        wifiPortStatus = null
                                        wifiMenuExpanded = false
                                    },
                                )
                            }
                            HorizontalDivider()
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text("Custom IP / Hostname (Manual Entry)") },
                                onClick = {
                                    wifiProfileId = WIFI_PROFILE_CUSTOM
                                    wifiPortStatus = null
                                    wifiMenuExpanded = false
                                },
                            )
                        }
                    }
                    if (isManualWifi) {
                        OutlinedTextField(
                            value = wifiHost,
                            onValueChange = { wifiHost = it.take(200) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text("IP address / hostname") },
                        )
                        OutlinedTextField(
                            value = wifiPort,
                            onValueChange = { wifiPort = it.filter(Char::isDigit).take(5) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text("TCP port") },
                        )
                    } else {
                        Text(
                            "Auto-probe order: 35000 → 23 → 2000 → 8080 · 600 ms per port. A reachable TCP port is only a candidate; the VPW handshake still validates adapter communication.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                    wifiPortStatus?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (it.contains("failed", ignoreCase = true) || it.contains("No open", ignoreCase = true)) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                        )
                    }
                    val manualPort = wifiPort.toIntOrNull()
                    Button(
                        onClick = {
                            val host = selectedWifiHost.trim()
                            if (host.isBlank()) {
                                onMessage("No Wi-Fi host is available. Refresh Wi-Fi or choose a preset/custom host.")
                            } else if (isManualWifi && (manualPort == null || manualPort !in 1..65535)) {
                                onMessage("Enter a valid TCP port (1–65535).")
                            } else {
                                scope.launch {
                                    isWifiConnecting = true
                                    wifiPortStatus = null
                                    try {
                                        val port = if (isManualWifi) {
                                            manualPort!!
                                        } else {
                                            onMessage("Checking standard OBD-II TCP ports on $host…")
                                            val detectedPort = repository.detectOpenWifiPort(host)
                                            if (detectedPort == null) {
                                                val failure = "$host · No open TCP port found (35000, 23, 2000, 8080)."
                                                wifiPortStatus = failure
                                                onMessage("$failure Check that the phone is connected to the adapter's Wi-Fi network and that the adapter is powered.")
                                                return@launch
                                            }
                                            detectedPort
                                        }
                                        val portLabel = if (isManualWifi) "Manual port" else "Auto-Port"
                                        val detectedStatus = "$host · $portLabel: $port · TCP reachable"
                                        wifiPortStatus = detectedStatus
                                        val connected = repository.connectWifi(host, port)
                                        if (connected) {
                                            wifiPortStatus = "$host · $portLabel: $port · VPW connected"
                                            onMessage("Wi-Fi TCP connected on port $port; SAE J1850 VPW handshake completed.")
                                        } else {
                                            wifiPortStatus = "$host · $portLabel: $port · VPW initialization failed"
                                            onMessage("TCP port $port was reachable, but VPW initialization failed. Check adapter type, power, and protocol support.")
                                        }
                                    } catch (cancelled: CancellationException) {
                                        throw cancelled
                                    } catch (error: Exception) {
                                        wifiPortStatus = "$host · Connection error: ${error.message ?: error.javaClass.simpleName}"
                                        onMessage("Wi-Fi TCP connection failed: ${error.message ?: error.javaClass.simpleName}")
                                    } finally {
                                        isWifiConnecting = false
                                    }
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !isWifiConnecting && !isWifiRefreshing,
                    ) { Text(if (isWifiConnecting) "Detecting / Connecting…" else if (isManualWifi) "Connect Wi-Fi TCP" else "Detect Port & Connect") }
                }
            }
        }
        if (!currentMessage.isNullOrBlank()) item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(currentMessage, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { onMessage(null) }) { Text("Dismiss") }
                }
            }
        }
        item {
            Text("Bench testing rule: live values must originate from actual adapter/PCM replies. A bench PCM does not provide live road or vehicle sensor measurements when no valid response is received.", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 4.dp))
        }
    }
}

@Composable
private fun DiagnosticsScreen(
    isLandscape: Boolean,
    repository: ObdRepository,
    connectionState: ConnectionState,
    isSimulator: Boolean,
    onDtcFields: (Map<String, String>) -> Unit,
    onMisfireFields: (Map<String, String>) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var dtcText by remember { mutableStateOf("DTCs have not been read yet.") }
    var misfireText by remember { mutableStateOf("GM misfire counters have not been queried. The scan is manual and may be unsupported on this PCM calibration.") }
    var isReading by remember { mutableStateOf(false) }
    var showClearDialog by remember { mutableStateOf(false) }
    var lastDtcResults by remember { mutableStateOf<List<DtcQueryResult>?>(null) }
    var dtcScanTimestampEpochMillis by remember { mutableStateOf<Long?>(null) }
    var dtcScanTransportStatus by remember { mutableStateOf("Unknown") }
    var pendingDtcReportContent by remember { mutableStateOf<String?>(null) }
    var dtcExportMessage by remember { mutableStateOf<String?>(null) }
    var gmMisfireReport by remember { mutableStateOf<GmMisfireReport?>(null) }
    var gmMisfireScanAttempted by remember { mutableStateOf(false) }
    var gmMisfireScanTimestampEpochMillis by remember { mutableStateOf<Long?>(null) }
    var gmMisfireScanError by remember { mutableStateOf<String?>(null) }
    var gmMisfireScanInProgress by remember { mutableStateOf(false) }
    var freezeFrame by remember { mutableStateOf<List<FreezeFrameValue>>(emptyList()) }
    var freezeFrameMessage by remember { mutableStateOf("Freeze-frame snapshot has not been read.") }
    var pcmInfo by remember { mutableStateOf<PcmInfoSnapshot?>(null) }
    var pcmInfoMessage by remember { mutableStateOf("PCM readiness and VIN have not been queried.") }
    val realConnection = connectionState is ConnectionState.Connected && !isSimulator

    fun transportStatusSnapshot(): String = when (val state = connectionState) {
        is ConnectionState.Connected -> "Connected · ${state.transportName} · ${state.protocolName}"
        ConnectionState.Connecting -> "Connecting"
        ConnectionState.InitializingVPW -> "Initializing SAE J1850 VPW"
        is ConnectionState.Error -> "Connection error · ${state.message}"
        ConnectionState.Disconnected -> "Disconnected"
    }

    fun applyDtcResults(
        results: List<DtcQueryResult>,
        scanTimestampEpochMillis: Long,
        transportStatus: String,
    ) {
        lastDtcResults = results
        dtcScanTimestampEpochMillis = scanTimestampEpochMillis
        dtcScanTransportStatus = transportStatus
        dtcText = results.joinToString("\n\n") { it.displayText() }
        val fields = linkedMapOf<String, String>()
        results.forEach { result ->
            val prefix = when (result.category) {
                DtcCategory.STORED -> "stored_dtc"
                DtcCategory.PENDING -> "pending_dtc"
                DtcCategory.PERMANENT -> "permanent_dtc"
            }
            fields.putAll(result.toCsvFields(prefix))
        }
        onDtcFields(fields)
    }

    val saveDtcReportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri: Uri? ->
        val reportContent = pendingDtcReportContent
        pendingDtcReportContent = null
        if (uri == null) {
            dtcExportMessage = "Save cancelled."
        } else if (reportContent == null) {
            dtcExportMessage = "Could not save: the prepared DTC report is no longer available."
        } else {
            scope.launch {
                val saveResult = runCatching {
                    withContext(Dispatchers.IO) {
                        val output = context.contentResolver.openOutputStream(uri, "wt")
                            ?: throw java.io.IOException("Android could not open the selected destination.")
                        output.bufferedWriter(Charsets.UTF_8).use { writer -> writer.write(reportContent) }
                    }
                }
                dtcExportMessage = saveResult.fold(
                    onSuccess = { "DTC report saved successfully." },
                    onFailure = { "Could not save DTC report: ${it.message ?: it.javaClass.simpleName}" },
                )
            }
        }
    }

    Column(
        Modifier.fillMaxSize()
            .then(if (isLandscape) Modifier.verticalScroll(rememberScrollState()) else Modifier)
            .padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = if (isLandscape) 32.dp else 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("DIAGNOSTIC TROUBLE CODES", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleLarge)
                Text("Stored/confirmed Mode 03, pending Mode 07, and permanent Mode 0A are queried separately. A failed or unsupported query is not an empty DTC list.", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.bodySmall)
                if (isSimulator) {
                    Text("SIMULATOR ACTIVE · DTC access disabled", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                } else if (!realConnection) {
                    Text("No real adapter connection. Connect a Bluetooth or Wi-Fi adapter first.", color = MaterialTheme.colorScheme.secondary)
                } else {
                    Text("REAL ADAPTER / PCM SESSION", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            val scanTimestamp = System.currentTimeMillis()
                            val transportStatus = transportStatusSnapshot()
                            scope.launch {
                                isReading = true
                                val results = runCatching { repository.readDtcResults() }
                                results.onSuccess { applyDtcResults(it, scanTimestamp, transportStatus) }
                                    .onFailure { error ->
                                        val message = error.message ?: error.javaClass.simpleName
                                        val failedResults = DtcCategory.values().map { category ->
                                            DtcQueryResult(
                                                category = category,
                                                status = DtcQueryStatus.ERROR,
                                                error = message,
                                                timestampEpochMillis = scanTimestamp,
                                            )
                                        }
                                        lastDtcResults = failedResults
                                        dtcScanTimestampEpochMillis = scanTimestamp
                                        dtcScanTransportStatus = transportStatus
                                        dtcText = "DTC scan failed: $message\n\n" + failedResults.joinToString("\n\n") { it.displayText() }
                                    }
                                isReading = false
                            }
                        },
                        enabled = realConnection && !isReading,
                        modifier = Modifier.weight(1f),
                    ) { Text(if (isReading) "Reading…" else "Read DTCs 03/07/0A") }
                    OutlinedButton(onClick = { showClearDialog = true }, enabled = realConnection && !isReading, modifier = Modifier.weight(1f)) { Text("Clear codes…") }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(enabled = realConnection && !isReading, modifier = Modifier.weight(1f), onClick = {
                        scope.launch { isReading = true; runCatching { repository.readFreezeFrame() }
                            .onSuccess { freezeFrame = it; freezeFrameMessage = "Mode 02 snapshot queried; unsupported/missing PIDs remain No data." }
                            .onFailure { freezeFrameMessage = "Freeze-frame read failed: ${it.message ?: it.javaClass.simpleName}" }; isReading = false }
                    }) { Text("Read Freeze Frame (02)") }
                    OutlinedButton(enabled = realConnection && !isReading, modifier = Modifier.weight(1f), onClick = {
                        scope.launch { isReading = true; runCatching { repository.readPcmInfo() }
                            .onSuccess { pcmInfo = it; pcmInfoMessage = "PCM information updated." }
                            .onFailure { pcmInfoMessage = "PCM info read failed: ${it.message ?: it.javaClass.simpleName}" }; isReading = false }
                    }) { Text("Read PCM Info") }
                }
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("PCM INFO & READINESS", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Black)
                Text(pcmInfoMessage, style = MaterialTheme.typography.bodySmall)
                Text("VIN: ${pcmInfo?.vin ?: "No data"}", fontWeight = FontWeight.Bold)
                Text("MIL lamp: ${pcmInfo?.readiness?.let { if (it.milOn) "ON" else "OFF" } ?: "No data"} · Stored DTC count: ${pcmInfo?.readiness?.storedDtcCount?.toString() ?: "No data"}")
                pcmInfo?.readiness?.monitors?.forEach { monitor ->
                    Text("${monitor.name}: ${if (!monitor.supported) "Not supported" else if (monitor.complete == true) "Complete" else "Incomplete"}", style = MaterialTheme.typography.bodySmall)
                }
                if (pcmInfo != null) Text("Readiness raw: ${pcmInfo?.readinessRaw ?: "No data"}\nVIN raw: ${pcmInfo?.vinRaw ?: "No data"}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("MODE 02 FREEZE FRAME", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Black)
                Text(freezeFrameMessage, style = MaterialTheme.typography.bodySmall)
                if (freezeFrame.isEmpty()) Text("No snapshot captured.", color = MaterialTheme.colorScheme.secondary)
                freezeFrame.forEach { item -> Text("${item.label}: ${if (item.valid) item.value else "No data"}") }
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("DTC RESULTS", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                Text(dtcText, style = MaterialTheme.typography.bodyMedium)
                Text("Known P0300–P0308 codes have built-in descriptions. Unknown codes retain the raw code and are not suppressed. Vortex800 never clears codes automatically.", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.bodySmall)
                OutlinedButton(
                    onClick = {
                        val scanTimestamp = dtcScanTimestampEpochMillis
                        val results = lastDtcResults
                        if (scanTimestamp != null && results != null) {
                            pendingDtcReportContent = DtcDiagnosticReportExporter.createReport(
                                timestampEpochMillis = scanTimestamp,
                                connectionTransportStatus = dtcScanTransportStatus,
                                dtcResults = results,
                                gmMisfireReport = gmMisfireReport,
                                gmMisfireScanAttempted = gmMisfireScanAttempted,
                                gmMisfireScanTimestampEpochMillis = gmMisfireScanTimestampEpochMillis,
                                gmMisfireScanError = gmMisfireScanError,
                                gmMisfireScanInProgress = gmMisfireScanInProgress,
                                freezeFrame = freezeFrame,
                                pcmInfo = pcmInfo,
                            )
                            saveDtcReportLauncher.launch(DtcDiagnosticReportExporter.defaultFileName(scanTimestamp))
                        }
                    },
                    enabled = dtcScanTimestampEpochMillis != null,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("⇩  Save Detections") }
                if (!dtcExportMessage.isNullOrBlank()) {
                    Text(dtcExportMessage.orEmpty(), color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("GM P01 MISFIRE SNAPSHOT", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleLarge)
                Text("Queries current-window total DID 1200 and cylinder-specific DIDs on demand only. Counters are not continuously polled or summed into a fabricated total. Mode 06 is not decoded without a verified P01 test-ID map.", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.bodySmall)
                Button(
                    onClick = {
                        val scanTimestamp = System.currentTimeMillis()
                        gmMisfireScanAttempted = true
                        gmMisfireScanTimestampEpochMillis = scanTimestamp
                        gmMisfireScanError = null
                        gmMisfireScanInProgress = true
                        scope.launch {
                            isReading = true
                            val report = runCatching { repository.readGmMisfireDiagnostics() }
                            report.onSuccess {
                                gmMisfireReport = it
                                gmMisfireScanTimestampEpochMillis = it.timestampEpochMillis
                                gmMisfireScanError = null
                                misfireText = it.displayText()
                                onMisfireFields(it.toCsvFields())
                            }.onFailure {
                                gmMisfireReport = null
                                gmMisfireScanError = it.message ?: it.javaClass.simpleName
                                misfireText = "GM misfire scan failed: ${gmMisfireScanError}"
                            }
                            gmMisfireScanInProgress = false
                            isReading = false
                        }
                    },
                    enabled = realConnection && !isReading,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(if (isReading) "Scanning…" else "Read GM Misfire Counters") }
                Text(misfireText, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Clear diagnostic trouble codes?") },
            text = { Text("This sends ResetTroubleCodesCommand (Mode 04) to the real PCM. Save or record codes first. Clearing may erase readiness status. Vortex800 never sends this automatically.") },
            confirmButton = {
                TextButton(onClick = {
                    showClearDialog = false
                    scope.launch {
                        isReading = true
                        runCatching {
                            val scanTimestamp = System.currentTimeMillis()
                            val transportStatus = transportStatusSnapshot()
                            val clearResult = repository.clearTroubleCodes()
                            val readBack = repository.readDtcResults()
                            applyDtcResults(readBack, scanTimestamp, transportStatus)
                            dtcText = "$clearResult\n\nRead after explicit clear request:\n" + readBack.joinToString("\n\n") { it.displayText() }
                        }.onFailure { dtcText = "DTC clear failed: ${it.message ?: it.javaClass.simpleName}" }
                        isReading = false
                    }
                }) { Text("Send Mode 04") }
            },
            dismissButton = { TextButton(onClick = { showClearDialog = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ImmersiveHud(enabled: Boolean) {
    val context = LocalContext.current
    DisposableEffect(context, enabled) {
        val window = context.findActivity()?.window
        val controller = window?.let { WindowInsetsControllerCompat(it, it.decorView) }
        if (enabled) {
            controller?.hide(WindowInsetsCompat.Type.systemBars())
            controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        } else controller?.show(WindowInsetsCompat.Type.systemBars())
        onDispose { controller?.show(WindowInsetsCompat.Type.systemBars()) }
    }
}

@Composable
private fun KeepScreenAwake(enabled: Boolean, profile: DashboardProfile) {
    val context = LocalContext.current
    DisposableEffect(context, enabled, profile.themePreset) {
        val window = context.findActivity()?.window
        val wasEnabled = window?.let {
            it.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON != 0
        } ?: false
        val insetsController = window?.let { WindowInsetsControllerCompat(it, it.decorView) }
        val oldLightStatusBars = insetsController?.isAppearanceLightStatusBars
        val oldLightNavigationBars = insetsController?.isAppearanceLightNavigationBars

        if (enabled) window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        // A true value requests dark system-bar icons for a light app background.
        val useDarkSystemBarIcons = profile.themePreset == DashboardThemePreset.DAYLIGHT_HIGH_CONTRAST
        insetsController?.isAppearanceLightStatusBars = useDarkSystemBarIcons
        insetsController?.isAppearanceLightNavigationBars = useDarkSystemBarIcons

        onDispose {
            if (window != null) {
                if (wasEnabled) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
            if (oldLightStatusBars != null) {
                insetsController.isAppearanceLightStatusBars = oldLightStatusBars
            }
            if (oldLightNavigationBars != null) {
                insetsController.isAppearanceLightNavigationBars = oldLightNavigationBars
            }
        }
    }
}

private fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun connectionLabel(state: ConnectionState): String = when (state) {
    ConnectionState.Disconnected -> "Disconnected"
    ConnectionState.Connecting -> "Connecting"
    ConnectionState.InitializingVPW -> "Initializing VPW · SAE J1850 VPW"
    is ConnectionState.Connected -> if (state.transportName == "Simulator Mode") "Simulator Mode active · no hardware PCM" else "Connected · ${state.transportName} · ${state.protocolName}"
    is ConnectionState.Error -> "Error · connection not ready"
}
