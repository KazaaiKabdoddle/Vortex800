package com.vortex800.dash

import com.vortex800.dash.model.PidType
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
    fun decodesRpmAndIgnoresOptionalElmHeaderBytes() {
        assertEquals(1726.0, Mode01ValueDecoder.decode(PidType.RPM, "410C1AF8")!!, 0.001)
        assertEquals(1726.0, Mode01ValueDecoder.decode(PidType.RPM, "7E804410C1AF8")!!, 0.001)
    }

    @Test
    fun decodesCoolantAndFuelTrimFromActualPayloads() {
        assertEquals(50.0, Mode01ValueDecoder.decode(PidType.COOLANT_TEMP, "41055A")!!, 0.001)
        assertEquals(0.0, Mode01ValueDecoder.decode(PidType.SHORT_TERM_FUEL_TRIM, "410680")!!, 0.001)
        assertEquals(25.0, Mode01ValueDecoder.decode(PidType.THROTTLE_POSITION, "411140")!!, 0.5)
    }

    @Test
    fun decodesMafAndControlModuleVoltage() {
        assertEquals(5.0, Mode01ValueDecoder.decode(PidType.MAF, "411001F4")!!, 0.001)
        assertEquals(13.252, Mode01ValueDecoder.decode(PidType.VOLTAGE, "414233C4")!!, 0.001)
        assertEquals(13.252, Mode01ValueDecoder.decode(PidType.VOLTAGE, "33C4")!!, 0.001)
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
    fun everyPhaseOnePidHasAWorkingResponseDecoder() {
        PidType.values().filter { it.mode01Pid != null }.forEach { type ->
            val pidHex = requireNotNull(type.mode01Pid).toString(16).uppercase().padStart(2, '0')
            val data = when (type) {
                PidType.RPM, PidType.MAF, PidType.VOLTAGE, PidType.FUEL_CONSUMPTION_RATE -> "0180"
                else -> "80"
            }
            assertNotNull(type.name, Mode01ValueDecoder.decode(type, "41$pidHex$data"))
        }
    }

    @Test
    fun rejectsNoDataOrWrongPidWithoutInventingAValue() {
        assertNull(Mode01ValueDecoder.decode(PidType.RPM, "NO DATA"))
        assertNull(Mode01ValueDecoder.decode(PidType.RPM, "410D3F"))
    }
}
