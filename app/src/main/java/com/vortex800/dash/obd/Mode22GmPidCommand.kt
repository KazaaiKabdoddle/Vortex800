package com.vortex800.dash.obd

import com.github.eltonvs.obd.command.ObdCommand
import com.github.eltonvs.obd.command.ObdRawResponse
import com.vortex800.dash.model.PidType
import java.util.Locale

/** Known GM enhanced DIDs used by the pre-2005 P01 / SAE J1850 VPW profile. */
internal object GmMode22Dids {
    const val IGNITION_1_VOLTAGE = 0x1141
    const val TOTAL_MISFIRES = 0x1200
    const val ENGINE_OIL_PRESSURE_VPW = 0x115C
    const val ENGINE_OIL_PRESSURE_CAN = 0x1470
    const val TRANS_FLUID_TEMP_VPW = 0x1940
    const val TRANS_FLUID_TEMP_ALTERNATE = 0x11BD
    const val KNOCK_RETARD_VPW = 0x11A6
    const val KNOCK_RETARD_ALTERNATE = 0x125D

    val currentMisfireCylinderDids = listOf(
        0x1205, 0x1206, 0x1207, 0x1208,
        0x11EA, 0x11EB, 0x11EC, 0x11ED,
    )

    // Retain the previous total-misfire DIDs as decoder-compatible responses for older profiles.
    private val legacyTotalMisfireDids = setOf(0x1206, 0x11EA)

    fun candidatesFor(type: PidType): List<Int> = when (type) {
        PidType.VOLTAGE -> listOf(IGNITION_1_VOLTAGE)
        PidType.TOTAL_MISFIRES -> listOf(TOTAL_MISFIRES)
        PidType.ENGINE_OIL_PRESSURE -> listOf(ENGINE_OIL_PRESSURE_VPW, ENGINE_OIL_PRESSURE_CAN)
        PidType.TRANS_FLUID_TEMP -> listOf(TRANS_FLUID_TEMP_VPW, TRANS_FLUID_TEMP_ALTERNATE)
        PidType.KNOCK_RETARD -> listOf(KNOCK_RETARD_VPW, KNOCK_RETARD_ALTERNATE)
        else -> type.mode22Dids
    }

    fun isLegacyTotalMisfireDid(dataIdentifier: Int): Boolean = dataIdentifier in legacyTotalMisfireDids

    fun allows(type: PidType, dataIdentifier: Int): Boolean = when (type) {
        PidType.VOLTAGE -> dataIdentifier == IGNITION_1_VOLTAGE
        PidType.TOTAL_MISFIRES -> dataIdentifier == TOTAL_MISFIRES ||
            dataIdentifier in currentMisfireCylinderDids || dataIdentifier in legacyTotalMisfireDids
        else -> dataIdentifier in candidatesFor(type)
    }
}

/**
 * Custom GM Mode 22 query. Instances run through ObdRepository's serialized command queue and
 * 50 ms cooldown; this class never opens a transport itself.
 */
class Mode22GmPidCommand(
    private val type: PidType,
    private val dataIdentifier: Int = GmMode22Dids.candidatesFor(type).firstOrNull()
        ?: throw IllegalArgumentException("${type.name} has no Mode 22 data identifier"),
) : ObdCommand() {
    init {
        require(type.isMode22 || type == PidType.VOLTAGE) { "${type.name} is not a GM Mode 22 PID" }
        require(GmMode22Dids.allows(type, dataIdentifier)) {
            "DID ${dataIdentifier.toString(16)} is not configured for ${type.name}"
        }
        require(dataIdentifier in 0x0000..0xFFFF)
    }

    private val didHex: String = dataIdentifier.toString(16).uppercase(Locale.US).padStart(4, '0')

    override val tag: String = "MODE_22_GM_${type.name}_${didHex}"
    override val name: String = type.displayName
    override val mode: String = "22"
    override val pid: String = didHex
    override val defaultUnit: String = type.unit
    override val handler: (ObdRawResponse) -> String = { response ->
        // Prefer the normalized value; retry raw ASCII/hex text if a response layer drops its prefix.
        val decoded = Mode22ValueDecoder.decode(type, dataIdentifier, response.processedValue)
            ?: Mode22ValueDecoder.decode(type, dataIdentifier, response.value)
            ?: throw IllegalArgumentException(
                "Response did not contain a valid Mode 22 DID 0x$didHex payload for ${type.name}; " +
                    "raw response [${response.value}]",
            )
        decoded.toString()
    }
}

/** Formula decoder for GM Mode 22 responses, including optional ELM/PCM header bytes. */
internal object Mode22ValueDecoder {
    fun decode(type: PidType, dataIdentifier: Int, response: String): Double? {
        if (!GmMode22Dids.allows(type, dataIdentifier)) return null
        val didHex = dataIdentifier.toString(16).uppercase(Locale.US).padStart(4, '0')
        val compact = response.filter { it.isLetterOrDigit() }.uppercase(Locale.US)
        if (compact.contains("7F22") || compact == "NODATA" || compact.contains("UNABLETOCONNECT")) return null

        // Positive response: 62 + DID + data. Search the complete marker so ECU/length headers
        // and echoed request text cannot shift the payload offset.
        val marker = "62$didHex"
        val markerAt = compact.indexOf(marker)
        val payload = if (markerAt >= 0) {
            compact.substring(markerAt + marker.length)
        } else {
            // Some adapters expose payload-only data after removing the 62 + DID prefix.
            val expectedLengths = if (type == PidType.TOTAL_MISFIRES) setOf(2, 4) else setOf(2)
            if (compact.length !in expectedLengths || compact.any { it !in '0'..'9' && it !in 'A'..'F' }) {
                return null
            }
            compact
        }
        if (payload.length < 2 || payload[0] !in '0'..'9' && payload[0] !in 'A'..'F' ||
            payload[1] !in '0'..'9' && payload[1] !in 'A'..'F'
        ) return null
        val firstByte = payload.substring(0, 2).toIntOrNull(16) ?: return null

        return when (type) {
            PidType.VOLTAGE -> firstByte / 10.0
            PidType.TRANS_FLUID_TEMP -> if (dataIdentifier == GmMode22Dids.TRANS_FLUID_TEMP_VPW) {
                firstByte - 40.0
            } else {
                ((firstByte - 40.0) * 1.8) + 32.0
            }
            PidType.ENGINE_OIL_PRESSURE -> when (dataIdentifier) {
                GmMode22Dids.ENGINE_OIL_PRESSURE_VPW -> (firstByte * 0.65 - 17.5).coerceAtLeast(0.0)
                // Later CAN-family fallback retained after the pre-2005 VPW DID.
                GmMode22Dids.ENGINE_OIL_PRESSURE_CAN -> firstByte * 0.578
                else -> return null
            }
            PidType.KNOCK_RETARD -> when (dataIdentifier) {
                GmMode22Dids.KNOCK_RETARD_VPW -> (22.5 * firstByte) / 256.0
                GmMode22Dids.KNOCK_RETARD_ALTERNATE -> firstByte / 16.0
                else -> return null
            }
            PidType.TOTAL_MISFIRES -> when {
                dataIdentifier == GmMode22Dids.TOTAL_MISFIRES -> firstByte.toDouble()
                dataIdentifier in GmMode22Dids.currentMisfireCylinderDids -> {
                    // The new eight-cylinder fallback is one unsigned A byte. Preserve the older
                    // two-byte word form only for the two overlapping legacy DIDs when a PCM
                    // actually returns a second data byte; normal one-byte cylinder replies stay A.
                    if (GmMode22Dids.isLegacyTotalMisfireDid(dataIdentifier) && payload.length >= 4) {
                        payload.substring(0, 4).toIntOrNull(16)?.toDouble()
                    } else {
                        firstByte.toDouble()
                    }
                }
                payload.length >= 4 -> payload.substring(0, 4).toIntOrNull(16)?.toDouble()
                else -> firstByte.toDouble()
            }
            else -> null
        }
    }
}

/** Returns a total only when all eight current-cylinder counters were actually read. */
internal object GmMisfireCountAggregator {
    fun sumCylinderCounts(counts: List<Double?>): Double? {
        if (counts.size != GmMode22Dids.currentMisfireCylinderDids.size) return null
        if (counts.any { it == null || !it.isFinite() || it < 0.0 }) return null
        return counts.sumOf { requireNotNull(it) }
    }
}
