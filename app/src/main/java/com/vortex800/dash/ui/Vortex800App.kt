package com.vortex800.dash.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import com.vortex800.dash.transport.BluetoothDeviceInfo
import com.vortex800.dash.transport.ConnectionState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.UUID

private enum class MainDestination(val label: String, val compact: String) {
    DASHBOARD("Dashboard", "DASH"), CONNECTION("Connection", "LINK"), DIAGNOSTICS("DTC Diagnostics", "DTC"),
}

@Composable
fun Vortex800App(repository: ObdRepository, thresholdAlertManager: ThresholdAlertManager) {
    val context = LocalContext.current
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val profileStore = remember { DashboardProfileStore(context.applicationContext) }
    val scope = rememberCoroutineScope()
    var profileCollection by remember { mutableStateOf(DashboardProfileCollection.defaults()) }
    var profilesLoaded by remember { mutableStateOf(false) }
    var destination by remember { mutableStateOf(MainDestination.DASHBOARD) }
    var editMode by remember { mutableStateOf(false) }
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
    var voiceAlertsMuted by remember { mutableStateOf(false) }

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
    LaunchedEffect(destination, activePidSignature) {
        repository.setActiveWidgets(if (destination == MainDestination.DASHBOARD) activeProfile.widgets else emptyList())
    }

    KeepScreenAwake(enabled = destination == MainDestination.DASHBOARD && !editMode, profile = activeProfile)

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

    LaunchedEffect(isRecording, isSimulator, activePidSignature, destination) {
        if (!isRecording || destination != MainDestination.DASHBOARD) return@LaunchedEffect
        if (isSimulator) {
            // Desk simulation is intentionally sampled at 2 Hz; simulator values remain labelled.
            while (true) {
                delay(500L)
                val pids = activeProfile.widgets.map { it.pidType }.distinct()
                tripCsvLogger.record(pids.associateWith { repository.sensorFlow(it).value })
            }
        } else {
            // Real sessions emit after each complete serialized repository polling cycle.
            repository.telemetrySnapshots.collect { snapshot ->
                val currentPids = activeProfile.widgets.map { it.pidType }.toSet()
                tripCsvLogger.record(snapshot.filterKeys { it in currentPids })
            }
        }
    }

    fun startTripRecording() {
        if (pendingTripDocument != null) {
            showTripLogDialog = true
            statusMessage = "Export or discard the previous trip log before starting another recording."
            return
        }
        val activePids = activeProfile.widgets.map { it.pidType }.distinct()
        if (activePids.isEmpty()) {
            statusMessage = "Add at least one dashboard panel before recording a trip log."
            return
        }
        tripCsvLogger.start(activePids)
        isRecording = true
        statusMessage = "Trip recording started · ${activePids.size} active PID column(s)."
    }

    fun stopTripRecording() {
        isRecording = false
        val document = tripCsvLogger.stop()
        if (document == null) {
            statusMessage = "Recording stopped; no telemetry rows were captured."
            return
        }
        pendingTripDocument = document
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
                            (widget.warningThreshold == null || widget.warningThreshold.isFinite())
                    }) { "The profile contains invalid panel positions, dimensions or thresholds." }
                    val uniqueName = if (profileCollection.profiles.any { it.name.equals(decoded.name, ignoreCase = true) }) "${decoded.name} (Import)" else decoded.name
                    val imported = decoded.copy(id = UUID.randomUUID().toString(), name = uniqueName, updatedAtEpochMillis = System.currentTimeMillis())
                    profileCollection = profileCollection.copy(activeProfileId = imported.id, profiles = profileCollection.profiles + imported)
                }
                statusMessage = result.fold({ "Imported JSON profile and made it active." }, { "Import failed: ${it.message ?: it.javaClass.simpleName}" })
            }
        }
    }

    VortexTheme(activeProfile) {
        Scaffold(
            modifier = Modifier
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .then(if (isLandscape) Modifier.displayCutoutPadding() else Modifier)
                .fillMaxSize(),
            // Apply the status-bar inset before measuring the Scaffold/header in either orientation.
            // Portrait keeps Scaffold's existing content insets; landscape retains its cutout handling.
            contentWindowInsets = if (isLandscape) WindowInsets(0, 0, 0, 0) else ScaffoldDefaults.contentWindowInsets,
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                if (isLandscape) {
                    Row(
                        Modifier.fillMaxWidth()
                            .background(MaterialTheme.colorScheme.background)
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        Column(Modifier.widthIn(max = 150.dp)) {
                            Text("VORTEX800", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black, maxLines = 1)
                        }
                        Text("5.3L · VPW", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        Text(if (isSimulator) "SIMULATOR ACTIVE · SYNTHETIC" else "SIM", color = if (isSimulator) Color(0xFFFFB300) else MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1)
                        Switch(
                            checked = isSimulator,
                            onCheckedChange = { enabled ->
                                scope.launch {
                                    if (enabled) repository.startSimulator() else if (isSimulator) repository.disconnect()
                                }
                            },
                        )
                        if (destination == MainDestination.DASHBOARD) {
                            Text(if (editMode) "EDIT" else "DRIVE", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                            Switch(checked = editMode, onCheckedChange = { editMode = it })
                            if (editMode) {
                                TextButton(onClick = { updateActiveProfile { it.copy(snapToGrid = !it.snapToGrid) } }) {
                                    Text(if (activeProfile.snapToGrid) "Snap ON" else "Snap OFF", maxLines = 1)
                                }
                            }
                            TextButton(onClick = { if (isRecording) stopTripRecording() else startTripRecording() }) {
                                Text(if (isRecording) "■ STOP" else "● REC", color = if (isRecording) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Black, maxLines = 1)
                            }
                            if (pendingTripDocument != null) {
                                TextButton(onClick = { showTripLogDialog = true }) { Text("EXPORT CSV", maxLines = 1) }
                            }
                            IconButton(onClick = {
                                voiceAlertsMuted = !voiceAlertsMuted
                                thresholdAlertManager.setMuted(voiceAlertsMuted)
                            }) {
                                Text(if (voiceAlertsMuted) "🔇" else "🔊")
                            }
                            OutlinedButton(onClick = { showProfiles = true }) { Text("Profiles", maxLines = 1) }
                        } else {
                            Text(destination.label.uppercase(Locale.US), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1)
                            Text(connectionLabel(connectionState), color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                } else {
                    Column(
                        Modifier.fillMaxWidth()
                            .background(MaterialTheme.colorScheme.background),
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("VORTEX800", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black)
                                Text("2000 Silverado · 5.3L V8 · J1850 VPW", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelSmall)
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("SIMULATOR", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelSmall)
                                Switch(
                                    checked = isSimulator,
                                    onCheckedChange = { enabled ->
                                        scope.launch {
                                            if (enabled) repository.startSimulator() else if (isSimulator) repository.disconnect()
                                        }
                                    },
                                )
                            }
                        }
                        if (destination == MainDestination.DASHBOARD) {
                            Row(
                                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                                    .padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(if (editMode) "EDIT" else "DRIVE", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                                Switch(checked = editMode, onCheckedChange = { editMode = it })
                                if (editMode) {
                                    TextButton(onClick = { updateActiveProfile { it.copy(snapToGrid = !it.snapToGrid) } }) {
                                        Text(if (activeProfile.snapToGrid) "Snap ON" else "Snap OFF")
                                    }
                                }
                                TextButton(onClick = { if (isRecording) stopTripRecording() else startTripRecording() }) {
                                    Text(
                                        if (isRecording) "■ STOP" else "● REC",
                                        color = if (isRecording) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Black,
                                    )
                                }
                                if (pendingTripDocument != null) {
                                    TextButton(onClick = { showTripLogDialog = true }) { Text("EXPORT CSV") }
                                }
                                IconButton(onClick = {
                                    voiceAlertsMuted = !voiceAlertsMuted
                                    thresholdAlertManager.setMuted(voiceAlertsMuted)
                                }) {
                                    Text(if (voiceAlertsMuted) "🔇" else "🔊")
                                }
                                OutlinedButton(onClick = { showProfiles = true }) { Text("Profiles") }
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
            },
            bottomBar = {
                NavigationBar(
                    modifier = Modifier.fillMaxWidth().then(
                        if (isLandscape) Modifier
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                            .height(64.dp)
                        else Modifier,
                    ),
                    windowInsets = if (isLandscape) WindowInsets(0, 0, 0, 0) else NavigationBarDefaults.windowInsets,
                    containerColor = MaterialTheme.colorScheme.surface,
                ) {
                    MainDestination.values().forEach { page ->
                        NavigationBarItem(
                            selected = destination == page,
                            onClick = {
                                if (destination != page && isRecording) stopTripRecording()
                                destination = page
                            },
                            icon = { Text(page.compact, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Black) },
                            label = { Text(page.label, maxLines = 1) },
                        )
                    }
                }
            },
            floatingActionButton = {
                if (destination == MainDestination.DASHBOARD && editMode) {
                    FloatingActionButton(onClick = { showAddPanelDialog = true }, containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary) {
                        Text("+ Add Panel", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Black, modifier = Modifier.padding(horizontal = 10.dp))
                    }
                }
            },
        ) { contentPadding ->
            Column(Modifier.fillMaxSize().padding(contentPadding)) {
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
                when (destination) {
                    MainDestination.DASHBOARD -> DashboardScreen(
                        profile = activeProfile,
                        repository = repository,
                        editMode = editMode,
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
                    MainDestination.DIAGNOSTICS -> DiagnosticsScreen(repository, connectionState, isSimulator)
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
                Text("Choose any sensor supported by the Phase 1 PID catalog.", style = MaterialTheme.typography.bodySmall)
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
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { scope.launch { repository.disconnect(); onMessage("Disconnected.") } }) { Text("Disconnect") }
                        Spacer(Modifier.weight(1f))
                        Text("Auto reconnect", style = MaterialTheme.typography.bodySmall)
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
                    Text("WI-FI TCP ADAPTER", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    OutlinedTextField(value = wifiHost, onValueChange = { wifiHost = it.take(200) }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("IP address / hostname") })
                    OutlinedTextField(value = wifiPort, onValueChange = { wifiPort = it.filter(Char::isDigit).take(5) }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("TCP port") })
                    Button(
                        onClick = {
                            val port = wifiPort.toIntOrNull()
                            if (wifiHost.isBlank() || port == null || port !in 1..65535) onMessage("Enter a host and a valid TCP port (1–65535).")
                            else scope.launch {
                                val connected = repository.connectWifi(wifiHost.trim(), port)
                                onMessage(if (connected) "Wi-Fi TCP linked; J1850 VPW handshake completed." else "Wi-Fi TCP/VPW initialization failed. Check adapter IP, port, and power.")
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Connect Wi-Fi TCP") }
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
private fun DiagnosticsScreen(repository: ObdRepository, connectionState: ConnectionState, isSimulator: Boolean) {
    val scope = rememberCoroutineScope()
    var dtcText by remember { mutableStateOf("DTCs have not been read yet.") }
    var isReading by remember { mutableStateOf(false) }
    var showClearDialog by remember { mutableStateOf(false) }
    val realConnection = connectionState is ConnectionState.Connected && !isSimulator

    Column(
        Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("DIAGNOSTIC TROUBLE CODES", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleLarge)
                Text("Read Mode 03 stored codes from the connected PCM. Clearing sends Mode 04 and may reset readiness information.", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.bodySmall)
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
                            scope.launch {
                                isReading = true
                                dtcText = runCatching { repository.readTroubleCodes() }
                                    .getOrElse { "DTC read failed: ${it.message ?: it.javaClass.simpleName}" }
                                isReading = false
                            }
                        },
                        enabled = realConnection && !isReading,
                        modifier = Modifier.weight(1f),
                    ) { Text(if (isReading) "Reading…" else "Read DTCs") }
                    OutlinedButton(onClick = { showClearDialog = true }, enabled = realConnection, modifier = Modifier.weight(1f)) { Text("Clear codes…") }
                }
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("PCM RESPONSE", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                Text(dtcText, style = MaterialTheme.typography.bodyLarge)
                Text("No codes are generated or inferred by Vortex800. If the PCM returns no data, the result remains a read failure or No data.", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.bodySmall)
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Clear diagnostic trouble codes?") },
            text = { Text("This sends ResetTroubleCodesCommand (Mode 04) to the real PCM. Save or record the codes first. Clearing may erase readiness status. Simulator Mode is not allowed to clear codes.") },
            confirmButton = {
                TextButton(onClick = {
                    showClearDialog = false
                    scope.launch {
                        dtcText = runCatching {
                            val clearResult = repository.clearTroubleCodes()
                            val readBack = repository.readTroubleCodes()
                            "$clearResult\n\nRead after clear request:\n$readBack"
                        }.getOrElse { "DTC clear failed: ${it.message ?: it.javaClass.simpleName}" }
                    }
                }) { Text("Send Mode 04") }
            },
            dismissButton = { TextButton(onClick = { showClearDialog = false }) { Text("Cancel") } },
        )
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
