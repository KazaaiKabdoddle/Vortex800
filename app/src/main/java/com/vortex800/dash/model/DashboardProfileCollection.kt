package com.vortex800.dash.model

import kotlinx.serialization.Serializable

/** All locally saved layouts and the identifier of the currently selected profile. */
@Serializable
data class DashboardProfileCollection(
    val activeProfileId: String,
    val profiles: List<DashboardProfile>,
) {
    fun activeProfile(): DashboardProfile = profiles.firstOrNull { it.id == activeProfileId }
        ?: profiles.firstOrNull()
        ?: DashboardDefaults.silveradoProfile()

    companion object {
        fun defaults(): DashboardProfileCollection {
            val profile = DashboardDefaults.silveradoProfile()
            return DashboardProfileCollection(activeProfileId = profile.id, profiles = listOf(profile))
        }
    }
}
