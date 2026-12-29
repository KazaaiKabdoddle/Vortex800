package com.vortex800.dash.obd

import com.vortex800.dash.model.PidType
import java.util.Locale

/** Known GM enhanced DIDs used by the pre-2005 P01 / SAE J1850 VPW profile. */
internal object GmMode22Dids {
    const val IGNITION_1_VOLTAGE = 0x1141
    const val TOTAL_MISFIRES = 0x1200
    // 0x115C is identified as an engine-oil-pressure sensor voltage in the available table,
    // but the PSI conversion for this OS/calibration is not verified. Do not decode it as PSI.
    const val ENGINE_OIL_PRESSURE_UNVERIFIED = 0x115C
    const val KNOCK_RETARD_VPW = 0x11A6

    /** Cylinder order is explicit: 1206 = cylinder 1, 1205 = cylinder 2, then 1207/1208 and 11EA–11ED. */
    val currentMisfireCylinderDids = listOf(
        0x1206, 0x1205, 0x1207, 0x1208,
        0x11EA, 0x11EB, 0x11EC, 0x11ED,
    )

    fun candidatesFor(type: PidType): List<Int> = when (type) {
        PidType.VOLTAGE -> listOf(IGNITION_1_VOLTAGE)
        PidType.TOTAL_MISFIRES -> listOf(TOTAL_MISFIRES)
        // These PIDs stay in PidType for saved-layout compatibility, but no request is sent
        // until the target OSID's DID and conversion are confirmed from a trustworthy definition.
        PidType.ENGINE_OIL_PRESSURE, PidType.TRANS_FLUID_TEMP -> emptyList()
        PidType.KNOCK_RETARD -> listOf(KNOCK_RETARD_VPW)
        else -> type.mode22Dids
    }

    fun allows(type: PidType, dataIdentifier: Int): Boolean = when (type) {
        PidType.VOLTAGE -> dataIdentifier == IGNITION_1_VOLTAGE
        PidType.TOTAL_MISFIRES -> dataIdentifier == TOTAL_MISFIRES || dataIdentifier in currentMisfireCylinderDids
        else -> dataIdentifier in candidatesFor(type)
    }
}

/**
 * Strict GM Mode 22 response decoder. For the P01 VPW profile, a positive response must identify
 * service 62 and the exact requested DID, followed by exactly one data byte. Only the known
 * three-byte physical response header 6CF110 may precede the positive service; CAN headers and
 * payload-only substrings are intentionally not treated as evidence of a GM VPW reply.
 */
internal object Mode22ValueDecoder {
    fun decode(type: PidType, dataIdentifier: Int, response: String): Double? {
        if (!GmMode22Dids.allows(type, dataIdentifier) || response.isBlank()) return null
        val didHex = dataIdentifier.toString(16).uppercase(Locale.US).padStart(4, '0')
        val positiveMarker = "62$didHex"
        val frames = mutableListOf<Int>()
        val normalizedLines = response.replace('>', '\n').split(Regex("[\\r\\n]+"))
        for (raw in normalizedLines) {
            val line = raw.trim().replace(Regex("\\s+"), "").uppercase(Locale.US)
            if (line.isBlank()) continue
            if (line in setOf("NODATA", "ERROR", "STOPPED", "?") || line.contains("UNABLETOCONNECT", true) || line.startsWith("7F22")) return null
            if (line.any { it !in '0'..'9' && it !in 'A'..'F' }) continue
            val anyPositiveMarker = Regex("62[0-9A-F]{4}").find(line)?.value
            if (anyPositiveMarker != null && anyPositiveMarker != positiveMarker) return null
            val index = line.indexOf(positiveMarker)
            if (index < 0) continue
            if (line.indexOf(positiveMarker, index + positiveMarker.length) >= 0) return null
            if (index != 0 && line.substring(0, index) != "6CF110") continue
            val tail = line.substring(index + positiveMarker.length)
            // The configured P01 DIDs in this app are byte-valued. Longer/truncated tails are not
            // silently interpreted as a byte, and a different DID never satisfies the request.
            if (tail.length != 2 || tail.any { it !in '0'..'9' && it !in 'A'..'F' }) continue
            frames += tail.toIntOrNull(16) ?: return null
        }
        if (frames.size != 1) return null
        val a = frames.single()
        val result = when (type) {
            PidType.VOLTAGE -> a / 10.0
            // Kept as defensive branches: allows() currently blocks these unverified values.
            PidType.TRANS_FLUID_TEMP, PidType.ENGINE_OIL_PRESSURE -> return null
            PidType.KNOCK_RETARD -> if (dataIdentifier == GmMode22Dids.KNOCK_RETARD_VPW) {
                (22.5 * a) / 256.0
            } else return null
            PidType.TOTAL_MISFIRES -> a.toDouble()
            else -> return null
        }
        return result.takeIf { it.isFinite() && (type == PidType.TRANS_FLUID_TEMP || it >= 0.0) }
    }
}
