package com.vortex800.dash.obd

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DtcResponseParserTest {
    @Test
    fun decodesP0300ThroughP0308AndHasSafeUnknownFallback() {
        (0..8).forEach { cylinder ->
            val code = DtcResponseParser.decodeTwoByteDtc(0x03, cylinder)
            assertEquals("P030$cylinder", code)
            assertTrue(DtcResponseParser.describe(code).contains("Misfire"))
        }
        assertTrue(DtcResponseParser.describe("P1234").contains("unavailable"))
    }

    @Test
    fun parsesMultipleStoredCodesAndDeduplicatesPairs() {
        val report = DtcResponseParser.parse(DtcCategory.STORED, "43 01 33 02 34 01 33")
        assertEquals(DtcQueryStatus.SUCCESS, report.status)
        assertEquals(listOf("P0133", "P0234"), report.codes.map { it.code })
    }

    @Test
    fun parsesHeaderedVpWFrameAndEmptyPositiveResponseSeparatelyFromNoData() {
        val nonEmpty = DtcResponseParser.parse(DtcCategory.STORED, "48 6B 10 43 03 00")
        assertEquals(DtcQueryStatus.SUCCESS, nonEmpty.status)
        assertEquals(listOf("P0300"), nonEmpty.codes.map { it.code })
        val empty = DtcResponseParser.parse(DtcCategory.STORED, "43 00 00")
        assertEquals(DtcQueryStatus.SUCCESS, empty.status)
        assertTrue(empty.codes.isEmpty())
        assertEquals(DtcQueryStatus.NO_DATA, DtcResponseParser.parse(DtcCategory.STORED, "NO DATA").status)
        assertEquals(DtcQueryStatus.ERROR, DtcResponseParser.parse(DtcCategory.STORED, "43 03 00\nNO DATA").status)
    }

    @Test
    fun eachDtcCategoryRequiresItsOwnPositiveResponseService() {
        assertEquals(DtcQueryStatus.SUCCESS, DtcResponseParser.parse(DtcCategory.PENDING, "47 01 01").status)
        assertEquals(DtcQueryStatus.SUCCESS, DtcResponseParser.parse(DtcCategory.PERMANENT, "4A 03 08").status)
        assertEquals(DtcQueryStatus.ERROR, DtcResponseParser.parse(DtcCategory.PENDING, "43 03 00").status)
        assertEquals(DtcQueryStatus.ERROR, DtcResponseParser.parse(DtcCategory.STORED, "47 03 00").status)
    }

    @Test
    fun negativeMalformedTruncatedAndEmptyResponsesAreNotSuccessfulEmptyLists() {
        assertEquals(DtcQueryStatus.UNSUPPORTED, DtcResponseParser.parse(DtcCategory.STORED, "7F 03 12").status)
        assertEquals(DtcQueryStatus.UNSUPPORTED, DtcResponseParser.parse(DtcCategory.STORED, "48 6B 10 7F 03 12").status)
        assertEquals(DtcQueryStatus.ERROR, DtcResponseParser.parse(DtcCategory.STORED, "43 03 0").status)
        assertEquals(DtcQueryStatus.ERROR, DtcResponseParser.parse(DtcCategory.STORED, "nonsense").status)
        // 0x4A inside code bytes is data, not a Mode 0A service marker.
        assertEquals(listOf("P04A0"), DtcResponseParser.parse(DtcCategory.STORED, "43 04 A0").codes.map { it.code })
        assertEquals(DtcQueryStatus.ERROR, DtcResponseParser.parse(DtcCategory.STORED, "").status)
        assertEquals(DtcQueryStatus.ERROR, DtcResponseParser.parse(DtcCategory.STORED, "48 6B 10 47 03 00").status)
        assertFalse(DtcResponseParser.parse(DtcCategory.STORED, "NO DATA").status == DtcQueryStatus.SUCCESS)
    }
}
