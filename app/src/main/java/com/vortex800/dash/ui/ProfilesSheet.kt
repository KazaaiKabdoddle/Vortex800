package com.vortex800.dash.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vortex800.dash.model.DashboardProfile
import com.vortex800.dash.model.DashboardProfileCollection
import com.vortex800.dash.model.DashboardThemePreset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProfilesSheet(
    collection: DashboardProfileCollection,
    activeProfile: DashboardProfile,
    onDismiss: () -> Unit,
    onSelectProfile: (DashboardProfile) -> Unit,
    onCreateProfile: (String) -> Unit,
    onSelectTheme: (DashboardThemePreset) -> Unit,
    onGlobalColorChange: (accent: String?, background: String?, text: String?) -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit,
) {
    var newProfileName by remember { mutableStateOf("") }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("PROFILES & THEMES", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
            Text("Save multiple layouts locally. Sensor values are not included in profile files.", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.bodySmall)

            Text("SAVED DASHBOARD PROFILES", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            collection.profiles.forEach { profile ->
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (profile.id == activeProfile.id) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant,
                    ),
                ) {
                    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 6.dp, top = 7.dp, bottom = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(profile.name, fontWeight = FontWeight.SemiBold)
                            Text(profile.themePreset.displayName, color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.bodySmall)
                        }
                        if (profile.id == activeProfile.id) {
                            Text("ACTIVE", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        } else {
                            TextButton(onClick = { onSelectProfile(profile); onDismiss() }) { Text("Load") }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = newProfileName,
                    onValueChange = { newProfileName = it.take(48) },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    label = { Text("New profile name") },
                )
                Button(onClick = {
                    val cleaned = newProfileName.trim()
                    if (cleaned.isNotEmpty()) { onCreateProfile(cleaned); newProfileName = "" }
                }, enabled = newProfileName.trim().isNotEmpty()) { Text("Save copy") }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text("GLOBAL THEME PRESETS", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            DashboardThemePreset.values().forEach { preset ->
                val selected = activeProfile.themePreset == preset
                Card(colors = CardDefaults.cardColors(containerColor = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant)) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Card(
                            modifier = Modifier.weight(0.12f),
                            colors = CardDefaults.cardColors(containerColor = hexToColor(preset.defaultAccentColorHex)),
                        ) { Spacer(Modifier.height(24.dp)) }
                        Column(Modifier.weight(1f)) {
                            Text(preset.displayName, fontWeight = FontWeight.SemiBold)
                            Text("${preset.defaultAccentColorHex} · ${preset.defaultBackgroundColorHex}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                        }
                        if (selected) Text("ACTIVE", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        else TextButton(onClick = { onSelectTheme(preset) }) { Text("Apply") }
                    }
                }
            }
            if (activeProfile.themePreset == DashboardThemePreset.CUSTOM) {
                Text("CUSTOM GLOBAL COLORS", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                ColorHexEditor("Global accent", activeProfile.globalAccentColorHex) { onGlobalColorChange(it, null, null) }
                ColorHexEditor("Global background", activeProfile.globalBackgroundColorHex) { onGlobalColorChange(null, it, null) }
                ColorHexEditor("Global text", activeProfile.globalTextColorHex) { onGlobalColorChange(null, null, it) }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text("JSON BACKUP", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text("Export the active layout to a .json file or import a compatible Vortex800 profile. Importing creates a new saved profile.", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.bodySmall)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { onExport(); onDismiss() }, modifier = Modifier.weight(1f)) { Text("Export JSON") }
                Button(onClick = { onImport(); onDismiss() }, modifier = Modifier.weight(1f)) { Text("Import JSON") }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
