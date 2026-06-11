package com.mitra.d3tec7or.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(
    name = "settings"
)

/** App configuration. On-device only, like everything else. */
@Singleton
class SettingsRepository @Inject constructor(
    @param:ApplicationContext private val context: Context
) {
    val pinnedHosts: Flow<List<String>> = context.settingsStore.data.map { prefs ->
        prefs[KEY_PINNED_HOSTS]
            ?.split(",")
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?: DEFAULT_PINNED_HOSTS
    }

    val probeIntervalMinutes: Flow<Int> = context.settingsStore.data.map { prefs ->
        prefs[KEY_PROBE_INTERVAL_MIN] ?: DEFAULT_PROBE_INTERVAL_MIN
    }

    /**
     * The optional root ARP module. OFF by default and only ever performs
     * read-only inspection of this device's own ARP table.
     */
    val rootModuleEnabled: Flow<Boolean> = context.settingsStore.data.map { prefs ->
        prefs[KEY_ROOT_MODULE] ?: false
    }

    suspend fun currentPinnedHosts(): List<String> = pinnedHosts.first()

    suspend fun setPinnedHosts(hosts: List<String>) {
        context.settingsStore.edit { prefs ->
            prefs[KEY_PINNED_HOSTS] = hosts.joinToString(",")
        }
    }

    suspend fun setProbeIntervalMinutes(minutes: Int) {
        context.settingsStore.edit { prefs ->
            prefs[KEY_PROBE_INTERVAL_MIN] = minutes.coerceIn(5, 60)
        }
    }

    suspend fun setRootModuleEnabled(enabled: Boolean) {
        context.settingsStore.edit { prefs ->
            prefs[KEY_ROOT_MODULE] = enabled
        }
    }

    companion object {
        private val KEY_PINNED_HOSTS = stringPreferencesKey("pinned_hosts")
        private val KEY_PROBE_INTERVAL_MIN = intPreferencesKey("probe_interval_min")
        private val KEY_ROOT_MODULE = booleanPreferencesKey("root_module_enabled")

        val DEFAULT_PINNED_HOSTS = listOf(
            "www.google.com",
            "www.cloudflare.com",
            "www.apple.com"
        )
        const val DEFAULT_PROBE_INTERVAL_MIN = 15
    }
}
