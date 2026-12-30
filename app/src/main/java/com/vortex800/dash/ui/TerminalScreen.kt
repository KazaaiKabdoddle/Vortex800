package com.vortex800.dash.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import android.content.res.Configuration
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vortex800.dash.repository.ObdRepository
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class ProbeCategory(val title: String) {
    ALL("All"), ADAPTER("Adapter & Headers"), MODE01("Mode 01 Sensors"), GM22("GM P01 Mode 22")
}

private data class QuickProbeItem(
    val command: String,
    val name: String,
    val description: String,
    val category: ProbeCategory,
    val headerChange: Boolean = false,
)

private val quickProbes = listOf(
    QuickProbeItem("ATRV", "Adapter Battery Voltage", "Reads raw Pin 16 voltage directly from the OBD-II adapter", ProbeCategory.ADAPTER),
    QuickProbeItem("ATDP", "Describe Current Protocol", "Confirms the adapter is locked onto SAE J1850 VPW", ProbeCategory.ADAPTER),
    QuickProbeItem("ATH1", "Headers ON", "Shows 3-byte J1850 VPW priority/target/source headers on replies", ProbeCategory.ADAPTER),
    QuickProbeItem("ATH0", "Headers OFF", "Hides 3-byte bus headers for clean standard OBD-II replies", ProbeCategory.ADAPTER),
    QuickProbeItem("ATSH 6C 10 F1", "Target P01 PCM Header", "Routes Mode 22 requests directly to the GM PCM (10)", ProbeCategory.ADAPTER, true),
    QuickProbeItem("ATSH 68 6A F1", "Restore Standard OBD Header", "Resets header back to standard Mode 01 broadcast", ProbeCategory.ADAPTER, true),
    QuickProbeItem("0100", "Supported Mode 01 PIDs (01–20)", "Bitmask of standard sensors supported by this PCM", ProbeCategory.MODE01),
    QuickProbeItem("0120", "Supported Mode 01 PIDs (21–40)", "Bitmask of extended Mode 01 PIDs 21–40", ProbeCategory.MODE01),
    QuickProbeItem("0140", "Supported Mode 01 PIDs (41–60)", "Bitmask of Mode 01 PIDs 41–60 including 0142 voltage", ProbeCategory.MODE01),
    QuickProbeItem("0101", "MIL Status & Stored DTC Count", "Check Engine Light status, DTC count, and readiness monitors", ProbeCategory.MODE01),
    QuickProbeItem("0105", "Engine Coolant Temp (ECT)", "Reads coolant temperature sensor", ProbeCategory.MODE01),
    QuickProbeItem("0106", "Short-Term Fuel Trim (Bank 1)", "Immediate fuel correction for Driver-side Bank 1", ProbeCategory.MODE01),
    QuickProbeItem("0107", "Long-Term Fuel Trim (Bank 1)", "Learned fuel trim memory for Driver-side Bank 1", ProbeCategory.MODE01),
    QuickProbeItem("0108", "Short-Term Fuel Trim (Bank 2)", "Immediate fuel correction for Passenger-side Bank 2", ProbeCategory.MODE01),
    QuickProbeItem("0109", "Long-Term Fuel Trim (Bank 2)", "Learned fuel trim memory for Passenger-side Bank 2", ProbeCategory.MODE01),
    QuickProbeItem("010C", "Engine RPM", "Crankshaft rotational speed in RPM", ProbeCategory.MODE01),
    QuickProbeItem("010D", "Vehicle Speed (VSS)", "Road speed from the PCM", ProbeCategory.MODE01),
    QuickProbeItem("010E", "Ignition Timing Advance", "Spark timing advance for Cylinder #1", ProbeCategory.MODE01),
    QuickProbeItem("0110", "Mass Air Flow (MAF) Rate", "Intake airflow in grams/sec", ProbeCategory.MODE01),
    QuickProbeItem("0111", "Throttle Position (TPS)", "Throttle blade opening percentage", ProbeCategory.MODE01),
    QuickProbeItem("0114", "O2 Sensor Voltage (Bank 1 Sensor 1)", "Upstream Driver-side O2 voltage / ~0.450 V bench bias", ProbeCategory.MODE01),
    QuickProbeItem("0118", "O2 Sensor Voltage (Bank 2 Sensor 1)", "Upstream Passenger-side O2 voltage / ~0.450 V bench bias", ProbeCategory.MODE01),
    QuickProbeItem("012C", "Commanded EGR (%)", "Reads commanded EGR valve duty cycle (0% expected at idle; higher values at idle indicate a stuck-open EGR causing P0300)", ProbeCategory.MODE01),
    QuickProbeItem("012D", "EGR Error (%)", "Reads difference between commanded and actual EGR flow", ProbeCategory.MODE01),
    QuickProbeItem("0142", "Control Module Voltage", "PCM ignition/system voltage", ProbeCategory.MODE01),
    QuickProbeItem("22 11 41 01", "GM Ignition 1 Voltage", "Switched ignition voltage directly from the GM P01 PCM", ProbeCategory.GM22),
    QuickProbeItem("22 11 A6 01", "GM Total Knock Retard", "Spark retard degrees pulled due to knock sensor activity", ProbeCategory.GM22),
    QuickProbeItem("22 19 40 01", "Probe GM Trans Fluid Temp (DID 1940)", "Tests if this P01 calibration reports 4L60E trans temp", ProbeCategory.GM22),
    QuickProbeItem("22 11 5C 01", "Probe GM Engine Oil Pressure (DID 115C)", "Tests if oil pressure is broadcast on Class 2", ProbeCategory.GM22),
    QuickProbeItem("22 11 B4 01", "Probe GM EGR Pintle Position (DID 11B4)", "Tests if this P01 calibration reports linear EGR pintle position", ProbeCategory.GM22),
    QuickProbeItem("22 11 BD 01", "Probe GM EGR Flow / Pintle (DID 11BD)", "Alternate GM P01 EGR feedback DID", ProbeCategory.GM22),
    QuickProbeItem("22 12 00 01", "GM Current Cycle Misfires (Total)", "Active misfire count across all 8 cylinders", ProbeCategory.GM22),
    QuickProbeItem("22 12 06 01", "GM Cylinder #1 Misfires", "Current misfire counter for Cylinder 1", ProbeCategory.GM22),
    QuickProbeItem("22 12 05 01", "GM Cylinder #2 Misfires", "Current misfire counter for Cylinder 2", ProbeCategory.GM22),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TerminalScreen(repository: ObdRepository) {
    val context = LocalContext.current
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val scope = rememberCoroutineScope()
    val frames by repository.terminalCapture.collectAsStateWithLifecycle()
    val tapBackground by repository.tapBackgroundPolling.collectAsStateWithLifecycle()
    val monitorActive by repository.busMonitorActive.collectAsStateWithLifecycle()
    var command by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var showProbeSheet by remember { mutableStateOf(false) }
    var showHardwareNotes by remember { mutableStateOf(true) }
    var selectedCategory by remember { mutableStateOf(ProbeCategory.ALL) }
    val saveCapture = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(repository.terminalCaptureText()) }
                    ?: error("Could not open the selected destination.")
            }.onSuccess { status = "Capture saved." }.onFailure { status = "Save failed: ${it.message}" }
        }
    }
    val timestampName = remember { SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date()) }
    val healthCheckCommands = listOf("0111", "0106", "0107", "0108", "0109", "0114", "0118", "012C", "012D")

    fun send(raw: String) {
        if (raw.isBlank() || busy || monitorActive) return
        val sent = raw.trim()
        command = sent
        busy = true
        scope.launch {
            status = runCatching { repository.sendTerminalCommand(sent) }.getOrElse { "ERROR: ${it.message}" }
            busy = false
        }
    }

    fun runHealthCheckSequence() {
        if (busy || monitorActive) return
        busy = true
        showProbeSheet = false
        scope.launch {
            var completed = 0
            val failures = mutableListOf<String>()
            healthCheckCommands.forEachIndexed { index, raw ->
                status = "Health check ${index + 1}/${healthCheckCommands.size}: $raw"
                runCatching { repository.sendTerminalCommand(raw) }
                    .onSuccess { completed++ }
                    .onFailure { failures += "$raw (${it.message ?: "error"})" }
            }
            status = if (failures.isEmpty()) {
                "P0300 / Injector / EGR sequence complete: $completed/${healthCheckCommands.size} commands sent. Review TX/RX log."
            } else {
                "Sequence finished: $completed/${healthCheckCommands.size} sent; failed: ${failures.joinToString() }"
            }
            busy = false
        }
    }

    Column(
        Modifier.fillMaxSize()
            .then(if (isLandscape) Modifier.verticalScroll(rememberScrollState()) else Modifier)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("J1850 VPW TERMINAL", style = MaterialTheme.typography.titleMedium)
                Text("Raw ELM327 / GM Class 2 traffic · last ${frames.size}/500 frames", style = MaterialTheme.typography.labelSmall)
            }
            Text(if (tapBackground) "Tap Background Polling" else "Manual Only", style = MaterialTheme.typography.labelSmall)
            Switch(checked = tapBackground, onCheckedChange = repository::setTapBackgroundPolling)
        }
        OutlinedTextField(
            value = command,
            onValueChange = { command = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Raw AT / OBD command") },
            placeholder = { Text("ATRV, 0100, 22 19 40 01") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { send(command) }),
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(enabled = !busy && command.isNotBlank() && !monitorActive, onClick = { send(command) }) { Text(if (busy) "Sending…" else "Send") }
            OutlinedButton(enabled = !busy && !monitorActive, onClick = { showProbeSheet = true }) { Text("Browse Quick Probes (${quickProbes.size})") }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(enabled = !busy && !monitorActive, onClick = {
                busy = true
                scope.launch { status = runCatching { repository.startBusMonitor() }.getOrElse { "Monitor start failed: ${it.message}" }; busy = false }
            }) { Text("Start Bus Monitor (ATMA)") }
            OutlinedButton(enabled = !busy && monitorActive, onClick = {
                busy = true
                scope.launch { status = runCatching { repository.stopBusMonitor() }.getOrElse { "Monitor stop failed: ${it.message}" }; busy = false }
            }) { Text("Stop Monitor") }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { repository.clearTerminalCapture(); status = "Capture cleared." }) { Text("Clear") }
            OutlinedButton(onClick = { saveCapture.launch("Vortex800_VPW_Capture_${timestampName}.txt") }) { Text("Save Capture (.txt)") }
        }
        status?.let { Text(it, color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.bodySmall) }
        Card(
            modifier = if (isLandscape) Modifier.fillMaxWidth().heightIn(min = 180.dp, max = 280.dp)
                else Modifier.weight(1f).fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        ) {
            LazyColumn(Modifier.fillMaxSize().padding(8.dp), reverseLayout = true) {
                items(frames.asReversed(), key = { "${it.timestamp}-${it.direction}-${it.payload.hashCode()}-${it.source}" }) { frame ->
                    Text(
                        text = frame.asLine(),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.35f)).padding(4.dp),
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
        if (monitorActive) Text("BUS MONITOR ACTIVE — background PID polling paused", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelMedium)
    }

    if (showProbeSheet) {
        ModalBottomSheet(onDismissRequest = { showProbeSheet = false }) {
            Column(
                Modifier.fillMaxWidth()
                    .then(if (isLandscape) Modifier.fillMaxHeight(0.88f) else Modifier)
                    .padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Quick Probe Catalog · ${quickProbes.size} probes", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("2000 5.3L LM7 Hardware Notes & P0300 / Injector Check", modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            OutlinedButton(onClick = { showHardwareNotes = !showHardwareNotes }) { Text(if (showHardwareNotes) "Hide" else "Notes") }
                        }
                        if (showHardwareNotes) {
                            Text("Cable Throttle (0111 TPS): 1999–2002 5.3L trucks use a physical throttle cable; APP-based drive-by-wire input came later. Read throttle input via Mode 01 PID 0111 TPS.", style = MaterialTheme.typography.bodySmall)
                            Text("Gas Injector Health (No Diesel Balance Rates): Individual injector balance rates (± mm³/sec) apply to Duramax diesels, not this gasoline 5.3L. Compare Bank 1 vs Bank 2 fuel trims (0106–0109), O2 voltages (0114 / 0118), and per-cylinder misfires using supported GM P01 Mode 22 DIDs.", style = MaterialTheme.typography.bodySmall)
                            Text("Linear EGR Valve (012C / 012D): 1999–2001 5.3L engines use a linear pintle EGR valve. A sticking EGR at cold startup is one possible cause to investigate for a blinking P0300 at idle; verify with testing rather than assuming the EGR is faulty.", style = MaterialTheme.typography.bodySmall)
                            Button(enabled = !busy && !monitorActive, onClick = { runHealthCheckSequence() }, modifier = Modifier.fillMaxWidth()) {
                                Text("Run P0300 / Injector / EGR Sequence")
                            }
                        }
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(ProbeCategory.values().toList()) { category ->
                        FilterChip(selected = selectedCategory == category, onClick = { selectedCategory = category }, label = { Text(category.title) })
                    }
                }
                val visibleProbes = quickProbes.filter { selectedCategory == ProbeCategory.ALL || it.category == selectedCategory }
                LazyColumn(
                    Modifier.fillMaxWidth().then(
                        if (isLandscape) Modifier.weight(1f, fill = false).heightIn(max = 260.dp)
                        else Modifier.heightIn(max = 520.dp),
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(visibleProbes, key = { it.command }) { probe ->
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text(probe.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    AssistChip(onClick = { command = probe.command }, label = { Text(probe.command, fontFamily = FontFamily.Monospace) })
                                    if (probe.headerChange) Text("HEADER CHANGE", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                }
                                Text(probe.description, style = MaterialTheme.typography.bodySmall)
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                    Button(enabled = !busy && !monitorActive, onClick = { showProbeSheet = false; send(probe.command) }) { Text("Run") }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.width(1.dp))
            }
        }
    }
}
