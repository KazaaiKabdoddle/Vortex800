package com.vortex800.dash.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.vortex800.dash.model.DashboardProfileCollection
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.vortexDashboardDataStore by preferencesDataStore(name = "vortex800_dashboard_profiles")

/** Preferences-backed profile persistence. Values are layouts only; sensor measurements are never stored. */
class DashboardProfileStore(context: Context) {
    private val store = context.applicationContext.vortexDashboardDataStore
    private val profilesKey = stringPreferencesKey("profiles_json")
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val defaults = DashboardProfileCollection.defaults()

    val profiles: Flow<DashboardProfileCollection> = store.data
        .map { preferences ->
            val encoded = preferences[profilesKey] ?: return@map defaults
            runCatching { json.decodeFromString<DashboardProfileCollection>(encoded) }
                .getOrNull()
                ?.validatedOrDefault(defaults)
                ?: defaults
        }
        .catch { emit(defaults) }

    suspend fun load(): DashboardProfileCollection = profiles.first()

    suspend fun save(collection: DashboardProfileCollection) {
        val safeCollection = collection.validatedOrDefault(defaults)
        store.edit { preferences -> preferences[profilesKey] = json.encodeToString(safeCollection) }
    }

    private fun DashboardProfileCollection.validatedOrDefault(
        fallback: DashboardProfileCollection,
    ): DashboardProfileCollection {
        val safeProfiles = profiles.filter { profile ->
            profile.id.isNotBlank() && profile.name.isNotBlank() && profile.widgets.size <= MAX_WIDGETS_PER_PROFILE
        }.ifEmpty { fallback.profiles }
        val selected = safeProfiles.firstOrNull { it.id == activeProfileId } ?: safeProfiles.first()
        return copy(activeProfileId = selected.id, profiles = safeProfiles)
    }

    companion object {
        const val MAX_WIDGETS_PER_PROFILE = 40
    }
}
