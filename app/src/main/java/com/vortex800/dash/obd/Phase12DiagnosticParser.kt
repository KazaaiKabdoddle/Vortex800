package com.vortex800.dash.obd

/** Decoded standard OBD-II Mode 02 freeze-frame, Mode 01 readiness, and Mode 09 VIN data. */
data class FreezeFrameValue(
    val pid: Int,
    val label: String,
    val value: String,
    val rawResponse: String,
    val valid: Boolean,
)

data class ReadinessMonitor(val name: String, val supported: Boolean, val complete: Boolean?)
data class ReadinessStatus(val milOn: Boolean, val storedDtcCount: Int, val monitors: List<ReadinessMonitor>, val rawResponse: String)

object Phase12DiagnosticParser {
    val freezeFramePids: List<Pair<Int, String>> = listOf(
        0x02 to "Freeze DTC", 0x04 to "Engine Load", 0x05 to "Coolant Temperature",
        0x06 to "Short-Term Fuel Trim B1", 0x07 to "Long-Term Fuel Trim B1",
        0x08 to "Short-Term Fuel Trim B2", 0x09 to "Long-Term Fuel Trim B2",
        0x0B to "MAP", 0x0C to "RPM", 0x0D to "Speed",
    )

    fun parseFreezeFrame(pid: Int, raw: String): FreezeFrameValue {
        val label = freezeFramePids.firstOrNull { it.first == pid }?.second ?: "PID ${pid.toString(16).uppercase()}"
        val bytes = responsePayload(raw, 0x42, pid, expectedDataBytes = if (pid == 0x02 || pid == 0x0C) 2 else 1, skipBytesAfterPid = 1)
        if (bytes == null) return FreezeFrameValue(pid, label, "No data", raw, false)
        val value = when (pid) {
            0x02 -> DtcResponseParser.decodeTwoByteDtc(bytes[0], bytes[1])
            0x04 -> "${formatValue(bytes[0] * 100.0 / 255.0)} %"
            0x05 -> "${bytes[0] - 40} °C"
            0x06, 0x07, 0x08, 0x09 -> "${formatValue((bytes[0] - 128.0) * 100.0 / 128.0)} %"
            0x0B -> "${bytes[0]} kPa"
            0x0C -> "${((bytes[0] * 256 + bytes[1]) / 4.0).let(::formatValue)} rpm"
            0x0D -> "${bytes[0]} km/h"
            else -> "${bytes.joinToString(" ") { it.toString(16).uppercase().padStart(2, '0') }}"
        }
        return FreezeFrameValue(pid, label, value, raw, true)
    }

    fun parseReadiness(raw: String): ReadinessStatus? {
        val bytes = responsePayload(raw, 0x41, 0x01, expectedDataBytes = 4) ?: return null
        val a = bytes[0]; val b = bytes[1]; val c = bytes[2]; val d = bytes[3]
        fun monitor(name: String, supported: Boolean, incomplete: Boolean): ReadinessMonitor =
            ReadinessMonitor(name, supported, if (supported) !incomplete else null)
        val monitors = listOf(
            monitor("Misfire", c and 0x40 != 0, b and 0x40 != 0),
            monitor("Fuel System", c and 0x20 != 0, b and 0x20 != 0),
            monitor("Components", c and 0x10 != 0, b and 0x10 != 0),
            monitor("Catalyst", c and 0x04 != 0, b and 0x04 != 0),
            monitor("EVAP", c and 0x01 != 0, b and 0x01 != 0),
            monitor("O2 Sensor", d and 0x40 != 0, d and 0x40 != 0 && b and 0x08 != 0),
            monitor("EGR", d and 0x10 != 0, d and 0x10 != 0 && b and 0x80 != 0),
        )
        return ReadinessStatus(a and 0x80 != 0, a and 0x7F, monitors, raw)
    }

    /** Accepts ELM's multi-line/multi-frame Mode 09 response, retaining only printable VIN bytes. */
    fun parseVin(raw: String): String? {
        if (raw.contains("NO DATA", ignoreCase = true)) return null
        val lines = raw.replace('>', '\n').lines()
        val collected = mutableListOf<Int>()
        for (line in lines) {
            val hex = line.replace(Regex("(?i)(?:\\b(?:0:|1:|2:|3:|4:|5:|6:|7:|8:|9:)\\s*)"), " ")
                .replace(Regex("[^0-9A-Fa-f]"), "")
            if (hex.length < 6 || hex.length % 2 != 0) continue
            val bytes = hex.chunked(2).mapNotNull { it.toIntOrNull(16) }
            val marker = bytes.indices.firstOrNull { i -> i + 2 < bytes.size && bytes[i] == 0x49 && bytes[i + 1] == 0x02 }
            if (marker != null) {
                var start = marker + 2
                // ELM's Mode 09 response commonly includes a record/frame counter byte (01).
                if (start < bytes.size && bytes[start] == 0x01) start++
                collected += bytes.drop(start).filter { it in 0x20..0x7E }
            } else if (collected.isNotEmpty()) {
                // With headers enabled, remove the three-byte VPW response header and ISO-TP sequence byte.
                var start = if (bytes.size >= 4 && bytes[0] in setOf(0x48, 0x68) && bytes[2] in setOf(0x10, 0xF1)) 3 else 0
                if (start < bytes.size && bytes[start] in 0x21..0x2F) start++
                collected += bytes.drop(start).filter { it in 0x20..0x7E }
            }
        }
        val vin = collected.map { it.toChar() }.joinToString("").filter { it.isLetterOrDigit() }
        return vin.takeIf { it.length == 17 && it.all { ch -> ch in 'A'..'Z' || ch in '0'..'9' } }
    }

    private fun responsePayload(raw: String, service: Int, pid: Int, expectedDataBytes: Int, skipBytesAfterPid: Int = 0): List<Int>? {
        if (raw.isBlank() || Regex("NO\\s*DATA|STOPPED|UNABLE TO CONNECT", RegexOption.IGNORE_CASE).containsMatchIn(raw)) return null
        val hexLines = raw.replace('>', '\n').lines().map { line ->
            line.replace(Regex("(?i)\\b[0-9A-F]{2}:[0-9A-F]{2}\\b"), " ")
                .replace(Regex("[^0-9A-Fa-f]"), "")
        }
        val matches = mutableListOf<List<Int>>()
        for (line in hexLines) {
            if (line.length < (expectedDataBytes + 2 + skipBytesAfterPid) * 2 || line.length % 2 != 0) continue
            val bytes = line.chunked(2).mapNotNull { it.toIntOrNull(16) }
            for (i in 0..bytes.size - expectedDataBytes - 2 - skipBytesAfterPid) {
                if (bytes[i] == service && bytes[i + 1] == pid) {
                    matches += bytes.drop(i + 2 + skipBytesAfterPid).take(expectedDataBytes)
                    break
                }
            }
        }
        if (matches.size != 1 || matches.single().size != expectedDataBytes) return null
        return matches.single()
    }

    fun formatValue(value: Double): String = java.math.BigDecimal.valueOf(value).setScale(2, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
}
