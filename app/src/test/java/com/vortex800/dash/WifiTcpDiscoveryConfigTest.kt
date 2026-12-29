package com.vortex800.dash

import com.vortex800.dash.transport.ObdConnectionManager
import org.junit.Assert.assertEquals
import org.junit.Test

class WifiTcpDiscoveryConfigTest {
    @Test
    fun probesStandardObdTcpPortsInRequiredOrder() {
        assertEquals(listOf(35000, 23, 2000, 8080), ObdConnectionManager.WIFI_TCP_PORT_CANDIDATES)
    }

    @Test
    fun usesShortPerPortReachabilityTimeout() {
        assertEquals(600, ObdConnectionManager.WIFI_TCP_PORT_PROBE_TIMEOUT_MS)
    }
}
