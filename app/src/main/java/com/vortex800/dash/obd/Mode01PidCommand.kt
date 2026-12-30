package com.vortex800.dash.obd

import com.github.eltonvs.obd.command.ObdCommand
import com.github.eltonvs.obd.command.ObdRawResponse
import com.vortex800.dash.model.PidType

/** Generic standard Mode 01 command, allowing the repository to cover every Phase 1 PID. */
internal class Mode01PidCommand(private val type: PidType) : ObdCommand() {
    private val pidHex = requireNotNull(type.mode01Pid) { "${type.name} is not a Mode 01 PID" }
        .toString(16).uppercase().padStart(2, '0')

    override val tag: String = "MODE_01_${type.name}"
    override val name: String = type.displayName
    override val mode: String = "01"
    override val pid: String = pidHex
    override val defaultUnit: String = type.unit
    override val handler: (ObdRawResponse) -> String = { response ->
        // Keep line boundaries and frame boundaries: processedValue is a convenience only and can
        // compact multiple protocol frames into a misleading hex substring.
        // Do not retry against processedValue: upstream normalization can discard frame boundaries
        // or header context, turning a malformed/mixed reply into an apparently valid number.
        val decoded = Mode01ValueDecoder.decode(type, response.value)
            ?: throw IllegalArgumentException(
                "Invalid or incomplete Mode 01 PID 0x$pidHex response; raw response [${response.value}]",
            )
        decoded.toString()
    }
}

/**
 * Library-compatible representation retained for tests/tools. The library's base ObdCommand
 * exposes skipDigitCheck specifically for ASCII AT replies; without it, a decimal point and the
 * trailing V in an ATRV reply fail the library's hexadecimal-response guard.
 *
 * The live repository deliberately does not send this command through ObdDeviceConnection because
 * kotlin-obd-api 1.4.1 builds rawCommand as "<mode> <pid>" ("AT RV"). It writes the exact
 * adapter command "ATRV\r" to the already-open transport instead, bypassing hex normalization.
 */
internal class ElmAdapterVoltageCommand : ObdCommand() {
    override val tag: String = "AT_ADAPTER_VOLTAGE"
    override val name: String = "Adapter Supply Voltage"
    override val mode: String = "AT"
    override val pid: String = "RV"
    override val defaultUnit: String = "V"
    override val skipDigitCheck: Boolean = true
    override val handler: (ObdRawResponse) -> String = { response ->
        val voltage = ElmAdapterVoltageDecoder.decode(response.value)
            ?: throw IllegalArgumentException("ELM adapter did not return a valid ATRV voltage: [${response.value}]")
        voltage.toString()
    }
}

/** Parses ASCII ELM replies without converting the raw decimal voltage text to hexadecimal. */
internal object ElmAdapterVoltageDecoder {
    private val adapterCommandPattern = Regex("""^AT\s*RV$""", RegexOption.IGNORE_CASE)
    private val explicitVoltagePattern = Regex(
        """^(\d{1,2}(?:\.\d{1,3})?)\s*V$""",
        RegexOption.IGNORE_CASE,
    )
    private val bareVoltagePattern = Regex("""^(\d{1,2}(?:\.\d{1,3})?)$""")
    private val errorPattern = Regex(
        """^(?:NO\s*DATA|NODATA|UNABLE\s*TO\s*CONNECT|ERROR|STOPPED|BUS\s*BUSY|BUFFER\s*FULL|\?)$""",
        RegexOption.IGNORE_CASE,
    )

    /**
     * Accepts a value on any response line, including `14.5V`, `14.5 V`, bare `14.5`, and
     * multiline echo forms such as `ATRV\r14.5V\r>`. Echo/prompt/error lines are ignored.
     */
    fun decode(response: String): Double? {
        if (response.isBlank()) return null
        val lines = response
            .replace('>', '\n')
            .split(Regex("[\\r\\n]+"))

        for (rawLine in lines.asReversed()) {
            val line = rawLine.trim()
            if (line.isEmpty() || adapterCommandPattern.matches(line) || errorPattern.matches(line)) continue

            val match = explicitVoltagePattern.matchEntire(line)
                ?: bareVoltagePattern.matchEntire(line)
                ?: continue
            val voltage = match.groupValues[1].toDoubleOrNull() ?: continue
            if (voltage.isFinite() && voltage in MIN_VALID_VOLTAGE..MAX_VALID_VOLTAGE) return voltage
        }
        return null
    }

    private const val MIN_VALID_VOLTAGE = 5.0
    private const val MAX_VALID_VOLTAGE = 20.0
}

/**
 * Strict SAE Mode 01 parser. It keeps lines separate, requires an exact response PID and payload
 * length, rejects ambiguous/multiple frames, and never turns missing bytes into zero. The ELM strips protocol checksums; extra bytes are rejected rather than silently ignored.
 */
internal object Mode01ValueDecoder {
    private val statusPattern = Regex(
        """^(?:NO\s*DATA|NODATA|UNABLE\s*TO\s*CONNECT|ERROR|STOPPED|BUS\s*BUSY|BUFFER\s*FULL|CAN\s*ERROR|)?$""",
        RegexOption.IGNORE_CASE,
    )

    fun decode(type: PidType, response: String): Double? {
        val pid = type.mode01Pid ?: return null
        if (response.isBlank()) return null
        val pidHex = pid.toString(16).uppercase().padStart(2, '0')
        val byteCount = when (type) {
            PidType.RPM, PidType.MAF, PidType.VOLTAGE, PidType.FUEL_CONSUMPTION_RATE,
            PidType.O2_VOLTAGE_B1S1, PidType.O2_VOLTAGE_B2S1 -> 2
            else -> 1
        }
        val validFrames = mutableListOf<List<Int>>()
        val lines = response.replace('>', '\n').split(Regex("[\\r\\n]+"))
        for (raw in lines) {
            val line = raw.trim().removePrefix("\u0000").trim()
            if (line.isEmpty() || line.equals(">", true)) continue
            val normalizedLine = line.replace(Regex("\\s+"), "")
            if (normalizedLine.equals("NODATA", true) || normalizedLine.contains("UNABLETOCONNECT", true) ||
                normalizedLine == "ERROR" || normalizedLine == "STOPPED" || normalizedLine.startsWith("7F01", true)
            ) return null
            if (statusPattern.matches(line)) continue
            // Strip only known adapter echo text; do not merge other lines into one measurement.
            if (normalizedLine.equals("01$pidHex", true) || normalizedLine.equals("ATSP2", true)) continue
            val compact = normalizedLine.uppercase()
            if (compact.any { it !in '0'..'9' && it !in 'A'..'F' }) continue
            val marker = "41$pidHex"
            val markerAt = compact.indexOf(marker)
            val responseStart = listOf(0, 6).firstOrNull { offset ->
                compact.length >= offset + 4 && compact.substring(offset, offset + 2) == "41"
            }
            val positivePidAtStart = responseStart?.let { compact.substring(it, it + 4) }
            if (positivePidAtStart != null && positivePidAtStart != marker) return null
            if (markerAt >= 0) {
                if (compact.indexOf(marker, markerAt + marker.length) >= 0) return null
                val prefixLength = markerAt
                // With headers shown, accept the known three-byte VPW address (6 hex chars).
                // Unheaded ELM payloads start directly with the positive service/PID marker.
                if (prefixLength !in setOf(0, 6)) continue
                val start = markerAt + marker.length
                val expectedHex = byteCount * 2
                val remainder = compact.length - start
                // The ELM interface removes protocol checksums. Any trailing byte here is therefore
                // extra data, not a checksum that can safely be ignored.
                if (remainder != expectedHex) continue
                val payload = compact.substring(start, start + expectedHex)
                val bytes = payload.chunked(2).map { it.toIntOrNull(16) ?: return null }
                validFrames += bytes
            } else if (type == PidType.VOLTAGE && compact.length == byteCount * 2) {
                // Legacy response layer may expose voltage payload-only. Keep this narrow exception
                // for voltage fallback; ordinary PIDs require service and PID association.
                val bytes = compact.chunked(2).map { it.toIntOrNull(16) ?: return null }
                validFrames += bytes
            }
        }
        if (validFrames.size != 1) return null
        val a = validFrames.single()[0]
        val b = validFrames.single().getOrElse(1) { 0 }
        val result = when (type) {
            PidType.ENGINE_LOAD -> a * 100.0 / 255.0
            PidType.COOLANT_TEMP, PidType.INTAKE_AIR_TEMP, PidType.AMBIENT_AIR_TEMP, PidType.ENGINE_OIL_TEMP -> a - 40.0
            PidType.SHORT_TERM_FUEL_TRIM,
            PidType.SHORT_TERM_FUEL_TRIM_BANK_2,
            PidType.LONG_TERM_FUEL_TRIM,
            PidType.LONG_TERM_FUEL_TRIM_BANK_2 -> (a - 128.0) * 100.0 / 128.0
            PidType.FUEL_PRESSURE -> a * 3.0
            PidType.MAP, PidType.BAROMETRIC_PRESSURE -> a.toDouble()
            PidType.RPM -> (a * 256.0 + b) / 4.0
            PidType.SPEED -> a.toDouble()
            PidType.TIMING_ADVANCE -> a / 2.0 - 64.0
            PidType.MAF -> (a * 256.0 + b) / 100.0
            PidType.THROTTLE_POSITION, PidType.FUEL_LEVEL -> a * 100.0 / 255.0
            PidType.COMMANDED_EGR -> a * 100.0 / 255.0
            PidType.EGR_ERROR -> (a - 128.0) * 100.0 / 128.0
            PidType.O2_VOLTAGE_B1S1, PidType.O2_VOLTAGE_B2S1 -> a / 200.0
            PidType.VOLTAGE -> (a * 256.0 + b) / 1000.0
            PidType.FUEL_CONSUMPTION_RATE -> (a * 256.0 + b) / 20.0
            PidType.TRANS_FLUID_TEMP, PidType.ENGINE_OIL_PRESSURE,
            PidType.KNOCK_RETARD, PidType.TOTAL_MISFIRES -> return null
        }
        return result.takeIf { it.isFinite() }
    }
}
