package com.mitra.d3tec7or.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.mitra.d3tec7or.domain.model.TrustedProfile
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

private val Context.trustedStore: DataStore<Preferences> by preferencesDataStore(
    name = "trusted_networks"
)

/**
 * On-device store of trusted network profiles. Nothing here ever leaves the
 * device.
 */
@Singleton
class TrustedNetworksRepository @Inject constructor(
    @param:ApplicationContext private val context: Context
) {
    private val json = Json { ignoreUnknownKeys = true }

    val profiles: Flow<Map<String, TrustedProfile>> =
        context.trustedStore.data.map { prefs ->
            prefs.asMap().mapNotNull { (key, value) ->
                runCatching {
                    val profile = json.decodeFromString<TrustedProfile>(value as String)
                    profile.ssid to profile
                }.getOrNull()
            }.toMap()
        }

    suspend fun profileFor(ssid: String): TrustedProfile? =
        profiles.first()[ssid]

    suspend fun upsert(profile: TrustedProfile) {
        context.trustedStore.edit { prefs ->
            prefs[keyFor(profile.ssid)] = json.encodeToString(profile)
        }
    }

    suspend fun revoke(ssid: String) {
        context.trustedStore.edit { prefs ->
            prefs.remove(keyFor(ssid))
        }
    }

    private fun keyFor(ssid: String) = stringPreferencesKey("profile_$ssid")
}
