package com.vortex800.dash.model

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Version-tolerant JSON codec used by the Phase 3 profile import/export UI. */
object DashboardProfileJson {
    private val format = Json {
        prettyPrint = true
        prettyPrintIndent = "  "
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(profile: DashboardProfile): String = format.encodeToString(profile)

    fun decode(json: String): DashboardProfile = format.decodeFromString(json)
}
