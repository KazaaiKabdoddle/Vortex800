package com.vortex800.dash.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vortex800.dash.data.DisplayUnitPreferenceStore
import com.vortex800.dash.model.DashboardProfile
import com.vortex800.dash.model.DisplayUnitConverter
import com.vortex800.dash.model.PidType
import com.vortex800.dash.model.SensorReading
import com.vortex800.dash.model.SensorStatus
import com.vortex800.dash.model.SpeedDisplayUnit
import com.vortex800.dash.model.TemperatureDisplayUnit
import com.vortex800.dash.repository.ObdRepository
import java.util.Locale
import kotlin.math.max

private data class GraphSensorOption(val pid: PidType, val label: String)

private val GRAPH_SENSOR_OPTIONS = listOf(
    GraphSensorOption(PidType.RPM, "RPM"),
    GraphSensorOption(PidType.SPEED, "Speed"),
    GraphSensorOption(PidType.COOLANT_TEMP, "Coolant Temp"),
    GraphSensorOption(PidType.VOLTAGE, "Voltage"),
    GraphSensorOption(PidType.O2_VOLTAGE_B1S1, "O2 B1S1"),
    GraphSensorOption(PidType.O2_VOLTAGE_B2S1, "O2 B2S1"),
    GraphSensorOption(PidType.COMMANDED_EGR, "EGR Cmd"),
    GraphSensorOption(PidType.EGR_ERROR, "EGR Err"),
    GraphSensorOption(PidType.SHORT_TERM_FUEL_TRIM, "STFT B1"),
    GraphSensorOption(PidType.LONG_TERM_FUEL_TRIM, "LTFT B1"),
    GraphSensorOption(PidType.SHORT_TERM_FUEL_TRIM_BANK_2, "STFT B2"),
    GraphSensorOption(PidType.LONG_TERM_FUEL_TRIM_BANK_2, "LTFT B2"),
    GraphSensorOption(PidType.MAF, "MAF"),
    GraphSensorOption(PidType.THROTTLE_POSITION, "Throttle"),
    GraphSensorOption(PidType.KNOCK_RETARD, "Knock Retard"),
    GraphSensorOption(PidType.TOTAL_MISFIRES, "Misfires"),
)

private val GRAPH_SERIES_COLORS = listOf(
    Color(0xFF00D6A0), Color(0xFFFFB74D), Color(0xFF4FC3F7), Color(0xFF8BC34A),
)

@Composable
internal fun GraphsScreen(
    profile: DashboardProfile,
    repository: ObdRepository,
    selectedPids: List<PidType>,
    onSelectedPidsChange: (List<PidType>) -> Unit,
    onLoadCsv: () -> Unit,
) {
    val factory = remember(repository) { TelemetryGraphViewModelFactory(repository) }
    val graphViewModel: TelemetryGraphViewModel = viewModel(
        key = "vortex800_telemetry_graphs",
        factory = factory,
    )
    val points by graphViewModel.points.collectAsStateWithLifecycle()
    val paused by graphViewModel.paused.collectAsStateWithLifecycle()
    val timeWindow by graphViewModel.timeWindow.collectAsStateWithLifecycle()
    val displayMode by graphViewModel.displayMode.collectAsStateWithLifecycle()
    val replayState by repository.replayState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val unitStore = remember(context) { DisplayUnitPreferenceStore(context.applicationContext) }

    val speedWidget = profile.widgets.firstOrNull { it.pidType == PidType.SPEED }
    val coolantWidget = profile.widgets.firstOrNull { it.pidType == PidType.COOLANT_TEMP }
    val speedUnit = remember(speedWidget?.id) {
        speedWidget?.id?.let(unitStore::speedUnit) ?: SpeedDisplayUnit.MPH
    }
    val temperatureUnit = remember(coolantWidget?.id) {
        coolantWidget?.id?.let(unitStore::temperatureUnit) ?: TemperatureDisplayUnit.FAHRENHEIT
    }

    var chartClockMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    var scrubFraction by remember { mutableStateOf(1f) }

    LaunchedEffect(selectedPids) { graphViewModel.setSelectedPids(selectedPids) }
    LaunchedEffect(paused) {
        if (paused) {
            scrubFraction = 1f
        } else {
            while (true) {
                chartClockMillis = System.currentTimeMillis()
                kotlinx.coroutines.delay(500L)
            }
        }
    }

    val oldestPointMillis = points.minOfOrNull { it.timestampEpochMillis } ?: chartClockMillis
    val newestPointMillis = points.maxOfOrNull { it.timestampEpochMillis } ?: chartClockMillis
    val scrubEndMillis = oldestPointMillis + ((newestPointMillis - oldestPointMillis) * scrubFraction).toLong()
    val windowEndMillis = when {
        replayState.isReplayActive -> newestPointMillis
        paused -> scrubEndMillis
        else -> chartClockMillis
    }
    val windowStartMillis = if (timeWindow == GraphTimeWindow.FULL_LOG) oldestPointMillis else windowEndMillis - timeWindow.durationMillis
    val visiblePoints = remember(points, windowStartMillis, windowEndMillis) {
        points.filter { it.timestampEpochMillis in windowStartMillis..windowEndMillis }
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (replayState.isReplayActive) "SAVED SESSION GRAPHS" else "LIVE TELEMETRY GRAPHS", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Black)
                Text(if (replayState.isReplayActive) "CSV replay · history through the current replay frame" else "Repository sensor streams · live adapter or explicitly labelled Simulator Mode", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
            }
            androidx.compose.material3.OutlinedButton(onClick = onLoadCsv) { Text("Load CSV") }
            Text(if (replayState.isReplayActive) "REPLAY" else if (paused) "PAUSED" else "LIVE", color = if (replayState.isReplayActive) MaterialTheme.colorScheme.primary else if (paused) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Black)
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("SENSORS", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.width(8.dp))
                    Text("${selectedPids.size}/4 selected", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelSmall)
                }
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    GRAPH_SENSOR_OPTIONS.forEach { option ->
                        val selected = option.pid in selectedPids
                        FilterChip(
                            selected = selected,
                            enabled = selected || selectedPids.size < TelemetryGraphViewModel.MAX_SELECTED_SENSORS,
                            onClick = {
                                val changed = if (selected) selectedPids - option.pid else selectedPids + option.pid
                                if (changed.isNotEmpty() && changed.size <= TelemetryGraphViewModel.MAX_SELECTED_SENSORS) {
                                    onSelectedPidsChange(changed)
                                }
                            },
                            label = { Text(option.label, maxLines = 1) },
                        )
                    }
                }
                Text("Select between 1 and 4 channels. Unsupported or unavailable PCM data is not plotted as zero.", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.bodySmall)
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            GraphModeButton("Stacked", displayMode == GraphDisplayMode.STACKED, Modifier.weight(1f)) {
                graphViewModel.setDisplayMode(GraphDisplayMode.STACKED)
            }
            GraphModeButton("Overlay", displayMode == GraphDisplayMode.OVERLAY, Modifier.weight(1f)) {
                graphViewModel.setDisplayMode(GraphDisplayMode.OVERLAY)
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("TIME WINDOW", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GraphTimeWindow.values().forEach { window ->
                        FilterChip(
                            selected = timeWindow == window,
                            onClick = { graphViewModel.setTimeWindow(window) },
                            label = { Text(window.label, maxLines = 1) },
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { graphViewModel.setPaused(!paused) },
                        enabled = !replayState.isReplayActive,
                        modifier = Modifier.weight(1f),
                    ) { Text(if (paused) "▶  Live" else "Ⅱ  Pause", maxLines = 1) }
                    OutlinedButton(onClick = { graphViewModel.clearHistory(); scrubFraction = 1f }, enabled = !replayState.isReplayActive, modifier = Modifier.weight(1f)) {
                        Text("Clear History", maxLines = 1)
                    }
                }
                if (paused && points.isNotEmpty()) {
                    Text("SCRUB HISTORY", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    Slider(value = scrubFraction, onValueChange = { scrubFraction = it.coerceIn(0f, 1f) })
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Oldest", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelSmall)
                        Text("Newest", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        if (displayMode == GraphDisplayMode.STACKED) {
            selectedPids.forEach { pid ->
                StackedSensorGraphCard(
                    pid = pid,
                    paused = paused,
                    repository = repository,
                    points = visiblePoints.filter { it.pid == pid },
                    windowStartMillis = windowStartMillis,
                    windowEndMillis = windowEndMillis,
                    speedUnit = speedUnit,
                    temperatureUnit = temperatureUnit,
                )
            }
        } else {
            OverlaySensorGraphCard(
                selectedPids = selectedPids,
                paused = paused,
                repository = repository,
                points = visiblePoints,
                windowStartMillis = windowStartMillis,
                windowEndMillis = windowEndMillis,
                speedUnit = speedUnit,
                temperatureUnit = temperatureUnit,
            )
        }

        Text(
            "Graph history uses valid timestamped values from ObdRepository StateFlows. Pausing freezes chart capture; live PCM polling continues through the existing repository scheduler.",
            color = MaterialTheme.colorScheme.secondary,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun GraphModeButton(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    if (selected) {
        Button(onClick = onClick, modifier = modifier) { Text(label) }
    } else {
        OutlinedButton(onClick = onClick, modifier = modifier) { Text(label) }
    }
}

@Composable
private fun StackedSensorGraphCard(
    pid: PidType,
    paused: Boolean,
    repository: ObdRepository,
    points: List<TelemetryGraphPoint>,
    windowStartMillis: Long,
    windowEndMillis: Long,
    speedUnit: SpeedDisplayUnit,
    temperatureUnit: TemperatureDisplayUnit,
) {
    val reading by repository.sensorFlow(pid).collectAsStateWithLifecycle()
    val sensorLabel = graphSensorLabel(pid)
    val unit = graphUnit(pid, speedUnit, temperatureUnit)
    val currentValue = validReadingValue(reading)?.let { toGraphDisplayValue(pid, it, speedUnit, temperatureUnit) }
    val displayPoints = points.map { point -> point.timestampEpochMillis to toGraphDisplayValue(pid, point.value, speedUnit, temperatureUnit) }
    val values = displayPoints.map { it.second }
    val minimum = values.minOrNull()
    val maximum = values.maxOrNull()
    val stats = telemetryGraphStats(values)
    val paddedRange = chartRange(minimum, maximum)

    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(sensorLabel.uppercase(Locale.US), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleSmall)
                    Text("${reading.status.name} · ${reading.source.name}", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelSmall)
                }
                Box(
                    Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f), RoundedCornerShape(18.dp)).padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Text(
                        if (currentValue == null) "${statusText(reading.status)} · $unit" else "${formatGraphValue(pid, currentValue)} $unit",
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            if (displayPoints.isEmpty()) {
                Text("No valid samples in this time window. Current source: ${statusText(reading.status)}.", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.bodySmall)
            } else {
                val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                val lineColor = MaterialTheme.colorScheme.primary
                Row(Modifier.fillMaxWidth().height(156.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(
                        Modifier.width(48.dp).height(140.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(formatGraphValue(pid, paddedRange.second), color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        Text(formatGraphValue(pid, (paddedRange.first + paddedRange.second) / 2.0), color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        Text(formatGraphValue(pid, paddedRange.first), color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                    Canvas(Modifier.weight(1f).fillMaxSize().padding(vertical = 5.dp)) {
                        drawChartGrid(gridColor)
                        val duration = max(1L, windowEndMillis - windowStartMillis).toFloat()
                        val span = (paddedRange.second - paddedRange.first).takeIf { it > 0.0 } ?: 1.0
                        val path = Path()
                        displayPoints.sortedBy { it.first }.forEachIndexed { index, point ->
                            val x = (((point.first - windowStartMillis).toFloat() / duration).coerceIn(0f, 1f)) * size.width
                            val y = size.height - (((point.second - paddedRange.first) / span).toFloat().coerceIn(0f, 1f) * size.height)
                            if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        drawPath(path, lineColor, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round))
                        val last = displayPoints.maxByOrNull { it.first }
                        if (last != null) {
                            val x = (((last.first - windowStartMillis).toFloat() / duration).coerceIn(0f, 1f)) * size.width
                            val y = size.height - (((last.second - paddedRange.first) / span).toFloat().coerceIn(0f, 1f) * size.height)
                            drawCircle(lineColor, radius = 4.dp.toPx(), center = Offset(x, y))
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(start = 48.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${-((windowEndMillis - windowStartMillis) / 1000)}s", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelSmall)
                    Text(if (paused) "END" else "NOW", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelSmall)
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                GraphStat(pid, "MIN", stats?.minimum, unit)
                GraphStat(pid, "AVG", stats?.average, unit)
                GraphStat(pid, "MAX", stats?.maximum, unit)
            }
        }
    }
}

@Composable
private fun GraphStat(pid: PidType, label: String, value: Double?, unit: String) {
    Column {
        Text(label, color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
        Text(
            if (value == null) "No data" else "${formatGraphValue(pid, value)} $unit",
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun OverlaySensorGraphCard(
    selectedPids: List<PidType>,
    paused: Boolean,
    repository: ObdRepository,
    points: List<TelemetryGraphPoint>,
    windowStartMillis: Long,
    windowEndMillis: Long,
    speedUnit: SpeedDisplayUnit,
    temperatureUnit: TemperatureDisplayUnit,
) {
    val currentReadings = selectedPids.associateWith { pid ->
        val state by repository.sensorFlow(pid).collectAsStateWithLifecycle()
        state
    }
    val accent = MaterialTheme.colorScheme.primary
    val colors = GRAPH_SERIES_COLORS.toMutableList().apply { this[0] = accent }
    val series = selectedPids.mapIndexed { index, pid ->
        val rawValues = points.filter { it.pid == pid }.sortedBy { it.timestampEpochMillis }
        val displayValues = rawValues.map { point -> point to toGraphDisplayValue(pid, point.value, speedUnit, temperatureUnit) }
        Triple(pid, colors[index % colors.size], displayValues)
    }

    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("NORMALIZED COMPARISON", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleSmall)
            Text("Each channel is scaled independently to 0–100% of its visible range.", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.bodySmall)
            val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
            Row(Modifier.fillMaxWidth().height(188.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.width(42.dp).height(170.dp), verticalArrangement = Arrangement.SpaceBetween) {
                    Text("100%", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelSmall)
                    Text("50%", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelSmall)
                    Text("0%", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelSmall)
                }
                Canvas(Modifier.weight(1f).fillMaxSize().padding(vertical = 5.dp)) {
                    drawChartGrid(gridColor)
                    val duration = max(1L, windowEndMillis - windowStartMillis).toFloat()
                    series.forEach { (_, color, channel) ->
                        if (channel.isEmpty()) return@forEach
                        val channelMin = channel.minOf { it.second }
                        val channelMax = channel.maxOf { it.second }
                        val path = Path()
                        channel.forEachIndexed { index, sample ->
                            val timestamp = sample.first.timestampEpochMillis
                            val x = (((timestamp - windowStartMillis).toFloat() / duration).coerceIn(0f, 1f)) * size.width
                            val normalized = normalizeTelemetryGraphValue(sample.second, channelMin, channelMax)
                            val y = size.height - (normalized / 100f * size.height)
                            if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        drawPath(path, color, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round))
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("${-((windowEndMillis - windowStartMillis) / 1000)}s", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelSmall)
                Text(if (paused) "END" else "NOW", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelSmall)
            }
            series.forEach { (pid, color, channel) ->
                val value = currentReadings[pid]?.let(::validReadingValue)
                    ?.let { toGraphDisplayValue(pid, it, speedUnit, temperatureUnit) }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(22.dp).height(3.dp).background(color, CircleShape))
                    Spacer(Modifier.width(8.dp))
                    Text(graphSensorLabel(pid), Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodySmall)
                    Text(
                        if (value == null) statusText(currentReadings[pid]?.status ?: SensorStatus.WAITING)
                        else "${formatGraphValue(pid, value)} ${graphUnit(pid, speedUnit, temperatureUnit)}",
                        color = MaterialTheme.colorScheme.secondary,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
                if (channel.isEmpty()) {
                    Text("${graphSensorLabel(pid)}: no valid samples", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawChartGrid(color: Color) {
    for (line in 0..4) {
        val y = size.height * line / 4f
        drawLine(color, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
    }
}

private fun chartRange(minimum: Double?, maximum: Double?): Pair<Double, Double> {
    if (minimum == null || maximum == null) return 0.0 to 1.0
    val span = maximum - minimum
    val padding = if (span <= 0.0) max(1.0, kotlin.math.abs(maximum) * 0.05) else span * 0.08
    return (minimum - padding) to (maximum + padding)
}

private fun validReadingValue(reading: SensorReading): Double? =
    reading.value?.takeIf { reading.status == SensorStatus.VALID && reading.source.name != "NONE" && it.isFinite() }

private fun toGraphDisplayValue(
    pid: PidType,
    value: Double,
    speedUnit: SpeedDisplayUnit,
    temperatureUnit: TemperatureDisplayUnit,
): Double = when (pid) {
    PidType.SPEED -> DisplayUnitConverter.speedFromKmh(value, speedUnit)
    PidType.COOLANT_TEMP -> DisplayUnitConverter.temperatureFromCelsius(value, temperatureUnit)
    else -> value
}

private fun graphUnit(pid: PidType, speedUnit: SpeedDisplayUnit, temperatureUnit: TemperatureDisplayUnit): String = when (pid) {
    PidType.SPEED -> speedUnit.label
    PidType.COOLANT_TEMP -> temperatureUnit.label
    else -> pid.unit
}

internal fun formatGraphValue(pid: PidType, value: Double): String =
    if (pid == PidType.O2_VOLTAGE_B1S1 || pid == PidType.O2_VOLTAGE_B2S1) String.format(Locale.US, "%.3f", value)
    else DisplayUnitConverter.formatValue(value)

private fun graphSensorLabel(pid: PidType): String = GRAPH_SENSOR_OPTIONS.firstOrNull { it.pid == pid }?.label ?: pid.displayName

private fun statusText(status: SensorStatus): String = when (status) {
    SensorStatus.VALID -> "Valid"
    SensorStatus.WAITING -> "Waiting"
    SensorStatus.NO_DATA -> "No data"
    SensorStatus.UNSUPPORTED -> "Unsupported"
    SensorStatus.ERROR -> "Error"
}
