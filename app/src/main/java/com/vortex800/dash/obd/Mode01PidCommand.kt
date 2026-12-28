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
        val decoded = Mode01ValueDecoder.decode(type, response.processedValue)
            ?: throw IllegalArgumentException(
                "Response did not contain a valid Mode 01 PID 0x$pidHex payload; raw response [${response.value}]",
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
            ?: ElmAdapterVoltageDecoder.decode(response.processedValue)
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

/** SAE standard Mode 01 formula decoder used for real replies only; it never creates fallback values. */
internal object Mode01ValueDecoder {
    fun decode(type: PidType, response: String): Double? {
        val compact = response.filter { it.isLetterOrDigit() }.uppercase()
        // A Mode 01 negative response (for example `7F 01 12`) is not sensor payload.
        if (compact.contains("7F01") || compact == "NODATA" || compact.contains("UNABLETOCONNECT")) return null
        val mode01Pid = type.mode01Pid ?: return null
        val pidHex = mode01Pid.toString(16).uppercase().padStart(2, '0')
        val markerIndex = compact.indexOf("41$pidHex")
        val payloadStart = if (markerIndex >= 0) {
            markerIndex + 4
        } else if (type == PidType.VOLTAGE && compact.length == 4 && compact.all { it in '0'..'9' || it in 'A'..'F' }) {
            // Some response adapters expose only the two-byte data payload; negative replies were
            // rejected above before this narrow payload-only form is accepted.
            0
        } else {
            return null
        }
        val byteCount = when (type) {
            PidType.RPM, PidType.MAF, PidType.VOLTAGE, PidType.FUEL_CONSUMPTION_RATE -> 2
            else -> 1
        }
        val end = payloadStart + byteCount * 2
        if (end > compact.length) return null
        val bytes = runCatching {
            (0 until byteCount).map { i -> compact.substring(payloadStart + i * 2, payloadStart + i * 2 + 2).toInt(16) }
        }.getOrNull() ?: return null
        val a = bytes[0]
        val b = bytes.getOrElse(1) { 0 }

        return when (type) {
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
            PidType.VOLTAGE -> (a * 256.0 + b) / 1000.0
            PidType.FUEL_CONSUMPTION_RATE -> (a * 256.0 + b) / 20.0
            PidType.TRANS_FLUID_TEMP, PidType.ENGINE_OIL_PRESSURE,
            PidType.KNOCK_RETARD, PidType.TOTAL_MISFIRES -> return null
        }
    }
}
