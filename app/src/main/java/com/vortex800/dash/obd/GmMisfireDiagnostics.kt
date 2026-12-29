package com.vortex800.dash.obd

import java.time.Instant
import java.time.format.DateTimeFormatter

enum class EnhancedDataStatus { VALID, NO_DATA, UNSUPPORTED, ERROR, NOT_QUERIED }

data class EnhancedCounterReading(
    val label: String,
    val did: Int,
    val status: EnhancedDataStatus,
    val value: Int? = null,
    val rawResponse: String? = null,
    val error: String? = null,
    val timestampEpochMillis: Long = System.currentTimeMillis(),
)

data class GmMisfireReport(
    val overallStatus: EnhancedDataStatus,
    val total: EnhancedCounterReading,
    val cylinders: List<EnhancedCounterReading>,
    val timestampEpochMillis: Long = System.currentTimeMillis(),
) {
    fun displayText(): String = buildString {
        append("GM P01 enhanced misfire scan: ").append(overallStatus.name.replace('_', ' '))
        append("\nThis is a manual snapshot; count lifetime depends on the specific PCM DID and operating window.")
        append("\nTotal/current-window counter: ").append(render(total))
        cylinders.forEach {
            append("\n").append(it.label).append(": ").append(render(it))
            append(" · DID 0x").append(didHex(it.did))
            append(" · Raw: ").append(it.rawResponse?.takeIf(String::isNotBlank) ?: "No data")
        }
        append("\nTotal DID 0x").append(didHex(total.did)).append(" · Raw: ").append(total.rawResponse?.takeIf(String::isNotBlank) ?: "No data")
        append("\nMode 06: not decoded because a verified P01 test-ID mapping is not configured.")
        append("\nUpdated: ").append(DateTimeFormatter.ISO_INSTANT.format(Instant.ofEpochMilli(timestampEpochMillis)))
    }

    fun toCsvFields(): Map<String, String> = buildMap {
        put("gm_misfire_scan_status", overallStatus.name)
        put("gm_misfire_scan_last_update_iso", DateTimeFormatter.ISO_INSTANT.format(Instant.ofEpochMilli(timestampEpochMillis)))
        put("gm_total_current_window_status", total.status.name)
        put("gm_total_current_window_count", total.value?.takeIf { total.status == EnhancedDataStatus.VALID }?.toString() ?: "No data")
        put("gm_total_current_window_did", didHex(total.did))
        put("gm_total_current_window_raw", total.rawResponse.orEmpty().ifBlank { "No data" })
        cylinders.forEachIndexed { index, item ->
            val key = "gm_misfire_cylinder_${index + 1}"
            put("${key}_status", item.status.name)
            put("${key}_count", item.value?.takeIf { item.status == EnhancedDataStatus.VALID }?.toString() ?: "No data")
            put("${key}_did", didHex(item.did))
            put("${key}_raw", item.rawResponse.orEmpty().ifBlank { "No data" })
            put("${key}_error", item.error.orEmpty().ifBlank { "No data" })
        }
    }

    private fun render(item: EnhancedCounterReading): String = item.value?.toString()
        ?.takeIf { item.status == EnhancedDataStatus.VALID }
        ?: "${item.status.name.replace('_', ' ')}${item.error?.let { " ($it)" }.orEmpty()}"

    companion object {
        fun didHex(did: Int) = did.toString(16).uppercase().padStart(4, '0')
    }
}
