package com.vortex800.dash

import com.vortex800.dash.obd.Phase12DiagnosticParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase12DiagnosticParserTest {
    @Test fun decodesMode02FreezeFrameStandardScales() {
        assertEquals("P0300", Phase12DiagnosticParser.parseFreezeFrame(0x02, "42 02 00 03 00").value)
        assertEquals("50.2 %", Phase12DiagnosticParser.parseFreezeFrame(0x04, "42 04 00 80").value)
        assertEquals("50 °C", Phase12DiagnosticParser.parseFreezeFrame(0x05, "42 05 00 5A").value)
        assertEquals("0 %", Phase12DiagnosticParser.parseFreezeFrame(0x06, "42 06 00 80").value)
        assertEquals("1726 rpm", Phase12DiagnosticParser.parseFreezeFrame(0x0C, "42 0C 00 1A F8").value)
        assertEquals("50 km/h", Phase12DiagnosticParser.parseFreezeFrame(0x0D, "42 0D 00 32").value)
        assertFalse(Phase12DiagnosticParser.parseFreezeFrame(0x05, "NO DATA").valid)
        assertEquals("No data", Phase12DiagnosticParser.parseFreezeFrame(0x0C, "42 0C 00 1A").value)
    }

    @Test fun decodesReadinessMilDtcCountAndSupportedMonitors() {
        val parsed = Phase12DiagnosticParser.parseReadiness("41 01 C2 00 54 50")!!
        assertTrue(parsed.milOn)
        assertEquals(0x42, parsed.storedDtcCount)
        assertTrue(parsed.monitors.first { it.name == "Misfire" }.supported)
        assertTrue(parsed.monitors.first { it.name == "Misfire" }.complete == true)
        assertTrue(parsed.monitors.first { it.name == "EGR" }.supported)
        assertNull(Phase12DiagnosticParser.parseReadiness("NO DATA"))
    }

    @Test fun assemblesVinFromMode09MultiFrameReply() {
        val vin = "1GCEC14T0YZ123456"
        val raw = "48 6B 10 49 02 01 31 47 43 45 43 31 34\n48 6B 10 21 54 30 59 5A 31 32 33 34 35 36"
        assertEquals(vin, Phase12DiagnosticParser.parseVin(raw))
        assertNull(Phase12DiagnosticParser.parseVin("NO DATA"))
        assertNull(Phase12DiagnosticParser.parseVin("49 02 01 31 47 43"))
    }
}
