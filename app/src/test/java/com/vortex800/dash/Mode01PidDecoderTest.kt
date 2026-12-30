package com.vortex800.dash

import com.github.eltonvs.obd.command.ObdRawResponse
import com.vortex800.dash.model.PidType
import com.vortex800.dash.obd.Mode01PidCommand
import com.vortex800.dash.obd.ElmAdapterVoltageCommand
import com.vortex800.dash.obd.ElmAdapterVoltageDecoder
import com.vortex800.dash.obd.Mode01ValueDecoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Mode01PidDecoderTest {
    @Test
    fun decodesRpmAndVpWHeaderedResponse() {
        assertEquals(1726.0, Mode01ValueDecoder.decode(PidType.RPM, "41 0C 1A F8")!!, 0.001)
        assertEquals(1726.0, Mode01ValueDecoder.decode(PidType.RPM, "48 6B 10 41 0C 1A F8")!!, 0.001)
    }

    @Test
    fun fuelTrimPidsMapToCorrectBanksAndUseStandardSignedFormula() {
        assertEquals(0x06, PidType.SHORT_TERM_FUEL_TRIM.mode01Pid)
        assertEquals(0x07, PidType.LONG_TERM_FUEL_TRIM.mode01Pid)
        assertEquals(0x08, PidType.SHORT_TERM_FUEL_TRIM_BANK_2.mode01Pid)
        assertEquals(0x09, PidType.LONG_TERM_FUEL_TRIM_BANK_2.mode01Pid)
        assertEquals(-100.0, Mode01ValueDecoder.decode(PidType.SHORT_TERM_FUEL_TRIM, "41 06 00")!!, 0.001)
        assertEquals(-0.78125, Mode01ValueDecoder.decode(PidType.LONG_TERM_FUEL_TRIM, "41 07 7F")!!, 0.001)
        assertEquals(0.0, Mode01ValueDecoder.decode(PidType.SHORT_TERM_FUEL_TRIM_BANK_2, "41 08 80")!!, 0.001)
        assertEquals(99.21875, Mode01ValueDecoder.decode(PidType.LONG_TERM_FUEL_TRIM_BANK_2, "41 09 FF")!!, 0.001)
        assertEquals(52.34375, Mode01ValueDecoder.decode(PidType.SHORT_TERM_FUEL_TRIM, "41 06 C3")!!, 0.001)
    }

    @Test
    fun decodesO2SensorVoltagesWithStandardMode01Scale() {
        assertEquals(0x14, PidType.O2_VOLTAGE_B1S1.mode01Pid)
        assertEquals(0x18, PidType.O2_VOLTAGE_B2S1.mode01Pid)
        assertEquals(0.450, Mode01ValueDecoder.decode(PidType.O2_VOLTAGE_B1S1, "41 14 5A FF")!!, 0.001)
        assertEquals(0.100, Mode01ValueDecoder.decode(PidType.O2_VOLTAGE_B2S1, "41 18 14 FF")!!, 0.001)
        assertNull(Mode01ValueDecoder.decode(PidType.O2_VOLTAGE_B1S1, "NO DATA"))
        assertNull(Mode01ValueDecoder.decode(PidType.O2_VOLTAGE_B1S1, "41 14 5A"))
        assertNull(Mode01ValueDecoder.decode(PidType.O2_VOLTAGE_B1S1, "41 18 5A FF"))
        assertNull(Mode01ValueDecoder.decode(PidType.O2_VOLTAGE_B2S1, "41 18 GG FF"))
    }

    @Test
    fun decodesCommandedEgrAndEgrErrorWithStandardMode01Scales() {
        assertEquals(0x2C, PidType.COMMANDED_EGR.mode01Pid)
        assertEquals(0x2D, PidType.EGR_ERROR.mode01Pid)
        assertEquals("EGR Cmd", PidType.COMMANDED_EGR.shortLabel)
        assertEquals("EGR Err", PidType.EGR_ERROR.shortLabel)

        assertEquals(0.0, Mode01ValueDecoder.decode(PidType.COMMANDED_EGR, "41 2C 00")!!, 0.001)
        assertEquals(50.196078, Mode01ValueDecoder.decode(PidType.COMMANDED_EGR, "41 2C 80")!!, 0.001)
        assertEquals(100.0, Mode01ValueDecoder.decode(PidType.COMMANDED_EGR, "41 2C FF")!!, 0.001)

        assertEquals(-100.0, Mode01ValueDecoder.decode(PidType.EGR_ERROR, "41 2D 00")!!, 0.001)
        assertEquals(0.0, Mode01ValueDecoder.decode(PidType.EGR_ERROR, "41 2D 80")!!, 0.001)
        assertEquals(99.21875, Mode01ValueDecoder.decode(PidType.EGR_ERROR, "41 2D FF")!!, 0.001)

        assertNull(Mode01ValueDecoder.decode(PidType.COMMANDED_EGR, "NO DATA"))
        assertNull(Mode01ValueDecoder.decode(PidType.EGR_ERROR, "NO DATA"))
        assertNull(Mode01ValueDecoder.decode(PidType.COMMANDED_EGR, "7F 01 12"))
        assertNull(Mode01ValueDecoder.decode(PidType.EGR_ERROR, "7F 01 12"))
        assertNull(Mode01ValueDecoder.decode(PidType.COMMANDED_EGR, "41 2C"))
        assertNull(Mode01ValueDecoder.decode(PidType.EGR_ERROR, "41 2D"))
        assertNull(Mode01ValueDecoder.decode(PidType.EGR_ERROR, "41 2C 80"))
        assertNull(Mode01ValueDecoder.decode(PidType.EGR_ERROR, "41 2D GG"))
    }

    @Test
    fun decodesMafAndThrottlePositionWithStandardScales() {
        assertEquals(5.0, Mode01ValueDecoder.decode(PidType.MAF, "41 10 01 F4")!!, 0.001)
        assertEquals(0.0, Mode01ValueDecoder.decode(PidType.MAF, "41 10 00 00")!!, 0.001)
        assertEquals(655.35, Mode01ValueDecoder.decode(PidType.MAF, "41 10 FF FF")!!, 0.001)
        assertEquals(0.0, Mode01ValueDecoder.decode(PidType.THROTTLE_POSITION, "41 11 00")!!, 0.001)
        assertEquals(50.196078, Mode01ValueDecoder.decode(PidType.THROTTLE_POSITION, "41 11 80")!!, 0.001)
        assertEquals(100.0, Mode01ValueDecoder.decode(PidType.THROTTLE_POSITION, "41 11 FF")!!, 0.001)
    }

    @Test
    fun rejectsMalformedTruncatedMismatchedAndAmbiguousFrames() {
        assertNull(Mode01ValueDecoder.decode(PidType.THROTTLE_POSITION, "NO DATA"))
        assertNull(Mode01ValueDecoder.decode(PidType.THROTTLE_POSITION, "41 11"))
        assertNull(Mode01ValueDecoder.decode(PidType.THROTTLE_POSITION, "41 11 GG"))
        assertNull(Mode01ValueDecoder.decode(PidType.THROTTLE_POSITION, "41 0F 80"))
        assertNull(Mode01ValueDecoder.decode(PidType.THROTTLE_POSITION, "41 11 80 01"))
        assertNull(Mode01ValueDecoder.decode(PidType.RPM, "7F 01 12"))
        assertNull(Mode01ValueDecoder.decode(PidType.RPM, "41 0C 1A F8\n41 0C 1B 00"))
        assertNull(Mode01ValueDecoder.decode(PidType.RPM, "41 0C 1A F8\n41 0D 32"))
        assertNull(Mode01ValueDecoder.decode(PidType.RPM, "48 6B 10 41 0C 1A F8 00"))
        assertNull(Mode01ValueDecoder.decode(PidType.RPM, "NO DATA\n41 0C 1A F8"))
        assertNull(Mode01ValueDecoder.decode(PidType.RPM, "41 0D 1A F8\n41 0C 1A F8"))
    }

    @Test
    fun decodesCoolantAndControlModuleVoltage() {
        assertEquals(50.0, Mode01ValueDecoder.decode(PidType.COOLANT_TEMP, "41 05 5A")!!, 0.001)
        assertEquals(13.252, Mode01ValueDecoder.decode(PidType.VOLTAGE, "41 42 33 C4")!!, 0.001)
        // Narrow compatibility exception for voltage raw payload-only output from a known API path.
        assertEquals(13.252, Mode01ValueDecoder.decode(PidType.VOLTAGE, "33C4")!!, 0.001)
        assertNull(Mode01ValueDecoder.decode(PidType.VOLTAGE, "33"))
    }

    @Test
    fun commandRejectsAmbiguousRawResponse() {
        val command = Mode01PidCommand(PidType.THROTTLE_POSITION)
        var threw = false
        try {
            command.handler(ObdRawResponse(
                value = "41 11 80\n41 11 90",
                elapsedTime = 0L,
            ))
        } catch (_: IllegalArgumentException) {
            threw = true
        }
        assertTrue("ambiguous raw response must be rejected", threw)
    }

    @Test
    fun adapterVoltageCommandRejectsNoDataResponse() {
        val command = ElmAdapterVoltageCommand()
        var threw = false
        try {
            command.handler(ObdRawResponse(value = "NO DATA", elapsedTime = 0L))
        } catch (_: IllegalArgumentException) {
            threw = true
        }
        assertTrue("No Data adapter response must not produce a voltage measurement", threw)
    }

    @Test
    fun unsupportedControlModuleVoltageIsRecognizedForAtrvFallback() {
        assertNull(Mode01ValueDecoder.decode(PidType.VOLTAGE, "NO DATA"))
        assertNull(Mode01ValueDecoder.decode(PidType.VOLTAGE, "7F 01 12"))
        val command = ElmAdapterVoltageCommand()
        assertEquals("AT RV", command.rawCommand)
        assertTrue("ASCII AT response must bypass the library hex-digit check", command.skipDigitCheck)
    }

    @Test
    fun adapterVoltageDecoderAcceptsVUnitsBareValuesAndMultilineEchoReplies() {
        assertEquals(12.4, ElmAdapterVoltageDecoder.decode("12.4V")!!, 0.001)
        assertEquals(12.4, ElmAdapterVoltageDecoder.decode("12.4 V")!!, 0.001)
        assertEquals(12.4, ElmAdapterVoltageDecoder.decode("12.4")!!, 0.001)
        assertEquals(12.3, ElmAdapterVoltageDecoder.decode("ATRV\r12.3V\r>")!!, 0.001)
        assertEquals(13.0, ElmAdapterVoltageDecoder.decode("AT RV\r13.0 V\r>")!!, 0.001)
        assertEquals(11.9, ElmAdapterVoltageDecoder.decode("ATRV\r11.9\r>")!!, 0.001)
        assertEquals(14.5, ElmAdapterVoltageDecoder.decode("ATRV\r\n14.5V\r\n>")!!, 0.001)
        assertNull(ElmAdapterVoltageDecoder.decode("NO DATA"))
        assertNull(ElmAdapterVoltageDecoder.decode("ATRV\rNO DATA\r>"))
        assertNull(ElmAdapterVoltageDecoder.decode("?"))
        assertNull(ElmAdapterVoltageDecoder.decode("0.0V"))
        assertNull(ElmAdapterVoltageDecoder.decode("999V"))
        assertNull(ElmAdapterVoltageDecoder.decode("ATRV\r"))
    }

    @Test
    fun everyMode01PidHasAnExpectedLengthAndDecoder() {
        PidType.values().filter { it.mode01Pid != null }.forEach { type ->
            val pidHex = requireNotNull(type.mode01Pid).toString(16).uppercase().padStart(2, '0')
            val data = when (type) {
                PidType.RPM, PidType.MAF, PidType.VOLTAGE, PidType.FUEL_CONSUMPTION_RATE,
                PidType.O2_VOLTAGE_B1S1, PidType.O2_VOLTAGE_B2S1 -> "0180"
                else -> "80"
            }
            assertNotNull(type.name, Mode01ValueDecoder.decode(type, "41$pidHex$data"))
        }
    }
}
