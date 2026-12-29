package com.vortex800.dash.ui

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.vortex800.dash.model.DashboardWidget
import com.vortex800.dash.model.GaugeStyle
import com.vortex800.dash.model.PidType
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WidgetEditorSheet(
    widget: DashboardWidget,
    onDismiss: () -> Unit,
    onSave: (DashboardWidget) -> Unit,
    onDelete: (DashboardWidget) -> Unit,
) {
    var selectedPid by remember(widget.id) { mutableStateOf(widget.pidType) }
    var selectedStyle by remember(widget.id) { mutableStateOf(widget.gaugeStyle) }
    var thresholdText by remember(widget.id) { mutableStateOf(widget.warningThreshold?.let(::formatCompact).orEmpty()) }
    var lowThresholdText by remember(widget.id) { mutableStateOf(widget.lowWarningThreshold?.let(::formatCompact).orEmpty()) }
    var flashRed by remember(widget.id) { mutableStateOf(widget.flashRedAboveThreshold) }
    var useGlobal by remember(widget.id) { mutableStateOf(widget.useGlobalTheme) }
    var accentHex by remember(widget.id) { mutableStateOf(widget.accentColorHex) }
    var backgroundHex by remember(widget.id) { mutableStateOf(widget.backgroundColorHex) }
    var textHex by remember(widget.id) { mutableStateOf(widget.textColorHex) }
    var showDeleteConfirmation by remember(widget.id) { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface) {
        Column(
            Modifier.fillMaxWidth().fillMaxSize(0.92f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("PANEL EDITOR", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
            Text("${widget.id.take(8)} · Customize sensor, gauge, warning and colors.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
            EnumPicker("Sensor / PID", selectedPid.displayName, PidType.values().toList(), { it.displayName }) { selectedPid = it }
            EnumPicker("Gauge style", styleLabel(selectedStyle), GaugeStyle.values().toList(), { styleLabel(it) }) { selectedStyle = it }
            OutlinedTextField(
                value = thresholdText,
                onValueChange = { thresholdText = it.filter { ch -> ch.isDigit() || ch == '.' || ch == '-' }.take(12) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("High Warning Threshold (${selectedPid.unit})") },
                supportingText = { Text("Leave blank to disable the upper limit. Values use the PID's native units.") },
            )
            OutlinedTextField(
                value = lowThresholdText,
                onValueChange = { lowThresholdText = it.filter { ch -> ch.isDigit() || ch == '.' || ch == '-' }.take(12) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Low Warning Threshold (${selectedPid.unit})") },
                supportingText = { Text("Leave blank to disable the lower limit. Values use the PID's native units.") },
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Flash red at warning limits")
                    Text("Highlight this panel when either warning limit is reached.", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = flashRed, onCheckedChange = { flashRed = it })
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Use global theme colors")
                    Text("Turn off to customize this panel independently.", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = useGlobal, onCheckedChange = { useGlobal = it })
            }
            if (!useGlobal) {
                ColorHexEditor("Accent color", accentHex) { accentHex = it }
                ColorHexEditor("Panel background", backgroundHex) { backgroundHex = it }
                ColorHexEditor("Text color", textHex) { textHex = it }
            }
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = {
                    onSave(
                        widget.copy(
                            pidType = selectedPid,
                            gaugeStyle = selectedStyle,
                            warningThreshold = thresholdText.toDoubleOrNull(),
                            lowWarningThreshold = lowThresholdText.toDoubleOrNull(),
                            flashRedAboveThreshold = flashRed,
                            useGlobalTheme = useGlobal,
                            accentColorHex = accentHex,
                            backgroundColorHex = backgroundHex,
                            textColorHex = textHex,
                        ),
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Save Panel") }
            OutlinedButton(onClick = { showDeleteConfirmation = true }, modifier = Modifier.fillMaxWidth()) { Text("Delete Panel") }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (showDeleteConfirmation) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showDeleteConfirmation = false },
            title = { Text("Delete this panel?") },
            text = { Text("This removes the panel from the current saved layout. It can be added again later.") },
            confirmButton = {
                TextButton(onClick = { showDeleteConfirmation = false; onDelete(widget) }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { showDeleteConfirmation = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun <T> EnumPicker(
    label: String,
    selectedLabel: String,
    options: List<T>,
    optionLabel: (T) -> String,
    onSelect: (T) -> Unit,
) {
    var expanded by remember(label) { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelMedium)
        Box {
            OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(selectedLabel, modifier = Modifier.weight(1f))
                    Text("▾")
                }
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                options.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(optionLabel(option)) },
                        onClick = { onSelect(option); expanded = false },
                    )
                }
            }
        }
    }
}

@Composable
internal fun ColorHexEditor(
    title: String,
    initialHex: String,
    onHexChange: (String) -> Unit,
) {
    var hex by remember(title, initialHex) { mutableStateOf(normalizeHex(initialHex) ?: "#00E5A8") }
    val hsvInitial = remember(title, initialHex) {
        val parsed = runCatching { AndroidColor.parseColor(initialHex) }.getOrDefault(AndroidColor.MAGENTA)
        FloatArray(3).also { AndroidColor.colorToHSV(parsed, it) }
    }
    var hue by remember(title, initialHex) { mutableFloatStateOf(hsvInitial[0]) }
    var saturation by remember(title, initialHex) { mutableFloatStateOf(hsvInitial[1]) }
    var brightness by remember(title, initialHex) { mutableFloatStateOf(hsvInitial[2]) }

    fun publishHsv() {
        val colorInt = AndroidColor.HSVToColor(floatArrayOf(hue, saturation, brightness))
        val updatedHex = String.format(Locale.US, "#%06X", 0xFFFFFF and colorInt)
        hex = updatedHex
        onHexChange(updatedHex)
    }

    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(34.dp).clip(RoundedCornerShape(7.dp)).background(hexToColor(hex)))
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall)
                    Text("HSV / HEX color", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.bodySmall)
                }
                OutlinedTextField(
                    value = hex,
                    onValueChange = { input ->
                        hex = input.take(9).uppercase(Locale.US)
                        val normalized = normalizeHex(hex)
                        if (normalized != null) {
                            hex = normalized
                            val hsv = FloatArray(3)
                            AndroidColor.colorToHSV(AndroidColor.parseColor(normalized), hsv)
                            hue = hsv[0]; saturation = hsv[1]; brightness = hsv[2]
                            onHexChange(normalized)
                        }
                    },
                    label = { Text("Hex") },
                    singleLine = true,
                    modifier = Modifier.weight(1.25f),
                )
            }
            Text("Hue ${hue.toInt()}°", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
            Slider(value = hue, onValueChange = { hue = it; publishHsv() }, valueRange = 0f..360f)
            Text("Saturation ${(saturation * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
            Slider(value = saturation, onValueChange = { saturation = it; publishHsv() }, valueRange = 0f..1f)
            Text("Brightness ${(brightness * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
            Slider(value = brightness, onValueChange = { brightness = it; publishHsv() }, valueRange = 0f..1f)
        }
    }
}

private fun styleLabel(style: GaugeStyle): String = when (style) {
    GaugeStyle.ANALOG_DIAL -> "Analog Dial"
    GaugeStyle.DIGITAL_NUMBER -> "Digital Number"
    GaugeStyle.PROGRESS_BAR -> "Progress Bar"
    GaugeStyle.SPARKLINE_GRAPH -> "Live Graph / Sparkline"
}
