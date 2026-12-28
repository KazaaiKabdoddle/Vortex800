package com.vortex800.dash.model

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class DashboardProfileCollectionTest {
    private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }

    @Test
    fun savedProfilesCollectionRoundTripsAndKeepsActiveSelection() {
        val first = DashboardDefaults.silveradoProfile()
        val second = first.copy(id = UUID.randomUUID().toString(), name = "Amber Test", themePreset = DashboardThemePreset.AMBER_NIGHT)
        val original = DashboardProfileCollection(activeProfileId = second.id, profiles = listOf(first, second))

        val decoded = json.decodeFromString<DashboardProfileCollection>(json.encodeToString(original))

        assertEquals(second.id, decoded.activeProfileId)
        assertEquals(2, decoded.profiles.size)
        assertEquals("Amber Test", decoded.activeProfile().name)
        assertEquals(DashboardThemePreset.AMBER_NIGHT, decoded.activeProfile().themePreset)
    }

    @Test
    fun profileDefaultsContainAllRequestedGaugeStylesAndThemePresets() {
        val profile = DashboardDefaults.silveradoProfile()
        assertTrue(profile.widgets.any { it.gaugeStyle == GaugeStyle.ANALOG_DIAL })
        assertTrue(profile.widgets.any { it.gaugeStyle == GaugeStyle.DIGITAL_NUMBER })
        assertTrue(profile.widgets.any { it.gaugeStyle == GaugeStyle.PROGRESS_BAR })
        assertTrue(profile.widgets.any { it.gaugeStyle == GaugeStyle.SPARKLINE_GRAPH })
        assertEquals(5, DashboardThemePreset.values().size)
    }
}
