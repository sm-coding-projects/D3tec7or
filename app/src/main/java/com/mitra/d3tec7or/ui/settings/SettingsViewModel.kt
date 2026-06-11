package com.mitra.d3tec7or.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mitra.d3tec7or.data.prefs.SettingsRepository
import com.mitra.d3tec7or.data.root.RootArpReader
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val pinnedHosts: List<String> = emptyList(),
    val probeIntervalMinutes: Int = SettingsRepository.DEFAULT_PROBE_INTERVAL_MIN,
    val rootModuleEnabled: Boolean = false,
    val rootCheckResult: RootCheck = RootCheck.UNKNOWN
)

enum class RootCheck { UNKNOWN, CHECKING, AVAILABLE, UNAVAILABLE }

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val rootArpReader: RootArpReader
) : ViewModel() {

    private val rootCheck = MutableStateFlow(RootCheck.UNKNOWN)

    val uiState: StateFlow<SettingsUiState> = combine(
        settingsRepository.pinnedHosts,
        settingsRepository.probeIntervalMinutes,
        settingsRepository.rootModuleEnabled,
        rootCheck
    ) { hosts, interval, rootEnabled, check ->
        SettingsUiState(
            pinnedHosts = hosts,
            probeIntervalMinutes = interval,
            rootModuleEnabled = rootEnabled,
            rootCheckResult = check
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState()
    )

    fun savePinnedHosts(raw: String) {
        val hosts = raw.split(",", "\n")
            .map { it.trim().removePrefix("https://").removeSuffix("/") }
            .filter { it.isNotEmpty() }
        viewModelScope.launch {
            settingsRepository.setPinnedHosts(
                hosts.ifEmpty { SettingsRepository.DEFAULT_PINNED_HOSTS }
            )
        }
    }

    fun setProbeInterval(minutes: Int) {
        viewModelScope.launch { settingsRepository.setProbeIntervalMinutes(minutes) }
    }

    /** Enabling the root module verifies root access first; stays off without it. */
    fun setRootModule(enabled: Boolean) {
        if (!enabled) {
            viewModelScope.launch { settingsRepository.setRootModuleEnabled(false) }
            rootCheck.value = RootCheck.UNKNOWN
            return
        }
        rootCheck.value = RootCheck.CHECKING
        viewModelScope.launch {
            val available = rootArpReader.isRootAvailable()
            rootCheck.value = if (available) RootCheck.AVAILABLE else RootCheck.UNAVAILABLE
            settingsRepository.setRootModuleEnabled(available)
        }
    }
}
