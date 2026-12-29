package com.vortex800.dash.obd

import java.time.Instant
import java.time.format.DateTimeFormatter

/** Standard emissions-related DTC services; these are separate queries and must not be merged. */
enum class DtcCategory(val requestService: String, val positiveService: String, val displayName: String) {
    STORED("03", "43", "Stored / confirmed (Mode 03)"),
    PENDING("07", "47", "Pending (Mode 07)"),
    PERMANENT("0A", "4A", "Permanent (Mode 0A)"),
}

enum class DtcQueryStatus { SUCCESS, NO_DATA, UNSUPPORTED, ERROR, NOT_QUERIED }

data class DiagnosticTroubleCode(val code: String, val description: String)

data class DtcQueryResult(
    val category: DtcCategory,
    val status: DtcQueryStatus,
    val codes: List<DiagnosticTroubleCode> = emptyList(),
    val rawResponse: String? = null,
    val error: String? = null,
    val timestampEpochMillis: Long = System.currentTimeMillis(),
) {
    fun displayText(): String = buildString {
        append(category.displayName).append(": ").append(status.name.replace('_', ' '))
        if (!error.isNullOrBlank()) append("\nError: ").append(error)
        if (codes.isNotEmpty()) codes.forEach { append("\n").append(it.code).append(" — ").append(it.description) }
        else if (status == DtcQueryStatus.SUCCESS) append("\nNo DTCs reported by this positive PCM response.")
        else if (status == DtcQueryStatus.NO_DATA) append("\nNo positive response; this is not proof that the DTC list is empty.")
        if (!rawResponse.isNullOrBlank()) append("\nRaw: ").append(rawResponse.trim().take(500))
        append("\nUpdated: ").append(DateTimeFormatter.ISO_INSTANT.format(Instant.ofEpochMilli(timestampEpochMillis)))
    }

    fun toCsvFields(prefix: String): Map<String, String> = mapOf(
        "${prefix}_status" to status.name,
        "${prefix}_codes" to if (codes.isEmpty()) "No data" else codes.joinToString("; ") { "${it.code}: ${it.description}" },
        "${prefix}_raw_response" to rawResponse.orEmpty().ifBlank { "No data" },
        "${prefix}_error" to error.orEmpty().ifBlank { "No data" },
        "${prefix}_last_update_iso" to DateTimeFormatter.ISO_INSTANT.format(Instant.ofEpochMilli(timestampEpochMillis)),
    )
}

/**
 * Parses one positive OBD DTC-service response. It will never turn NO DATA, a timeout string,
 * malformed/truncated bytes, or a negative response into a successful empty list.
 */
object DtcResponseParser {
    fun parse(category: DtcCategory, rawResponse: String, nowEpochMillis: Long = System.currentTimeMillis()): DtcQueryResult {
        val raw = rawResponse.trim()
        if (raw.isBlank()) return result(category, DtcQueryStatus.ERROR, raw, "Adapter returned an empty response.", nowEpochMillis)
        val upper = raw.uppercase()
        val request = category.requestService
        val compactLines = raw.replace('>', '\n').split(Regex("[\\r\\n]+"))
            .map { it.trim().replace(Regex("\\s+"), "").uppercase() }
            .filter { it.isNotBlank() && it != request && it != "AT" }
        val hasNoDataOrTransportError = Regex("(?:^|[\\r\\n])\\s*(?:NO\\s*DATA|NODATA|STOPPED|UNABLE\\s*TO\\s*CONNECT|CAN\\s*ERROR)(?:\\s|$)").containsMatchIn(upper)
        if (hasNoDataOrTransportError) {
            val hasPositiveOrNegativeDtcFrame = compactLines.any { line ->
                line.any { it !in '0'..'9' && it !in 'A'..'F' }.not() &&
                    listOf(0, 6).any { offset ->
                        line.regionMatches(offset, category.positiveService, 0, 2, ignoreCase = true) ||
                            line.regionMatches(offset, "7F$request", 0, 4, ignoreCase = true)
                    }
            }
            val status = if (hasPositiveOrNegativeDtcFrame) DtcQueryStatus.ERROR else DtcQueryStatus.NO_DATA
            val error = if (status == DtcQueryStatus.ERROR) {
                "Response mixed a DTC frame with a NO DATA/transport-error line."
            } else "Adapter did not provide a positive DTC response."
            return result(category, status, raw, error, nowEpochMillis)
        }

        // A negative response may be unheadered or follow the three-byte VPW response address.
        // Only inspect legal frame starts so bytes inside a DTC payload cannot masquerade as NRCs.
        val negative = compactLines.firstNotNullOfOrNull { line ->
            if (line.any { it !in '0'..'9' && it !in 'A'..'F' }) return@firstNotNullOfOrNull null
            val offset = listOf(0, 6).firstOrNull { start ->
                line.length >= start + 6 && line.regionMatches(start, "7F$request", 0, 4, ignoreCase = true)
            } ?: return@firstNotNullOfOrNull null
            val nrc = line.substring(offset + 4, offset + 6)
            offset to nrc
        }
        if (negative != null) {
            val nrc = negative.second.toIntOrNull(16) ?: 0
            val status = if (nrc in setOf(0x11, 0x12, 0x31)) DtcQueryStatus.UNSUPPORTED else DtcQueryStatus.ERROR
            return result(category, status, raw, "Negative response 7F$request${negative.second}; NRC=0x${negative.second}.", nowEpochMillis)
        }
        val parsedCodes = linkedMapOf<String, DiagnosticTroubleCode>()
        var positiveFrameCount = 0
        for (line in compactLines) {
            if (line.any { it !in '0'..'9' && it !in 'A'..'F' }) continue
            val marker = category.positiveService
            val responseServiceAt = listOf(0, 6).firstOrNull { offset ->
                line.length >= offset + 2 && Regex("4[37A]").matches(line.substring(offset, offset + 2))
            }
            val actualService = responseServiceAt?.let { line.substring(it, it + 2) }
            if (actualService != null && actualService != marker) {
                return result(category, DtcQueryStatus.ERROR, raw, "Response contained DTC service $actualService instead of requested service ${category.positiveService}.", nowEpochMillis)
            }
            val at = line.indexOf(marker)
            if (at < 0) continue
            if (line.indexOf(marker, at + marker.length) >= 0) {
                return result(category, DtcQueryStatus.ERROR, raw, "Multiple ambiguous service markers in one response line.", nowEpochMillis)
            }
            // ELM with headers enabled may show a three-byte VPW address header (6 hex chars).
            // Unheaded ELM data starts at index 0; other offsets are not guessed.
            if (at !in setOf(0, 6)) continue
            val payload = line.substring(at + marker.length)
            if (payload.length % 4 != 0) {
                return result(category, DtcQueryStatus.ERROR, raw, "Truncated DTC payload: expected complete two-byte code pairs.", nowEpochMillis)
            }
            if (payload.isEmpty()) {
                positiveFrameCount++
                continue
            }
            val bytes = payload.chunked(2).mapNotNull { it.toIntOrNull(16) }
            if (bytes.size * 2 != payload.length) {
                return result(category, DtcQueryStatus.ERROR, raw, "Malformed hexadecimal DTC payload.", nowEpochMillis)
            }
            if (bytes.size % 2 != 0) return result(category, DtcQueryStatus.ERROR, raw, "Odd number of DTC data bytes.", nowEpochMillis)
            positiveFrameCount++
            bytes.chunked(2).forEach { pair ->
                val a = pair[0]
                val b = pair[1]
                if (a == 0 && b == 0) return@forEach // standard zero padding is not a DTC
                val code = decodeTwoByteDtc(a, b)
                parsedCodes.putIfAbsent(code, DiagnosticTroubleCode(code, describe(code)))
            }
        }
        if (positiveFrameCount == 0) {
            return result(category, DtcQueryStatus.ERROR, raw, "No valid positive response for service ${category.positiveService} was found.", nowEpochMillis)
        }
        return DtcQueryResult(category, DtcQueryStatus.SUCCESS, parsedCodes.values.toList(), raw, null, nowEpochMillis)
    }

    fun decodeTwoByteDtc(first: Int, second: Int): String {
        require(first in 0..255 && second in 0..255)
        val system = arrayOf('P', 'C', 'B', 'U')[(first shr 6) and 0x03]
        val digit1 = (first shr 4) and 0x03
        val digit2 = first and 0x0F
        val digit3 = (second shr 4) and 0x0F
        val digit4 = second and 0x0F
        return "$system$digit1${digit2.toString(16).uppercase()}${digit3.toString(16).uppercase()}${digit4.toString(16).uppercase()}"
    }

    fun describe(code: String): String = when (code.uppercase()) {
        "P0300" -> "Random/Multiple Cylinder Misfire Detected"
        "P0301" -> "Cylinder 1 Misfire Detected"
        "P0302" -> "Cylinder 2 Misfire Detected"
        "P0303" -> "Cylinder 3 Misfire Detected"
        "P0304" -> "Cylinder 4 Misfire Detected"
        "P0305" -> "Cylinder 5 Misfire Detected"
        "P0306" -> "Cylinder 6 Misfire Detected"
        "P0307" -> "Cylinder 7 Misfire Detected"
        "P0308" -> "Cylinder 8 Misfire Detected"
        else -> "Description unavailable in the built-in lookup; raw DTC retained."
    }

    private fun result(category: DtcCategory, status: DtcQueryStatus, raw: String, error: String?, timestamp: Long) =
        DtcQueryResult(category, status, emptyList(), raw, error, timestamp)
}
