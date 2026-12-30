package com.vortex800.dash.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vortex800.dash.data.DisplayUnitPreferenceStore
import com.vortex800.dash.model.DashboardProfile
import com.vortex800.dash.model.DisplayUnitConverter
import com.vortex800.dash.model.DashboardWidget
import com.vortex800.dash.model.GaugeStyle
import com.vortex800.dash.model.PidType
import com.vortex800.dash.model.ReadingSource
import com.vortex800.dash.model.SensorReading
import com.vortex800.dash.model.SensorStatus
import com.vortex800.dash.model.SpeedDisplayUnit
import com.vortex800.dash.model.TemperatureDisplayUnit
import com.vortex800.dash.model.thresholdBreachDirection
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Each panel collects only the StateFlow for its own PID. No live sensor Flow is collected by the canvas. */
@Composable
internal fun GaugePanel(
    widget: DashboardWidget,
    readingFlow: StateFlow<SensorReading>,
    profile: DashboardProfile,
    editMode: Boolean,
    modifier: Modifier = Modifier,
) {
    val reading by readingFlow.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val unitPreferences = remember(context) { DisplayUnitPreferenceStore(context.applicationContext) }
    var speedUnit by remember(widget.id, widget.pidType) {
        mutableStateOf(unitPreferences.speedUnit(widget.id))
    }
    var temperatureUnit by remember(widget.id, widget.pidType) {
        mutableStateOf(unitPreferences.temperatureUnit(widget.id))
    }
    val onToggleUnit: (() -> Unit)? = when (widget.pidType) {
        PidType.SPEED -> ({
            val next = if (speedUnit == SpeedDisplayUnit.MPH) SpeedDisplayUnit.KMH else SpeedDisplayUnit.MPH
            speedUnit = next
            unitPreferences.setSpeedUnit(widget.id, next)
        })
        PidType.COOLANT_TEMP -> ({
            val next = if (temperatureUnit == TemperatureDisplayUnit.FAHRENHEIT) {
                TemperatureDisplayUnit.CELSIUS
            } else {
                TemperatureDisplayUnit.FAHRENHEIT
            }
            temperatureUnit = next
            unitPreferences.setTemperatureUnit(widget.id, next)
        })
        else -> null
    }
    // Only the presentation copy is converted. Repository flows, threshold alerts, and CSV rows
    // continue to use their original km/h and °C SensorReading values.
    val displayReading = DisplayUnitConverter.toDisplayReading(widget.pidType, reading, speedUnit, temperatureUnit)
    val displayWidget = widget.copy(
        warningThreshold = DisplayUnitConverter.thresholdForDisplay(
            widget.pidType, widget.warningThreshold, speedUnit, temperatureUnit,
        ),
        lowWarningThreshold = DisplayUnitConverter.thresholdForDisplay(
            widget.pidType, widget.lowWarningThreshold, speedUnit, temperatureUnit,
        ),
    )
    val accent = if (widget.useGlobalTheme) hexToColor(profile.globalAccentColorHex) else hexToColor(widget.accentColorHex)
    val background = if (widget.useGlobalTheme) hexToColor(profile.globalBackgroundColorHex) else hexToColor(widget.backgroundColorHex)
    val text = if (widget.useGlobalTheme) hexToColor(profile.globalTextColorHex) else hexToColor(widget.textColorHex)
    // Snapshot the delegated StateFlow value so Kotlin can safely smart-cast the nullable Double.
    val currentValue = reading.value
    val isAlert = widget.flashRedAboveThreshold && reading.status == SensorStatus.VALID &&
        widget.thresholdBreachDirection(currentValue) != null
    val flash by rememberInfiniteTransition(label = "threshold-${widget.id}").animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(450), repeatMode = RepeatMode.Reverse),
        label = "thresholdFlash",
    )
    val alertAccent = if (isAlert) Color(0xFFFF313B) else accent
    val alertBackground = if (isAlert) Color(0xFF3D1116).copy(alpha = flash) else background

    androidx.compose.material3.Card(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = alertBackground),
        border = if (editMode) androidx.compose.foundation.BorderStroke(1.dp, accent.copy(alpha = 0.85f)) else null,
    ) {
        Box(Modifier.fillMaxSize().padding(if (editMode) 4.dp else 8.dp)) {
            when (widget.gaugeStyle) {
                GaugeStyle.ANALOG_DIAL -> AnalogDialGauge(displayWidget, displayReading, alertAccent, text, onToggleUnit, modifier = Modifier.fillMaxSize())
                GaugeStyle.DIGITAL_NUMBER -> DigitalNumberGauge(displayWidget, displayReading, alertAccent, text, onToggleUnit, isAlert, flash, modifier = Modifier.fillMaxSize())
                GaugeStyle.PROGRESS_BAR -> ProgressBarGauge(displayWidget, displayReading, alertAccent, text, onToggleUnit, modifier = Modifier.fillMaxSize())
                GaugeStyle.SPARKLINE_GRAPH -> SparklineGauge(displayWidget, displayReading, alertAccent, text, onToggleUnit, modifier = Modifier.fillMaxSize())
            }
            if (displayReading.status != SensorStatus.VALID && !displayReading.errorMessage.isNullOrBlank()) {
                Text(
                    displayReading.errorMessage.take(112),
                    color = text,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth()
                        .background(background.copy(alpha = 0.94f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }
            if (isAlert && widget.gaugeStyle != GaugeStyle.DIGITAL_NUMBER) {
                Text(
                    "ALERT",
                    color = Color.White,
                    fontWeight = FontWeight.Black,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.align(Alignment.BottomEnd).clip(RoundedCornerShape(4.dp))
                        .background(Color(0xFFD40012).copy(alpha = flash)).padding(horizontal = 5.dp, vertical = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun AnalogDialGauge(
    widget: DashboardWidget,
    reading: SensorReading,
    accent: Color,
    textColor: Color,
    onToggleUnit: (() -> Unit)?,
    modifier: Modifier,
) {
    val (minValue, maxValue) = pidRange(widget.pidType, reading.unit)
    val targetFraction = reading.value?.let { ((it - minValue) / (maxValue - minValue)).toFloat().coerceIn(0f, 1f) } ?: 0f
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessLow,
        ),
        label = "needle-${widget.id}",
    )
    val track = textColor.copy(alpha = 0.16f)
    val mainValue = displayValue(reading, widget.pidType)
    Box(modifier) {
        Canvas(Modifier.fillMaxSize().padding(6.dp)) {
            val strokePx = 7.dp.toPx()
            val inset = strokePx / 2f + 2.dp.toPx()
            val dialSize = Size((size.width - inset * 2).coerceAtLeast(1f), (size.height - inset * 2).coerceAtLeast(1f))
            drawArc(track, 135f, 270f, false, Offset(inset, inset), dialSize, style = Stroke(strokePx, cap = StrokeCap.Round))
            drawArc(accent.copy(alpha = 0.28f), 135f, 270f, false, Offset(inset, inset), dialSize, style = Stroke(strokePx * 0.42f, cap = StrokeCap.Round))
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = min(size.width, size.height) * 0.43f
            val majorTicks = 10
            for (i in 0..majorTicks * 2) {
                val angle = Math.toRadians(135.0 + 270.0 * i / (majorTicks * 2))
                val major = i % 2 == 0
                val outer = radius
                val inner = radius - if (major) 11.dp.toPx() else 6.dp.toPx()
                drawLine(
                    color = if (major) textColor.copy(alpha = 0.85f) else textColor.copy(alpha = 0.45f),
                    start = Offset(center.x + cos(angle).toFloat() * inner, center.y + sin(angle).toFloat() * inner),
                    end = Offset(center.x + cos(angle).toFloat() * outer, center.y + sin(angle).toFloat() * outer),
                    strokeWidth = if (major) 1.8.dp.toPx() else 1.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
            val needleAngle = Math.toRadians(135.0 + 270.0 * animatedFraction)
            val needleRadius = radius - 14.dp.toPx()
            drawLine(
                color = accent,
                start = center,
                end = Offset(center.x + cos(needleAngle).toFloat() * needleRadius, center.y + sin(needleAngle).toFloat() * needleRadius),
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawCircle(accent, radius = 5.dp.toPx(), center = center)
        }
        Text(
            widget.pidType.displayName.uppercase(Locale.US),
            color = textColor.copy(alpha = 0.8f),
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(top = 3.dp, start = 8.dp, end = 8.dp)
                .offset(y = if (widget.pidType == PidType.RPM) (-5).dp else 0.dp),
        )
        Column(
            modifier = Modifier.align(Alignment.Center).then(
                if (widget.pidType == PidType.RPM) Modifier.offset(y = 26.dp)
                else Modifier.padding(top = 14.dp)
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(mainValue, color = textColor, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black, maxLines = 1)
            Text(
                unitLabel(reading, onToggleUnit),
                color = accent,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.unitToggle(onToggleUnit),
            )
        }
        Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 1.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(formatCompact(minValue), color = textColor.copy(alpha = 0.5f), style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.width(12.dp))
            Text(formatCompact(maxValue), color = textColor.copy(alpha = 0.5f), style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun DigitalNumberGauge(
    widget: DashboardWidget,
    reading: SensorReading,
    accent: Color,
    textColor: Color,
    onToggleUnit: (() -> Unit)?,
    isAlert: Boolean,
    alertFlashAlpha: Float,
    modifier: Modifier,
) {
    var sessionMin by remember(widget.id, widget.pidType) { mutableStateOf<Double?>(null) }
    var sessionMax by remember(widget.id, widget.pidType) { mutableStateOf<Double?>(null) }
    var extremaSource by remember(widget.id, widget.pidType) { mutableStateOf(ReadingSource.NONE) }
    var extremaUnit by remember(widget.id, widget.pidType) { mutableStateOf(reading.unit) }
    LaunchedEffect(reading.status, reading.value, reading.source, reading.timestampEpochMillis, reading.unit) {
        if (extremaSource != reading.source || extremaUnit != reading.unit) {
            extremaSource = reading.source
            extremaUnit = reading.unit
            sessionMin = null
            sessionMax = null
        }
        val value = reading.value
        if (reading.status == SensorStatus.VALID && value != null && reading.source != ReadingSource.NONE) {
            sessionMin = sessionMin?.let { min(it, value) } ?: value
            sessionMax = sessionMax?.let { max(it, value) } ?: value
        }
    }
    val valid = reading.status == SensorStatus.VALID && reading.value != null
    Column(modifier, verticalArrangement = Arrangement.SpaceBetween) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                widget.pidType.displayName.uppercase(Locale.US),
                modifier = Modifier.weight(1f),
                color = textColor.copy(alpha = 0.75f),
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (isAlert) {
                Text(
                    "ALERT",
                    color = Color.White,
                    fontWeight = FontWeight.Black,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.clip(RoundedCornerShape(4.dp))
                        .background(Color(0xFFD40012).copy(alpha = alertFlashAlpha)).padding(horizontal = 5.dp, vertical = 2.dp),
                )
            }
        }
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(displayValue(reading, widget.pidType), color = accent, fontWeight = FontWeight.Black, style = MaterialTheme.typography.headlineMedium, maxLines = 1)
            if (valid || onToggleUnit != null) Text(
                unitLabel(reading, onToggleUnit),
                color = textColor.copy(alpha = 0.75f),
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.unitToggle(onToggleUnit).padding(bottom = 4.dp),
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("MIN ${sessionMin?.let(::formatCompact) ?: "—"}", color = textColor.copy(alpha = 0.60f), style = MaterialTheme.typography.labelSmall, maxLines = 1)
            Text("MAX ${sessionMax?.let(::formatCompact) ?: "—"}", color = textColor.copy(alpha = 0.60f), style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
    }
}

@Composable
private fun ProgressBarGauge(
    widget: DashboardWidget,
    reading: SensorReading,
    accent: Color,
    textColor: Color,
    onToggleUnit: (() -> Unit)?,
    modifier: Modifier,
) {
    val (minValue, maxValue) = pidRange(widget.pidType, reading.unit)
    val fraction = reading.value?.let { ((it - minValue) / (maxValue - minValue)).toFloat().coerceIn(0f, 1f) } ?: 0f
    val animatedFraction by animateFloatAsState(fraction, animationSpec = tween(200), label = "bar-${widget.id}")
    val isVertical = widget.heightDp > widget.widthDp * 0.9f
    Column(modifier, verticalArrangement = Arrangement.SpaceBetween) {
        Text(widget.pidType.displayName.uppercase(Locale.US), color = textColor.copy(alpha = 0.8f), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(Modifier.fillMaxWidth().weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (isVertical) {
                Spacer(Modifier.weight(1f))
                Canvas(Modifier.width(26.dp).fillMaxHeight().padding(vertical = 4.dp)) {
                    val segments = 12
                    val gap = 3.dp.toPx()
                    val segmentHeight = (size.height - gap * (segments - 1)) / segments
                    for (index in 0 until segments) {
                        val fromBottom = index + 1
                        val top = size.height - fromBottom * segmentHeight - index * gap
                        val normalizedSegment = fromBottom.toFloat() / segments
                        val thresholdFraction = widget.warningThreshold?.let { ((it - minValue) / (maxValue - minValue)).toFloat().coerceIn(0f, 1f) }
                        val thresholdHit = reading.value != null && widget.warningThreshold != null && reading.value > widget.warningThreshold
                        val zoneWarning = thresholdHit || (thresholdFraction != null && normalizedSegment >= thresholdFraction)
                        val filled = normalizedSegment <= animatedFraction
                        val color = when {
                            !filled -> textColor.copy(alpha = 0.10f)
                            zoneWarning -> Color(0xFFFF4B55)
                            else -> accent
                        }
                        drawRoundRect(color, Offset(0f, top), Size(size.width, segmentHeight), androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()))
                    }
                }
            } else {
                Canvas(Modifier.fillMaxWidth().height(20.dp)) {
                    val segments = 16
                    val gap = 3.dp.toPx()
                    val segmentWidth = (size.width - gap * (segments - 1)) / segments
                    val thresholdFraction = widget.warningThreshold?.let { ((it - minValue) / (maxValue - minValue)).toFloat().coerceIn(0f, 1f) }
                    val thresholdHit = reading.value != null && widget.warningThreshold != null && reading.value > widget.warningThreshold
                    for (index in 0 until segments) {
                        val left = index * (segmentWidth + gap)
                        val normalizedSegment = (index + 1).toFloat() / segments
                        val filled = normalizedSegment <= animatedFraction
                        val warningZone = thresholdHit || (thresholdFraction != null && normalizedSegment >= thresholdFraction)
                        val color = when {
                            !filled -> textColor.copy(alpha = 0.10f)
                            warningZone -> Color(0xFFFF4B55)
                            else -> accent
                        }
                        drawRoundRect(color, Offset(left, 0f), Size(segmentWidth, size.height), androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()))
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(displayValue(reading, widget.pidType), color = accent, fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleLarge, maxLines = 1)
            Text(
                unitLabel(reading, onToggleUnit),
                color = textColor.copy(alpha = 0.7f),
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.unitToggle(onToggleUnit),
            )
        }
        Text("${formatCompact(minValue)} – ${formatCompact(maxValue)}", color = textColor.copy(alpha = 0.5f), style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun SparklineGauge(
    widget: DashboardWidget,
    reading: SensorReading,
    accent: Color,
    textColor: Color,
    onToggleUnit: (() -> Unit)?,
    modifier: Modifier,
) {
    val history = remember(widget.id, widget.pidType) { mutableStateListOf<Double>() }
    var historySource by remember(widget.id, widget.pidType) { mutableStateOf(ReadingSource.NONE) }
    var historyUnit by remember(widget.id, widget.pidType) { mutableStateOf(reading.unit) }
    LaunchedEffect(reading.status, reading.value, reading.source, reading.timestampEpochMillis, reading.unit) {
        if (historySource != reading.source || historyUnit != reading.unit) {
            history.clear()
            historySource = reading.source
            historyUnit = reading.unit
        }
        if (reading.status == SensorStatus.VALID && reading.value != null && reading.source != ReadingSource.NONE) {
            history.add(reading.value)
            while (history.size > 60) history.removeAt(0)
        }
    }
    val minimum = history.minOrNull()
    val maximum = history.maxOrNull()
    Column(modifier, verticalArrangement = Arrangement.SpaceBetween) {
        Text(widget.pidType.displayName.uppercase(Locale.US), color = textColor.copy(alpha = 0.78f), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("MIN ${minimum?.let(::formatCompact) ?: "—"}", color = textColor.copy(alpha = 0.55f), style = MaterialTheme.typography.labelSmall)
            Text("MAX ${maximum?.let(::formatCompact) ?: "—"}", color = textColor.copy(alpha = 0.55f), style = MaterialTheme.typography.labelSmall)
        }
        Canvas(Modifier.fillMaxWidth().weight(1f).padding(vertical = 4.dp)) {
            val top = 2.dp.toPx()
            val bottom = size.height - 2.dp.toPx()
            drawLine(textColor.copy(alpha = 0.15f), Offset(0f, top), Offset(size.width, top), 1.dp.toPx())
            drawLine(textColor.copy(alpha = 0.15f), Offset(0f, bottom), Offset(size.width, bottom), 1.dp.toPx())
            if (history.size >= 2) {
                val low = minimum ?: 0.0
                val high = maximum ?: 1.0
                val range = (high - low).takeIf { it > 0.0001 } ?: 1.0
                val path = Path()
                history.forEachIndexed { index, value ->
                    val x = size.width * index / (history.size - 1).toFloat()
                    val y = bottom - (((value - low) / range).toFloat() * (bottom - top))
                    if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, accent, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round))
            } else {
                drawLine(accent.copy(alpha = 0.35f), Offset(0f, size.height / 2f), Offset(size.width, size.height / 2f), 1.5.dp.toPx())
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(displayValue(reading, widget.pidType), color = accent, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black, maxLines = 1)
            Text(
                unitLabel(reading, onToggleUnit),
                color = textColor.copy(alpha = 0.7f),
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.unitToggle(onToggleUnit),
            )
        }
    }
}

private fun displayValue(reading: SensorReading, pid: PidType): String = when {
    reading.status == SensorStatus.NO_DATA -> "No data"
    reading.status == SensorStatus.UNSUPPORTED -> "Unsupported"
    reading.status == SensorStatus.ERROR -> "Error"
    reading.status != SensorStatus.VALID || reading.value == null -> "—"
    else -> if (pid == PidType.O2_VOLTAGE_B1S1 || pid == PidType.O2_VOLTAGE_B2S1) String.format(Locale.US, "%.3f", reading.value) else formatCompact(reading.value)
}

private fun statusUnit(reading: SensorReading): String = when (reading.status) {
    SensorStatus.NO_DATA -> "NO DATA"
    SensorStatus.UNSUPPORTED -> "UNSUPPORTED"
    SensorStatus.ERROR -> "FAULT"
    SensorStatus.WAITING -> "WAITING"
    SensorStatus.VALID -> reading.unit
}

internal fun formatCompact(value: Double): String = DisplayUnitConverter.formatValue(value)

private fun unitLabel(reading: SensorReading, onToggleUnit: (() -> Unit)?): String =
    if (onToggleUnit != null || reading.status == SensorStatus.VALID) reading.unit else statusUnit(reading)

private fun Modifier.unitToggle(onToggleUnit: (() -> Unit)?): Modifier =
    if (onToggleUnit == null) this else clickable(onClick = onToggleUnit)

private fun pidRange(pid: PidType, displayUnit: String? = null): Pair<Double, Double> {
    val nativeRange = when (pid) {
    PidType.RPM -> 0.0 to 7000.0
    PidType.SPEED -> 0.0 to 200.0
    PidType.COOLANT_TEMP, PidType.INTAKE_AIR_TEMP, PidType.AMBIENT_AIR_TEMP, PidType.ENGINE_OIL_TEMP -> -40.0 to 150.0
    PidType.VOLTAGE -> 8.0 to 16.0
    PidType.O2_VOLTAGE_B1S1, PidType.O2_VOLTAGE_B2S1 -> 0.0 to 1.275
    PidType.COMMANDED_EGR -> 0.0 to 100.0
    PidType.EGR_ERROR -> -100.0 to 99.2
    PidType.SHORT_TERM_FUEL_TRIM, PidType.SHORT_TERM_FUEL_TRIM_BANK_2, PidType.LONG_TERM_FUEL_TRIM, PidType.LONG_TERM_FUEL_TRIM_BANK_2 -> -100.0 to 100.0
    PidType.MAF -> 0.0 to 300.0
    PidType.THROTTLE_POSITION, PidType.ENGINE_LOAD, PidType.FUEL_LEVEL -> 0.0 to 100.0
    PidType.TIMING_ADVANCE -> -64.0 to 64.0
    PidType.FUEL_PRESSURE -> 0.0 to 800.0
    PidType.MAP, PidType.BAROMETRIC_PRESSURE -> 0.0 to 255.0
    PidType.FUEL_CONSUMPTION_RATE -> 0.0 to 100.0
    PidType.TRANS_FLUID_TEMP -> 100.0 to 300.0
    PidType.ENGINE_OIL_PRESSURE -> 0.0 to 100.0
    PidType.KNOCK_RETARD -> 0.0 to 15.0
    PidType.TOTAL_MISFIRES -> 0.0 to 100.0
    }
    return when {
        pid == PidType.SPEED && displayUnit == SpeedDisplayUnit.MPH.label ->
            DisplayUnitConverter.rangeForDisplay(pid, nativeRange.first, nativeRange.second, SpeedDisplayUnit.MPH, TemperatureDisplayUnit.CELSIUS)
        pid == PidType.COOLANT_TEMP && displayUnit == TemperatureDisplayUnit.FAHRENHEIT.label ->
            DisplayUnitConverter.rangeForDisplay(pid, nativeRange.first, nativeRange.second, SpeedDisplayUnit.MPH, TemperatureDisplayUnit.FAHRENHEIT)
        else -> nativeRange
    }
}
