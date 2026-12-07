package com.example.backlogium.data.hltb

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

private val Context.datasetUpdates by preferencesDataStore(name = "hltb_dataset_updates")

internal data class HltbDatasetUpdateState(
    val dailyEnabled: Boolean,
    val offer: HltbDatasetRelease?,
    val announcedVersions: Set<String>,
)

@Singleton
class HltbDatasetUpdateStore internal constructor(private val preferences: DataStore<Preferences>) {
    @Inject constructor(@ApplicationContext context: Context) : this(context.datasetUpdates)

    internal val state = preferences.data.map { prefs ->
        HltbDatasetUpdateState(
            dailyEnabled = prefs[DAILY_ENABLED] == true,
            offer = prefs[OFFER]?.let { runCatching { Json.decodeFromString<HltbDatasetRelease>(it) }.getOrNull() },
            announcedVersions = prefs[ANNOUNCED_VERSIONS].orEmpty(),
        )
    }
    val dailyEnabled = state.map { it.dailyEnabled }

    suspend fun setDailyEnabled(enabled: Boolean) {
        preferences.edit { it[DAILY_ENABLED] = enabled }
    }

    internal suspend fun saveOffer(offer: HltbDatasetRelease?) {
        preferences.edit { prefs ->
            if (offer == null) prefs.remove(OFFER) else prefs[OFFER] = Json.encodeToString(offer)
        }
    }

    internal suspend fun markAnnounced(version: Long) {
        preferences.edit { prefs ->
            prefs[ANNOUNCED_VERSIONS] = prefs[ANNOUNCED_VERSIONS].orEmpty() + version.toString()
        }
    }

    private companion object {
        val DAILY_ENABLED = booleanPreferencesKey("daily_enabled")
        val OFFER = stringPreferencesKey("offer")
        val ANNOUNCED_VERSIONS = stringSetPreferencesKey("announced_versions")
    }
}
