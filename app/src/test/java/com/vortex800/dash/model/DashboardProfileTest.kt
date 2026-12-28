package com.vortex800.dash.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Test

class DashboardProfileTest {
    @Test
    fun profileJsonRoundTripsWithWidgetsAndTheme() {
        val original = DashboardDefaults.silveradoProfile()
        val encoded = DashboardProfileJson.encode(original)
        val decoded = DashboardProfileJson.decode(encoded)

        assertEquals(original.id, decoded.id)
        assertEquals(original.name, decoded.name)
        assertEquals(original.themePreset, decoded.themePreset)
        assertEquals(original.widgets.size, decoded.widgets.size)
        assertEquals(original.widgets.first().pidType, decoded.widgets.first().pidType)
        assertEquals(original.widgets.first().gaugeStyle, decoded.widgets.first().gaugeStyle)
        assertEquals(original.widgets.first().accentColorHex, decoded.widgets.first().accentColorHex)
    }

    @Test
    fun defaultsAreJ1850TargetFriendlyAndSerializable() {
        val profile = DashboardDefaults.silveradoProfile()
        assertEquals(DashboardThemePreset.SILVERADO_VFD_TEAL_GREEN, profile.themePreset)
        assertEquals("#00E5A8", profile.globalAccentColorHex)
        assertFalse(profile.widgets.isEmpty())
        assertNotNull(profile.widgets.first().id)
        assertEquals(0x0C, PidType.RPM.mode01Pid)
        assertEquals(0x42, PidType.VOLTAGE.mode01Pid)
    }
}
